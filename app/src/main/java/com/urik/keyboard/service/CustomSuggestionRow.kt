package com.urik.keyboard.service

/**
 * Custom suggestion row — a user-defined set of short words/phrases/symbols shown in the candidate bar.
 *
 * Re-derived in spirit from the design-reference fork's Multiling-style "topBar" (static candidates shown
 * when nothing is typed). Here it serves two roles:
 *   1. Default row when nothing is predicted yet (empty input buffer) — instead of a blank bar.
 *   2. Appended to the END of the prediction candidates when predictions are already being offered.
 *
 * Each entry is a literal string committed verbatim on tap (no spell-learning, no bigram recording).
 * Entries are newline-separated in the stored setting; blanks are dropped, order is preserved, and the
 * merged list is deduplicated and capped so the candidate pool never grows unbounded.
 */
object CustomSuggestionRow {
    /** Upper bound on the merged candidate pool (matches the cluster bar pool size). */
    const val MAX_MERGED = 16

    /** Parse the raw newline-separated setting into a clean, ordered, de-duplicated entry list. */
    fun parse(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    /**
     * Merge custom entries into the live prediction list:
     *   - predictions empty  -> the custom entries become the row (the empty-buffer default).
     *   - predictions present -> custom entries are appended after them.
     * In both cases entries already present in [predictions] are dropped (a custom entry never hijacks or
     * duplicates a real prediction) and the result is capped at [MAX_MERGED].
     */
    fun merge(predictions: List<String>, custom: List<String>): List<String> {
        if (custom.isEmpty()) return predictions
        val seen = predictions.toMutableSet()
        val tail = custom.filter { seen.add(it) }
        if (tail.isEmpty()) return predictions
        val merged = predictions + tail
        if (merged.size <= MAX_MERGED) return merged
        // The pinned entries must reach the bar whatever the cap cuts: their places are set aside first,
        // the other entries fill the rest in order, and the pinned ones stand at the end of the line.
        val pins = pinned(custom)
        return merged.filter { it !in pins }.take(MAX_MERGED - pins.size) + pins
    }

    private const val CURSOR = '…'
    private const val FACE = ":@)"
    private const val ROUND = "(…)"
    private const val SQUARE = "[…]"

    // „ is "open punctuation" to Unicode, not a quote, so the glyphs are listed rather than asked by type.
    private const val QUOTE_OPENERS = "“„‚‘«»‹›「『"
    private const val QUOTE_CLOSERS = "”“’‘»«›‹」』"

    /** A quotation pair with the cursor mark between its halves: “…”, „…“, «…», 「…」 — not the straight "…". */
    private fun isQuotePair(entry: String): Boolean =
        entry.length == 3 && entry[1] == CURSOR && entry[0] in QUOTE_OPENERS && entry[2] in QUOTE_CLOSERS

    /**
     * The entries of [entries] that always stand at the END of the bar's line when the candidates do not
     * all fit (白い熊, 2026-12-22; the face added 2026-12-30): the language's quotation pair, the face :@),
     * the round and the square brackets — in that order, each as it is written in the row (“…”, :@), (…),
     * […]; Czech „…“). Only what the row holds.
     */
    fun pinned(entries: List<String>): List<String> =
        listOfNotNull(entries.firstOrNull(::isQuotePair)) + listOf(FACE, ROUND, SQUARE).filter { it in entries }

    /**
     * Which of [entries] the bar shows, as indices in display order, when each takes [widths] of
     * [available] (the gap between two chips is [gap]). Everything in order while it all fits; otherwise
     * the [pinned] pairs keep their room at the end and the entries before them fill what is left — the
     * rest is reached through the pane. The first entry is always shown.
     */
    fun layOut(entries: List<String>, widths: List<Int>, available: Int, gap: Int): List<Int> {
        val total = widths.sum() + gap * (entries.size - 1).coerceAtLeast(0)
        if (total <= available) return entries.indices.toList()
        val pinnedIndices = pinned(entries).map(entries::indexOf)
        val reserved = pinnedIndices.sumOf { widths[it] + gap }
        val shown = mutableListOf<Int>()
        var used = 0
        for (i in entries.indices) {
            if (i in pinnedIndices) continue
            val needed = widths[i] + if (shown.isEmpty()) 0 else gap
            if (shown.isNotEmpty() && used + needed > available - reserved) break
            used += needed
            shown += i
        }
        // On a bar too narrow even for the first entry beside the pairs, the pairs give way from the end.
        var tail = pinnedIndices
        while (tail.isNotEmpty() && used + tail.sumOf { widths[it] + gap } > available) tail = tail.dropLast(1)
        return shown + tail
    }
}
