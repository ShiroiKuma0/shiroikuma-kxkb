package com.urik.keyboard.ui.keyboard.components

import android.view.MotionEvent
import android.widget.Button
import com.urik.keyboard.R
import com.urik.keyboard.model.KeyboardKey
import com.urik.keyboard.service.CharacterVariationService
import com.urik.keyboard.service.LanguageManager
import com.urik.keyboard.theme.Default
import com.urik.keyboard.theme.KeyboardTheme
import com.urik.keyboard.theme.ThemeManager
import com.urik.keyboard.utils.CacheMemoryManager
import kotlinx.coroutines.flow.MutableStateFlow
import android.os.Looper
import org.junit.Assert.assertEquals
import org.robolectric.Shadows.shadowOf
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ClusterTypingSlipTest {
    private lateinit var manager: KeyboardLayoutManager
    private val typed = mutableListOf<String>()
    private var midWord = false

    @Before
    fun setup() {
        manager = createManager()
        manager.isMidWord = { midWord }
    }

    private fun createManager(): KeyboardLayoutManager {
        val context = RuntimeEnvironment.getApplication()
        val languageManager = mock<LanguageManager>()
        whenever(languageManager.currentLayoutLanguage).thenReturn(MutableStateFlow("en"))
        val themeManager = mock<ThemeManager>()
        whenever(themeManager.currentTheme).thenReturn(MutableStateFlow<KeyboardTheme>(Default))
        return KeyboardLayoutManager(
            context = context,
            onKeyClick = { key -> typed.add((key as KeyboardKey.Character).value) },
            onAcceleratedDeletionChanged = {},
            onSymbolsLongPress = {},
            characterVariationService = mock<CharacterVariationService>(),
            languageManager = languageManager,
            themeManager = themeManager,
            cacheMemoryManager = CacheMemoryManager(context)
        )
    }

    private fun motionEvent(action: Int, x: Float = 100f, y: Float = 100f): MotionEvent =
        MotionEvent.obtain(0L, 0L, action, x, y, 0)

    private fun buttonFor(key: KeyboardKey): Button {
        val button = Button(RuntimeEnvironment.getApplication())
        button.setTag(R.id.key_data, key)
        return button
    }

    private val ert = KeyboardKey.FlickKey(
        center = "r", up = "8", right = "t", down = null, left = "e",
        type = KeyboardKey.KeyType.LETTER, clusterMains = "ert"
    )
    private val dfg = KeyboardKey.FlickKey(
        center = "f", up = "4", right = "g", down = null, left = "d",
        type = KeyboardKey.KeyType.LETTER, clusterMains = "dfg",
        bindings = mapOf("down" to KeyboardKey.FlickBinding.Action("paste"))
    )
    private val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    private fun flickButton(key: KeyboardKey.FlickKey) =
        buttonFor(key).apply { setOnTouchListener(manager.flickTouchListener(key)) }

    private fun Button.touch(action: Int, dxDp: Float = 0f, dyDp: Float = 0f) {
        val event = motionEvent(action, 100f + dxDp * density, 100f + dyDp * density)
        dispatchTouchEvent(event)
        event.recycle()
    }

    private fun Button.slide(dyDp: Float) {
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_UP, dyDp = dyDp)
    }

    @Test
    fun `a slip upwards in the middle of a word types the letter, a clear swipe the number`() {
        midWord = true
        flickButton(ert).slide(-25f)
        flickButton(ert).slide(-45f)
        assertEquals(listOf("r", "8"), typed)
    }

    @Test
    fun `outside a word a short swipe types the number`() {
        flickButton(ert).slide(-25f)
        assertEquals(listOf("8"), typed)
    }

    @Test
    fun `a slip never runs an action in the middle of a word`() {
        midWord = true
        flickButton(dfg).slide(25f)
        assertEquals(listOf("f"), typed)
    }

    @Test
    fun `a letter on the up direction and the side letters keep the short swipe`() {
        midWord = true
        flickButton(ert.copy(up = "é")).slide(-25f)
        val side = flickButton(ert)
        side.touch(MotionEvent.ACTION_DOWN)
        side.touch(MotionEvent.ACTION_UP, dxDp = 25f)
        assertEquals(listOf("é", "t"), typed)
    }

    @Test
    fun `overlapping presses both type their letter in the order pressed`() {
        val first = flickButton(ert)
        val second = flickButton(dfg)
        first.touch(MotionEvent.ACTION_DOWN, dyDp = -30f)
        second.touch(MotionEvent.ACTION_DOWN, dyDp = 30f)
        first.touch(MotionEvent.ACTION_UP, dyDp = -30f)
        second.touch(MotionEvent.ACTION_UP, dyDp = 30f)
        assertEquals(listOf("r", "f"), typed)
    }

    @Test
    fun `a press that overlapped survives the redraw of the board`() {
        val first = flickButton(ert)
        val second = flickButton(dfg)
        first.touch(MotionEvent.ACTION_DOWN)
        second.touch(MotionEvent.ACTION_DOWN)
        manager.cleanupButton(second)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("r", "f"), typed)
    }
}
