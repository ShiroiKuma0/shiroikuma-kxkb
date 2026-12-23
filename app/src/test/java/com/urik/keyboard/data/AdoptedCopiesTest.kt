package com.urik.keyboard.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AdoptedCopiesTest {
    private val copies = AdoptedCopies.BATCHES.first().stockOf.keys

    @Test
    fun `a copy id becomes its stock id and other boards are left alone`() {
        val raw = "en\ten_column_3r10c,en_3p2_5r4c_copy,en_3p2_5r9c_copy\ncs\tcs_3p2_5r9c_copy,en_3p2_5r9c_copy2"
        assertEquals(
            "en\ten_column_3r10c,en_3p2_5r4c,en_3p2_5r9c\ncs\tcs_3p2_5r9c_copy,en_3p2_5r9c_copy2",
            AdoptedCopies.rewrite(raw, copies)
        )
    }

    @Test
    fun `only the copies that were removed are rewritten`() {
        val raw = "en\ten_3p2_5r4c_copy,en_3p2_5r9c_copy"
        assertEquals(
            "en\ten_3p2_5r4c_copy,en_3p2_5r9c",
            AdoptedCopies.rewrite(raw, setOf("en_3p2_5r9c_copy"))
        )
    }

    @Test
    fun `a size moves to the stock id and wins over the stock's own`() {
        val raw = listOf(
            "FOLDED_PORT\tbase",
            "app.a|en_3p2_5r9c|FOLDED_PORT\tstock",
            "app.a|en_3p2_5r9c_copy|FOLDED_PORT\tcopy",
            "app.b|en_3p2_5r4c_copy|OPEN\tcopy4",
            "app.c|en_3p2_5r4c|OPEN\tkept",
            "app.a|cs_3p2_5r9c_copy|OPEN\tczech"
        ).joinToString("\n")
        val lines = AdoptedCopies.rewriteLookMap(raw, copies).lines().toSet()
        assertEquals(
            setOf(
                "FOLDED_PORT\tbase",
                "app.a|en_3p2_5r9c|FOLDED_PORT\tcopy",
                "app.b|en_3p2_5r4c|OPEN\tcopy4",
                "app.c|en_3p2_5r4c|OPEN\tkept",
                "app.a|cs_3p2_5r9c_copy|OPEN\tczech"
            ),
            lines
        )
    }

    @Test
    fun `the copy's size wins whichever line comes first`() {
        val raw = "a|en_3p2_5r9c_copy|G\tcopy\na|en_3p2_5r9c|G\tstock"
        assertEquals("a|en_3p2_5r9c|G\tcopy", AdoptedCopies.rewriteLookMap(raw, copies))
    }

    @Test
    fun `layouts compare by content - key order and 2 against 2,0 do not matter`() {
        val a = JSONObject("""{"name":"x","rows":[{"width":2,"char":"a"},{"flick":{"up":"1","down":"2"}}]}""")
        val b = JSONObject("""{"rows":[{"char":"a","width":2.0},{"flick":{"down":"2","up":"1"}}],"name":"x"}""")
        val c = JSONObject("""{"rows":[{"char":"b","width":2.0},{"flick":{"down":"2","up":"1"}}],"name":"x"}""")
        assertTrue(AdoptedCopies.sameLayout(a, b))
        assertFalse(AdoptedCopies.sameLayout(a, c))
    }

    @Test
    fun `the Czech 9c copy moves to its stock id`() {
        assertEquals(
            "cs\tcs_5r10c_closed,cs_3p2_5r9c,cs_3p2_5r4c_copy",
            AdoptedCopies.rewrite("cs\tcs_5r10c_closed,cs_3p2_5r9c_copy,cs_3p2_5r4c_copy", setOf("cs_3p2_5r9c_copy"))
        )
    }

    @Test
    fun `the Czech 9c stock is the adopted copy but for Esc, Ctrl, Meta and Tab`() {
        fun asset(path: String) = JSONObject(java.io.File("src/main/assets/$path").readText())
        val stock = asset("layouts/cs_3p2_5r9c.json")
        val copy = asset(AdoptedCopies.adoptedSnapshot("cs_3p2_5r9c_copy"))
        assertFalse(AdoptedCopies.sameLayout(stock, copy))
        fun rows(o: JSONObject, mode: String) = o.getJSONObject("modes").getJSONObject(mode).getJSONArray("rows")
        val changed = mapOf("letters" to setOf(1 to 0, 2 to 0, 3 to 0, 4 to 4), "numbers" to setOf(7 to 4), "symbols" to setOf(8 to 4))
        for ((mode, keys) in changed) {
            for ((row, col) in keys) rows(copy, mode).getJSONArray(row).put(col, rows(stock, mode).getJSONArray(row).get(col))
        }
        assertTrue(AdoptedCopies.sameLayout(stock, copy))
        val english = rows(asset("layouts/en_3p2_5r9c.json"), "letters")
        for (row in 1..3) {
            val en = english.getJSONArray(row).getJSONObject(0)
            val cs = rows(stock, "letters").getJSONArray(row).getJSONObject(0)
            assertEquals(en.getJSONObject("flick").toString(), cs.getJSONObject("flick").toString())
            assertEquals(en.getJSONObject("appearance").toString(), cs.getJSONObject("appearance").toString())
        }
    }
}
