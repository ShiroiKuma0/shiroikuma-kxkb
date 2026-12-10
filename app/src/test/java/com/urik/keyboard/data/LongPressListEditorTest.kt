package com.urik.keyboard.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LongPressListEditorTest {
    private fun layout() = JSONObject(
        """
        {"modes": {"letters": {"rows": [[
          {"type": "compass", "char": "w", "flick": {"up": "W"}, "longPressKeys": ["₩"]},
          {"type": "compass", "char": "e", "longPressKeys": ["é", "ě"]},
          {"type": "character", "char": "w", "longPressKeys": ["ŵ"]}
        ]]}, "symbols": {"rows": [[
          {"type": "compass", "char": "w", "longPressKeys": ["₩"]}
        ]]}}}
        """
    )

    private fun lists(layout: JSONObject) = layout.toString()

    @Test
    fun `the addition lands on every copy of the key and on no other key`() {
        val l = layout()
        assertEquals(2, LongPressListEditor.append(l, "w", listOf("₩"), "ｗ"))
        val rows = l.getJSONObject("modes").getJSONObject("letters").getJSONArray("rows").getJSONArray(0)
        assertEquals("[\"₩\",\"ｗ\"]", rows.getJSONObject(0).getJSONArray("longPressKeys").toString())
        assertEquals("[\"é\",\"ě\"]", rows.getJSONObject(1).getJSONArray("longPressKeys").toString())
        assertEquals("[\"ŵ\"]", rows.getJSONObject(2).getJSONArray("longPressKeys").toString())
    }

    @Test
    fun `nothing changes for a character already there or a list that is not in the layout`() {
        val l = layout()
        val before = lists(l)
        assertEquals(0, LongPressListEditor.append(l, "e", listOf("é", "ě"), "é"))
        assertEquals(0, LongPressListEditor.append(l, "e", listOf("é"), "ë"))
        assertEquals(0, LongPressListEditor.append(l, "w", listOf("₩"), "w"))
        assertEquals(before, lists(l))
    }
}
