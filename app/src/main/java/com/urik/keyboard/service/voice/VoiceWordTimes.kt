package com.urik.keyboard.service.voice

/**
 * Where the words of a piece lie in time, as well as it can be known without the recogniser's help.
 *
 * The recogniser marks phrases, not words — and what its decoder believes about time in the middle of a
 * phrase is worthless (measured, 1.3.2: the probability it gives any time mark between two words is about
 * one in ten thousand, and the mark it would choose is a round number unrelated to the audio). What IS
 * measured is where somebody was speaking: the detector's verdict on every 30 ms frame. So the words are
 * laid over the stretches of speech only, never over a pause, and where a pause falls close to a boundary
 * between two words that boundary IS the pause — the word before ends where the speech stops, the word
 * after begins where it starts again.
 *
 * No Android, no I/O: every rule is a unit test.
 */
object VoiceWordTimes {
    /** A stretch of speech, in milliseconds of the file. */
    data class Island(val startMs: Long, val endMs: Long) {
        val length: Long get() = endMs - startMs
    }

    /** Silence shorter than this is the gap inside a word (a stop consonant), not a pause between words. */
    const val MIN_PAUSE_MS = 150L

    /**
     * Speech shorter than this, standing alone, is not a word. Every memo of 自由作業盤 begins with the
     * microphone's own thump — 90 ms that the detector takes for speech (measured on three memos, the same
     * sound in each) — and the first word must not be laid on it.
     */
    const val MIN_ISLAND_MS = 120L

    /** A pause claims a word boundary no further from it than this, measured in speaking time. */
    const val SNAP_MS = 350L

    /** … or than this share of the piece's speaking time, whichever is more. */
    private const val SNAP_SHARE = 0.2

    /** A boundary after a word that ends in punctuation is that much likelier to be the pause. */
    private const val PUNCTUATION_PULL = 0.6

    /** A phrase mark is moved onto a pause no further from it than this. */
    const val MARK_SNAP_MS = 500L

    /**
     * The stretches of speech between [fromMs] and [toMs], given the detector's verdict per frame of
     * [frameMs] from the start of the file. Empty where nobody spoke, or where there are no verdicts.
     */
    fun islands(speech: BooleanArray?, frameMs: Int, fromMs: Long, toMs: Long): List<Island> {
        if (speech == null || frameMs <= 0 || toMs <= fromMs) return emptyList()
        val first = (fromMs / frameMs).toInt().coerceAtLeast(0)
        val last = ((toMs + frameMs - 1) / frameMs).toInt().coerceAtMost(speech.size)
        val runs = ArrayList<Island>()
        var runFrom = -1
        for (i in first..last) {
            val speaking = i < last && speech[i]
            if (speaking && runFrom < 0) runFrom = i
            if (!speaking && runFrom >= 0) {
                val start = (runFrom.toLong() * frameMs).coerceAtLeast(fromMs)
                val end = (i.toLong() * frameMs).coerceAtMost(toMs)
                if (end > start) runs.add(Island(start, end))
                runFrom = -1
            }
        }
        // A short silence joins its neighbours; what is then still a click is dropped.
        val joined = ArrayList<Island>()
        for (run in runs) {
            val before = joined.lastOrNull()
            if (before != null && run.startMs - before.endMs < MIN_PAUSE_MS) {
                joined[joined.lastIndex] = Island(before.startMs, run.endMs)
            } else {
                joined.add(run)
            }
        }
        return joined.filter { it.length >= MIN_ISLAND_MS }
    }

