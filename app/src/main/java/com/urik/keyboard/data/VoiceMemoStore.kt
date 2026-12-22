package com.urik.keyboard.data

import android.content.Context
import com.urik.keyboard.service.voice.VoiceMemo
import com.urik.keyboard.utils.ErrorLogger
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject

/**
 * Where the transcribed memos live: one JSON file each under `filesDir/voice_memo/`, named after the
 * utterance. The audio is not here — it is copied straight into the voice corpus directory as
 * `<utterance>.wav`, which is where a kept dictation's recording lies too.
 *
 * One file per memo rather than one index: a correction rewrites a few kilobytes, never the whole set, and
 * a file torn by a kill costs one memo. Writes go through a temporary file and a rename.
 */
class VoiceMemoStore(private val context: Context) {
    private val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    fun load(id: String): VoiceMemo? {
        if (!VoiceCaptureStore.isSafeUuid(id)) return null
        val file = File(dir, "$id.json")
        if (!file.isFile) return null
        return try {
            VoiceMemo.fromJson(JSONObject(file.readText()))
        } catch (e: Exception) {
            log("load", e)
            null
        }
    }

    fun all(): List<VoiceMemo> = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
        ?.mapNotNull { load(it.name.removeSuffix(".json")) }
        .orEmpty()

    /** The memo made from the file that lay at [path] with this size and time of writing. */
    fun findBySource(path: String, size: Long, mtime: Long): VoiceMemo? =
        all().firstOrNull { it.sourcePath == path && it.sourceSize == size && it.sourceMtime == mtime }

    /** The memo made from these very bytes, wherever they lay. */
    fun findByHash(sha256: String): VoiceMemo? = all().firstOrNull { it.sha256 == sha256 }

    fun save(memo: VoiceMemo): Boolean = try {
        val target = File(dir, "${memo.id}.json")
        val part = File(dir, "${memo.id}.json.part")
        FileOutputStream(part).use { out ->
            out.write(memo.toJson().toString().toByteArray())
            out.flush()
            out.fd.sync()
        }
        part.renameTo(target) || run {
            part.delete()
            false
        }
    } catch (e: Exception) {
        log("save", e)
        false
    }

    /**
     * The memo [id] is no longer kept: its file, and one half-written beside it. True when no file of it is
     * left — also when there never was one.
     */
    fun delete(id: String): Boolean {
        if (!VoiceCaptureStore.isSafeUuid(id)) return false
        File(dir, "$id.json.part").delete()
        val file = File(dir, "$id.json")
        return !file.exists() || file.delete()
    }

    private fun log(operation: String, e: Exception) {
        ErrorLogger.logException(
            component = "VoiceMemoStore",
            severity = ErrorLogger.Severity.HIGH,
            exception = e,
            context = mapOf("operation" to operation)
        )
    }

    companion object {
        const val DIR = "voice_memo"
    }
}
