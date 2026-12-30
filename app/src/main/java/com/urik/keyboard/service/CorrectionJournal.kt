package com.urik.keyboard.service

/** What the correction strip shows for one word: [rivals] are the words the same taps spell. */
data class CorrectionItem(
    val id: Long,
    val word: String,
    val rivals: List<String>,
    /** The keyboard suspects this word — it is drawn bold, in a thick frame. */
    val suspected: Boolean = false,
    /** Set once the word was corrected: the word it was before, offered back with ↺. */
    val undo: String? = null
)

/** One word committed in the current field, and what committing it taught. */
class JournalWord(
    val id: Long,
    val languageTag: String,
    /** The word as learned; its casing in the field may differ. */
    var word: String,
    /** What its pair was stored under (the word before, with its mark), or null when no pair was stored. */
    var learnedKey: String?,
    /** The boundary the word stands at in the text — what [CorrectionJournal.locate] recognises it by. */
    var boundary: PairBoundary.Boundary,
    val context: ContextPeerRanker.WordContext?,
    /** Picked over another candidate on purpose: no alarm. */
    val chosen: Boolean
) {
    var rivals: List<String> = emptyList()
    var suspected = false
    var alarmed = false
    var undo: Undo? = null

    class Undo(
        val word: String,
        val rivals: List<String>,
        val counts: com.urik.keyboard.data.WordFrequencyRepository.CountChange,
        val corrections: List<com.urik.keyboard.data.WordCorrectionRepository.Change>,
        /** The word that already followed when the correction was made, or null. */
        val nextId: Long?
    )
}

/**
 * The words committed in the current field, oldest first — in memory only, forgotten with the field. The text
 * itself is the authority on what still stands: [locate] finds the journal's words in it from the cursor
 * backwards, so whatever was deleted, or typed over, simply is not found.
 */
class CorrectionJournal(private val capacity: Int = 50) {
    private val entries = ArrayDeque<JournalWord>()
    private var nextId = 1L

    val words: List<JournalWord> get() = entries

    fun add(
        languageTag: String,
        word: String,
        learnedKey: String?,
        boundary: PairBoundary.Boundary,
        context: ContextPeerRanker.WordContext?,
        chosen: Boolean
    ): JournalWord {
        val entry = JournalWord(nextId++, languageTag, word, learnedKey, boundary, context, chosen)
        entries.addLast(entry)
        while (entries.size > capacity) entries.removeFirst()
        return entry
    }

    fun find(id: Long): JournalWord? = entries.firstOrNull { it.id == id }

    fun remove(gone: Collection<JournalWord>) {
        entries.removeAll(gone.toSet())
    }

    fun clear() = entries.clear()

    /** The word committed right after [entry] and standing right after it: its pair begins with [entry]. */
    fun follower(entry: JournalWord): JournalWord? {
        val index = entries.indexOf(entry)
        if (index < 0) return null
        val next = entries.getOrNull(index + 1) ?: return null
        val boundary = next.boundary as? PairBoundary.Boundary.After ?: return null
        return next.takeIf { boundary.word == keyOf(entry.word) }
    }

    /** Where each journal word stands in [text] (the text up to the cursor, without the word in progress). */
    fun locate(text: String): Map<JournalWord, Int> {
        val found = LinkedHashMap<JournalWord, Int>()
        var end = text.length
        for (entry in entries.asReversed()) {
            var at = lastIndexOf(text, entry.word, end)
            while (at >= 0 && !standsAt(text, at, entry)) at = lastIndexOf(text, entry.word, at)
            if (at < 0) continue
            found[entry] = at
            end = at
        }
        return found
    }

    private fun lastIndexOf(text: String, word: String, end: Int): Int {
        val from = end - word.length
        return if (from < 0 || word.isEmpty()) -1 else canonical(text).lastIndexOf(canonical(word), from, ignoreCase = true)
    }

    private fun standsAt(text: String, at: Int, entry: JournalWord): Boolean {
        val after = text.getOrNull(at + entry.word.length)
        if (after != null && PairBoundary.isWordChar(after)) return false
        if (at > 0 && PairBoundary.isWordChar(text[at - 1])) return false
        return when (val here = PairBoundary.of(text.substring(0, at))) {
            // The text begins here, or the look-back ends here: nothing speaks against it.
            PairBoundary.Boundary.Unknown -> true
            else -> entry.boundary == PairBoundary.Boundary.Unknown || here == entry.boundary
        }
    }

    companion object {
        /** A word as [PairBoundary] names it. Both apostrophes are one character, so indices hold. */
        fun keyOf(word: String): String = canonical(word).trim('\'').lowercase()

        private fun canonical(text: String) = text.replace('\u2019', '\'')

        /** [rival] in the casing [surface] has in the text: "It" → "In", "IT" → "IN", "i'm" stays "I'm". */
        fun cased(rival: String, surface: String): String {
            val letters = surface.filter { it.isLetter() }
            return when {
                letters.length > 1 && letters.all { it.isUpperCase() } -> rival.uppercase()
                surface.firstOrNull()?.isUpperCase() == true -> rival.replaceFirstChar { it.uppercaseChar() }
                else -> rival
            }
        }
    }
}
