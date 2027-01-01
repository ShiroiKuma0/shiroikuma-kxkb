package com.urik.keyboard.data.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * How often [surface] — one of the two spellings of [word], "Polish" or "polish" — was written after
 * [contextWord] (白い熊, 2026-12-31). The history and the word pairs are stored in lower case and cannot tell the
 * two apart. Kept only for words that have both spellings, and never from the beginning of a sentence, where
 * the capital proves nothing.
 *
 * [contextWord] is what a word pair is stored under in that place, [START] when there is no such word, or
 * [DROPPED]: that spelling was taken off the bar with a long press and is not offered beside the other.
 */
@Entity(
    tableName = "word_casing",
    indices = [
        Index(
            value = ["language_tag", "word", "context_word", "surface"],
            name = "idx_casing_lookup",
            unique = true
        )
    ]
)
data class WordCasing(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "language_tag")
    val languageTag: String,
    @ColumnInfo(name = "word")
    val word: String,
    @ColumnInfo(name = "context_word")
    val contextWord: String,
    @ColumnInfo(name = "surface")
    val surface: String,
    @ColumnInfo(name = "count")
    val count: Int = 1,
    @ColumnInfo(name = "last_used")
    val lastUsed: Long = System.currentTimeMillis()
) {
    companion object {
        const val START = "^"
        const val DROPPED = "!"
    }
}

@Dao
interface WordCasingDao {
    @Query("SELECT * FROM word_casing WHERE language_tag = :languageTag")
    suspend fun getForLanguage(languageTag: String): List<WordCasing>

    /** Every row, for backup/export. */
    @Query("SELECT * FROM word_casing")
    suspend fun getAll(): List<WordCasing>

    /** Insert-or-replace one row with an exact count. */
    @Query(
        """
        INSERT OR REPLACE INTO word_casing (language_tag, word, context_word, surface, count, last_used)
        VALUES (:languageTag, :word, :contextWord, :surface, :count, :lastUsed)
        """
    )
    suspend fun put(
        languageTag: String,
        word: String,
        contextWord: String,
        surface: String,
        count: Int,
        lastUsed: Long
    )
}
