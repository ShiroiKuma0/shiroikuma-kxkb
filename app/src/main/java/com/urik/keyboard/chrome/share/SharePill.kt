package com.urik.keyboard.chrome.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.core.content.ContextCompat
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeRole
import java.io.ByteArrayOutputStream

/**
 * How a pill of the share dialog looks: what it is by itself ([ShareDialog.Target]) and what was changed on it in
 * its editor ([ShareTargets.Edit]), put together. A colour changes the glyph only, unless the frame and the text were
 * switched on too; an app's icon and a picture are never tinted. Wherever the pill does not show the app's own icon,
 * a small one at the lower right says where the item goes.
 */
internal object SharePill {
    /** The glyphs an icon can be chosen from. The keys are kept with the pill and are the same in every sister app. */
    val GLYPHS: List<Pair<String, Int>> = listOf(
        "folder" to R.drawable.share_glyph_directory,
        "move" to R.drawable.share_glyph_move,
        "send" to R.drawable.share_glyph_send,
        "terminal" to R.drawable.share_glyph_terminal,
        "movie" to R.drawable.share_glyph_movie,
        "video" to R.drawable.share_glyph_video,
        "image" to R.drawable.share_glyph_image,
        "camera" to R.drawable.share_glyph_camera,
        "audio" to R.drawable.share_glyph_audio,
        "book" to R.drawable.share_glyph_book,
        "document" to R.drawable.share_glyph_document,
        "archive" to R.drawable.share_glyph_archive,
        "android" to R.drawable.share_glyph_android,
        "download" to R.drawable.share_glyph_download,
        "cloud" to R.drawable.share_glyph_cloud,
        "computer" to R.drawable.share_glyph_computer,
        "sd" to R.drawable.share_glyph_sd,
        "lock" to R.drawable.share_glyph_lock,
        "home" to R.drawable.share_glyph_home,
        "work" to R.drawable.share_glyph_work,
        "star" to R.drawable.share_glyph_star,
        "heart" to R.drawable.share_glyph_heart,
        "bookmark" to R.drawable.share_glyph_bookmark,
        "person" to R.drawable.share_glyph_person,
        "bolt" to R.drawable.share_glyph_bolt
    )

    val COLORS = intArrayOf(
        0xFF3399FF.toInt(), 0xFFFFFF00.toInt(), 0xFF8C8C00.toInt(), 0xFFFF2222.toInt(),
        0xFFFF8800.toInt(), 0xFF33DD33.toInt(), 0xFF00DDEE.toInt(), 0xFFFFFFFF.toInt()
    )

    /** The colour of a glyph with “Own colours”. */
    val glyphColor: Int get() = ChromeColors[ChromeRole.MENU_LABEL]

    fun glyph(context: Context, key: String, color: Int?): Drawable =
        ContextCompat.getDrawable(context, GLYPHS.firstOrNull { it.first == key }?.second ?: R.drawable.share_glyph_send)!!
            .mutate().apply { setTint(color ?: glyphColor) }

    /** Shown in several places at once, each with bounds of its own. */
    fun fresh(context: Context, icon: Drawable): Drawable =
        icon.constantState?.newDrawable()?.mutate() ?: BitmapDrawable(context.resources, SharePicture.drawn(icon))

    /** The first icon the editor offers: the picture the destination came with, or the app's own icon. */
    fun ownIcon(context: Context, t: ShareDialog.Target): Drawable =
        t.link?.picture?.let { SharePicture.decode(context, it) } ?: t.icon?.let { fresh(context, it) } ?: glyph(context, "send", null)

    fun icon(context: Context, t: ShareDialog.Target, edit: ShareTargets.Edit?): Drawable {
        val picture = edit?.picture?.let { SharePicture.decode(context, it) }
        val glyph = edit?.icon
        val base = picture ?: if (glyph != null) glyph(context, glyph, edit.color) else ownIcon(context, t)
        val app = t.icon
        return if (app != null && (picture != null || glyph != null || t.link?.picture != null)) {
            Badged(base, fresh(context, app), ChromeColors[ChromeRole.DIALOG_GROUND])
        } else {
            base
        }
    }

