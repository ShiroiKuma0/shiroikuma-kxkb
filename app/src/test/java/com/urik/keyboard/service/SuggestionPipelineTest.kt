@file:Suppress("ktlint:standard:no-wildcard-imports")

package com.urik.keyboard.service

import android.view.inputmethod.InputConnection
import com.urik.keyboard.data.WordFrequencyRepository
import com.urik.keyboard.data.database.LearnedWord
import com.urik.keyboard.model.KeyboardState
import com.urik.keyboard.ui.keyboard.components.SwipeDetector
import com.urik.keyboard.utils.CaseTransformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SuggestionPipelineTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var mockIc: InputConnection
    private lateinit var mockSwipeDetector: SwipeDetector
    private lateinit var mockSwipeSpaceManager: SwipeSpaceManager
    private lateinit var mockTextInputProcessor: TextInputProcessor
    private lateinit var mockSpellCheckManager: SpellCheckManager
    private lateinit var mockWordLearningEngine: WordLearningEngine
    private lateinit var mockWordFrequencyRepository: WordFrequencyRepository
    private lateinit var mockLanguageManager: LanguageManager
    private lateinit var mockCaseTransformer: CaseTransformer
    private lateinit var mockScriptConverterRegistry: ScriptConverterRegistry

    private lateinit var inputState: InputStateManager
    private lateinit var outputBridge: OutputBridge
    private lateinit var pipeline: SuggestionPipeline

    private var capturedSuggestions: List<String> = emptyList()
    private var suggestionsCleared = false
    private var capturedDegradedIndicator: Boolean? = null

    @Before
    fun setup() = runBlocking {
        Dispatchers.setMain(testDispatcher)

        mockIc = mock()
        mockSwipeDetector = mock()
        mockSwipeSpaceManager = mock()
        mockTextInputProcessor = mock()
        mockSpellCheckManager = mock()
        mockWordLearningEngine = mock()
        mockWordFrequencyRepository = mock()
        mockLanguageManager = mock()
        mockCaseTransformer = mock()
        mockScriptConverterRegistry = mock()

        whenever(mockIc.beginBatchEdit()).thenReturn(true)
        whenever(mockIc.endBatchEdit()).thenReturn(true)
        whenever(mockIc.commitText(any(), any())).thenReturn(true)
        whenever(mockIc.deleteSurroundingText(any(), any())).thenReturn(true)
        whenever(mockIc.finishComposingText()).thenReturn(true)
        whenever(mockLanguageManager.currentLanguage).thenReturn(
            kotlinx.coroutines.flow.MutableStateFlow("en")
        )
        whenever(mockLanguageManager.currentLayoutLanguage).thenReturn(
            kotlinx.coroutines.flow.MutableStateFlow("en")
        )
        whenever(mockWordLearningEngine.learnWord(any(), any())).thenReturn(Result.success(null as LearnedWord?))
        whenever(mockSpellCheckManager.japaneseUserCandidates(any())).thenReturn(emptyList())

        val viewCallback = object : ViewCallback {
            override fun clearSuggestions() {
                suggestionsCleared = true
            }

            override fun updateSuggestions(suggestions: List<String>) {
                capturedSuggestions = suggestions
            }

            override fun setSelectedSuggestion(index: Int) {}

            override fun showDegradedIndicator(degraded: Boolean) {
                capturedDegradedIndicator = degraded
            }
        }

        inputState = InputStateManager(
            viewCallback = viewCallback,
            onShiftStateChanged = {},
            isCapsLockOn = { false },
            cancelDebounceJob = {}
        )

        outputBridge = OutputBridge(
            state = inputState,
            swipeDetector = mockSwipeDetector,
            swipeSpaceManager = mockSwipeSpaceManager,
            icProvider = { mockIc }
        )

        pipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = mockCaseTransformer,
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = FakeSuggestionPipelineHost()
        )
    }

    private class FakeSuggestionPipelineHost : SuggestionPipelineHost {
        override fun showSuggestions(): Boolean = true
        override fun effectiveSuggestionCount(): Int = 3
        override fun getKeyboardState(): KeyboardState = KeyboardState()
        override fun shouldAutoCapitalize(text: String): Boolean = text == "Yes. "
        override fun currentLanguage(): String = "en"
        override fun currentLayoutLanguage(): String = "en"
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `using a word makes both layers of cached suggestions stale`() = runTest(testDispatcher) {
        pipeline.recordWordUsage("video")

        org.mockito.kotlin.verify(mockSpellCheckManager).invalidateWordCache("video")
        org.mockito.kotlin.verify(mockTextInputProcessor).invalidateWord("video")
    }

    @Test
    fun `a predicted next word is paired with the word it follows`() = runTest(testDispatcher) {
        // Nothing is composing: the text still ends with "live", which is not the word being counted.
        whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("They live ")
        pipeline.recordWordUsage("in")
        verify(mockWordFrequencyRepository).recordBigram("live", "in", "en")
    }

    @Test
    fun `a composing word is paired with the word before it`() = runTest(testDispatcher) {
        // On a cluster board the text holds the taps' centre letters, not the word.
        whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("They live it")
        inputState.displayBuffer = "it"
        pipeline.recordWordUsage("in")
        verify(mockWordFrequencyRepository).recordBigram("live", "in", "en")
    }

    @Test
    fun `coordinatePostCommitReplacement learns word on autocorrect undo`() = runTest(testDispatcher) {
        val replacementState = PostCommitReplacementState(
            originalWord = "teh",
            committedWord = "the"
        )
        whenever(mockIc.getTextBeforeCursor(4, 0)).thenReturn("the ")
        whenever(mockTextInputProcessor.getCurrentSettings()).thenReturn(
            com.urik.keyboard.settings.KeyboardSettings()
        )
        whenever(mockSpellCheckManager.isWordInDictionary(any())).thenReturn(false)

        pipeline.coordinatePostCommitReplacement(
            selectedSuggestion = "teh",
            replacementState = replacementState,
            checkAutoCapitalization = {}
        )

        verify(mockWordLearningEngine).learnWord("teh", InputMethod.TYPED)
        verify(mockWordFrequencyRepository, times(3)).incrementFrequency("teh", "en")
    }

    @Test
    fun `coordinatePostCommitReplacement does not learn on non-autocorrect replacement`() = runTest(testDispatcher) {
        val replacementState = PostCommitReplacementState(
            originalWord = "hello",
            committedWord = "hello"
        )
        whenever(mockIc.getTextBeforeCursor(6, 0)).thenReturn("hello ")
        whenever(mockTextInputProcessor.getCurrentSettings()).thenReturn(
            com.urik.keyboard.settings.KeyboardSettings()
        )

        pipeline.coordinatePostCommitReplacement(
            selectedSuggestion = "help",
            replacementState = replacementState,
            checkAutoCapitalization = {}
        )

        verify(mockWordLearningEngine, never()).learnWord(any(), any())
    }

    @Test
    fun `coordinatePostCommitReplacement clears postCommitReplacementState`() = runTest(testDispatcher) {
        inputState.postCommitReplacementState = PostCommitReplacementState("teh", "the")
        whenever(mockIc.getTextBeforeCursor(4, 0)).thenReturn("the ")
        whenever(mockTextInputProcessor.getCurrentSettings()).thenReturn(
            com.urik.keyboard.settings.KeyboardSettings()
        )
        whenever(mockSpellCheckManager.isWordInDictionary(any())).thenReturn(false)

        pipeline.coordinatePostCommitReplacement(
            selectedSuggestion = "teh",
            replacementState = inputState.postCommitReplacementState!!,
            checkAutoCapitalization = {}
        )

        assertNull(inputState.postCommitReplacementState)
    }

    @Test
    fun `coordinatePostCommitReplacement aborts on stale text`() = runTest(testDispatcher) {
        val replacementState = PostCommitReplacementState(
            originalWord = "teh",
            committedWord = "the"
        )
        whenever(mockIc.getTextBeforeCursor(4, 0)).thenReturn("oops")

        pipeline.coordinatePostCommitReplacement(
            selectedSuggestion = "teh",
            replacementState = replacementState,
            checkAutoCapitalization = {}
        )

        verify(mockIc, never()).deleteSurroundingText(any(), any())
        verify(mockWordLearningEngine, never()).learnWord(any(), any())
    }

    @Test
    fun `requestSuggestions forwards isDegradedMode to ViewCallback`() = runTest(testDispatcher) {
        whenever(mockSpellCheckManager.isDegradedMode).thenReturn(true)

        pipeline.requestSuggestions(buffer = "test", inputMethod = InputMethod.TYPED)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(true, capturedDegradedIndicator)

        whenever(mockSpellCheckManager.isDegradedMode).thenReturn(false)

        pipeline.requestSuggestions(buffer = "test", inputMethod = InputMethod.TYPED)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, capturedDegradedIndicator)
    }

    @Test
    fun `coordinateSuggestionSelection records word usage`() = runTest(testDispatcher) {
        inputState.displayBuffer = "helo"
        inputState.composingRegionStart = 0
        whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("helo")
        whenever(mockIc.commitText(any(), any())).thenReturn(true)
        whenever(mockIc.finishComposingText()).thenReturn(true)

        val extractedText = android.view.inputmethod.ExtractedText().apply {
            startOffset = 0
            selectionStart = 4
        }
        whenever(mockIc.getExtractedText(any(), eq(0))).thenReturn(extractedText)

        pipeline.coordinateSuggestionSelection("hello", checkAutoCapitalization = {})

        verify(mockWordFrequencyRepository).incrementFrequency("hello", "en")
        assertEquals("hello", inputState.lastCommittedWord)
    }

    // ---- Japanese FIX 1: a Japanese candidate commits with NO trailing space. ----

    @Test
    fun `coordinateSuggestionSelection commits a Japanese candidate without a trailing space`() =
        runTest(testDispatcher) {
            val japanesePipeline = SuggestionPipeline(
                state = inputState,
                outputBridge = outputBridge,
                textInputProcessor = mockTextInputProcessor,
                spellCheckManager = mockSpellCheckManager,
                wordLearningEngine = mockWordLearningEngine,
                wordFrequencyRepository = mockWordFrequencyRepository,
                languageManager = mockLanguageManager,
                caseTransformer = mockCaseTransformer,
                scriptConverterRegistry = mockScriptConverterRegistry,
                serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
                host = FakeJapanesePipelineHost()
            )
            japanesePipeline.setJapaneseLayout(true)

            inputState.displayBuffer = "とうきょう"
            inputState.composingRegionStart = 0
            whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("とうきょう")
            // ja is caseless, so recaseForCommit echoes the surface unchanged.

            japanesePipeline.coordinateSuggestionSelection("東京", checkAutoCapitalization = {})
            testDispatcher.scheduler.advanceUntilIdle()

            verify(mockIc).commitText("東京", 1)
        }

    @Test
    fun `coordinateSuggestionSelection still appends a space for a non-Japanese commit`() =
        runTest(testDispatcher) {
            // Same call without the Japanese layout flag keeps the Latin trailing-space behaviour.
            inputState.displayBuffer = "hel"
            inputState.composingRegionStart = 0
            whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("hel")
            whenever(
                mockCaseTransformer.applyCasing(
                    any<SpellingSuggestion>(),
                    any<KeyboardState>(),
                    any<Boolean>(),
                    any<java.util.Locale>()
                )
            ).thenAnswer { inv -> (inv.arguments[0] as SpellingSuggestion).word }

            pipeline.coordinateSuggestionSelection("hello", checkAutoCapitalization = {})
            testDispatcher.scheduler.advanceUntilIdle()

            verify(mockIc).commitText("hello ", 1)
        }

    // ---- Custom-row cursor pairs open a group: they need the separator a typed "(" gets. ----

    @Test
    fun `cursor pair after a word writes the separator space the word commit suppressed`() =
        runTest(testDispatcher) {
            // „Ahoj|“ — inside quotes the word commit left no trailing space for the pair to lean on.
            whenever(mockIc.getTextBeforeCursor(eq(1), any())).thenReturn("j")

            pipeline.coordinateSpecialCommit("(", ")", moveCursorLeft = {}, checkAutoCapitalization = {})
            testDispatcher.scheduler.advanceUntilIdle()

            verify(mockIc).commitText(" ()", 1)
        }

    @Test
    fun `cursor pair after a space is not double-spaced`() = runTest(testDispatcher) {
        whenever(mockIc.getTextBeforeCursor(eq(1), any())).thenReturn(" ")

        pipeline.coordinateSpecialCommit("[", "]", moveCursorLeft = {}, checkAutoCapitalization = {})
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockIc).commitText("[]", 1)
    }

    @Test
    fun `cursor pair right inside an opening quote stays glued to it`() = runTest(testDispatcher) {
        // „|“ — the pair opens where the quote just opened: no separator between „ and (.
        whenever(mockIc.getTextBeforeCursor(eq(1), any())).thenReturn("„")

        pipeline.coordinateSpecialCommit("(", ")", moveCursorLeft = {}, checkAutoCapitalization = {})
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockIc).commitText("()", 1)
    }

    @Test
    fun `date template is not a pair and gains no leading space`() = runTest(testDispatcher) {
        whenever(mockIc.getTextBeforeCursor(eq(1), any())).thenReturn("j")

        pipeline.coordinateSpecialCommit("2026-08-09", "", moveCursorLeft = {}, checkAutoCapitalization = {})
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockIc).commitText("2026-08-09", 1)
    }

    @Test
    fun `cursor pair in a url field never gains a leading space`() = runTest(testDispatcher) {
        inputState.isUrlOrEmailField = true
        whenever(mockIc.getTextBeforeCursor(eq(1), any())).thenReturn("m")

        pipeline.coordinateSpecialCommit("(", ")", moveCursorLeft = {}, checkAutoCapitalization = {})
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockIc).commitText("()", 1)
    }

    @Test
    fun `japanese cursor pair hugs the text with no leading space`() = runTest(testDispatcher) {
        val japanesePipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = mockCaseTransformer,
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = FakeJapanesePipelineHost()
        )
        japanesePipeline.setJapaneseLayout(true)
        whenever(mockIc.getTextBeforeCursor(eq(1), any())).thenReturn("京")

        japanesePipeline.coordinateSpecialCommit("「", "」", moveCursorLeft = {}, checkAutoCapitalization = {})
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockIc).commitText("「」", 1)
    }

    // ---- Japanese FIX 2: the trailing "＋登録" registration affordance. ----

    @Test
    fun `requestJapaneseSuggestions appends the register affordance after the candidates`() =
        runTest(testDispatcher) {
            val japanesePipeline = SuggestionPipeline(
                state = inputState,
                outputBridge = outputBridge,
                textInputProcessor = mockTextInputProcessor,
                spellCheckManager = mockSpellCheckManager,
                wordLearningEngine = mockWordLearningEngine,
                wordFrequencyRepository = mockWordFrequencyRepository,
                languageManager = mockLanguageManager,
                caseTransformer = mockCaseTransformer,
                scriptConverterRegistry = mockScriptConverterRegistry,
                serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
                host = FakeJapanesePipelineHost()
            )
            japanesePipeline.setJapaneseLayout(true)

            val mockConverter = mock<ScriptConverter>()
            whenever(mockScriptConverterRegistry.forLanguage("ja")).thenReturn(mockConverter)
            whenever(mockConverter.getCandidates("か", "ja")).thenReturn(
                listOf(ConversionCandidate(surface = "化", reading = "か", frequency = 19992, source = "dictionary"))
            )
            whenever(mockSpellCheckManager.getSpellingSuggestionsWithConfidence("か")).thenReturn(emptyList())

            inputState.updateDisplayBuffer("か")
            japanesePipeline.requestSuggestions("か", InputMethod.TYPED)
            testDispatcher.scheduler.advanceUntilIdle()

            // The affordance is the LAST entry, and isJapaneseRegisterAffordance recognises it (and only it).
            assertEquals("＋登録", capturedSuggestions.last())
            assert(japanesePipeline.isJapaneseRegisterAffordance("＋登録"))
            assert(!japanesePipeline.isJapaneseRegisterAffordance("化"))
        }

    @Test
    fun `requestJapaneseSuggestions always keeps the plain reading even when many conversions are offered`() =
        runTest(testDispatcher) {
            // BUG A: a mis-learned surface (or simply many conversions) must never push the literal typed
            // reading out of the row. Offer far more conversions than the cap and assert the hiragana reading
            // survives.
            val japanesePipeline = SuggestionPipeline(
                state = inputState,
                outputBridge = outputBridge,
                textInputProcessor = mockTextInputProcessor,
                spellCheckManager = mockSpellCheckManager,
                wordLearningEngine = mockWordLearningEngine,
                wordFrequencyRepository = mockWordFrequencyRepository,
                languageManager = mockLanguageManager,
                caseTransformer = mockCaseTransformer,
                scriptConverterRegistry = mockScriptConverterRegistry,
                serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
                host = FakeJapanesePipelineHost()
            )
            japanesePipeline.setJapaneseLayout(true)

            val mockConverter = mock<ScriptConverter>()
            whenever(mockScriptConverterRegistry.forLanguage("ja")).thenReturn(mockConverter)
            // 20 high-frequency conversions for しろい — far more than effectiveSuggestionCount (5).
            val manyConversions = (1..20).map {
                ConversionCandidate(surface = "白$it", reading = "しろい", frequency = 20000L - it, source = "dictionary")
            }
            whenever(mockConverter.getCandidates("しろい", "ja")).thenReturn(manyConversions)
            whenever(mockSpellCheckManager.getSpellingSuggestionsWithConfidence("しろい")).thenReturn(emptyList())

            inputState.updateDisplayBuffer("しろい")
            japanesePipeline.requestSuggestions("しろい", InputMethod.TYPED)
            testDispatcher.scheduler.advanceUntilIdle()

            assert(capturedSuggestions.contains("しろい")) {
                "The plain typed reading must always remain in the row, was: $capturedSuggestions"
            }
        }

    // ---- Bug D: a standalone English pronoun "i" cluster candidate commits as "I". ----

    @Test
    fun `coordinateSuggestionSelection capitalizes a standalone i pronoun to I`() = runTest(testDispatcher) {
        inputState.displayBuffer = "i"
        inputState.composingRegionStart = 0
        whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("i")
        // recaseForCommit echoes the lowercase "i"; the pronoun correction then capitalizes it to "I".
        whenever(
            mockCaseTransformer.applyCasing(
                any<SpellingSuggestion>(),
                any<KeyboardState>(),
                any<Boolean>(),
                any<java.util.Locale>()
            )
        ).thenAnswer { inv -> (inv.arguments[0] as SpellingSuggestion).word }

        pipeline.coordinateSuggestionSelection("i", checkAutoCapitalization = {})
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockIc).commitText("I ", 1)
    }

    @Test
    fun `coordinateSuggestionSelection leaves a non-pronoun word unchanged`() = runTest(testDispatcher) {
        inputState.displayBuffer = "hel"
        inputState.composingRegionStart = 0
        whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("hel")
        whenever(
            mockCaseTransformer.applyCasing(
                any<SpellingSuggestion>(),
                any<KeyboardState>(),
                any<Boolean>(),
                any<java.util.Locale>()
            )
        ).thenAnswer { inv -> (inv.arguments[0] as SpellingSuggestion).word }

        pipeline.coordinateSuggestionSelection("hello", checkAutoCapitalization = {})
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockIc).commitText("hello ", 1)
    }

    // ---- Bug A: no next-word (bigram) prediction at the start of input / on an empty line. ----

    @Test
    fun `showBigramPredictions shows the custom row not a bigram when there is no preceding word`() =
        runTest(testDispatcher) {
            // A stale lastCommittedWord from an earlier line would otherwise resurrect a bigram, but the field
            // is empty before the cursor (line start) -> no bigram; the custom default row is shown instead.
            inputState.lastCommittedWord = "hello"
            inputState.setCustomSuggestions(listOf("brb", "omw"))
            whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("")
            whenever(mockWordFrequencyRepository.getBigramPredictions(any(), any(), any()))
                .thenReturn(setOf("world"))

            pipeline.showBigramPredictions()
            testDispatcher.scheduler.advanceUntilIdle()

            // The bigram was never fetched; the bar shows the custom default row.
            verify(mockWordFrequencyRepository, never()).getBigramPredictions(any(), any(), any())
            assertEquals(listOf("brb", "omw"), capturedSuggestions)
        }

    @Test
    fun `showBigramPredictions emits the bigram when a preceding word is present`() = runTest(testDispatcher) {
        inputState.lastCommittedWord = "hello"
        whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("hello ")
        whenever(mockWordFrequencyRepository.getBigramPredictions(any(), any(), any()))
            .thenReturn(setOf("world"))
        whenever(mockSpellCheckManager.isWordBlacklisted(any())).thenReturn(false)
        whenever(mockCaseTransformer.applyCasingToSuggestions(any(), any(), any(), any()))
            .thenAnswer { inv ->
                @Suppress("UNCHECKED_CAST")
                (inv.arguments[0] as List<SpellingSuggestion>).map { it.word }
            }

        pipeline.showBigramPredictions()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockWordFrequencyRepository).getBigramPredictions(any(), any(), any())
        assertEquals(listOf("world"), capturedSuggestions)
    }

    @Test
    fun `capitalizeSuggestions skips capitalization for Arabic`() {
        val arabicPipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = mockCaseTransformer,
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = object : SuggestionPipelineHost {
                override fun showSuggestions() = true
                override fun effectiveSuggestionCount() = 3
                override fun getKeyboardState() = KeyboardState()
                override fun shouldAutoCapitalize(text: String) = false
                override fun currentLanguage() = "ar"
                override fun currentLayoutLanguage() = "ar"
            }
        )
        val suggestions = listOf(
            SpellingSuggestion("مرحبا", 0.9, 0, "dictionary", preserveCase = false)
        )

        val result = arabicPipeline.capitalizeSuggestions(suggestions, isSentenceStart = true)

        assertEquals(listOf("مرحبا"), result)
    }

    @Test
    fun `capitalizeSuggestions skips capitalization for Persian`() {
        val faPipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = mockCaseTransformer,
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = object : SuggestionPipelineHost {
                override fun showSuggestions() = true
                override fun effectiveSuggestionCount() = 3
                override fun getKeyboardState() = KeyboardState()
                override fun shouldAutoCapitalize(text: String) = false
                override fun currentLanguage() = "fa"
                override fun currentLayoutLanguage() = "fa"
            }
        )
        val suggestions = listOf(
            SpellingSuggestion("سلام", 0.9, 0, "dictionary", preserveCase = false)
        )

        val result = faPipeline.capitalizeSuggestions(suggestions, isSentenceStart = true)

        assertEquals(listOf("سلام"), result)
    }

    @Test
    fun `capitalizeSuggestions skips capitalization for Japanese`() {
        val jaPipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = mockCaseTransformer,
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = object : SuggestionPipelineHost {
                override fun showSuggestions() = true
                override fun effectiveSuggestionCount() = 3
                override fun getKeyboardState() = KeyboardState()
                override fun shouldAutoCapitalize(text: String) = false
                override fun currentLanguage() = "ja"
                override fun currentLayoutLanguage() = "ja"
            }
        )
        val suggestions = listOf(
            SpellingSuggestion("こんにちは", 0.9, 0, "dictionary", preserveCase = false)
        )

        val result = jaPipeline.capitalizeSuggestions(suggestions, isSentenceStart = true)

        assertEquals(listOf("こんにちは"), result)
    }

    @Test
    fun `capitalizeSuggestions capitalizes for English at sentence start`() {
        val suggestions = listOf(
            SpellingSuggestion("hello", 0.9, 0, "dictionary", preserveCase = false)
        )
        whenever(mockCaseTransformer.applyCasingToSuggestions(any(), any(), any(), any()))
            .thenReturn(listOf("Hello"))

        val result = pipeline.capitalizeSuggestions(suggestions, isSentenceStart = true)

        assertEquals(listOf("Hello"), result)
    }

    /**
     * Fix 2: under auto-capitalization at sentence start (NO manual shift), the bar must already show the
     * Capitalized form that the commit will insert — display and commit must not diverge. Uses a real
     * CaseTransformer so the actual casing is exercised end to end.
     */
    @Test
    fun `capitalizeSuggestions shows capitalized form at sentence start with real transformer`() {
        val realPipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = CaseTransformer(),
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = FakeSuggestionPipelineHost()
        )
        inputState.isCurrentWordAtSentenceStart = true
        val suggestions = listOf(SpellingSuggestion("hello", 0.9, 0, "dictionary", preserveCase = false))

        val result = realPipeline.capitalizeSuggestions(suggestions)

        assertEquals(listOf("Hello"), result)
    }

    /**
     * Fix 2: when the user pressed Shift then typed (manual shift recorded on the current word) but the live
     * shift latch has since cleared, the bar must still reflect the shift and show the Capitalized form.
     */
    @Test
    fun `capitalizeSuggestions reflects manual shift after latch cleared`() {
        val realPipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = CaseTransformer(),
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = FakeSuggestionPipelineHost()
        )
        inputState.isCurrentWordManualShifted = true
        inputState.isCurrentWordAtSentenceStart = false
        val suggestions = listOf(SpellingSuggestion("hello", 0.9, 0, "dictionary", preserveCase = false))

        val result = realPipeline.capitalizeSuggestions(suggestions)

        assertEquals(listOf("Hello"), result)
    }

    private class FakeJapanesePipelineHost : SuggestionPipelineHost {
        override fun showSuggestions(): Boolean = true
        override fun effectiveSuggestionCount(): Int = 5
        override fun getKeyboardState(): KeyboardState = KeyboardState()
        override fun shouldAutoCapitalize(text: String): Boolean = false
        override fun currentLanguage(): String = "ja"
        override fun currentLayoutLanguage(): String = "ja"
    }

    @Test
    fun `requestJapaneseSuggestions appends hiragana reading and katakana as last candidates`() =
        runTest(testDispatcher) {
            val japanesePipeline = SuggestionPipeline(
                state = inputState,
                outputBridge = outputBridge,
                textInputProcessor = mockTextInputProcessor,
                spellCheckManager = mockSpellCheckManager,
                wordLearningEngine = mockWordLearningEngine,
                wordFrequencyRepository = mockWordFrequencyRepository,
                languageManager = mockLanguageManager,
                caseTransformer = mockCaseTransformer,
                scriptConverterRegistry = mockScriptConverterRegistry,
                serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
                host = FakeJapanesePipelineHost()
            )
            japanesePipeline.setJapaneseLayout(true)

            val mockConverter = mock<ScriptConverter>()
            whenever(mockScriptConverterRegistry.forLanguage("ja")).thenReturn(mockConverter)
            whenever(mockConverter.getCandidates("か", "ja")).thenReturn(
                listOf(ConversionCandidate(surface = "化", reading = "か", frequency = 19992, source = "dictionary"))
            )
            whenever(mockSpellCheckManager.getSpellingSuggestionsWithConfidence("か")).thenReturn(emptyList())

            inputState.updateDisplayBuffer("か")
            japanesePipeline.requestSuggestions("か", InputMethod.TYPED)
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(listOf("化", "か", "カ"), capturedSuggestions.take(3))
        }

    @Test
    fun `requestJapaneseSuggestions converts using layout language when primary language differs`() =
        runTest(testDispatcher) {
            // Regression: with ja active but not primary (the normal case once the language cap is
            // lifted), the converter must be looked up by the layout language ("ja"), not the primary
            // ("en"). Previously this returned no converter, so only kana candidates were offered.
            val japanesePipeline = SuggestionPipeline(
                state = inputState,
                outputBridge = outputBridge,
                textInputProcessor = mockTextInputProcessor,
                spellCheckManager = mockSpellCheckManager,
                wordLearningEngine = mockWordLearningEngine,
                wordFrequencyRepository = mockWordFrequencyRepository,
                languageManager = mockLanguageManager,
                caseTransformer = mockCaseTransformer,
                scriptConverterRegistry = mockScriptConverterRegistry,
                serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
                host = object : SuggestionPipelineHost {
                    override fun showSuggestions() = true
                    override fun effectiveSuggestionCount() = 5
                    override fun getKeyboardState() = KeyboardState()
                    override fun shouldAutoCapitalize(text: String) = false
                    override fun currentLanguage() = "en"
                    override fun currentLayoutLanguage() = "ja"
                }
            )
            japanesePipeline.setJapaneseLayout(true)

            val mockConverter = mock<ScriptConverter>()
            whenever(mockScriptConverterRegistry.forLanguage("ja")).thenReturn(mockConverter)
            whenever(mockConverter.getCandidates("か", "ja")).thenReturn(
                listOf(ConversionCandidate(surface = "化", reading = "か", frequency = 19992, source = "dictionary"))
            )
            whenever(mockSpellCheckManager.getSpellingSuggestionsWithConfidence("か")).thenReturn(emptyList())

            inputState.updateDisplayBuffer("か")
            japanesePipeline.requestSuggestions("か", InputMethod.TYPED)
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(listOf("化", "か", "カ"), capturedSuggestions.take(3))
        }

    @Test
    fun `requestJapaneseSuggestions katakana slot reflects full buffer`() = runTest(testDispatcher) {
        val japanesePipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = mockCaseTransformer,
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = FakeJapanesePipelineHost()
        )
        japanesePipeline.setJapaneseLayout(true)

        val mockConverter = mock<ScriptConverter>()
        whenever(mockScriptConverterRegistry.forLanguage("ja")).thenReturn(mockConverter)
        whenever(mockConverter.getCandidates("がっこう", "ja")).thenReturn(
            listOf(ConversionCandidate(surface = "学校", reading = "がっこう", frequency = 50000, source = "dictionary"))
        )
        whenever(mockSpellCheckManager.getSpellingSuggestionsWithConfidence("がっこう")).thenReturn(emptyList())

        inputState.updateDisplayBuffer("がっこう")
        japanesePipeline.requestSuggestions("がっこう", InputMethod.TYPED)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("学校", "がっこう", "ガッコウ"), capturedSuggestions.take(3))
    }

    @Test
    fun `requestJapaneseSuggestions deduplicates if hiragana matches a kanji candidate`() = runTest(testDispatcher) {
        val japanesePipeline = SuggestionPipeline(
            state = inputState,
            outputBridge = outputBridge,
            textInputProcessor = mockTextInputProcessor,
            spellCheckManager = mockSpellCheckManager,
            wordLearningEngine = mockWordLearningEngine,
            wordFrequencyRepository = mockWordFrequencyRepository,
            languageManager = mockLanguageManager,
            caseTransformer = mockCaseTransformer,
            scriptConverterRegistry = mockScriptConverterRegistry,
            serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            host = FakeJapanesePipelineHost()
        )
        japanesePipeline.setJapaneseLayout(true)

        val mockConverter = mock<ScriptConverter>()
        whenever(mockScriptConverterRegistry.forLanguage("ja")).thenReturn(mockConverter)
        whenever(mockConverter.getCandidates("か", "ja")).thenReturn(
            listOf(ConversionCandidate(surface = "か", reading = "か", frequency = 1000, source = "dictionary"))
        )
        whenever(mockSpellCheckManager.getSpellingSuggestionsWithConfidence("か")).thenReturn(emptyList())

        inputState.updateDisplayBuffer("か")
        japanesePipeline.requestSuggestions("か", InputMethod.TYPED)
        testDispatcher.scheduler.advanceUntilIdle()

        val suggestions = capturedSuggestions
        assertEquals(1, suggestions.count { it == "か" })
        assert(suggestions.contains("カ")) { "katakana カ must be present" }
    }

    @Test
    fun `requestJapaneseSuggestions excludes blacklisted conversion candidate but keeps hiragana and katakana`() =
        runTest(testDispatcher) {
            val japanesePipeline = SuggestionPipeline(
                state = inputState,
                outputBridge = outputBridge,
                textInputProcessor = mockTextInputProcessor,
                spellCheckManager = mockSpellCheckManager,
                wordLearningEngine = mockWordLearningEngine,
                wordFrequencyRepository = mockWordFrequencyRepository,
                languageManager = mockLanguageManager,
                caseTransformer = mockCaseTransformer,
                scriptConverterRegistry = mockScriptConverterRegistry,
                serviceScope = kotlinx.coroutines.CoroutineScope(testDispatcher),
                host = FakeJapanesePipelineHost()
            )
            japanesePipeline.setJapaneseLayout(true)

            val mockConverter = mock<ScriptConverter>()
            whenever(mockScriptConverterRegistry.forLanguage("ja")).thenReturn(mockConverter)
            whenever(mockConverter.getCandidates("か", "ja")).thenReturn(
                listOf(ConversionCandidate(surface = "化", reading = "か", frequency = 19992, source = "dictionary"))
            )
            whenever(mockSpellCheckManager.getSpellingSuggestionsWithConfidence("か")).thenReturn(emptyList())
            whenever(mockSpellCheckManager.isWordBlacklisted("化")).thenReturn(true)

            inputState.updateDisplayBuffer("か")
            japanesePipeline.requestSuggestions("か", InputMethod.TYPED)
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(false, capturedSuggestions.contains("化"))
            assertEquals(listOf("か", "カ"), capturedSuggestions.take(2))
        }

    @Test
    fun `requestSuggestions isSuggestionsDisabled emits no suggestions`() = runTest(testDispatcher) {
        inputState.isSuggestionsDisabled = true
        pipeline.requestSuggestions("hello", InputMethod.TYPED)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockTextInputProcessor, never()).processWordInput(any(), any())
        assertEquals(emptyList<String>(), capturedSuggestions)
    }

    @Test
    fun `coordinateStateTransition isSuggestionsDisabled does not update suggestions`() {
        inputState.isSuggestionsDisabled = true
        val wordState = WordState(
            buffer = "hello",
            suggestions = listOf(SpellingSuggestion("hello", 0.9, 0, "dict", preserveCase = false))
        )

        pipeline.coordinateStateTransition(wordState)

        assertEquals(emptyList<String>(), capturedSuggestions)
    }

    @Test
    fun `showBigramPredictions isSuggestionsDisabled emits no predictions`() = runTest(testDispatcher) {
        inputState.isSuggestionsDisabled = true
        inputState.lastCommittedWord = "hello"
        whenever(mockWordFrequencyRepository.getBigramPredictions(any(), any(), any()))
            .thenReturn(setOf("world"))

        pipeline.showBigramPredictions()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList<String>(), capturedSuggestions)
    }

    // ---- Bug C: the expandable "more candidates" pane includes the custom row after the predictions. ----

    @Test
    fun `expandedClusterCandidates appends the custom row after the DAWG predictions`() {
        inputState.displayBuffer = "Deh"
        inputState.setCustomSuggestions(listOf("brb", "omw"))
        whenever(mockSpellCheckManager.clusterCandidatesFor(eq("Deh"), eq("en"), any()))
            .thenReturn(listOf("Yes", "Yeh", "Deg"))
        // Real transformer would re-case; the mock just echoes the words so the assertion is exact.
        whenever(mockCaseTransformer.applyCasingToSuggestions(any(), any(), any(), any()))
            .thenAnswer { inv ->
                @Suppress("UNCHECKED_CAST")
                (inv.arguments[0] as List<SpellingSuggestion>).map { it.word }
            }

        val pane = pipeline.expandedClusterCandidates()

        assertEquals(listOf("Yes", "Yeh", "Deg", "brb", "omw"), pane)
    }

    @Test
    fun `expandedClusterCandidates on empty buffer is the pending row plus the custom row`() {
        inputState.displayBuffer = ""
        inputState.setCustomSuggestions(listOf("brb"))
        inputState.pendingSuggestions = listOf("the", "to")

        val pane = pipeline.expandedClusterCandidates()

        assertEquals(listOf("the", "to", "brb"), pane)
    }

    @Test
    fun `expandedClusterCandidates without a custom row returns predictions unchanged`() {
        inputState.displayBuffer = "Deh"
        whenever(mockSpellCheckManager.clusterCandidatesFor(eq("Deh"), eq("en"), any()))
            .thenReturn(listOf("Yes", "Yeh"))
        whenever(mockCaseTransformer.applyCasingToSuggestions(any(), any(), any(), any()))
            .thenAnswer { inv ->
                @Suppress("UNCHECKED_CAST")
                (inv.arguments[0] as List<SpellingSuggestion>).map { it.word }
            }

        val pane = pipeline.expandedClusterCandidates()

        assertEquals(listOf("Yes", "Yeh"), pane)
    }

    // ---- Proper casing at the bar funnel: the pronoun and the dictionary's cased overlay. ----

    /** Echo the words as given — the real transformer keeps a preserve-case surface verbatim mid-sentence. */
    private fun stubCasingPassThrough() {
        whenever(mockCaseTransformer.applyCasingToSuggestions(any(), any(), any(), any()))
            .thenAnswer { inv ->
                @Suppress("UNCHECKED_CAST")
                (inv.arguments[0] as List<SpellingSuggestion>).map { it.word }
            }
    }

    @Test
    fun `the English pronoun shows capitalised in the bar - not only on commit`() {
        stubCasingPassThrough()
        inputState.displayBuffer = "i"
        whenever(mockSpellCheckManager.properCasing(any(), any())).thenReturn(null)

        val bar = pipeline.storeAndCapitalizeSuggestions(
            listOf(SpellingSuggestion("i", 1.0, 0, "typed"), SpellingSuggestion("in", 0.9, 1, "cluster"))
        )

        assertEquals(listOf("I", "in"), bar)
        // The raw list the commit re-derives from carries the same surface, preserve-case.
        val raw = inputState.currentRawSuggestions.first()
        assertEquals("I", raw.word)
        assertEquals(true, raw.preserveCase)
    }

    @Test
    fun `a dictionary proper noun takes its cased surface from the overlay`() {
        stubCasingPassThrough()
        inputState.displayBuffer = "czech"
        whenever(mockSpellCheckManager.properCasing(eq("czech"), eq("en"))).thenReturn("Czech")
        whenever(mockSpellCheckManager.properCasing(eq("check"), eq("en"))).thenReturn(null)

        val bar = pipeline.storeAndCapitalizeSuggestions(
            listOf(SpellingSuggestion("czech", 1.0, 0, "typed"), SpellingSuggestion("check", 0.9, 1, "spell"))
        )

        assertEquals(listOf("Czech", "check"), bar)
    }

    @Test
    fun `a learned word keeps the casing you taught it - the overlay never overrides preserve-case`() {
        stubCasingPassThrough()
        inputState.displayBuffer = "czech"
        whenever(mockSpellCheckManager.properCasing(any(), any())).thenReturn("Czech")

        val bar = pipeline.storeAndCapitalizeSuggestions(
            listOf(SpellingSuggestion("czech", 1.0, 0, "learned", preserveCase = true))
        )

        assertEquals(listOf("czech"), bar)
    }

    @Test
    fun `an own dictionary entry with a capital dresses the history and a lower-case learned word`() {
        stubCasingPassThrough()
        inputState.displayBuffer = "ji"
        whenever(mockSpellCheckManager.properCasing(eq("jiyūsagyōban"), eq("en"))).thenReturn("Jiyūsagyōban")
        whenever(mockSpellCheckManager.userCasing(eq("jisho"), eq("en"))).thenReturn("Jisho")

        val bar = pipeline.storeAndCapitalizeSuggestions(
            listOf(
                SpellingSuggestion("jiyūsagyōban", 1.0, 0, "history"),
                SpellingSuggestion("jisho", 0.9, 1, "learned", preserveCase = true)
            )
        )

        assertEquals(listOf("Jiyūsagyōban", "Jisho"), bar)
    }

    private fun polish(vararg here: Pair<String, Int>) {
        whenever(mockSpellCheckManager.hasSpellings(eq("polish"), eq("en"))).thenReturn(true)
        whenever(mockSpellCheckManager.spellingsAfter(eq("polish"), eq("en"), anyOrNull()))
            .thenReturn(here.map { (surface, count) -> SpellCheckManager.Spelling(surface, count) })
    }

    private fun row(source: String, vararg words: String) = pipeline.storeAndCapitalizeSuggestions(
        words.mapIndexed { i, w -> SpellingSuggestion(w, 1.0 - i * 0.1, i, source) }
    )

    @Test
    fun `both spellings stand side by side in the place of the word`() {
        stubCasingPassThrough()
        inputState.displayBuffer = "po"
        polish("Polish" to 0, "polish" to 0)

        assertEquals(listOf("police", "Polish", "polish", "pole"), row("history", "police", "polish", "pole"))
        val raw = inputState.currentRawSuggestions
        assertEquals(listOf(false, true, false, false), raw.map { it.preserveCase })
    }

    @Test
    fun `the next-word row offers the spelling written here, both when both were`() {
        stubCasingPassThrough()
        inputState.displayBuffer = ""

        polish("Polish" to 2, "polish" to 0)
        assertEquals(listOf("Polish"), row("bigram", "polish"))
        polish("Polish" to 2, "polish" to 1)
        assertEquals(listOf("Polish", "polish"), row("bigram", "polish"))
        polish("Polish" to 0, "polish" to 0)
        assertEquals(listOf("Polish", "polish"), row("bigram", "polish"))
    }

    @Test
    fun `a typed word keeps the lead until this place has shown the other spelling`() {
        stubCasingPassThrough()
        inputState.displayBuffer = "polish"

        polish("Polish" to 0, "polish" to 0)
        assertEquals(listOf("polish", "Polish"), row("typed", "polish"))
        polish("Polish" to 1, "polish" to 0)
        assertEquals(listOf("Polish", "polish"), row("typed", "polish"))
    }

    @Test
    fun `two spellings that read the same are shown once`() {
        whenever(mockCaseTransformer.applyCasingToSuggestions(any(), any(), any(), any()))
            .thenAnswer { inv ->
                @Suppress("UNCHECKED_CAST")
                (inv.arguments[0] as List<SpellingSuggestion>).map { it.word.replaceFirstChar(Char::uppercaseChar) }
            }
        inputState.displayBuffer = "po"
        polish("polish" to 1, "Polish" to 0)

        assertEquals(listOf("Polish"), row("history", "polish"))
        assertEquals(2, inputState.currentRawSuggestions.size)
    }

    @Test
    fun `a spelling is counted after its word, but not at the beginning of a sentence`() {
        polish("Polish" to 0, "polish" to 0)
        whenever(mockSpellCheckManager.hasSpellings(eq("Polish"), eq("en"))).thenReturn(true)
        inputState.displayBuffer = "polish"
        whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("We speak polish")
        pipeline.recordWordUsage("Polish")
        verify(mockSpellCheckManager).recordSpelling("Polish", "en", "speak")
        verify(mockSpellCheckManager).recordUserDictionaryUse(any(), eq("Polish"))

        whenever(mockIc.getTextBeforeCursor(any(), any())).thenReturn("Yes. polish")
        pipeline.recordWordUsage("Polish")
        verify(mockSpellCheckManager, times(1)).recordSpelling(any(), any(), anyOrNull())
        verify(mockSpellCheckManager, times(1)).recordUserDictionaryUse(any(), any())
    }

    @Test
    fun `properCasingFor answers the swipe path on the layout language`() {
        whenever(mockSpellCheckManager.properCasing(eq("monday"), eq("en"))).thenReturn("Monday")
        whenever(mockSpellCheckManager.properCasing(eq("hello"), eq("en"))).thenReturn(null)

        assertEquals("Monday", pipeline.properCasingFor("monday"))
        assertEquals("I", pipeline.properCasingFor("i"))
        assertEquals(null, pipeline.properCasingFor("hello"))
    }
}
