package com.urik.keyboard.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** "it's" or "its" — the same three taps — decided by the place (白い熊, 2026-12-26). */
class ContractionRankingTest {
    private val bar = listOf(
        SpellingSuggestion("it's", 1.05, 0, "contraction"),
        SpellingSuggestion("other", 0.99, 0, "cluster"),
        SpellingSuggestion("its", 0.95, 0, "cluster")
    )

    private fun lead(
        before: String,
        pairs: Map<String, Int> = emptyMap(),
        corrections: List<Pair<String, String>> = emptyList()
    ) = ContextPeerRanker
        .rankContractions(bar, ContextPeerRanker.contextOf(before + "ith", "ith"), "en", pairs, corrections)
        .first().word

    @Test
    fun `the contraction leads where nothing speaks`() {
        assertEquals("it's", lead(""))
        assertEquals("it's", lead("I think "))
    }

    @Test
    fun `the possessive leads after a preposition, against pairs learned while it could not`() {
        assertEquals("its", lead("because of "))
        assertEquals("its", lead("because of ", pairs = mapOf("it's" to 9)))
    }

    @Test
    fun `own pairs decide where no rule does`() {
        assertEquals("its", lead("love ", pairs = mapOf("its" to 2, "it's" to 1)))
        assertEquals("it's", lead("love ", pairs = mapOf("its" to 2, "it's" to 2)))
    }

    @Test
    fun `a correction is above rules and pairs`() {
        assertEquals("it's", lead("because of ", corrections = listOf("its" to "it's")))
        assertEquals("its", lead("I think ", mapOf("it's" to 9), listOf("it's" to "its")))
    }
}
