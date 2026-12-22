package com.urik.keyboard.service.voice

/**
 * What a transcribed memo offers in place of one of its words (`alternatives` of the contract), best first:
 *
 * 1. what the recogniser really heard, for a word an earlier correction replaced — one tap puts it back;
 * 2. an earlier correction of this very recognition;
 * 3. for a doubtful word only (low confidence, or unknown): the words 白い熊 taught the voice corpus that
 *    lie close to it, then the dictionary's close words.
 *
 * Each is a whole replacement for the word: it carries the word's own punctuation and its capital, so a
 * caller sends it back as it is and "Helo," becomes "Hello," — not "hello".
 */
object VoiceMemoAlternatives {
    const val MAX = 5

    fun of(
        word: String,
        heard: String?,
        earlier: String?,
        vocabulary: Set<String>,
        dictionary: List<String>
    ): List<String> {
        val core = VoiceWordJudge.coreOf(word)
        if (core.isEmpty()) return listOfNotNull(heard).filter { it != word }
        val at = VoiceWordJudge.coreStartIn(word)
        val before = word.substring(0, at)
        val after = word.substring(at + core.length)
        val capital = core.first().isUpperCase()
        fun dressed(candidate: String): String {
            val cased = if (capital && candidate.first().isLowerCase()) {
                candidate.replaceFirstChar { it.uppercaseChar() }
            } else {
                candidate
            }
            return before + cased + after
        }
        val folded = core.lowercase()
        val near = vocabulary
            .filter { it.isNotEmpty() && it.none(Char::isWhitespace) && it.lowercase() != folded }
            .map { it to distance(folded, it.lowercase(), reach(folded)) }
            .filter { it.second <= reach(folded) }
            .sortedBy { it.second }
            .map { it.first }
        val out = LinkedHashSet<String>()
        heard?.let { out.add(it) }
        earlier?.takeIf { it.isNotEmpty() }?.let { out.add(dressed(it)) }
        for (candidate in near + dictionary) {
            if (candidate.isNotEmpty()) out.add(dressed(candidate))
        }
        return out.filter { it != word }.take(MAX)
    }

    /** How far a taught word may lie from what was heard: a third of its length, one at least, three at most. */
    private fun reach(word: String): Int = (word.length / 3).coerceIn(1, 3)

    /** Edit distance, given up on (as [limit] + 1) once it must exceed [limit]. */
    fun distance(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            var best = current[0]
            for (j in 1..b.length) {
                val substitution = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(substitution, previous[j] + 1, current[j - 1] + 1)
                best = minOf(best, current[j])
            }
            if (best > limit) return limit + 1
            previous = current
        }
        return previous[b.length]
    }
}
