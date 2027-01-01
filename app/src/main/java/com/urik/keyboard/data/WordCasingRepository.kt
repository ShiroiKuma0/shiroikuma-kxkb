package com.urik.keyboard.data

import com.urik.keyboard.data.database.WordCasing
import com.urik.keyboard.data.database.WordCasingDao
import com.urik.keyboard.service.WordNormalizer
import com.urik.keyboard.utils.ErrorLogger
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Which spelling of a word is written after which word — see [WordCasing]. Read from memory (the bar asks while
 * it is drawn), written through to Room. Nothing is counted before the language is loaded, or a count of one
 * would replace the stored one.
 */
@Singleton
class WordCasingRepository
@Inject
constructor(private val dao: WordCasingDao, private val normalizer: WordNormalizer) {
    private data class Place(val word: String, val context: String, val surface: String)

    private val loaded = ConcurrentHashMap<String, ConcurrentHashMap<Place, Int>>()
    private val mutex = Mutex()
    private var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun load(languageTag: String) {
        if (loaded.containsKey(languageTag)) return
        mutex.withLock {
            if (loaded.containsKey(languageTag)) return
            try {
                val rows = withContext(ioDispatcher) { dao.getForLanguage(languageTag) }
                val map = ConcurrentHashMap<Place, Int>()
                rows.forEach { map[Place(it.word, it.contextWord, it.surface)] = it.count }
                loaded[languageTag] = map
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                log(e, "load")
            }
        }
    }

    /** What the next read finds must come from the database again — a backup was imported. */
    fun forgetLoaded() = loaded.clear()

    /** How often [surface] was written after [key] (null: no word before it). */
    fun countAfter(languageTag: String, key: String?, surface: String): Int =
        loaded[languageTag]?.get(Place(surface.lowercase(), context(key, languageTag), surface)) ?: 0

    /** How often [surface] was written anywhere. */
    fun countOf(languageTag: String, surface: String): Int {
        val word = surface.lowercase()
        return loaded[languageTag]
            ?.entries
            ?.sumOf { (p, n) -> if (p.word == word && p.surface == surface && p.context != WordCasing.DROPPED) n else 0 }
            ?: 0
    }

    fun isDropped(languageTag: String, surface: String): Boolean =
        (loaded[languageTag]?.get(Place(surface.lowercase(), WordCasing.DROPPED, surface)) ?: 0) > 0

    fun record(languageTag: String, key: String?, surface: String) =
        add(languageTag, context(key, languageTag), surface)

    /** [surface] was taken off the bar: it is offered beside the other spelling no more. */
    fun drop(languageTag: String, surface: String) = add(languageTag, WordCasing.DROPPED, surface)

    private fun add(languageTag: String, context: String, surface: String) {
        val map = loaded[languageTag] ?: return
        val place = Place(surface.lowercase(), context, surface)
        map.merge(place, 1, Int::plus)
        writeScope.launch {
            try {
                mutex.withLock {
                    // The count of now, not of when this was asked for: writes may overtake each other.
                    dao.put(languageTag, place.word, context, surface, map[place] ?: 1, System.currentTimeMillis())
                }
            } catch (e: Exception) {
                log(e, "add")
            }
        }
    }

    private fun context(key: String?, languageTag: String): String =
        key?.let { normalizer.normalize(it, languageTag) } ?: WordCasing.START

    private fun log(e: Exception, operation: String) = ErrorLogger.logException(
        component = "WordCasingRepository",
        severity = ErrorLogger.Severity.LOW,
        exception = e,
        context = mapOf("operation" to operation)
    )
}
