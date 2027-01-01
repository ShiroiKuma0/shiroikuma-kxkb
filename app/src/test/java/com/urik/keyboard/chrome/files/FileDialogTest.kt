package com.urik.keyboard.chrome.files

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeComponentsTest
import com.urik.keyboard.chrome.ChromeRole
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The file dialog in its three forms, at the sizes of the Mate XT, folded and open. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FileDialogTest {
    private lateinit var host: ChromeComponentsTest.Host
    private val root: File get() = Environment.getExternalStorageDirectory()
    private var answer: List<File>? = null

    @Before
    fun files() {
        host = Robolectric.buildActivity(ChromeComponentsTest.Host::class.java).setup().get()
        val dir = File(root, "保存").apply { mkdirs() }
        listOf("shiroikuma-kxkb_2026-12-30_08-00-00.zip", "shiroikuma-kxkb_2026-12-31_08-00-00.zip", "shiroikuma-moji_2026-12-31.zip", "notes -- 相撲 2019.pdf", ".hidden", "字体.ttf", "clip.mp4")
            .forEach { File(dir, it).writeText("x".repeat(2000)) }
        listOf("Archive", "Sumō -- 相撲", "2026", "文書").forEach { File(dir, it).mkdirs() }
        File(dir, "文書/sumo -- 相撲 [227].txt").writeText("x")
        repeat(30) { File(dir, "Archive/recording-%02d.ogg".format(it)).writeText("x") }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun until(what: String, there: () -> Boolean) {
        repeat(500) {
            idle()
            if (there()) return
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
        }
        throw AssertionError("never: $what")
    }

    private fun open(request: FileRequest): FileDialog {
        val d = FileDialog(host, request) { answer = it }
        d.show()
        lay(d)
        until("read") { lay(d); texts(d).none { it == host.getString(R.string.files_reading) } && texts(d).any { it.startsWith("Archive") || it.startsWith("recording") } }
        return d
    }

    private fun lay(d: Dialog): View {
        val v = d.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        val m = host.resources.displayMetrics
        repeat(3) {
            v.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(m.heightPixels, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, m.widthPixels, m.heightPixels)
            idle()
        }
        return v
    }

    private fun draw(d: Dialog, name: String) {
        val v = lay(d)
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap))
        // No pill cuts its label.
        for (t in views(d).filterIsInstance<TextView>()) {
            if (t.background == null || t is EditText) continue
            val needed = t.paint.measureText(t.text.toString()) + t.compoundPaddingLeft + t.compoundPaddingRight
            assertTrue("${t.text} is cut: ${t.width} < $needed", t.width + 1 >= needed)
        }
        System.getenv("KXKB_RENDER_DIR")?.let { dir -> File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun walk(v: View, out: MutableList<View> = mutableListOf()): List<View> {
        if (v.visibility != View.VISIBLE) return out
        out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), out)
        return out
    }

    private fun views(d: Dialog) = walk(d.window!!.decorView)
    private fun texts(d: Dialog) = views(d).filterIsInstance<TextView>().map { it.text.toString() }
    private fun view(d: Dialog, text: String) = views(d).filterIsInstance<TextView>().first { it.text.toString() == text }

    private fun tap(d: Dialog, text: String) {
        var v: View? = view(d, text)
        while (v != null && !v.hasOnClickListeners()) v = v.parent as? View
        v!!.performClick()
        idle()
        lay(d)
    }

    private fun tool(d: Dialog, label: Int) {
        views(d).first { it.contentDescription == host.getString(label) }.performClick()
        idle()
        lay(d)
    }

    private val backup get() = FileRequest(FileMode.OPEN, host.getString(R.string.files_what_backup), File(root, "保存").path, endings = setOf("zip"), prefix = "shiroikuma-kxkb_")

    @Test
    @Config(qualifiers = "w392dp-h872dp-xxhdpi")
    fun `a file is opened, and only one that can be`() {
        val d = open(backup)
        draw(d, "open-folded")
        val main = view(d, host.getString(R.string.files_open))
        assertFalse(main.isEnabled)
        tap(d, "shiroikuma-kxkb_2026-12-31_08-00-00.zip")
        assertTrue(main.isEnabled)
        draw(d, "open-folded-marked")
        tap(d, host.getString(R.string.files_open))
        assertEquals(listOf("shiroikuma-kxkb_2026-12-31_08-00-00.zip"), answer?.map { it.name })
        assertFalse(d.isShowing)
    }

    @Test
    @Config(qualifiers = "ja-w680dp-h744dp-xxhdpi")
    fun `a directory is chosen`() {
        val d = open(FileRequest(FileMode.DIRECTORY, host.getString(R.string.files_what_backup_dir), File(root, "保存").path))
        draw(d, "directory-half")
        tap(d, "Archive")
        until("entered") { lay(d); texts(d).any { it.startsWith("recording") } }
        draw(d, "directory-half-long")
        tap(d, host.getString(R.string.files_use))
        assertEquals(File(root, "保存/Archive"), answer?.single())
        assertEquals(File(root, "保存/Archive").path, FileDialogPrefs.used(host).first())
    }

    @Test
    @Config(qualifiers = "w1008dp-h700dp-xhdpi")
    fun `a file is saved, and one that is there is asked about`() {
        val d = open(FileRequest(FileMode.SAVE, host.getString(R.string.files_what_settings_save), File(root, "保存").path, name = "clip.mp4"))
        draw(d, "save-open")
        assertEquals("clip.mp4", d.present().name)
        tap(d, host.getString(R.string.files_save))
        assertTrue(d.isShowing)
        val asked = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(host.getString(R.string.files_replace), asked.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        asked.dismiss()
        views(d).filterIsInstance<EditText>().first().setText("new.json")
        tap(d, host.getString(R.string.files_save))
        assertEquals("new.json", answer?.single()?.name)
    }

    @Test
    @Config(qualifiers = "w392dp-h872dp-xxhdpi")
    fun `the menus stay inside and the look is kept`() {
        val d = open(backup)
        tool(d, R.string.files_sort)
        draw(d, "menu-order")
        d.onBackPressedDispatcher.onBackPressed()
        assertTrue(d.isShowing)
        tool(d, R.string.files_look)
        draw(d, "menu-look")
        tap(d, host.getString(R.string.files_look_tiles))
        assertEquals(SkFiles.Look.TILES, FileDialogPrefs.look(host, FileDialogPrefs.Use.OPEN))
        draw(d, "look-tiles")
        tool(d, R.string.files_places)
        draw(d, "menu-places")
        d.onBackPressedDispatcher.onBackPressed()
        tool(d, R.string.files_look)
        tap(d, host.getString(R.string.files_look_compact))
        draw(d, "look-compact")
        d.onBackPressedDispatcher.onBackPressed()
        assertFalse(d.isShowing)
        assertNull(answer)
    }

    @Test
    @Config(qualifiers = "w680dp-h744dp-xxhdpi")
    fun `it searches by name, tags and regex`() {
        val d = open(FileRequest(FileMode.DIRECTORY, "x", File(root, "保存").path))
        tool(d, R.string.files_search_tool)
        draw(d, "search-empty")
        val field = views(d).filterIsInstance<EditText>().first()
        field.setText("sumo")
        until("found") { lay(d); texts(d).any { it.startsWith("sumo -- 相撲 [227]") } }
        draw(d, "search-name")
        field.setText("-- 相撲")
        until("found by tag") { lay(d); texts(d).any { it.startsWith("notes -- 相撲") } && texts(d).any { it == host.getString(R.string.files_search_results) } }
        draw(d, "search-tags")
        views(d).filterIsInstance<TextView>().first { it.text.toString() == host.getString(R.string.files_search_all_tags) }.performClick()
        draw(d, "search-all-tags")
        d.onBackPressedDispatcher.onBackPressed()
        assertTrue(d.isShowing)
        tap(d, host.getString(R.string.files_search_how))
        draw(d, "search-how")
        d.onBackPressedDispatcher.onBackPressed()
        field.setText("")
        tap(d, "^…$  " + host.getString(R.string.files_search_regex))
        field.setText("[")
        until("refused") { lay(d); texts(d).any { it.startsWith(host.getString(R.string.files_search_regex_error, "").take(8)) } }
        draw(d, "search-regex-error")
        tool(d, R.string.files_search_end)
        assertTrue(texts(d).any { it.startsWith("Archive") })
    }

    @Test
    @Config(qualifiers = "w872dp-h392dp-land-xxhdpi")
    fun `in little room the list keeps its place`() {
        val d = open(backup)
        draw(d, "open-low")
        assertFalse(texts(d).contains(host.getString(R.string.files_open_title)))
        assertNotNull(view(d, host.getString(R.string.files_open)))
        assertEquals(ChromeColors[ChromeRole.FILE_SURROUND], (lay(d).background as android.graphics.drawable.ColorDrawable).color)
    }

    @Test
    fun `a request survives its bundle`() {
        val r = backup.copy(extra = "a,b", several = true, name = "n")
        assertEquals(r, FileRequest.of(r.toBundle()))
    }
}