    /**
     * [texts], in order, placed between [fromMs] and [toMs]: never overlapping, each inside the span.
     * With [islands] the words lie on the speech; without, they share the span by their weights as before.
     */
    fun place(fromMs: Long, toMs: Long, texts: List<String>, islands: List<Island>): List<Pair<Long, Long>> {
        if (texts.isEmpty()) return emptyList()
        val weights = texts.map(::weightOf)
        if (islands.isEmpty()) return share(fromMs, toMs, weights)
        if (islands.size == 1) return share(islands[0].startMs, islands[0].endMs, weights)

        val spoken = islands.sumOf { it.length }
        // Each word boundary, and each pause, as a point in speaking time (the pauses taken out).
        val total = weights.sum().toLong()
        val boundaries = LongArray(texts.size - 1)
        var done = 0L
        for (k in boundaries.indices) {
            done += weights[k]
            boundaries[k] = spoken * done / total
        }
        val pauses = LongArray(islands.size - 1)
        var passed = 0L
        for (m in pauses.indices) {
            passed += islands[m].length
            pauses[m] = passed
        }
        val reach = maxOf(SNAP_MS, (spoken * SNAP_SHARE).toLong())

        // Which boundary each pause is: the nearest first, never crossing one another.
        class Match(val pause: Int, val boundary: Int, val cost: Double)
        val candidates = ArrayList<Match>()
        for (m in pauses.indices) {
            for (k in boundaries.indices) {
                val distance = kotlin.math.abs(boundaries[k] - pauses[m])
                if (distance > reach) continue
                val pull = if (endsPhrase(texts[k])) PUNCTUATION_PULL else 1.0
                candidates.add(Match(m, k, distance * pull))
            }
        }
        candidates.sortBy { it.cost }
        val boundaryOfPause = IntArray(pauses.size) { -1 }
        val taken = BooleanArray(boundaries.size)
        for (c in candidates) {
            if (boundaryOfPause[c.pause] >= 0 || taken[c.boundary]) continue
            val crosses = pauses.indices.any { m ->
                val k = boundaryOfPause[m]
                k >= 0 && ((m < c.pause && k > c.boundary) || (m > c.pause && k < c.boundary))
            }
            if (crosses) continue
            boundaryOfPause[c.pause] = c.boundary
            taken[c.boundary] = true
        }

        // Between two claimed pauses lies a run of words and a run of islands: the words share the run's
        // speech. A pause nobody claimed lies inside a word, which then simply spans it.
        val out = ArrayList<Pair<Long, Long>>(texts.size)
        var wordFrom = 0
        var islandFrom = 0
        for (m in 0..pauses.size) {
            val closes = m == pauses.size || boundaryOfPause[m] >= 0
            if (!closes) continue
            val wordTo = if (m == pauses.size) texts.size else boundaryOfPause[m] + 1
            out.addAll(overSpeech(islands.subList(islandFrom, m + 1), weights.subList(wordFrom, wordTo)))
            wordFrom = wordTo
            islandFrom = m + 1
        }
        return out
    }

    /**
     * The phrase spans of one cut with their inner marks moved onto the pauses: where one phrase ends and
     * the next begins within [MARK_SNAP_MS] of a pause, the first ends where the speech stops and the next
     * begins where it starts again. The recogniser's marks are coarse; a pause is exact.
     */
    fun snapMarks(spans: List<Pair<Long, Long>>, islands: List<Island>): List<Pair<Long, Long>> {
        if (spans.size < 2 || islands.size < 2) return spans
        val out = spans.toMutableList()
        for (i in 0 until out.lastIndex) {
            val mark = (out[i].second + out[i + 1].first) / 2
            var best = -1
            var bestDistance = Long.MAX_VALUE
            for (m in 0 until islands.lastIndex) {
                val from = islands[m].endMs
                val to = islands[m + 1].startMs
                val distance = when {
                    mark < from -> from - mark
                    mark > to -> mark - to
                    else -> 0L
                }
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = m
                }
            }
            if (best < 0 || bestDistance > MARK_SNAP_MS) continue
            val end = islands[best].endMs
            val start = islands[best + 1].startMs
            // Never past the phrase's own other edge: a mark is moved, a phrase is not turned inside out.
            if (end < out[i].first || start > out[i + 1].second) continue
            out[i] = out[i].first to end
            out[i + 1] = start to out[i + 1].second
        }
        return out
    }

    /** How long a word takes to say, roughly: a kanji is about two kana, everything else one letter. */
    fun weightOf(text: String): Int {
        var weight = 0
        for (c in text) weight += if (isKanji(c)) 2 else 1
        return weight.coerceAtLeast(1)
    }

    private fun isKanji(c: Char): Boolean = c in '\u4E00'..'\u9FFF' || c in '\u3400'..'\u4DBF' || c == '々'

    private fun endsPhrase(text: String): Boolean = text.lastOrNull()?.let { it in PHRASE_ENDS } == true

    private const val PHRASE_ENDS = ",.;:!?…、。！？"

    /** [fromMs]–[toMs] divided by [weights]: contiguous, in order, the last ending exactly at [toMs]. */
    private fun share(fromMs: Long, toMs: Long, weights: List<Int>): List<Pair<Long, Long>> {
        val total = weights.sum().toLong()
        val span = (toMs - fromMs).coerceAtLeast(0L)
        val out = ArrayList<Pair<Long, Long>>(weights.size)
        var done = 0L
        var start = fromMs
        weights.forEachIndexed { i, w ->
            done += w
            val end = if (i == weights.lastIndex) fromMs + span else fromMs + span * done / total
            out.add(start to end)
            start = end
        }
        return out
    }

    /** Words sharing the speech of [islands]: laid out in speaking time, then put back into the file's. */
    private fun overSpeech(islands: List<Island>, weights: List<Int>): List<Pair<Long, Long>> {
        if (weights.isEmpty()) return emptyList()
        if (islands.size == 1) return share(islands[0].startMs, islands[0].endMs, weights)
        val spoken = islands.sumOf { it.length }
        fun inFile(at: Long): Long {
            var left = at
            for (island in islands) {
                if (left < island.length) return island.startMs + left
                left -= island.length
            }
            return islands.last().endMs
        }
        return share(0L, spoken, weights).mapIndexed { i, (from, to) ->
            val start = if (i == 0) islands.first().startMs else inFile(from)
            val end = if (i == weights.lastIndex) islands.last().endMs else inFile(to)
            start to maxOf(start, end)
        }
    }
}
