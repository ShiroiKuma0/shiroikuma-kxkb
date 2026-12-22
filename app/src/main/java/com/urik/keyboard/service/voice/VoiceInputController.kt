package com.urik.keyboard.service.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.urik.keyboard.service.LanguageManager
import com.urik.keyboard.settings.KeyboardSettings
import com.urik.keyboard.utils.ErrorLogger
import com.whisperonnx.voice_translation.neural_networks.NeuralNetworkApi
import com.whisperonnx.voice_translation.neural_networks.voice.Recognizer
import com.whisperonnx.voice_translation.neural_networks.voice.RecognizerListener
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.ArrayDeque
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Orchestrates the Whisper voice-input flow: mic key → [VoiceRecorder] → ONNX [Recognizer] (the
 * whisperIMEplus engine subset) → recognized text back to the IME.
 *
 * Two shapes:
 * - **Single utterance** (LISTENING → TRANSCRIBING → IDLE): one press, one sentence, one commit.
 * - **Continuous dictation** (DICTATING → … → IDLE): the recorder emits a chunk at every VAD
 *   end-of-utterance and KEEPS recording while the engine decodes in parallel (its internal
 *   queue is serial, so commits stay in order). The session ends on a mic tap, after the
 *   configured no-speech period, or at the recorder's hard cap; a TRANSCRIBING tail drains any
 *   still-decoding chunks.
 *
 * The recognizer loads lazily on the first press (overlapping the user speaking), stays resident
 * while used, and unloads 60 s after going idle. Watchdogs guarantee no state can silently stick.
 *
 * Voice language: the active layout language per session (GNU counts as English); the long-press
 * flip switches to the pair's other language — see [resolveLanguage].
 */
