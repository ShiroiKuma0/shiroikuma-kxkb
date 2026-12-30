package com.urik.keyboard.data.database

import androidx.room.Dao
import androidx.room.Query

/** One row of [UserWordBigramDao.getPairCounts]. */
data class BigramPairCount(val word: String, val count: Int)

@Dao
interface UserWordBigramDao {
    @Query(
        """
        INSERT INTO user_word_bigram (language_tag, word_a_normalized, word_b_normalized, frequency, last_used)
        VALUES (:languageTag, :wordANormalized, :wordBNormalized, 1, :lastUsed)
        ON CONFLICT(language_tag, word_a_normalized, word_b_normalized)
        DO UPDATE SET
            frequency = frequency + 1,
            last_used = :lastUsed
        """
    )
    suspend fun incrementBigram(languageTag: String, wordANormalized: String, wordBNormalized: String, lastUsed: Long)

    @Query(
        """
        INSERT INTO user_word_bigram (language_tag, word_a_normalized, word_b_normalized, frequency, last_used)
        VALUES (:languageTag, :wordANormalized, :wordBNormalized, :amount, :lastUsed)
        ON CONFLICT(language_tag, word_a_normalized, word_b_normalized)
        DO UPDATE SET
            frequency = frequency + :amount,
            last_used = :lastUsed
        """
    )
    suspend fun incrementBigramBy(
        languageTag: String,
        wordANormalized: String,
        wordBNormalized: String,
        amount: Int,
        lastUsed: Long
    )

    @Query(
        """
        SELECT word_b_normalized FROM user_word_bigram
        WHERE language_tag = :languageTag
        AND word_a_normalized = :wordANormalized
        ORDER BY frequency DESC
        LIMIT :limit
        """
    )
    suspend fun getPredictions(languageTag: String, wordANormalized: String, limit: Int): List<String>

    /** How often each of [wordsB] has been typed right after [wordANormalized]; absent pairs are left out. */
    @Query(
        """
        SELECT word_b_normalized AS word, frequency AS count FROM user_word_bigram
        WHERE language_tag = :languageTag
        AND word_a_normalized = :wordANormalized
        AND word_b_normalized IN (:wordsB)
        """
    )
    suspend fun getPairCounts(languageTag: String, wordANormalized: String, wordsB: List<String>): List<BigramPairCount>

    @Query(
        """
        SELECT * FROM user_word_bigram
        WHERE language_tag = :languageTag
        ORDER BY frequency DESC
        LIMIT :limit
        """
    )
    suspend fun getTopBigrams(languageTag: String, limit: Int = 100): List<UserWordBigram>

    @Query(
        """
        DELETE FROM user_word_bigram
        WHERE word_a_normalized = :normalizedWord
        OR word_b_normalized = :normalizedWord
        """
    )
    suspend fun deleteByWord(normalizedWord: String): Int

    /** The pairs stored under a word WITH its mark ("it.", "it,"), which [deleteByWord] does not reach. */
    @Query("DELETE FROM user_word_bigram WHERE word_a_normalized IN (:firstWords)")
    suspend fun deleteByFirstWords(firstWords: List<String>): Int

    /** One pair, by its row — the Word pairs page deletes and rewrites single rows. */
    @Query("DELETE FROM user_word_bigram WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    /** One pair, by its words. */
    @Query(
        """
        DELETE FROM user_word_bigram
        WHERE language_tag = :languageTag
        AND word_a_normalized = :wordANormalized AND word_b_normalized = :wordBNormalized
        """
    )
    suspend fun deletePair(languageTag: String, wordANormalized: String, wordBNormalized: String): Int

    /** Every bigram row, for backup/export. */
    @Query("SELECT * FROM user_word_bigram")
    suspend fun getAll(): List<UserWordBigram>

    /** Insert-or-replace one bigram with an exact frequency, for backup import (idempotent on re-import). */
    @Query(
        """
        INSERT OR REPLACE INTO user_word_bigram
            (language_tag, word_a_normalized, word_b_normalized, frequency, last_used)
        VALUES (:languageTag, :wordANormalized, :wordBNormalized, :frequency, :lastUsed)
        """
    )
    suspend fun importRow(
        languageTag: String,
        wordANormalized: String,
        wordBNormalized: String,
        frequency: Int,
        lastUsed: Long
    )

    @Query("DELETE FROM user_word_bigram WHERE language_tag = :languageTag")
    suspend fun clearLanguage(languageTag: String): Int

    @Query("DELETE FROM user_word_bigram")
    suspend fun clearAll(): Int

    @Query("SELECT COUNT(*) FROM user_word_bigram")
    suspend fun getTotalCount(): Int

    @Query("DELETE FROM user_word_bigram WHERE frequency = 1 AND last_used < :cutoff")
    suspend fun pruneStaleEntries(cutoff: Long): Int

    @Query(
        """
        DELETE FROM user_word_bigram WHERE id IN (
            SELECT id FROM user_word_bigram
            ORDER BY frequency ASC, last_used ASC
            LIMIT MAX(0, (SELECT COUNT(*) FROM user_word_bigram) - :maxRows)
        )
        """
    )
    suspend fun enforceMaxRows(maxRows: Int): Int
}
