package com.urik.keyboard.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairEvidenceTest {
    private fun suspect(before: Map<String, Int>, after: Map<String, Int> = emptyMap()) =
        PairEvidence.suspect("if", listOf("of", "or"), before, after)

    @Test
    fun `a clear place names the right word`() = assertEquals("of", suspect(mapOf("of" to 107, "if" to 10)))

    @Test
    fun `too few typings say nothing`() = assertNull(suspect(mapOf("of" to 7)))

    @Test
    fun `eight are enough where nothing speaks against them`() = assertEquals("of", suspect(mapOf("of" to 8, "if" to 1)))

    @Test
    fun `the typed word common before the next one is right`() = assertNull(suspect(mapOf("of" to 40, "if" to 6)))

    @Test
    fun `two rivals in contest name neither`() = assertNull(suspect(mapOf("of" to 40, "or" to 9)))

    @Test
    fun `a word at home after the previous one is left alone`() {
        assertNull(suspect(mapOf("of" to 40), mapOf("if" to 5, "of" to 1)))
        assertEquals("of", suspect(mapOf("of" to 40), mapOf("if" to 2)))
        assertEquals("of", suspect(mapOf("of" to 40), mapOf("if" to 5, "of" to 9)))
    }
}
