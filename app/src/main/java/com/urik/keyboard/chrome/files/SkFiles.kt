package com.urik.keyboard.chrome.files

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import com.urik.keyboard.R
import java.io.File
import java.text.Collator
import java.util.Locale

/** What the file dialog shows of the storage, and how it is ordered. Ported from 白い熊 走査 (SkFiles.kt). */
object SkFiles {
    /** Whether the app may read and write every file of the shared storage: what its own dialog needs. */
    val allowed: Boolean get() = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()

    private fun primary(): String = Environment.getExternalStorageDirectory().path

    /** What lies in a directory; [path] leads to it from the open one, where a search found it further down. */
    class Entry(val name: String, val directory: Boolean, val path: String, read: () -> Pair<Long, Long>) {
        constructor(name: String, directory: Boolean, size: Long, changed: Long) : this(name, directory, name, { size to changed })
        // asked of the disk only when it is needed: a search may find a hundred thousand names
        private val facts by lazy(read)
        val size: Long get() = facts.first
        val changed: Long get() = facts.second
    }

    enum class Order { NAME, DATE, SIZE, KIND }

    /** How the list looks: rows in as many columns as there is room for, rows in one, one line an entry, tiles, large tiles. */
    enum class Look { COLUMNS, LIST, COMPACT, TILES, LARGE }

    /** What a name ends in, in small letters: "jpg"; empty where it ends in nothing. */
    fun ending(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    /** A size in the unit that keeps it short: "1.15 MB". */
    fun size(bytes: Long): String {
        if (bytes < 1024) return "${bytes.coerceAtLeast(0)} B"
        var value = bytes / 1024.0; var unit = 0
        while (value >= 1024 && unit < 3) { value /= 1024; unit++ }
        return String.format(Locale.ROOT, "%.2f %s", value, arrayOf("KB", "MB", "GB", "TB")[unit])
    }

    /** The directories used last with [dir] put in front: a few more than are shown, since some may be gone by then. */
    fun used(before: List<String>, dir: String): List<String> = (listOf(dir) + before.filter { it != dir }).take(12)

    /** A path as it was typed or pasted, made plain; null where it is none. "/sdcard" is the phone's own storage, [primary]. */
    fun typed(text: String, primary: String = primary()): File? {
        val path = text.trim().removePrefix("file://")
        if (!path.startsWith("/")) return null
        val plain = File(path).normalize().path
        val own = listOf("/sdcard", "/storage/self/primary").firstOrNull { plain == it || plain.startsWith("$it/") } ?: return File(plain)
        return File(primary + plain.removePrefix(own))
    }

    /** What lies in [dir]; null where it cannot be read. */
    fun list(dir: File): List<Entry>? = dir.listFiles()?.map { f -> val d = f.isDirectory; Entry(f.name, d, if (d) 0 else f.length(), f.lastModified()) }

    /** The directories first; by name from A on, by date and size from the newest and the largest on. */
    fun sorted(all: List<Entry>, order: Order): List<Entry> {
        val names = Collator.getInstance(); val keys = all.associateWith { names.getCollationKey(it.name) }
        val byName = Comparator<Entry> { a, b -> keys.getValue(a).compareTo(keys.getValue(b)).let { if (it != 0) it else a.name.compareTo(b.name) } }
        val within = when (order) {
            Order.NAME -> byName
            Order.DATE -> compareByDescending<Entry> { it.changed }.then(byName)
            Order.SIZE -> compareByDescending<Entry> { it.size }.then(byName)
            Order.KIND -> compareBy<Entry> { if (it.directory) "" else ending(it.name) }.then(byName)
        }
        return all.sortedWith(compareByDescending<Entry> { it.directory }.then(within))
    }

    /** One storage of the phone: its own, a card. */
    class Volume(val root: File, val label: String)

    fun volumes(context: Context): List<Volume> {
        val own = Environment.getExternalStorageDirectory(); val name = context.getString(R.string.files_internal)
        if (Build.VERSION.SDK_INT < 30) return listOf(Volume(own, name))
        val found = context.getSystemService(StorageManager::class.java)?.storageVolumes.orEmpty()
            .filter { it.state == Environment.MEDIA_MOUNTED || it.state == Environment.MEDIA_MOUNTED_READ_ONLY }
            .mapNotNull { v -> v.directory?.let { Volume(it, if (v.isPrimary) name else v.getDescription(context) ?: it.name) } }
        return found.ifEmpty { listOf(Volume(own, name)) }
    }

    /** The nearest directory from [at] upwards that is there, within the [volumes]; the phone's own storage otherwise. */
    fun nearest(at: File?, volumes: List<Volume>): File {
        var d = at
        while (d != null) {
            val here = d
            if (volumes.none { here == it.root || here.path.startsWith(it.root.path + "/") }) break
            if (here.isDirectory) return here
            d = here.parentFile
        }
        return volumes.first().root
    }
}
