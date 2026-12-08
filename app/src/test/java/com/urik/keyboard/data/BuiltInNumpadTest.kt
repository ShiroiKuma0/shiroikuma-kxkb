package com.urik.keyboard.data

import com.urik.keyboard.model.KeyboardKey
import com.urik.keyboard.settings.library.EditorPages
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The built-in Number pad as the layout editor shows it: the JSON page must parse back to exactly the keys
 * the keyboard draws, and the editor must store the page only once it differs from the built-in one.
 */
@RunWith(RobolectricTestRunner::class)
class BuiltInNumpadTest {
    private fun parsed(page: JSONObject, action: KeyboardKey.ActionType): List<List<KeyboardKey>> {
        val rows = page.getJSONArray("rows")
        return (0 until rows.length()).map { r ->
            val row = rows.getJSONArray(r)
            (0 until row.length()).map { c -> KeyboardJsonCodec.parseKey(row.getJSONObject(c), action) }
        }
    }

    @Test
    fun `the JSON page parses back to the built-in keys, for any field action`() {
        for (action in listOf(KeyboardKey.ActionType.ENTER, KeyboardKey.ActionType.SEARCH)) {
            assertEquals(BuiltInNumpad.rows(action), parsed(BuiltInNumpad.pageJson(), action))
        }
    }

    private fun layout() = JSONObject("""{"modes":{"letters":{"rows":[["a","b"]]}}}""")

    @Test
    fun `the editor sees the built-in page and does not store it unchanged`() {
        val working = EditorPages.withBuiltIns(layout())
        assertTrue(working.getJSONObject("modes").has("numpad"))
        assertTrue(EditorPages.numpadIsBuiltIn(working))
        assertFalse(EditorPages.forStore(working).getJSONObject("modes").has("numpad"))
        // The working copy itself keeps the page: only what goes to the store is without it.
        assertTrue(working.getJSONObject("modes").has("numpad"))
    }

    @Test
    fun `a changed number pad is the layout's own and is stored, a reset one is not`() {
        val working = EditorPages.withBuiltIns(layout())
        val rows = working.getJSONObject("modes").getJSONObject("numpad").getJSONArray("rows")
        rows.getJSONArray(0).getJSONObject(0).put("char", "%")
        assertFalse(EditorPages.numpadIsBuiltIn(working))
        val stored = EditorPages.forStore(working)
        assertEquals("%", stored.getJSONObject("modes").getJSONObject("numpad").getJSONArray("rows")
            .getJSONArray(0).getJSONObject(0).getString("char"))
        // A layout's own page is never replaced by the built-in one on load.
        assertFalse(EditorPages.numpadIsBuiltIn(EditorPages.withBuiltIns(JSONObject(stored.toString()))))

        EditorPages.resetNumpad(working)
        assertFalse(EditorPages.forStore(working).getJSONObject("modes").has("numpad"))
    }

    @Test
    fun `a hardware keymap gets no number pad page`() {
        val hw = JSONObject("""{"hardwareKeymap":true,"modes":{"letters":{"rows":[["a"]]}}}""")
        assertFalse(EditorPages.withBuiltIns(hw).getJSONObject("modes").has("numpad"))
    }
}
