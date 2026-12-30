package com.urik.keyboard.data.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * One thing 白い熊 corrected: beside [contextWord], [wrong] was replaced by [right], [count] times.
 *
 * [side] says where the context word stands: [BEFORE] it is what the word pair is stored under (the word
 * before, with its mark when punctuation stands between — or [START] when there is none), [AFTER] it is the
 * word that follows. The counts of [UserWordBigram] say what is typed; these rows say what was a mistake,
 * which no count can: they make the second correction in one place final and they raise the alarm.
 */
@Entity(
    tableName = "word_correction",
    indices = [
        Index(
            value = ["language_tag", "side", "context_word", "wrong_word", "right_word"],
            name = "idx_correction_lookup",
            unique = true
        )
    ]
)
data class WordCorrection(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "language_tag")
    val languageTag: String,
    @ColumnInfo(name = "side")
    val side: String,
    @ColumnInfo(name = "context_word")
    val contextWord: String,
    @ColumnInfo(name = "wrong_word")
    val wrong: String,
    @ColumnInfo(name = "right_word")
    val right: String,
    @ColumnInfo(name = "count")
    val count: Int = 1,
    @ColumnInfo(name = "last_used")
    val lastUsed: Long = System.currentTimeMillis()
) {
    companion object {
        const val BEFORE = "before"
        const val AFTER = "after"

        /** The context word of a word nothing stands before. */
        const val START = "^"
    }
}

@Dao
interface WordCorrectionDao {
    @Query(
        """
        SELECT * FROM word_correction
        WHERE language_tag = :languageTag AND side = :side AND context_word = :contextWord
        ORDER BY count DESC, last_used DESC
        """
    )
    suspend fun find(languageTag: String, side: String, contextWord: String): List<WordCorrection>

    /** Insert-or-replace one row with an exact count — a correction, and a backup import. */
    @Query(
        """
        INSERT OR REPLACE INTO word_correction
            (language_tag, side, context_word, wrong_word, right_word, count, last_used)
        VALUES (:languageTag, :side, :contextWord, :wrong, :right, :count, :lastUsed)
        """
    )
    suspend fun put(
        languageTag: String,
        side: String,
        contextWord: String,
        wrong: String,
        right: String,
        count: Int,
        lastUsed: Long
    )

    @Query(
        """
        DELETE FROM word_correction
        WHERE language_tag = :languageTag AND side = :side AND context_word = :contextWord
        AND wrong_word = :wrong AND right_word = :right
        """
    )
    suspend fun delete(languageTag: String, side: String, contextWord: String, wrong: String, right: String): Int

    /** Every row, for backup/export. */
    @Query("SELECT * FROM word_correction")
    suspend fun getAll(): List<WordCorrection>
}
