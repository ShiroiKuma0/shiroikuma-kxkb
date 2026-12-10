package com.urik.keyboard.ui.keyboard.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import com.urik.keyboard.theme.HighContrastYellow
import com.urik.keyboard.theme.KeyboardTheme
import com.urik.keyboard.theme.ThemeManager
import com.urik.keyboard.unicode.UnicodeJa
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws the character card for a few telling characters, so that its layout can be looked at without a phone:
 * the pictures land in `app/build/char-card/`. The test itself only demands that every card draws.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CharInfoCardRenderTest {
    @Test
    fun `every kind of card draws`() {
        val context = RuntimeEnvironment.getApplication()
        val themeManager: ThemeManager = mock()
        whenever(themeManager.currentTheme).thenReturn(MutableStateFlow<KeyboardTheme>(HighContrastYellow))
        val japanese = UnicodeJa(context)
        val out = File("build/char-card").apply { mkdirs() }
        val width = (395 * context.resources.displayMetrics.density).toInt()
        val samples = mapOf(
            "variant-of" to "\uFF20", "variants" to "@", "composed" to "\u00E1", "kanji" to "\u4E00",
            "space" to "\u00A0", "mark" to "\u0301", "sequence" to "e\u0301", "long-name" to "\u1EA5",
            "held-variants" to "a", "held-variant-of" to "\uFF20", "held-page1-lookalikes" to "a",
            "held-page2-notations" to "\uFF20", "held-hyphen" to "-", "held-astral" to "\uD83D\uDE00"
        )
        for ((name, text) in samples) {
            val popup = CharInfoCardPopup(context, themeManager, japanese)
            val page = Regex("page(\\d)").find(name)?.groupValues?.get(1)?.toInt() ?: 0
            if (name == "held-variants") {
                popup.keyList = listOf("b")
                popup.onAddToKey = {}
            }
            val view = popup.prepare(width, text, held = name.startsWith("held"))
            if (page != 0) Thread.sleep(700) // the lookalikes arrive with the tables
            repeat(10) { // the Japanese name arrives from a worker thread
                Thread.sleep(60)
                shadowOf(Looper.getMainLooper()).idle()
            }
            if (page != 0) popup.prepare(width, text, held = true, page = page)
            repeat(3) { Thread.sleep(40); shadowOf(Looper.getMainLooper()).idle() }
            view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            assertTrue(view.measuredWidth > 0 && view.measuredHeight > 0)
            val bitmap = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
