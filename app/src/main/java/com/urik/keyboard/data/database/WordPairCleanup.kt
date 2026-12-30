package com.urik.keyboard.data.database

import androidx.sqlite.db.SupportSQLiteDatabase
import java.text.Normalizer

/**
 * The learned word pairs 白い熊 read through and threw out (2026-12-30), deleted once, by the step to
 * version 12. They are slips of a cluster board — another word on the same taps — and words doubled by the
 * old fault that stored a pair under the wrong word before it. A pair typed again afterwards is learned again.
 */
internal object WordPairCleanup {
    /** Not words at all, or words not wanted: gone with their counts and every pair they stand in. */
    val WORDS = listOf("nsa", "hhiuld", "hhiw")

    /** Second word → the words it was wrongly stored after. */
    private val ENGLISH = mapOf(
        "no" to listOf(
            "need", "want", "us", "able", "switch", "way", "unable", "seems", "trying", "ability", "linked",
            "have", "it", "and"
        ),
        "if" to listOf("of", "one", "top"),
        "we" to listOf("let", "we"),
        "hike" to listOf("have", "need", "via", "build", "assign"),
        "went" to listOf("i"),
        "save" to listOf("should", "also"),
        "and" to listOf("and"),
        "it" to listOf("it"),
        "the" to listOf("the"),
        "this" to listOf("this"),
        "then" to listOf("then"),
        "what" to listOf("what")
    )
    private val CZECH = mapOf("hi" to listOf("tak"))

    /** The letters one cluster key carries; every other letter has a key of its own. */
    private val KEYS = listOf("aev", "btn", "gdy", "io", "mwk", "puz", "qfr", "sh")

    /** Same-tap pairs that people really write: "put it in", "no to", Czech "ti to". */
    private val REAL = setOf(
        Triple("en", "it", "in"), Triple("en", "it", "on"), Triple("en", "in", "it"), Triple("en", "on", "it"),
        Triple("en", "no", "to"), Triple("cs", "no", "to"), Triple("cs", "ti", "to")
    )

    private val MARKS = Regex("\\p{M}+")

    /** The keys tapped for [word], or null when it holds anything but letters and apostrophes. */
    private fun tapsOf(word: String): String? {
        if (word.any { !it.isLetter() && it != '\'' && it != '\u2019' }) return null
        val plain = Normalizer.normalize(word.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
        return plain.filter { it.isLetter() }
            .map { c -> KEYS.firstOrNull { c in it }?.first() ?: c }
            .joinToString("")
            .ifEmpty { null }
    }

    /** [first] → [second] is a wrong word and its correction, not two words written one after the other. */
    internal fun isCorrectionPair(language: String, first: String, second: String): Boolean {
        if (first == second || Triple(language, first, second) in REAL) return false
        val taps = tapsOf(first) ?: return false
        return taps == tapsOf(second)
    }

    /**
     * The step to version 13: the English and Czech pairs of two words on the SAME taps ("we" → "me", "when"
     * → "what"). The old fault stored a word and what it was corrected to as if one followed the other.
     */
    fun dropCorrectionPairs(db: SupportSQLiteDatabase) {
        val doomed = mutableListOf<Long>()
        db.query(
            "SELECT id, language_tag, word_a_normalized, word_b_normalized FROM user_word_bigram " +
                "WHERE language_tag IN ('en', 'cs')"
        ).use { c ->
            while (c.moveToNext()) {
                if (isCorrectionPair(c.getString(1), c.getString(2), c.getString(3))) doomed += c.getLong(0)
            }
        }
        doomed.forEach { db.execSQL("DELETE FROM user_word_bigram WHERE id = ?", arrayOf<Any>(it)) }
        // Read through and thrown out like those of version 12.
        db.execSQL(
            "DELETE FROM user_word_bigram WHERE language_tag = 'en' AND word_a_normalized = 'is' AND word_b_normalized = 'to'"
        )
    }

    /** The step to version 12. */
    fun run(db: SupportSQLiteDatabase) {
        for ((language, pairs) in listOf("en" to ENGLISH, "cs" to CZECH)) {
            for ((second, firsts) in pairs) for (first in firsts) {
                db.execSQL(
                    "DELETE FROM user_word_bigram WHERE language_tag = ? AND word_a_normalized = ? AND word_b_normalized = ?",
                    arrayOf<Any>(language, first, second)
                )
            }
        }
        for (word in WORDS) {
            db.execSQL(
                "DELETE FROM user_word_bigram WHERE language_tag = 'en' AND (word_a_normalized = ? OR word_b_normalized = ?)",
                arrayOf<Any>(word, word)
            )
            db.execSQL("DELETE FROM user_word_frequency WHERE language_tag = 'en' AND word_normalized = ?", arrayOf<Any>(word))
            // The search table first: it reads the row it forgets, and its triggers rest during a migration.
            db.execSQL(
                "DELETE FROM learned_words_fts WHERE rowid IN " +
                    "(SELECT id FROM learned_words WHERE language_tag = 'en' AND word_normalized = ?)",
                arrayOf<Any>(word)
            )
            db.execSQL("DELETE FROM learned_words WHERE language_tag = 'en' AND word_normalized = ?", arrayOf<Any>(word))
        }
    }
}
