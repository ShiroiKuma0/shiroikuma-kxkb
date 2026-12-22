package com.urik.keyboard.chrome

import org.junit.Assert.assertEquals
import org.junit.Test

/** The heading a word is filed under in the folding letter list. */
class LetterListTest {
    @Test
    fun `a word is filed under its first letter in upper case`() {
        assertEquals("G", LetterList.letter("give"))
        assertEquals("V", LetterList.letter("VPN"))
        assertEquals("Č", LetterList.letter("čaj"))
        assertEquals("I", LetterList.letter("i'll"))
        assertEquals("K", LetterList.letter("keyboard:"))
    }

    @Test
    fun `digits and marks have headings of their own`() {
        assertEquals(LetterList.DIGITS, LetterList.letter("1"))
        assertEquals(LetterList.DIGITS, LetterList.letter("3d"))
        assertEquals(LetterList.OTHER, LetterList.letter("…"))
        assertEquals(LetterList.OTHER, LetterList.letter(""))
    }
}
