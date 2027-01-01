package com.urik.keyboard.chrome.files

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.urik.keyboard.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class FileAccessTest {
    class Start : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_Urik_NoActionBar)
            super.onCreate(savedInstanceState)
            FileAccess.atStart(this, entry = true, restored = savedInstanceState != null)
        }
    }

    @Before
    fun fresh() {
        FileAccess.checked = false
        FileAccess.missing = { true }
        ShadowDialog.reset()
    }

    @After
    fun back() {
        FileAccess.missing = real
    }

    private val real = FileAccess.missing

    private fun open() = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing } as AlertDialog?

    @Test
    fun `it is asked at the start, and granting opens Android's page for this app`() {
        val a = Robolectric.buildActivity(Start::class.java).setup().get()
        open()!!.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()
        val page: Intent = shadowOf(a).nextStartedActivity
        assertEquals(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, page.action)
        assertEquals("package:" + a.packageName, page.dataString)
        assertNull(open())
    }

    @Test
    fun `an open question outlives a fold, one answered does not come back before the next start`() {
        val c = Robolectric.buildActivity(Start::class.java).setup()
        val first = open()!!
        c.recreate()
        assertFalse(first.isShowing)
        open()!!.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        ShadowLooper.idleMainLooper()
        c.recreate()
        assertNull(open())
        Robolectric.buildActivity(Start::class.java).setup()
        assertTrue(open()!!.isShowing)
    }

    @Test
    fun `nothing is asked once it is granted`() {
        FileAccess.missing = { false }
        Robolectric.buildActivity(Start::class.java).setup()
        assertNull(open())
    }

    @Test
    fun `a screen back from the recent apps counts once the process had ended`() {
        assertTrue(FileAccess.isStart(entry = false, restored = true, asking = false))
        assertFalse(FileAccess.isStart(entry = false, restored = false, asking = false))
        FileAccess.checked = true
        assertFalse(FileAccess.isStart(entry = true, restored = true, asking = false))
        assertTrue(FileAccess.isStart(entry = true, restored = false, asking = false))
    }
}
