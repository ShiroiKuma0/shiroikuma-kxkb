package com.urik.keyboard.service

import android.content.Context
import android.content.res.AssetManager
import android.graphics.PointF
import com.urik.keyboard.data.UserDictionaryRepository
import com.urik.keyboard.data.WordFrequencyRepository
import com.urik.keyboard.data.database.UserDictionaryDao
import com.urik.keyboard.data.database.UserDictionaryEntry
import com.urik.keyboard.data.database.UserDictionaryKind
import com.urik.keyboard.utils.CacheMemoryManager
import com.urik.keyboard.utils.ManagedCache
import java.io.ByteArrayInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * What 白い熊 corrects once is offered ever after (2026-12-10): "ie" must offer "i.e." — from a correction
 * stored as a shortcut, from an own word written with periods, and from the starter abbreviations — and
 * never from a mere prefix of it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AbbreviationSuggestionTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var context: Context
    private lateinit var assetManager: AssetManager
    private lateinit var languageManager: LanguageManager
    private lateinit var wordLearningEngine: WordLearningEngine
    private lateinit var wordFrequencyRepository: WordFrequencyRepository
    private lateinit var cacheMemoryManager: CacheMemoryManager
    private lateinit var blacklistRepository: BlacklistRepository
    private lateinit var wordNormalizer: WordNormalizer
    private lateinit var spellCheckManager: SpellCheckManager
    private val dao: UserDictionaryDao = mock()

    private val testDictionary =
        """
        i 25000000
        in 29000000
        die 300000
        tie 200000
        email 100000
        """.trimIndent()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        context = mock()
        assetManager = mock()
        languageManager = mock()
        cacheMemoryManager = mock()

        wordNormalizer = mock()
        whenever(wordNormalizer.stripDiacritics(any())).thenAnswer { it.arguments[0] as String }
        whenever(wordNormalizer.canonicalizeApostrophes(any())).thenAnswer { it.arguments[0] as String }

        wordLearningEngine =
            mock {
                onBlocking { isWordLearned(any()) } doReturn false
                onBlocking { areWordsLearned(any()) } doReturn emptyMap()
                onBlocking { getSimilarLearnedWordsWithFrequency(any(), any(), any()) } doReturn emptyList()
                onBlocking { getLearnedWordsForLanguage(any()) } doReturn emptyList()
                onBlocking { removeWord(any()) } doReturn Result.success(false)
            }

        wordFrequencyRepository =
            mock {
                onBlocking { getFrequency(any(), any()) } doReturn 0
                onBlocking { getFrequencies(any(), any()) } doReturn emptyMap()
                onBlocking { topWords(any(), any()) } doReturn emptyList()
                onBlocking { forget(any(), any()) } doReturn false
            }

        blacklistRepository = mock { onBlocking { getAll() } doReturn emptySet() }

        val suggestionCache = ManagedCache<String, List<SpellingSuggestion>>("t_sug", 500, null)
        val dictionaryCache = ManagedCache<String, Boolean>("t_dict", 1000, null)
        whenever(
            cacheMemoryManager.createCache<String, List<SpellingSuggestion>>(
                eq("spell_suggestions"),
                eq(500),
                anyOrNull()
            )
        ).thenReturn(suggestionCache)
        whenever(
            cacheMemoryManager.createCache<String, Boolean>(eq("dictionary_cache"), eq(1000), anyOrNull())
        ).thenReturn(dictionaryCache)

        val languageFlow = MutableStateFlow("en")
        whenever(languageManager.currentLanguage).thenReturn(languageFlow)
        whenever(languageManager.currentLayoutLanguage).thenReturn(languageFlow)
        whenever(languageManager.activeLanguages).thenReturn(MutableStateFlow(listOf("en")))
        whenever(languageManager.effectiveDictionaryLanguages).thenReturn(MutableStateFlow(listOf("en")))
        whenever(languageManager.keyPositions).thenReturn(MutableStateFlow<Map<Char, PointF>>(emptyMap()))

        whenever(context.assets).thenReturn(assetManager)
        val urikBytes = TestUrikBuilder.buildUrikFromText(testDictionary)
        whenever(assetManager.open("dictionaries/en.urik")).thenAnswer { ByteArrayInputStream(urikBytes) }

        spellCheckManager =
            SpellCheckManager(
                context = context,
                languageManager = languageManager,
                wordLearningEngine = wordLearningEngine,
                wordFrequencyRepository = wordFrequencyRepository,
                cacheMemoryManager = cacheMemoryManager,
                blacklistRepository = blacklistRepository,
                ioDispatcher = testDispatcher,
                wordNormalizer = wordNormalizer,
                userDictionaryRepository = UserDictionaryRepository(dao, wordNormalizer)
            )
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    private suspend fun own(vararg entries: Triple<UserDictionaryKind, String, String>) {
        whenever(dao.getForLanguage("en")).thenReturn(
            entries.mapIndexed { i, (kind, key, value) ->
                UserDictionaryEntry(
                    id = i + 1L, languageTag = "en", kind = kind.tag, matchKey = key, value = value, frequency = 2
                )
            }
        )
    }

    private suspend fun bar(buffer: String): List<String> =
        spellCheckManager.getSpellingSuggestionsWithConfidence(buffer).map { it.word }

    @Test
    fun `a stored correction is offered for its taps and not for a prefix of them`() = runTest {
        own(Triple(UserDictionaryKind.SHORTCUT, "ie", "i.e."))

        assertEquals("i.e.", bar("ie").first())
        assertFalse("i.e." in bar("i"))
    }

    @Test
    fun `an own word written with periods is reached by its letters alone`() = runTest {
        own(Triple(UserDictionaryKind.WORD, "s.r.o.", "s.r.o."))

        assertTrue("s.r.o." in bar("sro"))
        assertFalse("s.r.o." in bar("sr"))
    }

    @Test
    fun `an own word with a hyphen is still predicted from its first letters`() = runTest {
        own(Triple(UserDictionaryKind.WORD, "e-mail", "e-mail"))

        assertTrue("e-mail" in bar("em"))
        assertTrue("e-mail" in bar("email"))
    }

    @Test
    fun `the starter abbreviations are offered below an entry of one's own`() = runTest {
        own(Triple(UserDictionaryKind.SHORTCUT, "eg", "EG"))

        val words = bar("eg")

        assertTrue("got: $words", "e.g." in words)
        assertTrue("got: $words", words.indexOf("EG") < words.indexOf("e.g."))
        assertFalse("e.g." in bar("e"))
    }
}
