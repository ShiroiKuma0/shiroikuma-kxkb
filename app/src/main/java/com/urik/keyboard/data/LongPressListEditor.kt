package com.urik.keyboard.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Appends a character to a key's long-press (XK) list in a layout's raw JSON — what the held character card's
 * "Add to this key" does (白い熊, 2026-12-10).
 *
 * The keyboard knows the key it raised a strip from only as a parsed model, not as a place in the file, and the
 * file may hold the same key several times (a page per mode, a `case` key with a face per shift state). So the key
 * is found by what it IS: every key object whose own character is [own] and whose `longPressKeys` holds exactly
 * [list] gets the addition. That is the key the strip was raised from, in every place the layout repeats it.
 */
object LongPressListEditor {
    /** Returns how many key objects were changed; 0 = the list is not in this layout (nothing to save). */
    fun append(layout: JSONObject, own: String, list: List<String>, addition: String): Int {
        if (addition.isEmpty() || addition == own || addition in list) return 0
        return walk(layout, own, list, addition)
    }

    private fun walk(node: Any?, own: String, list: List<String>, addition: String): Int = when (node) {
        is JSONObject -> {
            var changed = 0
            val keys = node.optJSONArray("longPressKeys")
            if (keys != null && ownCharacter(node) == own && sameList(keys, list)) {
                keys.put(addition)
                changed++
            }
            val names = node.keys()
            while (names.hasNext()) changed += walk(node.opt(names.next()), own, list, addition)
            changed
        }
        is JSONArray -> (0 until node.length()).sumOf { walk(node.opt(it), own, list, addition) }
        else -> 0
    }

    /** A key object's own (centre) character: `char`, as every character and compass key spells it. */
    private fun ownCharacter(key: JSONObject): String? = key.opt("char") as? String

    private fun sameList(array: JSONArray, list: List<String>): Boolean =
        array.length() == list.size && list.indices.all { array.opt(it) == list[it] }
}