    fun frame(edit: ShareTargets.Edit?): Int = edit?.color?.takeIf { edit.colorsFrame } ?: ChromeColors[ChromeRole.MENU_FRAME]

    fun text(edit: ShareTargets.Edit?): Int = edit?.color?.takeIf { edit.colorsText } ?: ChromeColors[ChromeRole.MENU_LABEL]

    /** An icon with the small icon of an app at its lower right, on a disc of the ground. */
    private class Badged(private val base: Drawable, private val app: Drawable, ground: Int) : Drawable() {
        private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ground }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val size = minOf(b.width(), b.height())
            if (size <= 0) return
            val inner = Math.round(size * 0.86f)
            base.setBounds(b.left, b.top, b.left + inner, b.top + inner)
            base.draw(canvas)
            val wide = size * 0.54f
            val left = b.left + size - wide
            val top = b.top + size - wide
            canvas.drawCircle(left + wide / 2, top + wide / 2, wide / 2, disc)
            val rim = wide * 0.08f
            app.setBounds(Math.round(left + rim), Math.round(top + rim), Math.round(left + wide - rim), Math.round(top + wide - rim))
            app.draw(canvas)
        }

        override fun setAlpha(alpha: Int) {
            base.alpha = alpha
            app.alpha = alpha
            disc.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}

/**
 * The small pictures a pill can wear: an app's icon, the middle square of a picture, or what a destination came with.
 * Each is a PNG of at most 96 × 96 px in Base64, kept with the pill, so that it stays when its source is gone and
 * travels in the backup.
 */
internal object SharePicture {
    private const val SIZE = 96
    private const val MOST_BYTES = 128 * 1024

    private fun encode(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun decode(context: Context, picture: String): Drawable? = runCatching {
        val bytes = Base64.decode(picture, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { BitmapDrawable(context.resources, it) }
    }.getOrNull()

    fun ofIcon(icon: Drawable): String = encode(drawn(icon))

    fun drawn(icon: Drawable): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val before = icon.copyBounds()
        icon.setBounds(0, 0, SIZE, SIZE)
        icon.draw(Canvas(bitmap))
        icon.bounds = before
        return bitmap
    }

    /**
     * What another app gave with its destination: the size is looked at before it is decoded, and what is kept is
     * encoded anew. One that is not as agreed is left out.
     */
    fun ofAnswer(bytes: ByteArray?): String? {
        if (bytes == null || bytes.isEmpty() || bytes.size > MOST_BYTES) return null
        return runCatching {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            if (o.outMimeType != "image/png" || o.outWidth !in 1..SIZE || o.outHeight !in 1..SIZE) return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { encode(it) }
        }.getOrNull()
    }

    /** Reads the file, so not on the drawing thread. Null when it is no picture that can be read. */
    fun ofFile(context: Context, uri: Uri): String? = try {
        fun <T> read(act: (java.io.InputStream) -> T): T = context.contentResolver.openInputStream(uri)!!.use(act)
        // The size first: a photo is never decoded whole for a small square.
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read { BitmapFactory.decodeStream(it, null, o) }
        val shorter = minOf(o.outWidth, o.outHeight)
        if (shorter <= 0) {
            null
        } else {
            o.inJustDecodeBounds = false
            o.inSampleSize = 1
            while (shorter / (o.inSampleSize * 2) >= SIZE) o.inSampleSize *= 2
            val way = runCatching { read { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1)
            read { BitmapFactory.decodeStream(it, null, o) }?.let { encode(middleSquare(it, way)) }
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    // The middle square is the same one however the picture is turned.
    private fun middleSquare(source: Bitmap, way: Int): Bitmap {
        val scale = SIZE.toFloat() / minOf(source.width, source.height)
        val m = Matrix().apply {
            postTranslate(-source.width / 2f, -source.height / 2f)
            postScale(scale, scale)
            if (way == 2 || way == 4 || way == 5 || way == 7) postScale(-1f, 1f)
            postRotate(when (way) { 3, 4 -> 180f; 6, 7 -> 90f; 5, 8 -> 270f; else -> 0f })
            postTranslate(SIZE / 2f, SIZE / 2f)
        }
        return Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(source, m, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
    }
}
