package com.urik.keyboard.service.voice

import org.json.JSONArray
import org.json.JSONObject

/**
 * A recording somebody else made — a voice memo of 自由作業盤 — transcribed here and corrected word by word
 * from the outside (白い熊 MPV 拡張), over the automation door's four `voice_*` methods. The contract is
 * `sister-app-contract-kxkb-voice-transcribe.md` in the 自由作業盤 repository.
 *
 * This file is the memo itself and every operation on its words: no Android, no I/O, no engine — so each
 * rule of the contract is a unit test. [com.urik.keyboard.data.VoiceMemoStore] keeps it on disk,
 * [VoiceMemoTranscriber] decodes it and teaches the corpus.
 *
 * **This keyboard owns the text.** A caller never rebuilds it from the words: [text] is the one place that
 * knows a Japanese sentence has no spaces.
 */
class VoiceMemo(
    val id: String,
    var name: String,
    /** The dictation language; "auto" until the first piece is decoded, then what the engine heard. */
    var language: String,
    /** Identity, first key: where the file lay, how long it was and when it was last written. */
    var sourcePath: String?,
    var sourceSize: Long,
    var sourceMtime: Long,
    /** Identity, the fallback: the SHA-256 of the file's bytes, lower-case hex. */
    val sha256: String,
    val createdAt: Long
) {
    var state: State = State.QUEUED
    var error: String? = null

    /** How sure the recogniser was of a [language] it detected itself, 0–1; null where it was given. */
    var languageConfidence: Float? = null

    /** Rises with every correction; an operation carrying an older one is refused as stale. */
    var revision: Int = 0

    /**
     * The memo is confirmed as it stands: true from `voice_accept` until its text is next CHANGED — a new
     * text for a word, a split, a merge, an insert, a delete. Confirming a word changes nothing and leaves
     * it; decoding again clears it.
     */
    var reviewed: Boolean = false

    /** The cut plan: the stretches of at most 28 s, cut at pauses, that the engine decodes one by one. */
    val cuts: MutableList<Piece> = mutableListOf()

    /** True once the plan is made — a recording of silence has a plan with no cuts in it. */
    var planned: Boolean = false

    /** How many cuts are decoded; a job that the process died under goes on from here. */
    var decodedCuts: Int = 0

    /**
     * The pieces the contract speaks of, exact: the phrases the recogniser marked inside each cut, a few
     * seconds long — or the whole cut where it marked none. They appear as the cuts are decoded.
     */
    val pieces: MutableList<Piece> = mutableListOf()
    val words: MutableList<Word> = mutableListOf()
    private var nextWordId: Int = 1

    enum class State(val tag: String) {
        QUEUED("queued"),
        DECODING("decoding"),
        DONE("done"),
        FAILED("failed");

        companion object {
            fun of(tag: String?): State = entries.firstOrNull { it.tag == tag } ?: FAILED
        }
    }

    class Piece(val startMs: Long, val endMs: Long)

    class Word(
        /** Stable for the life of the memo; a split gives two new ones, a merge one. */
        val id: String,
        var text: String,
        /** As the recogniser gave it — a run of words for a merged one, empty for an inserted one. */
        val recognized: String,
        val confidence: Float?,
        /** What the judge made of it at decode time: `none`, `low_confidence` or `unknown_word`. */
        var suspect: String,
        var alternatives: List<String>,
        val piece: Int,
        var startMs: Long,
        var endMs: Long,
        var timing: String
    ) {
        /** Replaced at decode by an earlier correction of the same recognition, and not touched since. */
        var replaced: Boolean = false
        var corrected: Boolean = false

        /** Put in by hand: teaches nothing as a correction, counts as vocabulary on acceptance. */
        var inserted: Boolean = false

        val mark: String
            get() = when {
                corrected -> MARK_CORRECTED
                replaced -> MARK_REPLACED
                else -> suspect
            }
    }

    /** One thing an operation taught: the recogniser heard [recognized], and it reads [corrected]. */
    data class Lesson(
        val wordIndex: Int,
        val recognized: String,
        val corrected: String,
        val confidence: Float?,
        val reason: String?
    )

    /** What an operation answers: null [error] and the lessons to store, or the contract's error word. */
    class Outcome(val error: String?, val lessons: List<Lesson> = emptyList())

    val progress: Int
        get() = when {
            state == State.DONE -> 100
            !planned || cuts.isEmpty() -> 0
            else -> (decodedCuts * 100 / cuts.size).coerceIn(0, 99)
        }

    /** The memo as it reads now. Japanese has no spaces between its words; everything else has one. */
    fun text(): String = words.joinToString(if (spaceless) "" else " ") { it.text }

    private val spaceless: Boolean get() = language.substringBefore("-") == "ja"

    // ---- decoding ----------------------------------------------------------------------------------

    /** One decoded word of a piece, before it has an id and a place in time. */
    class Heard(
        val text: String,
        val recognized: String,
        val confidence: Float?,
        val suspect: String,
        val alternatives: List<String>,
        val replaced: Boolean,
        /** Which of the cut's phrases the word belongs to (0 where the cut has no phrase marks). */
        val phrase: Int = 0
    )

    /**
     * The words of cut [cutIndex], in order, and the phrases the recogniser marked in it: [phrases] are
     * (start, end) in milliseconds from the start of the CUT, -1 where a mark is missing; null or empty
     * makes the whole cut one piece. Each phrase that holds a word becomes a piece. The words' times are
     * **estimated** — the recogniser gives no word times — but not blindly: [speech] is the detector's
     * verdict on every frame of [frameMs] of the file, and with it the words lie on the stretches of speech
     * and break at the pauses ([VoiceWordTimes]). Without it they share the piece by their lengths.
     */
    fun addCut(
        cutIndex: Int,
        heard: List<Heard>,
        phrases: List<Pair<Int, Int>>? = null,
        speech: BooleanArray? = null,
        frameMs: Int = 0
    ) {
        val cut = cuts[cutIndex]
        val spans = VoiceWordTimes.snapMarks(
            phraseSpans(cut, phrases),
            VoiceWordTimes.islands(speech, frameMs, cut.startMs, cut.endMs)
        )
        val byPhrase = heard.groupBy { it.phrase.coerceIn(0, spans.lastIndex) }
        for (p in spans.indices) {
            val group = byPhrase[p] ?: continue
            val pieceIndex = pieces.size
            pieces.add(Piece(spans[p].first, spans[p].second))
            val times = VoiceWordTimes.place(
                spans[p].first,
                spans[p].second,
                group.map { it.text },
                VoiceWordTimes.islands(speech, frameMs, spans[p].first, spans[p].second)
            )
            group.forEachIndexed { i, h ->
                words.add(
                    Word(
                        id = newId(),
                        text = h.text,
                        recognized = h.recognized,
                        confidence = h.confidence,
                        suspect = h.suspect,
                        alternatives = h.alternatives,
                        piece = pieceIndex,
                        startMs = times[i].first,
                        endMs = times[i].second,
                        timing = TIMING_ESTIMATED
                    ).apply { replaced = h.replaced }
                )
            }
        }
        decodedCuts = cutIndex + 1
    }

    /**
     * The phrases as spans of the file: inside the cut, in order, never overlapping. A missing start is
     * the end of the phrase before (or the cut's start), a missing end the start of the phrase after (or
     * the cut's end) — the recogniser leaves the last mark out when the speech runs to the end.
     */
    private fun phraseSpans(cut: Piece, phrases: List<Pair<Int, Int>>?): List<Pair<Long, Long>> {
        if (phrases.isNullOrEmpty()) return listOf(cut.startMs to cut.endMs)
        val out = ArrayList<Pair<Long, Long>>(phrases.size)
        var floor = cut.startMs
        phrases.forEachIndexed { i, (from, to) ->
            val start = (if (from >= 0) cut.startMs + from else floor).coerceIn(floor, cut.endMs)
            val nextStart = phrases.getOrNull(i + 1)?.first?.takeIf { it >= 0 }?.let { cut.startMs + it }
            val end = (if (to >= 0) cut.startMs + to else nextStart ?: cut.endMs).coerceIn(start, cut.endMs)
            out.add(start to end)
            floor = end
        }
        return out
    }

    /**
     * `voice_transcribe` with `again`: the memo is to be decoded once more, from the start, as [newLanguage].
     * Its words, its pieces and its acceptance go; its id, its recording and what its corrections already
     * taught the corpus stay. The revision goes ON rising and word ids are never used twice, so a caller
     * still holding the old words is refused as stale rather than answered about words that are gone.
     */
    fun restart(newLanguage: String) {
        cuts.clear()
        pieces.clear()
        words.clear()
        planned = false
        decodedCuts = 0
        reviewed = false
        error = null
        language = newLanguage
        languageConfidence = null
        state = State.QUEUED
        revision++
    }

    // ---- the operations of `voice_correct` ---------------------------------------------------------

    /**
     * A correction of one word; unchanged text is a confirmation. A word an earlier correction had
     * replaced, confirmed as it stands, is that correction made once more.
     */
    fun replace(wordId: String, newText: String): Outcome {
        val index = indexOf(wordId) ?: return Outcome(ERR_UNKNOWN_WORD)
        val text = newText.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return Outcome(ERR_BAD_TEXT)
        val word = words[index]
        val lesson = lessonFor(index, word, text)
        if (text != word.text) {
            word.text = text
            word.corrected = true
            word.replaced = false
            reviewed = false
        } else {
            settle(word)
        }
        revision++
        return Outcome(null, listOfNotNull(lesson))
    }

    /**
     * One word that is really two: [newText] holds them, a space between. [boundaryMs] is where the second
     * begins, as the playhead proposes it — clamped into the word's own span, and then the boundary is one
     * 白い熊 set; without it the span is divided by the two lengths and stays as trustworthy as it was.
     */
    fun split(wordId: String, newText: String, boundaryMs: Int?): Outcome {
        val index = indexOf(wordId) ?: return Outcome(ERR_UNKNOWN_WORD)
        val parts = newText.trim().split(WHITESPACE).filter { it.isNotEmpty() }
        if (parts.size != 2) return Outcome(ERR_BAD_TEXT)
        val word = words[index]
        val lesson = runLesson(index, word.recognized, parts.joinToString(" "), word)
        val cut = if (boundaryMs != null) {
            boundaryMs.toLong().coerceIn(word.startMs, word.endMs)
        } else {
            spread(word.startMs, word.endMs, parts)[0].second
        }
        val timing = if (boundaryMs != null) TIMING_SET else word.timing
        val first = child(word, parts[0], word.startMs, cut, timing)
        val second = child(word, parts[1], cut, word.endMs, timing)
        words.removeAt(index)
        words.add(index, first)
        words.add(index + 1, second)
        reviewed = false
        revision++
        return Outcome(null, listOfNotNull(lesson))
    }

    /** Two neighbouring words that are really one; [newText] absent joins the two as they stand. */
    fun merge(wordIds: List<String>, newText: String?): Outcome {
        if (wordIds.size != 2) return Outcome(ERR_UNKNOWN_WORD)
        val a = indexOf(wordIds[0]) ?: return Outcome(ERR_UNKNOWN_WORD)
        val b = indexOf(wordIds[1]) ?: return Outcome(ERR_UNKNOWN_WORD)
        val from = minOf(a, b)
        if (maxOf(a, b) != from + 1) return Outcome(ERR_NOT_ADJACENT)
        val first = words[from]
        val second = words[from + 1]
        val text = newText?.trim()?.takeIf { it.isNotEmpty() } ?: (first.text + second.text)
        if (text.any { it.isWhitespace() }) return Outcome(ERR_BAD_TEXT)
        val heard = listOf(first.recognized, second.recognized).filter { it.isNotEmpty() }.joinToString(" ")
        val lesson = runLesson(from, heard, text, first)
        val merged = Word(
            id = newId(),
            text = text,
            recognized = heard,
            confidence = listOfNotNull(first.confidence, second.confidence).minOrNull(),
            suspect = MARK_NONE,
            alternatives = emptyList(),
            piece = first.piece,
            startMs = first.startMs,
            endMs = second.endMs,
            timing = if (first.timing == second.timing) first.timing else TIMING_ESTIMATED
        ).apply { corrected = true }
        words.removeAt(from + 1)
        words[from] = merged
        reviewed = false
        revision++
        return Outcome(null, listOfNotNull(lesson))
    }

    /**
     * A word the recogniser left out, put in after [afterId] (null: before the first word). It needs a
     * place in time between its neighbours; where they leave less than [MIN_INSERT_MS] it takes up to a
     * third of each. [boundaryMs] is where it begins, clamped into that room.
     */
    fun insert(afterId: String?, newText: String, boundaryMs: Int?): Outcome {
        val after = if (afterId == null) -1 else indexOf(afterId) ?: return Outcome(ERR_UNKNOWN_WORD)
        val text = newText.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return Outcome(ERR_BAD_TEXT)
        val before = words.getOrNull(after)
        val next = words.getOrNull(after + 1)
        var from = before?.endMs ?: (next?.let { pieces.getOrNull(it.piece)?.startMs } ?: 0L)
        var to = next?.startMs ?: (before?.let { pieces.getOrNull(it.piece)?.endMs } ?: from)
        from = minOf(from, to)
        if (to - from < MIN_INSERT_MS) {
            before?.let {
                val take = minOf((it.endMs - it.startMs) / 3, MIN_INSERT_MS / 2)
                it.endMs -= take
                from = it.endMs
            }
            next?.let {
                val take = minOf((it.endMs - it.startMs) / 3, MIN_INSERT_MS / 2)
                it.startMs += take
                to = it.startMs
            }
        }
        val start = boundaryMs?.toLong()?.coerceIn(from, to) ?: from
        val word = Word(
            id = newId(),
            text = text,
            recognized = "",
            confidence = null,
            suspect = MARK_NONE,
            alternatives = emptyList(),
            piece = (before ?: next)?.piece ?: 0,
            startMs = start,
            endMs = to,
            timing = if (boundaryMs != null) TIMING_SET else TIMING_ESTIMATED
        ).apply {
            inserted = true
            corrected = true
        }
        words.add(after + 1, word)
        reviewed = false
        revision++
        return Outcome(null)
    }

    /** The word goes; nothing is learnt from it in this version. */
    fun delete(wordId: String): Outcome {
        val index = indexOf(wordId) ?: return Outcome(ERR_UNKNOWN_WORD)
        words.removeAt(index)
        reviewed = false
        revision++
        return Outcome(null)
    }

    /** A confirmation of one word as it stands. */
    fun accept(wordId: String): Outcome {
        val index = indexOf(wordId) ?: return Outcome(ERR_UNKNOWN_WORD)
        val word = words[index]
        val lesson = lessonFor(index, word, word.text)
        settle(word)
        revision++
        return Outcome(null, listOfNotNull(lesson))
    }

    /**
     * `voice_accept`: the whole memo is as 白い熊 wants it. Every suspect word still standing is confirmed,
     * every automatic replacement left standing is that correction once more, and every inserted word
     * becomes vocabulary — exactly what accepting a dictation does.
     */
    fun acceptAll(): Outcome {
        val lessons = words.mapIndexedNotNull { index, word ->
            when {
                word.inserted -> core(word.text).takeIf { it.isNotEmpty() }
                    ?.let { Lesson(index, it, it, null, null) }
                word.replaced || word.suspect != MARK_NONE -> lessonFor(index, word, word.text)
                else -> null
            }.also { if (it != null && !word.replaced && !word.corrected) settle(word) }
        }
        reviewed = true
        revision++
        return Outcome(null, lessons)
    }

    // ---- helpers -----------------------------------------------------------------------------------

    private fun indexOf(wordId: String): Int? = words.indexOfFirst { it.id == wordId }.takeIf { it >= 0 }

    private fun newId(): String = "w${nextWordId++}"

    private fun settle(word: Word) {
        word.suspect = MARK_NONE
    }

    /** What one word teaches when it comes to read [text]; an inserted word has nothing that was heard. */
    private fun lessonFor(index: Int, word: Word, text: String): Lesson? {
        if (word.inserted) return null
        val heard = if (word.recognized.any { it.isWhitespace() }) word.recognized else core(word.recognized)
        val now = core(text)
        if (heard.isEmpty() || now.isEmpty()) return null
        return Lesson(index, heard, now, word.confidence, reasonOf(word))
    }

    /** A lesson about a run of words — the recognition, or the correction, holds a space. */
    private fun runLesson(index: Int, heard: String, corrected: String, word: Word): Lesson? {
        val from = heard.split(WHITESPACE).map(::core).filter { it.isNotEmpty() }.joinToString(" ")
        val to = corrected.split(WHITESPACE).map(::core).filter { it.isNotEmpty() }.joinToString(" ")
        if (from.isEmpty() || to.isEmpty()) return null
        return Lesson(index, from, to, word.confidence, reasonOf(word))
    }

    private fun reasonOf(word: Word): String? = when (word.suspect) {
        MARK_LOW_CONFIDENCE -> SuspectReason.LOW_CONFIDENCE.name
        MARK_UNKNOWN_WORD -> SuspectReason.UNKNOWN_WORD.name
        else -> null
    }

    private fun child(parent: Word, text: String, startMs: Long, endMs: Long, timing: String) = Word(
        id = newId(),
        text = text,
        recognized = text,
        confidence = parent.confidence,
        suspect = MARK_NONE,
        alternatives = emptyList(),
        piece = parent.piece,
        startMs = startMs,
        endMs = endMs,
        timing = timing
    ).apply { corrected = true }

    // ---- JSON --------------------------------------------------------------------------------------

    /** The `words` of an answer: what the contract's section 2 names, and nothing of our own. */
    fun wordsJson(): String {
        val out = JSONArray()
        words.forEachIndexed { i, w ->
            out.put(
                JSONObject()
                    .put("id", w.id)
                    .put("i", i)
                    .put("text", w.text)
                    .put("recognized", w.recognized)
                    .put("mark", w.mark)
                    .put("confidence", w.confidence?.toDouble() ?: JSONObject.NULL)
                    .put("alternatives", JSONArray(w.alternatives))
                    .put("piece", w.piece)
                    .put("start_ms", w.startMs)
                    .put("end_ms", w.endMs)
                    .put("timing", w.timing)
            )
        }
        return out.toString()
    }

    fun piecesJson(): String {
        val out = JSONArray()
        for (p in pieces) out.put(JSONObject().put("start_ms", p.startMs).put("end_ms", p.endMs))
        return out.toString()
    }

    /** Everything, for the store. */
    fun toJson(): JSONObject {
        val wordArray = JSONArray()
        for (w in words) {
            wordArray.put(
                JSONObject()
                    .put("id", w.id)
                    .put("text", w.text)
                    .put("recognized", w.recognized)
                    .put("confidence", w.confidence?.toDouble() ?: JSONObject.NULL)
                    .put("suspect", w.suspect)
                    .put("alternatives", JSONArray(w.alternatives))
                    .put("piece", w.piece)
                    .put("start_ms", w.startMs)
                    .put("end_ms", w.endMs)
                    .put("timing", w.timing)
                    .put("replaced", w.replaced)
                    .put("corrected", w.corrected)
                    .put("inserted", w.inserted)
            )
        }
        return JSONObject()
            .put("id", id)
            .put("name", name)
            .put("language", language)
            .put("language_confidence", languageConfidence?.toDouble() ?: JSONObject.NULL)
            .put("source_path", sourcePath ?: JSONObject.NULL)
            .put("source_size", sourceSize)
            .put("source_mtime", sourceMtime)
            .put("sha256", sha256)
            .put("created_at", createdAt)
            .put("state", state.tag)
            .put("error", error ?: JSONObject.NULL)
            .put("revision", revision)
            .put("reviewed", reviewed)
            .put("planned", planned)
            .put("decoded_cuts", decodedCuts)
            .put("cuts", JSONArray().also { a -> for (c in cuts) a.put(JSONObject().put("start_ms", c.startMs).put("end_ms", c.endMs)) })
            .put("next_word_id", nextWordId)
            .put("pieces", JSONArray(piecesJson()))
            .put("words", wordArray)
    }

    companion object {
        const val MARK_NONE = "none"
        const val MARK_LOW_CONFIDENCE = "low_confidence"
        const val MARK_UNKNOWN_WORD = "unknown_word"
        const val MARK_REPLACED = "replaced"
        const val MARK_CORRECTED = "corrected"

        const val TIMING_ESTIMATED = "estimated"
        const val TIMING_SET = "set"

        const val ERR_UNKNOWN_WORD = "ERR:unknown_word"
        const val ERR_NOT_ADJACENT = "ERR:not_adjacent"
        const val ERR_BAD_TEXT = "ERR:bad_text"

        /** The least room an inserted word is given between its neighbours. */
        const val MIN_INSERT_MS = 300L

        private val WHITESPACE = Regex("\\s+")

        private fun core(word: String): String = VoiceWordJudge.coreOf(word)

        /**
         * [from]–[to] divided among [texts] in proportion to their lengths: contiguous, in order, never
         * overlapping, the last one ending exactly at [to].
         */
        fun spread(from: Long, to: Long, texts: List<String>): List<Pair<Long, Long>> {
            if (texts.isEmpty()) return emptyList()
            val weights = texts.map { it.length.coerceAtLeast(1) }
            val total = weights.sum().toLong()
            val span = (to - from).coerceAtLeast(0L)
            val out = ArrayList<Pair<Long, Long>>(texts.size)
            var done = 0L
            var start = from
            weights.forEachIndexed { i, w ->
                done += w
                val end = if (i == weights.lastIndex) from + span else from + span * done / total
                out.add(start to end)
                start = end
            }
            return out
        }

        fun fromJson(o: JSONObject): VoiceMemo {
            val memo = VoiceMemo(
                id = o.getString("id"),
                name = o.optString("name"),
                language = o.optString("language", "en"),
                sourcePath = if (o.isNull("source_path")) null else o.optString("source_path"),
                sourceSize = o.optLong("source_size"),
                sourceMtime = o.optLong("source_mtime"),
                sha256 = o.optString("sha256"),
                createdAt = o.optLong("created_at")
            )
            memo.state = State.of(o.optString("state"))
            memo.error = if (o.isNull("error")) null else o.optString("error")
            memo.languageConfidence =
                if (o.isNull("language_confidence")) null else o.optDouble("language_confidence").toFloat()
            memo.revision = o.optInt("revision")
            memo.reviewed = o.optBoolean("reviewed")
            memo.planned = o.optBoolean("planned")
            memo.decodedCuts = o.optInt("decoded_cuts")
            val cuts = o.optJSONArray("cuts")
            if (cuts != null) {
                for (i in 0 until cuts.length()) {
                    val c = cuts.getJSONObject(i)
                    memo.cuts.add(Piece(c.optLong("start_ms"), c.optLong("end_ms")))
                }
            } else if (memo.state != State.DONE) {
                // A memo of 1.3.0+001 the decode never finished: that build had no phrases, and its plan
                // cannot be carried on — the memo is planned and decoded again from the start.
                memo.planned = false
                return memo
            }
            memo.nextWordId = o.optInt("next_word_id", 1)
            val pieces = o.optJSONArray("pieces") ?: JSONArray()
            for (i in 0 until pieces.length()) {
                val p = pieces.getJSONObject(i)
                memo.pieces.add(Piece(p.optLong("start_ms"), p.optLong("end_ms")))
            }
            val words = o.optJSONArray("words") ?: JSONArray()
            for (i in 0 until words.length()) {
                val w = words.getJSONObject(i)
                val alternatives = w.optJSONArray("alternatives") ?: JSONArray()
                memo.words.add(
                    Word(
                        id = w.getString("id"),
                        text = w.optString("text"),
                        recognized = w.optString("recognized"),
                        confidence = if (w.isNull("confidence")) null else w.optDouble("confidence").toFloat(),
                        suspect = w.optString("suspect", MARK_NONE),
                        alternatives = (0 until alternatives.length()).map { alternatives.optString(it) },
                        piece = w.optInt("piece"),
                        startMs = w.optLong("start_ms"),
                        endMs = w.optLong("end_ms"),
                        timing = w.optString("timing", TIMING_ESTIMATED)
                    ).apply {
                        replaced = w.optBoolean("replaced")
                        corrected = w.optBoolean("corrected")
                        inserted = w.optBoolean("inserted")
                    }
                )
            }
            return memo
        }
    }
}
