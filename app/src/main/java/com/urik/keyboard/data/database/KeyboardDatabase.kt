package com.urik.keyboard.data.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LearnedWord::class,
        LearnedWordFts::class,
        ClipboardItem::class,
        CustomKeyMapping::class,
        UserWordFrequency::class,
        UserWordBigram::class,
        UserKanjiFrequency::class,
        UserDictionaryEntry::class,
        VoiceUtterance::class,
        VoiceWordEvent::class,
        WordCorrection::class,
        WordCasing::class
    ],
    version = 14,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 2, to = 3)
    ]
)
abstract class KeyboardDatabase : RoomDatabase() {
    abstract fun learnedWordDao(): LearnedWordDao

    abstract fun clipboardDao(): ClipboardDao

    abstract fun customKeyMappingDao(): CustomKeyMappingDao

    abstract fun userWordFrequencyDao(): UserWordFrequencyDao

    abstract fun userWordBigramDao(): UserWordBigramDao

    abstract fun userKanjiFrequencyDao(): UserKanjiFrequencyDao

    abstract fun userDictionaryDao(): UserDictionaryDao

    abstract fun voiceCorpusDao(): VoiceCorpusDao

    abstract fun wordCorrectionDao(): WordCorrectionDao

    abstract fun wordCasingDao(): WordCasingDao

