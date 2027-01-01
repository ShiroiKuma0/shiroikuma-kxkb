package com.urik.keyboard.data.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Versions 12 and 13 delete the pairs 白い熊 threw out, and a word with its own correction; nothing else. */
@RunWith(RobolectricTestRunner::class)
class WordPairCleanupMigrationTest {
    @Test
    fun `the thrown out pairs and words go, the others stay`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "pair_cleanup_test.db"
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = JSONObject(File("schemas/com.urik.keyboard.data.database.KeyboardDatabase/11.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                entity.optJSONArray("indices")?.let { indices ->
                    for (k in 0 until indices.length()) {
                        db.execSQL(indices.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
                entity.optJSONArray("contentSyncTriggers")?.let { triggers ->
                    for (k in 0 until triggers.length()) db.execSQL(triggers.getString(k))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            fun pair(language: String, a: String, b: String) = db.execSQL(
                "INSERT INTO user_word_bigram (language_tag, word_a_normalized, word_b_normalized, frequency, last_used) " +
                    "VALUES ('$language', '$a', '$b', 3, 1)"
            )
            listOf("need no", "and and", "i went", "nsa the", "of nsa", "need to", "to no", "is to", "we me", "it''s its", "it in", "no to", "me the").forEach {
                pair("en", it.substringBefore(' '), it.substringAfter(' '))
            }
            listOf("tak hi", "tak jo", "need no", "tak tam", "ti to", "že za").forEach { pair("cs", it.substringBefore(' '), it.substringAfter(' ')) }
            listOf("nsa", "need").forEach {
                db.execSQL("INSERT INTO user_word_frequency (language_tag, word_normalized, frequency, last_used) VALUES ('en', '$it', 3, 1)")
            }
            listOf("hhiuld", "kxkb").forEach {
                db.execSQL(
                    "INSERT INTO learned_words (word, word_normalized, language_tag, frequency, source, character_count, created_at, last_used) " +
                        "VALUES ('$it', '$it', 'en', 1, 'USER_TYPED', 6, 1, 1)"
                )
            }
            db.version = 11
        }

        val migrated = KeyboardDatabase.openFile(context, name, null)
        try {
            val left = migrated.userWordBigramDao().getAll().map { "${it.languageTag} ${it.wordANormalized} ${it.wordBNormalized}" }
            assertEquals(setOf("en need to", "en it in", "en no to", "en me the", "cs tak jo", "cs need no", "cs ti to"), left.toSet())
            fun count(sql: String) = migrated.openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getInt(0) }
            assertEquals(1, count("SELECT COUNT(*) FROM user_word_frequency"))
            assertEquals(1, count("SELECT COUNT(*) FROM learned_words"))
            // Version 14: the table of spellings, whose schema Room checks on opening.
            migrated.wordCasingDao().put("en", "polish", "to", "polish", 1, 1)
            migrated.wordCasingDao().put("en", "polish", "to", "Polish", 1, 1)
            migrated.wordCasingDao().put("en", "polish", "to", "polish", 2, 2)
            assertEquals(setOf("Polish" to 1, "polish" to 2), migrated.wordCasingDao().getAll().map { it.surface to it.count }.toSet())
            assertEquals(0, count("SELECT COUNT(*) FROM learned_words_fts WHERE learned_words_fts MATCH 'hhiuld'"))
            assertEquals(1, count("SELECT COUNT(*) FROM learned_words_fts WHERE learned_words_fts MATCH 'kxkb'"))
        } finally {
            migrated.close()
        }
    }
}
