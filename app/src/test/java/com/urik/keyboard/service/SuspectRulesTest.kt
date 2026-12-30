package com.urik.keyboard.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SuspectRulesTest {
    private fun suspect(before: String, word: String, next: String, vararg rivals: String) =
        SuspectRules.suspect(word, next, ContextPeerRanker.contextOf("$before$word", word), rivals.toList())

    @Test
    fun `slips are seen`() {
        assertEquals("in", suspect("they live ", "it", "the", "in", "on"))
        assertEquals("in", suspect("", "it", "the", "in", "on"))
        assertEquals("it", suspect("I think ", "in", "is", "it", "on"))
        assertEquals("its", suspect("has ", "it's", "own", "its"))
        assertEquals("it's", suspect("I think ", "its", "not", "it's"))
    }

    @Test
    fun `ordinary sentences are left alone`() {
        assertNull(suspect("give ", "it", "the", "in", "on"))
        assertNull(suspect("is ", "it", "the", "in", "on"))
        assertNull(suspect("the house we live ", "in", "is", "it", "on"))
        assertNull(suspect("the state we're ", "in", "is", "it", "on"))
        assertNull(suspect("tell ", "me", "are", "we"))
        assertNull(suspect("they live ", "it", "zebra", "in", "on"))
        assertNull(suspect("they live ", "it", "the", "on"))
    }
}
