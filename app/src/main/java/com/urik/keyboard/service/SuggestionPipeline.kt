package com.urik.keyboard.service

import com.urik.keyboard.data.WordFrequencyRepository
import com.urik.keyboard.data.database.LearnedWord
import com.urik.keyboard.utils.CaseTransformer
import com.urik.keyboard.utils.CursorEditingUtils
import com.urik.keyboard.utils.ErrorLogger
import com.urik.keyboard.utils.KanaTransformUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SuggestionPipeline(
    private val host: SuggestionPipelineHost,
    private val state: InputStateManager,
    private val outputBridge: OutputBridge,
    private val textInputProcessor: TextInputProcessor,
    private val spellCheckManager: SpellCheckManager,
    private val wordLearningEngine: WordLearningEngine,
    private val wordFrequencyRepository: WordFrequencyRepository,
    private val languageManager: LanguageManager,
    private val caseTransformer: CaseTransformer,
    private val scriptConverterRegistry: ScriptConverterRegistry,
    private val serviceScope: CoroutineScope,
    private val corrections: CorrectionCoordinator? = null,
    private val correctionRepository: com.urik.keyboard.data.WordCorrectionRepository? = null
) {
    private var suggestionDebounceJob: Job? = null
    private val suggestionDebounceDelay = SUGGESTION_DEBOUNCE_MS
    var isJapaneseLayout: Boolean = false
        private set

    fun setJapaneseLayout(japanese: Boolean) {
        isJapaneseLayout = japanese
    }

    /**
     * [taps]: the buffer to ask with when the word on show is not itself what was tapped — a word picked up in
     * the text, whose letters are the word's own, not its keys' centres. That word then leads the bar (Space
     * keeps it) and the words the same taps spell come right after it.
     */
    fun requestSuggestions(buffer: String, inputMethod: InputMethod, taps: String? = null) {
        if (state.isSuggestionsDisabled) return
        state.showDegradedIndicator(spellCheckManager.isDegradedMode)
        if (isJapaneseLayout) {
            requestJapaneseSuggestions(buffer)
            return
        }
        val (currentSequence, bufferSnapshot) = state.getSequenceAndBuffer()

        suggestionDebounceJob?.cancel()
        suggestionDebounceJob =
            serviceScope.launch(Dispatchers.Default) {
                try {
                    delay(suggestionDebounceDelay)

                    loadUserCasing()
                    val processed = textInputProcessor.processWordInput(taps ?: bufferSnapshot, inputMethod)
                    val result =
                        if (taps == null && processed is ProcessingResult.Success) {
                            val ranked = rankPeersByContext(processed.wordState.suggestions, bufferSnapshot)
                            if (ranked === processed.wordState.suggestions) {
                                processed
                            } else {
                                processed.copy(wordState = processed.wordState.copy(suggestions = ranked))
                            }
                        } else {
                            processed
                        }

                    withContext(Dispatchers.Main) {
                        if (state.isSequenceCurrent(currentSequence, bufferSnapshot)) {
                            when (result) {
                                is ProcessingResult.Success -> {
                                    state.wordState = result.wordState
                                    // On a FLAT board in cluster mode Space commits from the BAR, so
                                    // the typed buffer — which IS the intended word — must lead it
                                    // (the spell checker excludes exact matches by design). On true
                                    // cluster keys the buffer is centre-letter garbage and stays out.
                                    val typedLeads = state.clusterLayoutActive &&
                                        bufferSnapshot.isNotEmpty() &&
                                        !spellCheckManager.hasClusterAmbiguity(bufferSnapshot)
                                    val rawSuggestions =
                                        if (taps != null) {
                                            val (rivals, others) = result.wordState.suggestions
                                                .filterNot { it.word.equals(bufferSnapshot, ignoreCase = true) }
                                                .partition {
                                                    it.source == "contraction" || spellCheckManager.spellsTaps(it.word, taps)
                                                }
                                            listOf(SpellingSuggestion(bufferSnapshot, 1.0, 0, "typed", true)) +
                                                rivals + others
                                        } else if (typedLeads) {
                                            listOf(SpellingSuggestion(bufferSnapshot, 1.0, 0, "typed")) +
                                                result.wordState.suggestions.filterNot {
                                                    it.word.equals(bufferSnapshot, ignoreCase = true)
                                                }
                                        } else {
                                            result.wordState.suggestions
                                        }
                                    if (rawSuggestions.isNotEmpty() && host.showSuggestions()) {
                                        val displaySuggestions =
                                            storeAndCapitalizeSuggestions(
                                                rawSuggestions,
                                                state.isCurrentWordAtSentenceStart
                                            )
                                        state.pendingSuggestions = displaySuggestions
                                        state.updateSuggestionDisplay(displaySuggestions)
                                    } else {
                                        state.pendingSuggestions = emptyList()
                                        state.clearSuggestionDisplay()
                                    }
                                }

                                is ProcessingResult.Error -> {
                                    state.pendingSuggestions = emptyList()
                                    state.clearSuggestionDisplay()
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    ErrorLogger.logException(
                        component = "SuggestionPipeline",
                        severity = ErrorLogger.Severity.HIGH,
                        exception = e,
                        context = mapOf("operation" to "requestSuggestions")
                    )
                }
            }
    }

    /**
     * Let the word before decide between the words the taps spell in full — "Show me", not "Show we"
     * (白い熊, 2026-12-19); see [ContextPeerRanker]. Cluster keys only: on a flat board the buffer is the
     * word. Applied here, after the spell checker, because its suggestion cache is keyed by the buffer alone
     * and must stay free of the sentence around it. Any failure leaves the list as it came.
     */
    private suspend fun rankPeersByContext(
        suggestions: List<SpellingSuggestion>,
        buffer: String
    ): List<SpellingSuggestion> {
        if (suggestions.size < 2 || !state.clusterLayoutActive || !spellCheckManager.hasClusterAmbiguity(buffer)) {
            return suggestions
        }
        return try {
            val spellsTaps = { word: String -> spellCheckManager.spellsTaps(word, buffer) }
            val peers = ContextPeerRanker.peerWords(suggestions, buffer.length, spellsTaps)
            if (peers.isEmpty()) return suggestions
            val textBefore = withContext(Dispatchers.Main) { outputBridge.safeGetTextBeforeCursor(CONTEXT_LOOKBACK) }
            val context = ContextPeerRanker.contextOf(textBefore, buffer) ?: return suggestions
            val language = languageManager.currentLayoutLanguage.value
            val contraction = suggestions.firstOrNull { it.source == "contraction" }?.word?.lowercase()
            val pairCounts =
                context.pairKey
                    ?.let { wordFrequencyRepository.pairCounts(it, peers + listOfNotNull(contraction), language) }
                    .orEmpty()
            val placed = if (contraction == null) {
                suggestions
            } else {
                val corrected = correctionRepository?.before(context.pairKey, language).orEmpty()
                ContextPeerRanker.rankContractions(
                    suggestions, context, language.split("-").first(), pairCounts, corrected.map { it.wrong to it.right }
                )
            }
            if (peers.size < 2) return placed
            ContextPeerRanker.rerank(
                placed,
                buffer.length,
                context,
                language.split("-").first(),
                pairCounts,
                spellsTaps
            )
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SuggestionPipeline",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "rankPeersByContext")
            )
            suggestions
        }
    }

    fun coordinateStateTransition(newWordState: WordState) {
        if (state.isSuggestionsDisabled) return
        state.wordState = newWordState

        if (newWordState.suggestions.isNotEmpty()) {
            val filteredSuggestions =
                newWordState.suggestions.filterNot { suggestion ->
                    suggestion.word.equals(state.displayBuffer, ignoreCase = true)
                }

            val displaySuggestions =
                storeAndCapitalizeSuggestions(filteredSuggestions, state.isCurrentWordAtSentenceStart)
            state.pendingSuggestions = displaySuggestions
            state.updateSuggestionDisplay(displaySuggestions)
        } else {
            state.pendingSuggestions = emptyList()
            state.clearSuggestionDisplay()
        }
    }

    fun storeAndCapitalizeSuggestions(
        suggestions: List<SpellingSuggestion>,
        isSentenceStart: Boolean = false
    ): List<String> {
        // Inject English contractions only when ENGLISH is the language being typed (the layout language),
        // not the primary language — otherwise typing Czech "id" surfaced the English contraction "I'd".
        val withContractions =
            Contractions.injectForWord(suggestions, state.displayBuffer, host.currentLayoutLanguage())
        // Proper nouns and the English pronoun take their cased surface HERE, before the raw list is stored,
        // so the bar shows exactly what a selection commits (recaseForCommit re-derives from this list).
        val properCased = withProperCasing(withContractions)
        state.currentRawSuggestions = properCased
        return capitalizeSuggestions(properCased, isSentenceStart)
    }

    /**
     * Swap every plain (non-preserve-case) suggestion for its proper-cased surface where one exists —
     * the English pronoun ("i" -> "I", "i'm" -> "I'm") and the dictionary's proper-casing overlay
     * ("czech" -> "Czech", "monday" -> "Monday"; the bundled dictionaries are all-lowercase, see
     * `tools/case_dictionaries.sh`). The result carries preserveCase so sentence-start / shift casing keeps
     * the surface rather than re-deriving it, and the typed lead on a flat board takes it too, so "czech"
     * typed and Space-committed becomes "Czech" (long-press Space still commits the literal). A learned
     * word already arrives preserve-case with the casing you taught it, and is left alone — unless that is
     * plain lower case and your own dictionary spells the word with a capital.
     */
    private fun withProperCasing(suggestions: List<SpellingSuggestion>): List<SpellingSuggestion> {
        val lang = host.currentLayoutLanguage().split("-").first()
        if (lang in CASELESS_LANGUAGES) return suggestions
        return withSpellings(suggestions, lang).map { suggestion ->
            if (suggestion.source == SPELLING_SOURCE) return@map suggestion
            if (suggestion.preserveCase) {
                // An own word added in lower case still takes the capital at the beginning of a sentence.
                if (suggestion.source == "userdict" && suggestion.word.all { it.isLowerCase() || it in " '’-" }) {
                    return@map suggestion.copy(preserveCase = false)
                }
                val own = suggestion.word.takeIf { suggestion.source == "learned" && it.none(Char::isUpperCase) }
                    ?.let { spellCheckManager.userCasing(it, lang) }
                return@map if (own == null) suggestion else suggestion.copy(word = own)
            }
            val proper = properSurface(suggestion.word, lang) ?: return@map suggestion
            if (proper == suggestion.word) suggestion else suggestion.copy(word = proper, preserveCase = true)
        }
    }

    /**
     * A word that has two spellings ("Polish" and "polish") is offered in both, side by side where the first of
     * them stood; the word before decides which comes first (白い熊, 2026-12-31). Two exceptions: the next-word
     * row offers only the spelling written here before, once there is one, and what was TYPED on a flat board
     * keeps its lead until this place has shown another. The plain spelling is not preserve-case: at the
     * beginning of a sentence the two become one, and [capitalizeSuggestions] shows it once.
     */
    private fun withSpellings(suggestions: List<SpellingSuggestion>, lang: String): List<SpellingSuggestion> {
        if (suggestions.none { spellCheckManager.hasSpellings(it.word, lang) }) return suggestions
        val key = placeKey(state.displayBuffer)
        val done = HashSet<String>()
        return suggestions.flatMap { suggestion ->
            val spellings = spellCheckManager.spellingsAfter(suggestion.word, lang, key)
            if (spellings.isEmpty()) return@flatMap listOf(suggestion)
            if (!done.add(suggestion.word.lowercase())) return@flatMap emptyList()
            val knownHere = spellings.any { it.usedHere > 0 }
            val surfaces = when {
                suggestion.source == "bigram" && knownHere -> spellings.filter { it.usedHere > 0 }.map { it.surface }
                suggestion.source == "typed" &&
                    (suggestion.preserveCase || !knownHere || suggestion.word.any(Char::isUpperCase)) ->
                    (listOf(suggestion.word) + spellings.map { it.surface }).distinct()
                else -> spellings.map { it.surface }
            }
            surfaces.map {
                suggestion.copy(word = it, source = SPELLING_SOURCE, preserveCase = it.any(Char::isUpperCase))
            }
        }
    }

    /** What a pair is stored under for the word begun by [composing], read off the field; null without one. */
    private fun placeKey(composing: String): String? {
        val text = outputBridge.safeGetTextBeforeCursor(PAIR_LOOKBACK)
        val before = if (composing.isNotEmpty() && text.endsWith(composing, true)) text.dropLast(composing.length) else text
        return (PairBoundary.of(before) as? PairBoundary.Boundary.After)?.key
    }

    /**
     * The spellings of a SWIPED [word], best first, or none when it has only one. The word swiped before may
     * still be composing: it is the word before, not part of this one.
     */
    fun spellingsOfSwiped(word: String): List<String> {
        val lang = host.currentLayoutLanguage().split("-").first()
        if (lang in CASELESS_LANGUAGES || !spellCheckManager.hasSpellings(word, lang)) return emptyList()
        return spellCheckManager.spellingsAfter(word, lang, placeKey("")).map { it.surface }
    }

    /** Never lets a failure here cost the bar its suggestions. */
    suspend fun loadUserCasing() {
        try {
            spellCheckManager.loadUserCasing(host.currentLayoutLanguage())
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            ErrorLogger.logException(
                component = "SuggestionPipeline",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "loadUserCasing")
            )
        }
    }

    /**
     * Remember which spelling of [word] was written after which word. False at the beginning of a sentence:
     * the capital there proves nothing, so neither spelling is credited with it.
     */
    private fun noteSpelling(word: String, language: String): Boolean {
        val lang = language.split("-").first()
        if (lang in CASELESS_LANGUAGES || !spellCheckManager.hasSpellings(word, lang)) return true
        val text = outputBridge.safeGetTextBeforeCursor(PAIR_LOOKBACK)
        val composing = state.displayBuffer
        val committed = text.trimEnd()
        val before = when {
            composing.isNotEmpty() && text.endsWith(composing, true) -> text.dropLast(composing.length)
            composing.isEmpty() && committed.endsWith(word, true) -> committed.dropLast(word.length)
            else -> text
        }
        if (host.shouldAutoCapitalize(before)) return false
        spellCheckManager.recordSpelling(word, lang, (PairBoundary.of(before) as? PairBoundary.Boundary.After)?.key)
        return true
    }

    /** The proper-cased surface of [word] in [lang], pronoun rule first, then the dictionary overlay. */
    private fun properSurface(word: String, lang: String): String? {
        if (lang == "en") {
            EnglishPronounCorrection.capitalize(word.lowercase())?.let { return it }
        }
        return spellCheckManager.properCasing(word, lang)
    }

    /**
     * The proper-cased surface of [word] on the current layout language, or null when it has none — for
     * callers that build their own bar (the swipe path), so a swiped "czech" is shown and committed as
     * "Czech" like a typed one.
     */
    fun properCasingFor(word: String): String? {
        val lang = host.currentLayoutLanguage().split("-").first()
        if (lang in CASELESS_LANGUAGES) return null
        // One of two spellings is what it is; no list may turn it into the other.
        if (spellCheckManager.hasSpellings(word, lang)) return word.takeIf { it.any(Char::isUpperCase) }
        return properSurface(word, lang)
    }

    /**
     * The keyboard casing state to apply to suggestions, normalised so the bar shows EXACTLY what a commit
     * will insert. Manual shift on the current word is honoured even after the live shift latch has cleared;
     * everything else (caps-lock, auto-shift) is read straight from the keyboard state. Used for both the
     * displayed bar strings and the committed form so the two can never diverge.
     */
    private fun effectiveKeyboardState(): com.urik.keyboard.model.KeyboardState {
        val keyboardState = host.getKeyboardState()
        return if (state.isCurrentWordManualShifted && !keyboardState.isShiftPressed && !keyboardState.isCapsLockOn) {
            keyboardState.copy(isShiftPressed = true, isAutoShift = false)
        } else {
            keyboardState
        }
    }

    fun capitalizeSuggestions(suggestions: List<SpellingSuggestion>, isSentenceStart: Boolean = false): List<String> {
        val lang = host.currentLayoutLanguage().split("-").first()
        if (lang in CASELESS_LANGUAGES) {
            return suggestions.map { it.word }
        }
        // The bar must show the case that will actually be committed: manual shift / caps-lock AND the
        // sentence-start auto-capital all apply here, exactly as recaseForCommit applies them on selection.
        // Both paths share effectiveKeyboardState() + isCurrentWordAtSentenceStart so display == commit.
        val sentenceStart = isSentenceStart || state.isCurrentWordAtSentenceStart
        // Two spellings of one word can read the same here ("Polish" / "polish" at the start of a sentence).
        return caseTransformer.applyCasingToSuggestions(suggestions, effectiveKeyboardState(), sentenceStart).distinct()
    }

    /**
     * The full candidate list for the expandable "more candidates" pane. For a typed word it re-queries the
     * cluster DAWG for many candidates; for the empty-buffer next-word state it returns the current bigram
     * list. Cased like the bar (dictionary case under auto-caps; the commit re-cases on selection).
     */
    fun expandedClusterCandidates(maxResults: Int = 48): List<String> {
        val buffer = state.displayBuffer
        // Empty buffer: the pending row IS the (bigram / custom default) list — already merged. For a typed
        // word, re-query the DAWG, then append the custom row AFTER the predictions so the pane shows the
        // same predictions-then-custom ordering as the bar. (Bug C — custom entries in the expand pane.)
        if (buffer.isEmpty()) return state.withCustomRow(state.pendingSuggestions)
        // The cluster candidates belong to the active LAYOUT language (the bands are its), NOT the primary
        // language — using the primary made a Czech expand-pane list English words. (Cross-language pollution.)
        val lang = host.currentLayoutLanguage().split("-").first()
        val words = spellCheckManager.clusterCandidatesFor(buffer, lang, maxResults)
        if (words.isEmpty()) return state.withCustomRow(state.pendingSuggestions)
        val predictions =
            capitalizeSuggestions(withProperCasing(words.map { SpellingSuggestion(it, 0.0, 0, "cluster") }))
                .distinct()
        return state.withCustomRow(predictions)
    }

    /**
     * Re-case a chosen candidate for commit. The bar already shows the committed form (capitalizeSuggestions
     * uses the same effectiveKeyboardState() + isCurrentWordAtSentenceStart), so this is normally idempotent;
     * it stays as a safety net for the manual-shift latch having cleared between display and selection.
     */
    /**
     * Capitalise a standalone English pronoun ("i" -> "I", "i'm" -> "I'm", …) on an English layout; any other
     * word, or a non-English layout, is returned unchanged. Used so a cluster candidate commit matches the
     * casing the non-cluster auto-correct path already produces. (Bug D.)
     */
    private fun applyPronounCorrection(word: String): String {
        val lang = host.currentLayoutLanguage().split("-").first()
        if (lang != "en") return word
        return EnglishPronounCorrection.capitalize(word.lowercase()) ?: word
    }

    private fun recaseForCommit(displayed: String): String {
        if (displayed.isEmpty()) return displayed
        val lang = host.currentLayoutLanguage().split("-").first()
        if (lang in CASELESS_LANGUAGES) return displayed
        // Re-derive from the raw suggestion (preserving its preserveCase flag) so a learned/proper-noun
        // candidate is cased on commit exactly as it was shown in the bar.
        // The exact spelling first: "Polish" and "polish" may both be in the bar.
        val raw = state.currentRawSuggestions.firstOrNull { it.word == displayed }
            ?: state.currentRawSuggestions.firstOrNull { it.word.equals(displayed, ignoreCase = true) }
        val suggestion = raw ?: SpellingSuggestion(displayed, 0.0, 0)
        return caseTransformer.applyCasing(suggestion, effectiveKeyboardState(), state.isCurrentWordAtSentenceStart)
    }

    /**
     * Learn the just-committed SURFACE casing when it is unambiguously deliberate — entirely upper-case ("OK")
     * or internally capitalised ("iPhone"): casings that sentence-start auto-capitalisation can never produce.
     * Runs even when a lower-case form ("ok") is a dictionary word (so [learnWordAndInvalidateCache]'s in-dict
     * short-circuit would skip it), so the exact casing you commit — notably on the cluster — is offered next
     * time via the preserve-case learned-heavy path. A plain first-letter "Ok" is intentionally NOT learned (it
     * can't be told apart from an auto-capital).
     */
    private suspend fun learnCommittedCasing(committed: String) {
        if (isJapaneseLayout) return
        // A single letter has NO deliberate-casing signal: sentence-start auto-cap makes it "all-caps"
        // ("A" for Czech "a"), and learning that surface poisons the bar — the preserve-case "A" then
        // shadows the hugely frequent lowercase dictionary word forever.
        if (committed.length < 2) return
        val lang = host.currentLayoutLanguage().split("-").first()
        if (lang in CASELESS_LANGUAGES) return
        // casingIntentScore: 0 = all-lower, 2 = first-letter-only (ambiguous with auto-cap) → skip both;
        // 1/3 = all-upper, 4 = internal caps → deliberate, worth remembering.
        val score = LearnedWord.casingIntentScore(committed)
        if (score == 0 || score == 2) return
        try {
            if (!textInputProcessor.getCurrentSettings().isWordLearningEnabled) return
            if (wordLearningEngine.learnWord(committed, InputMethod.TYPED).isSuccess) {
                spellCheckManager.invalidateWordCache(committed)
                textInputProcessor.invalidateWord(committed)
            }
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SuggestionPipeline",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "learnCommittedCasing")
            )
        }
    }

    fun showBigramPredictions() {
        if (state.requiresDirectCommit ||
            state.isSuggestionsDisabled ||
            !host.showSuggestions() ||
            state.lastCommittedWord.isBlank()
        ) {
            return
        }

        serviceScope.launch {
            try {
                // Next-word (bigram) prediction needs a real PRECEDING word still in the field. At the very
                // start of input / on an empty line there's no preceding word — lastCommittedWord can still
                // hold a stale value from an earlier line, which would wrongly resurrect a bigram that a plain
                // Space would then commit. Gate on actual non-blank text before the cursor; when there's none,
                // show the custom default row instead of a bigram. (Bug A.)
                // Use the CURRENT LINE only (text after the last newline): after Enter the field still holds the
                // previous line's text, so a whole-buffer check wouldn't see that this line is empty.
                val textBeforeForGate = outputBridge.safeGetTextBeforeCursor(200).substringAfterLast('\n')
                if (textBeforeForGate.isBlank()) {
                    withContext(Dispatchers.Main) {
                        if (state.displayBuffer.isEmpty()) {
                            state.isShowingBigramPredictions = false
                            state.pendingSuggestions = emptyList()
                            state.clearSuggestionDisplay()
                        }
                    }
                    return@launch
                }

                // Read next-word predictions under the LAYOUT language (what's being typed) — the same tag
                // recordWordUsage writes bigrams under. Using the primary language here meant typing Czech
                // surfaced stale English bigrams and never the Czech ones just recorded. (Mirror of the
                // learning/usage layout-language fix.)
                val currentLanguage = languageManager.currentLayoutLanguage.value
                val bigramCount =
                    if (state.clusterLayoutActive) SpellCheckManager.CLUSTER_BAR_POOL else host.effectiveSuggestionCount()
                // Looked up under what really stands before the cursor — "it", or "it." once the period is
                // typed — so a sentence end offers what usually opens the next sentence. See [PairBoundary].
                val allPredictions =
                    predictionKeyFor(textBeforeForGate)
                        ?.let { wordFrequencyRepository.getBigramPredictions(it, currentLanguage, bigramCount) }
                        .orEmpty()

                val predictions = allPredictions.filter { !spellCheckManager.isWordBlacklisted(it) }
                val predictsAfterNumber = state.lastCommittedWord.let { word ->
                    word.any { it.isDigit() } && word.none { it.isLetter() }
                }

                if (predictions.isNotEmpty() && state.displayBuffer.isEmpty()) {
                    loadUserCasing()
                    val suggestionObjects =
                        predictions.mapIndexed { index, word ->
                            SpellingSuggestion(
                                word = word,
                                confidence = 0.85 - index * 0.02,
                                ranking = index,
                                source = "bigram",
                                preserveCase = false
                            )
                        }
                    val bigramSentenceStart = host.shouldAutoCapitalize(textBeforeForGate)
                    val displayPredictions = storeAndCapitalizeSuggestions(suggestionObjects, bigramSentenceStart)
                    withContext(Dispatchers.Main) {
                        if (state.displayBuffer.isEmpty()) {
                            state.isShowingBigramPredictions = true
                            state.pendingSuggestions = displayPredictions
                            state.updateSuggestionDisplay(displayPredictions)
                            // After a number the next word is TAP-ONLY (白い熊, 2026-11-09): "1." + Space must
                            // give the list item "1. ", not "1.57" off a next-word prediction for "1".
                            if (predictsAfterNumber) state.clearCandidateSelection()
                        }
                    }
                }
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.LOW,
                    exception = e,
                    context = mapOf("operation" to "showBigramPredictions")
                )
            }
        }
    }

    suspend fun learnWordAndInvalidateCache(word: String, inputMethod: InputMethod): Boolean = try {
        val settings = textInputProcessor.getCurrentSettings()
        if (!settings.isWordLearningEnabled) {
            return true
        }

        recordWordUsage(word)

        val isInDictionary = spellCheckManager.isWordInDictionary(word)
        if (isInDictionary) {
            // The dictionary hit is case-insensitive ("OK" hits "ok"), which used to drop a deliberately-cased
            // surface right here — typing OK via shift-per-letter + long-space never learned "OK". All-caps and
            // internally-capitalised forms (casings auto-capitalisation can never produce) now fall through and
            // are learned, so the exact casing is offered next time; ambiguous ones ("Ok", "ok") stay skipped.
            val score = LearnedWord.casingIntentScore(word)
            if (score == 0 || score == 2) return true
        }

        val learnResult = wordLearningEngine.learnWord(word, inputMethod)
        if (learnResult.isSuccess) {
            spellCheckManager.invalidateWordCache(word)
            spellCheckManager.removeFromBlacklist(word)
            textInputProcessor.invalidateWord(word)
            true
        } else {
            false
        }
    } catch (e: Exception) {
        ErrorLogger.logException(
            component = "SuggestionPipeline",
            severity = ErrorLogger.Severity.HIGH,
            exception = e,
            context = mapOf("operation" to "learnWordAndInvalidateCache")
        )
        false
    }

    /** A list number ("1.") and the scripts written without spaces keep the plain previous-word pairs. */
    private fun usesPlainPairs(): Boolean {
        val last = state.lastCommittedWord
        return last.any { it.isDigit() } && last.none { it.isLetter() } ||
            host.currentLayoutLanguage().split("-").first() in CASELESS_LANGUAGES
    }

    /**
     * What the pair ending in [word] is stored under, read off the field: the word before it, that word
     * with its mark when punctuation stands between ("it." → "What"), or null when no pair belongs here —
     * see [PairBoundary]. Falls back to the remembered previous word only when the field cannot be read.
     */
    private fun pairKeyFor(word: String): String? {
        val remembered = state.lastCommittedWord.takeIf { it.isNotBlank() }
        if (usesPlainPairs()) return remembered
        val text = try {
            outputBridge.safeGetTextBeforeCursor(PAIR_LOOKBACK)
        } catch (_: Exception) {
            ""
        }
        return when (val boundary = boundaryBefore(text, word)) {
            is PairBoundary.Boundary.After -> boundary.key
            PairBoundary.Boundary.None -> null
            PairBoundary.Boundary.Unknown -> remembered
        }
    }

    /**
     * Where [word] stands. A next-word prediction is counted while the text still ends with the word before
     * it ("They live " + "in") — that word is its boundary, not the one before that.
     */
    private fun boundaryBefore(text: String, word: String): PairBoundary.Boundary {
        val notThereYet = state.displayBuffer.isEmpty() &&
            !text.trimEnd { !PairBoundary.isWordChar(it) && it != '\n' }.endsWith(word, ignoreCase = true)
        return if (notThereYet) PairBoundary.of(text) else PairBoundary.before(text, word)
    }

    /**
     * What the next-word row is looked up under, with the cursor standing in [textBefore] where the next
     * word will begin; null when nothing should be predicted there.
     */
    private fun predictionKeyFor(textBefore: String): String? {
        if (usesPlainPairs()) return state.lastCommittedWord
        return when (val boundary = PairBoundary.of(textBefore)) {
            is PairBoundary.Boundary.After -> boundary.key
            else -> null
        }
    }

    internal fun recordWordUsage(word: String, chosen: Boolean = false) {
        try {
            // Record under the LAYOUT language (the language actually being typed), NOT the primary language.
            // The cluster/learned suggestion paths query per active language, so usage stored under the primary
            // (e.g. "en" while typing Czech) would never boost the Czech candidates — your typed words would
            // never climb. (currentLanguage = primary; currentLayoutLanguage = what you're typing now.)
            val currentLanguage = languageManager.currentLayoutLanguage.value
            wordFrequencyRepository.incrementFrequency(word, currentLanguage)
            // Promote a matching user-dictionary entry so words/shortcuts/readings you reuse climb to #1.
            // A word of two spellings is counted under the one written, and not at the beginning of a sentence.
            if (noteSpelling(word, currentLanguage)) spellCheckManager.recordUserDictionaryUse(currentLanguage, word)
            // Your history is what the bar ranks by, so every cached suggestion list is now stale. This is
            // the ONLY invalidation an in-dictionary word gets — [learnWordAndInvalidateCache] returns at its
            // in-dictionary check, before its own — and it is what lets a word typed once lead the row the
            // very next time its first letters are tapped, instead of after the cache happens to evict.
            // The text processor keeps lists of its own in front of the spell checker's: both must go.
            spellCheckManager.invalidateWordCache(word)
            textInputProcessor.invalidateWord(word)

            val pairKey = pairKeyFor(word)
            pairKey?.let { wordFrequencyRepository.recordBigram(it, word, currentLanguage) }
            if (corrections != null && !state.isSecureField) {
                val text = outputBridge.safeGetTextBeforeCursor(PAIR_LOOKBACK)
                corrections.onWordLearned(
                    word, currentLanguage, pairKey, boundaryBefore(text, word), text, state.displayBuffer, chosen
                )
            }
            state.lastCommittedWord = word
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SuggestionPipeline",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "recordWordUsage")
            )
        }
    }

    suspend fun confirmAndLearnWord(checkAutoCapitalization: (String) -> Unit) {
        withContext(Dispatchers.Main) {
            val wordToLearn = state.pendingWordForLearning

            state.isActivelyEditing = true

            if (wordToLearn != null) {
                learnWordAndInvalidateCache(wordToLearn, InputMethod.TYPED)
            }

            outputBridge.beginBatchEdit()
            try {
                val lang = host.currentLayoutLanguage().split("-").first()
                if (lang == "en" && state.displayBuffer.isNotEmpty()) {
                    val corrected = EnglishPronounCorrection.capitalize(state.displayBuffer.lowercase())
                    if (corrected != null && corrected != state.displayBuffer) {
                        state.onPronounCapitalized(corrected)
                        outputBridge.setComposingText(corrected, 1)
                    }
                }
                if (state.displayBuffer.isNotEmpty()) {
                    outputBridge.updateLastCommittedWord(state.displayBuffer)
                }
                outputBridge.finishComposingText()
                outputBridge.commitText(" ")
                state.clearInternalStateOnly()
                showBigramPredictions()
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "confirmAndLearnWord")
                )
                outputBridge.finishComposingText()
                outputBridge.commitText(" ")
                state.clearInternalStateOnly()
            } finally {
                outputBridge.endBatchEdit()
            }

            val textBefore = outputBridge.safeGetTextBeforeCursor(50)
            checkAutoCapitalization(textBefore)
        }
    }

    suspend fun coordinateSuggestionSelection(
        suggestion: String,
        checkAutoCapitalization: (String) -> Unit,
        appendSpace: Boolean = true
    ) {
        withContext(Dispatchers.Main) {
            try {
                val actualCursorPos = outputBridge.safeGetCursorPosition()

                if (state.composingRegionStart != -1 && state.displayBuffer.isNotEmpty()) {
                    @Suppress("UnnecessaryParentheses")
                    val expectedCursorRange =
                        state.composingRegionStart..(state.composingRegionStart + state.displayBuffer.length)
                    if (actualCursorPos !in expectedCursorRange) {
                        outputBridge.invalidateComposingStateOnCursorJump()
                        return@withContext
                    }
                }

                state.isActivelyEditing = true

                // A word tapped in the text and corrected here: the text, the learning and the caret are all
                // put right by the same step as a tap in the correction strip.
                val language = languageManager.currentLayoutLanguage.value
                if (corrections != null && !isJapaneseLayout &&
                    corrections.correctTapped(applyPronounCorrection(recaseForCommit(suggestion)), language)
                ) {
                    showBigramPredictions()
                    checkAutoCapitalization(outputBridge.safeGetTextBeforeCursor(50))
                    return@withContext
                }

                // The same word again (a tap into it, then Space) was counted when it was typed.
                if (corrections?.isTapped(suggestion) != true) {
                    val first = state.pendingSuggestions.firstOrNull()
                    recordWordUsage(suggestion, chosen = first != null && first != suggestion)
                } else if (suggestion != state.displayBuffer) {
                    noteSpelling(suggestion, language)
                }
                // Standalone English pronoun: a cluster candidate of "i" (or "i'm"/"i'll"/…) must commit as
                // "I". The non-cluster Space path applies this via its AutocorrectDecision branches, but a
                // cluster commit goes straight through here, so apply pronoun correction to the recased form
                // (no-op for any other word / non-English layout). (Bug D.)
                val committed = applyPronounCorrection(recaseForCommit(suggestion))
                // Remember the exact casing committed here (e.g. all-caps "OK") so it's offered next time — even
                // for a cased variant of a dictionary word. Fire-and-forget so it never delays the commit.
                serviceScope.launch { learnCommittedCasing(committed) }

                // Japanese text has no inter-word spaces: committing a converted/selected Japanese candidate
                // (the first Space accepts the highlighted conversion, a tap accepts a tapped one) must insert
                // the surface ONLY, with no trailing " ". Every other (Latin / cluster) path still appends a
                // space so words stay separated — except when the caller suppresses it ([appendSpace] = false,
                // the cluster Enter path: "OK⏎", not "OK ⏎"), and except when the text already continues with
                // whitespace/punctuation right after the composing region (a tap-recompose correction mid-
                // sentence, or typing a word in front of existing text) — appending there would double the
                // space. The cursor math below accounts for it via [trailingSpaceLen]. (Japanese FIX 1.)
                val suppressedTrailing =
                    !isJapaneseLayout && appendSpace && trailingSpaceSuppressedByNextChar(actualCursorPos)
                val trailing = if (isJapaneseLayout || !appendSpace || suppressedTrailing) "" else " "
                val trailingSpaceLen = trailing.length
                // A word committed with NOTHING typed — a next-word prediction, by Space or by tap — starts
                // a new word just as a typed letter does, so it owes the same separator: the space the word
                // before it suppressed inside a pair ("(recording|)" + "rules" -> "(recording rules)", not
                // "(recordingrules)", 白い熊 2026-12-22), or the one after a closing bracket. The typed and
                // the swiped word insert it themselves (LetterInputHandler, SwipeWordHandler).
                val leading =
                    if (isJapaneseLayout || state.displayBuffer.isNotEmpty()) {
                        ""
                    } else {
                        val before = outputBridge.safeGetTextBeforeCursor(2)
                        val owed = state.consumePendingWordSeparator() ||
                            CursorEditingUtils.needsSpaceAfterClosingPair(before)
                        if (CursorEditingUtils.predictionNeedsLeadingSpace(owed, before)) " " else ""
                    }

                outputBridge.beginBatchEdit()
                try {
                    outputBridge.commitText("$leading$committed$trailing")
                    // The suppressed space was also the next word's separator — remember to insert
                    // it when (and only when) another word actually starts here.
                    state.pendingWordSeparator = suppressedTrailing

                    val expectedNewPosition =
                        if (state.composingRegionStart != -1) {
                            state.composingRegionStart + committed.length + trailingSpaceLen
                        } else {
                            actualCursorPos + leading.length + committed.length + trailingSpaceLen
                        }
                    state.selectionStateTracker.setExpectedPositionAfterOperation(expectedNewPosition)
                    state.lastKnownCursorPosition = expectedNewPosition

                    outputBridge.coordinateStateClear()
                    showBigramPredictions()

                    val textBefore = outputBridge.safeGetTextBeforeCursor(50)
                    checkAutoCapitalization(textBefore)
                } finally {
                    outputBridge.endBatchEdit()
                }
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "coordinateSuggestionSelection")
                )
                outputBridge.coordinateStateClear()
            }
        }
    }

    /**
     * True when the character immediately after the composing region (or after the cursor when nothing
     * is composing) is whitespace or punctuation — a commit there must not append its own trailing space.
     */
    private fun trailingSpaceSuppressedByNextChar(actualCursorPos: Int): Boolean {
        val regionEnd =
            if (state.composingRegionStart != -1 && state.displayBuffer.isNotEmpty()) {
                state.composingRegionStart + state.displayBuffer.length
            } else {
                actualCursorPos
            }
        val skip = (regionEnd - actualCursorPos).coerceAtLeast(0)
        val lookahead: String? = outputBridge.safeGetTextAfterCursor(skip + 1)
        return CursorEditingUtils.trailingSpaceSuppressedByNextChar(lookahead?.getOrNull(skip))
    }

    /**
     * Commit the text from the edit-word overlay VERBATIM over the composing (underlined) word — no
     * re-casing, no pronoun correction, no learning: the user typed exactly what they want, possibly
     * several words ("Jak se") or trailing punctuation ("kina?"). Trailing space follows the same
     * next-char rule as a candidate commit; with no composing region it inserts at the cursor.
     */
    suspend fun commitEditedWord(edited: String, checkAutoCapitalization: (String) -> Unit) {
        if (edited.isEmpty()) return
        withContext(Dispatchers.Main) {
            try {
                val actualCursorPos = outputBridge.safeGetCursorPosition()

                // If the composing region was invalidated while the overlay was open, re-underline the
                // word at the cursor so the commit REPLACES it instead of inserting a duplicate.
                if (state.composingRegionStart == -1 || state.displayBuffer.isEmpty()) {
                    outputBridge.attemptRecompositionAtCursor(actualCursorPos)
                }

                if (state.composingRegionStart != -1 && state.displayBuffer.isNotEmpty()) {
                    @Suppress("UnnecessaryParentheses")
                    val expectedCursorRange =
                        state.composingRegionStart..(state.composingRegionStart + state.displayBuffer.length)
                    if (actualCursorPos !in expectedCursorRange) {
                        outputBridge.invalidateComposingStateOnCursorJump()
                        return@withContext
                    }
                }

                state.isActivelyEditing = true

                val suppressedTrailing =
                    !isJapaneseLayout && trailingSpaceSuppressedByNextChar(actualCursorPos)
                val trailing = if (isJapaneseLayout || suppressedTrailing) "" else " "

                outputBridge.beginBatchEdit()
                try {
                    outputBridge.commitText("$edited$trailing")
                    state.pendingWordSeparator = suppressedTrailing

                    val base =
                        if (state.composingRegionStart != -1) state.composingRegionStart else actualCursorPos
                    val expectedNewPosition = base + edited.length + trailing.length
                    state.selectionStateTracker.setExpectedPositionAfterOperation(expectedNewPosition)
                    state.lastKnownCursorPosition = expectedNewPosition

                    outputBridge.coordinateStateClear()

                    val textBefore = outputBridge.safeGetTextBeforeCursor(50)
                    checkAutoCapitalization(textBefore)
                } finally {
                    outputBridge.endBatchEdit()
                }
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "commitEditedWord")
                )
                outputBridge.coordinateStateClear()
            }
        }
    }

    /**
     * Commit a tapped custom-row entry: insert its literal text verbatim (no re-casing, no spell-learning,
     * no bigram recording — it isn't a dictionary word). Any in-progress composing region is finished first
     * so the entry appends after the typed buffer rather than replacing it. Mirrors the post-commit cleanup
     * of a normal selection so Space/tap stay consistent and the custom default row re-shows afterwards.
     */
    suspend fun coordinateCustomSuggestionSelection(entry: String, checkAutoCapitalization: (String) -> Unit) {
        withContext(Dispatchers.Main) {
            try {
                state.isActivelyEditing = true
                outputBridge.beginBatchEdit()
                try {
                    outputBridge.finishComposingText()
                    outputBridge.commitText(entry, 1)
                    state.clearInternalStateOnly()
                    showBigramPredictions()
                    val textBefore = outputBridge.safeGetTextBeforeCursor(50)
                    checkAutoCapitalization(textBefore)
                } finally {
                    outputBridge.endBatchEdit()
                }
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "coordinateCustomSuggestionSelection")
                )
                outputBridge.coordinateStateClear()
            }
        }
    }

    /**
     * Commit a special-token result: [prefix] + [suffix], leaving the cursor BETWEEN them for a cursor pair
     * like `(…)`. An empty [suffix] is a plain commit (a date template or a literal). The pair is committed as
     * one string, then the caret is walked back over [suffix] via [moveCursorLeft] (a real LEFT keypress) —
     * `commitText(_, 0)` is not honoured by every editor, but caret-left navigation is. Mirrors
     * [coordinateCustomSuggestionSelection]'s finish-composing → commit → state-clear flow.
     *
     * A PAIR opens a group, exactly like a typed `(`: dropped straight after a word („Ahoj|“ + `(…)`) it
     * would glue as „Ahoj()“, because the word commit inside quotes suppressed the space that would
     * normally separate them. So it writes that space itself, on the same rule a typed opener uses.
     */
    suspend fun coordinateSpecialCommit(
        prefix: String,
        suffix: String,
        moveCursorLeft: () -> Unit,
        checkAutoCapitalization: (String) -> Unit
    ) {
        withContext(Dispatchers.Main) {
            try {
                state.isActivelyEditing = true
                outputBridge.beginBatchEdit()
                try {
                    outputBridge.finishComposingText()
                    // A bracket pair straight after a closing bracket glues to it — "[666][|]" — taking
                    // back the space the closer brought with it, like the typed opener does.
                    val beforePair = outputBridge.safeGetTextBeforeCursor(2)
                    val gluesToCloser = prefix.length == 1 &&
                        CursorEditingUtils.opensAgainstClosingBracket(
                            prefix.single(),
                            beforePair,
                            state.bracketAddedSpace
                        )
                    state.bracketAddedSpace = false
                    if (gluesToCloser && beforePair.endsWith(" ")) {
                        outputBridge.deleteSurroundingText(1, 0)
                    }
                    // Japanese writes without inter-word spaces (「…」 must hug the text), and a space
                    // injected into "example.com/(" would break the address.
                    val leading = if (
                        !gluesToCloser &&
                        suffix.isNotEmpty() &&
                        !isJapaneseLayout &&
                        !state.isUrlOrEmailField &&
                        CursorEditingUtils.needsSpaceBeforeOpeningPair(
                            outputBridge.safeGetTextBeforeCursor(1)
                        )
                    ) {
                        " "
                    } else {
                        ""
                    }
                    outputBridge.commitText(leading + prefix + suffix, 1)
                    state.clearInternalStateOnly()
                    showBigramPredictions()
                    checkAutoCapitalization(outputBridge.safeGetTextBeforeCursor(50))
                } finally {
                    outputBridge.endBatchEdit()
                }
                repeat(suffix.length) { moveCursorLeft() }
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "coordinateSpecialCommit")
                )
                outputBridge.coordinateStateClear()
            }
        }
    }

    /** Run a special-token editor action ([performAction] = the service dispatcher) after finishing any word. */
    suspend fun coordinateSpecialAction(performAction: () -> Unit) {
        withContext(Dispatchers.Main) {
            try {
                state.isActivelyEditing = true
                outputBridge.finishComposingText()
                state.clearInternalStateOnly()
                performAction()
                showBigramPredictions()
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "coordinateSpecialAction")
                )
                outputBridge.coordinateStateClear()
            }
        }
    }

    suspend fun coordinatePostCommitReplacement(
        selectedSuggestion: String,
        replacementState: PostCommitReplacementState,
        checkAutoCapitalization: (String) -> Unit
    ) {
        withContext(Dispatchers.Main) {
            try {
                val deleteLength = replacementState.committedWord.length + 1
                val textBefore = outputBridge.safeGetTextBeforeCursor(deleteLength)
                val expectedText = replacementState.committedWord + " "
                if (textBefore != expectedText) {
                    state.postCommitReplacementState = null
                    state.clearSuggestionDisplay()
                    return@withContext
                }

                state.isActivelyEditing = true

                outputBridge.beginBatchEdit()
                try {
                    outputBridge.deleteSurroundingText(deleteLength, 0)
                    outputBridge.commitText("$selectedSuggestion ", 1)

                    val isAutocorrectUndo = replacementState.committedWord != replacementState.originalWord
                    if (isAutocorrectUndo) {
                        learnWordAndInvalidateCache(selectedSuggestion, InputMethod.TYPED)
                        // Frequency under the LAYOUT language (the one being typed), consistent with recordWordUsage.
                        val currentLanguage = languageManager.currentLayoutLanguage.value
                        wordFrequencyRepository.incrementFrequency(selectedSuggestion, currentLanguage)
                        wordFrequencyRepository.incrementFrequency(selectedSuggestion, currentLanguage)
                    } else {
                        recordWordUsage(selectedSuggestion)
                    }
                    outputBridge.updateLastCommittedWord(selectedSuggestion)
                    state.postCommitReplacementState = null
                    state.pendingSuggestions = emptyList()
                    state.clearSuggestionDisplay()
                    showBigramPredictions()

                    val textBefore = outputBridge.safeGetTextBeforeCursor(50)
                    checkAutoCapitalization(textBefore)
                } finally {
                    outputBridge.endBatchEdit()
                }
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "coordinatePostCommitReplacement")
                )
                state.postCommitReplacementState = null
                state.clearSuggestionDisplay()
            }
        }
    }

    suspend fun coordinateWordCompletion() {
        withContext(Dispatchers.Main) {
            try {
                state.isActivelyEditing = true
                outputBridge.coordinateStateClear()
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "coordinateWordCompletion")
                )
                outputBridge.coordinateStateClear()
            }
        }
    }

    private fun requestJapaneseSuggestions(hiraganaBuffer: String) {
        // A Japanese reading is being composed: its candidate list is index-navigated by Space
        // (JapaneseCandidateHandler), so the custom row must not be appended to / overwrite it here.
        state.customRowSuppressed = hiraganaBuffer.isNotEmpty()
        suggestionDebounceJob?.cancel()
        suggestionDebounceJob = serviceScope.launch {
            try {
                delay(suggestionDebounceDelay)

                // Look up the converter by the active layout language (e.g. "ja"), not the primary
                // language: when ja is a non-primary active language, currentLanguage() is the primary
                // (e.g. "en"), forLanguage() returns null, and only kana candidates would be offered.
                val conversionLanguage = host.currentLayoutLanguage()
                val rawCandidates = scriptConverterRegistry
                    .forLanguage(conversionLanguage)
                    ?.getCandidates(hiraganaBuffer, conversionLanguage)
                    ?: emptyList()
                val conversionCandidates = rawCandidates
                    .map { candidate ->
                        SpellingSuggestion(
                            word = candidate.surface,
                            confidence = candidate.frequency.toDouble(),
                            ranking = 0,
                            source = candidate.source
                        )
                    }
                    .filter { !spellCheckManager.isWordBlacklisted(it.word) }

                val dictCompletions = if (host.showSuggestions()) {
                    spellCheckManager.getSpellingSuggestionsWithConfidence(hiraganaBuffer)
                        .filter { it.source == "completion" }
                } else {
                    emptyList()
                }

                // The user dictionary's registered readings (e.g. しろいくま→白い熊) LEAD the conversion list,
                // highest-frequency first — offered as #1 from the very first kana a prefix matches.
                // (Unified Japanese: registrations now live in the user dictionary.)
                val userCandidates = spellCheckManager.japaneseUserCandidates(hiraganaBuffer)
                    .map { SpellingSuggestion(word = it, confidence = 0.0, ranking = 0, source = "learned") }
                    .filter { !spellCheckManager.isWordBlacklisted(it.word) }

                val hiraganaCandidate = SpellingSuggestion(
                    word = hiraganaBuffer,
                    confidence = -1.0,
                    ranking = 0,
                    source = "reading"
                )
                val katakanaCandidate = SpellingSuggestion(
                    word = KanaTransformUtils.toKatakana(hiraganaBuffer),
                    confidence = -2.0,
                    ranking = 0,
                    source = "katakana"
                )

                // The plain typed reading (its hiragana) is the always-available base candidate: it must NEVER be
                // pushed out of the row by conversions/learned entries, otherwise a mis-learned surface (BUG A)
                // could leave the row with no way back to the literal reading. Reserve it a guaranteed slot, fill
                // the remaining slots with conversions/completions, then append it (and the katakana form when it
                // still fits). distinctBy collapses any conversion that happens to equal the kana. (BUG A.)
                val cap = host.effectiveSuggestionCount()
                val conversions = (userCandidates + conversionCandidates + dictCompletions)
                    .distinctBy { it.word }
                    .filter { it.word != hiraganaCandidate.word }
                val reservedForBase = if (cap > 0) 1 else 0
                val combined = (
                    conversions.take((cap - reservedForBase).coerceAtLeast(0)) +
                        hiraganaCandidate +
                        katakanaCandidate
                    )
                    .distinctBy { it.word }
                    .take(cap)

                // Trailing inline-registration affordance: a special "＋登録" candidate at the end of the row.
                // Tapping it opens the reading→surface registration dialog (handled in the service) rather than
                // committing — the easy way to teach an unknown reading like しろいくま → 白い熊. Marked with a
                // dedicated source so the commit path can recognise and intercept it. Skipped if the label
                // would collide with a real candidate. (Japanese FIX 2.)
                val registerLabel = host.japaneseRegisterLabel()
                val registerCandidate =
                    if (hiraganaBuffer.isNotEmpty() && combined.none { it.word == registerLabel }) {
                        SpellingSuggestion(
                            word = registerLabel,
                            confidence = -100.0,
                            ranking = 0,
                            source = JA_REGISTER_SOURCE
                        )
                    } else {
                        null
                    }
                val withRegister = combined + listOfNotNull(registerCandidate)

                withContext(Dispatchers.Main) {
                    if (withRegister.isNotEmpty()) {
                        state.pendingSuggestions = withRegister.map { it.word }
                        state.currentRawSuggestions = withRegister
                        state.updateSuggestionDisplay(withRegister.map { it.word })
                    } else {
                        state.pendingSuggestions = emptyList()
                        state.clearSuggestionDisplay()
                    }
                }
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SuggestionPipeline",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "requestJapaneseSuggestions")
                )
            }
        }
    }

    fun cancelDebounceJob() {
        suggestionDebounceJob?.cancel()
    }

    /**
     * True if [suggestion] is the trailing Japanese registration affordance ("＋登録") rather than a real
     * conversion candidate — matched by its source so the service can intercept the tap and open the
     * registration dialog instead of committing it. (Japanese FIX 2.)
     */
    fun isJapaneseRegisterAffordance(suggestion: String): Boolean =
        isJapaneseLayout &&
            state.currentRawSuggestions.any { it.word == suggestion && it.source == JA_REGISTER_SOURCE }

    companion object {
        /** Source tag marking the trailing "＋登録" registration affordance in the Japanese candidate row. */
        const val JA_REGISTER_SOURCE = "ja_register"

        private const val SUGGESTION_DEBOUNCE_MS = 10L

        /** Characters read before the cursor to find the previous word; see [rankPeersByContext]. */
        private const val CONTEXT_LOOKBACK = 80

        /** Characters read before the cursor to find where a word pair begins; see [pairKeyFor]. */
        private const val PAIR_LOOKBACK = 120
        /** A suggestion whose casing [withSpellings] has settled. */
        private const val SPELLING_SOURCE = "spelling"
        private val CASELESS_LANGUAGES = setOf("ar", "fa", "ja")
    }
}
