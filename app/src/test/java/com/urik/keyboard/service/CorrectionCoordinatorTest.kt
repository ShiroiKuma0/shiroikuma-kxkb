package com.urik.keyboard.service

import androidx.room.Room
import com.urik.keyboard.data.WordCorrectionRepository
import com.urik.keyboard.data.WordFrequencyRepository
import com.urik.keyboard.data.database.KeyboardDatabase
import com.urik.keyboard.utils.CacheMemoryManager
import com.urik.keyboard.utils.ManagedCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A slip noticed a word or two later (白い熊, 2026-12-25), on a real database and a fake field: one tap puts
 * the text right, takes back what the wrong word taught, and teaches the right one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CorrectionCoordinatorTest {
    private val sameTaps = listOf(
        listOf("it", "in", "on"), listOf("it's", "its"), listOf("live", "love")
    )
    private lateinit var db: KeyboardDatabase
    private lateinit var words: WordFrequencyRepository
    private lateinit var corrections: WordCorrectionRepository
    private lateinit var state: InputStateManager
    private lateinit var bridge: OutputBridge
    private lateinit var coordinator: CorrectionCoordinator
    private val field = FakeInputConnection()
    private val job = SupervisorJob()
    private var items: List<CorrectionItem> = emptyList()
    private var alarms = 0

    @Before
    fun setUp() {
        db = Room
            .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val caches = mock<CacheMemoryManager>()
        whenever(caches.createCache<String, Int>(eq("user_word_frequency_cache"), any(), anyOrNull()))
            .thenReturn(ManagedCache("t_freq", 2000, null))
        whenever(caches.createCache<String, LinkedHashSet<String>>(eq("user_bigram_cache"), any(), anyOrNull()))
            .thenReturn(ManagedCache("t_bigram", 100, null))
        val normalizer = WordNormalizer()
        words = WordFrequencyRepository(db, db.userWordFrequencyDao(), db.userWordBigramDao(), normalizer, caches)
        corrections = WordCorrectionRepository(db.wordCorrectionDao(), normalizer)
        state = InputStateManager(mock(), {}, { false }, {})
        bridge = OutputBridge(state, mock(), mock(), { field })
        val speller = mock<SpellCheckManager>()
        whenever(speller.tapsFor(any())).thenAnswer { call ->
            val word = call.getArgument<String>(0).lowercase()
            sameTaps.firstOrNull { word in it }?.first() ?: word
        }
        runBlocking {
            whenever(speller.tapRivals(any(), any(), any())).thenAnswer { call ->
                val word = call.getArgument<String>(0).lowercase()
                sameTaps.firstOrNull { word in it }.orEmpty() - word
            }
        }
        coordinator = CorrectionCoordinator(
            state, bridge, speller, words, corrections, { CoroutineScope(Dispatchers.Default + job) },
            {}, { items = it }, { alarms++ }, { true }
        )
    }

    @After
    fun tearDown() {
        settle()
        db.close()
    }

    private fun settle() = runBlocking { job.children.toList().joinAll() }

    /** Type and commit [word] the way the pipeline does: learned while it is still composing, then a space. */
    private fun type(word: String, chosen: Boolean = false) {
        field.setComposingText(word, 1)
        state.updateDisplayBuffer(word)
        state.composingRegionStart = field.composingStart
        val text = bridge.safeGetTextBeforeCursor(120)
        val boundary = PairBoundary.before(text, word)
        val key = (boundary as? PairBoundary.Boundary.After)?.key
        words.incrementFrequency(word, "en")
        key?.let { words.recordBigram(it, word, "en") }
        coordinator.onWordLearned(word, "en", key, boundary, text, word, chosen)
        field.commitText("$word ", 1)
        state.updateDisplayBuffer("")
        state.composingRegionStart = -1
        settle()
    }

    private fun type(vararg text: String) = text.forEach { type(it) }

    private fun compose(letters: String) {
        field.setComposingText(letters, 1)
        state.updateDisplayBuffer(letters)
        state.composingRegionStart = field.composingStart
    }

    private fun item(word: String): CorrectionItem = items.last { it.word == word }

    private fun correct(word: String, rival: String) {
        coordinator.correct(item(word).id, rival)
        settle()
    }

    private fun count(word: String) = runBlocking { words.getFrequency(word, "en") }

    private fun pair(a: String, b: String) = runBlocking { words.pairCounts(a, listOf(b), "en")[b] ?: 0 }

    private fun learn(a: String, b: String, times: Int) {
        repeat(times) { words.recordBigram(a, b, "en") }
        settle()
    }

    @Test
    fun `the learned pairs raise the alarm once a place is clear`() {
        learn("love", "music", 7)
        type("people", "live", "music")
        assertEquals(0, alarms)

        learn("love", "music", 9)
        coordinator.onFieldStarted()
        type("others", "live", "music")
        assertEquals("two typings of the wrong word want sixteen of the right one", 1, alarms)
    }

    @Test
    fun `the learned pairs are silent about a word chosen by hand`() {
        learn("love", "music", 20)
        type("people")
        type("live", chosen = true)
        type("music")
        assertEquals(0, alarms)
    }

    @Test
    fun `one tap moves the text and all three lessons`() {
        type("they", "live", "it", "the", "city")
        assertEquals(1, pair("live", "it"))
        assertEquals(1, pair("it", "the"))

        correct("it", "in")

        assertEquals("they live in the city ", field.textBuffer.toString())
        assertEquals(field.textBuffer.length, field.selectionStart)
        assertEquals(0, count("it"))
        assertEquals(1, count("in"))
        assertEquals(0, pair("live", "it"))
        assertEquals(CorrectionCoordinator.WEIGHT, pair("live", "in"))
        assertEquals(0, pair("it", "the"))
        assertEquals(1, pair("in", "the"))
    }

    @Test
    fun `the word in progress stays in progress`() {
        type("lost", "it's", "roof")
        compose("ne")

        correct("it's", "its")

        assertEquals("lost its roof ne", field.textBuffer.toString())
        assertEquals("ne", field.textBuffer.substring(field.composingStart, field.composingEnd))
        assertEquals(field.composingStart, state.composingRegionStart)
        assertEquals(field.textBuffer.length, field.selectionStart)
    }

    @Test
    fun `the replacement keeps the casing of the text`() {
        type("It", "the")
        coordinator.correct(items.last().id, "in")
        assertEquals("In the ", field.textBuffer.toString())
    }

    @Test
    fun `the second correction in one place leads whatever had piled up`() {
        repeat(12) { words.recordBigram("live", "it", "en") }
        type("live", "it", "here")
        correct("it", "in")
        assertTrue(pair("live", "it") > pair("live", "in"))

        type("live", "it", "there")
        coordinator.correct(items.last { it.word == "it" }.id, "in")
        settle()

        assertTrue("in must lead", pair("live", "in") > pair("live", "it"))
    }

    @Test
    fun `undo takes back the text and every count`() {
        type("live", "it", "the")
        correct("it", "in")
        coordinator.undo(item("in").id)
        settle()

        assertEquals("live it the ", field.textBuffer.toString())
        assertEquals(1, count("it"))
        assertEquals(0, count("in"))
        assertEquals(1, pair("live", "it"))
        assertEquals(0, pair("live", "in"))
        assertEquals(1, pair("it", "the"))
        assertEquals(0, pair("in", "the"))
        assertTrue(runBlocking { db.wordCorrectionDao().getAll() }.isEmpty())
    }

    @Test
    fun `undo also moves the pair of a word typed after the correction`() {
        type("live", "it")
        correct("it", "in")
        type("the")
        coordinator.undo(item("in").id)
        settle()

        assertEquals(1, pair("it", "the"))
        assertEquals(0, pair("in", "the"))
    }

    @Test
    fun `deleting the word and typing its rival is a correction too`() {
        type("live", "it")
        field.deleteSurroundingText(3, 0)
        type("in")

        assertEquals("live in ", field.textBuffer.toString())
        assertEquals(0, count("it"))
        assertEquals(1, count("in"))
        assertEquals(0, pair("live", "it"))
        assertEquals(CorrectionCoordinator.WEIGHT, pair("live", "in"))
    }

    @Test
    fun `the same rival typed again elsewhere corrects nothing`() {
        type("get", "to", "it", "to", "in")
        assertEquals(1, count("it"))
        assertEquals(1, pair("to", "it"))
    }

    @Test
    fun `the word after raises the alarm once`() {
        type("they", "live", "it", "the", "city")
        assertEquals(1, alarms)
        assertTrue(item("it").suspected)
        assertEquals("in", item("it").rivals.first())
    }

    @Test
    fun `no alarm where the word before asks for the word, nor for one picked on purpose`() {
        type("give", "it", "the")
        assertEquals(0, alarms)
        type("live")
        type("it", chosen = true)
        type("the")
        assertEquals(0, alarms)
    }

    @Test
    fun `a mistake corrected here before raises the alarm by itself`() {
        type("zebra", "live", "zebra")
        correct("live", "love")
        assertEquals(0, alarms)
        type("zebra", "live")
        assertEquals(1, alarms)
    }

    @Test
    fun `a word deleted from the text leaves the strip`() {
        type("live", "it")
        field.deleteSurroundingText(3, 0)
        coordinator.scheduleRefresh()
        settle()
        assertEquals(listOf("live"), items.map { it.word })
    }

    @Test
    fun `a word tapped in the text is corrected and the caret returns`() {
        type("live", "it", "the", "city")
        val end = field.selectionStart
        field.setSelection(7, 7)
        field.setComposingRegion(5, 7)
        state.onRecompositionSucceeded("it", 5)
        coordinator.onWordTapped("it", 5, end)

        assertTrue(coordinator.correctTapped("in", "en"))
        settle()

        assertEquals("live in the city ", field.textBuffer.toString())
        assertEquals(end, field.selectionStart)
        assertEquals(0, pair("live", "it"))
        assertEquals(1, pair("in", "the"))
    }

    @Test
    fun `a tapped word that was typed long ago is learned from the text alone`() {
        field.textBuffer.append("live it the city")
        field.setSelection(7, 7)
        field.setComposingRegion(5, 7)
        state.onRecompositionSucceeded("it", 5)
        coordinator.onWordTapped("it", 5, 16)

        assertTrue(coordinator.correctTapped("in", "en"))
        settle()

        assertEquals("live in the city", field.textBuffer.toString())
        assertEquals(CorrectionCoordinator.WEIGHT, pair("live", "in"))
    }
}
