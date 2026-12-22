package com.urik.keyboard.service.voice

import android.content.Context
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import com.urik.keyboard.automation.VoiceTranscribeService
import com.urik.keyboard.data.UserDictionaryRepository
import com.urik.keyboard.data.VoiceCaptureStore
import com.urik.keyboard.data.VoiceCorpusRepository
import com.urik.keyboard.data.VoiceMemoStore
import com.urik.keyboard.service.SpellCheckManager
import com.urik.keyboard.settings.KeyboardSettings
import com.urik.keyboard.settings.SettingsRepository
import com.whisperonnx.voice_translation.neural_networks.voice.Recognizer
import com.urik.keyboard.utils.ErrorLogger
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The work behind the automation door's four `voice_*` methods: take a recording in, decode it piece by
 * piece, and let its words be corrected from the outside — every correction teaching the voice corpus
 * exactly as the keyboard's own review does ([VoiceCorpusRepository.recordExternal]).
 *
 * The decode runs on this singleton's own scope, never the caller's binder thread and never a service's:
 * [VoiceTranscribeService] only keeps the process in the foreground and shows the progress, so a refused
 * service start costs the notification, not the transcription. A job the process died under goes on from
 * its last decoded piece the next time anybody asks about it.
 */
@Singleton
class VoiceMemoTranscriber
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val voiceInput: VoiceInputController,
    private val corpus: VoiceCorpusRepository,
    private val userDictionary: UserDictionaryRepository,
    private val spellCheckManager: SpellCheckManager,
    private val settingsRepository: SettingsRepository
) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun voiceMemoTranscriber(): VoiceMemoTranscriber
    }

    /** What the foreground notification shows; null while nothing is being decoded. */
    class Running(val name: String, val percent: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = VoiceMemoStore(context)
    private val capture = VoiceCaptureStore(context)

    /** One memo object per utterance in this process: the decode and the door work on the same one. */
    private val memos = ConcurrentHashMap<String, VoiceMemo>()
    private val active = ConcurrentHashMap.newKeySet<String>()
    private val decodeLock = Mutex()

    private val _running = MutableStateFlow<Running?>(null)
    val running: StateFlow<Running?> = _running

    /** A decode is running or waiting its turn. */
    val hasWork: Boolean get() = active.isNotEmpty()

    private val corpusDir: File get() = File(context.filesDir, VoiceCorpusRepository.CORPUS_DIR).apply { mkdirs() }

    /** A memo, or the contract's error word. */
    class Answer(val memo: VoiceMemo?, val error: String?)

    /**
     * `voice_transcribe`: the same file gives the same utterance, never a fresh decoding. Identity is the
     * path with its size and time of writing; where that finds nothing — a file moved, or one that came as
     * a descriptor — the SHA-256 of the bytes. The audio is copied into the corpus directory HERE, inside
     * the call: the caller may close its descriptor, and delete its file, the moment this returns.
     *
     * With [findOnly] the call only LOOKS: the utterance this file already has, by the same identity, or
     * [ERR_UNKNOWN_UTTERANCE] — nothing is copied, nothing enters the corpus and no decode is started, so
     * a player may ask about any sound file it opens, music included. It needs no model either.
     *
     * With [again] a file that has an utterance is decoded once more ([VoiceMemo.restart]) — the way out of
     * a memo decoded in the wrong language. [findOnly] wins over it.
     *
     * No [language], or `auto`, leaves the language to the recogniser; the layout the keyboard happens to
     * be on plays no part in what a recording is.
     */
    fun transcribe(
        path: String?,
        descriptor: ParcelFileDescriptor?,
        name: String?,
        language: String?,
        findOnly: Boolean = false,
        again: Boolean = false
    ): Answer {
        val wanted = language?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: LANGUAGE_AUTO
        val redo = again && !findOnly
        if (!findOnly && voiceInput.modelStatus() != VoiceModelStore.Status.INSTALLED) {
            return Answer(null, ERR_NO_MODEL)
        }
        val source = path?.takeIf { it.isNotEmpty() }?.let(::File)
        if (source == null && descriptor == null) return Answer(null, ERR_UNREADABLE)
        if (source != null) {
            if (!source.isFile || !source.canRead()) return Answer(null, ERR_UNREADABLE)
            synchronized(store) { store.findBySource(source.absolutePath, source.length(), source.lastModified()) }
                ?.let { return known(shared(it), redo, wanted) }
        }
        val part = if (findOnly) null else File(corpusDir, "memo-${UUID.randomUUID()}.part")
        val sha = try {
            // A descriptor shares its place in the file with the caller's copy: read it from the start, so
            // that a question asked with it does not leave the next call an empty file.
            if (source == null) rewind(descriptor!!)
            val input: InputStream =
                if (source != null) FileInputStream(source) else FileInputStream(descriptor!!.fileDescriptor)
            input.use { copyHashing(it, part) }.also { if (source == null) rewind(descriptor!!) }
        } catch (e: Exception) {
            part?.delete()
            log("copy", e)
            return Answer(null, ERR_UNREADABLE)
        }
        synchronized(store) {
            store.findByHash(sha)?.let { found ->
                part?.delete()
                val memo = shared(found)
                if (source != null) {
                    // The same bytes under a new name: remember where they lie now, so the next call finds
                    // them by the path alone and copies nothing.
                    memo.sourcePath = source.absolutePath
                    memo.sourceSize = source.length()
                    memo.sourceMtime = source.lastModified()
                    store.save(memo)
                }
                return known(memo, redo, wanted)
            }
            if (part == null) return Answer(null, ERR_UNKNOWN_UTTERANCE)
            // The corpus's own format goes in as it is. Anything else the platform can read — FLAC, Opus
            // in an Ogg — is kept as it came and made into that format by the job, not inside this call.
            val own = capture.agreedPcmOf(part) != null
            if (!own && !VoiceAudioIntake.hasAudio(part)) {
                part.delete()
                return Answer(null, ERR_FORMAT)
            }
            val id = UUID.randomUUID().toString()
            if (!part.renameTo(File(corpusDir, if (own) "$id.wav" else "$id$FOREIGN"))) {
                part.delete()
                return Answer(null, ERR_UNREADABLE)
            }
            val memo = VoiceMemo(
                id = id,
                name = name?.takeIf { it.isNotBlank() } ?: source?.name ?: id,
                language = wanted,
                sourcePath = source?.absolutePath,
                sourceSize = source?.length() ?: 0L,
                sourceMtime = source?.lastModified() ?: 0L,
                sha256 = sha,
                createdAt = System.currentTimeMillis()
            )
            if (!store.save(memo)) {
                File(corpusDir, "$id.wav").delete()
                File(corpusDir, "$id$FOREIGN").delete()
                return Answer(null, ERR_UNREADABLE)
            }
            memos[id] = memo
            enqueue(memo)
            return Answer(memo, null)
        }
    }

    /** A file that has its utterance already: as it stands, or — asked for [again] — decoded once more. */
    private fun known(memo: VoiceMemo, again: Boolean, language: String): Answer {
        if (!again) return Answer(resumed(memo), null)
        synchronized(memo) {
            val settled = memo.state == VoiceMemo.State.DONE || memo.state == VoiceMemo.State.FAILED
            if (!settled || memo.id in active) return Answer(resumed(memo), ERR_NOT_DONE)
            memo.restart(language)
            store.save(memo)
        }
        enqueue(memo)
        return Answer(memo, null)
    }

    /** The languages a memo may be decoded as: the keyboard's own, code and name. */
    fun languagesJson(): String {
        val out = org.json.JSONArray()
        for (code in voiceInput.keyboardLanguages()) {
            out.put(org.json.JSONObject().put("code", code).put("name", VoiceLanguages.displayName(code)))
        }
        return out.toString()
    }

    /** `voice_status`. A job left half-done by a dead process is taken up again by being asked about. */
    fun status(id: String?): Answer {
        val memo = find(id) ?: return Answer(null, ERR_UNKNOWN_UTTERANCE)
        return Answer(resumed(memo), null)
    }

    /**
     * `voice_correct`: one operation, on the revision the caller saw. The answer always carries the memo as
     * it now stands — also with [ERR_STALE], which is how a caller that fell behind catches up.
     */
    fun correct(id: String?, revision: Int, change: (VoiceMemo) -> VoiceMemo.Outcome): Answer {
        val memo = find(id) ?: return Answer(null, ERR_UNKNOWN_UTTERANCE)
        synchronized(memo) {
            if (memo.state != VoiceMemo.State.DONE) return Answer(memo, ERR_NOT_DONE)
            if (revision != memo.revision) return Answer(memo, ERR_STALE)
            val outcome = change(memo)
            if (outcome.error != null) return Answer(memo, outcome.error)
            store.save(memo)
            teach(memo, outcome.lessons)
            return Answer(memo, null)
        }
    }

    /** `voice_accept`: the whole memo is accepted, and says so from now on. */
    fun accept(id: String?): Answer {
        val memo = find(id) ?: return Answer(null, ERR_UNKNOWN_UTTERANCE)
        synchronized(memo) {
            if (memo.state != VoiceMemo.State.DONE) return Answer(memo, ERR_NOT_DONE)
            val outcome = memo.acceptAll()
            store.save(memo)
            teach(memo, outcome.lessons)
            return Answer(memo, null)
        }
    }

    /**
     * `voice_forget`: the memo is gone from this keyboard — its entry, the audio kept for it and, where it
     * taught anything, its place in the voice corpus (what it taught goes with it, as for a dictation
     * deleted on the corpus page). The caller's own file is not ours and is not touched. The error word, or
     * null when it is done.
     *
     * Refused while the memo is being decoded or waits its turn: the decode works on these very files. The
     * turn is taken here the way a decode takes it, so that none can start in the middle of the removal.
     */
    fun forget(id: String?): String? {
        val memo = find(id) ?: return ERR_UNKNOWN_UTTERANCE
        if (!active.add(memo.id)) return ERR_NOT_DONE
        try {
            synchronized(memo) {
                if (!synchronized(store) { store.delete(memo.id) }) return ERR_UNREADABLE
                memos.remove(memo.id)
                for (kept in listOf("${memo.id}.wav", "${memo.id}.wav.part", "${memo.id}$FOREIGN")) {
                    File(corpusDir, kept).delete()
                }
            }
            runBlocking { corpus.delete(memo.id) }
        } catch (e: Exception) {
            log("forget", e)
        } finally {
            active.remove(memo.id)
        }
        return null
    }

    /**
     * The contract's second step: a field that corrects one word of a memo names it in its
     * `privateImeOptions` (`shiroikuma.kxkb.voice=<utterance>:<word id>`), and the keyboard shows that
     * word's alternatives on its candidate bar. Null where the options name no word of ours, or the word
     * has nothing to offer — the bar then stays as it always is. Nothing is recorded here: the correction
     * still arrives through `voice_correct`.
     */
    fun alternativesFor(privateImeOptions: String?): List<String>? {
        val tag = privateImeOptions?.split(',')?.map { it.trim() }
            ?.firstOrNull { it.startsWith(IME_OPTION) }
            ?.removePrefix(IME_OPTION)
            ?: return null
        val memo = find(tag.substringBefore(':')) ?: return null
        val wordId = tag.substringAfter(':', "")
        return synchronized(memo) { memo.words.firstOrNull { it.id == wordId }?.alternatives }
            ?.takeIf { it.isNotEmpty() }
    }

    private fun teach(memo: VoiceMemo, lessons: List<VoiceMemo.Lesson>) {
        val text = memo.text()
        corpus.recordExternal(
            utteranceId = memo.id,
            language = memo.language,
            recognizedText = text,
            finalText = text,
            clipName = "${memo.id}.wav",
            lessons = lessons.map {
                VoiceCorpusRepository.ExternalLesson(it.wordIndex, it.recognized, it.corrected, it.confidence, it.reason)
            }
        )
    }

    private fun find(id: String?): VoiceMemo? {
        if (id.isNullOrEmpty()) return null
        memos[id]?.let { return it }
        return synchronized(store) { store.load(id) }?.let(::shared)
    }

    /** The one object this process uses for the memo [loaded] was read as. */
    private fun shared(loaded: VoiceMemo): VoiceMemo = memos.putIfAbsent(loaded.id, loaded) ?: loaded

    private fun resumed(memo: VoiceMemo): VoiceMemo {
        val waiting = memo.state == VoiceMemo.State.QUEUED || memo.state == VoiceMemo.State.DECODING
        if (waiting) enqueue(memo)
        return memo
    }

    // ---- the decode --------------------------------------------------------------------------------

    private fun enqueue(memo: VoiceMemo) {
        if (!active.add(memo.id)) return
        VoiceTranscribeService.start(context)
        scope.launch {
            try {
                decodeLock.withLock { decode(memo) }
            } catch (e: Exception) {
                log("decode", e)
                fail(memo, e.javaClass.simpleName)
            } finally {
                active.remove(memo.id)
                if (active.isEmpty()) _running.value = null
            }
        }
    }

    private suspend fun decode(memo: VoiceMemo) {
        val clip = File(corpusDir, "${memo.id}.wav")
        memo.state = VoiceMemo.State.DECODING
        _running.value = Running(memo.name, memo.progress)
        val foreign = File(corpusDir, "${memo.id}$FOREIGN")
        if (!clip.isFile && foreign.isFile) {
            val part = File(corpusDir, "${memo.id}.wav.part")
            val made = withContext(Dispatchers.IO) { VoiceAudioIntake.toWav(foreign, part) && part.renameTo(clip) }
            part.delete()
            if (!made) return fail(memo, "format")
        }
        foreign.delete()
        val pcm = capture.agreedPcmOf(clip) ?: return fail(memo, "audio missing")
        // Where somebody is speaking, frame by frame: the cut plan is made of it, and so are the words'
        // places in time. Taken again by a job that was interrupted — it is the file read once.
        val speech = withContext(Dispatchers.IO) {
            VoiceLongSplit.Detector().use { VoiceLongSplit.verdicts(clip, pcm.offset, pcm.bytes, it) }
        }
        if (!memo.planned) {
            val plan = VoiceLongSplit.plan(speech)
            memo.cuts.clear()
            memo.pieces.clear()
            memo.words.clear()
            memo.decodedCuts = 0
            for (p in plan) memo.cuts.add(VoiceMemo.Piece(p.offsetMs, p.offsetMs + p.durationMs))
            memo.planned = true
        }
        store.save(memo)
        val settings = settingsRepository.settings.first()
        // A memo stored by a build that still took the keyboard's language at this point.
        if (memo.language == LANGUAGE_CURRENT) memo.language = LANGUAGE_AUTO
        val candidates = voiceInput.keyboardLanguages()
        val threshold = settings.voiceUncertaintyPercent / 100f
        withContext(Dispatchers.Main) { voiceInput.beginBatch() }
        try {
            if (memo.decodedCuts < memo.cuts.size && !awaitEngine()) return fail(memo, "no model")
            while (memo.decodedCuts < memo.cuts.size) {
                val index = memo.decodedCuts
                val piece = memo.cuts[index]
                val samples = withContext(Dispatchers.IO) { samplesOf(clip, pcm.offset, piece) }
                val transcript = decodePiece(samples, memo.language, candidates)
                val detected = transcript?.languageCode?.takeIf { it in Recognizer.LANGUAGES }
                if (memo.language == LANGUAGE_AUTO && detected != null) {
                    memo.language = detected
                    memo.languageConfidence = transcript.languageConfidence
                }
                val heard = transcript?.let { heardOf(it, memo.language, threshold, settings) }.orEmpty()
                val phrases = transcript?.segments?.map { it.startMs to it.endMs }
                synchronized(memo) { memo.addCut(index, heard, phrases, speech, VoiceLongSplit.FRAME_MS) }
                store.save(memo)
                _running.value = Running(memo.name, memo.progress)
            }
        } finally {
            withContext(Dispatchers.Main) { voiceInput.endBatch() }
        }
        if (memo.language == LANGUAGE_AUTO) memo.language = "en"
        synchronized(memo) { memo.state = VoiceMemo.State.DONE }
        store.save(memo)
        // The memo enters the corpus as unreviewed: a row and its recording, no word evidence yet.
        teach(memo, emptyList())
    }

    /**
     * One piece through the engine. The microphone has the engine first — a dictation in progress is waited
     * out rather than raced, and a decode that came back empty because the mic took the engine in the same
     * moment is tried again.
     */
    private suspend fun decodePiece(
        samples: FloatArray,
        language: String,
        candidates: List<String>
    ): VoiceTranscript? {
        repeat(DECODE_TRIES) {
            while (voiceInput.busy) delay(BUSY_POLL_MS)
            // With timestamps on: the phrase marks are what makes a piece a few seconds long.
            val transcript = voiceInput.transcribeSamples(samples, language, timestamps = true, autoLanguages = candidates)
            if (transcript != null) return transcript
            if (!voiceInput.busy) {
                // Nothing came back and the mic did not take the engine: the decode with marks failed or
                // ran away. The plain decode is the one dictation has always used — the cut then stays one
                // piece, which is worse timing and never a lost sentence.
                return voiceInput.transcribeSamples(samples, language, autoLanguages = candidates)
            }
        }
        return null
    }

    private suspend fun awaitEngine(): Boolean {
        var waited = 0L
        while (!voiceInput.engineReady) {
            if (voiceInput.engineFailed || waited >= ENGINE_WAIT_MS) return false
            delay(ENGINE_POLL_MS)
            waited += ENGINE_POLL_MS
        }
        return true
    }

    /** The piece's words, judged by the same rules and against the same stores as a dictated sentence. */
    private suspend fun heardOf(
        transcript: VoiceTranscript,
        memoLanguage: String,
        threshold: Float,
        settings: KeyboardSettings
    ): List<VoiceMemo.Heard> {
        val language = memoLanguage.takeIf { it != LANGUAGE_AUTO } ?: "en"
        val lang = language.substringBefore("-")
        val spoken = if (settings.voiceSpokenPunctuation) SpokenPunctuation.apply(transcript.text, lang) else transcript.text
        val commas = if (settings.voiceCzechCommas && lang == "cs") CzechCommas.apply(spoken) else spoken
        val text = commas.replace(WHITESPACE, " ").trim()
        if (text.isEmpty()) return emptyList()
        val judged = VoiceJudging.judge(
            input = VoiceTranscript(text, language, transcript.rawWords, transcript.rawConfidences, null),
            language = language,
            threshold = threshold,
            corpus = corpus,
            userDictionary = userDictionary,
            spellCheckManager = spellCheckManager,
            replace = true
        )
        val words = VoiceTranscript.splitWords(judged.transcript.text)
        val phraseOf = phrasesOf(words, transcript)
        if (lang == "ja") return japanese(words, judged, phraseOf)
        val vocabulary = corpus.vocabulary(language)
        return words.mapIndexed { i, word ->
            val original = judged.originals[i]
            val judgement = judged.judgements.getOrNull(i)
            val doubtful = original == null && judgement?.reason in DOUBTS
            val offered = VoiceMemoAlternatives.of(
                word = word,
                heard = original,
                earlier = judgement?.alternative,
                vocabulary = if (doubtful) vocabulary else emptySet(),
                dictionary = if (doubtful) {
                    spellCheckManager.closeWords(VoiceWordJudge.coreOf(word), language, VoiceMemoAlternatives.MAX)
                } else {
                    emptyList()
                }
            )
            VoiceMemo.Heard(
                text = word,
                recognized = original ?: word,
                confidence = judged.confidences.getOrNull(i),
                suspect = when {
                    original != null -> VoiceMemo.MARK_NONE
                    judgement?.reason == SuspectReason.LOW_CONFIDENCE -> VoiceMemo.MARK_LOW_CONFIDENCE
                    judgement?.reason == SuspectReason.UNKNOWN_WORD -> VoiceMemo.MARK_UNKNOWN_WORD
                    else -> VoiceMemo.MARK_NONE
                },
                alternatives = offered,
                replaced = original != null,
                phrase = phraseOf[i]
            )
        }
    }

    /**
     * Japanese is written without spaces, so what the recogniser hands over as one "word" is a whole
     * phrase: it is cut into words here ([JapaneseWords]). The judge's verdict was on the phrase — a
     * spelling check has nothing to say about one — so only its doubt about what it HEARD is passed down,
     * to every word of the phrase alike; an earlier correction that replaced the phrase stays one word.
     */
    private fun japanese(words: List<String>, judged: VoiceJudging.Judged, phraseOf: IntArray): List<VoiceMemo.Heard> {
        val out = ArrayList<VoiceMemo.Heard>()
        words.forEachIndexed { i, phrase ->
            val original = judged.originals[i]
            val doubted = judged.judgements.getOrNull(i)?.reason == SuspectReason.LOW_CONFIDENCE
            val parts = if (original != null) listOf(phrase) else JapaneseWords.split(phrase)
            for (part in parts) {
                out.add(
                    VoiceMemo.Heard(
                        text = part,
                        recognized = original ?: part,
                        confidence = judged.confidences.getOrNull(i),
                        suspect = if (original == null && doubted) VoiceMemo.MARK_LOW_CONFIDENCE else VoiceMemo.MARK_NONE,
                        alternatives = VoiceMemoAlternatives.of(part, original, null, emptySet(), emptyList()),
                        replaced = original != null,
                        phrase = phraseOf[i]
                    )
                )
            }
        }
        return out
    }

    /**
     * Which phrase each final word belongs to. The marks count the RAW words of the decode; the final
     * words went through punctuation and replacement since, so they are matched back by their cores, and a
     * word with no raw counterpart (a correction that made two words of one) goes with the word before it.
     */
    private fun phrasesOf(words: List<String>, transcript: VoiceTranscript): IntArray {
        val out = IntArray(words.size)
        val segments = transcript.segments
        val raw = transcript.rawWords
        if (segments.isNullOrEmpty() || raw == null) return out
        val phraseOfRaw = IntArray(raw.size)
        var at = 0
        segments.forEachIndexed { s, segment ->
            repeat(segment.wordCount) { if (at < raw.size) phraseOfRaw[at++] = s }
        }
        val matched = VoiceTranscript.alignByCore(words, raw)
        var last = matched.firstNotNullOfOrNull { it }?.let { phraseOfRaw[it] } ?: 0
        for (i in words.indices) {
            // Never backwards: a mismatch must not put a word into a phrase before its neighbour's.
            matched[i]?.let { last = maxOf(last, phraseOfRaw[it]) }
            out[i] = last
        }
        return out
    }

    /** The piece as the recogniser wants it: 16 kHz mono float, peak-normalised, like a dictated sentence. */
    private fun samplesOf(clip: File, dataOffset: Long, piece: VoiceMemo.Piece): FloatArray {
        val frames = VoiceLongSplit.Piece(
            (piece.startMs / VoiceLongSplit.FRAME_MS).toInt(),
            (piece.endMs / VoiceLongSplit.FRAME_MS).toInt()
        )
        val buffer = ByteBuffer.wrap(VoiceLongSplit.read(clip, dataOffset, frames)).order(ByteOrder.LITTLE_ENDIAN)
        val samples = FloatArray(buffer.remaining() / 2)
        var peak = 0f
        for (i in samples.indices) {
            samples[i] = buffer.short / 32768.0f
            peak = maxOf(peak, kotlin.math.abs(samples[i]))
        }
        if (peak > 0f) for (i in samples.indices) samples[i] /= peak
        return samples
    }

    private fun fail(memo: VoiceMemo, why: String) {
        synchronized(memo) {
            memo.state = VoiceMemo.State.FAILED
            memo.error = why
        }
        store.save(memo)
    }

    /** The SHA-256 of [input], which is also written to [target] where there is one. */
    private fun copyHashing(input: InputStream, target: File?): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val out = target?.let(::FileOutputStream)
        try {
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                out?.write(buffer, 0, read)
            }
            out?.flush()
            out?.fd?.sync()
        } finally {
            out?.close()
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Back to the first byte; a descriptor that cannot seek (a pipe) is read from where it stands. */
    private fun rewind(descriptor: ParcelFileDescriptor) {
        runCatching { Os.lseek(descriptor.fileDescriptor, 0L, OsConstants.SEEK_SET) }
    }

    private fun log(operation: String, e: Exception) {
        ErrorLogger.logException(
            component = "VoiceMemoTranscriber",
            severity = ErrorLogger.Severity.HIGH,
            exception = e,
            context = mapOf("operation" to operation)
        )
    }

    companion object {
        /** The `privateImeOptions` entry of a field that corrects one word of a memo. */
        const val IME_OPTION = "shiroikuma.kxkb.voice="

        /** The only apps whose fields may name a memo's word that way. */
        val IME_OPTION_PACKAGES = setOf("shiroikuma.mpvkakucho", "shiroikuma.jiyusagyoban")

        const val ERR_NO_MODEL = "ERR:no_model"
        const val ERR_UNREADABLE = "ERR:unreadable"
        const val ERR_FORMAT = "ERR:format"
        const val ERR_UNKNOWN_UTTERANCE = "ERR:unknown_utterance"
        const val ERR_STALE = "ERR:stale"
        const val ERR_NOT_DONE = "ERR:not_done"

        /** No language given: the dictation language of the moment the decode starts. */
        /** Not yet in the corpus's own format: the file as it came, until the job has made a WAV of it. */
        private const val FOREIGN = ".src"
        private const val LANGUAGE_CURRENT = ""
        private const val LANGUAGE_AUTO = "auto"

        private const val ENGINE_WAIT_MS = 120_000L
        private const val ENGINE_POLL_MS = 200L
        private const val BUSY_POLL_MS = 500L
        private const val DECODE_TRIES = 5
        private val WHITESPACE = Regex("\\s+")
        private val DOUBTS = setOf(SuspectReason.LOW_CONFIDENCE, SuspectReason.UNKNOWN_WORD)
    }
}
