package com.urik.keyboard.service

import android.content.Context
import com.urik.keyboard.R
import com.urik.keyboard.data.VoiceCaptureStore
import com.urik.keyboard.data.BfuLayoutPrefs
import com.urik.keyboard.data.CustomLayoutStore
import com.urik.keyboard.data.LayoutEntry
import com.urik.keyboard.data.LayoutRegistry
import com.urik.keyboard.data.VoiceCorpusBackup
import com.urik.keyboard.data.database.CustomKeyMapping
import com.urik.keyboard.data.database.CustomKeyMappingDao
import com.urik.keyboard.data.database.DatabaseAvailability
import com.urik.keyboard.data.database.DatabaseUnavailableException
import com.urik.keyboard.data.database.LearnedWord
import com.urik.keyboard.data.database.LearnedWordDao
import com.urik.keyboard.data.database.UserDictionaryDao
import com.urik.keyboard.data.database.UserWordBigramDao
import com.urik.keyboard.data.database.UserWordFrequencyDao
import com.urik.keyboard.data.database.WordSource
import com.urik.keyboard.settings.SettingsRepository
import com.urik.keyboard.utils.ErrorLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * One independently selectable section of a backup. Each part maps to a single JSON file inside the export
 * ZIP. [labelRes] is the user-facing name; [fileName] is the entry name in the archive; [defaultSelected]
 * controls whether its checkbox starts ticked.
 */
enum class BackupPart(val id: String, val fileName: String, val labelRes: Int, val defaultSelected: Boolean = true) {
    APPEARANCE("appearance", "appearance.json", R.string.backup_part_appearance),
    SETTINGS("settings", "settings.json", R.string.backup_part_settings),
    LAYOUTS("layouts", "layouts.json", R.string.backup_part_layouts),
    USER_DICTIONARY("user_dictionary", "user_dictionary.json", R.string.backup_part_user_dictionary),
    LEARNED_WORDS("learned_words", "learned_words.json", R.string.backup_part_learned_words),
    // Next-word statistics rebuild themselves from ordinary typing — nothing authored is lost by
    // leaving them out, so this is the one part that starts unticked (here and on the automation wire).
    NEXT_WORD("next_word", "next_word.json", R.string.backup_part_next_word, defaultSelected = false),
    BLACKLIST("blacklist", "blacklist.json", R.string.backup_part_blacklist),
    PER_APP("per_app", "per_app.json", R.string.backup_part_per_app),
    // The dictation recordings and what you corrected in them — selected by default (白い熊, 2026-10-04): the
    // corpus is irreplaceable training material, so a default backup must carry it, however large.
    VOICE_CORPUS("voice_corpus", "voice_corpus.json", R.string.backup_part_voice_corpus),
    // The walk-capture inbox: recordings waiting to be reviewed, with their rows (白い熊, 2026-12-17: “Yes, as
    // a separate category.”). Audio, and possibly hours of it, so it starts unticked.
    WALK_CAPTURE("walk_capture", "walk_capture.json", R.string.backup_part_walk_capture, defaultSelected = false);

    companion object {
        fun fromId(id: String): BackupPart? = entries.firstOrNull { it.id == id }
    }
}

/** Outcome of an export/import: a human line per part that succeeded, plus any per-part error labels. */
data class BackupResult(val lines: List<String>, val errors: List<String>) {
    val ok: Boolean get() = errors.isEmpty()
}

/**
 * Thrown out of [BackupManager.export] when the caller's cancel flag went up between two entries — the one
 * failure that is not an error. The partial file is deleted like any other failure, so a cancelled export
 * leaves the backup directory exactly as it found it.
 */
class BackupCancelledException : Exception("cancelled")

/**
 * The modular export/import engine. An export is a single ZIP — one JSON file per selected [BackupPart] plus
 * a `manifest.json`. Import reads the ZIP and applies each selected part that is present, **merging** per row
 * (insert-or-replace / additive) rather than wiping, so a restore never destroys data a part didn't cover and
 * re-importing the same file is idempotent. Each part is isolated: one failing part is reported but never
 * aborts the others. All I/O runs off the main thread.
 *
 * Runs only when the device is unlocked (the Settings UI that drives it is post-unlock), so the
 * credential-protected stores it touches are available.
 *
 * The Room-backed parts (user dictionary, learned words, next-word pairs) are REFUSED — reported as failed, no
 * entry written — while the injected database is the in-memory stand-in ([DatabaseAvailability]). The stand-in
 * reads as empty, and an export taken against it is a valid-looking archive with no words in it (2026-09-03);
 * an import into it would vanish with the process. The export line then says the part failed instead.
 */
