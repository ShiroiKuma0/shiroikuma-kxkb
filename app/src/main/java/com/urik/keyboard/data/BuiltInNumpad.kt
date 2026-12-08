package com.urik.keyboard.data

import com.urik.keyboard.model.KeyboardKey
import org.json.JSONArray
import org.json.JSONObject

/**
 * The built-in Number pad — the page every layout shows on its `alt3` layer until it declares a `numpad`
 * page of its own. One definition serves the keyboard ([rows]) and the layout editor ([pageJson]), which
 * shows it as an editable page and stores it in a layout only once it has been changed there.
 */
object BuiltInNumpad {
    /**
     * The dedicated Number pad ([KeyboardMode.NUMPAD]) — re-derived from the Multiling "num" keypad (its one
     * canonical design): an even 6-column × 4-row calculator grid. Columns 0-1 carry the math/punctuation
     * operators, columns 2-4 the 1-9 numpad with 0 below, and column 5 the edit keys. Every key is given an
     * explicit width of 1 cell so the functional-key heuristic does not inflate Backspace / Space / Enter and
     * break the grid (getKeyWeight honours an explicit width over its heuristics). The bottom-left is a `←`
     * back-to-letters key — a compass key with the same centre `alpha0` layer binding the GNU alt pages use
     * (which also makes it functional-coloured like Space/Enter); the Multiling pad toggled via its persistent
     * bar, so an on-page return key is needed here.
     */
    fun rows(actionType: KeyboardKey.ActionType): List<List<KeyboardKey>> {
        fun num(c: String) = KeyboardKey.Character(c, KeyboardKey.KeyType.NUMBER, width = 1f)
        fun sym(c: String) = KeyboardKey.Character(c, KeyboardKey.KeyType.SYMBOL, width = 1f)
        fun punct(c: String) = KeyboardKey.Character(c, KeyboardKey.KeyType.PUNCTUATION, width = 1f)
        fun act(a: KeyboardKey.ActionType) = KeyboardKey.Action(a, width = 1f)
        val back = KeyboardKey.FlickKey(
            center = "←",
            up = null, right = null, down = null, left = null,
            type = KeyboardKey.KeyType.SYMBOL,
            bindings = mapOf("center" to KeyboardKey.FlickBinding.Layer("alpha0")),
            width = 1f
        )
        return listOf(
            listOf(sym("#"), sym(";"), num("1"), num("2"), num("3"), act(KeyboardKey.ActionType.BACKSPACE)),
            listOf(sym("*"), sym("/"), num("4"), num("5"), num("6"), sym("~")),
            listOf(sym("+"), sym("-"), num("7"), num("8"), num("9"), sym(":")),
            listOf(
                back,
                punct(","),
                punct("."),
                num("0"),
                act(KeyboardKey.ActionType.SPACE),
                act(actionType)
            )
        )
    }

    /**
     * The same page as layout JSON (`{"rows": [...]}`), as a layout file would declare it. The Enter key is
     * written as `dynamic_action`, so a stored copy keeps following the field's action as the built-in does.
     */
    fun pageJson(): JSONObject {
        val rows = JSONArray()
        val template = rows(KeyboardKey.ActionType.ENTER)
        template.forEachIndexed { r, row ->
            val arr = JSONArray()
            row.forEachIndexed { c, key ->
                val json = KeyboardJsonCodec.emitKey(key)
                if (r == template.lastIndex && c == row.lastIndex) json.put("action", "dynamic_action")
                arr.put(json)
            }
            rows.put(arr)
        }
        return JSONObject().put("rows", rows)
    }
}
