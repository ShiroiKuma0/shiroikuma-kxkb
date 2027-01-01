package com.urik.keyboard.chrome.files

import android.content.Context
import com.urik.keyboard.chrome.ChromeColors
import java.io.File

/**
 * What the file dialog remembers: the order and the hidden files once for all its uses, the look for each of
 * the four uses, the path of the tag list — all with the colours, so they travel in the export — and, apart
 * from them, the directories it was finished in.
 */
object FileDialogPrefs {
    /** The uses whose look is remembered separately. */
    enum class Use { DIRECTORY, OPEN, PICTURES, SAVE }

    private const val ORDER = "fd_order"
    private const val HIDDEN = "fd_hidden"
    private const val LOOK = "fd_look_"
    private const val TAG_LIST = "tag_list_path"
    private const val USED = "used"

    private fun read(context: Context, key: String): String? =
        try { ChromeColors.prefs(context)?.getString(key, null) } catch (_: Throwable) { null }

    private fun write(context: Context, key: String, value: String) {
        try { ChromeColors.prefs(context)?.edit()?.putString(key, value)?.apply() } catch (_: Throwable) {}
    }

    fun order(context: Context): SkFiles.Order =
        SkFiles.Order.entries.firstOrNull { it.name == read(context, ORDER) } ?: SkFiles.Order.NAME

    fun setOrder(context: Context, order: SkFiles.Order) = write(context, ORDER, order.name)

    fun hidden(context: Context): Boolean = read(context, HIDDEN) == "1"

    fun setHidden(context: Context, shown: Boolean) = write(context, HIDDEN, if (shown) "1" else "0")

    fun look(context: Context, use: Use): SkFiles.Look =
        SkFiles.Look.entries.firstOrNull { it.name == read(context, LOOK + use.name) }
            ?: if (use == Use.PICTURES) SkFiles.Look.TILES else SkFiles.Look.COLUMNS

    fun setLook(context: Context, use: Use, look: SkFiles.Look) = write(context, LOOK + use.name, look.name)

    private fun usedPrefs(context: Context) =
        context.applicationContext.getSharedPreferences("kxkb_file_dialog", Context.MODE_PRIVATE)

    /** The directories the dialog was finished in, the newest first; some may be gone. */
    fun used(context: Context): List<String> =
        usedPrefs(context).getString(USED, null).orEmpty().split('\n').filter { it.isNotEmpty() }

    fun addUsed(context: Context, directory: File) {
        usedPrefs(context).edit().putString(USED, SkFiles.used(used(context), directory.path).joinToString("\n")).apply()
    }

    fun tagListPath(context: Context): String = read(context, TAG_LIST).orEmpty()

    fun setTagListPath(context: Context, path: String) = write(context, TAG_LIST, path)

    private var kept: List<SkTag> = emptyList()
    private var keptOf = ""

    /** The tags of the list, read again when the file has changed; empty without one. Not for the main thread. */
    @Synchronized
    fun tags(context: Context): List<SkTag> {
        val path = tagListPath(context).ifEmpty { return emptyList() }
        val file = File(path)
        val state = "$path|${file.length()}|${file.lastModified()}"
        if (state != keptOf) {
            kept = runCatching { SkTagList.parse(file.readText()) }.getOrDefault(emptyList())
            keptOf = state
        }
        return kept
    }
}
