package com.urik.keyboard.chrome.share

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeComponentsTest
import com.urik.keyboard.chrome.ChromeIcons
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareEditorTest {
    class Screen : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_Urik_NoActionBar)
            super.onCreate(savedInstanceState)
            ShareDialog.attach(this)
        }
    }

    private class Asks : ShareEditor.Asks {
        var saved = false
        override fun destination(link: ShareTargets.Link) = Unit
        override fun picture() = Unit
        override fun saved() { saved = true }
        override fun closed() = Unit
    }

    private val link = ShareTargets.Link("shiroikuma.mahou", "pc", "白い熊 PC")
    private val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "x")

    private fun host() = Robolectric.buildActivity(ChromeComponentsTest.Host::class.java).setup().get()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()

    private fun top() = ShadowDialog.getLatestDialog()

    private fun views(d: android.app.Dialog = top()) = all(d.window!!.decorView)

    private fun tap(text: String, d: android.app.Dialog = top()) {
        var v: View? = views(d).last { it is TextView && it.text.toString() == text }
        while (v != null && !v.hasOnClickListeners()) v = v.parent as? View
        v!!.performClick()
        idle()
    }

    private fun tapSpoken(text: String) {
        views().first { it.contentDescription == text }.performClick()
        idle()
    }

    private fun draw(name: String, width: Int, height: Int) {
        val v = top().window!!.decorView
        repeat(2) {
            v.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST))
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            idle()
        }
        val cut = all(v).filterIsInstance<TextView>().filter { t ->
            t.visibility == View.VISIBLE && t.layout != null && t.ellipsize != null && (0 until t.layout.lineCount).any { t.layout.getEllipsisCount(it) > 0 }
        }
        assertTrue(cut.map { it.text }.toString(), cut.isEmpty())
        System.getenv("KXKB_RENDER_DIR")?.let { dir ->
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun editor(host: ChromeComponentsTest.Host, asks: Asks = Asks(), new: Boolean = false) = ShareEditor(
        host, ShareDialog.Target(null, link, link.name, ChromeIcons.drawable(host, ChromeIcons.Icon.DEVICE, ChromeIcons.Does.CONNECT, 28f)), new, new, asks
    )

    @Test
    @Config(qualifiers = "w336dp-h748dp-xxhdpi", fontScale = 1.5f)
    fun `the editor folded, and what is changed is kept`() {
        val host = host()
        ShareTargets.saveLink(host, null, link, null)
        val asks = Asks()
        editor(host, asks)
        draw("edit-folded", 900, 1900)
        assertTrue(views().any { it is TextView && it.text == host.getString(R.string.share_editor_reset) && it.visibility == View.GONE })
        tapSpoken(host.getString(R.string.share_icon_spoken, 22))
        tapSpoken(host.getString(R.string.share_color_spoken, 1))
        tap(host.getString(R.string.share_color_text))
        draw("edit-folded-changed", 900, 2800)
        tap(host.getString(R.string.share_editor_save))
        assertTrue(asks.saved)
        assertEquals(ShareTargets.Edit(icon = "star", color = 0xFF3399FF.toInt(), colorsText = true), ShareTargets.edits(host)[link.key])
    }

    @Test
    @Config(qualifiers = "ja-w700dp-h744dp-xxhdpi", fontScale = 1.5f)
    fun `a protected one not saved yet, in Japanese, and cancelled`() {
        val host = host()
        editor(host, new = true)
        draw("edit-protected-ja", 1700, 2600)
        tap(host.getString(android.R.string.cancel))
        assertTrue(ShareTargets.links(host).isEmpty())
    }

    @Test
    fun `reset takes everything back`() {
        val host = host()
        val e = editor(host)
        tapSpoken(host.getString(R.string.share_icon_spoken, 3))
        views().filterIsInstance<EditText>().first().setText("Other")
        assertEquals(ShareTargets.Edit(name = "Other", icon = "move"), e.edit())
        tap(host.getString(R.string.share_editor_reset))
        assertNull(e.edit())
    }

    @Test
    @Config(qualifiers = "w336dp-h748dp-xxhdpi", fontScale = 1.5f)
    fun `sliders, swatches and the code follow each other`() {
        val host = host()
        val e = editor(host)
        tapSpoken(host.getString(R.string.share_color_other))
        draw("edit-colour", 900, 1900)
        views().filterIsInstance<EditText>().first().setText("12AB9")
        views().filterIsInstance<EditText>().first().setText("#12AB9F")
        assertEquals(listOf(0x12, 0xAB, 0x9F), views().filterIsInstance<android.widget.SeekBar>().map { it.progress })
        views().filterIsInstance<android.widget.SeekBar>()[0].progress = 255
        assertEquals("#FFAB9F", views().filterIsInstance<EditText>().first().text.toString())
        tap(host.getString(android.R.string.ok))
        assertEquals(0xFFFFAB9F.toInt(), e.edit()!!.color)
    }

    @Test
    @Config(qualifiers = "w336dp-h748dp-xxhdpi", fontScale = 1.5f)
    fun `the list of apps opens`() {
        editor(host())
        tap(top().context.getString(R.string.share_app_icon))
        draw("edit-apps", 900, 1900)
        assertTrue(views().any { it is TextView && it.text == "族" })
    }

    @Test
    fun `apps are found by every word, and the sisters alone`() {
        val apps = listOf(
            AppIconPicker.App(null, "白い熊 Sumō", "shiroikuma.sumo", true), AppIconPicker.App(null, "Jami", "cx.ring", false)
        )
        assertEquals(1, AppIconPicker.found(apps, "sumo 白い", false).size)
        assertEquals(1, AppIconPicker.found(apps, "RING", false).size)
        assertEquals(listOf(true), AppIconPicker.found(apps, "", true).map { it.sister })
    }

    @Test
    fun `a picture from another app is taken only as agreed`() {
        fun png(size: Int) = ByteArrayOutputStream().also { Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        assertNotNull(SharePicture.ofAnswer(png(96)))
        assertNull(SharePicture.ofAnswer(png(97)))
        assertNull(SharePicture.ofAnswer("no picture".toByteArray()))
        assertNull(SharePicture.ofAnswer(null))
    }

    @Test
    fun `any picture becomes a small square`() {
        val host = host()
        val file = File(host.cacheDir, "p.png").apply {
            outputStream().use { Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val d = SharePicture.decode(host, SharePicture.ofFile(host, android.net.Uri.fromFile(file))!!) as android.graphics.drawable.BitmapDrawable
        assertEquals(96 to 96, d.bitmap.width to d.bitmap.height)
        assertNull(SharePicture.ofFile(host, android.net.Uri.fromFile(File(host.cacheDir, "none.png"))))
    }

    private fun offer(host: Activity, text: Boolean) {
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = link.app
                name = "Send"
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = link.app }
                metaData = Bundle().apply { putBoolean("shiroikuma.share.TEXT", text) }
            }
        }
        val asked = Intent("shiroikuma.action.SEND_TO_DESTINATION").setPackage(link.app).setType("text/plain")
        @Suppress("DEPRECATION")
        shadowOf(host.packageManager).addResolveInfoForIntent(asked, info)
    }

    @Test
    fun `a text goes as it is only to an app that says so`() {
        val no = host()
        offer(no, false)
        assertNull(ShareTargets.sendingText(no, link, "Hello"))
    }

    @Test
    fun `and it carries no file`() {
        val yes = host()
        offer(yes, true)
        val i = ShareTargets.sendingText(yes, link, "Hello")!!
        assertEquals("Hello", i.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals("pc", i.getStringExtra(ShareTargets.EXTRA_DESTINATION))
        assertEquals(ComponentName(link.app, "Send"), i.component)
        assertFalse(i.hasExtra(Intent.EXTRA_STREAM))
    }

    @Test
    fun `dialog, editor and colour picker outlive a fold, and so does an answer on its way`() {
        val c = Robolectric.buildActivity(Screen::class.java).setup()
        val a = c.get()
        ShareTargets.saveLink(a, null, link, null)
        val s = ShareSession.of(a)
        s.show(send)
        repeat(50) { Thread.sleep(10); idle() }
        assertTrue(top() is ShareDialog)
        s.edit(ShareDialog.targets(a, send).first { it.link != null })
        views().filterIsInstance<EditText>().first().setText("Half typed")
        tapSpoken(a.getString(R.string.share_color_other))
        views().filterIsInstance<EditText>().first().setText("#102030")
        c.recreate()
        idle()
        assertEquals("#102030", views().filterIsInstance<EditText>().first().text.toString())
        tap(c.get().getString(android.R.string.ok))
        val open = ShadowDialog.getShownDialogs().filter { it.isShowing }
        assertEquals(2, open.size)
        assertTrue(open[0] is ShareDialog)
        assertTrue(views(open[1]).any { it is EditText && it.text.toString() == "Half typed" })

        tap(link.name, open[1]) // “Send to”
        val asked = shadowOf(c.get()).nextStartedActivityForResult
        assertEquals("pc", asked.intent.getStringExtra(ShareTargets.EXTRA_DESTINATION))
        c.recreate()
        idle()
        val answer = Intent().putExtra(ShareTargets.EXTRA_DESTINATION, "tablet").putExtra(ShareTargets.EXTRA_LABEL, "白い熊 Tablet")
        c.get().activityResultRegistry.dispatchResult(asked.requestCode, Activity.RESULT_OK, answer)
        idle()
        assertTrue(views().any { it is EditText && it.text.toString() == "Half typed" })
        tap(a.getString(R.string.share_editor_save))
        assertEquals(listOf("tablet"), ShareTargets.links(c.get()).map { it.destination })
        val edit = ShareTargets.edits(c.get()).values.single()
        assertEquals("Half typed" to 0xFF102030.toInt(), edit.name to edit.color)
    }
}
