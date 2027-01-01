package com.urik.keyboard.service

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The quotation pair, the face :@) and the bracket pairs stand at the end of the bar's line when the candidates do not all fit
 * (白い熊, 2026-12-22) — as they are written in the row, with the cursor mark between the halves.
 */
class CustomSuggestionRowPinnedTest {
    private val english = listOf("+", "-", "“…”", ":@)", "\"…\"", "(…)", "[Paste]", "[All]", "[…]", "{…}")
    private val czech = english.map { if (it == "“…”") "„…“" else it }

    @Test
    fun `the language's quotation pair, then the face, then round, then square`() {
        assertEquals(listOf("“…”", ":@)", "(…)", "[…]"), CustomSuggestionRow.pinned(english))
        assertEquals(listOf("„…“", ":@)", "(…)", "[…]"), CustomSuggestionRow.pinned(czech))
        assertEquals(listOf("「…」", "(…)"), CustomSuggestionRow.pinned(listOf("(…)", "「…」", "\"…\"")))
        assertEquals(emptyList<String>(), CustomSuggestionRow.pinned(listOf("rules", "full")))
    }

    @Test
    fun `everything in order while it fits`() {
        val entries = listOf("rules", "full") + english
        val order = CustomSuggestionRow.layOut(entries, entries.map { 10 }, available = 1000, gap = 2)
        assertEquals(entries.indices.toList(), order)
    }

    @Test
    fun `the pairs keep the end of the line when it overflows`() {
        val entries = listOf("rules", "full", "file", "fully", "files") + english
        // Room for six chips of 10 with gaps of 2: two candidates, then the four fixed items.
        val order = CustomSuggestionRow.layOut(entries, entries.map { 10 }, available = 70, gap = 2)
        assertEquals(listOf("rules", "full", "“…”", ":@)", "(…)", "[…]"), order.map { entries[it] })
    }

    @Test
    fun `the first candidate is shown even on a line too narrow for the pairs`() {
        val entries = listOf("rules") + english
        val order = CustomSuggestionRow.layOut(entries, entries.map { 10 }, available = 25, gap = 2)
        assertEquals(listOf("rules", "“…”"), order.map { entries[it] })
    }

    @Test
    fun `the cap of the merged row never cuts the pairs`() {
        val predictions = (1..14).map { "word$it" }
        val merged = CustomSuggestionRow.merge(predictions, english)
        assertEquals(CustomSuggestionRow.MAX_MERGED, merged.size)
        assertEquals(listOf("“…”", ":@)", "(…)", "[…]"), CustomSuggestionRow.pinned(merged))
        assertEquals(predictions.take(12), merged.take(12))
    }

    @Test
    fun `the built-in Czech and English rows keep all four whatever the number of predictions`() {
        for ((lang, quotes) in listOf("cs" to "„…“", "en" to "“…”")) {
            val row = CustomSuggestionRow.parse(CustomSuggestionDefaults.effective(lang, emptyMap()))
            val four = listOf(quotes, ":@)", "(…)", "[…]")
            for (count in 0..20) {
                val predictions = (1..count).map { "word$it" }
                val merged = CustomSuggestionRow.merge(predictions, row)
                assertEquals("$lang, $count: in the list", four, CustomSuggestionRow.pinned(merged))
                assertEquals("$lang, $count: no entry twice", merged.distinct(), merged)
                if (count > 0) {
                    assertEquals("$lang, $count: words first", predictions.take(12), merged.take(minOf(count, 12)))
                }
                // A line with room for nine chips: the four close it.
                val order = CustomSuggestionRow.layOut(merged, merged.map { 10 }, available = 110, gap = 2)
                assertEquals("$lang, $count: at the end of the line", four, order.takeLast(4).map { merged[it] })
            }
        }
    }
}
