package com.urik.keyboard.data

import android.content.Context
import com.urik.keyboard.utils.isUserUnlocked
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * App-private store for user layouts (the editable half of the Library). Layout JSON lives in
 * `filesDir/layouts/<id>.json`; a sidecar `custom_registry.json` holds their [LayoutEntry] metadata so they
 * appear in the Library and the space-slide switcher alongside the bundled ones. The runtime
 * ([KeyboardRepository]) resolves a layout id from here first, falling back to the bundled assets. This is
 * the authoritative, self-contained store — nothing here depends on any external directory.
 */
object CustomLayoutStore {
    private fun dir(context: Context): File = File(context.filesDir, "layouts").apply { mkdirs() }

    private fun layoutFile(context: Context, id: String): File = File(dir(context), "$id.json")

    private fun registryFile(context: Context): File = File(dir(context), "custom_registry.json")

    private fun stockNamesFile(context: Context): File = File(dir(context), "stock_names.json")

    // The custom store lives in credential-protected filesDir, which is LOCKED before first unlock (BFU).
    // Every method bails to a safe no-op/empty/asset path while locked, so a lock-screen render never touches
    // it (a throw there could brick PIN entry). The runtime then falls back to the bundled assets.

    fun hasLayout(context: Context, id: String): Boolean =
        context.isUserUnlocked && layoutFile(context, id).exists()

    /** User display-name overrides for BUNDLED (stock) layouts, `id → name`. Empty if none set. */
    fun stockNameOverrides(context: Context): Map<String, String> = try {
        if (!context.isUserUnlocked) return emptyMap()
        val f = stockNamesFile(context)
        if (!f.exists()) {
            emptyMap()
        } else {
            JSONObject(f.readText()).let { o -> buildMap { o.keys().forEach { k -> put(k, o.getString(k)) } } }
        }
    } catch (_: Exception) {
        emptyMap()
    }

    /** Set (or, with a blank [name], clear) the display-name override for a bundled stock layout [id]. */
    fun setStockName(context: Context, id: String, name: String) {
        if (!context.isUserUnlocked) return
        val o = try {
            JSONObject(stockNamesFile(context).readText())
        } catch (_: Exception) {
            JSONObject()
        }
        if (name.isBlank()) o.remove(id) else o.put(id, name)
        stockNamesFile(context).writeText(o.toString(2))
    }

    /** The custom-store layout JSON text for [id], or null when there's no override (use the bundled asset). */
    fun customLayoutText(context: Context, id: String): String? {
        if (!context.isUserUnlocked) return null
        val f = layoutFile(context, id)
        return if (f.exists()) f.readText().takeIf { it.isNotBlank() } else null
    }

    /**
     * Every layout id that is "the same board" as [entry] for the purpose of remembering which board an app
     * uses: the stock layout it was copied from, every other copy of that stock, and every copy carrying its
     * name in its language (a stand-alone copy keeps no link to its origin). An app that remembered any of
     * them should open the one that has just been activated.
     */
    fun familyOf(context: Context, entry: LayoutEntry): Set<String> {
        val root = entry.derivedFrom ?: entry.id
        val family = mutableSetOf(root, entry.id)
        try {
            for (e in customEntries(context)) {
                if (e.derivedFrom == root || e.id == root || (e.lang == entry.lang && e.name == entry.name)) {
                    family += e.id
                    e.derivedFrom?.let { family += it }
                }
            }
        } catch (_: Exception) {
        }
        return family
    }

