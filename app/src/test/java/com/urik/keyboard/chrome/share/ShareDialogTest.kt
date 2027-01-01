package com.urik.keyboard.chrome.share

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeComponentsTest
import com.urik.keyboard.chrome.ChromeIcons
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareDialogTest {
    private fun dialog(count: Int): Pair<ChromeComponentsTest.Host, ShareDialog> {
        val host = Robolectric.buildActivity(ChromeComponentsTest.Host::class.java).setup().get()
        val icons = ChromeIcons.Icon.entries
        val targets = (1..count).map {
            ShareDialog.Target(ComponentName("app$it", "app$it.Send"), null, "白い熊 App $it", ChromeIcons.drawable(host, icons[it % icons.size], ChromeIcons.Does.VIEW, 28f))
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "x")
        return host to ShareDialog(host, send, targets).apply { show() }
    }

    private fun draw(host: ChromeComponentsTest.Host, d: ShareDialog, name: String): View {
        val m = host.resources.displayMetrics
        val v = d.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        val width = minOf(m.widthPixels - (32 * m.density).toInt(), ((if (host.resources.configuration.screenWidthDp >= 600) 620 else 420) * m.density).toInt())
        repeat(2) {
            v.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(m.heightPixels - 200, View.MeasureSpec.AT_MOST))
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            shadowOf(Looper.getMainLooper()).idle()
        }
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        d.window!!.decorView.background?.apply { setBounds(0, 0, v.width, v.height); draw(canvas) }
        v.draw(canvas)
        System.getenv("KXKB_RENDER_DIR")?.let { dir -> File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return v
    }

    private fun texts(v: View): List<String> = when (v) {
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        is TextView -> listOf(v.text.toString())
        else -> emptyList()
    }

    @Test
    @Config(qualifiers = "w392dp-h872dp-xxhdpi")
    fun `a long list scrolls inside, folded`() {
        val (host, d) = dialog(30)
        val v = draw(host, d, "share-folded")
        assertTrue(v.height <= host.resources.displayMetrics.heightPixels - 200)
        assertFalse(texts(v).contains(host.getString(R.string.share_add)))
        assertTrue(texts(v).contains(host.getString(android.R.string.cancel)))
    }

    @Test
    @Config(qualifiers = "ja-w680dp-h744dp-xxhdpi")
    fun `a short one ends with Add`() {
        val (host, d) = dialog(7)
        val v = draw(host, d, "share-half")
        assertEquals(host.getString(R.string.share_add), texts(v).last { it != "›" && it != host.getString(android.R.string.cancel) })
    }

    @Test
    fun `the order keeps what is not on show behind the one it followed`() {
        assertEquals(listOf("x", "c", "a", "b"), ShareTargets.merged(listOf("x", "a", "b", "c"), listOf("c", "a")))
        assertEquals(listOf("a", "b"), ShareTargets.merged(emptyList(), listOf("a", "b")))
    }

    @Test
    fun `targets and hidden apps are remembered`() {
        val host = Robolectric.buildActivity(ChromeComponentsTest.Host::class.java).setup().get()
        val link = ShareTargets.Link("app", "id", "PC")
        assertTrue(ShareTargets.saveLink(host, null, link, null))
        assertFalse(ShareTargets.saveLink(host, null, link, null))
        assertTrue(ShareTargets.saveLink(host, link.key, link.copy(name = "PC 2"), null))
        assertEquals(listOf("PC 2"), ShareTargets.links(host).map { it.name })
        ShareTargets.remove(host, link)
        assertTrue(ShareTargets.links(host).isEmpty())
        ShareTargets.setHidden(host, "k", true)
        assertEquals(listOf("k"), ShareTargets.hidden(host))
        ShareTargets.setHidden(host, "k", false)
        assertTrue(ShareTargets.hidden(host).isEmpty())
    }

    @Test
    fun `another destination takes the place and the edits along, and never replaces a pill`() {
        val host = Robolectric.buildActivity(ChromeComponentsTest.Host::class.java).setup().get()
        val a = ShareTargets.Link("app", "a", "A", "cGlj")
        val b = ShareTargets.Link("app", "b", "B")
        val edit = ShareTargets.Edit(name = "Mine", icon = "star", color = 0xFF3399FF.toInt(), colorsText = true)
        ShareTargets.saveLink(host, null, b, null)
        ShareTargets.saveLink(host, null, a, edit)
        ShareTargets.setOrder(host, listOf("x", a.key, b.key))
        assertEquals(listOf(b, a), ShareTargets.links(host))
        assertEquals(edit, ShareTargets.edits(host)[a.key])
        assertFalse(ShareTargets.saveLink(host, a.key, b, edit))
        val c = a.copy(destination = "c")
        assertTrue(ShareTargets.saveLink(host, a.key, c, edit))
        assertEquals(listOf("x", c.key, b.key), ShareTargets.order(host))
        assertEquals(mapOf(c.key to edit), ShareTargets.edits(host))
        ShareTargets.remove(host, c)
        assertEquals(listOf("x", b.key), ShareTargets.order(host))
        assertTrue(ShareTargets.edits(host).isEmpty())
    }
}
