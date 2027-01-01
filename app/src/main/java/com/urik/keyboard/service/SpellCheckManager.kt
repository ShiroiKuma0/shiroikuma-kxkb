@file:Suppress("ktlint:standard:no-wildcard-imports")

package com.urik.keyboard.service

import android.content.Context
import com.urik.keyboard.dictionary.BareFormRemovelist
import com.urik.keyboard.dictionary.LevenshteinAutomaton
import com.urik.keyboard.dictionary.UrikDictionary
import com.urik.keyboard.settings.KeyboardSettings
import com.urik.keyboard.utils.CacheMemoryManager
import com.urik.keyboard.utils.ErrorLogger
import com.urik.keyboard.utils.ManagedCache
import com.urik.keyboard.utils.MemoryPressureSubscriber
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeoutException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Spelling suggestion with confidence score.
 *
 * @property source "learned" (user data), "dictionary" (built-in), or "completion" (predictive)
 */
data class SpellingSuggestion(
    val word: String,
    val confidence: Double,
    val ranking: Int,
    val source: String = "unknown",
    val preserveCase: Boolean = false
)

/**
 * Spell checking and suggestion generation using URIK dictionary format.
 */
@Singleton
class SpellCheckManager
@Inject
constructor(
    private val context: Context,
    private val languageManager: LanguageManager,
    private val wordLearningEngine: WordLearningEngine,
    private val wordFrequencyRepository: com.urik.keyboard.data.WordFrequencyRepository,
    private val wordNormalizer: WordNormalizer,
    cacheMemoryManager: CacheMemoryManager,
    private val blacklistRepository: BlacklistRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fatFingerExpander: FatFingerExpander = FatFingerExpander(),
    // The unified per-language user dictionary (explicit words + shortcuts). Nullable so the many direct
    // test constructions stay valid; the real instance is supplied by the Hilt provider.
    private val userDictionaryRepository: com.urik.keyboard.data.UserDictionaryRepository? = null,
    private val wordCasingRepository: com.urik.keyboard.data.WordCasingRepository? = null
) : MemoryPressureSubscriber {
    private val initializationComplete = CompletableDeferred<Boolean>()
    private var initializationJob: Job? = null
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val urikDictionaries = ConcurrentHashMap<String, UrikDictionary>()

    /**
     * Per language, the PROPER-CASING overlay `dictionaries/<lang>.cased` keyed by lowercase word: the bundled
     * .urik dictionaries carry no case at all, so this is what turns a dictionary "czech" into the "Czech" the
     * bar shows and commits. Loaded next to the dictionary; absent file = empty map. See [properCasing].
     */
    private val casedSurfaces = ConcurrentHashMap<String, Map<String, String>>()

    @Volatile private var currentLanguage: String = "en"

    @Volatile private var cachedLocale: Locale = Locale.forLanguageTag("en")

    private val suggestionCache: ManagedCache<String, List<SpellingSuggestion>> =
        cacheMemoryManager.createCache(
            name = "spell_suggestions",
            maxSize = SUGGESTION_CACHE_SIZE
        )

    private val dictionaryCache: ManagedCache<String, Boolean> =
        cacheMemoryManager.createCache(
            name = "dictionary_cache",
            maxSize = DICTIONARY_CACHE_SIZE
        )

    private val blacklistedWords = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var isInitialized = false

    @Volatile
    var isDegradedMode: Boolean = false
        private set

    @Volatile
    private var cachedKeyPositions = emptyMap<Char, android.graphics.PointF>()

    @Volatile
    private var cachedAverageKeySpacing = 0.0

    @Volatile
    private var cachedAdjacentKeyMap = emptyMap<Char, Set<Char>>()

    init {
        cacheMemoryManager.registerPressureSubscriber(this)

        initializationJob =
            initScope.launch {
                val success =
                    try {
                        withContext(ioDispatcher) {
                            loadBlacklist()
                            initializeUrik()
                        }
                        true
                    } catch (e: Exception) {
                        ErrorLogger.logException(
                            component = "SpellCheckManager",
                            severity = ErrorLogger.Severity.HIGH,
                            exception = e,
                            context = mapOf("phase" to "initialization")
                        )
                        false
                    }
                if (!success) {
                    isDegradedMode = true
                }
                initializationComplete.complete(success)
            }

        initScope.launch {
            languageManager.activeLanguages.collect { newLanguages ->
                if (isInitialized) {
                    newLanguages.forEach { languageCode ->
                        withContext(ioDispatcher) {
                            preloadLanguage(languageCode)
                        }
                    }
                }
            }
        }

        initScope.launch {
            languageManager.effectiveDictionaryLanguages.collect {
                if (isInitialized) {
                    suggestionCache.invalidateAll()
                    dictionaryCache.invalidateAll()
                }
            }
        }

        initScope.launch {
            languageManager.keyPositions.collect { positions ->
                cachedKeyPositions = positions
                val avgSpacing =
                    if (positions.size >= 2) {
                        calculateAverageKeySpacing(positions)
                    } else {
                        0.0
                    }
                cachedAverageKeySpacing = avgSpacing
                cachedAdjacentKeyMap =
                    if (positions.isNotEmpty() && avgSpacing > 0.0) {
                        fatFingerExpander.buildAdjacentKeyMap(positions, avgSpacing)
                    } else {
                        emptyMap()
                    }
            }
        }
    }

    private suspend fun ensureInitialized(): Boolean = withTimeoutOrNull(INITIALIZATION_TIMEOUT_MS) {
        initializationComplete.await()
    } ?: run {
        isDegradedMode = true
        ErrorLogger.logException(
            component = "SpellCheckManager",
            severity = ErrorLogger.Severity.CRITICAL,
            exception = TimeoutException("Initialization timeout after ${INITIALIZATION_TIMEOUT_MS}ms"),
            context = mapOf("phase" to "ensureInitialized")
        )
        false
    }

    private suspend fun loadBlacklist() {
        blacklistedWords.addAll(blacklistRepository.getAll())
    }

    private fun initializeUrik() {
        currentLanguage = getCurrentLanguage()
        val dict = loadUrikDictionary(currentLanguage)
        if (dict != null) {
            urikDictionaries[currentLanguage] = dict
            isInitialized = true
        } else {
            error("Failed to load URIK dictionary for $currentLanguage")
        }
    }

    private fun preloadLanguage(languageCode: String) {
        if (languageCode !in KeyboardSettings.SUPPORTED_LANGUAGES) return
        if (urikDictionaries[languageCode] == null) {
            loadUrikDictionary(languageCode)?.let { urikDictionaries[languageCode] = it }
        }
    }

    private fun loadUrikDictionary(languageCode: String): UrikDictionary? = try {
        val stream = context.assets.open("dictionaries/$languageCode.urik")
        // Removed words = the hand-curated bare-form list + (if present) the generated `<lang>.removed`
        // cross-language pollution list, which strips foreign words the corpus-built dictionary inherited
        // (e.g. English "bad/bed/bag" inside the Czech dictionary). Both are honoured at lookup/candidate time.
        val removed = BareFormRemovelist.forLanguage(languageCode) + loadRemovedWords(languageCode)
        casedSurfaces[languageCode] = loadCasedWords(languageCode)
        UrikDictionary(stream, removed)
    } catch (_: Exception) {
        null
    }

    /**
     * The generated proper-casing list `dictionaries/<lang>.cased` (one cased surface per line, see
     * `tools/case_dictionaries.sh`), keyed by its lowercase form.
     */
    private fun loadCasedWords(languageCode: String): Map<String, String> = try {
        context.assets.open("dictionaries/$languageCode.cased").bufferedReader().useLines { lines ->
            val map = HashMap<String, String>()
            for (line in lines) {
                val surface = line.trim()
                if (surface.isNotEmpty()) map[surface.lowercase()] = surface
            }
            map
        }
    } catch (_: Exception) {
        emptyMap()
    }

    /**
     * The proper-cased surface of a dictionary [word] in [languageCode] ("czech" -> "Czech", "monday" ->
     * "Monday"), or null when the word is not a proper noun there. Case-insensitive on the way in, so the
     * typed "CZECH" resolves too (the caller's casing pass then applies caps-lock etc. on top).
     * 白い熊's own dictionary comes first ([userCasing]).
     */
    fun properCasing(word: String, languageCode: String): String? {
        val lang = languageCode.split("-").first()
        userCasing(word, lang)?.let { return it }
        val map = casedSurfaces[lang] ?: run {
            // The dictionary load populates it; a language queried before its dictionary loads gets the file
            // read here, once (a missing file caches as empty).
            val loaded = loadCasedWords(lang)
            casedSurfaces.putIfAbsent(lang, loaded)
            loaded
        }
        if (map.isEmpty()) return null
        return map[word.lowercase()]
    }

    /**
     * The spelling the user dictionary of [languageCode] holds for [word], or null (白い熊, 2026-12-31: a word
     * added as "Jiyūsagyōban" is never offered in lower case). The typing history and the word pairs are
     * stored in lower case, and an entry that is offered only once typed in full (a shortcut, a correction)
     * leaves its first taps to them — so the entry has to dress whatever store the word came from.
     */
    fun userCasing(word: String, languageCode: String): String? =
        spellingsOf(word, languageCode.split("-").first()).singleOrNull()?.surface?.takeIf { it.any(Char::isUpperCase) }

    /** One spelling of a word that has several; [usedHere] is how often it was written after the word before. */
    data class Spelling(val surface: String, val usedHere: Int)

    private data class Candidate(val surface: String, val uses: Int)

    /**
     * The spellings 白い熊 may mean by [word]: those the user dictionary holds, and beside a capital the plain
     * word when that is an ordinary word of its own ("Mate" and "mate", never "praha") and was not taken off
     * the bar. Empty when the user dictionary holds no capital for it.
     */
    private fun spellingsOf(word: String, lang: String): List<Candidate> {
        val lower = word.lowercase()
        val own = userDictionaryRepository?.casedValues(lang)?.get(lower) ?: return emptyList()
        val candidates = own.map { Candidate(it.value, it.frequency) }
        val plainToo = own.none { it.value == lower } && ordinaryWords[lang]?.get(lower) == true &&
            wordCasingRepository?.isDropped(lang, lower) != true
        return if (plainToo) candidates + Candidate(lower, 0) else candidates
    }

    /** Has [word] more than one spelling (白い熊, 2026-12-31: words added in both cases are offered in both)? */
    fun hasSpellings(word: String, languageCode: String): Boolean =
        spellingsOf(word, languageCode.split("-").first()).size > 1

    /**
     * The spellings of [word], or none when it has fewer than two: first the one written most often after
     * [key] — what a word pair is stored under in this place, null when no word stands before — then the one
     * written most often anywhere.
     */
    fun spellingsAfter(word: String, languageCode: String, key: String?): List<Spelling> {
        val lang = languageCode.split("-").first()
        val candidates = spellingsOf(word, lang)
        if (candidates.size < 2) return emptyList()
        return candidates
            .sortedWith(
                compareByDescending<Candidate> { wordCasingRepository?.countAfter(lang, key, it.surface) ?: 0 }
                    .thenByDescending { wordCasingRepository?.countOf(lang, it.surface) ?: 0 }
                    .thenByDescending { it.uses }
            )
            .map { Spelling(it.surface, wordCasingRepository?.countAfter(lang, key, it.surface) ?: 0) }
    }

    /** [surface] was written after [key]; counted when it is one of several spellings of its word. */
    fun recordSpelling(surface: String, languageCode: String, key: String?) {
        val lang = languageCode.split("-").first()
        val spellings = spellingsOf(surface, lang)
        if (spellings.size > 1 && spellings.any { it.surface == surface }) {
            wordCasingRepository?.record(lang, key, surface)
        }
    }

    /**
     * Stop offering [surface], the plain spelling the dictionary put beside a capital of 白い熊's own. False
     * when it is anything else — an own entry is deleted, not dropped.
     */
    fun dropPlainSpelling(surface: String, languageCode: String): Boolean {
        val lang = languageCode.split("-").first()
        val casing = wordCasingRepository ?: return false
        val spellings = spellingsOf(surface, lang)
        if (spellings.size < 2 || spellings.none { it.surface == surface && it.uses == 0 }) return false
        if (userDictionaryRepository?.casedValues(lang)?.get(surface.lowercase())?.any { it.value == surface } == true) {
            return false
        }
        casing.drop(lang, surface)
        return true
    }

    /** Which own words with a capital are ordinary words too, by language; false = looked up and not. */
    private val ordinaryWords = ConcurrentHashMap<String, Map<String, Boolean>>()

    /**
     * Load what [userCasing] and the spellings read. Cheap when nothing changed; `dictionaries/<lang>.common`
     * (see `tools/common_words.sh`) is scanned only for own words not looked up before, and never kept.
     */
    suspend fun loadUserCasing(languageCode: String) {
        val lang = languageCode.split("-").first()
        val repository = userDictionaryRepository ?: return
        repository.matchesFor(lang)
        val own = repository.casedValues(lang).keys
        if (own.isEmpty()) return
        wordCasingRepository?.load(lang)
        val known = ordinaryWords[lang].orEmpty()
        val missing = own.filterTo(HashSet()) { it !in known }
        if (missing.isEmpty()) return
        val found = withContext(ioDispatcher) { ordinaryAmong(missing, lang) }
        ordinaryWords[lang] = known + missing.associateWith { it in found }
    }

    private fun ordinaryAmong(words: Set<String>, lang: String): Set<String> = try {
        context.assets.open("dictionaries/$lang.common").bufferedReader().useLines { lines ->
            lines.filter { it in words }.toHashSet()
        }
    } catch (_: Exception) {
        emptySet()
    }

    /** The generated cross-language pollution list `dictionaries/<lang>.removed` (lowercase, one per line). */
    private fun loadRemovedWords(languageCode: String): Set<String> = try {
        context.assets.open("dictionaries/$languageCode.removed").bufferedReader().useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() }.toHashSet()
        }
    } catch (_: Exception) {
        emptySet()
    }

    private fun getUrikDictionary(languageCode: String): UrikDictionary? =
        urikDictionaries[languageCode] ?: loadUrikDictionary(languageCode)?.also {
            urikDictionaries[languageCode] = it
        }

    fun getDictFrequency(word: String, languageCode: String? = null): Long {
        val lang = languageCode ?: currentLanguage
        return getUrikDictionary(lang)?.getFrequency(word.lowercase().trim()) ?: 0L
    }

    suspend fun getUserFrequency(word: String, languageCode: String? = null): Int {
        val lang = languageCode ?: currentLanguage
        val normalized = word.lowercase().trim()
        return try {
            wordFrequencyRepository.getFrequency(normalized, lang)
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Lookup order: learned words → cache → URIK dictionary (edit distance = 0).
     * Word is normalized (lowercase, trimmed) before checking.
     */
    suspend fun isWordInDictionary(word: String): Boolean = withContext(Dispatchers.Default) {
        try {
            if (!isValidInput(word)) {
                return@withContext false
            }

            if (!ensureInitialized()) {
                return@withContext false
            }

            val effectiveLanguages = suggestionLanguages()
            val locale = getLocaleForLanguage()
            val normalizedWord = word.lowercase(locale).trim()

            for (lang in effectiveLanguages) {
                if (isWordInDictionary(normalizedWord, lang)) {
                    return@withContext true
                }
            }

            return@withContext false
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "isWordInDictionary")
            )
            return@withContext false
        }
    }

    private suspend fun isWordInDictionary(normalizedWord: String, languageCode: String): Boolean {
        val isLearned = wordLearningEngine.isWordLearned(normalizedWord)
        if (isLearned) {
            dictionaryCache.put(buildCacheKey(normalizedWord, languageCode), true)
            return true
        }

        val cacheKey = buildCacheKey(normalizedWord, languageCode)
        dictionaryCache.getIfPresent(cacheKey)?.let { return it }

        val dict = getUrikDictionary(languageCode)
        if (dict != null && dict.lookup(normalizedWord)) {
            dictionaryCache.put(cacheKey, true)
            return true
        }

        val clitic = isCliticFormValid(normalizedWord, languageCode)
        dictionaryCache.put(cacheKey, clitic)
        return clitic
    }

    private suspend fun isCliticFormValid(normalizedWord: String, languageCode: String): Boolean {
        val apostropheIndex = normalizedWord.indexOf('\'')
        if (apostropheIndex <= 0 || apostropheIndex >= normalizedWord.length - 1) {
            return false
        }

        val prefix = normalizedWord.substring(0, apostropheIndex + 1)
        val suffix = normalizedWord.substring(apostropheIndex + 1)

        if (suffix.isBlank()) return false

        val dict = getUrikDictionary(languageCode)
        val prefixValid =
            wordLearningEngine.isWordLearned(prefix) ||
                dict != null &&
                dict.lookup(prefix)

        if (!prefixValid) return false

        val suffixValid =
            wordLearningEngine.isWordLearned(suffix) ||
                dict != null &&
                dict.lookup(suffix)

        if (suffixValid) {
            val cacheKey = buildCacheKey(normalizedWord, languageCode)
            dictionaryCache.put(cacheKey, true)
        }

        return suffixValid
    }

    fun getDominantContractionForm(normalizedWord: String, languageCode: String = currentLanguage): String? {
        val canonical = wordNormalizer.canonicalizeApostrophes(normalizedWord)
        if (canonical.contains('\'')) return null

        val dict = getUrikDictionary(languageCode) ?: return null
        val wordFreq = dict.getFrequency(canonical)
        if (wordFreq == 0L) return null

        for (i in 1 until canonical.length) {
            val candidate = canonical.substring(0, i) + "'" + canonical.substring(i)
            val contractionFreq = dict.getFrequency(candidate)
            if (contractionFreq > 0L && contractionFreq >= wordFreq * CONTRACTION_DOMINANCE_RATIO) {
                return candidate
            }
        }
        return null
    }

    suspend fun hasDominantContractionForm(normalizedWord: String, languageCode: String? = null): Boolean {
        val lang = languageCode ?: getCurrentLanguage()
        val canonical = wordNormalizer.canonicalizeApostrophes(normalizedWord)
        if (canonical.contains('\'')) return false

        val dict = getUrikDictionary(lang) ?: return false
        val dictFreq = dict.getFrequency(canonical)
        if (dictFreq == 0L) return false

        val userFreq = try {
            wordFrequencyRepository.getFrequency(canonical, lang)
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "hasDominantContractionForm")
            )
            0
        }

        val effectiveBaseFreq = dictFreq + userFreq * USER_FREQ_CONTRACTION_WEIGHT

        for (i in 1 until canonical.length) {
            val candidate = canonical.substring(0, i) + "'" + canonical.substring(i)
            val contractionFreq = dict.getFrequency(candidate)
            if (contractionFreq > 0L && contractionFreq >= effectiveBaseFreq * CONTRACTION_DOMINANCE_RATIO) {
                return true
            }
        }
        return false
    }

    /**
     * Whether [word] is a known word of exactly [languageCode] — learned words, the dictionary, a valid clitic
     * form, or a proper noun — regardless of which languages the keyboard is typing in: dictation can run in
     * the flipped language. The voice-marking judge's dictionary test (the user dictionary is checked by the
     * caller, which holds the repository).
     */
    suspend fun isKnownWord(word: String, languageCode: String): Boolean = withContext(Dispatchers.Default) {
        try {
            if (!isValidInput(word) || !ensureInitialized()) return@withContext false
            val lang = languageCode.substringBefore("-")
            val normalized = word.lowercase(Locale.forLanguageTag(lang)).trim()
            isWordInDictionary(normalized, lang) || properCasing(normalized, lang) != null
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "isKnownWord")
            )
            false
        }
    }

    /** Uses single batch query to WordLearningEngine for learned words. */
    suspend fun areWordsInDictionary(words: List<String>): Map<String, Boolean> = withContext(Dispatchers.Default) {
        if (words.isEmpty()) {
            return@withContext emptyMap()
        }

        if (!ensureInitialized()) {
            return@withContext words.associateWith { false }
        }

        val results = mutableMapOf<String, Boolean>()
        val effectiveLanguages = suggestionLanguages()
        val locale = getLocaleForLanguage()

        val wordsToProcess = mutableListOf<Pair<String, String>>()

        for (word in words) {
            if (!isValidInput(word)) {
                results[word] = false
                continue
            }

            val normalizedWord = word.lowercase(locale).trim()

            var foundInCache = false
            for (lang in effectiveLanguages) {
                val cacheKey = buildCacheKey(normalizedWord, lang)
                dictionaryCache.getIfPresent(cacheKey)?.let { cached ->
                    if (cached) {
                        results[word] = true
                        foundInCache = true
                    }
                }
                if (foundInCache) break
            }
            if (foundInCache) continue

            wordsToProcess.add(word to normalizedWord)
        }

        val learnedStatus =
            if (wordsToProcess.isNotEmpty()) {
                try {
                    val normalizedWords = wordsToProcess.map { it.second }
                    wordLearningEngine.areWordsLearned(normalizedWords)
                } catch (e: Exception) {
                    ErrorLogger.logException(
                        component = "SpellCheckManager",
                        severity = ErrorLogger.Severity.HIGH,
                        exception = e,
                        context = mapOf("operation" to "areWordsInDictionary_learnedCheck")
                    )
                    emptyMap()
                }
            } else {
                emptyMap()
            }

        for ((originalWord, normalizedWord) in wordsToProcess) {
            val isLearned = learnedStatus[normalizedWord] ?: false
            if (isLearned) {
                for (lang in effectiveLanguages) {
                    dictionaryCache.put(buildCacheKey(normalizedWord, lang), true)
                }
                results[originalWord] = true
                continue
            }

            var foundInDict = false
            for (lang in effectiveLanguages) {
                val dict = getUrikDictionary(lang)
                if (dict != null) {
                    val isInDictionary = dict.lookup(normalizedWord)
                    dictionaryCache.put(buildCacheKey(normalizedWord, lang), isInDictionary)
                    if (isInDictionary) {
                        foundInDict = true
                        break
                    }
                }
            }
            results[originalWord] = foundInDict
        }

        return@withContext results
    }

    /**
     * Dictionary words close to [word] in [languageCode] alone, best first — for a word that was HEARD, not
     * typed: no typing state, no prefix completions, no cluster reading, none of the active-language mix.
     * The alternatives of a transcribed memo's doubtful words come from here.
     */
    suspend fun closeWords(word: String, languageCode: String, max: Int): List<String> =
        withContext(Dispatchers.Default) {
            try {
                if (!isValidInput(word) || !ensureInitialized()) return@withContext emptyList()
                val lang = languageCode.substringBefore("-")
                queryUrikSuggestions(word.lowercase().trim(), lang, mutableSetOf())
                    .sortedByDescending { it.confidence }
                    .map { it.word }
                    .distinct()
                    .take(max)
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SpellCheckManager",
                    severity = ErrorLogger.Severity.LOW,
                    exception = e,
                    context = mapOf("operation" to "closeWords")
                )
                emptyList()
            }
        }

    /** Simpler API wrapping [getSpellingSuggestionsWithConfidence]. */
    suspend fun generateSuggestions(word: String, maxSuggestions: Int = 3): List<String> {
        return try {
            if (!ensureInitialized()) {
                return emptyList()
            }

            val suggestions = getSpellingSuggestionsWithConfidence(word)
            suggestions
                .sortedByDescending { it.confidence }
                .take(maxSuggestions)
                .map { it.word }
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "generateSuggestions")
            )
            emptyList()
        }
    }

    /**
     * Combines learned words + dictionary corrections + prefix completions, ranked by confidence.
     * Learned words boosted by frequency, corrections penalized by edit distance, completions by prefix match.
     * Cached (500 entries, LRU).
     */
    suspend fun getSpellingSuggestionsWithConfidence(word: String): List<SpellingSuggestion> =
        withContext(Dispatchers.Default) {
            try {
                if (!isValidInput(word)) {
                    return@withContext emptyList()
                }

                if (!ensureInitialized()) {
                    return@withContext emptyList()
                }

                val effectiveLanguages = suggestionLanguages()
                val locale = getLocaleForLanguage()
                val normalizedWord = word.lowercase(locale).trim()

                return@withContext getSpellingSuggestions(normalizedWord, effectiveLanguages)
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SpellCheckManager",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "getSpellingSuggestionsWithConfidence")
                )
                return@withContext emptyList()
            }
        }

    private suspend fun getSpellingSuggestions(
        normalizedWord: String,
        activeLanguages: List<String>
    ): List<SpellingSuggestion> {
        val cacheKey = buildCacheKey(normalizedWord, activeLanguages.sorted().joinToString(","))

        suggestionCache.getIfPresent(cacheKey)?.let { cached ->
            return cached
        }

        val allSuggestions = requestCombinedSuggestions(normalizedWord, activeLanguages)

        if (allSuggestions.isNotEmpty()) {
            suggestionCache.put(cacheKey, allSuggestions)
        }

        return allSuggestions
    }

    private suspend fun requestCombinedSuggestions(
        normalizedWord: String,
        activeLanguages: List<String>
    ): List<SpellingSuggestion> = coroutineScope {
        try {
            val effectiveLanguage = getCurrentLanguage()
            val allLanguageSuggestions =
                activeLanguages
                    .map { lang ->
                        async(Dispatchers.Default) {
                            querySingleLanguage(normalizedWord, lang)
                        }
                    }.awaitAll()
                    .flatten()

            val cap = if (clusterActive) CLUSTER_BAR_POOL else MAX_SUGGESTIONS
            mergeAndRankSuggestions(allLanguageSuggestions, cap, effectiveLanguage, normalizedWord)
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "requestCombinedSuggestions")
            )
            emptyList()
        }
    }

    private suspend fun querySingleLanguage(normalizedWord: String, languageCode: String): List<SpellingSuggestion> {
        try {
            val seenWords = mutableSetOf<String>()
            val allSuggestions = mutableListOf<SpellingSuggestion>()
            // The strongly preferred forms first: what the taps MEAN, outranking every count below them.
            allSuggestions += queryPreferredFormSuggestions(normalizedWord, languageCode, seenWords)
            // Then the user's own dictionary — it outranks everything else (see queryUserDictionarySuggestions).
            allSuggestions += queryUserDictionarySuggestions(normalizedWord, languageCode, seenWords)
            // Then your own TYPED words on cluster layouts, frequency-ranked (cluster-only; see the method).
            allSuggestions += queryLearnedHeavySuggestions(normalizedWord, languageCode, seenWords)
            // Then every OTHER word you have typed — the ones the dictionary already knew, which the learned
            // store deliberately never holds. Same ranking, same prefix reach; see the method.
            allSuggestions += queryTypedHistorySuggestions(normalizedWord, languageCode, seenWords)
            // Cluster prediction next so it owns the words it produces (highest, frequency-ranked).
            allSuggestions += queryClusterSuggestions(normalizedWord, languageCode, seenWords)
            allSuggestions += queryLearnedSuggestions(normalizedWord, languageCode, seenWords)
            allSuggestions += queryCompletionSuggestions(normalizedWord, languageCode, seenWords)
            allSuggestions += queryUrikSuggestions(normalizedWord, languageCode, seenWords)
            return allSuggestions.sortedByDescending { it.confidence }
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "querySingleLanguage")
            )
            return emptyList()
        }
    }

    private suspend fun queryLearnedSuggestions(
        normalizedWord: String,
        languageCode: String,
        seenWords: MutableSet<String>
    ): List<SpellingSuggestion> {
        try {
            val result = mutableListOf<SpellingSuggestion>()
            val learnedSuggestions =
                wordLearningEngine.getSimilarLearnedWordsWithFrequency(
                    normalizedWord,
                    languageCode,
                    maxResults = 5
                )
            learnedSuggestions
                .filter { (word, _) -> !isWordBlacklisted(word) }
                .forEachIndexed { index, (word, frequency) ->
                    val isContraction =
                        com.urik.keyboard.utils.TextMatchingUtils
                            .isContractionSuggestion(normalizedWord, word)
                    val confidence =
                        if (isContraction) {
                            CONTRACTION_GUARANTEED_CONFIDENCE
                        } else {
                            val frequencyBoost = calculateFrequencyBoost(frequency)
                            val spatialScore = if (languageCode == "ja") {
                                0.0
                            } else {
                                calculateFullWordSpatialScore(normalizedWord, word.lowercase())
                            }
                            val hasSpatialData = languageCode != "ja" && cachedKeyPositions.isNotEmpty()
                            val effectiveBase = if (hasSpatialData && spatialScore < SPATIAL_GATE_THRESHOLD) {
                                LEARNED_WORD_BASE_CONFIDENCE * (spatialScore / SPATIAL_GATE_THRESHOLD)
                            } else {
                                LEARNED_WORD_BASE_CONFIDENCE
                            }
                            val baseConfidence = effectiveBase - index * 0.02
                            (baseConfidence + spatialScore * LEARNED_SPATIAL_WEIGHT + frequencyBoost).coerceIn(
                                LEARNED_WORD_CONFIDENCE_MIN,
                                LEARNED_WORD_CONFIDENCE_MAX
                            )
                        }
                    result.add(
                        SpellingSuggestion(
                            word = learnedSurface(word),
                            confidence = confidence,
                            ranking = index,
                            source = "learned",
                            preserveCase = word.length > 1
                        )
                    )
                    seenWords.add(word.lowercase())
                }
            return result
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "querySingleLanguage_learnedWords")
            )
            return emptyList()
        }
    }

    private suspend fun queryCompletionSuggestions(
        normalizedWord: String,
        languageCode: String,
        seenWords: MutableSet<String>
    ): List<SpellingSuggestion> {
        if (normalizedWord.length < MIN_COMPLETION_LENGTH) return emptyList()
        try {
            val result = mutableListOf<SpellingSuggestion>()
            val completions = getCompletionsForPrefix(normalizedWord, languageCode)
            val inputFreq = getUrikDictionary(languageCode)?.getFrequency(normalizedWord) ?: 0L
            val filteredCompletions =
                completions
                    .filter { (word, freq) ->
                        if (seenWords.contains(word.lowercase()) || isWordBlacklisted(word)) return@filter false
                        if (inputFreq > 0 &&
                            freq > 0 &&
                            inputFreq > freq * SUGGESTION_MAX_FREQUENCY_GAP
                        ) {
                            return@filter false
                        }
                        true
                    }
                    .take(MAX_PREFIX_COMPLETIONS)
            val userFrequencies =
                try {
                    wordFrequencyRepository.getFrequencies(
                        filteredCompletions.map { it.first },
                        languageCode
                    )
                } catch (e: Exception) {
                    ErrorLogger.logException(
                        component = "SpellCheckManager",
                        severity = ErrorLogger.Severity.LOW,
                        exception = e,
                        context = mapOf("operation" to "querySingleLanguage_completionFrequencies")
                    )
                    emptyMap()
                }
            filteredCompletions
                .forEachIndexed { index, (word, frequency) ->
                    val isContraction =
                        com.urik.keyboard.utils.TextMatchingUtils
                            .isContractionSuggestion(normalizedWord, word)
                    val userFrequency = userFrequencies[word] ?: 0
                    val confidence =
                        if (isContraction) {
                            CONTRACTION_GUARANTEED_CONFIDENCE
                        } else {
                            val lengthRatio = normalizedWord.length.toDouble() / word.length.toDouble()
                            val frequencyScore = ln(frequency.toDouble() + 1.0) / ln(MAX_DICT_FREQUENCY)
                            var baseConfidence =
                                COMPLETION_LENGTH_WEIGHT * lengthRatio +
                                    COMPLETION_FREQUENCY_WEIGHT * frequencyScore
                            val spatialScore = if (languageCode == "ja") {
                                0.0
                            } else {
                                calculateFullWordSpatialScore(normalizedWord, word.lowercase())
                            }
                            baseConfidence += spatialScore * COMPLETION_SPATIAL_WEIGHT
                            if (userFrequency > 0) {
                                val userFreqBoost = calculateFrequencyBoost(userFrequency)
                                baseConfidence += userFreqBoost
                            }
                            baseConfidence.coerceIn(COMPLETION_CONFIDENCE_MIN, 0.99)
                        }
                    result.add(
                        SpellingSuggestion(
                            word = word,
                            confidence = confidence,
                            ranking = index,
                            source = "completion"
                        )
                    )
                    seenWords.add(word.lowercase())
                }
            return result
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "querySingleLanguage_completions")
            )
            return emptyList()
        }
    }

    // Active layout's cluster bands: base-folded centre char -> the band's base-folded char set. Empty =
    // not a cluster layout (cluster prediction off). Set by the service on each letters-layout build.
    @Volatile
    private var clusterBands: Map<Char, Set<Char>> = emptyMap()

    /** Word → its band-matching form; see [foldedMatchKey]. Written from the per-language query coroutines. */
    private val foldedKeys = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** True while a cluster layout is active — the bar then carries a larger pool ([CLUSTER_BAR_POOL]). */
    val clusterActive: Boolean get() = clusterBands.isNotEmpty()

    /** [bands] maps a cluster key's committed centre char to its full band string (e.g. 'w' -> "mwk"). */
    fun setClusterBands(bands: Map<Char, String>) {
        val folded = mutableMapOf<Char, Set<Char>>()
        for ((center, band) in bands) {
            val key = foldToBase(center) ?: continue
            val set = band.mapNotNull { foldToBase(it) }.toSet()
            if (set.size > 1) folded[key] = set // only ambiguous bands (a real cluster)
        }
        clusterBands = folded
    }

    private fun foldToBase(c: Char): Char? =
        wordNormalizer.stripDiacritics(c.toString()).lowercase().firstOrNull()

    /**
     * The cluster-matching form of a typed buffer: accent-folded, lower-cased, and with every apostrophe
     * variant canonicalised to `'` (the cs boards type U+2019 as their apostrophe, the en boards the
     * straight quote — both must reach [apostropheSplit] as the same character).
     */
    private fun foldClusterBuffer(word: String): String =
        wordNormalizer.canonicalizeApostrophes(wordNormalizer.stripDiacritics(word).lowercase())

    /**
     * A cluster buffer split around a typed apostrophe: the taps BEFORE it (to be resolved as a word), the
     * [suffix] the taps after it spell, its confidence [weight], and whether that suffix is the OPEN-class
     * possessive — the only ending that may be hung on an arbitrary word (see [apostropheSplit]).
     */
    private data class ApostropheSplit(
        val head: String,
        val suffix: String,
        val possessive: Boolean,
        val weight: Double
    )

    /**
     * Split an accent-folded cluster buffer around a typed apostrophe, or null when there is nothing to
     * split — no apostrophe, one in first position (no head to resolve), more than one (the whole-buffer
     * walk owns those), or a tail longer than an ending.
     *
     * "notes'" and "notes's" are in no dictionary — the possessive is an open class — so the constrained
     * DAWG walk over the WHOLE buffer goes empty the moment the apostrophe joins the buffer, and the bar
     * fell back to a Levenshtein guess at the centre-letter garbage ("titeh'" → "titch", then "titch'h").
     * Resolving the head alone and re-attaching the apostrophe keeps the word the taps had already resolved
     * to. Only the possessive rides along freely; any other tail is the literal centre letters, weighted
     * down and offered only for a head the dictionary already knows an apostrophe form of, because the
     * closed endings ('ll 've 't …) belong to the walk — synthesizing them put "In'll" ahead of "It'll".
     */
    private fun apostropheSplit(folded: String, languageCode: String): ApostropheSplit? {
        val index = folded.indexOf('\'')
        if (index <= 0 || folded.indexOf('\'', index + 1) >= 0) return null
        val head = folded.substring(0, index)
        val tail = folded.substring(index + 1)
        if (tail.length > MAX_ENDING_TAPS) return null
        if (tail.isEmpty()) return ApostropheSplit(head, "", possessive = true, weight = 1.0)
        val bands = clusterBands
        val tailSets = tail.map { ch -> bands[ch] ?: setOf(ch) }
        if (languageCode == "en" && Contractions.possessiveFollowsBands(tailSets)) {
            return ApostropheSplit(head, "s", possessive = true, weight = 1.0)
        }
        return ApostropheSplit(head, tail, possessive = false, weight = LITERAL_TAIL_WEIGHT)
    }

    /** The apostrophe form [base] carries for [split] — "notes" → "notes's". */
    private fun apostropheForm(base: String, split: ApostropheSplit): String = "$base'${split.suffix}"

    /**
     * True when [word] contains at least one letter with an ambiguous cluster band — i.e. it was
     * typed on multi-letter cluster keys, so the raw buffer is centre-letter garbage rather than
     * the word itself. A word typed on FLAT keys (even on a layout in cluster mode) returns false.
     */
    fun hasClusterAmbiguity(word: String): Boolean =
        clusterBands.isNotEmpty() && word.any { ch -> foldToBase(ch)?.let { clusterBands[it] } != null }

    /**
     * Cluster prediction: reconstruct the per-tap allowed-sets from the typed centres (each char → its
     * cluster band, accent-folded) and enumerate dictionary words consistent with all positions, ranked by
     * frequency. The literal (the centres themselves) is just one such candidate, so the top by frequency
     * is the prediction and the literal competes for 2nd. Empty when the layout has no clusters or nothing
     * the user typed is ambiguous.
     */
    /**
     * Expanded cluster candidates for the on-demand "more candidates" pane — the same constrained DAWG walk
     * as [queryClusterSuggestions] but with a large cap, returning just the words (frequency-ranked). Run
     * only when the pane opens, so the per-keystroke path stays cheap.
     */
    fun clusterCandidatesFor(word: String, languageCode: String, maxResults: Int): List<String> {
        val bands = clusterBands
        if (bands.isEmpty() || word.isEmpty()) return emptyList()
        val folded = wordNormalizer.stripDiacritics(word).lowercase()
        val allowedSets = folded.map { ch -> bands[ch] ?: setOf(ch) }
        if (allowedSets.none { it.size > 1 }) return emptyList()
        val dict = getUrikDictionary(languageCode) ?: return emptyList()
        return dict.clusterCandidates(allowedSets, maxResults)
            .mapNotNull { (w, _) -> if (isWordBlacklisted(w)) null else w }
    }

    /**
     * The user's own dictionary (explicitly added words + shortcuts), surfaced HEAVILY and ahead of the
     * bundled dictionary, on every layout including cluster. Each entry's diacritic-folded key is matched
     * against the typed buffer — by prefix on a normal layout, and band-by-band (the same accent-folded
     * cluster bands the DAWG walk uses) on a cluster layout, so a phrase reappears from just its opening taps.
     * Ranking follows 白い熊's rule: an entry typed/added once sits near the top; used twice or more it
     * outranks even an exact dictionary match (the #1 candidate); ties break by frequency. Japanese
     * reading→surface entries are offered by the converter path, so they are skipped here.
     */
    private suspend fun queryUserDictionarySuggestions(
        normalizedWord: String,
        languageCode: String,
        seenWords: MutableSet<String>
    ): List<SpellingSuggestion> {
        val repo = userDictionaryRepository ?: return emptyList()
        if (normalizedWord.isEmpty()) return emptyList()
        return try {
            val entries = repo.matchesFor(languageCode)
            val starters = com.urik.keyboard.data.AbbreviationDefaults.forLanguage(languageCode)
            if (entries.isEmpty() && starters.isEmpty()) return emptyList()
            val bufFolded = foldClusterBuffer(normalizedWord)
            if (bufFolded.isEmpty()) return emptyList()
            val bands = clusterBands
            // A typed apostrophe matches your entry against the taps BEFORE it and re-attaches the
            // possessive, so "Marek" + "'s" still reaches the bar — that form is in no dictionary, yours
            // included. Only the possessive: "Marek'll" is not a word, and the closed endings belong to the
            // dictionary walk (see apostropheSplit).
            val split = if (bands.isEmpty()) null else apostropheSplit(bufFolded, languageCode)?.takeIf {
                it.possessive
            }
            // Punctuation inside a word costs no tap: the entry keys come folded, so the buffer is folded too.
            val matchBuffer = split?.head
                ?: com.urik.keyboard.data.UserDictionaryRepository.foldPunctuation(bufFolded)
            val result = mutableListOf<SpellingSuggestion>()
            entries
                .asSequence()
                .filter { it.kind != com.urik.keyboard.data.database.UserDictionaryKind.JAPANESE }
                .filter {
                    matchesTypedBuffer(it.foldedKey, matchBuffer, bands, exactLength = split != null || it.typedInFull)
                }
                .sortedByDescending { it.frequency }
                .forEach { entry ->
                    val surface = if (split == null) entry.value else apostropheForm(entry.value, split)
                    val dedupeKey = surface.lowercase()
                    if (dedupeKey in seenWords || isWordBlacklisted(entry.value)) return@forEach
                    seenWords.add(dedupeKey)
                    result.add(
                        SpellingSuggestion(
                            word = surface,
                            confidence = userDictionaryConfidence(entry.frequency),
                            ranking = 0,
                            source = "userdict",
                            preserveCase = true
                        )
                    )
                }
            // The starter abbreviations ("i.e." off "ie"): offered once their letters are typed in full, at a
            // modest rank — until the first use moves one into the dictionary (see recordUserDictionaryUse).
            if (split == null) {
                for (abbreviation in starters) {
                    val key = com.urik.keyboard.data.UserDictionaryRepository.foldPunctuation(
                        wordNormalizer.stripDiacritics(abbreviation).lowercase()
                    )
                    if (!matchesTypedBuffer(key, matchBuffer, bands, exactLength = true)) continue
                    val dedupeKey = abbreviation.lowercase()
                    if (dedupeKey in seenWords || isWordBlacklisted(abbreviation)) continue
                    seenWords.add(dedupeKey)
                    result.add(
                        SpellingSuggestion(
                            word = abbreviation,
                            confidence = STARTER_ABBREVIATION_CONFIDENCE,
                            ranking = 0,
                            source = "abbreviation",
                            preserveCase = true
                        )
                    )
                }
            }
            result
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "queryUserDictionarySuggestions")
            )
            emptyList()
        }
    }

    /**
     * Does a user-dictionary entry (accent-folded [foldedKey]) match what the user has typed so far
     * ([bufFolded], also accent-folded)? On a normal layout this is a plain prefix test. On a cluster layout
     * each typed centre stands for its whole [bands] set, so the entry char at each position must fall in the
     * tapped key's band — a predictive, band-constrained prefix. [exactLength] closes that prefix off: an
     * apostrophe form is built on the taps before the apostrophe, so only an entry that ENDS there can carry
     * the clitic ("Marek" + "'s", never "Markéta" + "'s" off the same three taps).
     */
    private fun matchesTypedBuffer(
        foldedKey: String,
        bufFolded: String,
        bands: Map<Char, Set<Char>>,
        exactLength: Boolean = false
    ): Boolean {
        if (foldedKey.length < bufFolded.length) return false
        if (exactLength && foldedKey.length != bufFolded.length) return false
        if (bands.isEmpty()) return foldedKey.startsWith(bufFolded)
        for (i in bufFolded.indices) {
            val allowed = bands[bufFolded[i]] ?: setOf(bufFolded[i])
            if (foldedKey[i] !in allowed) return false
        }
        return true
    }

    /**
     * True when [word] is exactly what the taps of [buffer] spell on the active cluster board — every letter
     * in the band of its tap, and no letter more. A correction the spell checker reached by edit distance
     * ("what" off the taps of "kept") is NOT: [ContextPeerRanker] asks this before it lets the word before
     * decide between two words, so that only genuine same-tap rivals are ever re-ordered.
     */
    fun spellsTaps(word: String, buffer: String): Boolean {
        val bands = clusterBands
        if (bands.isEmpty()) return false
        return matchesTypedBuffer(foldedMatchKey(word), foldClusterBuffer(buffer), bands, exactLength = true)
    }

    /**
     * The taps that spell [word] on the active cluster board, as a buffer (each tap its key's centre letter,
     * the apostrophe costing none) — for a word that stands in the text and whose taps are long gone. Null
     * where no key of the word is ambiguous: a flat board, or a word of another alphabet.
     */
    fun tapsFor(word: String): String? {
        val bands = clusterBands
        if (bands.isEmpty()) return null
        val folded = foldClusterBuffer(word).filter { it != '\'' }
        if (folded.isEmpty()) return null
        val taps = StringBuilder(folded.length)
        for (c in folded) {
            if (!c.isLetter()) return null
            taps.append(if (c in bands) c else bands.entries.firstOrNull { c in it.value }?.key ?: c)
        }
        return taps.toString().takeIf { t -> t.any { it in bands } }
    }

    /**
     * The words that the taps of [word] spell just as well — what may have been meant instead — likeliest
     * first: the other form of a contraction ("it's" / "its"), then the words typed most, then the commonest.
     * A word far rarer than the best of them ([RIVAL_RARITY]) is left out unless it is typed.
     */
    suspend fun tapRivals(word: String, languageCode: String, limit: Int): List<String> {
        val taps = tapsFor(word) ?: return emptyList()
        val bands = clusterBands
        val sets = taps.map { bands[it] ?: setOf(it) }
        val own = wordNormalizer.canonicalizeApostrophes(word).lowercase()
        val dictionary = getUrikDictionary(languageCode)?.clusterCandidates(sets, RIVAL_POOL).orEmpty()
        val best = dictionary.maxOfOrNull { it.second } ?: 0L
        val frequencies = LinkedHashMap<String, Long>()
        dictionary.forEach { (w, f) -> frequencies.merge(w.lowercase(), f, ::maxOf) }
        val contractions = if (languageCode == "en") {
            Contractions.candidatesForBands(sets).associate { (form, _) -> form.lowercase() to form }
        } else {
            emptyMap()
        }
        val typed = wordFrequencyRepository
            .topWords(languageCode, TYPED_HISTORY_SCAN)
            .filter { (w, count) -> count >= 2 && w.all { it.isLetter() } && spellsTaps(w, taps) }
            .toMap()
        val bareOwn = own.replace("'", "")
        return (contractions.keys + frequencies.keys + typed.keys)
            .distinct()
            .filter { it != own && !isWordBlacklisted(it) }
            .filter { it in contractions || it in typed || it == bareOwn || (frequencies[it] ?: 0L) * RIVAL_RARITY >= best }
            .sortedWith(
                compareByDescending<String> { it.replace("'", "") == bareOwn }
                    .thenByDescending { typed[it] ?: 0 }
                    .thenByDescending { frequencies[it] ?: 0L }
            )
            .take(limit)
            .map { contractions[it] ?: it }
    }

    /**
     * A stored single-letter learned surface is a sentence-start auto-cap artifact ("A" for Czech "a"),
     * never deliberate casing — fold it so it can't shadow the lowercase dictionary word and doesn't
     * display capitalized mid-sentence (sentence-start recasing still capitalizes it there).
     */
    private fun learnedSurface(word: String): String =
        if (word.length == 1) word.lowercase(getLocaleForLanguage()) else word

    /**
     * Confidence for a user-dictionary candidate per 白い熊's ranking rule (2026-10-20): a word YOU have
     * typed or added leads, from the FIRST time — the ladder has one rung above
     * [EXACT_MATCH_CONFIDENCE], not a probationary one below it, because a mistaken entry costs a single
     * long-press (which forgets it rather than blocking the word; see [removeSuggestion]) while a word you
     * really use cost a whole row of taps every time it sat second. Higher use ranks higher within the band.
     */
    private fun userDictionaryConfidence(frequency: Int): Double =
        (USER_DICT_TOP_BASE_CONFIDENCE + minOf(frequency, USER_DICT_FREQ_CAP) * USER_DICT_FREQ_STEP)
            .coerceAtMost(1.0)

    /**
     * The user dictionary's Japanese reading→surface entries whose reading the current buffer is typing
     * toward (the typed kana is a prefix of the stored reading), highest-frequency first. The Japanese
     * candidate path surfaces these as the TOP conversions — leading the row from the very first kana, so a
     * registered word like しろいくま→白い熊 is offered as #1 the moment you type し. (Deliberately eager: the
     * user's own registrations win over the bundled conversions.) The unified replacement for the old
     * per-converter registration overlay.
     */
    suspend fun japaneseUserCandidates(reading: String): List<String> {
        val repo = userDictionaryRepository ?: return emptyList()
        if (reading.isEmpty()) return emptyList()
        return try {
            repo.matchesFor("ja")
                .asSequence()
                .filter {
                    it.kind == com.urik.keyboard.data.database.UserDictionaryKind.JAPANESE &&
                        it.matchKey.startsWith(reading)
                }
                .sortedByDescending { it.frequency }
                .map { it.value }
                .filter { !isWordBlacklisted(it) }
                .distinct()
                .toList()
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "japaneseUserCandidates")
            )
            emptyList()
        }
    }

    /** Promote a just-committed word in the user dictionary of [languageTag] (its use count climbs). */
    fun recordUserDictionaryUse(languageTag: String, word: String) {
        val repo = userDictionaryRepository ?: return
        val starter = word.trim()
        if (com.urik.keyboard.data.AbbreviationDefaults.contains(languageTag, starter) &&
            repo.cachedMatchesFor(languageTag).none { it.value == starter }
        ) {
            // A starter abbreviation used for the first time becomes an entry of 白い熊's own.
            adoptScope.launch {
                repo.add(languageTag, com.urik.keyboard.data.database.UserDictionaryKind.WORD, starter, starter, 1)
                suggestionCache.invalidateAll()
            }
            return
        }
        repo.recordUse(languageTag, word)
    }

    private val adoptScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default
    )

    /**
     * 白い熊 corrected [typed] to [corrected] in the word-edit overlay: from now on the same taps offer the
     * correction (白い熊, 2026-12-10: "ie" → "i.e."). Stored as an ordinary shortcut of [languageTag], to be
     * seen, edited and deleted on the User dictionary page. False when nothing was stored.
     */
    suspend fun learnCorrection(languageTag: String, typed: String, corrected: String): Boolean {
        val repo = userDictionaryRepository ?: return false
        val key = typed.trim()
        val value = corrected.trim()
        if (key.isEmpty() || value.isEmpty() || key == value) return false
        if (key.any { it.isWhitespace() } || key.length > MAX_CORRECTION_LENGTH || value.length > MAX_CORRECTION_LENGTH) {
            return false
        }
        val added = repo.add(languageTag, com.urik.keyboard.data.database.UserDictionaryKind.SHORTCUT, key, value)
        if (added) suggestionCache.invalidateAll()
        return added
    }

    /** Take [word] out of the user dictionary of [languageTag]. True when an entry went. */
    suspend fun forgetUserDictionaryValue(languageTag: String, word: String): Boolean {
        val removed = (userDictionaryRepository?.deleteByValue(languageTag, word.trim()) ?: 0) > 0
        if (removed) suggestionCache.invalidateAll()
        return removed
    }

    /**
     * Your own typed words (the learned-words store) surfaced on CLUSTER layouts and ranked by how often you
     * have typed them: once → near the top, twice or more → the #1 candidate (a hair below a deliberate user-
     * dictionary entry, so a deliberate add still wins a tie). Matched band-by-band, accent-folded — exactly
     * the match the centre-letter buffer denies the similarity lookup, which is why a repeated phrase like
     * "Teď" never used to reappear here. Cluster-only: a normal layout already surfaces learned words via
     * [queryLearnedSuggestions], and elevating them to #1 there would over-trigger auto-replacement.
     */
    private suspend fun queryLearnedHeavySuggestions(
        normalizedWord: String,
        languageCode: String,
        seenWords: MutableSet<String>
    ): List<SpellingSuggestion> {
        val bands = clusterBands
        if (bands.isEmpty() || normalizedWord.isEmpty()) return emptyList()
        return try {
            val learned = wordLearningEngine.getLearnedWordsForLanguage(languageCode)
            if (learned.isEmpty()) return emptyList()
            val bufFolded = foldClusterBuffer(normalizedWord)
            if (bufFolded.isEmpty()) return emptyList()
            // As in the user dictionary: a typed apostrophe matches the taps before it and re-attaches the
            // possessive, so a word only YOU have taught the keyboard still carries one.
            val split = apostropheSplit(bufFolded, languageCode)?.takeIf { it.possessive }
            val matchBuffer = split?.head ?: bufFolded
            val result = mutableListOf<SpellingSuggestion>()
            val matched = learned.filter { (word, _) ->
                matchesTypedBuffer(foldedMatchKey(word), matchBuffer, bands, exactLength = split != null)
            }
            if (matched.isEmpty()) return emptyList()
            // ONE number ranks every candidate of yours, whatever store holds it: how often you have typed
            // the word ([WordFrequencyRepository]). The learned store's own count is only the fallback — for
            // a word whose history row has been pruned, or that was learned by a path recording no usage.
            val history = historyCounts(matched.map { it.first }, languageCode)
            matched
                .asSequence()
                .map { (word, learnedFrequency) ->
                    word to (history[word]?.takeIf { it > 0 } ?: learnedFrequency)
                }
                .sortedByDescending { it.second }
                .take(LEARNED_HEAVY_MAX_RESULTS)
                .forEach { (word, frequency) ->
                    val base = learnedSurface(word)
                    val surface = if (split == null) base else apostropheForm(base, split)
                    val dedupeKey = surface.lowercase()
                    if (dedupeKey in seenWords || isWordBlacklisted(word)) return@forEach
                    seenWords.add(dedupeKey)
                    result.add(
                        SpellingSuggestion(
                            word = surface,
                            confidence = learnedHeavyConfidence(frequency),
                            ranking = 0,
                            source = "learned",
                            preserveCase = word.length > 1
                        )
                    )
                }
            result
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "queryLearnedHeavySuggestions")
            )
            emptyList()
        }
    }

    /**
     * Heavy ranking for a word you have typed, from the first time; mirrors [userDictionaryConfidence] a hair
     * lower so a deliberate user-dictionary entry still wins a tie. [frequency] is the number this keyboard
     * ranks every candidate of yours by: how often you have typed the word.
     */
    private fun learnedHeavyConfidence(frequency: Int): Double =
        (LEARNED_HEAVY_TOP_BASE_CONFIDENCE + minOf(frequency, USER_DICT_FREQ_CAP) * USER_DICT_FREQ_STEP)
            .coerceAtMost(1.0)

    /**
     * Every word you have typed, offered from the first taps and ranked by how often you have typed it —
     * whether the keyboard had to LEARN it or the bundled dictionary already knew it (白い熊, 2026-10-20: a
     * word you type is a word you type; which store holds it is not something a typist should be able to
     * feel). This is the half [queryLearnedHeavySuggestions] cannot reach: a dictionary word is deliberately
     * never written to the learned store ([SuggestionPipeline.learnWordAndInvalidateCache] returns at its
     * in-dictionary check), so until now your usage of it existed only as a counter that nothing predictive
     * read — "recommend", typed a hundred times, could not be offered until the taps numbered exactly nine,
     * because the only path that knew it was the DAWG walk and that walk emits words of the tapped length
     * alone.
     *
     * Matched band-by-band and accent-folded through the same [matchesTypedBuffer] the learned path uses, so
     * the reach is identical. Cluster-only, as the learned-heavy path is: on a flat board the typed word
     * already leads the bar and elevating history to #1 there would over-trigger auto-replacement. The
     * stored surface is lower-cased (that is how [WordFrequencyRepository] keys it), so it is offered with
     * recasing left ON — the sentence-start capital and the proper-casing list dress it, and a deliberate
     * casing you taught the keyboard ("FLOSS", "iPhone") was already claimed by the learned path above,
     * which runs first and owns the surface.
     */
    private suspend fun queryTypedHistorySuggestions(
        normalizedWord: String,
        languageCode: String,
        seenWords: MutableSet<String>
    ): List<SpellingSuggestion> {
        val bands = clusterBands
        if (bands.isEmpty() || normalizedWord.isEmpty()) return emptyList()
        return try {
            val bufFolded = foldClusterBuffer(normalizedWord)
            if (bufFolded.isEmpty()) return emptyList()
            val history = wordFrequencyRepository.topWords(languageCode, TYPED_HISTORY_SCAN)
            if (history.isEmpty()) return emptyList()
            // As in the user dictionary and the learned store: a typed apostrophe matches the taps before it
            // and re-attaches the possessive.
            val split = apostropheSplit(bufFolded, languageCode)?.takeIf { it.possessive }
            val matchBuffer = split?.head ?: bufFolded
            val result = mutableListOf<SpellingSuggestion>()
            // Every filter sits BEFORE the cap, so words already claimed above (a learned surface owns its
            // own casing) or blocked cannot eat the slots. The sequence stays lazy, element by element, so
            // each dedupe test sees what the words before it have just claimed; and
            // [WordFrequencyRepository.topWords] arrives in count order, so the first matches to survive are
            // the ones you type most.
            history
                .asSequence()
                .filter { (word, _) ->
                    matchesTypedBuffer(foldedMatchKey(word), matchBuffer, bands, exactLength = split != null)
                }
                .filter { (word, _) -> !isWordBlacklisted(word) }
                .map { (word, count) ->
                    (if (split == null) word else apostropheForm(word, split)) to count
                }
                .filter { (surface, _) -> surface.lowercase() !in seenWords }
                .take(TYPED_HISTORY_MAX_RESULTS)
                .forEach { (surface, count) ->
                    seenWords.add(surface.lowercase())
                    result.add(
                        SpellingSuggestion(
                            word = surface,
                            confidence = learnedHeavyConfidence(count),
                            ranking = 0,
                            source = "history"
                        )
                    )
                }
            result
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "queryTypedHistorySuggestions")
            )
            emptyList()
        }
    }

    /**
     * The accent-folded, lower-cased form a word is band-matched by. [WordNormalizer.stripDiacritics] runs a
     * full NFD pass and builds a new string, and the history scan asks for up to [TYPED_HISTORY_SCAN] words
     * on every keystroke — so the answer is remembered. The fold depends on nothing but the word (locale-
     * independent lower-casing), so one memo serves every language; it is cleared wholesale if it ever grows
     * past what a few languages' histories need.
     */
    private fun foldedMatchKey(word: String): String =
        foldedKeys[word] ?: run {
            if (foldedKeys.size > FOLD_MEMO_MAX) foldedKeys.clear()
            val folded = wordNormalizer.stripDiacritics(word).lowercase()
            foldedKeys[word] = folded
            folded
        }

    /** How often you have typed each of [words] in [languageCode] — the one number candidates rank by. */
    private suspend fun historyCounts(words: List<String>, languageCode: String): Map<String, Int> = try {
        wordFrequencyRepository.getFrequencies(words.distinct(), languageCode)
    } catch (e: Exception) {
        ErrorLogger.logException(
            component = "SpellCheckManager",
            severity = ErrorLogger.Severity.LOW,
            exception = e,
            context = mapOf("operation" to "historyCounts")
        )
        emptyMap()
    }

    /**
     * The forms 白い熊 means whatever else the bar has to offer (2026-10-20), ahead of every ladder below:
     * two taps on the `(io` and `mwk` keys ARE "I'm", three on `(io` `btn` `sh)` ARE "it's".
     *
     * A curated contraction ([Contractions]) cannot come out of the dictionary walk — the apostrophe is on
     * no band, so the walk's answers for those taps are the bare words ("im", "ith") and whatever else the
     * bands allow. It used to be surfaced inside [queryClusterSuggestions] just above the dictionary
     * candidates, which was enough until the typed-history ladder arrived: a dictionary word 白い熊 has
     * typed scores from [learnedHeavyConfidence], far above anything ranked on dictionary frequency, so
     * "implement" (two taps in) and "other" (three) buried "I'm" and "it's". Hence a rung of its own, above
     * the user dictionary: these are not predictions to be outvoted by a count, they are what the taps mean.
     *
     * Running FIRST is also what fixes the order with a typed apostrophe: claiming the surface here keeps
     * the history ladder from offering the same form again on the standing of a wrong head, which is how
     * "in's" came to lead the "it's" the walk had really found.
     *
     * Cluster boards only, as everything band-matched is: on a flat board the buffer is the word itself and
     * [Contractions.injectForWord] offers the contraction on that literal spelling.
     */
    private fun queryPreferredFormSuggestions(
        normalizedWord: String,
        languageCode: String,
        seenWords: MutableSet<String>
    ): List<SpellingSuggestion> {
        if (languageCode != "en") return emptyList()
        val bands = clusterBands
        if (bands.isEmpty() || normalizedWord.isEmpty()) return emptyList()
        val folded = foldClusterBuffer(normalizedWord)
        if (folded.isEmpty()) return emptyList()
        val allowedSets = folded.map { ch -> bands[ch] ?: setOf(ch) }
        if (allowedSets.none { it.size > 1 }) return emptyList()
        return Contractions.candidatesForBands(allowedSets).mapNotNull { (value, preserveCase) ->
            val key = value.lowercase()
            if (key in seenWords || isWordBlacklisted(value)) return@mapNotNull null
            seenWords.add(key)
            SpellingSuggestion(
                word = value,
                confidence = CONTRACTION_PREFERRED_CONFIDENCE,
                ranking = 0,
                source = "contraction",
                preserveCase = preserveCase
            )
        }
    }

    private suspend fun queryClusterSuggestions(
        normalizedWord: String,
        languageCode: String,
        seenWords: MutableSet<String>
    ): List<SpellingSuggestion> {
        val bands = clusterBands
        if (bands.isEmpty() || normalizedWord.isEmpty()) return emptyList()
        val folded = foldClusterBuffer(normalizedWord)
        val allowedSets = folded.map { ch -> bands[ch] ?: setOf(ch) }
        if (allowedSets.none { it.size > 1 }) return emptyList()
        val dict = getUrikDictionary(languageCode) ?: return emptyList()

        // The curated contractions that used to be surfaced here now lead the whole bar from
        // [queryPreferredFormSuggestions], which runs before every frequency ladder.
        val pooled = dict.clusterCandidates(allowedSets, CLUSTER_BAR_POOL)
        // The centre-letter word itself must never be pool-truncated: the letters actually TAPPED
        // form a real word more often than its corpus rank suggests ("hit" on en, Czech "dít" via
        // the folded centres d-i-t, rare "luft") — yet the frequency-capped pool fills with
        // higher-ranked band combinations and completions. A singleton re-query (no bands) pulls
        // the exact centre word and its immediate completions past the cut; ranking stays natural.
        val centerMatches = dict.clusterCandidates(folded.map { setOf(it) }, CENTER_WORD_POOL)
            .filterNot { c -> pooled.any { it.first == c.first } }
        val attested = (pooled + centerMatches).map { (word, freq) -> ClusterCandidate(word, word, freq, 1.0) }
        // A typed apostrophe (possessive "notes'", "notes's") matches no dictionary word, so the walk above
        // returns nothing for it: resolve the taps BEFORE the apostrophe instead and re-attach it.
        val synthesized = clusterApostropheCandidates(folded, languageCode, dict, attested)
        // Your own usage dominates dictionary frequency on a cluster layout: a word you have committed climbs
        // (used once → near the top, twice or more → the #1 candidate band), so a phrase you type constantly
        // like Czech "Teď" leads the row. Without this the cluster bar ranked purely by bundled-dictionary
        // frequency and ignored how often YOU type a word. Frequencies are keyed by the layout language (the
        // same tag recordWordUsage now writes under), so they actually match. An apostrophe form is ranked by
        // its HEAD word, so "notes'" inherits everything "notes" had earned and the bar order never jumps.
        val userFreqs = historyCounts((attested + synthesized).map { it.rankWord }, languageCode)
        fun score(candidate: ClusterCandidate): Double {
            val freqScore = ln(candidate.frequency.toDouble() + 1.0) / ln(MAX_DICT_FREQUENCY)
            val base = (0.55 + 0.44 * freqScore).coerceIn(0.0, 0.99)
            val userFreq = userFreqs[candidate.rankWord] ?: 0
            return (if (userFreq > 0) maxOf(base, learnedHeavyConfidence(userFreq)) else base) * candidate.weight
        }
        fun emit(candidate: ClusterCandidate, confidence: Double): SpellingSuggestion? {
            val key = candidate.word.lowercase()
            if (key in seenWords || isWordBlacklisted(candidate.word)) return null
            seenWords.add(key)
            return SpellingSuggestion(candidate.word, confidence, 0, "cluster")
        }
        val attestedSuggestions = attested.mapNotNull { emit(it, score(it)) }
        // A synthesized form is a guess; a dictionary one is evidence. Rank every guess UNDER the weakest
        // attested form of the same buffer, or the huge frequency of a wrong head wins: "in" is a common
        // word and "it'll" a rare one, so "In'll" led the bar over the "It'll" the walk had actually found.
        val floor = attestedSuggestions.minOfOrNull { it.confidence }
        val synthesizedSuggestions = synthesized.mapNotNull { candidate ->
            val confidence = score(candidate)
            emit(candidate, if (floor == null) confidence else minOf(confidence, floor - SYNTHESIZED_GAP))
        }
        return attestedSuggestions + synthesizedSuggestions
    }

    /**
     * A cluster-walk candidate: the surface [word], the [rankWord] whose standing it inherits (the head word
     * for an apostrophe form), the dictionary [frequency] of that rank word, and a confidence [weight] below
     * 1.0 for a tail offered as its literal centre letters rather than as the possessive.
     */
    private data class ClusterCandidate(
        val word: String,
        val rankWord: String,
        val frequency: Long,
        val weight: Double
    )

    /**
     * Cluster candidates for a buffer carrying a typed apostrophe: every word the taps before it resolve to,
     * re-joined with the apostrophe and what followed it (see [apostropheSplit]). Forms the whole-buffer walk
     * already produced — real dictionary contractions like "don't" and "o'clock", which keep their own
     * frequency — are dropped here so they are never ranked twice.
     *
     * The possessive hangs on any head. A literal tail hangs only on a head the dictionary already knows an
     * apostrophe form of ("it'" → it'll/it's, so "it'd" is offered; "in'" → nothing, so "in'll" never is).
     */
    private fun clusterApostropheCandidates(
        folded: String,
        languageCode: String,
        dict: UrikDictionary,
        alreadyFound: List<ClusterCandidate>
    ): List<ClusterCandidate> {
        val split = apostropheSplit(folded, languageCode) ?: return emptyList()
        val bands = clusterBands
        val headSets = split.head.map { ch -> bands[ch] ?: setOf(ch) }
        val heads = dict.clusterCandidates(headSets, CLUSTER_BAR_POOL)
        val headCenters = dict.clusterCandidates(split.head.map { setOf(it) }, CENTER_WORD_POOL)
            .filterNot { c -> heads.any { it.first == c.first } }
        return (heads + headCenters)
            .filter { (word, _) -> split.possessive || dict.getWordsWithPrefix("$word'", 1).isNotEmpty() }
            .map { (word, freq) -> ClusterCandidate(apostropheForm(word, split), word, freq, split.weight) }
            .filterNot { c -> alreadyFound.any { it.word.equals(c.word, ignoreCase = true) } }
    }

    private suspend fun queryUrikSuggestions(
        normalizedWord: String,
        languageCode: String,
        seenWords: MutableSet<String>
    ): List<SpellingSuggestion> {
        val dict = getUrikDictionary(languageCode) ?: return emptyList()
        val adjacentKeyMap = cachedAdjacentKeyMap
        val inputAccentStripped = wordNormalizer.stripDiacritics(normalizedWord)

        val rawCandidates = dict.getCandidates(normalizedWord, MAX_EDIT_DISTANCE).toMutableList()

        if (adjacentKeyMap.isNotEmpty() &&
            languageCode != "ja" &&
            normalizedWord.length >= FAT_FINGER_MIN_WORD_LENGTH
        ) {
            val variants = fatFingerExpander.generateVariants(normalizedWord, adjacentKeyMap)
            for (variant in variants) {
                rawCandidates.addAll(dict.getCandidates(variant, MAX_EDIT_DISTANCE - 1))
            }
        }

        val auto = LevenshteinAutomaton(normalizedWord, MAX_EDIT_DISTANCE)
        val deduped = rawCandidates
            .groupBy { it.first.lowercase() }
            .mapNotNull { (_, dupes) ->
                val rep = dupes.minBy { it.second }
                val trueDistance = auto.accept(rep.first.lowercase())
                if (trueDistance < 0) null else rep.first to trueDistance
            }

        val terms = deduped.map { it.first }
        val userFrequencies = try {
            wordFrequencyRepository.getFrequencies(terms, languageCode)
        } catch (_: Exception) {
            emptyMap()
        }

        val inputFreq = dict.getFrequency(normalizedWord)

        val scored = deduped
            .filter { (term, distance) ->
                if (seenWords.contains(term.lowercase()) || isWordBlacklisted(term)) return@filter false
                if (distance == 0) return@filter false
                if (inputFreq > 0) {
                    val termFreq = dict.getFrequency(term)
                    if (termFreq > 0 && inputFreq > termFreq * SUGGESTION_MAX_FREQUENCY_GAP) return@filter false
                }
                true
            }
            .mapIndexed { index, (term, distance) ->
                val freq = dict.getFrequency(term)
                val confidence = scoreDictionaryCandidate(
                    input = normalizedWord,
                    term = term,
                    distance = distance,
                    frequency = freq,
                    userFrequency = userFrequencies[term] ?: 0,
                    languageCode = languageCode,
                    inputAccentStripped = inputAccentStripped
                )
                SpellingSuggestion(
                    word = term,
                    confidence = confidence,
                    ranking = index,
                    source = "dictionary"
                )
            }
        return scored.also { results -> seenWords.addAll(results.map { it.word.lowercase() }) }
    }

    private fun scoreDictionaryCandidate(
        input: String,
        term: String,
        distance: Int,
        frequency: Long,
        userFrequency: Int,
        languageCode: String,
        inputAccentStripped: String
    ): Double {
        if (distance == 0) return EXACT_MATCH_CONFIDENCE

        val isContraction = com.urik.keyboard.utils.TextMatchingUtils
            .isContractionSuggestion(input, term)
        if (isContraction) return CONTRACTION_GUARANTEED_CONFIDENCE

        val distanceScore = (MAX_EDIT_DISTANCE - distance).toDouble() / MAX_EDIT_DISTANCE.toDouble()
        val freqScore = ln(frequency.toDouble() + 1.0) / ln(MAX_DICT_FREQUENCY)
        var base = DICT_DISTANCE_WEIGHT * distanceScore + DICT_FREQUENCY_WEIGHT * freqScore

        if (languageCode != "ja") {
            base += calculateFullWordSpatialScore(input, term.lowercase()) * SPATIAL_PROXIMITY_WEIGHT
        }

        val strippedTerm = com.urik.keyboard.utils.TextMatchingUtils.stripWordPunctuation(term)
        if (strippedTerm != term && distance == 1) {
            base += APOSTROPHE_BOOST
        }

        val termAccentStripped = wordNormalizer.stripDiacritics(term.lowercase())
        if (inputAccentStripped == termAccentStripped && input != term.lowercase()) {
            base += DIACRITIC_PROMOTION_BOOST
        }

        if (strippedTerm.length < input.length) {
            val ratio = strippedTerm.length.toDouble() / input.length
            if (ratio < MINIMUM_LENGTH_RATIO) base *= ratio
        }

        if (userFrequency > 0) base += calculateFrequencyBoost(userFrequency)

        return base.coerceIn(DICT_CONFIDENCE_MIN, 0.99)
    }

    private fun mergeAndRankSuggestions(
        suggestions: List<SpellingSuggestion>,
        maxResults: Int,
        languageCode: String,
        buffer: String
    ): List<SpellingSuggestion> {
        val promoted = promoteContractionForms(suggestions, languageCode)

        return promoted
            .groupBy { it.word }
            .mapValues { (_, dupes) -> dupes.maxBy { it.confidence } }
            .values
            .sortedByDescending { it.confidence }
            .let { ranked -> holdBackBeyondTaps(ranked, buffer) }
            .sortedByDescending { it.confidence }
            .take(maxResults)
    }

    /**
     * The word the taps spell IN FULL leads every word they merely BEGIN (白い熊, 2026-10-29). One tap on the
     * `(io` key IS "I"; three on `;l:` `aev` `btn` ARE "let" — while "in", "it", "is", "on" (one tap) and
     * "language", "lens", "languages" (three) are guesses at what MIGHT follow, reached through the
     * band-constrained PREFIX that [queryTypedHistorySuggestions], [queryLearnedHeavySuggestions] and
     * [queryCompletionSuggestions] match on. Those ladders rank by how often a word has been typed — a
     * number that saturates just under 1.0 and knows nothing of how much of the word the taps account for —
     * so a word typed often buried the word actually spelled, which has to be reachable without a detour
     * through the expand pane. Applied BEFORE the pool cap, or a full-length word could be truncated out of
     * the row it is meant to lead.
     *
     * The rule is exactly this: nothing the taps merely begin may outrank the BEST word they spell in full, nor
     * any full word standing near it (白い熊, 2026-11-09: "hiwe" offered "some something however somewhere
     * somehow" with "home" only in the expand pane). Only the predictions standing above those words move,
     * and they move only just below the weakest of them, keeping the
     * order among themselves that your own counts gave them — so three taps answer
     * "let let's language lens languages" and not the strict reading of "shortest first", which would put
     * the whole band ahead of them ("let lab lan len lat leb …", five rare words burying the one you type).
     * Three things are held above the rule, all deliberately:
     *  - the strongly preferred forms ([queryPreferredFormSuggestions], confidence above 1.0) — two taps on
     *    `(io` `mwk` MEAN "I'm", though those taps also spell "ok" (白い熊, 2026-10-20);
     *  - the user dictionary, matched by its own key: a shortcut's surface ("on my way" off three taps) says
     *    nothing about how many taps it cost;
     *  - the apostrophe itself, which is on no band and so costs no tap: "don't" off `gdy` `(io` `btn` `btn`
     *    is the word those four taps spell, not a fifth-tap prediction. Length is therefore counted without
     *    apostrophes — which still holds "let's" back off three taps, since its own "lets" wants a fourth.
     *
     * CLUSTER boards only, which is where the prefix ladders run at all: on a flat board the buffer IS the
     * word (it already leads the bar from [SuggestionPipeline]), and a longer candidate there is typically a
     * correction of a real typo — "helo" → "hello" — which must not be held back behind "help".
     */
    private fun holdBackBeyondTaps(ranked: List<SpellingSuggestion>, buffer: String): List<SpellingSuggestion> {
        if (buffer.isEmpty() || !clusterActive) return ranked
        val taps = buffer.length
        fun decided(suggestion: SpellingSuggestion) =
            suggestion.confidence > 1.0 || suggestion.source == "userdict"
        fun spelledInFull(suggestion: SpellingSuggestion) =
            suggestion.word.count { it != '\'' && it != '\u2019' } <= taps
        val fullWords = ranked
            .filter { !decided(it) && spelledInFull(it) }
            .map { it.confidence }
        val best = fullWords.maxOrNull() ?: return ranked
        // The word the taps spell is not always the commonest of its peers: "hiwe" spells "some" AND "home",
        // and "home" — half as common — is just as surely what was typed. Every full word standing within
        // [FULL_WORD_PEER_MARGIN] of the best is a peer and leads too; the rarities far under it ("lab",
        // "lan" beside "let") still follow the predictions.
        val floor = fullWords.filter { it >= best - FULL_WORD_PEER_MARGIN }.min()
        var held = 0
        return ranked.map { suggestion ->
            if (decided(suggestion) || spelledInFull(suggestion) || suggestion.confidence < floor) {
                suggestion
            } else {
                val ceiling = floor - BEYOND_TAPS_GAP - held++ * BEYOND_TAPS_RANK_STEP
                suggestion.copy(confidence = minOf(suggestion.confidence, ceiling).coerceAtLeast(0.0))
            }
        }
    }

    private fun promoteContractionForms(
        suggestions: List<SpellingSuggestion>,
        languageCode: String
    ): List<SpellingSuggestion> {
        var anyPromoted = false
        val result = suggestions.map { suggestion ->
            val contraction = getDominantContractionForm(suggestion.word, languageCode)
            if (contraction != null) {
                anyPromoted = true
                suggestion.copy(word = contraction)
            } else {
                suggestion
            }
        }
        return if (anyPromoted) result else suggestions
    }

    private fun getCompletionsForPrefix(prefix: String, languageCode: String): List<Pair<String, Long>> {
        val dict = getUrikDictionary(languageCode) ?: return emptyList()
        return dict.getWordsWithPrefix(prefix, MAX_PREFIX_COMPLETION_RESULTS)
            .filter { (word, _) -> word.length > prefix.length }
    }

    private fun isValidInput(text: String): Boolean {
        if (text.isBlank()) return false

        val hasValidChars =
            text.any { char ->
                Character.isLetter(char.code) ||
                    Character.isIdeographic(char.code) ||
                    Character.getType(char.code) == Character.OTHER_LETTER.toInt() ||
                    char == '\'' ||
                    char == '\u2019'
            }

        val codePointCount = text.codePointCount(0, text.length)
        return hasValidChars && codePointCount in 1..MAX_INPUT_CODEPOINTS
    }

    /**
     * The languages to draw suggestions from. On a CLUSTER layout this is ONLY the active LAYOUT language:
     * the cluster bands belong to that layout, so walking other languages' dictionaries with them produces
     * garbage (English "Bed/Bay/Tag" flooding a Czech bar, and a foreign word matching the bands wrongly
     * counting as "in the dictionary" — which blocks learning the real word). Off cluster, the user's normal
     * merged-dictionary set applies, so cross-language typing on a plain layout is unaffected.
     */
    private fun suggestionLanguages(): List<String> =
        if (clusterActive) {
            listOf(languageManager.currentLayoutLanguage.value.substringBefore("-"))
        } else {
            languageManager.effectiveDictionaryLanguages.value
        }

    /**
     * The language being TYPED, not the primary one. Your learned words and your typing history are written
     * under it ([SuggestionPipeline.recordWordUsage]), so anything that reads or FORGETS them has to look
     * there — the mismatch that made the Russian board take the English primary's dash (`+316`) and the
     * Czech board capitalise "i" (`+321`).
     */
    private fun getLayoutLanguage(): String = try {
        languageManager.currentLayoutLanguage.value.split("-").first()
    } catch (e: Exception) {
        ErrorLogger.logException(
            component = "SpellCheckManager",
            severity = ErrorLogger.Severity.LOW,
            exception = e,
            context = mapOf("operation" to "getLayoutLanguage")
        )
        getCurrentLanguage()
    }

    private fun getCurrentLanguage(): String = try {
        val currentLanguage = languageManager.currentLanguage.value
        currentLanguage.split("-").first()
    } catch (e: Exception) {
        ErrorLogger.logException(
            component = "SpellCheckManager",
            severity = ErrorLogger.Severity.LOW,
            exception = e,
            context = mapOf("operation" to "getCurrentLanguage")
        )
        "en"
    }

    private fun getLocaleForLanguage(): Locale {
        val lang = languageManager.currentLanguage.value
        if (lang != currentLanguage) {
            currentLanguage = lang
            cachedLocale = try {
                Locale.forLanguageTag(lang)
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SpellCheckManager",
                    severity = ErrorLogger.Severity.LOW,
                    exception = e,
                    context = mapOf("operation" to "getLocaleForLanguage")
                )
                Locale.forLanguageTag("en")
            }
        }
        return cachedLocale
    }

    private fun buildCacheKey(word: String, language: String): String = "${language}_$word"

    /** Call when language changed or after bulk word learning. */
    fun clearCaches() {
        suggestionCache.invalidateAll()
        dictionaryCache.invalidateAll()
    }

    /**
     * CRITICAL: Must be called after word removal from learned words.
     * Otherwise cache marks removed word as valid (stale data).
     *
     * Clears entire suggestion cache since cached prefix lists may contain this word.
     */
    fun invalidateWordCache(word: String) {
        try {
            val currentLang = getCurrentLanguage()
            val locale = getLocaleForLanguage()
            val normalizedWord = word.lowercase(locale).trim()
            val cacheKey = buildCacheKey(normalizedWord, currentLang)

            dictionaryCache.invalidate(cacheKey)
            suggestionCache.invalidateAll()
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "invalidateWordCache")
            )
        }
    }

    /** Removes from WordLearningEngine and adds to blacklist in one operation. */
    /**
     * A long-press on a candidate, graded on purpose (白い熊, 2026-10-20): **"forget that I typed this" is
     * not "this is not a word".** Now that a word typed once leads the bar
     * ([learnedHeavyConfidence]), this is the gesture that corrects it — so it has to be cheap to use and
     * must not destroy anything.
     *
     * So the first press takes away only what put the candidate there: the history row for the language
     * being typed, and the learned entry if there is one. The word itself is untouched, and typing it again
     * brings it back. Only a candidate with NO history behind it — one the bundled dictionary alone offers —
     * is blacklisted, which is permanent, global across languages, and (because
     * [SuggestionPipeline.learnWordAndInvalidateCache] returns at its in-dictionary check before reaching
     * [removeFromBlacklist]) unreachable by re-typing a dictionary word. Pressing twice therefore escalates:
     * the first press forgets your history of the word, the second blocks it.
     */
    suspend fun removeSuggestion(word: String): Result<Boolean> = withContext(ioDispatcher) {
        return@withContext try {
            val layoutLanguage = getLayoutLanguage()
            val forgotten = wordFrequencyRepository.forget(word, layoutLanguage)
            val unlearned = wordLearningEngine.removeWord(word).getOrDefault(false)
            if (forgotten || unlearned) {
                // The cached suggestion lists still carry it; the word stays a word.
                suggestionCache.invalidateAll()
            } else {
                blacklistSuggestion(word)
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Global across all languages. Clears entire suggestion cache since cached
     * prefix lists may contain this word.
     */
    fun blacklistSuggestion(word: String) {
        try {
            val normalizedWord = word.lowercase(getLocaleForLanguage()).trim()

            blacklistedWords.add(normalizedWord)

            val currentLang = getCurrentLanguage()
            val cacheKey = buildCacheKey(normalizedWord, currentLang)
            dictionaryCache.invalidate(cacheKey)
            suggestionCache.invalidateAll()

            initScope.launch(ioDispatcher) {
                try {
                    blacklistRepository.add(normalizedWord)
                } catch (e: Exception) {
                    ErrorLogger.logException(
                        component = "SpellCheckManager",
                        severity = ErrorLogger.Severity.LOW,
                        exception = e,
                        context = mapOf("operation" to "blacklistSuggestion.persist")
                    )
                }
            }
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "blacklistSuggestion")
            )
        }
    }

    /** Clears entire suggestion cache since cached prefix lists excluded this word. */
    fun removeFromBlacklist(word: String) {
        try {
            val normalizedWord = word.lowercase(getLocaleForLanguage()).trim()

            val removed = blacklistedWords.remove(normalizedWord)

            if (removed) {
                val currentLang = getCurrentLanguage()
                val cacheKey = buildCacheKey(normalizedWord, currentLang)
                dictionaryCache.invalidate(cacheKey)
                suggestionCache.invalidateAll()

                initScope.launch(ioDispatcher) {
                    try {
                        blacklistRepository.remove(normalizedWord)
                    } catch (e: Exception) {
                        ErrorLogger.logException(
                            component = "SpellCheckManager",
                            severity = ErrorLogger.Severity.LOW,
                            exception = e,
                            context = mapOf("operation" to "removeFromBlacklist.persist")
                        )
                    }
                }
            }
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "removeFromBlacklist")
            )
        }
    }

    fun isWordBlacklisted(word: String): Boolean = try {
        val normalizedWord = word.lowercase(getLocaleForLanguage()).trim()
        normalizedWord in blacklistedWords
    } catch (e: Exception) {
        ErrorLogger.logException(
            component = "SpellCheckManager",
            severity = ErrorLogger.Severity.LOW,
            exception = e,
            context = mapOf("operation" to "isWordBlacklisted")
        )
        false
    }

    override fun onMemoryPressure(level: Int) {
        when (level) {
            android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE
            -> {
                clearCaches()
                val keepLanguage = currentLanguage
                val toEvict = urikDictionaries.keys.filter { it != keepLanguage }
                toEvict.forEach { lang -> urikDictionaries.remove(lang) }
            }

            android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE,
            android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE
            -> {
                val activeLangs = languageManager.activeLanguages.value.toSet()
                val toEvict = urikDictionaries.keys.filter { it !in activeLangs }
                toEvict.forEach { lang -> urikDictionaries.remove(lang) }
            }
        }
    }

    suspend fun getCommonWords(languageCode: String? = null): List<Pair<String, Long>> = withContext(ioDispatcher) {
        try {
            if (!ensureInitialized()) {
                return@withContext emptyList()
            }

            val targetLang = languageCode ?: getCurrentLanguage()
            if (targetLang !in KeyboardSettings.SUPPORTED_LANGUAGES) {
                return@withContext emptyList()
            }

            val dict = getUrikDictionary(targetLang) ?: return@withContext emptyList()
            return@withContext dict.getWordsWithPrefix("", dict.wordCount)
                .filter { !isWordBlacklisted(it.first) }
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "getCommonWords")
            )
            return@withContext emptyList()
        }
    }

    suspend fun getCommonWordsForLanguages(languages: List<String>): Map<String, Long> = withContext(ioDispatcher) {
        try {
            if (!ensureInitialized() || languages.isEmpty()) {
                return@withContext emptyMap()
            }

            val mergedWords = HashMap<String, Long>(INITIAL_WORD_LIST_CAPACITY)

            languages.forEach { lang ->
                if (lang !in KeyboardSettings.SUPPORTED_LANGUAGES) {
                    return@forEach
                }

                val dict = getUrikDictionary(lang) ?: return@forEach
                dict.getWordsWithPrefix("", dict.wordCount).forEach { (word, frequency) ->
                    if (!isWordBlacklisted(word)) {
                        mergedWords[word] = maxOf(mergedWords[word] ?: 0L, frequency)
                    }
                }
            }

            return@withContext mergedWords
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "SpellCheckManager",
                severity = ErrorLogger.Severity.HIGH,
                exception = e,
                context = mapOf("operation" to "getCommonWordsForLanguages")
            )
            return@withContext emptyMap()
        }
    }

    private fun calculateFullWordSpatialScore(input: String, candidate: String): Double {
        val keyPositions = cachedKeyPositions
        if (keyPositions.isEmpty()) return 0.0

        val avgKeySpacing = cachedAverageKeySpacing
        if (avgKeySpacing <= 0.0) return 0.0

        val sigma = avgKeySpacing * PROXIMITY_SIGMA_MULTIPLIER
        val twoSigmaSquared = 2.0 * sigma * sigma

        if (input.length == candidate.length) {
            return scoreSameLengthAlignment(input, candidate, keyPositions, twoSigmaSquared)
        }

        if (input.length > candidate.length) {
            return scoreDifferentLengthAlignment(input, candidate, keyPositions, twoSigmaSquared)
        }

        return scorePrefixWithLookahead(input, candidate, keyPositions, twoSigmaSquared, avgKeySpacing)
    }

    private fun scorePrefixWithLookahead(
        input: String,
        candidate: String,
        keyPositions: Map<Char, android.graphics.PointF>,
        twoSigmaSquared: Double,
        avgKeySpacing: Double
    ): Double {
        if (input.isEmpty()) return 0.0

        val lengthDiff = candidate.length - input.length
        val typedScore = if (lengthDiff <= 2) {
            maxOf(
                scoreDifferentLengthAlignment(input, candidate, keyPositions, twoSigmaSquared),
                scoreDirectPrefix(input, candidate, keyPositions, twoSigmaSquared)
            )
        } else {
            scoreDirectPrefix(input, candidate, keyPositions, twoSigmaSquared)
        }

        val lookaheadSigma = avgKeySpacing * LOOKAHEAD_SIGMA_MULTIPLIER
        val lookaheadTwoSigmaSquared = 2.0 * lookaheadSigma * lookaheadSigma

        var lookaheadScoreSum = 0.0
        var lookaheadWeightSum = 0.0
        for (i in input.length until candidate.length) {
            val positionsAhead = i - input.length
            val decayIndex = minOf(positionsAhead, LOOKAHEAD_DECAY_TABLE.lastIndex)
            val weight = LOOKAHEAD_BASE_WEIGHT * LOOKAHEAD_DECAY_TABLE[decayIndex]
            val transitionScore = scoreCharPair(
                candidate[i - 1],
                candidate[i],
                keyPositions,
                lookaheadTwoSigmaSquared
            )
            lookaheadScoreSum += transitionScore * weight
            lookaheadWeightSum += weight
        }

        val typedWeight = input.length.toDouble()
        val totalWeight = typedWeight + lookaheadWeightSum
        return (typedScore * typedWeight + lookaheadScoreSum) / totalWeight
    }

    private fun scoreDirectPrefix(
        input: String,
        candidate: String,
        keyPositions: Map<Char, android.graphics.PointF>,
        twoSigmaSquared: Double
    ): Double {
        var totalScore = 0.0
        for (i in input.indices) {
            totalScore += scoreCharPair(input[i], candidate[i], keyPositions, twoSigmaSquared)
        }
        return if (input.isNotEmpty()) totalScore / input.length else 0.0
    }

    private fun scoreSameLengthAlignment(
        input: String,
        candidate: String,
        keyPositions: Map<Char, android.graphics.PointF>,
        twoSigmaSquared: Double
    ): Double {
        var totalScore = 0.0
        for (i in input.indices) {
            totalScore += scoreCharPair(input[i], candidate[i], keyPositions, twoSigmaSquared)
        }
        return totalScore / input.length
    }

    private fun scoreDifferentLengthAlignment(
        input: String,
        candidate: String,
        keyPositions: Map<Char, android.graphics.PointF>,
        twoSigmaSquared: Double
    ): Double {
        val shorter: String
        val longer: String
        if (input.length < candidate.length) {
            shorter = input
            longer = candidate
        } else {
            shorter = candidate
            longer = input
        }

        val skipBudget = longer.length - shorter.length
        var bestScore = 0.0

        if (skipBudget == 1) {
            for (skipPos in longer.indices) {
                val score = scoreWithSkips(shorter, longer, keyPositions, twoSigmaSquared, skipPos, -1)
                if (score > bestScore) bestScore = score
            }
        } else if (skipBudget == 2) {
            val totalLength = shorter.length + skipBudget
            for (i in 0 until totalLength) {
                for (j in i + 1 until totalLength) {
                    val score = scoreWithSkips(shorter, longer, keyPositions, twoSigmaSquared, i, j)
                    if (score > bestScore) bestScore = score
                }
            }
        }

        return bestScore
    }

    private fun scoreWithSkips(
        shorter: String,
        longer: String,
        keyPositions: Map<Char, android.graphics.PointF>,
        twoSigmaSquared: Double,
        skip1: Int,
        skip2: Int
    ): Double {
        var totalScore = 0.0
        var shortIdx = 0
        for (longIdx in longer.indices) {
            if (longIdx == skip1 || longIdx == skip2) continue
            if (shortIdx >= shorter.length) break
            totalScore += scoreCharPair(shorter[shortIdx], longer[longIdx], keyPositions, twoSigmaSquared)
            shortIdx++
        }
        return if (shorter.isNotEmpty()) totalScore / shorter.length else 0.0
    }

    private fun scoreCharPair(
        inputChar: Char,
        candidateChar: Char,
        keyPositions: Map<Char, android.graphics.PointF>,
        twoSigmaSquared: Double
    ): Double {
        val ic = inputChar.lowercaseChar()
        val cc = candidateChar.lowercaseChar()

        if (ic == cc) return 1.0

        if (ic.isDigit() || cc.isDigit()) return 0.0

        val pos1 = keyPositions[ic] ?: return 0.0
        val pos2 = keyPositions[cc] ?: return 0.0

        val dx = (pos1.x - pos2.x).toDouble()
        val dy = (pos1.y - pos2.y).toDouble()
        val distanceSquared = dx * dx + dy * dy

        return kotlin.math.exp(-distanceSquared / twoSigmaSquared)
    }

    private fun calculateAverageKeySpacing(keyPositions: Map<Char, android.graphics.PointF>): Double {
        if (keyPositions.size < 2) return 0.0

        val posArray = keyPositions.values.toTypedArray()
        var totalMinDistance = 0.0

        for (i in posArray.indices) {
            var minDistSq = Double.MAX_VALUE
            for (j in posArray.indices) {
                if (i == j) continue
                val dx = (posArray[i].x - posArray[j].x).toDouble()
                val dy = (posArray[i].y - posArray[j].y).toDouble()
                val distSq = dx * dx + dy * dy
                if (distSq < minDistSq) minDistSq = distSq
            }
            if (minDistSq != Double.MAX_VALUE) totalMinDistance += kotlin.math.sqrt(minDistSq)
        }

        return totalMinDistance / posArray.size
    }

    private fun calculateFrequencyBoost(frequency: Int): Double {
        if (frequency <= 0) return 0.0

        return when {
            frequency >= HIGH_FREQUENCY_THRESHOLD -> {
                ln(frequency.toDouble()) * HIGH_FREQUENCY_LOG_MULTIPLIER +
                    HIGH_FREQUENCY_BASE_BOOST
            }

            frequency >= MEDIUM_FREQUENCY_THRESHOLD -> {
                ln(frequency.toDouble()) * MEDIUM_FREQUENCY_LOG_MULTIPLIER +
                    MEDIUM_FREQUENCY_BASE_BOOST
            }

            else -> {
                ln(frequency.toDouble() + 1.0) * FREQUENCY_BOOST_MULTIPLIER
            }
        }
    }

    internal companion object {
        const val SUGGESTION_CACHE_SIZE = 500
        const val DICTIONARY_CACHE_SIZE = 1000

        const val MAX_EDIT_DISTANCE = 2
        const val MAX_SUGGESTIONS = 5

        /** Candidate pool size for cluster layouts — the bar shows as many of these as fit; Tab cycles them. */
        const val CLUSTER_BAR_POOL = 16

        /** The singleton (no-bands) re-query cap that rescues the centre-letter word from pool truncation. */
        const val CENTER_WORD_POOL = 4

        /** Longest ending a typed apostrophe may be followed by ("'ll", "'ve") — see apostropheSplit. */
        const val MAX_ENDING_TAPS = 2

        /** Weight for an apostrophe tail taken literally rather than as the possessive. */
        const val LITERAL_TAIL_WEIGHT = 0.85

        /** How far under the weakest attested candidate a synthesized apostrophe form is held. */
        const val SYNTHESIZED_GAP = 0.01

        /** How far under the best word the taps spell in full a prediction that outranked it sits; see
         * [holdBackBeyondTaps]. */
        const val BEYOND_TAPS_GAP = 0.01

        /**
         * How far under the best full word another full word may stand and still lead the predictions with
         * it — 0.05 is a seventh of the dictionary frequency ("home" beside "some" is a half; "lab" beside
         * "let" a fifty-eighth). See [holdBackBeyondTaps].
         */
        const val FULL_WORD_PEER_MARGIN = 0.05

        /** The step that keeps those held-back predictions in the order they already had. */
        const val BEYOND_TAPS_RANK_STEP = 0.0001
        const val MIN_COMPLETION_LENGTH = 4
        const val FAT_FINGER_MIN_WORD_LENGTH = 4
        const val APOSTROPHE_BOOST = 0.30
        const val DIACRITIC_PROMOTION_BOOST = 0.08
        const val EXACT_MATCH_CONFIDENCE = 0.999
        const val CONTRACTION_GUARANTEED_CONFIDENCE = 0.995

        /**
         * A strongly preferred form ([queryPreferredFormSuggestions]) is a decision, not a probability:
         * deliberately ABOVE 1.0, which every ladder here tops out at, so no count can outrank it. The
         * flat-board injection ([Contractions.forWord]) has always used `Double.MAX_VALUE` for the same
         * reason; this one stays a readable step above the ceiling so the bar's order remains legible.
         */
        const val CONTRACTION_PREFERRED_CONFIDENCE = 1.05

        // User-dictionary ranking (queryUserDictionarySuggestions): freq 1 sits just under an exact dict hit;
        // freq ≥ 2 sits ABOVE the exact-match ceiling so the user's own word is the #1 candidate, ordered by
        // frequency within that top band (base + step·min(freq,cap), capped at 1.0 → never runs away).
        const val STARTER_ABBREVIATION_CONFIDENCE = 0.90
        const val MAX_CORRECTION_LENGTH = 64
        const val USER_DICT_TOP_BASE_CONFIDENCE = 0.9995
        const val USER_DICT_FREQ_STEP = 0.00001
        const val USER_DICT_FREQ_CAP = 50

        // Typed-word (learned) heavy ranking on cluster layouts — same shape as the user-dictionary band,
        // a hair lower so a deliberately added entry wins a tie at equal frequency.
        const val LEARNED_HEAVY_TOP_BASE_CONFIDENCE = 0.9994
        const val LEARNED_HEAVY_MAX_RESULTS = 8

        // How many of your most-typed words in the current language are band-matched per keystroke. The
        // table itself is capped at 10 000 rows per MAX_FREQUENCY_ROWS and read once per process (the flush
        // carries it forward), so this is an in-memory scan of a few thousand short strings — and a word
        // outside your top 2 000 in one language is one you have typed a handful of times at most.
        const val TYPED_HISTORY_SCAN = 2000

        // Same-tap rivals ([tapRivals]): how many are looked at, and how much rarer than the commonest a
        // word you do not type may be ("lab" is 58 times rarer than "let", "lan" 625 times).
        const val RIVAL_POOL = 40
        const val RIVAL_RARITY = 100L
        const val TYPED_HISTORY_MAX_RESULTS = 8
        const val FOLD_MEMO_MAX = 8000
        const val CONTRACTION_DOMINANCE_RATIO = 20L
        const val USER_FREQ_CONTRACTION_WEIGHT = 300L

        const val INITIAL_WORD_LIST_CAPACITY = 50000
        const val INITIALIZATION_TIMEOUT_MS = 5000L

        const val FREQUENCY_BOOST_MULTIPLIER = 0.02
        const val LEARNED_WORD_BASE_CONFIDENCE = 0.60

        /** Spatial score below which learned word base confidence is multiplicatively reduced. */
        const val SPATIAL_GATE_THRESHOLD = 0.4
        const val LEARNED_WORD_CONFIDENCE_MIN = 0.30
        const val LEARNED_SPATIAL_WEIGHT = 0.35
        const val LEARNED_WORD_CONFIDENCE_MAX = 0.99

        const val MAX_PREFIX_COMPLETIONS = 5
        const val COMPLETION_LENGTH_WEIGHT = 0.70
        const val COMPLETION_FREQUENCY_WEIGHT = 0.30
        const val COMPLETION_CONFIDENCE_MIN = 0.50

        const val DICT_DISTANCE_WEIGHT = 0.45
        const val DICT_FREQUENCY_WEIGHT = 0.05
        const val DICT_CONFIDENCE_MIN = 0.0
        const val MAX_DICT_FREQUENCY = 30_000_000.0

        const val SPATIAL_PROXIMITY_WEIGHT = 0.35
        const val PROXIMITY_SIGMA_MULTIPLIER = 2.0
        const val MINIMUM_LENGTH_RATIO = 0.75

        const val LOOKAHEAD_BASE_WEIGHT = 0.5
        const val LOOKAHEAD_DECAY = 0.7
        const val LOOKAHEAD_SIGMA_MULTIPLIER = 4.0
        const val COMPLETION_SPATIAL_WEIGHT = 0.15
        private const val MAX_LOOKAHEAD_POSITIONS = 20

        @JvmField
        val LOOKAHEAD_DECAY_TABLE = DoubleArray(MAX_LOOKAHEAD_POSITIONS) { i ->
            var result = 1.0
            repeat(i) { result *= LOOKAHEAD_DECAY }
            result
        }

        const val MAX_PREFIX_COMPLETION_RESULTS = 10
        const val MAX_INPUT_CODEPOINTS = 100
        const val SUGGESTION_MAX_FREQUENCY_GAP = 500L

        const val HIGH_FREQUENCY_THRESHOLD = 10
        const val MEDIUM_FREQUENCY_THRESHOLD = 3
        const val HIGH_FREQUENCY_BASE_BOOST = 0.15
        const val HIGH_FREQUENCY_LOG_MULTIPLIER = 0.04
        const val MEDIUM_FREQUENCY_BASE_BOOST = 0.05
        const val MEDIUM_FREQUENCY_LOG_MULTIPLIER = 0.03
    }
}