    /**
     * The ids a binding may name that [entry] now stands in for: its stock original and copies of that board
     * that no longer exist — but never ANOTHER copy that is still there. Two copies of one board are two
     * boards (one tuned for the folded screen, one for the semi-folded), and treating them as one made every
     * fold state open whichever copy was activated last.
     */
    fun supersededBy(context: Context, entry: LayoutEntry): Set<String> {
        val others = try {
            customEntries(context).map { it.id }.filter { it != entry.id }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
        return familyOf(context, entry) - others
    }

    /**
     * What a remembered [layoutId] opens. A copy that still exists is a board of its own and opens itself. A
     * stock layout opens its edited copy where that copy stands in for it: the copy ACTIVE for the language,
     * or — when the switcher no longer offers the stock ([visible] set and without it) — the one copy of it
     * the switcher does offer. Otherwise [layoutId] itself. Pure, so the rule can be tested.
     */
    fun standInFor(
        layoutId: String,
        language: String,
        active: String?,
        entries: List<LayoutEntry>,
        visible: Set<String>?
    ): String {
        if (entries.any { it.id == layoutId }) return layoutId
        val copies = entries.filter { it.lang == language && it.derivedFrom == layoutId }
        copies.firstOrNull { it.id == active }?.let { return it.id }
        if (visible != null && layoutId !in visible) {
            copies.filter { it.id in visible }.singleOrNull()?.let { return it.id }
        }
        return layoutId
    }

    /** The custom registry entries (empty if none / unreadable). */
    fun customEntries(context: Context): List<LayoutEntry> = try {
        if (!context.isUserUnlocked) return emptyList()
        val f = registryFile(context)
        if (!f.exists()) emptyList()
        else JSONArray(f.readText()).let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LayoutEntry(
                    id = o.getString("id"),
                    lang = o.getString("lang"),
                    name = o.optString("name", o.getString("id")),
                    kind = o.optString("kind", ""),
                    width = o.optString("width", ""),
                    derivedFrom = o.optString("derivedFrom", "").takeIf { it.isNotEmpty() }
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }

    /** Raw layout JSON for [id] — custom store first, then the bundled asset. Null if neither parses. */
    fun rawJson(context: Context, id: String): JSONObject? = try {
        // Locked (BFU): skip the custom store entirely and read the bundled asset (always available).
        val custom = if (context.isUserUnlocked) layoutFile(context, id) else null
        val text =
            if (custom != null && custom.exists()) custom.readText()
            else context.assets.open("layouts/$id.json").bufferedReader().use { it.readText() }
        JSONObject(text)
    } catch (_: Exception) {
        null
    }

    /** Save a custom layout (JSON + registry entry), then invalidate the registry cache so it shows up. */
    fun saveLayout(context: Context, entry: LayoutEntry, json: JSONObject) {
        if (!context.isUserUnlocked) return
        layoutFile(context, entry.id).writeText(json.toString(2))
        val entries = customEntries(context).filter { it.id != entry.id } + entry
        writeRegistry(context, entries)
        LayoutRegistry.invalidate()
    }

    /**
     * Once: undo the q/g swap that build 1.2.2+002 made in the user's own copies of the 3p2 cluster layouts
     * (白い熊, 2026-12-19: "the Q should be 2nd row, G 4th row"). A swapped copy is recognised by its gfr
     * band; a copy that never went through that build has qfr and is left alone. Only cluster letters move.
     */
    fun restoreQgOnce(context: Context) {
        try {
            if (!context.isUserUnlocked) return
            val prefs = context.getSharedPreferences("kxkb_layout_migrations", Context.MODE_PRIVATE)
            if (prefs.getBoolean(QG_RESTORED, false)) return
            for (entry in customEntries(context)) {
                val file = layoutFile(context, entry.id)
                if (!file.exists()) continue
                val json = JSONObject(file.readText())
                if (!hasBand(json, "gfr")) continue
                forEachClusterVariant(json) { v ->
                    v.put("cluster", swapQg(v.optString("cluster")))
                    v.put("char", swapQg(v.optString("char")))
                    v.optJSONObject("flick")?.let { f ->
                        for (d in listOf("left", "right")) (f.opt(d) as? String)?.let { f.put(d, swapQg(it)) }
                    }
                }
                file.writeText(json.toString(2))
            }
            LayoutRegistry.invalidate()
            prefs.edit().putBoolean(QG_RESTORED, true).commit()
        } catch (_: Exception) {
        }
    }

    private const val QG_RESTORED = "restore_q_g_2026_12_19"

    private fun swapQg(s: String): String = s.map {
        when (it) { 'q' -> 'g'; 'g' -> 'q'; 'Q' -> 'G'; 'G' -> 'Q'; else -> it }
    }.joinToString("")

    private fun forEachClusterVariant(json: JSONObject, f: (JSONObject) -> Unit) {
        val modes = json.optJSONObject("modes") ?: return
        for (m in modes.keys()) {
            val rows = modes.optJSONObject(m)?.optJSONArray("rows") ?: continue
            for (r in 0 until rows.length()) {
                val row = rows.optJSONArray(r) ?: continue
                for (k in 0 until row.length()) {
                    val key = row.optJSONObject(k) ?: continue
                    if (key.optString("type") == "cluster") f(key)
                    if (key.optString("type") == "case") {
                        for (v in key.keys()) {
                            key.optJSONObject(v)?.takeIf { it.optString("type") == "cluster" }?.let(f)
                        }
                    }
                }
            }
        }
    }

    private fun hasBand(json: JSONObject, band: String): Boolean {
        var found = false
        forEachClusterVariant(json) { if (it.optString("cluster") == band) found = true }
        return found
    }

    /**
     * Delete the own copies of [stockOf] (copy id → stock id) whose content is now the stock layout — but only
     * a copy that still equals that stock, or the snapshot it was adopted from
     * ([AdoptedCopies.adoptedSnapshot]); one edited since stays as a board of its own. Returns the copy ids
     * that no longer exist (removed here, or never there), i.e. the ids whose stored bindings may move to
     * the stock id.
     */
    fun dropCopiesMadeStock(context: Context, stockOf: Map<String, String>): Set<String> {
        val gone = mutableSetOf<String>()
        for ((copy, stock) in stockOf) {
            val file = layoutFile(context, copy)
            if (!file.exists()) {
                gone += copy
                continue
            }
            val own = try {
                JSONObject(file.readText())
            } catch (_: Exception) {
                continue
            }
            val same = listOf("layouts/$stock.json", AdoptedCopies.adoptedSnapshot(copy)).any { path ->
                try {
                    val asset = context.assets.open(path).bufferedReader().use { it.readText() }
                    AdoptedCopies.sameLayout(own, JSONObject(asset))
                } catch (_: Exception) {
                    false
                }
            }
            if (same) {
                deleteLayout(context, copy)
                gone += copy
            }
        }
        return gone
    }

    fun deleteLayout(context: Context, id: String) {
        if (!context.isUserUnlocked) return
        layoutFile(context, id).delete()
        writeRegistry(context, customEntries(context).filter { it.id != id })
        LayoutRegistry.invalidate()
    }

    private fun writeRegistry(context: Context, entries: List<LayoutEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("lang", e.lang)
                    .put("name", e.name)
                    .put("kind", e.kind)
                    .put("width", e.width)
                    .apply { e.derivedFrom?.let { put("derivedFrom", it) } }
            )
        }
        registryFile(context).writeText(arr.toString(2))
    }

    /** A fresh, unused id derived from [baseId] (e.g. "en_3p2_5r9c_copy", "..._copy2", …). */
    fun freshId(context: Context, baseId: String): String {
        var candidate = "${baseId}_copy"
        var n = 2
        while (hasLayout(context, candidate) || LayoutRegistry.load(context).has(candidate)) {
            candidate = "${baseId}_copy$n"
            n++
        }
        return candidate
    }
}
