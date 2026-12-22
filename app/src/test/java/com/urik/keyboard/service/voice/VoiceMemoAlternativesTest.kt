package com.urik.keyboard.service.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceMemoAlternativesTest {
    @Test
    fun `what was heard comes first, then the earlier correction`() {
        val out = VoiceMemoAlternatives.of("Praha,", heard = "braha,", earlier = "Brno", emptySet(), emptyList())
        assertEquals(listOf("braha,", "Brno,"), out)
    }

    @Test
    fun `taught words near the heard one come before the dictionary's, dressed like the word`() {
        val out = VoiceMemoAlternatives.of(
            word = "„Vokou,",
            heard = null,
            earlier = null,
            vocabulary = setOf("Vokoun", "vokál", "Praha", "dva slova"),
            dictionary = listOf("vokou", "okoun")
        )
        assertEquals(listOf("„Vokoun,", "„Okoun,"), out)
    }

    @Test
    fun `never the word itself, and never more than the cap`() {
        val out = VoiceMemoAlternatives.of("dum", null, null, emptySet(), listOf("dum", "dům", "dým", "dub", "duc", "dur", "duh"))
        assertTrue("dum" !in out)
        assertEquals(VoiceMemoAlternatives.MAX, out.size)
        assertEquals("dům", out.first())
    }

    @Test
    fun `distance gives up beyond its limit`() {
        assertEquals(1, VoiceMemoAlternatives.distance("vokou", "vokoun", 2))
        assertEquals(3, VoiceMemoAlternatives.distance("abc", "xyz", 2))
    }
}