    companion object {
        const val DATABASE_NAME = "keyboard_database"

        @Volatile private var instance: KeyboardDatabase? = null

        @Volatile private var isEncrypted: Boolean? = null

        private val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                    DELETE FROM learned_words
                    WHERE id NOT IN (
                        SELECT id FROM (
                            SELECT id,
                                   ROW_NUMBER() OVER (
                                       PARTITION BY language_tag, word_normalized
                                       ORDER BY frequency DESC, last_used DESC
                                   ) as rn
                            FROM learned_words
                        ) WHERE rn = 1
                    )
                        """.trimIndent()
                    )

                    db.execSQL("DROP INDEX IF EXISTS idx_prefix_suggestions")
                    db.execSQL("DROP INDEX IF EXISTS idx_exact_lookup")
                    db.execSQL("DROP INDEX IF EXISTS idx_learned_words_normalized")
                    db.execSQL("DROP INDEX IF EXISTS idx_learned_words_language_frequency")

                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS " +
                            "idx_exact_lookup ON learned_words(language_tag, word_normalized)"
                    )

                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS " +
                            "idx_frequency_recent ON learned_words(language_tag, frequency, last_used)"
                    )

                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_cleanup ON learned_words(frequency, last_used)")
                }
            }

        private val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS custom_key_mappings (
                            base_key TEXT NOT NULL PRIMARY KEY,
                            custom_symbol TEXT NOT NULL,
                            created_at INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                }
            }

        private val MIGRATION_4_5 =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS user_word_frequency (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            language_tag TEXT NOT NULL,
                            word_normalized TEXT NOT NULL,
                            frequency INTEGER NOT NULL,
                            last_used INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )

                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS " +
                            "idx_user_freq_lookup ON user_word_frequency(language_tag, word_normalized)"
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS " +
                            "idx_user_freq_ranking ON user_word_frequency(language_tag, frequency)"
                    )

                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO user_word_frequency (language_tag, word_normalized, frequency, last_used)
                        SELECT language_tag, word_normalized, frequency, last_used
                        FROM learned_words
                        """.trimIndent()
                    )
                }
            }

        private val MIGRATION_5_6 =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS user_word_bigram (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            language_tag TEXT NOT NULL,
                            word_a_normalized TEXT NOT NULL,
                            word_b_normalized TEXT NOT NULL,
                            frequency INTEGER NOT NULL,
                            last_used INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )

                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS " +
                            "idx_bigram_lookup ON user_word_bigram(language_tag, word_a_normalized, word_b_normalized)"
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS " +
                            "idx_bigram_predictions ON user_word_bigram(language_tag, word_a_normalized, frequency)"
                    )
                }
            }

        /**
         * Drops and recreates `clipboard_items` to change `content_hash` from INTEGER to TEXT
         * (SHA-256 hex). Existing clipboard history is cleared — clipboard is ephemeral by design
         * (TTL'd, max 100, never synced).
         */
        private val MIGRATION_6_7 =
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("DROP INDEX IF EXISTS idx_clipboard_content_hash")
                    db.execSQL("DROP INDEX IF EXISTS idx_clipboard_timestamp")
                    db.execSQL("DROP INDEX IF EXISTS idx_clipboard_pinned")
                    db.execSQL("DROP TABLE IF EXISTS clipboard_items")
                    db.execSQL(
                        """
                        CREATE TABLE clipboard_items (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            content TEXT NOT NULL,
                            content_hash TEXT NOT NULL,
                            timestamp INTEGER NOT NULL,
                            is_pinned INTEGER NOT NULL DEFAULT 0
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE UNIQUE INDEX idx_clipboard_content_hash ON clipboard_items(content_hash)")
                    db.execSQL("CREATE INDEX idx_clipboard_timestamp ON clipboard_items(timestamp)")
                    db.execSQL("CREATE INDEX idx_clipboard_pinned ON clipboard_items(is_pinned, timestamp)")
                }
            }

        private val MIGRATION_7_8 =
            object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS user_kanji_frequency (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            reading TEXT NOT NULL,
                            surface TEXT NOT NULL,
                            frequency INTEGER NOT NULL,
                            last_used INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS " +
                            "idx_kanji_freq_lookup ON user_kanji_frequency(reading, surface)"
                    )
                }
            }

        /**
         * Adds the unified `user_dictionary` table (words + shortcuts + Japanese reading→surface) and carries
         * the existing Japanese-only `user_kanji_frequency` registrations across so nothing the user already
         * taught is lost. `user_kanji_frequency` itself is left in place (still read by the legacy converter
         * until the Japanese path is fully folded into the new store).
         */
        private val MIGRATION_8_9 =
            object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS user_dictionary (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            language_tag TEXT NOT NULL,
                            kind TEXT NOT NULL,
                            match_key TEXT NOT NULL,
                            value TEXT NOT NULL,
                            frequency INTEGER NOT NULL,
                            added_at INTEGER NOT NULL,
                            last_used INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS idx_user_dict_unique " +
                            "ON user_dictionary(language_tag, kind, match_key, value)"
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS idx_user_dict_lang ON user_dictionary(language_tag, kind)"
                    )
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO user_dictionary
                            (language_tag, kind, match_key, value, frequency, added_at, last_used)
                        SELECT 'ja', 'japanese', reading, surface, frequency, last_used, last_used
                        FROM user_kanji_frequency
                        """.trimIndent()
                    )
                }
            }

        /**
         * Adds the voice corpus: `voice_utterance` (one row per kept dictation chunk, its recording on disk)
         * and `voice_word_event` (each correction / confirmation of a dictated word). New tables only — no
         * existing row is touched.
         */
        private val MIGRATION_9_10 =
            object : Migration(9, 10) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS voice_utterance (
                            id TEXT PRIMARY KEY NOT NULL,
                            language_tag TEXT NOT NULL,
                            recognized_text TEXT NOT NULL,
                            final_text TEXT NOT NULL,
                            clip_file TEXT,
                            sample_count INTEGER NOT NULL,
                            created_at INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS voice_word_event (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            utterance_id TEXT NOT NULL,
                            language_tag TEXT NOT NULL,
                            word_index INTEGER NOT NULL,
                            recognized TEXT NOT NULL,
                            corrected TEXT NOT NULL,
                            kind TEXT NOT NULL,
                            confidence REAL,
                            reason TEXT,
                            created_at INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS idx_voice_event_recognized " +
                            "ON voice_word_event(language_tag, recognized)"
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS idx_voice_event_utterance ON voice_word_event(utterance_id)"
                    )
                }
            }

        /** Adds `word_correction` — what was corrected, and beside which word. A new table only. */
        private val MIGRATION_10_11 =
            object : Migration(10, 11) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS word_correction (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            language_tag TEXT NOT NULL,
                            side TEXT NOT NULL,
                            context_word TEXT NOT NULL,
                            wrong_word TEXT NOT NULL,
                            right_word TEXT NOT NULL,
                            count INTEGER NOT NULL,
                            last_used INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS idx_correction_lookup ON word_correction" +
                            "(language_tag, side, context_word, wrong_word, right_word)"
                    )
                }
            }

        /** No new tables: the learned pairs 白い熊 threw out are deleted, once. */
        private val MIGRATION_11_12 =
            object : Migration(11, 12) {
                override fun migrate(db: SupportSQLiteDatabase) = WordPairCleanup.run(db)
            }

        /** No new tables: a word and its correction, stored as if they followed each other, are deleted, once. */
        private val MIGRATION_12_13 =
            object : Migration(12, 13) {
                override fun migrate(db: SupportSQLiteDatabase) = WordPairCleanup.dropCorrectionPairs(db)
            }

        /** Adds `word_casing` — which spelling of a word was written after which word. A new table only. */
        private val MIGRATION_13_14 =
            object : Migration(13, 14) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS word_casing (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            language_tag TEXT NOT NULL,
                            word TEXT NOT NULL,
                            context_word TEXT NOT NULL,
                            surface TEXT NOT NULL,
                            count INTEGER NOT NULL,
                            last_used INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS idx_casing_lookup ON word_casing" +
                            "(language_tag, word, context_word, surface)"
                    )
                }
            }

        /**
         * @param passphrase SQLCipher key from Android Keystore, or null for unencrypted
         * @throws IllegalStateException if encryption mode changes between calls
         */
        fun getInstance(context: Context, passphrase: ByteArray? = null): KeyboardDatabase =
            instance ?: synchronized(this) {
                instance?.let {
                    check(isEncrypted == (passphrase != null)) {
                        val mode = if (isEncrypted == true) "encryption" else "no encryption"
                        "Encryption mode mismatch: Database instance already created with $mode"
                    }
                    return it
                }

                isEncrypted = passphrase != null

                val builder =
                    Room
                        .databaseBuilder(
                            context.applicationContext,
                            KeyboardDatabase::class.java,
                            DATABASE_NAME
                        ).addMigrations(
                            MIGRATION_1_2,
                            MIGRATION_3_4,
                            MIGRATION_4_5,
                            MIGRATION_5_6,
                            MIGRATION_6_7,
                            MIGRATION_7_8,
                            MIGRATION_8_9,
                            MIGRATION_9_10,
                            MIGRATION_10_11,
                            MIGRATION_11_12,
                            MIGRATION_12_13,
                            MIGRATION_13_14
                        )
                        .addCallback(
                            object : Callback() {
                                override fun onOpen(db: SupportSQLiteDatabase) {
                                    db.query("PRAGMA journal_mode=WAL").close()
                                    db.query("PRAGMA synchronous=NORMAL").close()
                                }
                            }
                        )

                // Both factories set a corrupt file ASIDE instead of deleting it — the libraries' own default.
                builder.openHelperFactory(
                    if (passphrase != null) {
                        DatabaseFiles.SafeEncryptedOpenHelperFactory(passphrase)
                    } else {
                        DatabaseFiles.SafePlainOpenHelperFactory()
                    }
                )

                builder
                    .build()
                    .also { instance = it }
            }

        /**
         * A SECOND Room instance on any database file in the app's database directory — a set-aside copy —
         * with this schema's migrations and the same never-delete open helpers. Not cached; the caller closes it.
         */
        fun openFile(context: Context, fileName: String, passphrase: ByteArray?): KeyboardDatabase =
            Room
                .databaseBuilder(context.applicationContext, KeyboardDatabase::class.java, fileName)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14
                )
                .openHelperFactory(
                    if (passphrase != null) {
                        DatabaseFiles.SafeEncryptedOpenHelperFactory(passphrase)
                    } else {
                        DatabaseFiles.SafePlainOpenHelperFactory()
                    }
                )
                .build()

        internal fun resetInstance() {
            synchronized(this) {
                instance?.close()
                instance = null
                isEncrypted = null
            }
        }
    }
}
