package com.urik.keyboard.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Own copies whose content became the STOCK layout (白い熊, 2026-12-21: the English Cluster 9c and 4c copies
 * replace the stock ones, "and remove the duplicate custom ones then"). The copy is deleted only while it
 * still equals the stock it turned into — a copy edited since is a board of its own and stays — and
 * everything stored under the copy's id moves to the stock id. Pure, so the rules can be tested; the
 * file and settings work is in [CustomLayoutStore.dropCopiesMadeStock] and
 * [com.urik.keyboard.settings.SettingsRepository.adoptCopiesMadeStock].
 */
object AdoptedCopies {
    /**
     * One adoption: the copies that became stock in one build, done once under [flag]. A later adoption is a
     * new batch with its own flag, so an earlier one never runs again and a copy made afterwards under an
     * old id is not touched.
     */
    data class Batch(val flag: String, val stockOf: Map<String, String>)

    val BATCHES = listOf(
        Batch(
            "adopt_en_cluster_copies_2026_12_21",
            mapOf("en_3p2_5r9c_copy" to "en_3p2_5r9c", "en_3p2_5r4c_copy" to "en_3p2_5r4c")
        ),
        // 白い熊, 2026-12-23: the Czech Cluster 9c copy replaces the stock one. The stock is that copy with the
        // Esc, Ctrl and Meta keys of the English 9c, so the copy no longer equals it: the copy as it was
        // adopted is kept in assets/adopted/ and a copy equal to THAT is removed too.
        Batch("adopt_cs_cluster_9c_copy_2026_12_23", mapOf("cs_3p2_5r9c_copy" to "cs_3p2_5r9c"))
    )

    /** Copy id → the stock id that now carries its content, over all batches. */
    val STOCK_OF: Map<String, String> = BATCHES.flatMap { it.stockOf.entries }.associate { it.key to it.value }

    /** Asset path of the copy as it stood when it was adopted, where the stock differs from it. */
    fun adoptedSnapshot(copy: String): String = "adopted/$copy.json"

    private fun idPattern(copies: Set<String>): Regex =
        Regex("(?<![A-Za-z0-9_])(" + copies.joinToString("|") { Regex.escape(it) } + ")(?![A-Za-z0-9_])")

    /** [raw] with every whole id of [copies] replaced by its stock id ("…_copy2" is another board). */
    fun rewrite(raw: String, copies: Set<String>): String {
        if (copies.isEmpty()) return raw
        return idPattern(copies).replace(raw) { STOCK_OF[it.value] ?: it.value }
    }

    /**
     * The look map (`key<TAB>knobs` lines, a size key being `app|layoutId|geometry`) with the copies' sizes
     * moved to the stock id. Where the stock id already had a size for the same app and geometry, the
     * copy's wins — it is the one that was in use.
     */
    fun rewriteLookMap(raw: String, copies: Set<String>): String {
        if (copies.isEmpty()) return raw
        val moved = LinkedHashMap<String, String>()
        val fromCopy = HashSet<String>()
        for (line in raw.lineSequence()) {
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val key = line.substring(0, tab)
            val newKey = rewrite(key, copies)
            val isCopy = newKey != key
            if (!isCopy && newKey in fromCopy) continue
            if (isCopy) fromCopy += newKey
            moved[newKey] = line.substring(tab + 1)
        }
        return moved.entries.joinToString("\n") { "${it.key}\t${it.value}" }
    }

    /** True when two layouts are the same board: same structure and values, `2` equal to `2.0`. */
    fun sameLayout(a: JSONObject, b: JSONObject): Boolean = canonical(a) == canonical(b)

    private fun canonical(v: Any?): String = when (v) {
        is JSONObject -> v.keys().asSequence().sorted()
            .joinToString(",", "{", "}") { "${JSONObject.quote(it)}:${canonical(v.opt(it))}" }
        is JSONArray -> (0 until v.length()).joinToString(",", "[", "]") { canonical(v.opt(it)) }
        is Number -> v.toDouble().toString()
        is String -> JSONObject.quote(v)
        else -> v.toString()
    }
}
