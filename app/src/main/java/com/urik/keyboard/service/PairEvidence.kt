package com.urik.keyboard.service

/**
 * When do the learned word pairs show that a word was the wrong one of its same-tap rivals (白い熊,
 * 2026-12-30)? The word that FOLLOWS decides: it was not known when the bar chose. Each place speaks for
 * itself, from the moment it is clear and only as long as it is — nothing is switched on for a language.
 *
 * Measured on 白い熊's own pairs, 40 000 typings: [CLEAR_COUNT] and [CLEAR_RATIO] buzz about once in 400
 * words, mostly at real slips, and find a third of the slips.
 */
object PairEvidence {
    /** The right word must have stood before this following word at least this often… */
    const val CLEAR_COUNT = 8

    /** …and this many times as often as the typed word, and as any other rival. */
    const val CLEAR_RATIO = 8

    /** The typed word is at home after the word before it from this many earlier typings on. */
    private const val AT_HOME = 2

    /**
     * The rival that belongs in the place of [word], or null. [beforeNext] is how often each word stood
     * before the following one; [afterPrevious] how often each stood after the previous one. Both already
     * count the typing just made.
     */
    fun suspect(
        word: String,
        rivals: List<String>,
        beforeNext: Map<String, Int>,
        afterPrevious: Map<String, Int>
    ): String? {
        val ranked = rivals.filter { it != word }.sortedByDescending { beforeNext[it] ?: 0 }
        val right = ranked.firstOrNull() ?: return null
        val count = beforeNext[right] ?: 0
        val against = maxOf(1, beforeNext[word] ?: 0, ranked.getOrNull(1)?.let { beforeNext[it] } ?: 0)
        if (count < CLEAR_COUNT || count < CLEAR_RATIO * against) return null
        val here = afterPrevious[word] ?: 0
        if (here > AT_HOME && here >= (afterPrevious[right] ?: 0)) return null
        return right
    }
}
