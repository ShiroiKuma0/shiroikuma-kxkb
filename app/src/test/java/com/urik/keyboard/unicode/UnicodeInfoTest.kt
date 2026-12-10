package com.urik.keyboard.unicode

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UnicodeInfoTest {
    @Test
    fun `fullwidth at is a wide variant of the plain one`() {
        val c = UnicodeInfo.describe(0xFF20)
        assertEquals("FULLWIDTH COMMERCIAL AT", c.name)
        assertEquals("U+FF20", c.label)
        assertEquals(3, c.widthClass) // fullwidth
        assertEquals(UnicodeInfo.WIDE, c.variantKind)
        assertEquals("@", c.variantOf)
        assertNull(c.composedOf)
        assertEquals("EF BC A0", c.utf8)
        assertEquals("Po", UnicodeInfo.categoryCode(c.category))
        assertEquals("halfwidthandfullwidthforms", c.blockKey)
        assertEquals("1.1", c.since)
    }

    @Test
    fun `plain at is no variant and lists its variants with the width form first`() {
        val c = UnicodeInfo.describe('@'.code)
        assertEquals("COMMERCIAL AT", c.name)
        assertEquals(4, c.widthClass) // narrow
        assertNull(c.variantOf)
        val variants = UnicodeInfo.variantsOf('@'.code)
        assertEquals(0xFF20, variants.first())
        assertTrue(0xFE6B in variants)
    }

    @Test
    fun `a letter with a mark is composed, not a variant`() {
        val c = UnicodeInfo.describe(0x00E1)
        assertNull(c.variantOf)
        assertEquals("a\u0301", c.composedOf)
        assertEquals(0, c.direction) // left to right
    }

    @Test
    fun `marks and spaces are flagged`() {
        assertTrue(UnicodeInfo.describe(0x0301).combining)
        assertTrue(UnicodeInfo.describe(0x200B).invisible)
        assertTrue(UnicodeInfo.describe(0x00A0).invisible)
        assertFalse(UnicodeInfo.describe('a'.code).invisible)
    }

    @Test
    fun `script names follow the locale`() {
        val latin = UnicodeInfo.describe('a'.code).script
        assertEquals("Latin", UnicodeInfo.scriptName(latin, Locale.ENGLISH))
        assertEquals("ラテン文字", UnicodeInfo.scriptName(latin, Locale.JAPANESE))
    }

    @Test
    fun `kanji readings split into on and kun`() {
        val r = UnicodeJa.parse("イチ イツ ひと ひとつ")
        assertEquals(listOf("イチ", "イツ"), r.on)
        assertEquals(listOf("ひと", "ひとつ"), r.kun)
    }
}
