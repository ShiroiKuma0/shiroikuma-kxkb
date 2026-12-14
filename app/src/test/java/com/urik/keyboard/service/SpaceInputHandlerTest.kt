package com.urik.keyboard.service

import com.urik.keyboard.settings.KeyboardSettings
import com.urik.keyboard.ui.keyboard.components.SwipeDetector
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SpaceInputHandlerTest {
    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private lateinit var handler: SpaceInputHandler
    private lateinit var realInputState: InputStateManager
    private lateinit var mockOutputBridge: OutputBridge
    private lateinit var mockSuggestionPipeline: SuggestionPipeline
    private lateinit var mockAutoCorrectionEngine: AutoCorrectionEngine
    private lateinit var mockSwipeSpaceManager: SwipeSpaceManager
    private lateinit var mockSwipeDetector: SwipeDetector
    private lateinit var mockCandidateBarController: CandidateBarController
    private lateinit var mockLanguageManager: LanguageManager
    private lateinit var closeable: AutoCloseable
    private val coordinateStateClearCalls = mutableListOf<Unit>()
    private val autoCapArgs = mutableListOf<String>()
    private val disableCapsLockCalls = mutableListOf<Unit>()
    private var barPainted: List<String>? = null
    private var barBlanked = false

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        barPainted = null
        barBlanked = false
        realInputState = InputStateManager(
            viewCallback = object : ViewCallback {
                override fun clearSuggestions() { barBlanked = true }
                override fun updateSuggestions(suggestions: List<String>) { barPainted = suggestions }
                override fun showDegradedIndicator(degraded: Boolean) {}
                override fun setSelectedSuggestion(index: Int) {}
            },
            onShiftStateChanged = {},
            isCapsLockOn = { false },
            cancelDebounceJob = {}
        )
        mockOutputBridge = mock(OutputBridge::class.java)
        mockSuggestionPipeline = mock(SuggestionPipeline::class.java)
        mockAutoCorrectionEngine = mock(AutoCorrectionEngine::class.java)
        mockSwipeSpaceManager = mock(SwipeSpaceManager::class.java)
        mockSwipeDetector = mock(SwipeDetector::class.java)
        mockCandidateBarController = mock(CandidateBarController::class.java)
        mockLanguageManager = mock(LanguageManager::class.java)
        // The pronoun rule keys off the LAYOUT language (the board on screen), not the primary one.
        whenever(mockLanguageManager.currentLayoutLanguage).thenReturn(MutableStateFlow("en"))
        // The real bridge never returns null (it falls back to ""); the mock must not either, or the
        // dash-expansion check below reads a null context.
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn("")
        whenever(mockOutputBridge.safeGetTextAfterCursor(any(), any())).thenReturn("")
        handler = SpaceInputHandler(
            inputState = realInputState,
            outputBridge = mockOutputBridge,
            suggestionPipeline = mockSuggestionPipeline,
            autoCorrectionEngine = mockAutoCorrectionEngine,
            swipeSpaceManager = mockSwipeSpaceManager,
            swipeDetector = mockSwipeDetector,
            candidateBarController = mockCandidateBarController,
            languageManager = mockLanguageManager,
            serviceScope = testScope,
            onGetCurrentSettings = { KeyboardSettings() },
            onCheckAutoCapitalization = { autoCapArgs.add(it) }
        )
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    @Test
    fun handle_constructsWithFullDependencySet() {
        assertEquals(0, coordinateStateClearCalls.size)
        assertEquals(0, autoCapArgs.size)
        assertEquals(0, disableCapsLockCalls.size)
    }

    @Test
    fun handle_directCommitField_sendsSpaceDirectly() {
        realInputState.isDirectCommitField = true
        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()
        org.mockito.Mockito.verify(mockOutputBridge).sendSpace()
    }

    @Test
    fun handle_emptyDisplayBuffer_simpleSpaceBranch_commitsSpace() {
        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()
        org.mockito.Mockito.verify(mockOutputBridge).commitText(" ", 1)
    }

    @Test
    fun `handle isSuggestionsDisabled sends space directly`() {
        realInputState.isSuggestionsDisabled = true
        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()
        org.mockito.Mockito.verify(mockOutputBridge).sendSpace()
    }

    @Test
    fun `handle isSuggestionsDisabled double space does not produce period`() {
        realInputState.isSuggestionsDisabled = true
        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()
        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()
        org.mockito.Mockito.verify(mockOutputBridge, org.mockito.Mockito.times(2)).sendSpace()
        org.mockito.Mockito.verify(mockOutputBridge, org.mockito.Mockito.never()).commitText(". ", 1)
    }

    // ---- Space right after a tight dash expands it to the spaced form (the Czech pomlčka). ----

    @Test
    fun `space after a bare en dash rewrites it as the spaced pomlcka`() {
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("cs"))
        // "slovo–|" — the tight dash the punctuation commit just entered.
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(2), any())).thenReturn("o–")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).deleteSurroundingText(1, 0)
        verify(mockOutputBridge).commitText(" – ", 1)
        // Never a bare space: the press was consumed by the rewrite.
        verify(mockOutputBridge, org.mockito.Mockito.never()).commitText(" ", 1)
    }

    @Test
    fun `space after a bare em dash expands it too`() {
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(2), any())).thenReturn("d—")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText(" — ", 1)
    }

    @Test
    fun `a dash starting the line gets no leading space`() {
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("cs"))
        // A dialogue dash at the very start — nothing precedes it, so nothing is pushed in front of it.
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(2), any())).thenReturn("–")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText("– ", 1)
    }

    @Test
    fun `the expansion is skipped while a word is composing`() {
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("cs"))
        realInputState.displayBuffer = "slovo"
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(2), any())).thenReturn("o–")
        // Non-empty context, or the empty-field guard above clears the buffer before we get there.
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(1), any())).thenReturn("–")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge, org.mockito.Mockito.never()).commitText(" – ", 1)
    }

    @Test
    fun `long-press space never expands a dash - it is the literal escape`() {
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("cs"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(2), any())).thenReturn("o–")

        handler.handle(literalSpace = true)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText(" ", 1)
        verify(mockOutputBridge, org.mockito.Mockito.never()).commitText(" – ", 1)
    }

    @Test
    fun `a hyphen is not a dash - space after it stays a space`() {
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("cs"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(2), any())).thenReturn("e-")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText(" ", 1)
    }

    @Test
    fun `a URL field never gets spaces injected around a dash`() {
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        realInputState.isUrlOrEmailField = true
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(2), any())).thenReturn("o–")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge, org.mockito.Mockito.never()).commitText(" – ", 1)
    }

    private suspend fun stubDecisionPath(decision: AutocorrectDecision, buffer: String) {
        realInputState.displayBuffer = buffer
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn(buffer)
        whenever(mockOutputBridge.safeGetTextAfterCursor(any(), any())).thenReturn("")
        whenever(mockSuggestionPipeline.storeAndCapitalizeSuggestions(any(), any()))
            .thenReturn(decisionSuggestionWords(decision))
        whenever(
            mockAutoCorrectionEngine.decide(any(), any(), any(), any(), anyOrNull(), any(), any())
        ).thenReturn(decision)
        whenever(mockSuggestionPipeline.learnWordAndInvalidateCache(any(), any())).thenReturn(true)
    }

    private fun decisionSuggestionWords(decision: AutocorrectDecision): List<String> = when (decision) {
        is AutocorrectDecision.Pause -> decision.suggestions.map { it.word }
        is AutocorrectDecision.ContractionBypass -> decision.suggestions.map { it.word }
        is AutocorrectDecision.Suggestions -> decision.list.map { it.word }
        else -> emptyList()
    }

    @Test
    fun `handle Pause decision reuses precomputed suggestions without recomputing`() = testScope.runTest {
        val suggestion = SpellingSuggestion("hello", 1.0, 0)
        stubDecisionPath(AutocorrectDecision.Pause(listOf(suggestion)), "helo")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(SpellConfirmationState.AWAITING_CONFIRMATION, realInputState.spellConfirmationState)
        assertEquals(listOf("hello"), realInputState.pendingSuggestions)
        verify(mockSuggestionPipeline).storeAndCapitalizeSuggestions(eq(listOf(suggestion)), any())
        // The Pause bar now routes through the custom-aware state path (Bug 1), so the row is painted via
        // the state's view callback, not the candidate bar controller directly.
        assertEquals(listOf("hello"), barPainted)
    }

    @Test
    fun `handle ContractionBypass decision reuses precomputed suggestions without recomputing`() = testScope.runTest {
        val suggestion = SpellingSuggestion("don't", 1.0, 0)
        stubDecisionPath(AutocorrectDecision.ContractionBypass(listOf(suggestion)), "dont")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("don't"), realInputState.pendingSuggestions)
        assertEquals("dont", realInputState.postCommitReplacementState?.originalWord)
        verify(mockSuggestionPipeline).storeAndCapitalizeSuggestions(eq(listOf(suggestion)), any())
        verify(mockCandidateBarController).updateSuggestions(listOf("don't"))
    }

    @Test
    fun `handle Correct decision applies English pronoun capitalization to corrected word`() = testScope.runTest {
        stubDecisionPath(AutocorrectDecision.Correct("i'm"), "im")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText("I'm ", 1)
        assertEquals("I'm", realInputState.lastAutocorrection?.correctedWord)
        assertEquals("im", realInputState.lastAutocorrection?.originalTypedWord)
    }

    @Test
    fun `handle Correct decision commits non-pronoun correction unchanged`() = testScope.runTest {
        stubDecisionPath(AutocorrectDecision.Correct("hello"), "helo")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText("hello ", 1)
        assertEquals("hello", realInputState.lastAutocorrection?.correctedWord)
    }

    @Test
    fun `Pause with no suggestions shows the custom default row instead of blanking`() = testScope.runTest {
        realInputState.setCustomSuggestions(listOf("brb", "omw"))
        // A Pause decision carrying no display suggestions: the bar must fall back to the custom row.
        stubDecisionPath(AutocorrectDecision.Pause(emptyList()), "helo")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, barBlanked)
        assertEquals(listOf("brb", "omw"), barPainted)
    }

    // ---- Bug 4: a literal-commit (long-press Space) learns the word so it is offered next time. ----

    @Test
    fun `literal space learns the committed literal word`() = testScope.runTest {
        realInputState.displayBuffer = "newline"
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        // The IC still holds the composing text (last letter before the cursor), so the desync-guard that
        // would wipe the buffer does not fire and the literal word survives to be learned.
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn("newline")
        whenever(mockOutputBridge.safeGetTextAfterCursor(any(), any())).thenReturn("")
        whenever(mockSuggestionPipeline.learnWordAndInvalidateCache(any(), any())).thenReturn(true)

        handler.handle(literalSpace = true)
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(mockSuggestionPipeline)
            .learnWordAndInvalidateCache(eq("newline"), eq(InputMethod.TYPED))
        // The literal word is still committed verbatim followed by a space.
        org.mockito.Mockito.verify(mockOutputBridge).commitText(" ", 1)
    }

    @Test
    fun `literal space does not learn a single character`() = testScope.runTest {
        realInputState.displayBuffer = "a"
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn("a")
        whenever(mockOutputBridge.safeGetTextAfterCursor(any(), any())).thenReturn("")

        handler.handle(literalSpace = true)
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(mockSuggestionPipeline, org.mockito.Mockito.never())
            .learnWordAndInvalidateCache(any(), any())
    }

    @Test
    fun `literal space does not learn a non-alphabetic token`() = testScope.runTest {
        realInputState.displayBuffer = "a1"
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn("a1")
        whenever(mockOutputBridge.safeGetTextAfterCursor(any(), any())).thenReturn("")

        handler.handle(literalSpace = true)
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(mockSuggestionPipeline, org.mockito.Mockito.never())
            .learnWordAndInvalidateCache(any(), any())
    }

    @Test
    fun `non-literal empty-buffer space does not learn`() = testScope.runTest {
        // A plain Space with no composing word must not invoke the literal-learn path.
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))

        handler.handle(literalSpace = false)
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(mockSuggestionPipeline, org.mockito.Mockito.never())
            .learnWordAndInvalidateCache(any(), any())
    }

    // ---- Bug B: custom default row has no default selection; Tab-then-Space commits the selected entry. ----

    @Test
    fun `cluster custom default row plain Space is a literal space not a commit`() = testScope.runTest {
        realInputState.clusterLayoutActive = true
        realInputState.setCustomSuggestions(listOf("brb", "omw"))
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn("")
        // Paint the custom DEFAULT row (nothing predicted) — this clears the selection to -1.
        realInputState.clearSuggestionDisplay()
        assertEquals(-1, realInputState.selectedCandidate)
        assertEquals(listOf("brb", "omw"), realInputState.pendingSuggestions)

        handler.handle(literalSpace = false)
        testDispatcher.scheduler.advanceUntilIdle()

        // No explicit selection -> a plain Space enters a literal space, not the custom entry.
        verify(mockOutputBridge).commitText(" ", 1)
        org.mockito.kotlin.verifyBlocking(mockSuggestionPipeline, org.mockito.Mockito.never()) {
            coordinateCustomSuggestionSelection(any(), any())
        }
    }

    @Test
    fun `cluster custom default row Tab-then-Space commits the selected custom entry`() = testScope.runTest {
        realInputState.clusterLayoutActive = true
        realInputState.setCustomSuggestions(listOf("brb", "omw"))
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        realInputState.clearSuggestionDisplay()
        // Tab explicitly selects the first custom entry (index 0).
        realInputState.selectedCandidate = 0
        assertTrue(realInputState.hasExplicitSelection)

        handler.handle(literalSpace = false)
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verifyBlocking(mockSuggestionPipeline) {
            coordinateCustomSuggestionSelection(eq("brb"), any())
        }
    }

    @Test
    fun `cluster real prediction commits the best on a plain Space without Tab`() = testScope.runTest {
        realInputState.clusterLayoutActive = true
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        // Real predictions present: the setter selects index 0 (the best) -> Space commits it (no Tab needed).
        realInputState.pendingSuggestions = listOf("Yes", "Yeh")
        assertEquals(0, realInputState.selectedCandidate)

        handler.handle(literalSpace = false)
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verifyBlocking(mockSuggestionPipeline) {
            coordinateSuggestionSelection(eq("Yes"), any(), any())
        }
    }

    @Test
    fun `next-word predictions after a number are tap-only - Space types the space`() = testScope.runTest {
        realInputState.clusterLayoutActive = true
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn("1.")
        // "1." with next-word predictions for "1" on the bar, none of them selected.
        realInputState.pendingSuggestions = listOf("57", "and", "2")
        realInputState.clearCandidateSelection()

        handler.handle(literalSpace = false)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText(" ", 1)
        org.mockito.kotlin.verifyBlocking(mockSuggestionPipeline, org.mockito.Mockito.never()) {
            coordinateSuggestionSelection(any(), any(), any())
        }
    }

    @Test
    fun `a prediction after a number picked with Tab still commits on Space`() = testScope.runTest {
        realInputState.clusterLayoutActive = true
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        realInputState.pendingSuggestions = listOf("57", "and", "2")
        realInputState.clearCandidateSelection()
        realInputState.selectedCandidate = 1

        handler.handle(literalSpace = false)
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verifyBlocking(mockSuggestionPipeline) {
            coordinateSuggestionSelection(eq("and"), any(), any())
        }
    }

    @Test
    fun `long-press Space after a tapped word keeps its space and adds none`() = testScope.runTest {
        realInputState.clusterLayoutActive = true
        realInputState.tapAddedSpaceAfter = "and"
        whenever(mockLanguageManager.currentLanguage).thenReturn(MutableStateFlow("en"))
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn("and ")

        handler.handle(literalSpace = true)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge, org.mockito.Mockito.never()).commitText(any(), any())
        assertEquals(null, realInputState.tapAddedSpaceAfter)
    }

    @Test
    fun `handle Suggestions decision reuses precomputed list without recomputing`() = testScope.runTest {
        val suggestion = SpellingSuggestion("hello", 1.0, 0)
        stubDecisionPath(AutocorrectDecision.Suggestions(listOf(suggestion)), "helo")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("hello"), realInputState.pendingSuggestions)
        assertEquals("helo", realInputState.postCommitReplacementState?.originalWord)
        verify(mockSuggestionPipeline).storeAndCapitalizeSuggestions(eq(listOf(suggestion)), any())
        verify(mockCandidateBarController).updateSuggestions(listOf("hello"))
    }

    @Test
    fun `the double-space period reports the period and its space to the auto-cap rule`() = testScope.runTest {
        // Not a read-back of them: inside the batch edit an editor that buffers its edits (every Compose
        // text field, the Android Claude app among them) still answers with the text as it stood before,
        // so the rule saw no mark and no whitespace and the next sentence lost its capital
        // (白い熊, 2026-10-20).
        realInputState.lastSpaceTime = System.currentTimeMillis()
        whenever(mockOutputBridge.safeGetTextBeforeCursor(eq(50), any())).thenReturn("Yes ")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText(". ", 1)
        assertEquals(listOf(". "), autoCapArgs)
    }

    @Test
    fun `space after a list number reports the number and the space to the auto-cap rule`() = testScope.runTest {
        // "1.2." takes no trailing space of its own (the period may be a decimal point), so the space is
        // pressed by hand. A buffering editor (every Compose text field) answers a read-back inside the
        // batch edit with the text as it stood BEFORE that space; the rule then saw "1.2." with no
        // whitespace after the mark and the item's first word lost its capital (白い熊, 2026-12-14).
        whenever(mockOutputBridge.safeGetTextBeforeCursor(any(), any())).thenReturn("1.2.")

        handler.handle()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockOutputBridge).commitText(" ", 1)
        assertEquals(listOf("1.2. "), autoCapArgs)
    }
}