@Singleton
class VoiceInputController
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val languageManager: LanguageManager
) {
    enum class State { IDLE, LISTENING, DICTATING, TRANSCRIBING }

    interface Listener {
        fun onStateChanged(state: State)

        fun onResult(transcript: VoiceTranscript)

        fun onError()
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private var listener: Listener? = null
    private var recorder: VoiceRecorder? = null
    private var recognizer: Recognizer? = null
    private var recognizerReady = false
    private var recognizerFailed = false

    /** Chunks waiting for a recognizer that is still loading (kept in speech order). */
    private val pendingChunks = ArrayDeque<FloatArray>()

    /** Chunks handed to the engine whose results have not come back yet. */
    private var chunksInFlight = 0

    /**
     * The audio of every chunk handed to the engine, in submission order. The engine's queue is serial, so
     * each result (or failure) pairs with the head — the recording a correction is stored with.
     */
    private val inFlightSamples = ArrayDeque<FloatArray>()

    private var continuousActive = false
    private var stopRequested = false
    private var beepsEnabled = false
    private var beepVolumePercent = KeyboardSettings.DEFAULT_VOICE_BEEP_VOLUME
    private var beepPcm: ShortArray? = null
    private var beepPcmVolume = -1

    /** The end triple has sounded for this session (the key asked for the end) — never twice. */
    private var endSignalled = false

    /** The recorder's delayed opening, while the start signal still sounds; null once it has opened. */
    private var pendingStart: Runnable? = null
    private var requestedLanguage = "en"
    private var requestedAction = Recognizer.ACTION_TRANSCRIBE

    /** Bumped on [cancel]; results carrying a stale generation are dropped, never committed. */
    private var generation = 0

    /** Unloads the resident ONNX sessions after an idle period (armed on every return to IDLE). */
    private val unloadRunnable = Runnable { unloadRecognizer() }

    /** Safety net: no state may silently stick — a wedged state self-heals to IDLE. */
    private val stateWatchdog = Runnable { onStateTimeout() }

    fun modelStatus(): VoiceModelStore.Status = VoiceModelStore.status(context)

    /** The session's vocabulary bias (null = none) — handed to the engine now and to any engine loaded later. */
    private var vocabularyBias: com.whisperonnx.voice_translation.neural_networks.voice.LogitBias? = null

    fun setVocabularyBias(bias: com.whisperonnx.voice_translation.neural_networks.voice.LogitBias?) {
        vocabularyBias = bias
        recognizer?.setLogitBias(bias)
    }

    /**
     * The Whisper language code the next utterance will be transcribed as. Primary = the layout
     * language (GNU counts as English); the long-press flip switches to the pair's other language —
     * English, or Czech when the primary already is English.
     */
    fun resolveLanguage(settings: KeyboardSettings): String {
        if (settings.voiceAutoDetect) return "auto"
        val layoutLang = languageManager.currentLayoutLanguage.value.substringBefore("-")
        val primary = if (layoutLang == "gnu") "en" else layoutLang
        val alternate = if (primary == "en") "cs" else "en"
        return if (settings.voiceUseAlternate) alternate else primary
    }

    /**
     * The languages this keyboard has layouts switched on for, as Whisper codes (GNU counts as English) —
     * what a recording of unknown language is taken to be one of.
     */
    fun keyboardLanguages(): List<String> =
        languageManager.activeLanguages.value
            .map { it.substringBefore("-").lowercase() }
            .map { if (it == "gnu") "en" else it }
            .filter { it in Recognizer.LANGUAGES }
            .distinct()
            .ifEmpty { listOf("en") }

    /** Start recording. No-op unless idle. */
    fun startListening(settings: KeyboardSettings, listener: Listener) {
        // One engine, one serial queue: a mic press during a walk-capture decode would interleave two
        // sentences in the same callback, so the mic waits for the page rather than racing it.
        if (_state.value != State.IDLE || batchPending != null) return
        mainHandler.removeCallbacks(unloadRunnable)
        this.listener = listener
        requestedLanguage = resolveLanguage(settings)
        requestedAction =
            if (settings.voiceTranslate) Recognizer.ACTION_TRANSLATE else Recognizer.ACTION_TRANSCRIBE
        continuousActive = settings.voiceContinuous && settings.voiceAutoStop
        stopRequested = false
        beepsEnabled = settings.voiceBeeps
        beepVolumePercent = settings.voiceBeepVolume
        endSignalled = false
        val myGeneration = generation
        ensureRecognizer()
        val newRecorder: VoiceRecorder
        if (continuousActive) {
            setState(State.DICTATING)
            newRecorder = VoiceRecorder(
                useVad = true,
                silenceDurationMs = settings.voiceSilenceMs,
                chunkMode = true,
                sessionEndMs = settings.voiceSessionEndMs,
                onChunk = { samples -> mainHandler.post { onChunkReady(samples, myGeneration) } },
                onFinished = { mainHandler.post { onSessionRecorderDone(myGeneration) } }
            )
        } else {
            setState(State.LISTENING)
            newRecorder = VoiceRecorder(
                useVad = settings.voiceAutoStop,
                silenceDurationMs = settings.voiceSilenceMs,
                onFinished = { samples -> mainHandler.post { onUtteranceFinished(samples, myGeneration) } }
            )
        }
        recorder = newRecorder
        if (!beepsEnabled) {
            newRecorder.start()
            return
        }
        // The start signal: two beeps, and the recorder opens only once they have sounded — so the
        // signal is never in the recording, and 白い熊 knows that what follows the second beep is heard.
        playBeeps(2)
        val open = Runnable {
            pendingStart = null
            if (myGeneration == generation && recorder === newRecorder) newRecorder.start()
        }
        pendingStart = open
        mainHandler.postDelayed(open, START_SIGNAL_MS)
    }

    /** Mic key pressed while active: single mode transcribes; continuous mode ends the session. */
    fun finishListening() {
        val active = _state.value == State.LISTENING || _state.value == State.DICTATING
        if (active && recorder != null && !endSignalled) {
            // The end signal sounds at the moment the key asks for the end, not when the decode tail is
            // through — a hair late, so that the closing recorder does not catch its first beep.
            endSignalled = true
            playBeeps(3, END_SIGNAL_DELAY_MS)
        }
        val unopened = pendingStart
        if (unopened != null) {
            // Pressed again before the recorder opened: nothing was recorded, so there is nothing to decode.
            mainHandler.removeCallbacks(unopened)
            pendingStart = null
            recorder = null
            continuousActive = false
            setState(State.IDLE)
            return
        }
        if (continuousActive) stopRequested = true
        recorder?.stop()
    }

    /** Keyboard hidden / field gone: discard recording and never commit an in-flight result. */
    fun cancel() {
        generation++
        pendingStart?.let { mainHandler.removeCallbacks(it) }
        pendingStart = null
        recorder?.cancel()
        recorder = null
        pendingChunks.clear()
        inFlightSamples.clear()
        chunksInFlight = 0
        continuousActive = false
        if (_state.value != State.IDLE) setState(State.IDLE)
    }

    /** IME service teardown: stop everything and free the model's native memory immediately. */
    fun shutdown() {
        cancel()
        resolveBatch(null)
        batchDepth = 0
        mainHandler.removeCallbacks(unloadRunnable)
        unloadRecognizer()
    }

    // ---- single-utterance flow -------------------------------------------------------------------------

    private fun onUtteranceFinished(samples: FloatArray?, myGeneration: Int) {
        recorder = null
        if (myGeneration != generation) return
        if (samples == null) {
            setState(State.IDLE)
            return
        }
        setState(State.TRANSCRIBING)
        if (recognizerFailed) {
            setState(State.IDLE)
            listener?.onError()
            return
        }
        chunksInFlight++
        if (recognizerReady) {
            recognize(samples)
        } else {
            chunksInFlight--
            pendingChunks.add(samples)
        }
    }

    // ---- continuous-dictation flow ---------------------------------------------------------------------

    private fun onChunkReady(samples: FloatArray, myGeneration: Int) {
        if (myGeneration != generation) return
        if (_state.value != State.DICTATING) return
        // The sentence is captured — one beep says "keep talking". The tail chunk of a manual
        // stop skips it (the session-end triple follows right away).
        if (!stopRequested) playBeeps(1)
        if (recognizerFailed) {
            listener?.onError()
            return
        }
        if (recognizerReady) {
            chunksInFlight++
            recognize(samples)
        } else {
            pendingChunks.add(samples)
        }
    }

    private fun onSessionRecorderDone(myGeneration: Int) {
        recorder = null
        if (myGeneration != generation) return
        if (_state.value != State.DICTATING) return
        if (chunksInFlight == 0 && pendingChunks.isEmpty()) {
            finishSession()
        } else {
            // Drain the still-decoding tail before going idle.
            setState(State.TRANSCRIBING)
        }
    }

    private fun finishSession() {
        val wasContinuous = continuousActive
        continuousActive = false
        setState(State.IDLE)
        // A session that silence ended gets its triple here; one the key ended has had it already.
        if (wasContinuous && !endSignalled) playBeeps(3)
    }

    /** Short beeps, 80 ms each — under the VAD's 200 ms speech threshold, so no phantom chunk. */
    private fun playBeeps(count: Int, delayMs: Long = 0L) {
        if (!beepsEnabled || beepVolumePercent <= 0) return
        repeat(count) { i -> mainHandler.postDelayed({ playOneBeep() }, delayMs + i * BEEP_SPACING_MS) }
    }

    /**
     * A generated sine blip on an [AudioTrack] with explicit USAGE_MEDIA attributes — proper media
     * routing and volume. (ToneGenerator's stream request is rerouted by some OEMs, EMUI included.)
     */
    private fun playOneBeep() {
        try {
            val pcm = beepPcm?.takeIf { beepPcmVolume == beepVolumePercent }
                ?: buildBeepPcm(beepVolumePercent).also {
                    beepPcm = it
                    beepPcmVolume = beepVolumePercent
                }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(BEEP_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            mainHandler.postDelayed({
                try {
                    track.release()
                } catch (_: Exception) {
                }
            }, BEEP_MS + 120L)
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "VoiceInputController",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "playOneBeep")
            )
        }
    }

    /**
     * 1 kHz sine, 5 ms fade ramps against clicks. [volumePercent] scales the amplitude; 100 is the level
     * every build before the slider had (0.6 of full scale), and media volume does the rest.
     */
    private fun buildBeepPcm(volumePercent: Int): ShortArray {
        val level = BEEP_FULL_LEVEL * volumePercent.coerceIn(0, 100) / 100.0
        val n = BEEP_SAMPLE_RATE * BEEP_MS / 1000
        val ramp = BEEP_SAMPLE_RATE * 5 / 1000
        return ShortArray(n) { i ->
            val envelope = when {
                i < ramp -> i / ramp.toFloat()
                i > n - ramp -> (n - i) / ramp.toFloat()
                else -> 1f
            }
            (kotlin.math.sin(2.0 * Math.PI * BEEP_HZ * i / BEEP_SAMPLE_RATE) * envelope * level * Short.MAX_VALUE)
                .toInt().toShort()
        }
    }

    // ---- batch decode: the walk-capture inbox ----------------------------------------------------------

    /** Open decode runs: while any is open the idle unload is held off, so a page of clips loads once. */
    private var batchDepth = 0

    /** The decode in flight, if any: bumped on every resolve so a late or cancelled answer cannot land. */
    private var batchToken = 0
    private var batchPending: ((VoiceTranscript?) -> Unit)? = null
    private var batchSamples: FloatArray? = null

    /** Submitted before the engine finished loading — handed over by [flushQueuedBatch]. */
    private var batchQueued: Pair<FloatArray, String>? = null

    /** The decode in flight asks for phrase marks (a memo's piece); dictation and the capture page do not. */
    private var batchTimestamps = false

    /** The marks of the result about to arrive — written and read on the recogniser's thread only. */
    private var arrivingSegments: List<VoiceTranscript.Segment>? = null

    /** What "auto" may choose among in the decode in flight; null = everything the model knows. */
    private var batchAutoLanguages: List<String>? = null

    /** How sure the result about to arrive was of its language — set by the recogniser's thread. */
    @Volatile
    private var arrivingLanguageConfidence: Float? = null

    private val batchTimeout = Runnable { resolveBatch(null) }

    /** True while the microphone or a batch decode holds the engine. */
    val busy: Boolean get() = _state.value != State.IDLE || batchPending != null

    /**
     * Whether the engine is loaded and can decode now. The first decode of a run includes loading hundreds
     * of megabytes of ONNX, which is seconds of apparent silence — the walk-capture page watches this so it
     * can say "loading the speech model" instead of looking stuck.
     */
    val engineReady: Boolean get() = recognizerReady

    /** The engine could not be loaded at all (a missing or unreadable model set). */
    val engineFailed: Boolean get() = recognizerFailed

    /**
     * Open a decode run: load the engine and hold the 60 s idle unload off until [endBatch], so twenty
     * captured sentences do not reload hundreds of megabytes of ONNX between them.
     */
    fun beginBatch() {
        batchDepth++
        mainHandler.removeCallbacks(unloadRunnable)
        ensureRecognizer()
    }

    /** Close a decode run: the engine goes back to unloading itself after the idle minute. */
    fun endBatch() {
        batchDepth = (batchDepth - 1).coerceAtLeast(0)
        if (batchDepth == 0 && _state.value == State.IDLE) {
            mainHandler.postDelayed(unloadRunnable, UNLOAD_AFTER_IDLE_MS)
        }
    }

    /**
     * Decode audio we already hold — [samples] is 16 kHz mono float, peak-normalised, exactly what the
     * recorder produces — as [language]. Null when the engine is unavailable, the microphone has it, or the
     * decode came back empty. No recorder, no [Listener], no state change: the mic state machine's
     * watchdogs are about a live recording and have nothing to say about a file.
     */
    suspend fun transcribeSamples(
        samples: FloatArray,
        language: String,
        timestamps: Boolean = false,
        autoLanguages: List<String>? = null
    ): VoiceTranscript? =
        withContext(Dispatchers.Main) {
            if (samples.isEmpty() || _state.value != State.IDLE || batchPending != null) {
                return@withContext null
            }
            batchTimestamps = timestamps
            batchAutoLanguages = autoLanguages
            ensureRecognizer()
            if (recognizerFailed) return@withContext null
            suspendCancellableCoroutine { continuation ->
                val token = ++batchToken
                batchSamples = samples
                batchPending = { transcript -> if (continuation.isActive) continuation.resume(transcript) }
                // A decode that never answers must not hang the page: the engine's own queue is serial and a
                // 28 s clip is seconds of work, so minutes without an answer is a wedge.
                mainHandler.postDelayed(batchTimeout, BATCH_TIMEOUT_MS)
                continuation.invokeOnCancellation {
                    mainHandler.post { if (token == batchToken) resolveBatch(null) }
                }
                if (recognizerReady) submitBatch(samples, language) else batchQueued = samples to language
            }
        }

    private fun submitBatch(samples: FloatArray, language: String) {
        val engine = recognizer
        if (engine == null) {
            resolveBatch(null)
            return
        }
        // Only a file's decode is narrowed: what "auto" may choose among is set for this one decode and
        // taken back when it answers, so dictation detects as it always has.
        engine.setAutoLanguages(batchAutoLanguages?.toTypedArray())
        if (batchTimestamps) {
            engine.recognizeWithTimestamps(samples, BEAM_SIZE, language)
        } else {
            engine.recognize(samples, BEAM_SIZE, language, Recognizer.ACTION_TRANSCRIBE)
        }
    }

    private fun flushQueuedBatch() {
        val queued = batchQueued ?: return
        batchQueued = null
        submitBatch(queued.first, queued.second)
    }

    /** Hand [transcript] to a waiting decode; false when there was none (the mic path owns the result). */
    private fun resolveBatch(transcript: VoiceTranscript?): Boolean {
        val resolve = batchPending ?: return false
        batchPending = null
        batchQueued = null
        batchSamples = null
        batchToken++
        mainHandler.removeCallbacks(batchTimeout)
        recognizer?.setAutoLanguages(null)
        arrivingLanguageConfidence = null
        resolve(transcript)
        return true
    }

    // ---- shared ----------------------------------------------------------------------------------------

    private fun recognize(samples: FloatArray) {
        val engine = recognizer ?: return
        inFlightSamples.addLast(samples)
        engine.recognize(samples, BEAM_SIZE, requestedLanguage, requestedAction)
    }

    private fun flushPendingChunks() {
        while (pendingChunks.isNotEmpty()) {
            chunksInFlight++
            recognize(pendingChunks.poll())
        }
    }

    private fun ensureRecognizer() {
        if (recognizer != null) return
        recognizerFailed = false
        recognizer = Recognizer(
            context,
            false,
            object : NeuralNetworkApi.InitListener {
                override fun onInitializationFinished() {
                    mainHandler.post {
                        recognizerReady = true
                        if (_state.value != State.IDLE) flushPendingChunks()
                        flushQueuedBatch()
                    }
                }

                override fun onError(reasons: IntArray?, value: Long) {
                    ErrorLogger.logException(
                        component = "VoiceInputController",
                        severity = ErrorLogger.Severity.HIGH,
                        exception = RuntimeException("Recognizer init failed"),
                        context = mapOf("reasons" to (reasons?.joinToString() ?: "?"))
                    )
                    mainHandler.post {
                        recognizerFailed = true
                        recognizer = null
                        resolveBatch(null)
                        pendingChunks.clear()
                        inFlightSamples.clear()
                        chunksInFlight = 0
                        recorder?.cancel()
                        recorder = null
                        if (_state.value != State.IDLE) {
                            continuousActive = false
                            setState(State.IDLE)
                            listener?.onError()
                        }
                    }
                }
            }
        ).also { r ->
            r.setLogitBias(vocabularyBias)
            r.addCallback(object : RecognizerListener {
                override fun onSpeechRecognizedResult(
                    text: String?,
                    languageCode: String?,
                    confidenceScore: Double,
                    isFinal: Boolean
                ) {
                    val myGeneration = generation
                    mainHandler.post { onRecognized(text, languageCode, null, null, myGeneration) }
                }

                override fun onSpeechRecognizedWords(
                    text: String?,
                    languageCode: String?,
                    confidenceScore: Double,
                    isFinal: Boolean,
                    words: Array<String>?,
                    wordConfidences: FloatArray?
                ) {
                    val myGeneration = generation
                    val segments = arrivingSegments
                    arrivingSegments = null
                    val sure = arrivingLanguageConfidence
                    arrivingLanguageConfidence = null
                    mainHandler.post {
                        onRecognized(text, languageCode, words?.toList(), wordConfidences, myGeneration, segments, sure)
                    }
                }

                override fun onSpeechRecognizedLanguage(languageCode: String?, confidence: Float) {
                    arrivingLanguageConfidence = confidence
                }

                override fun onSpeechRecognizedSegments(startMs: IntArray, endMs: IntArray, wordCounts: IntArray) {
                    arrivingSegments = startMs.indices.map {
                        VoiceTranscript.Segment(startMs[it], endMs[it], wordCounts[it])
                    }
                }

                override fun onError(reasons: IntArray?, value: Long) {
                    ErrorLogger.logException(
                        component = "VoiceInputController",
                        severity = ErrorLogger.Severity.HIGH,
                        exception = RuntimeException("Recognition failed"),
                        context = mapOf("reasons" to (reasons?.joinToString() ?: "?"))
                    )
                    val myGeneration = generation
                    mainHandler.post { onChunkFailed(myGeneration) }
                }
            })
        }
    }

    private fun onRecognized(
        text: String?,
        languageCode: String?,
        words: List<String>?,
        wordConfidences: FloatArray?,
        myGeneration: Int,
        segments: List<VoiceTranscript.Segment>? = null,
        languageConfidence: Float? = null
    ) {
        val cleaned = text?.trim().orEmpty()
        val usable = cleaned.isNotEmpty() && cleaned != Recognizer.UNDEFINED_TEXT
        // A batch decode carries no generation and no state — it is a file, not a recording — so it is
        // answered here, before the microphone path's own bookkeeping.
        if (batchPending != null) {
            val batch = batchSamples
            resolveBatch(
                if (usable) {
                    VoiceTranscript(cleaned, languageCode, words, wordConfidences, batch, segments, languageConfidence)
                } else {
                    null
                }
            )
            return
        }
        if (myGeneration != generation) return
        if (_state.value == State.IDLE) return
        chunksInFlight = (chunksInFlight - 1).coerceAtLeast(0)
        val samples = inFlightSamples.pollFirst()
        if (usable) {
            listener?.onResult(VoiceTranscript(cleaned, languageCode, words, wordConfidences, samples))
        } else if (!continuousActive) {
            listener?.onError()
        }
        maybeFinishAfterDecode()
    }

    private fun onChunkFailed(myGeneration: Int) {
        if (resolveBatch(null)) return
        if (myGeneration != generation) return
        if (_state.value == State.IDLE) return
        chunksInFlight = (chunksInFlight - 1).coerceAtLeast(0)
        inFlightSamples.pollFirst()
        listener?.onError()
        maybeFinishAfterDecode()
    }

    /** After each decode: a single utterance is done; a continuous tail ends when drained. */
    private fun maybeFinishAfterDecode() {
        if (_state.value == State.TRANSCRIBING && chunksInFlight == 0 && pendingChunks.isEmpty()) {
            finishSession()
        }
    }

    private fun unloadRecognizer() {
        if (_state.value != State.IDLE) return
        if (batchDepth > 0 || batchPending != null) return
        recognizer?.destroy()
        recognizer = null
        recognizerReady = false
        recognizerFailed = false
        pendingChunks.clear()
        inFlightSamples.clear()
        chunksInFlight = 0
    }

    private fun onStateTimeout() {
        ErrorLogger.logException(
            component = "VoiceInputController",
            severity = ErrorLogger.Severity.HIGH,
            exception = RuntimeException("Voice state watchdog fired"),
            context = mapOf("state" to _state.value.name, "inFlight" to chunksInFlight.toString())
        )
        when (_state.value) {
            State.LISTENING, State.DICTATING -> {
                recorder?.cancel()
                recorder = null
                pendingChunks.clear()
                inFlightSamples.clear()
                chunksInFlight = 0
                continuousActive = false
                setState(State.IDLE)
                listener?.onError()
            }
            State.TRANSCRIBING -> {
                pendingChunks.clear()
                inFlightSamples.clear()
                chunksInFlight = 0
                continuousActive = false
                setState(State.IDLE)
                listener?.onError()
            }
            State.IDLE -> Unit
        }
    }

    private fun setState(state: State) {
        _state.value = state
        listener?.onStateChanged(state)
        // The resident sessions hold hundreds of MB of native memory — drop them after an idle
        // minute; the next mic press reloads (the load overlaps the user speaking).
        mainHandler.removeCallbacks(unloadRunnable)
        if (state == State.IDLE) mainHandler.postDelayed(unloadRunnable, UNLOAD_AFTER_IDLE_MS)
        // No state may silently stick: the single-mode recorder hard-caps at 30 s, a dictation
        // session at 5 min, and a decode tail stays well under its bound — anything longer is a
        // wedge, self-heal it.
        mainHandler.removeCallbacks(stateWatchdog)
        when (state) {
            State.LISTENING -> mainHandler.postDelayed(stateWatchdog, LISTENING_TIMEOUT_MS)
            State.DICTATING -> mainHandler.postDelayed(stateWatchdog, DICTATING_TIMEOUT_MS)
            State.TRANSCRIBING -> mainHandler.postDelayed(stateWatchdog, TRANSCRIBING_TIMEOUT_MS)
            State.IDLE -> Unit
        }
    }

    companion object {
        private const val BEAM_SIZE = 1
        private const val UNLOAD_AFTER_IDLE_MS = 60_000L
        private const val LISTENING_TIMEOUT_MS = 40_000L
        private const val DICTATING_TIMEOUT_MS = 6 * 60_000L
        private const val TRANSCRIBING_TIMEOUT_MS = 45_000L

        /** A file decode that has not answered in two minutes is wedged, not slow. */
        private const val BATCH_TIMEOUT_MS = 120_000L
        private const val BEEP_SAMPLE_RATE = 22050
        private const val BEEP_HZ = 1000
        private const val BEEP_MS = 80
        private const val BEEP_SPACING_MS = 160L
        private const val BEEP_FULL_LEVEL = 0.6

        /** Two beeps (160 ms apart, 80 ms each) and the output latency, before the recorder opens. */
        private const val START_SIGNAL_MS = 360L
        private const val END_SIGNAL_DELAY_MS = 60L
    }
}
