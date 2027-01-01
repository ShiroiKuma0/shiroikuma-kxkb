package com.urik.keyboard.chrome.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.core.graphics.drawable.toBitmap
import java.io.File

/**
 * The small pictures of the file dialog's tiles: a picture or a video as it looks, a package by its icon. Made
 * off the main thread, only for the tiles on the screen, and kept in memory while the app runs.
 */
object SkFilePictures {
    private const val EDGE = 360

    /** Counted in kilobytes: a large tile's picture takes about half a megabyte. */
    private val kept = object : LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    private fun key(file: File, e: SkFiles.Entry) = "${file.path}|${e.changed}|${e.size}"

    fun canHave(e: SkFiles.Entry): Boolean = !e.directory && when (SkFoundKind.of(e.name, false)) {
        SkFoundKind.PICTURES, SkFoundKind.VIDEOS -> true
        SkFoundKind.APPS -> SkFiles.ending(e.name) == "apk"
        else -> false
    }

    /** Null where the file has no picture to show, or it cannot be made. Not for the main thread. */
    fun picture(context: Context, file: File, e: SkFiles.Entry): Bitmap? {
        val key = key(file, e)
        return kept[key] ?: runCatching {
            when (SkFoundKind.of(e.name, false)) {
                SkFoundKind.PICTURES -> image(file)
                SkFoundKind.VIDEOS ->
                    if (Build.VERSION.SDK_INT >= 29) ThumbnailUtils.createVideoThumbnail(file, Size(EDGE, EDGE), null) else null
                SkFoundKind.APPS ->
                    context.packageManager.getPackageArchiveInfo(file.path, 0)?.applicationInfo
                        ?.apply { sourceDir = file.path; publicSourceDir = file.path }
                        ?.loadIcon(context.packageManager)?.toBitmap(192, 192)
                else -> null
            }
        }.getOrNull()?.also { kept.put(key, it) }
    }

    private fun image(file: File): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { ThumbnailUtils.createImageThumbnail(file, Size(EDGE, EDGE), null) }.getOrNull()?.let { return it }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var by = 1
        while (bounds.outWidth / (by * 2) >= EDGE && bounds.outHeight / (by * 2) >= EDGE) by *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = by })
    }
}