@Singleton
class BackupManager
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val customKeyMappingDao: CustomKeyMappingDao,
    private val userDictionaryDao: UserDictionaryDao,
    private val learnedWordDao: LearnedWordDao,
    private val userWordFrequencyDao: UserWordFrequencyDao,
    private val userWordBigramDao: UserWordBigramDao,
    private val blacklistRepository: BlacklistRepository
) {
    private var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    /**
     * The voice-corpus part (rows + streamed recordings). Field-injected, so the hand-built engines — the
     * set-aside recovery's source, the tests — need not provide it; without it the part reports as failed.
     */
    @Inject
    lateinit var voiceCorpusBackup: VoiceCorpusBackup

    /** The corrections go with the word pairs they shape. Null in the hand-built engines that have none. */
    @Inject
    @JvmField
    var wordCorrectionDao: com.urik.keyboard.data.database.WordCorrectionDao? = null

    /** So do the spellings written after each word; the repository re-reads them after an import. */
    @Inject
    @JvmField
    var wordCasingDao: com.urik.keyboard.data.database.WordCasingDao? = null

    @Inject
    @JvmField
    var wordCasingRepository: com.urik.keyboard.data.WordCasingRepository? = null

    private val corpusAvailable: Boolean get() = ::voiceCorpusBackup.isInitialized

    /**
     * Write the selected [parts] to [out] as a backup ZIP. [appVersion] is recorded in the manifest.
     *
     * [onProgress] is invoked after each part is written, with `(done, total, part label)` — the headless
     * automation path ([com.urik.keyboard.automation.StateExportReceiver]) turns those into real-count progress
     * broadcasts. The UI panel and the receiver are the two thin callers of this one engine.
     *
     * [isCancelled] is polled at every entry boundary; when it goes up the write unwinds with a
     * [BackupCancelledException] rather than being interrupted mid-`write()`.
     */
    suspend fun export(
        parts: Set<BackupPart>,
        out: OutputStream,
        appVersion: String,
        onProgress: ((done: Int, total: Int, partLabel: String) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): BackupResult =
        withContext(ioDispatcher) {
            val lines = mutableListOf<String>()
            val errors = mutableListOf<String>()
            val included = mutableListOf<String>()
            val total = BackupPart.entries.count { it in parts }
            var done = 0
            ZipOutputStream(out).use { zip ->
                for (part in BackupPart.entries) {
                    if (part !in parts) continue
                    if (isCancelled?.invoke() == true) throw BackupCancelledException()
                    try {
                        val count = if (part == BackupPart.VOICE_CORPUS) {
                            requireRealDatabase()
                            check(corpusAvailable) { "voice corpus not wired" }
                            voiceCorpusBackup.export(zip, part.fileName)
                        } else if (part == BackupPart.WALK_CAPTURE) {
                            exportWalkCapture(zip, part.fileName, isCancelled)
                        } else {
                            val (payload, n) = exportPart(part)
                            zip.putNextEntry(ZipEntry(part.fileName))
                            zip.write(payload.toString().toByteArray(Charsets.UTF_8))
                            zip.closeEntry()
                            n
                        }
                        included.add(part.id)
                        lines.add(label(part, count))
                    } catch (e: Exception) {
                        logPart("export", part, e)
                        errors.add(context.getString(part.labelRes))
                    }
                    done++
                    onProgress?.invoke(done, total, context.getString(part.labelRes))
                }
                if (isCancelled?.invoke() == true) throw BackupCancelledException()
                val manifest = JSONObject()
                    .put("format", FORMAT)
                    .put("version", FORMAT_VERSION)
                    .put("app", context.packageName)
                    .put("appVersion", appVersion)
                    .put("createdAt", System.currentTimeMillis())
                    .put("parts", JSONArray(included))
                zip.putNextEntry(ZipEntry(MANIFEST))
                zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            BackupResult(lines, errors)
        }

    /**
     * Write the selected [parts] into [dir] as one backup ZIP named [fileName], through a `<name>.part` temp
     * file that is renamed to its final name only once the archive is complete. Any failure — a cancel
     * ([isCancelled]) included — deletes the partial in the same `finally`, so the backup directory is left
     * exactly as it was found: no short archive, no stray `.part`. Returns the finished file and its result.
     *
     * Both callers go through here: the Export/import page and the headless automation receiver.
     */
    suspend fun exportToDirectory(
        parts: Set<BackupPart>,
        dir: File,
        appVersion: String,
        fileName: String = exportFileName(),
        onProgress: ((done: Int, total: Int, partLabel: String) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): Pair<File, BackupResult> = withContext(ioDispatcher) {
        val target = File(dir, fileName)
        val partial = File(dir, fileName + PART_SUFFIX)
        try {
            val result = partial.outputStream().use { export(parts, it, appVersion, onProgress, isCancelled) }
            if (!partial.renameTo(target)) throw IOException("cannot rename ${partial.name} to ${target.name}")
            target to result
        } finally {
            // A no-op after a successful rename; the whole point of the `.part` name on every other path.
            partial.delete()
        }
    }

    /** Read a backup ZIP from [input] and apply the selected [parts] that it contains. */
    suspend fun import(parts: Set<BackupPart>, input: InputStream): BackupResult = withContext(ioDispatcher) {
        // Recordings stream straight into the corpus as they are met (never read as text) — only when that
        // part is selected and can actually be stored.
        val takeClips = BackupPart.VOICE_CORPUS in parts && corpusAvailable && DatabaseAvailability.isReal
        val takeWalk = BackupPart.WALK_CAPTURE in parts
        val walk = VoiceCaptureStore(context)
        val files = readZip(input) { name, data ->
            if (name.startsWith(WALK_PREFIX)) {
                if (takeWalk) walk.restoreClip(name.removePrefix(WALK_PREFIX), data)
            } else if (takeClips) {
                voiceCorpusBackup.importClip(name, data)
            }
        }
        val lines = mutableListOf<String>()
        val errors = mutableListOf<String>()
        for (part in BackupPart.entries) {
            if (part !in parts) continue
            val raw = files[part.fileName] ?: continue
            try {
                val count = importPart(part, JSONObject(raw))
                lines.add(label(part, count))
            } catch (e: Exception) {
                logPart("import", part, e)
                errors.add(context.getString(part.labelRes))
            }
        }
        LayoutRegistry.invalidate()
        BackupResult(lines, errors)
    }

    /** The parts a backup ZIP actually contains, per its manifest (for showing/pre-ticking on import). */
    suspend fun partsInBackup(input: InputStream): Set<BackupPart> = withContext(ioDispatcher) {
        val files = readZip(input)
        val manifest = files[MANIFEST]?.let { runCatching { JSONObject(it) }.getOrNull() }
        val ids = manifest?.optJSONArray("parts")
        if (ids != null) {
            (0 until ids.length()).mapNotNull { BackupPart.fromId(ids.optString(it)) }.toSet()
        } else {
            // No manifest (or unreadable): fall back to whichever part files are present.
            BackupPart.entries.filter { files.containsKey(it.fileName) }.toSet()
        }
    }

    // ---- per-part export ------------------------------------------------------------------------------

    private suspend fun exportPart(part: BackupPart): Pair<JSONObject, Int> = when (part) {
        BackupPart.APPEARANCE -> {
            val raw = settingsRepository.exportRawBackupValues(
                setOf(SettingsRepository.RAW_KEY_PER_GEOMETRY_LOOK, SettingsRepository.RAW_KEY_LIBRARY_LOOK)
            )
            // The colour roles of the app's own pages and the arrangement of the UI page (section order,
            // which sections are open) live in device-protected preferences, outside DataStore.
            val chrome = JSONObject()
            com.urik.keyboard.chrome.ChromeColors.prefs(context)?.all?.forEach { (k, v) ->
                if (v is Int || v is String) chrome.put(k, v)
            }
            JSONObject().put("raw", JSONObject(raw)).put("chrome", chrome) to raw.size
        }

        BackupPart.SETTINGS -> {
            val prefs = settingsRepository.exportPreferences().getOrDefault(emptyMap())
            // The key mappings live in the database; from the stand-in they would read as none.
            val mappings = if (DatabaseAvailability.isReal) customKeyMappingDao.getAllMappings() else emptyList()
            val raw = settingsRepository.exportRawBackupValues(
                setOf(
                    SettingsRepository.RAW_KEY_CUSTOM_SUGGESTIONS,
                    SettingsRepository.RAW_KEY_CUSTOM_SUGGESTIONS_BY_LANG
                )
            )
            val mappingsArr = JSONArray()
            mappings.forEach { m ->
                mappingsArr.put(JSONObject().put("baseKey", m.baseKey).put("customSymbol", m.customSymbol))
            }
            JSONObject()
                .put("preferences", JSONObject(prefs))
                .apply { if (DatabaseAvailability.isReal) put("customKeyMappings", mappingsArr) }
                .put("raw", JSONObject(raw)) to prefs.size
        }

        BackupPart.LAYOUTS -> {
            val entries = CustomLayoutStore.customEntries(context)
            val arr = JSONArray()
            entries.forEach { e ->
                val text = CustomLayoutStore.customLayoutText(context, e.id) ?: return@forEach
                arr.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("lang", e.lang)
                        .put("name", e.name)
                        .put("kind", e.kind)
                        .put("width", e.width)
                        .apply { e.derivedFrom?.let { put("derivedFrom", it) } }
                        .put("json", text)
                )
            }
            val raw = settingsRepository.exportRawBackupValues(
                setOf(
                    SettingsRepository.RAW_KEY_ACTIVE_LAYOUT_BY_LANGUAGE,
                    SettingsRepository.RAW_KEY_VISIBLE_LAYOUTS_BY_LANGUAGE,
                    SettingsRepository.RAW_KEY_VISIBLE_LAYOUTS_FOLDED_BY_LANGUAGE
                )
            )
            JSONObject()
                .put("customLayouts", arr)
                .put("stockNames", JSONObject(CustomLayoutStore.stockNameOverrides(context)))
                // The lock-screen (BFU) layout pick lives in device-protected prefs, outside DataStore —
                // carried here so a restore doesn't silently drop it back to the default.
                .put("bfuLayout", BfuLayoutPrefs.layoutId(context))
                .put("bfuLayoutFolded", BfuLayoutPrefs.foldedLayoutId(context))
                .put("bfuLayoutSemi", BfuLayoutPrefs.semiLayoutId(context))
                .put("raw", JSONObject(raw)) to arr.length()
        }

        BackupPart.USER_DICTIONARY -> {
            requireRealDatabase()
            val rows = userDictionaryDao.getAll()
            val arr = JSONArray()
            rows.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("languageTag", r.languageTag)
                        .put("kind", r.kind)
                        .put("matchKey", r.matchKey)
                        .put("value", r.value)
                        .put("frequency", r.frequency)
                        .put("addedAt", r.addedAt)
                        .put("lastUsed", r.lastUsed)
                )
            }
            JSONObject().put("entries", arr) to arr.length()
        }

        BackupPart.LEARNED_WORDS -> {
            requireRealDatabase()
            val words = learnedWordDao.getAllLearnedWords()
            val wordsArr = JSONArray()
            words.forEach { w ->
                wordsArr.put(
                    JSONObject()
                        .put("word", w.word)
                        .put("wordNormalized", w.wordNormalized)
                        .put("languageTag", w.languageTag)
                        .put("frequency", w.frequency)
                        .put("source", w.source.name)
                        .put("createdAt", w.createdAt)
                        .put("lastUsed", w.lastUsed)
                )
            }
            val freqArr = JSONArray()
            userWordFrequencyDao.getAll().forEach { f ->
                freqArr.put(
                    JSONObject()
                        .put("languageTag", f.languageTag)
                        .put("wordNormalized", f.wordNormalized)
                        .put("frequency", f.frequency)
                        .put("lastUsed", f.lastUsed)
                )
            }
            JSONObject().put("words", wordsArr).put("frequencies", freqArr) to wordsArr.length()
        }

        BackupPart.NEXT_WORD -> {
            requireRealDatabase()
            val arr = JSONArray()
            userWordBigramDao.getAll().forEach { b ->
                arr.put(
                    JSONObject()
                        .put("languageTag", b.languageTag)
                        .put("wordA", b.wordANormalized)
                        .put("wordB", b.wordBNormalized)
                        .put("frequency", b.frequency)
                        .put("lastUsed", b.lastUsed)
                )
            }
            val corrections = JSONArray()
            wordCorrectionDao?.getAll()?.forEach { c ->
                corrections.put(
                    JSONObject()
                        .put("languageTag", c.languageTag)
                        .put("side", c.side)
                        .put("context", c.contextWord)
                        .put("wrong", c.wrong)
                        .put("right", c.right)
                        .put("count", c.count)
                        .put("lastUsed", c.lastUsed)
                )
            }
            val casings = JSONArray()
            wordCasingDao?.getAll()?.forEach { c ->
                casings.put(
                    JSONObject()
                        .put("languageTag", c.languageTag)
                        .put("word", c.word)
                        .put("context", c.contextWord)
                        .put("surface", c.surface)
                        .put("count", c.count)
                        .put("lastUsed", c.lastUsed)
                )
            }
            JSONObject().put("bigrams", arr).put("corrections", corrections).put("casings", casings) to arr.length()
        }

        BackupPart.BLACKLIST -> {
            val words = blacklistRepository.getAll()
            JSONObject().put("words", JSONArray(words.toList())) to words.size
        }

        // Streamed by the export loop itself (binary recordings), never through a JSON payload.
        BackupPart.VOICE_CORPUS -> error("the voice corpus is written by export() directly")
        BackupPart.WALK_CAPTURE -> error("the walk capture is written by export() directly")

        BackupPart.PER_APP -> {
            val raw = settingsRepository.exportRawBackupValues(
                setOf(
                    SettingsRepository.RAW_KEY_PER_APP_LAYOUT_LANGUAGES,
                    // The per-(app · fold-state · orientation) layout bindings live alongside the
                    // geometry-less language memory — both are "what this app types in".
                    SettingsRepository.RAW_KEY_PER_APP_LAYOUT_BINDINGS,
                    // …and the board each fold state falls back to where an app has none of its own.
                    SettingsRepository.RAW_KEY_GEOMETRY_LAYOUTS
                )
            )
            JSONObject().put("raw", JSONObject(raw)) to raw.size
        }
    }

    // ---- per-part import ------------------------------------------------------------------------------

    private suspend fun importPart(part: BackupPart, json: JSONObject): Int = when (part) {
        BackupPart.APPEARANCE -> {
            val raw = json.optJSONObject("raw").toStringMap()
            settingsRepository.importRawBackupValues(raw)
            json.optJSONObject("chrome")?.let { chrome ->
                // commit(), not apply(): a sister app force-stops this one the moment an import reports success.
                com.urik.keyboard.chrome.ChromeColors.prefs(context)?.edit()?.apply {
                    clear()
                    chrome.keys().forEach { k ->
                        when (val v = chrome.opt(k)) {
                            is Int -> putInt(k, v)
                            is Long -> putInt(k, v.toInt())
                            is String -> putString(k, v)
                        }
                    }
                    commit()
                }
                com.urik.keyboard.chrome.ChromeColors.load(context)
            }
            raw.size
        }

        BackupPart.SETTINGS -> {
            json.optJSONObject("preferences")?.toStringMap()?.let { settingsRepository.importPreferences(it) }
            val mappings = json.optJSONArray("customKeyMappings")
            var n = 0
            if (mappings != null && DatabaseAvailability.isReal) {
                for (i in 0 until mappings.length()) {
                    val o = mappings.getJSONObject(i)
                    val baseKey = o.optString("baseKey")
                    val symbol = o.optString("customSymbol")
                    if (baseKey.isNotBlank() && symbol.isNotBlank()) {
                        customKeyMappingDao.upsertMapping(CustomKeyMapping(baseKey = baseKey, customSymbol = symbol))
                        n++
                    }
                }
            }
            settingsRepository.importRawBackupValues(json.optJSONObject("raw").toStringMap())
            (json.optJSONObject("preferences")?.length() ?: 0) + n
        }

        BackupPart.LAYOUTS -> {
            val arr = json.optJSONArray("customLayouts")
            var n = 0
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val layoutJson = runCatching { JSONObject(o.getString("json")) }.getOrNull() ?: continue
                    val entry = LayoutEntry(
                        id = o.getString("id"),
                        lang = o.getString("lang"),
                        name = o.optString("name", o.getString("id")),
                        kind = o.optString("kind", ""),
                        width = o.optString("width", ""),
                        derivedFrom = o.optString("derivedFrom", "").takeIf { it.isNotEmpty() }
                    )
                    CustomLayoutStore.saveLayout(context, entry, layoutJson)
                    n++
                }
            }
            json.optJSONObject("stockNames")?.let { names ->
                names.keys().forEach { id -> CustomLayoutStore.setStockName(context, id, names.optString(id)) }
            }
            json.optString("bfuLayout").takeIf { it.isNotBlank() }?.let { BfuLayoutPrefs.setLayoutId(context, it) }
            json.optString("bfuLayoutFolded").takeIf { it.isNotBlank() }?.let { BfuLayoutPrefs.setFoldedLayoutId(context, it) }
            json.optString("bfuLayoutSemi").takeIf { it.isNotBlank() }?.let { BfuLayoutPrefs.setSemiLayoutId(context, it) }
            settingsRepository.importRawBackupValues(json.optJSONObject("raw").toStringMap())
            n
        }

        BackupPart.USER_DICTIONARY -> {
            requireRealDatabase()
            val arr = json.optJSONArray("entries") ?: JSONArray()
            val now = System.currentTimeMillis()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                userDictionaryDao.importRow(
                    languageTag = o.getString("languageTag"),
                    kind = o.getString("kind"),
                    matchKey = o.getString("matchKey"),
                    value = o.getString("value"),
                    frequency = o.optInt("frequency", 1),
                    addedAt = o.optLong("addedAt", now),
                    lastUsed = o.optLong("lastUsed", now)
                )
            }
            arr.length()
        }

        BackupPart.LEARNED_WORDS -> {
            requireRealDatabase()
            val words = json.optJSONArray("words") ?: JSONArray()
            for (i in 0 until words.length()) {
                val o = words.getJSONObject(i)
                val word = o.getString("word")
                val source = runCatching { WordSource.valueOf(o.optString("source")) }.getOrDefault(WordSource.IMPORTED)
                learnedWordDao.importWordWithMerge(
                    LearnedWord.create(
                        word = word,
                        wordNormalized = o.getString("wordNormalized"),
                        languageTag = o.getString("languageTag"),
                        frequency = o.optInt("frequency", 1),
                        source = source,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        lastUsed = o.optLong("lastUsed", System.currentTimeMillis())
                    )
                )
            }
            val freqs = json.optJSONArray("frequencies") ?: JSONArray()
            for (i in 0 until freqs.length()) {
                val o = freqs.getJSONObject(i)
                userWordFrequencyDao.importRow(
                    languageTag = o.getString("languageTag"),
                    wordNormalized = o.getString("wordNormalized"),
                    frequency = o.optInt("frequency", 1),
                    lastUsed = o.optLong("lastUsed", System.currentTimeMillis())
                )
            }
            words.length()
        }

        BackupPart.NEXT_WORD -> {
            requireRealDatabase()
            val arr = json.optJSONArray("bigrams") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                userWordBigramDao.importRow(
                    languageTag = o.getString("languageTag"),
                    wordANormalized = o.getString("wordA"),
                    wordBNormalized = o.getString("wordB"),
                    frequency = o.optInt("frequency", 1),
                    lastUsed = o.optLong("lastUsed", System.currentTimeMillis())
                )
            }
            // Absent from archives written before the corrections existed.
            val corrections = json.optJSONArray("corrections") ?: JSONArray()
            for (i in 0 until corrections.length()) {
                val o = corrections.getJSONObject(i)
                wordCorrectionDao?.put(
                    languageTag = o.getString("languageTag"),
                    side = o.getString("side"),
                    contextWord = o.getString("context"),
                    wrong = o.getString("wrong"),
                    right = o.getString("right"),
                    count = o.optInt("count", 1),
                    lastUsed = o.optLong("lastUsed", System.currentTimeMillis())
                )
            }
            val casings = json.optJSONArray("casings") ?: JSONArray()
            for (i in 0 until casings.length()) {
                val o = casings.getJSONObject(i)
                wordCasingDao?.put(
                    languageTag = o.getString("languageTag"),
                    word = o.getString("word"),
                    contextWord = o.getString("context"),
                    surface = o.getString("surface"),
                    count = o.optInt("count", 1),
                    lastUsed = o.optLong("lastUsed", System.currentTimeMillis())
                )
            }
            wordCasingRepository?.forgetLoaded()
            arr.length()
        }

        BackupPart.BLACKLIST -> {
            val arr = json.optJSONArray("words") ?: JSONArray()
            val words = (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }
            blacklistRepository.addAll(words)
            words.size
        }

        BackupPart.VOICE_CORPUS -> {
            requireRealDatabase()
            check(corpusAvailable) { "voice corpus not wired" }
            voiceCorpusBackup.importRows(json)
        }

        BackupPart.WALK_CAPTURE -> VoiceCaptureStore(context).restoreRows(json)

        BackupPart.PER_APP -> {
            val raw = json.optJSONObject("raw").toStringMap()
            settingsRepository.importRawBackupValues(raw)
            raw.size
        }
    }

    // ---- helpers --------------------------------------------------------------------------------------

    /**
     * The walk-capture part: every recording streamed in as `walk_capture/<uuid>.wav` (never read into memory),
     * then the rows — so that a restore has the recordings before it adds the rows that point at them.
     */
    private fun exportWalkCapture(zip: ZipOutputStream, fileName: String, isCancelled: (() -> Boolean)?): Int {
        val store = VoiceCaptureStore(context)
        check(store.usable) { "walk capture locked" }
        for (clip in store.backupClips()) {
            if (isCancelled?.invoke() == true) throw BackupCancelledException()
            zip.putNextEntry(ZipEntry(WALK_PREFIX + clip.name))
            clip.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        val rows = store.backupRows()
        zip.putNextEntry(ZipEntry(fileName))
        zip.write(rows.toString().toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        return rows.optJSONArray("entries")?.length() ?: 0
    }

    /** The Room-backed parts are only ever read from, or written to, the real database. */
    private fun requireRealDatabase() {
        if (!DatabaseAvailability.isReal) throw DatabaseUnavailableException(DatabaseAvailability.detail)
    }

    private fun label(part: BackupPart, count: Int): String =
        context.getString(R.string.backup_part_line, context.getString(part.labelRes), count)

    private fun logPart(op: String, part: BackupPart, e: Exception) {
        ErrorLogger.logException(
            component = "BackupManager",
            severity = ErrorLogger.Severity.HIGH,
            exception = e,
            context = mapOf("operation" to op, "part" to part.id)
        )
    }

    private fun JSONObject?.toStringMap(): Map<String, String> {
        if (this == null) return emptyMap()
        return buildMap { keys().forEach { k -> put(k, optString(k)) } }
    }

    /**
     * The archive's text entries by name. Binary recordings under [VoiceCorpusBackup.CLIP_PREFIX] are never
     * read into memory: they go to [onClip] as a stream (skipped when null).
     */
    private fun readZip(input: InputStream, onClip: ((String, InputStream) -> Unit)? = null): Map<String, String> {
        val out = mutableMapOf<String, String>()
        ZipInputStream(input).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                if (entry.isDirectory) {
                    // nothing
                } else if (entry.name.startsWith(VoiceCorpusBackup.CLIP_PREFIX) || entry.name.startsWith(WALK_PREFIX)) {
                    onClip?.invoke(entry.name, zip)
                } else {
                    out[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return out
    }

    companion object {
        const val FORMAT = "kxkb-backup"
        const val FORMAT_VERSION = 1
        const val MANIFEST = "manifest.json"
        /** Where the walk-capture recordings stand in the archive. */
        const val WALK_PREFIX = "walk_capture/"

        /**
         * Backup filenames start with this; the UI scans the export dir for the newest such file, and the
         * automation contract writes the same name. 白い熊 keeps every sister app's backups in ONE directory,
         * so the family convention is mandatory: `<english-app-name>_<yyyy-MM-dd_HH-mm-ss>.zip` — no version,
         * no `-export` infix, no suffix. Files written before 2026-07-25 carry
         * `shiroikuma-kxkb_<version>_<stamp>_backup.zip`; they share this prefix, so the newest-backup scan
         * and the import picker still find them.
         */
        const val EXPORT_PREFIX = "shiroikuma-kxkb_"

        /**
         * An export in flight is written as `<final-name>.part`; it becomes the real backup only on a
         * complete archive. The suffix keeps it out of [isBackupFileName], so a partial is never offered
         * for import and never counts as the newest backup.
         */
        const val PART_SUFFIX = ".part"

        /** The one backup name this app ever writes, from the UI panel and from the automation receiver alike. */
        fun exportFileName(now: Long = System.currentTimeMillis()): String =
            EXPORT_PREFIX + SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date(now)) + ".zip"

        /** Whether [name] is one of this app's backups (current or legacy name) rather than a sister app's. */
        fun isBackupFileName(name: String): Boolean = name.startsWith(EXPORT_PREFIX) && name.endsWith(".zip")
    }
}
