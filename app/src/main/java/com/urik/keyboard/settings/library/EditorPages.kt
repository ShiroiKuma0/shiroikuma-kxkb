package com.urik.keyboard.settings.library

import com.urik.keyboard.data.BuiltInNumpad
import org.json.JSONObject

/**
 * Pages the keyboard supplies itself, as the layout editor sees them. A layout that declares no `numpad`
 * page shows the built-in Number pad on its `alt3` layer; the editor could not show that page at all, since
 * it lists only what the layout file holds. So the editor works on the layout WITH the built-in page
 * ([withBuiltIns], at every load) and writes it back WITHOUT it while it is still the built-in one
 * ([forStore], at every save) — the page becomes the layout's own at the first real change, and a layout
 * that never touched it keeps following the built-in design.
 */
internal object EditorPages {
    const val NUMPAD = "numpad"

    /** The layer name a key uses to reach page [mode] (`alpha0`, `alt0` … `alt3`). */
    fun layerOf(mode: String): String? = when (mode) {
        "letters" -> "alpha0"
        "numbers" -> "alt0"
        "symbols" -> "alt1"
        "symbols_secondary" -> "alt2"
        NUMPAD -> "alt3"
        else -> null
    }

    /** [layout] itself, given the built-in Number pad as its `numpad` page where it declares none. */
    fun withBuiltIns(layout: JSONObject): JSONObject {
        val modes = layout.optJSONObject("modes") ?: return layout
        // A hardware keymap drives a physical keyboard by position; it has no soft pages to switch to.
        if (layout.optBoolean("hardwareKeymap", false)) return layout
        if (!modes.has(NUMPAD)) modes.put(NUMPAD, BuiltInNumpad.pageJson())
        return layout
    }

    /** Whether [layout]'s Number pad is the built-in one — by meaning, so a key merely opened still counts. */
    fun numpadIsBuiltIn(layout: JSONObject): Boolean {
        val page = layout.optJSONObject("modes")?.optJSONObject(NUMPAD) ?: return true
        return EditorChrome.comparable(page) == EditorChrome.comparable(BuiltInNumpad.pageJson())
    }

    /** What is written to the store: a copy of [layout] without a Number pad that is still the built-in. */
    fun forStore(layout: JSONObject): JSONObject {
        val modes = layout.optJSONObject("modes") ?: return layout
        if (!modes.has(NUMPAD) || !numpadIsBuiltIn(layout)) return layout
        return JSONObject(layout.toString()).apply { getJSONObject("modes").remove(NUMPAD) }
    }

    /** Put the built-in Number pad back in place of the layout's own. */
    fun resetNumpad(layout: JSONObject) {
        layout.optJSONObject("modes")?.put(NUMPAD, BuiltInNumpad.pageJson())
    }
}
