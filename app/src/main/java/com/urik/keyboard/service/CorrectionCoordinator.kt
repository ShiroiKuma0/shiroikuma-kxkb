package com.urik.keyboard.service

import com.urik.keyboard.data.WordCorrectionRepository
import com.urik.keyboard.data.WordFrequencyRepository
import com.urik.keyboard.data.WordFrequencyRepository.CountChange
import com.urik.keyboard.utils.ErrorLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Corrects a word some words back in one tap (白い熊, 2026-12-25). On a cluster board "it" and "in" are the
 * same taps, and the slip is noticed only a word or two later, when the wrong word has already been learned.
 *
 * It keeps the [CorrectionJournal] of the current field, feeds the strip above the suggestion bar, and on a
 * correction does everything at once: replaces the word in the text with the caret staying where it is,
 * takes back what the wrong word taught (its count, the pair before it, the pair after it), and teaches the
 * right one — [WEIGHT] times for the pair before, and at the second correction in one place enough to lead
 * whatever had piled up. It also raises the alarm when a word looks like the wrong rival.
 *
 * Everything here runs on the main thread; the stores move to their own dispatchers. A failure is logged and
 * never reaches typing.
 */
class CorrectionCoordinator(
    private val state: InputStateManager,
    private val outputBridge: OutputBridge,
    private val spellCheckManager: SpellCheckManager,
    private val wordFrequencyRepository: WordFrequencyRepository,
    private val corrections: WordCorrectionRepository,
    private val scope: () -> CoroutineScope,
    private val onLearned: () -> Unit,
    private val onItems: (List<CorrectionItem>) -> Unit,
    private val onAlarm: () -> Unit,
    private val alarmEnabled: () -> Boolean
) {
    private val journal = CorrectionJournal()
    private val learning = Mutex()
    private var refreshJob: Job? = null

    /** The word a tap in the text picked up, and where the caret stood before that tap. */
    private var tapped: Tapped? = null

    private data class Tapped(val word: String, val start: Int, val returnTo: Int)

    fun onFieldStarted() {
        journal.clear()
        tapped = null
        refreshJob?.cancel()
        onItems(emptyList())
    }

    // ---- the journal ----------------------------------------------------------------------------------

    /**
     * [word] is being committed: remember what it taught. [text] is the text before the cursor and
     * [composing] the word in progress that still ends it.
     */
    fun onWordLearned(
        word: String,
        languageTag: String,
        learnedKey: String?,
        boundary: PairBoundary.Boundary,
        text: String,
        composing: String,
        chosen: Boolean
    ) {
        try {
            tapped = null
            if (spellCheckManager.tapsFor(word) == null && journal.words.isEmpty()) return
            val context = ContextPeerRanker.contextOf(text, composing)
            val replaced = retypedOver(word, boundary, withoutComposing(text, composing))
            val previous = journal.words.lastOrNull()
            val entry = journal.add(languageTag, word, learnedKey, boundary, context, chosen)
            scope().launch {
                try {
                    entry.rivals = rivalsOf(entry)
                    if (replaced != null) teach(entry, replaced.word, word, alreadyTyped = true)
                    if (previous != null) checkPrevious(previous, entry)
                    checkCommitted(entry)
                    refresh()
                } catch (e: Exception) {
                    log(e, "onWordLearned")
                }
            }
        } catch (e: Exception) {
            log(e, "onWordLearned")
        }
    }

    /** The rival of [word] that stood in its place and was deleted — a correction by Backspace — or null. */
    private fun retypedOver(word: String, boundary: PairBoundary.Boundary, text: String): JournalWord? {
        if (boundary !is PairBoundary.Boundary.After) return null
        val taps = spellCheckManager.tapsFor(word) ?: return null
        val recent = journal.words.takeLast(RETYPE_REACH)
        val old = recent.lastOrNull {
            it.boundary == boundary && CorrectionJournal.keyOf(it.word) != CorrectionJournal.keyOf(word) &&
                spellCheckManager.tapsFor(it.word) == taps
        } ?: return null
        val after = recent.subList(recent.indexOf(old), recent.size).toList()
        val standing = journal.locate(text)
        if (after.any { it in standing }) return null
        journal.remove(after)
        return old
    }

    private suspend fun rivalsOf(entry: JournalWord): List<String> {
        val language = entry.languageTag.split("-").first()
        // One letter is a real choice in Czech ("a" / "v"), never in English ("I" / "o").
        if (language == "en" && entry.word.length < 2) return emptyList()
        val pool = withContext(Dispatchers.Default) {
            spellCheckManager.tapRivals(entry.word, language, RIVAL_POOL)
        }
        if (pool.isEmpty()) return pool
        val corrected = corrections.before(entry.learnedKey, entry.languageTag).map { it.right }.toSet()
        val pairs = entry.learnedKey
            ?.let { wordFrequencyRepository.pairCounts(it, pool, entry.languageTag) }
            .orEmpty()
        // Stable: what this place says first, then the order the pool came in.
        return pool
            .sortedWith(
                compareByDescending<String> { CorrectionJournal.keyOf(it) in corrected }
                    .thenByDescending { pairs[it] ?: 0 }
            )
            .map {
                spellCheckManager.spellingsAfter(it, language, entry.learnedKey).firstOrNull()?.surface
                    ?: spellCheckManager.properCasing(it, language)
                    ?: it
            }
    }

    // ---- the alarm ------------------------------------------------------------------------------------

    /** Does [entry] itself repeat a mistake corrected in this very place? */
    private suspend fun checkCommitted(entry: JournalWord) {
        if (entry.chosen || entry.rivals.isEmpty()) return
        val word = CorrectionJournal.keyOf(entry.word)
        val right = corrections.before(entry.learnedKey, entry.languageTag).firstOrNull { it.wrong == word }?.right
        if (right != null) suspect(entry, right)
    }

    /** Does [next] show that the word before it was the wrong one? */
    private suspend fun checkPrevious(entry: JournalWord, next: JournalWord) {
        if (entry.chosen || entry.alarmed || entry.undo != null || entry.rivals.isEmpty()) return
        if (journal.follower(entry) !== next) return
        if ((next.boundary as? PairBoundary.Boundary.After)?.mark != null) return
        val english = entry.languageTag.split("-").first() == "en"
        val word = CorrectionJournal.keyOf(entry.word)
        val follows = CorrectionJournal.keyOf(next.word)
        val rivals = entry.rivals.map { CorrectionJournal.keyOf(it) }
        val here = corrections.before(entry.learnedKey, entry.languageTag)
        if (here.any { it.right == word }) return
        val learned = corrections.after(follows, entry.languageTag)
            .firstOrNull { it.wrong == word && it.right in rivals }
            ?.right
            ?.takeUnless { english && SuspectRules.supports(word, it, entry.context) }
        val right = learned
            ?: (if (english) SuspectRules.suspect(word, follows, entry.context, rivals) else null)
            ?: byPairs(entry, next, word, rivals)
                ?.takeUnless { english && SuspectRules.supports(word, it, entry.context) }
            ?: return
        suspect(entry, right)
    }

    /** What the learned pairs say of [word] between its neighbours; see [PairEvidence]. */
    private suspend fun byPairs(entry: JournalWord, next: JournalWord, word: String, rivals: List<String>): String? {
        val language = entry.languageTag
        if (next.languageTag != language) return null
        val all = (rivals + word).distinct()
        val beforeNext = wordFrequencyRepository.pairCountsBefore(next.word, all, language)
        if (beforeNext.values.none { it >= PairEvidence.CLEAR_COUNT }) return null
        val afterPrevious = entry.learnedKey?.let { wordFrequencyRepository.pairCounts(it, all, language) }.orEmpty()
        return PairEvidence.suspect(word, rivals, beforeNext, afterPrevious)
    }

    private fun suspect(entry: JournalWord, right: String) {
        if (entry.alarmed || entry.undo != null || !alarmEnabled()) return
        val rival = entry.rivals.firstOrNull { CorrectionJournal.keyOf(it) == right } ?: return
        entry.alarmed = true
        entry.suspected = true
        entry.rivals = listOf(rival) + (entry.rivals - rival)
        onAlarm()
    }

    // ---- the strip ------------------------------------------------------------------------------------

    /** The text or the caret changed: show the words that stand before the caret, once typing pauses. */
    fun scheduleRefresh() {
        if (journal.words.isEmpty()) return
        refreshJob?.cancel()
        refreshJob = scope().launch {
            delay(REFRESH_DELAY_MS)
            refresh()
        }
    }

    private fun refresh() {
        if (journal.words.isEmpty()) return
        val standing = journal.locate(textBeforeWord())
        onItems(
            journal.words
                .filter { it in standing && (it.rivals.isNotEmpty() || it.undo != null) }
                .takeLast(MAX_ITEMS)
                .map { entry ->
                    val undo = entry.undo
                    if (undo != null) {
                        CorrectionItem(entry.id, entry.word, emptyList(), undo = undo.word)
                    } else {
                        CorrectionItem(entry.id, entry.word, entry.rivals.take(MAX_RIVALS), entry.suspected)
                    }
                }
        )
    }

    private fun withoutComposing(text: String, composing: String) =
        if (composing.isNotEmpty() && text.endsWith(composing, ignoreCase = true)) text.dropLast(composing.length) else text

    private fun textBeforeWord(): String =
        withoutComposing(outputBridge.safeGetTextBeforeCursor(LOOKBACK), state.displayBuffer)

    // ---- the correction -------------------------------------------------------------------------------

    /** A rival was tapped in the strip. */
    fun correct(id: Long, rival: String) {
        val entry = journal.find(id) ?: return
        if (entry.undo != null) return
        replace(entry, rival) { wrong -> teach(entry, wrong, rival, alreadyTyped = false) }
    }

    /** ↺: the word goes back to what it was, and so does everything the correction taught. */
    fun undo(id: Long) {
        val entry = journal.find(id) ?: return
        val undo = entry.undo ?: return
        replace(entry, undo.word) { corrected ->
            wordFrequencyRepository.adjust(entry.languageTag, undo.counts.inverse())
            corrections.undo(undo.corrections)
            // A word typed after the correction was paired with the corrected word: it moves back too.
            val next = journal.follower(entry)
            if (next != null && next.id != undo.nextId) movePair(next, corrected, undo.word)
            entry.undo = null
            entry.suspected = false
            entry.alarmed = true
            entry.rivals = undo.rivals
        }
    }

    private fun replace(entry: JournalWord, word: String, learn: suspend (previous: String) -> Unit) {
        try {
            val text = outputBridge.safeGetTextBeforeCursor(LOOKBACK)
            val at = journal.locate(withoutComposing(text, state.displayBuffer))[entry]
            if (at == null) {
                refresh()
                return
            }
            val previous = entry.word
            val surface = text.substring(at, at + previous.length)
            val caret = outputBridge.caretPosition() ?: return
            val start = caret - text.length + at
            if (start < 0) return
            val replacement = CorrectionJournal.cased(word, surface)
            val shift = replacement.length - previous.length
            outputBridge.replaceWord(start, previous.length, replacement, caret + shift, caretMoves = shift != 0)
            finish(entry, previous, word, learn)
        } catch (e: Exception) {
            log(e, "replace")
        }
    }

    private fun finish(entry: JournalWord, previous: String, word: String, learn: suspend (previous: String) -> Unit) {
        val next = journal.follower(entry)
        entry.word = word
        entry.suspected = false
        next?.let { follow(it, word) }
        if (CorrectionJournal.keyOf(state.lastCommittedWord) == CorrectionJournal.keyOf(previous) && next == null) {
            state.lastCommittedWord = word
        }
        scope().launch {
            try {
                learning.withLock { learn(previous) }
                onLearned()
                refresh()
            } catch (e: Exception) {
                log(e, "learn")
            }
        }
    }

    /** [next] now stands after [word]; what it is stored under and recognised by follows. */
    private fun follow(next: JournalWord, word: String) {
        val mark = (next.boundary as? PairBoundary.Boundary.After)?.mark
        val boundary = PairBoundary.Boundary.After(CorrectionJournal.keyOf(word), mark)
        next.boundary = boundary
        if (next.learnedKey != null) next.learnedKey = boundary.key
    }

    private suspend fun movePair(next: JournalWord, from: String, to: String) {
        if (next.learnedKey == null) return
        val mark = (next.boundary as? PairBoundary.Boundary.After)?.mark
        fun key(word: String) = PairBoundary.Boundary.After(CorrectionJournal.keyOf(word), mark).key
        wordFrequencyRepository.adjust(
            next.languageTag,
            CountChange(pairs = mapOf((key(from) to next.word) to -1, (key(to) to next.word) to 1))
        )
    }

    /**
     * [wrong] was [right] all along at [entry]. [alreadyTyped]: the right word has been typed and counted by
     * itself (the wrong one was deleted), so only what is above that is taught.
     */
    private suspend fun teach(entry: JournalWord, wrong: String, right: String, alreadyTyped: Boolean) {
        val language = entry.languageTag
        val key = entry.learnedKey
        val next = if (alreadyTyped) null else journal.follower(entry)
        val before = corrections.before(key, language)
        val wrongKey = CorrectionJournal.keyOf(wrong)
        val rightKey = CorrectionJournal.keyOf(right)
        val again = before.any { it.wrong == wrongKey && it.right == rightKey }

        val counted = if (alreadyTyped) 1 else 0
        val words = mapOf(wrong to -1, right to 1 - counted).filterValues { it != 0 }
        val pairs = LinkedHashMap<Pair<String, String>, Int>()
        if (key != null) {
            pairs[key to wrong] = -1
            var gain = WEIGHT - counted
            if (again) {
                val counts = wordFrequencyRepository.pairCounts(key, listOf(wrong, right), language)
                val lead = (counts[wrong] ?: 0) - 1 + 1 - (counts[right] ?: 0)
                gain = maxOf(gain, lead)
            }
            pairs[key to right] = gain
        }
        if (next?.learnedKey != null) {
            val mark = (next.boundary as? PairBoundary.Boundary.After)?.mark
            pairs[PairBoundary.Boundary.After(wrongKey, mark).key to next.word] = -1
            pairs[PairBoundary.Boundary.After(rightKey, mark).key to next.word] = 1
        }
        val counts = wordFrequencyRepository.adjust(language, CountChange(words, pairs))
        val plainNext = next?.takeIf { (it.boundary as? PairBoundary.Boundary.After)?.mark == null }
        val changes = corrections.record(language, wrongKey, rightKey, key, plainNext?.let { CorrectionJournal.keyOf(it.word) })
        if (alreadyTyped) {
            onLearned()
        } else {
            entry.undo = JournalWord.Undo(wrong, entry.rivals, counts, changes, next?.id)
        }
    }

    // ---- a tap on the word in the text ----------------------------------------------------------------

    /** A tap picked up [word] at [start]; the caret stood at [caretBefore] until then. */
    fun onWordTapped(word: String, start: Int, caretBefore: Int) {
        // A second tap before correcting: the place to return to is still the first one.
        tapped = Tapped(word, start, maxOf(caretBefore, tapped?.returnTo ?: -1))
    }

    /** True when [word] is the word a tap picked up, unchanged: committing it again teaches nothing new. */
    fun isTapped(word: String): Boolean =
        tapped?.let { it.word == state.displayBuffer && it.word.equals(word, ignoreCase = true) } == true

    /**
     * [word] was picked for the word a tap picked up: correct it like a tap in the strip and put the caret
     * back where it was. False when no tapped word is being corrected.
     */
    fun correctTapped(word: String, languageTag: String): Boolean {
        val tap = tapped ?: return false
        if (tap.word.equals(word, ignoreCase = true)) return false
        tapped = null
        if (tap.word != state.displayBuffer || tap.start != state.composingRegionStart) return false
        val caret = outputBridge.caretPosition() ?: return false
        val end = tap.start + tap.word.length
        if (caret !in tap.start..end) return false
        val text = outputBridge.safeGetTextBeforeCursor(LOOKBACK).dropLast(caret - tap.start)
        val entry = journal.locate(text + tap.word).entries.firstOrNull { it.value == text.length }?.key
            ?: run {
                // Not typed in this field since it opened: known from the text alone. It joins no strip.
                val boundary = PairBoundary.of(text)
                JournalWord(
                    0, languageTag, tap.word, (boundary as? PairBoundary.Boundary.After)?.key, boundary, null, true
                )
            }
        val undone = entry.undo
        entry.undo = null
        outputBridge.coordinateStateClear()
        val back = if (tap.returnTo > end) tap.returnTo + word.length - tap.word.length else tap.start + word.length
        outputBridge.replaceWord(tap.start, tap.word.length, word, back, caretMoves = back != caret)
        state.pendingWordSeparator = false
        finish(entry, entry.word, word) { wrong ->
            // Corrected before: that correction is taken back first, so that this one stands alone.
            if (undone != null) {
                wordFrequencyRepository.adjust(entry.languageTag, undone.counts.inverse())
                corrections.undo(undone.corrections)
                teach(entry, undone.word, word, alreadyTyped = false)
            } else {
                teach(entry, wrong, word, alreadyTyped = false)
            }
        }
        return true
    }

    private fun log(e: Exception, operation: String) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        ErrorLogger.logException(
            component = "CorrectionCoordinator",
            severity = ErrorLogger.Severity.LOW,
            exception = e,
            context = mapOf("operation" to operation)
        )
    }

    companion object {
        /** A correction teaches as much as typing the word this often in that place. */
        const val WEIGHT = 3

        private const val LOOKBACK = 400
        private const val MAX_ITEMS = 8
        private const val MAX_RIVALS = 2
        private const val RIVAL_POOL = 8
        private const val RETYPE_REACH = 3
        private const val REFRESH_DELAY_MS = 120L
    }
}
