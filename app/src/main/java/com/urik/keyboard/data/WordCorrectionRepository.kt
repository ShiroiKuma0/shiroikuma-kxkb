package com.urik.keyboard.data

import com.urik.keyboard.data.database.WordCorrection
import com.urik.keyboard.data.database.WordCorrectionDao
import com.urik.keyboard.service.WordNormalizer
import com.urik.keyboard.utils.ErrorLogger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What 白い熊 corrected, and beside which word — see [WordCorrection]. Never throws: no answer is an empty one. */
@Singleton
class WordCorrectionRepository
@Inject
constructor(private val dao: WordCorrectionDao, private val wordNormalizer: WordNormalizer) {
    /** One change to the store, so that an undo can take back exactly what was written. */
    data class Change(
        val languageTag: String,
        val side: String,
        val contextWord: String,
        val wrong: String,
        val right: String,
        val delta: Int
    )

    private fun normalize(word: String, languageTag: String) = wordNormalizer.normalize(word, languageTag)

    /** The corrections made after [key] (null = nothing stood before the word). */
    suspend fun before(key: String?, languageTag: String): List<WordCorrection> =
        find(languageTag, WordCorrection.BEFORE, key?.let { normalize(it, languageTag) } ?: WordCorrection.START)

    /** The corrections made in front of [nextWord]. */
    suspend fun after(nextWord: String, languageTag: String): List<WordCorrection> =
        find(languageTag, WordCorrection.AFTER, normalize(nextWord, languageTag))

    private suspend fun find(languageTag: String, side: String, context: String): List<WordCorrection> =
        withContext(Dispatchers.IO) {
            try {
                dao.find(languageTag, side, context)
            } catch (e: Exception) {
                log(e, "find")
                emptyList()
            }
        }

    /**
     * Record that [wrong] became [right] between [key] and [nextWord] (null = none typed yet). A row that
     * says the opposite goes: the newest correction is the one that holds. Returns what was changed.
     */
    suspend fun record(
        languageTag: String,
        wrong: String,
        right: String,
        key: String?,
        nextWord: String?
    ): List<Change> = withContext(Dispatchers.IO) {
        val w = normalize(wrong, languageTag)
        val r = normalize(right, languageTag)
        val places = buildList {
            add(WordCorrection.BEFORE to (key?.let { normalize(it, languageTag) } ?: WordCorrection.START))
            nextWord?.let { add(WordCorrection.AFTER to normalize(it, languageTag)) }
        }
        val changes = mutableListOf<Change>()
        try {
            for ((side, context) in places) {
                val opposite = dao.find(languageTag, side, context).firstOrNull { it.wrong == r && it.right == w }
                if (opposite != null) changes += Change(languageTag, side, context, r, w, -opposite.count)
                changes += Change(languageTag, side, context, w, r, 1)
            }
            changes.forEach { apply(it) }
        } catch (e: Exception) {
            log(e, "record")
        }
        changes
    }

    suspend fun undo(changes: List<Change>) = withContext(Dispatchers.IO) {
        try {
            changes.asReversed().forEach { apply(it.copy(delta = -it.delta)) }
        } catch (e: Exception) {
            log(e, "undo")
        }
    }

    private suspend fun apply(change: Change) {
        val standing = dao
            .find(change.languageTag, change.side, change.contextWord)
            .firstOrNull { it.wrong == change.wrong && it.right == change.right }
            ?.count ?: 0
        val count = standing + change.delta
        if (count <= 0) {
            dao.delete(change.languageTag, change.side, change.contextWord, change.wrong, change.right)
        } else {
            dao.put(
                change.languageTag, change.side, change.contextWord, change.wrong, change.right, count,
                System.currentTimeMillis()
            )
        }
    }

    private fun log(e: Exception, operation: String) = ErrorLogger.logException(
        component = "WordCorrectionRepository",
        severity = ErrorLogger.Severity.LOW,
        exception = e,
        context = mapOf("operation" to operation)
    )
}
