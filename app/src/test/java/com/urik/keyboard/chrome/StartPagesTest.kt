package com.urik.keyboard.chrome

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import com.urik.keyboard.R
import com.urik.keyboard.settings.AboutActivity
import com.urik.keyboard.settings.TipsSheet
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The test field of the settings pages the tips and the About page keep to black and yellow. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w680dp-h744dp-xxhdpi")
class StartPagesTest {
    private fun draw(view: View, width: Int, height: Int, name: String): Bitmap {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        System.getenv("KXKB_RENDER_DIR")?.let { dir ->
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return bitmap
    }

    @Test
    fun `the test field is a black box with a yellow frame`() {
        val host = Robolectric.buildActivity(ChromeComponentsTest.Host::class.java).setup().get()
        val page = LayoutInflater.from(host).inflate(R.layout.preference_fragment_with_test_field, null)
        val field = page.findViewById<EditText>(R.id.test_field)
        assertNull(field.backgroundTintList)
        assertEquals(ChromeColors[ChromeRole.FIELD_HINT], field.currentHintTextColor)
        val bitmap = draw(page, 1800, 400, "test-field")
        assertEquals(Color.BLACK, bitmap.getPixel(field.right - 60, (field.top + field.bottom) / 2))
    }

    @Test
    fun `the tips are a black pull-up in a yellow frame`() {
        val host = Robolectric.buildActivity(ChromeComponentsTest.Host::class.java).setup().get()
        val sheet = TipsSheet.show(host)
        val panel = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)!!
        val bitmap = draw(panel, 1900, 1500, "tips")
        assertEquals(ChromeColors[ChromeRole.DIALOG_GROUND], bitmap.getPixel(1850, 1400))
        assertEquals(ChromeColors[ChromeRole.DIALOG_FRAME], bitmap.getPixel(2, 700))
    }

    @Test
    fun `the about page is our own block`() {
        val about = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        val bitmap = draw(about.window.decorView, 2048, 2232, "about")
        assertEquals(ChromeColors.background, bitmap.getPixel(2000, 2100))
        val texts = mutableListOf<String>()
        fun walk(v: View) {
            if (v is TextView) texts += v.text.toString()
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(about.window.decorView)
        assertTrue(texts.contains(about.getString(R.string.chrome_about_repo)))
        assertTrue(texts.none { it.contains("urik", ignoreCase = true) })
    }

    private fun tiles(name: String, width: Int, height: Int): List<View> {
        val host = Robolectric.buildActivity(ChromeComponentsTest.Host::class.java).setup().get()
        var pressed = 0
        fun tile(title: Int, note: Int, icon: ChromeIcons.Icon, does: ChromeIcons.Does) =
            Tiles.Tile(host.getString(title), host.getString(note), icon, does) { pressed++ }
        val grid = Tiles.grid(
            host,
            tile(R.string.keyboard_ui_settings_title, R.string.start_ui_note, ChromeIcons.Icon.PALETTE, ChromeIcons.Does.VIEW),
            listOf(
                tile(R.string.open_settings, R.string.start_settings_note, ChromeIcons.Icon.SLIDERS, ChromeIcons.Does.CONTACT),
                tile(R.string.enable_keyboard_title, R.string.start_enable_note, ChromeIcons.Icon.KEYBOARD, ChromeIcons.Does.CONNECT),
                tile(R.string.tips_title, R.string.start_tips_note, ChromeIcons.Icon.INFO, ChromeIcons.Does.SHARE),
                tile(R.string.about_button, R.string.start_about_note, ChromeIcons.Icon.BOOK, ChromeIcons.Does.MESSAGE)
            )
        )
        val page = android.widget.FrameLayout(host).apply {
            setBackgroundColor(ChromeColors.background)
            setPadding(Pills.dp(host, 24f), Pills.dp(host, 24f), Pills.dp(host, 24f), 0)
            addView(grid, android.widget.FrameLayout.LayoutParams(-1, -2))
        }
        draw(page, width, height, name)
        val all = (0 until grid.childCount).map { grid.getChildAt(it) }
            .flatMap { if (it.isClickable) listOf(it) else (0 until (it as ViewGroup).childCount).map(it::getChildAt) }
        all.forEach { it.performClick() }
        assertEquals("the whole tile is pressed", 5, pressed)
        return all
    }

    @Test
    @Config(qualifiers = "w840dp-h916dp-390dpi", fontScale = 1.3f)
    fun `unfolded the smaller tiles stand two to a row and equally tall`() {
        val all = tiles("tiles-wide", 2048, 1250)
        assertEquals(all[1].height, all[2].height)
        // One pixel may be left over when the row is halved.
        assertEquals(all[1].width.toFloat(), all[2].width.toFloat(), 1f)
    }

    @Test
    @Config(qualifiers = "w413dp-h916dp-390dpi", fontScale = 1.3f)
    fun `folded every tile has the whole width`() {
        val all = tiles("tiles-narrow", 1008, 1900)
        assertTrue(all.all { it.width == all[0].width })
    }
}
