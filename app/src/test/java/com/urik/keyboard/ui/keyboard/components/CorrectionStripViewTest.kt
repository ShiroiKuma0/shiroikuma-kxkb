package com.urik.keyboard.ui.keyboard.components

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.urik.keyboard.service.CorrectionItem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w840dp-h900dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CorrectionStripViewTest {
    private val items = listOf(
        CorrectionItem(1, "live", listOf("love")),
        CorrectionItem(2, "it", listOf("in", "on"), suspected = true),
        CorrectionItem(3, "in", emptyList(), undo = "it"),
        CorrectionItem(4, "it's", listOf("its"))
    )

    private fun strip(widthDp: Int, heightDp: Int = 36): CorrectionStripView {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = CorrectionStripView(activity)
        view.setLook(
            CorrectionStripView.Look(0xFFFFFF00.toInt(), 0xFF000000.toInt(), android.graphics.Typeface.DEFAULT, 1f),
            heightDp * 2
        )
        view.setItems(items)
        activity.setContentView(FrameLayout(activity).apply {
            addView(view, FrameLayout.LayoutParams(widthDp * 2, heightDp * 2))
        })
        shadowOf(Looper.getMainLooper()).idle()
        return view
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test
    fun `each word stands with its rivals, the newest at the right edge`() {
        val view = strip(840)
        assertEquals(
            listOf("live →", "love", "it →", "in", "on", "✓ in", "↺ it", "it's →", "its"),
            texts(view)
        )
        assertEquals(view.width - 16, view.getChildAt(view.childCount - 1).right)
        System.getenv("STRIP_PNG")?.let { path ->
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(path).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun `a narrow row leaves out the oldest words`() {
        assertEquals(listOf("✓ in", "↺ it", "it's →", "its"), texts(strip(260)))
    }

    @Test
    fun `a pill reports its word and rival, the undo pill none`() {
        val picked = mutableListOf<Pair<Long, String?>>()
        val view = strip(840).apply { onPick = { id, rival -> picked += id to rival } }
        (view.getChildAt(1) as ViewGroup).getChildAt(2).performClick()
        (view.getChildAt(2) as ViewGroup).getChildAt(1).performClick()
        assertEquals(listOf(2L to "on", 3L to null), picked)
    }

    @Test
    fun `the whole height of the row answers the finger`() {
        val pill = (strip(840).getChildAt(0) as ViewGroup).getChildAt(1)
        assertEquals(72, pill.height)
        assertTrue(pill.width >= 88)
    }
}
