package com.urik.keyboard

import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons.Does
import com.urik.keyboard.chrome.ChromeIcons.Icon
import com.urik.keyboard.chrome.Tiles
import com.urik.keyboard.chrome.files.FileAccess
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.urik.keyboard.utils.KxkbToast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.card.MaterialCardView
import com.urik.keyboard.data.KeyboardRepository
import com.urik.keyboard.model.KeyboardKey
import com.urik.keyboard.model.KeyboardMode
import com.urik.keyboard.settings.SettingsActivity
import com.urik.keyboard.settings.TipsSheet
import com.urik.keyboard.settings.theme.KeyboardPreviewRenderer
import com.urik.keyboard.settings.theme.ThemePickerActivity
import com.urik.keyboard.theme.ThemeManager
import com.urik.keyboard.utils.ErrorLogger
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var spellCheckManager: com.urik.keyboard.service.SpellCheckManager

    @Inject
    lateinit var themeManager: ThemeManager

    @Inject
    lateinit var keyboardRepository: KeyboardRepository

    private var previewContainer: MaterialCardView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val mainLayout = createMainLayout()
        setContentView(mainLayout)
        applyWindowInsets(mainLayout)
        FileAccess.atStart(this, entry = true, restored = savedInstanceState != null)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                themeManager.currentTheme.collect { _ ->
                    updatePreview()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        previewContainer = null
    }

    /** One column that scrolls: the name, the icon, the keyboard as it looks now, then the tiles. */
    private fun createMainLayout(): ScrollView = ScrollView(this).apply {
        setBackgroundColor(ChromeColors.background)
        isFillViewport = true
        clipToPadding = false

        val isPortrait =
            resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        column.addView(TextView(context).apply {
            text = context.getString(R.string.ime_label)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ChromeColors.heading)
            gravity = Gravity.CENTER
        })
        column.addView(
            ImageView(context).apply { setImageResource(R.mipmap.ic_launcher_round) },
            LinearLayout.LayoutParams(dpToPx(80), dpToPx(80)).apply {
                setMargins(0, dpToPx(12), 0, dpToPx(16))
                gravity = Gravity.CENTER_HORIZONTAL
            }
        )
        if (isPortrait) column.addView(createKeyboardPreviewCard())
        column.addView(
            createActions(),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(20) }
        )
        addView(column)
    }

    private fun createKeyboardPreviewCard(): MaterialCardView {
        val card =
            MaterialCardView(this).apply {
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )

                cardElevation = dpToPx(4).toFloat()
                radius = dpToPx(12).toFloat()

                setOnClickListener {
                    val intent = Intent(context, ThemePickerActivity::class.java)
                    startActivity(intent)
                }

                val containerLayout =
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams =
                            LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            )
                    }

                addView(containerLayout)
            }

        previewContainer = card
        return card
    }

    private fun updatePreview() {
        val container = previewContainer ?: return

        lifecycleScope.launch {
            val layout =
                keyboardRepository
                    .getLayoutForMode(
                        KeyboardMode.LETTERS,
                        Locale.forLanguageTag("en"),
                        KeyboardKey.ActionType.ENTER
                    ).getOrNull()

            if (layout != null) {
                val theme = themeManager.currentTheme.value
                val renderer = KeyboardPreviewRenderer(this@MainActivity)
                val preview = renderer.createPreviewView(layout, theme)

                val containerLayout = container.getChildAt(0) as? LinearLayout ?: return@launch
                containerLayout.removeAllViews()
                containerLayout.addView(preview)

                val themeNameTextView =
                    TextView(this@MainActivity).apply {
                        text = theme.displayName
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        setTextColor(theme.colors.suggestionText)
                        setBackgroundColor(theme.colors.suggestionBarBackground)
                        gravity = Gravity.CENTER
                        val padding = dpToPx(12)
                        setPadding(0, padding, 0, padding)
                        layoutParams =
                            LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            )
                    }

                containerLayout.addView(themeNameTextView)
            }
        }
    }

    /** What can be done from here: the kxkb UI first and heavy, then the settings, then the rest. */
    private fun createActions(): LinearLayout = Tiles.grid(
        this,
        main = tile(R.string.keyboard_ui_settings_title, R.string.start_ui_note, Icon.PALETTE, Does.VIEW) {
            startActivity(SettingsActivity.createIntent(this, SettingsActivity.PAGE_KEYBOARD_UI))
        },
        others = listOf(
            tile(R.string.open_settings, R.string.start_settings_note, Icon.SLIDERS, Does.CONTACT) {
                startActivity(SettingsActivity.createIntent(this))
            },
            tile(R.string.enable_keyboard_title, R.string.start_enable_note, Icon.KEYBOARD, Does.CONNECT) {
                openKeyboardSettings()
            },
            tile(R.string.tips_title, R.string.start_tips_note, Icon.INFO, Does.SHARE) { TipsSheet.show(this) },
            tile(R.string.about_button, R.string.start_about_note, Icon.BOOK, Does.MESSAGE) {
                startActivity(Intent(this, com.urik.keyboard.settings.AboutActivity::class.java))
            }
        )
    )

    private fun tile(title: Int, note: Int, icon: Icon, does: Does, onClick: () -> Unit) =
        Tiles.Tile(getString(title), getString(note), icon, does, onClick)

    private fun openKeyboardSettings() {
        try {
            val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
            startActivity(intent)
        } catch (e: Exception) {
            ErrorLogger.logException(
                component = "MainActivity",
                severity = ErrorLogger.Severity.LOW,
                exception = e,
                context = mapOf("operation" to "openKeyboardSettings")
            )
            KxkbToast.show(this, R.string.error_opening_settings)
        }
    }

    private fun applyWindowInsets(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            val basePadding = dpToPx(BASE_PADDING_DP)
            v.setPadding(
                basePadding + insets.left,
                basePadding + insets.top,
                basePadding + insets.right,
                basePadding + insets.bottom
            )
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    companion object {
        private const val BASE_PADDING_DP = 24
    }
}
