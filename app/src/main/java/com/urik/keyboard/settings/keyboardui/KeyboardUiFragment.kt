package com.urik.keyboard.settings.keyboardui

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.graphics.Typeface
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.urik.keyboard.ui.keyboard.components.CorrectionStripView
import com.urik.keyboard.ui.keyboard.components.HapticSignature
import com.urik.keyboard.utils.KxkbToast
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromePageState
import android.widget.LinearLayout
import com.urik.keyboard.chrome.Pills
import com.urik.keyboard.chrome.LanguagePicker
import com.urik.keyboard.chrome.ChromeArea
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.SectionIndex
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import android.content.Context
import com.urik.keyboard.R
import com.urik.keyboard.automation.AutomationAuth
import com.urik.keyboard.data.BfuLayoutPrefs
import com.urik.keyboard.data.CustomLayoutStore
import com.urik.keyboard.data.LayoutRegistry
import com.urik.keyboard.model.KeyboardDisplayMode
import com.urik.keyboard.service.CustomSuggestionDefaults
import com.urik.keyboard.service.GeometryBucket
import com.urik.keyboard.service.KeyboardFonts
import com.urik.keyboard.service.LanguageManager
import com.urik.keyboard.settings.SettingsEventHandler
import com.urik.keyboard.utils.LanguageDisplayNames
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * "Keyboard UI" settings — per-geometry size & look sliders. Edits the per-geometry baseline knobs in the
 * look store (see [KeyboardUiViewModel]); changes live-apply to the running keyboard via the store flow.
 */
@AndroidEntryPoint
class KeyboardUiFragment : PreferenceFragmentCompat() {
    private lateinit var viewModel: KeyboardUiViewModel
    private lateinit var eventHandler: SettingsEventHandler

    @Inject lateinit var languageManager: LanguageManager

    /** One custom-suggestion editor per active language, keyed by base language code. */
    private val customSuggestionPrefs = linkedMapOf<String, EditTextPreference>()

    private lateinit var applyEverywherePref: SwitchPreferenceCompat
    private lateinit var geometryPref: ListPreference
    private lateinit var modePref: ListPreference
    private lateinit var resetPref: Preference
    private lateinit var heightPref: SeekBarPreference
    private lateinit var topRowHeightPref: SeekBarPreference
    private lateinit var bottomRowHeightPref: SeekBarPreference
    private lateinit var widthPref: SeekBarPreference
    private lateinit var splitPref: SeekBarPreference
    private lateinit var splitSolidPref: SwitchPreferenceCompat
    private lateinit var liftPref: SeekBarPreference
    private lateinit var spacingHPref: SeekBarPreference
    private lateinit var spacingVPref: SeekBarPreference
    private lateinit var fontPref: SeekBarPreference
    private lateinit var primaryOffsetXPref: SeekBarPreference
    private lateinit var primaryOffsetYPref: SeekBarPreference
    private lateinit var compassFontPref: SeekBarPreference
    private lateinit var stripFontPref: SeekBarPreference
    private lateinit var hintPref: SeekBarPreference
    private lateinit var hintFontPref: Preference
    private lateinit var hintWeightPref: SeekBarPreference
    private lateinit var hintColorPref: ColorSwatchPreference
    private lateinit var fontFamilyPref: Preference
    private lateinit var cornerPref: SeekBarPreference
    private lateinit var borderPref: SeekBarPreference
    private lateinit var weightPref: SeekBarPreference
    private lateinit var keyboardBgColorPref: ColorSwatchPreference
    private lateinit var keyBgColorPref: ColorSwatchPreference
    private lateinit var functionalKeyBgColorPref: ColorSwatchPreference
    private lateinit var keyTextColorPref: ColorSwatchPreference
    private lateinit var keyBorderColorPref: ColorSwatchPreference
    private lateinit var capsLockShiftColorPref: ColorSwatchPreference
    private lateinit var keyPreviewPref: SwitchPreferenceCompat
    private lateinit var charCardPref: SwitchPreferenceCompat
    private lateinit var charCardBaselinePref: ColorSwatchPreference
    private lateinit var charCardSizePref: SeekBarPreference
    private lateinit var charCardCompassPref: SwitchPreferenceCompat
    private lateinit var emojiButtonPref: SwitchPreferenceCompat
    private lateinit var correctionStripPref: SwitchPreferenceCompat
    private lateinit var correctionStripHeightPref: SeekBarPreference
    private lateinit var correctionAlarmPref: SwitchPreferenceCompat
    private lateinit var correctionAlarmStrengthPref: SeekBarPreference
    private lateinit var hintTopColorPref: ColorSwatchPreference
    private lateinit var hintTopScalePref: SeekBarPreference
    private lateinit var hintTopFontPref: Preference
    private lateinit var hintBottomColorPref: ColorSwatchPreference
    private lateinit var hintBottomScalePref: SeekBarPreference
    private lateinit var hintBottomFontPref: Preference
    // Compass-key positions.
    private lateinit var topRowPositionPref: SeekBarPreference
    private lateinit var bottomRowPositionPref: SeekBarPreference
    private lateinit var leftColumnPositionPref: SeekBarPreference
    private lateinit var rightColumnPositionPref: SeekBarPreference
    // Cluster-key main-character positions.
    private lateinit var clusterLeftPref: SeekBarPreference
    private lateinit var clusterRightPref: SeekBarPreference
    private lateinit var clusterSwipePref: SeekBarPreference
    // Suggestion / candidate bar.
    private lateinit var suggestionHeightPref: SeekBarPreference
    private lateinit var suggestionBgPref: ColorSwatchPreference
    private lateinit var suggestionFontPref: Preference
    private lateinit var suggestionWeightPref: SeekBarPreference
    private lateinit var suggestionSizePref: SeekBarPreference
    private lateinit var suggestionColorPref: ColorSwatchPreference
    private lateinit var voiceUnsurePref: ColorSwatchPreference
    private lateinit var voiceUnknownPref: ColorSwatchPreference
    private lateinit var voiceReplacedPref: ColorSwatchPreference
    private lateinit var voiceCorrectedPref: ColorSwatchPreference
    // Custom-suggestion rows are per-language (built into customSuggestionPrefs at onCreatePreferences).
    // Library screen look (app-wide, not per-geometry).
    private lateinit var libSepColorPref: ColorSwatchPreference
    private lateinit var libSepThicknessPref: SeekBarPreference
    private lateinit var libRowSpacingPref: SeekBarPreference
    private lateinit var libIndentPref: SeekBarPreference
    private lateinit var libHeadingFontPref: Preference
    private lateinit var libHeadingWeightPref: SeekBarPreference
    private lateinit var libHeadingSizePref: SeekBarPreference
    private lateinit var libHeadingColorPref: ColorSwatchPreference
    private lateinit var libNameFontPref: Preference
    private lateinit var libNameWeightPref: SeekBarPreference
    private lateinit var libNameSizePref: SeekBarPreference
    private lateinit var libNameColorPref: ColorSwatchPreference
    private lateinit var libBadgeFontPref: Preference
    private lateinit var libBadgeWeightPref: SeekBarPreference
    private lateinit var libBadgeSizePref: SeekBarPreference
    private lateinit var libBadgeColorPref: ColorSwatchPreference
    private var testField: EditText? = null

    /** Where a freshly imported font is applied — set per font picker before launching the SAF import. */
    private var onFontImported: (String) -> Unit = {}

    private val importFontLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { handleFontImport(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[KeyboardUiViewModel::class.java]
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        // A bottom test field so the keyboard shows over this screen and slider changes preview live.
        val preferenceView = super.onCreateView(inflater, container, savedInstanceState)
        val wrapper = inflater.inflate(R.layout.preference_fragment_with_test_field, container, false)
        val preferenceContainer = wrapper.findViewById<ViewGroup>(R.id.preference_container)
        preferenceContainer.addView(preferenceView)
        testField = wrapper.findViewById(R.id.test_field)
        return wrapper
    }

    /**
     * Every row in the black-yellow settings-row style (白い熊's black-yellow-theme rules, 2026-11-09): a row
     * that carries an explanation gets a bold label and the thin dim-gold rule down its left edge, a row
     * without one keeps a plain label (its rule slot stays, invisible, so every label lines up), and a
     * switch loses the platform's 48 dp minimum so the row is only as tall as its text.
     */
    override fun onCreateAdapter(preferenceScreen: PreferenceScreen): RecyclerView.Adapter<*> =
        object : PreferenceGroupAdapter(preferenceScreen) {
            override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
                super.onBindViewHolder(holder, position)
                holder.findViewById(R.id.kxkb_underline)?.setBackgroundColor(ChromeColors.headingRule)
                val rule = holder.findViewById(R.id.kxkb_rule) ?: return
                val summary = holder.findViewById(android.R.id.summary) as? TextView
                val explained = summary != null && summary.visibility == View.VISIBLE && !summary.text.isNullOrEmpty()
                // A loose note (no label of its own) is dim gold too, but carries no rule.
                val isNote = getItem(position)?.title.isNullOrEmpty()
                rule.visibility = if (explained && !isNote) View.VISIBLE else View.INVISIBLE
                (holder.findViewById(android.R.id.title) as? TextView)
                    ?.setTypeface(null, if (explained) Typeface.BOLD else Typeface.NORMAL)
                holder.findViewById(androidx.preference.R.id.switchWidget)?.apply {
                    minimumHeight = 0
                    (this as? TextView)?.minHeight = 0
                }
                // Every row carries an icon coloured by what the row does; a note has none.
                val pref = getItem(position)
                holder.findViewById(R.id.kxkb_icon)?.let { iconView ->
                    val icon = pref?.let { p -> if (p.title.isNullOrEmpty()) null else iconOf(p) }
                    if (icon == null) {
                        iconView.visibility = View.INVISIBLE
                    } else {
                        iconView.visibility = View.VISIBLE
                        iconView.background = ChromeIcons.drawable(requireContext(), icon.first, icon.second)
                    }
                }
                // The settable roles: the rule and the explanation share the note colour.
                rule.setBackgroundColor(ChromeColors.note)
                summary?.setTextColor(ChromeColors.note)
                (holder.findViewById(android.R.id.title) as? TextView)?.setTextColor(ChromeColors.text)
            }
        }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)

        eventHandler = SettingsEventHandler(requireContext())

        // The very top of the page: the link to the keyboard's own settings (the first, thick pill), then the
        // chip index of the sections below.
        linkPref =
            KxkbActionPreference(context, main = true, opens = true, icon = ChromeIcons.Icon.SLIDERS).apply {
                key = "kb_ui_app_settings"
                title = resources.getString(R.string.chrome_app_settings)
                summary = resources.getString(R.string.chrome_app_settings_summary)
                setOnPreferenceClickListener {
                    parentFragmentManager
                        .beginTransaction()
                        .replace(R.id.settings_container, com.urik.keyboard.settings.MainSettingsFragment())
                        .addToBackStack(null)
                        .commit()
                    true
                }
            }
        indexPref = SectionIndexPreference(context).apply { key = "kb_ui_section_index" }
        aboutPref = AboutPreference(context).apply { key = "kb_ui_about" }
        screen.addPreference(linkPref!!)
        screen.addPreference(indexPref!!)
        screen.addPreference(aboutPref!!)

        // The first section, and so the first chip: the language of the app's own pages.
        val languageCategory = section("kb_ui_cat_language", resources.getString(R.string.keyboard_ui_app_language))
        screen.addPreference(languageCategory)
        languageCategory.addPreference(
            KxkbActionPreference(context, main = true, opens = true, icon = ChromeIcons.Icon.GLOBE, does = ChromeIcons.Does.CONTACT).apply {
                key = "kb_ui_app_language"
                title = resources.getString(R.string.chrome_language_row, LanguagePicker.currentName(context))
                summary = resources.getString(R.string.chrome_language_row_summary)
                setOnPreferenceClickListener {
                    LanguagePicker.show(requireContext())
                    true
                }
            }
        )

        // Top of the page: the Export / import section (back up & restore colours, layouts, dicts…) — a
        // real heading like Geometry, with the navigation row beneath it.
        val exportImportCategory =
            section("kb_ui_cat_export_import", resources.getString(R.string.export_import_title))
        val exportImportPref =
            KxkbActionPreference(
                context, main = true, opens = true, icon = ChromeIcons.Icon.EXPORT, does = ChromeIcons.Does.SHARE
            ).apply {
                key = "kb_ui_export_import"
                title = resources.getString(R.string.export_import_title)
                summary = resources.getString(R.string.export_import_summary)
                setOnPreferenceClickListener {
                    parentFragmentManager
                        .beginTransaction()
                        .replace(
                            R.id.settings_container,
                            com.urik.keyboard.settings.eximport.ExportImportFragment()
                        )
                        .addToBackStack(null)
                        .commit()
                    true
                }
            }

        // Below the Export/import entry, in the same section (this is a backup feature, so it lives where
        // backup lives — the sister-app convention): the automation surface, as contract v2 §2 lays it out.
        //
        // Three rows, in this order. The master switch now ships **ON** and the token is **opt-in**: a pasted
        // secret cannot survive a wipe, and the case this exists to serve is 応用管理 restoring this keyboard
        // AND its data onto a clean phone, where nothing has been configured and nobody has pasted anything.
        // The token row is hidden unless it is actually being asked for — a 48-character secret sitting under
        // an off switch only invites pasting it somewhere it will do nothing.
        val automationTokenPref =
            automationTokenPreference(context).apply {
                key = "kb_ui_automation_token"
                if (!AutomationAuth.requireToken(context)) hiddenRows += "kb_ui_automation_token"
            }
        val automationSwitchPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_automation_enabled"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb
                title = resources.getString(R.string.automation_export_title)
                summary = resources.getString(R.string.automation_export_summary)
                isChecked = AutomationAuth.enabled(context)
                setOnPreferenceChangeListener { _, value ->
                    AutomationAuth.setEnabled(context, value as Boolean)
                    true
                }
            }
        val automationTokenSwitchPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_automation_require_token"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb
                title = resources.getString(R.string.automation_require_token_title)
                summary = resources.getString(R.string.automation_require_token_summary)
                isChecked = AutomationAuth.requireToken(context)
                setOnPreferenceChangeListener { _, value ->
                    val on = value as Boolean
                    AutomationAuth.setRequireToken(context, on)
                    if (on) hiddenRows -= "kb_ui_automation_token" else hiddenRows += "kb_ui_automation_token"
                    sections.firstOrNull { it.key == "kb_ui_cat_export_import" }?.let { applyFold(it) }
                    true
                }
            }

        // The Voice input section (offline Whisper model setup + dictation options).
        val voiceCategory =
            section("kb_ui_cat_voice", resources.getString(R.string.voice_settings_title))
        val voicePref =
            KxkbActionPreference(
                context, main = true, opens = true, icon = ChromeIcons.Icon.MIC, does = ChromeIcons.Does.MESSAGE
            ).apply {
                key = "kb_ui_voice_input"
                title = resources.getString(R.string.voice_settings_title)
                summary = resources.getString(R.string.voice_settings_summary)
                setOnPreferenceClickListener {
                    parentFragmentManager
                        .beginTransaction()
                        .replace(
                            R.id.settings_container,
                            com.urik.keyboard.settings.voice.VoiceSettingsFragment()
                        )
                        .addToBackStack(null)
                        .commit()
                    true
                }
            }

        // The lock-screen (Direct Boot / before-first-unlock) keyboard section: which bundled layout the
        // keyboard shows before the device has been unlocked once. Written to device-protected storage, the
        // only store readable there; the picker offers bundled layouts only (see [bfuLayoutChoices]).
        val bfuCategory =
            section("kb_ui_cat_bfu", resources.getString(R.string.keyboard_ui_bfu_title))
        val bfuChoices = bfuLayoutChoices(context)
        // One board per fold state (白い熊, 2026-12-16), each changeable here: by default 10c閉 folded and
        // GNU 15c semi-folded and unfolded.
        BfuLayoutPrefs.migrateOpenTo15c(context)
        fun bfuPicker(prefKey: String, titleRes: Int, current: String, store: (String) -> Unit) =
            ListPreference(context).apply {
                key = prefKey
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb
                title = resources.getString(titleRes)
                dialogTitle = resources.getString(titleRes)
                entries = bfuChoices.map { it.second }.toTypedArray()
                entryValues = bfuChoices.map { it.first }.toTypedArray()
                // A pick whose layout has since vanished falls back to the default, same as the runtime does.
                value = current.takeIf { id -> bfuChoices.any { it.first == id } } ?: BfuLayoutPrefs.DEFAULT_LAYOUT_ID
                summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
                setOnPreferenceChangeListener { _, value ->
                    store(value as String)
                    true
                }
            }
        val bfuFoldedPref = bfuPicker(
            "kb_ui_bfu_layout_folded", R.string.keyboard_ui_bfu_layout_folded,
            BfuLayoutPrefs.foldedLayoutId(context)
        ) { BfuLayoutPrefs.setFoldedLayoutId(context, it) }
        val bfuSemiPref = bfuPicker(
            "kb_ui_bfu_layout_semi", R.string.keyboard_ui_bfu_layout_semi,
            BfuLayoutPrefs.semiLayoutId(context)
        ) { BfuLayoutPrefs.setSemiLayoutId(context, it) }
        val bfuPref = bfuPicker(
            "kb_ui_bfu_layout", R.string.keyboard_ui_bfu_layout,
            BfuLayoutPrefs.layoutId(context)
        ) { BfuLayoutPrefs.setLayoutId(context, it) }

        // The "Apply to all keyboards" section — its own divider block with the toggle beneath.
        val applyEverywhereCategory =
            section("kb_ui_cat_apply_everywhere", resources.getString(R.string.keyboard_ui_apply_everywhere))
        applyEverywherePref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_apply_everywhere"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb
                title = resources.getString(R.string.keyboard_ui_apply_everywhere)
                summaryOn = resources.getString(R.string.keyboard_ui_apply_everywhere_on)
                summaryOff = resources.getString(R.string.keyboard_ui_apply_everywhere_off)
            }

        val geometryCategory =
            section("kb_ui_cat_geometry", resources.getString(R.string.keyboard_ui_category_geometry))

        geometryPref =
            ListPreference(context).apply {
                key = "kb_ui_geometry"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb
                title = resources.getString(R.string.keyboard_ui_geometry)
                entries =
                    arrayOf(
                        resources.getString(R.string.keyboard_ui_geometry_folded_port),
                        resources.getString(R.string.keyboard_ui_geometry_folded_land),
                        resources.getString(R.string.keyboard_ui_geometry_semi_port),
                        resources.getString(R.string.keyboard_ui_geometry_semi_land),
                        resources.getString(R.string.keyboard_ui_geometry_unfolded_port),
                        resources.getString(R.string.keyboard_ui_geometry_unfolded_land)
                    )
                entryValues = GeometryBucket.entries.map { it.key }.toTypedArray()
                value = defaultGeometry()
                summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            }

        // --- KEYBOARD: whole-keyboard geometry, background, key spacing (per axis). ---
        val keyboardCategory = sectionCategory("kb_ui_cat_keyboard", R.string.keyboard_ui_section_keyboard)
        // Keyboard display mode — Standard / Split / One-handed left / One-handed right. Surfaces the same
        // global mode the one-handed toggle (Layout & input) and the space-slide Actions menu drive.
        modePref =
            ListPreference(context).apply {
                key = "kb_ui_mode"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb
                title = resources.getString(R.string.keyboard_ui_mode)
                entries =
                    arrayOf(
                        resources.getString(R.string.keyboard_ui_mode_standard),
                        resources.getString(R.string.keyboard_ui_mode_split),
                        resources.getString(R.string.keyboard_ui_mode_one_handed_left),
                        resources.getString(R.string.keyboard_ui_mode_one_handed_right),
                        resources.getString(R.string.keyboard_ui_mode_floating)
                    )
                entryValues =
                    arrayOf(
                        KeyboardDisplayMode.STANDARD.name,
                        KeyboardDisplayMode.SPLIT.name,
                        KeyboardDisplayMode.ONE_HANDED_LEFT.name,
                        KeyboardDisplayMode.ONE_HANDED_RIGHT.name,
                        KeyboardDisplayMode.FLOATING.name
                    )
                summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            }
        heightPref = seekBar("kb_ui_height", R.string.keyboard_ui_item_height, min = 50, max = 400)
        topRowHeightPref = seekBar("kb_ui_top_row_height", R.string.keyboard_ui_item_top_row_height, min = 50, max = 200)
        bottomRowHeightPref = seekBar("kb_ui_bottom_row_height", R.string.keyboard_ui_item_bottom_row_height, min = 50, max = 200)
        widthPref = seekBar("kb_ui_width", R.string.keyboard_ui_item_width, min = 50, max = 100)
        splitPref = seekBar("kb_ui_split", R.string.keyboard_ui_item_split, min = 0, max = 800)
        splitSolidPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_split_solid"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb_l2
                title = resources.getString(R.string.keyboard_ui_split_solid)
                summaryOn = resources.getString(R.string.keyboard_ui_split_solid_on)
                summaryOff = resources.getString(R.string.keyboard_ui_split_solid_off)
            }
        liftPref = seekBar("kb_ui_lift", R.string.keyboard_ui_bottom_lift, min = 0, max = 200)
        keyboardBgColorPref = colorPref("kb_ui_col_keyboard_bg", R.string.keyboard_ui_item_background)
        spacingHPref = seekBar("kb_ui_spacing_h", R.string.keyboard_ui_item_h_gap, min = 0, max = 300, sub = true)
        spacingVPref = seekBar("kb_ui_spacing_v", R.string.keyboard_ui_item_v_gap, min = 0, max = 300, sub = true)

        // --- KEYS: by function — primary char / secondary char / key body. ---
        val keysCategory = sectionCategory("kb_ui_cat_keys", R.string.keyboard_ui_category_keys)
        // Primary character.
        fontFamilyPref = fontEntry("kb_ui_font_family", R.string.keyboard_ui_item_font, sub = true)
        weightPref = seekBar("kb_ui_weight", R.string.keyboard_ui_item_weight, min = 100, max = 900, sub = true)
        fontPref = seekBar("kb_ui_font", R.string.keyboard_ui_item_size, min = 50, max = 400, sub = true)
        // Centred position sliders: neutral 0 in the middle, ± shifts the primary glyph (right/left, down/up).
        primaryOffsetXPref =
            seekBar("kb_ui_primary_off_x", R.string.keyboard_ui_item_h_pos, min = -24, max = 24, sub = true)
        primaryOffsetYPref =
            seekBar("kb_ui_primary_off_y", R.string.keyboard_ui_item_v_pos, min = -24, max = 24, sub = true)
        keyTextColorPref = colorPref("kb_ui_col_key_text", R.string.keyboard_ui_item_colour, sub = true)
        // Secondary character (general — the rows inherit these).
        hintFontPref = fontEntry("kb_ui_hint_font", R.string.keyboard_ui_item_font, sub = true)
        hintWeightPref = seekBar("kb_ui_hint_weight", R.string.keyboard_ui_item_weight, min = 100, max = 900, sub = true)
        hintPref = seekBar("kb_ui_hint", R.string.keyboard_ui_item_size, min = 50, max = 400, sub = true)
        hintColorPref = colorPref("kb_ui_hint_col", R.string.keyboard_ui_item_colour, sub = true)
        // Key body.
        keyBgColorPref = colorPref("kb_ui_col_key_bg", R.string.keyboard_ui_item_background, sub = true)
        functionalKeyBgColorPref =
            colorPref("kb_ui_col_functional_key_bg", R.string.keyboard_ui_item_functional_key_colour, sub = true)
        cornerPref = seekBar("kb_ui_corner", R.string.keyboard_ui_corner_radius, min = 0, max = 24, sub = true)
        borderPref = seekBar("kb_ui_border", R.string.keyboard_ui_border_width, min = 0, max = 8, sub = true)
        keyBorderColorPref = colorPref("kb_ui_col_key_border", R.string.keyboard_ui_item_border_colour, sub = true)
        capsLockShiftColorPref = colorPref("kb_ui_col_caps_shift", R.string.keyboard_ui_item_caps_shift, sub = true)

        // Popups (sub of Keys): the over-key popups — the on-press preview + the two long-press previews.
        keyPreviewPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_key_preview"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb_l2
                title = resources.getString(R.string.keyboard_ui_key_preview)
                summaryOn = resources.getString(R.string.keyboard_ui_key_preview_on)
                summaryOff = resources.getString(R.string.keyboard_ui_key_preview_off)
            }
        charCardPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_char_card"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb_l2
                title = resources.getString(R.string.keyboard_ui_char_card)
                summaryOn = resources.getString(R.string.keyboard_ui_char_card_on)
                summaryOff = resources.getString(R.string.keyboard_ui_char_card_off)
            }
        charCardSizePref = seekBar("kb_ui_char_card_size", R.string.keyboard_ui_item_char_card_size, min = 60, max = 150, sub = true)
        charCardCompassPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_char_card_compass"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb_l2
                title = resources.getString(R.string.keyboard_ui_char_card_compass)
                summaryOn = resources.getString(R.string.keyboard_ui_char_card_compass_on)
                summaryOff = resources.getString(R.string.keyboard_ui_char_card_compass_off)
            }
        charCardBaselinePref = colorPref("kb_ui_char_card_baseline", R.string.keyboard_ui_item_char_card_baseline, sub = true)
        compassFontPref = seekBar("kb_ui_compass_font", R.string.keyboard_ui_item_compass_font, min = 100, max = 400, sub = true)
        stripFontPref = seekBar("kb_ui_strip_font", R.string.keyboard_ui_item_strip_font, min = 100, max = 500, sub = true)

        emojiButtonPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_emoji_button"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb_l2
                title = resources.getString(R.string.keyboard_ui_emoji_button)
                summaryOn = resources.getString(R.string.keyboard_ui_emoji_button_on)
                summaryOff = resources.getString(R.string.keyboard_ui_emoji_button_off)
            }

        // --- ROWS: the horizontal bands, top to bottom — suggestion bar, then the secondary char rows. ---
        val rowsCategory = sectionCategory("kb_ui_cat_rows", R.string.keyboard_ui_section_rows)
        // Correction strip (the top-most row; cluster boards).
        correctionStripPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_correction_strip"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb_l2
                title = resources.getString(R.string.keyboard_ui_correction_strip)
                summary = resources.getString(R.string.keyboard_ui_correction_strip_summary)
            }
        correctionStripHeightPref = seekBar(
            "kb_ui_correction_height",
            R.string.keyboard_ui_item_height,
            min = CorrectionStripView.MIN_HEIGHT_DP,
            max = CorrectionStripView.MAX_HEIGHT_DP,
            sub = true
        )
        correctionAlarmPref =
            SwitchPreferenceCompat(context).apply {
                key = "kb_ui_correction_alarm"
                isPersistent = false
                layoutResource = R.layout.preference_item_kxkb_l2
                title = resources.getString(R.string.keyboard_ui_correction_alarm)
                summary = resources.getString(R.string.keyboard_ui_correction_alarm_summary)
            }
        correctionAlarmStrengthPref =
            seekBar("kb_ui_correction_alarm_strength", R.string.keyboard_ui_correction_alarm_strength, min = 1, max = 255, sub = true)
        // Suggestion bar.
        suggestionHeightPref = seekBar("kb_ui_sug_height", R.string.keyboard_ui_item_height, min = 50, max = 200, sub = true)
        suggestionBgPref = colorPref("kb_ui_sug_bg", R.string.keyboard_ui_item_background, sub = true)
        suggestionFontPref = fontEntry("kb_ui_sug_font", R.string.keyboard_ui_item_font, sub = true)
        suggestionWeightPref = seekBar("kb_ui_sug_weight", R.string.keyboard_ui_item_weight, min = 100, max = 900, sub = true)
        suggestionSizePref = seekBar("kb_ui_sug_size", R.string.keyboard_ui_item_size, min = 50, max = 400, sub = true)
        suggestionColorPref = colorPref("kb_ui_sug_col", R.string.keyboard_ui_item_colour, sub = true)
        voiceUnsurePref = colorPref("kb_ui_voice_unsure", R.string.keyboard_ui_item_voice_unsure, sub = true)
        voiceUnknownPref = colorPref("kb_ui_voice_unknown", R.string.keyboard_ui_item_voice_unknown, sub = true)
        voiceReplacedPref = colorPref("kb_ui_voice_replaced", R.string.keyboard_ui_item_voice_replaced, sub = true)
        voiceCorrectedPref =
            colorPref("kb_ui_voice_corrected", R.string.keyboard_ui_item_voice_corrected, sub = true)
        buildCustomSuggestionLangPrefs(context)
        hintTopColorPref = colorPref("kb_ui_hint_top_col", R.string.keyboard_ui_item_colour, sub = true)
        hintTopScalePref = seekBar("kb_ui_hint_top_size", R.string.keyboard_ui_item_size, min = 50, max = 400, sub = true)
        hintTopFontPref = fontEntry("kb_ui_hint_top_font", R.string.keyboard_ui_item_font, sub = true)
        hintBottomColorPref = colorPref("kb_ui_hint_bot_col", R.string.keyboard_ui_item_colour, sub = true)
        hintBottomScalePref = seekBar("kb_ui_hint_bot_size", R.string.keyboard_ui_item_size, min = 50, max = 400, sub = true)
        hintBottomFontPref = fontEntry("kb_ui_hint_bot_font", R.string.keyboard_ui_item_font, sub = true)

        // --- COMPASS KEYS: positions of the secondary-character rows / columns. ---
        val compassCategory = sectionCategory("kb_ui_cat_compass", R.string.keyboard_ui_section_compass)
        topRowPositionPref = seekBar("kb_ui_hint_top_dist", R.string.keyboard_ui_item_top_row_pos, min = 0, max = 60)
        bottomRowPositionPref = seekBar("kb_ui_hint_bot_dist", R.string.keyboard_ui_item_bottom_row_pos, min = 0, max = 60)
        leftColumnPositionPref = seekBar("kb_ui_hint_left_dist", R.string.keyboard_ui_item_left_col_pos, min = 0, max = 60)
        rightColumnPositionPref = seekBar("kb_ui_hint_right_dist", R.string.keyboard_ui_item_right_col_pos, min = 0, max = 60)

        // --- CLUSTER KEYS: individual main-character positions (rendered once cluster keys land). ---
        val clusterCategory = sectionCategory("kb_ui_cat_cluster", R.string.keyboard_ui_section_cluster)
        clusterLeftPref = seekBar("kb_ui_cluster_left", R.string.keyboard_ui_item_left_char_pos, min = 0, max = 48)
        clusterRightPref = seekBar("kb_ui_cluster_right", R.string.keyboard_ui_item_right_char_pos, min = 0, max = 48)
        clusterSwipePref = seekBar(
            "kb_ui_cluster_swipe",
            R.string.keyboard_ui_cluster_swipe,
            min = com.urik.keyboard.settings.KeyboardSettings.MIN_CLUSTER_SWIPE_DP,
            max = com.urik.keyboard.settings.KeyboardSettings.MAX_CLUSTER_SWIPE_DP
        ).apply { summary = resources.getString(R.string.keyboard_ui_cluster_swipe_summary) }

        screen.addPreference(exportImportCategory)
        exportImportCategory.addPreference(exportImportPref)
        exportImportCategory.addPreference(automationSwitchPref)
        exportImportCategory.addPreference(automationTokenSwitchPref)
        exportImportCategory.addPreference(automationTokenPref)

        // The lists the keyboard keeps (白い熊, 2026-12-17): a way to each of them from here, below their backup.
        val listsCategory = section("kb_ui_cat_lists", resources.getString(R.string.kb_ui_lists))
        screen.addPreference(listsCategory)
        fun listLink(key: String, title: Int, summary: Int, icon: ChromeIcons.Icon, does: ChromeIcons.Does, page: () -> androidx.fragment.app.Fragment) =
            KxkbActionPreference(context, main = false, opens = true, icon = icon, does = does).apply {
                this.key = key
                this.title = resources.getString(title)
                this.summary = resources.getString(summary)
                setOnPreferenceClickListener {
                    parentFragmentManager.beginTransaction().replace(R.id.settings_container, page()).addToBackStack(null).commit()
                    true
                }
            }
        listsCategory.addPreference(listLink("kb_ui_link_library", R.string.library_settings_title, R.string.library_settings_description, ChromeIcons.Icon.LAYERS, ChromeIcons.Does.CONTACT) { com.urik.keyboard.settings.library.LibraryFragment() })
        listsCategory.addPreference(listLink("kb_ui_link_user_dictionary", R.string.user_dictionary_title, R.string.user_dictionary_summary, ChromeIcons.Icon.BOOK, ChromeIcons.Does.MESSAGE) { com.urik.keyboard.settings.userdictionary.UserDictionaryFragment() })
        listsCategory.addPreference(listLink("kb_ui_link_learned_words", R.string.learned_words_title, R.string.learned_words_manage_summary, ChromeIcons.Icon.SPARK, ChromeIcons.Does.MESSAGE) { com.urik.keyboard.settings.wordlists.WordListsFragment.newInstance(com.urik.keyboard.settings.wordlists.WordListsFragment.TAB_WORDS) })
        listsCategory.addPreference(listLink("kb_ui_link_word_pairs", R.string.word_pairs_title, R.string.word_pairs_summary, ChromeIcons.Icon.BRANCH, ChromeIcons.Does.MESSAGE) { com.urik.keyboard.settings.wordlists.WordListsFragment.newInstance(com.urik.keyboard.settings.wordlists.WordListsFragment.TAB_PAIRS) })
        listsCategory.addPreference(listLink("kb_ui_link_walk_capture", R.string.voice_capture_title, R.string.kb_ui_lists_walk_capture_summary, ChromeIcons.Icon.MIC, ChromeIcons.Does.VIEW) { com.urik.keyboard.settings.voice.VoiceCaptureFragment() })
        listsCategory.addPreference(listLink("kb_ui_link_voice_corpus", R.string.voice_corpus_title, R.string.kb_ui_lists_voice_corpus_summary, ChromeIcons.Icon.HISTORY, ChromeIcons.Does.VIEW) { com.urik.keyboard.settings.voice.VoiceCorpusFragment() })
        screen.addPreference(voiceCategory)
        voiceCategory.addPreference(voicePref)
        screen.addPreference(bfuCategory)
        bfuCategory.addPreference(bfuFoldedPref)
        bfuCategory.addPreference(bfuSemiPref)
        bfuCategory.addPreference(bfuPref)
        screen.addPreference(applyEverywhereCategory)
        applyEverywhereCategory.addPreference(applyEverywherePref)
        screen.addPreference(geometryCategory)
        geometryCategory.addPreference(geometryPref)

        screen.addPreference(keyboardCategory)
        keyboardCategory.addPreference(modePref)
        keyboardCategory.addPreference(heightPref)
        keyboardCategory.addPreference(topRowHeightPref)
        keyboardCategory.addPreference(bottomRowHeightPref)
        keyboardCategory.addPreference(widthPref)
        keyboardCategory.addPreference(splitPref)
        keyboardCategory.addPreference(splitSolidPref)
        keyboardCategory.addPreference(liftPref)
        keyboardCategory.addPreference(keyboardBgColorPref)
        keyboardCategory.addPreference(subHeader(R.string.keyboard_ui_sub_key_spacing))
        keyboardCategory.addPreference(spacingHPref)
        keyboardCategory.addPreference(spacingVPref)

        screen.addPreference(keysCategory)
        keysCategory.addPreference(subHeader(R.string.keyboard_ui_sub_primary))
        keysCategory.addPreference(fontFamilyPref)
        keysCategory.addPreference(weightPref)
        keysCategory.addPreference(fontPref)
        keysCategory.addPreference(primaryOffsetXPref)
        keysCategory.addPreference(primaryOffsetYPref)
        keysCategory.addPreference(keyTextColorPref)
        keysCategory.addPreference(subHeader(R.string.keyboard_ui_sub_secondary))
        keysCategory.addPreference(hintFontPref)
        keysCategory.addPreference(hintWeightPref)
        keysCategory.addPreference(hintPref)
        keysCategory.addPreference(hintColorPref)
        keysCategory.addPreference(subHeader(R.string.keyboard_ui_sub_key_body))
        keysCategory.addPreference(keyBgColorPref)
        keysCategory.addPreference(functionalKeyBgColorPref)
        keysCategory.addPreference(cornerPref)
        keysCategory.addPreference(borderPref)
        keysCategory.addPreference(keyBorderColorPref)
        keysCategory.addPreference(capsLockShiftColorPref)
        keysCategory.addPreference(subHeader(R.string.keyboard_ui_sub_popups))
        keysCategory.addPreference(keyPreviewPref)
        keysCategory.addPreference(compassFontPref)
        keysCategory.addPreference(stripFontPref)
        keysCategory.addPreference(charCardPref)
        keysCategory.addPreference(charCardCompassPref)
        keysCategory.addPreference(charCardSizePref)
        keysCategory.addPreference(charCardBaselinePref)

        screen.addPreference(rowsCategory)
        rowsCategory.addPreference(subHeader(R.string.keyboard_ui_section_correction))
        rowsCategory.addPreference(correctionStripPref)
        rowsCategory.addPreference(correctionStripHeightPref)
        rowsCategory.addPreference(correctionAlarmPref)
        rowsCategory.addPreference(correctionAlarmStrengthPref)
        rowsCategory.addPreference(subHeader(R.string.keyboard_ui_section_suggestion))
        rowsCategory.addPreference(suggestionHeightPref)
        rowsCategory.addPreference(suggestionBgPref)
        rowsCategory.addPreference(suggestionFontPref)
        rowsCategory.addPreference(suggestionWeightPref)
        rowsCategory.addPreference(suggestionSizePref)
        rowsCategory.addPreference(suggestionColorPref)
        // The four voice-review marks: the dictation strip's chips and the walk-capture page's words.
        rowsCategory.addPreference(voiceUnsurePref)
        rowsCategory.addPreference(voiceUnknownPref)
        rowsCategory.addPreference(voiceReplacedPref)
        rowsCategory.addPreference(voiceCorrectedPref)
        rowsCategory.addPreference(emojiButtonPref)
        // Custom suggestions: a sub-category, with one editable row per active language.
        rowsCategory.addPreference(subHeader(R.string.keyboard_ui_custom_suggestions))
        customSuggestionPrefs.values.forEach { rowsCategory.addPreference(it) }
        rowsCategory.addPreference(subHeader(R.string.keyboard_ui_sub_top_row))
        rowsCategory.addPreference(hintTopColorPref)
        rowsCategory.addPreference(hintTopScalePref)
        rowsCategory.addPreference(hintTopFontPref)
        rowsCategory.addPreference(subHeader(R.string.keyboard_ui_sub_bottom_row))
        rowsCategory.addPreference(hintBottomColorPref)
        rowsCategory.addPreference(hintBottomScalePref)
        rowsCategory.addPreference(hintBottomFontPref)

        screen.addPreference(compassCategory)
        compassCategory.addPreference(topRowPositionPref)
        compassCategory.addPreference(bottomRowPositionPref)
        compassCategory.addPreference(leftColumnPositionPref)
        compassCategory.addPreference(rightColumnPositionPref)

        screen.addPreference(clusterCategory)
        clusterCategory.addPreference(clusterLeftPref)
        clusterCategory.addPreference(clusterRightPref)
        clusterCategory.addPreference(clusterSwipePref)

        val libraryCategory = sectionCategory("kb_ui_library_section", R.string.library_section)
        libSepColorPref = colorPref("lib_sep_color", R.string.keyboard_ui_item_colour, sub = true)
        libSepThicknessPref = seekBar("lib_sep_thickness", R.string.library_item_thickness, 0, 8, sub = true)
        libRowSpacingPref = seekBar("lib_row_spacing", R.string.library_item_row_spacing, 0, 24, sub = true)
        libIndentPref = seekBar("lib_indent", R.string.library_item_indent, 0, 96, sub = true)
        libHeadingFontPref = fontEntry("lib_heading_font", R.string.keyboard_ui_item_font, sub = true)
        libHeadingWeightPref = seekBar("lib_heading_weight", R.string.keyboard_ui_item_weight, 100, 900, sub = true)
        libHeadingSizePref = seekBar("lib_heading_size", R.string.keyboard_ui_item_size, 8, 48, sub = true)
        libHeadingColorPref = colorPref("lib_heading_color", R.string.keyboard_ui_item_colour, sub = true)
        libNameFontPref = fontEntry("lib_name_font", R.string.keyboard_ui_item_font, sub = true)
        libNameWeightPref = seekBar("lib_name_weight", R.string.keyboard_ui_item_weight, 100, 900, sub = true)
        libNameSizePref = seekBar("lib_name_size", R.string.keyboard_ui_item_size, 8, 48, sub = true)
        libNameColorPref = colorPref("lib_name_color", R.string.keyboard_ui_item_colour, sub = true)
        libBadgeFontPref = fontEntry("lib_badge_font", R.string.keyboard_ui_item_font, sub = true)
        libBadgeWeightPref = seekBar("lib_badge_weight", R.string.keyboard_ui_item_weight, 100, 900, sub = true)
        libBadgeSizePref = seekBar("lib_badge_size", R.string.keyboard_ui_item_size, 8, 48, sub = true)
        libBadgeColorPref = colorPref("lib_badge_color", R.string.keyboard_ui_item_colour, sub = true)

        screen.addPreference(libraryCategory)
        libraryCategory.addPreference(subHeader(R.string.library_sub_separators))
        libraryCategory.addPreference(libSepColorPref)
        libraryCategory.addPreference(libSepThicknessPref)
        libraryCategory.addPreference(subHeader(R.string.library_sub_spacing))
        libraryCategory.addPreference(libRowSpacingPref)
        libraryCategory.addPreference(libIndentPref)
        libraryCategory.addPreference(subHeader(R.string.library_sub_heading))
        libraryCategory.addPreference(libHeadingFontPref)
        libraryCategory.addPreference(libHeadingWeightPref)
        libraryCategory.addPreference(libHeadingSizePref)
        libraryCategory.addPreference(libHeadingColorPref)
        libraryCategory.addPreference(subHeader(R.string.library_sub_name))
        libraryCategory.addPreference(libNameFontPref)
        libraryCategory.addPreference(libNameWeightPref)
        libraryCategory.addPreference(libNameSizePref)
        libraryCategory.addPreference(libNameColorPref)
        libraryCategory.addPreference(subHeader(R.string.library_sub_badge))
        libraryCategory.addPreference(libBadgeFontPref)
        libraryCategory.addPreference(libBadgeWeightPref)
        libraryCategory.addPreference(libBadgeSizePref)
        libraryCategory.addPreference(libBadgeColorPref)

        // Bottom of the page: per-app reset. Clears ONLY the size of the app the user was last typing in
        // (published by the IME), so that app reverts to default while every other app keeps its own size.
        buildChromeColorsSection(context, screen)

        val maintenanceCategory = section("kb_ui_cat_maintenance", resources.getString(R.string.chrome_section_maintenance))
        resetPref =
            KxkbActionPreference(
                context, main = false, opens = false, icon = ChromeIcons.Icon.RESET,
                does = ChromeIcons.Does.DELETE, destructive = true
            ).apply {
                key = "kb_ui_reset"
                title = resources.getString(R.string.keyboard_ui_reset_layout)
                summary = resources.getString(R.string.keyboard_ui_reset_layout_summary)
            }
        screen.addPreference(maintenanceCategory)
        maintenanceCategory.addPreference(resetPref)
        maintenanceCategory.addPreference(
            KxkbActionPreference(context, main = false, opens = false, icon = ChromeIcons.Icon.RESET).apply {
                key = "kb_ui_reset_order"
                title = resources.getString(R.string.chrome_reset_order)
                summary = resources.getString(R.string.chrome_reset_order_summary)
                setOnPreferenceClickListener {
                    ChromePageState.resetOrder(requireContext(), PAGE)
                    applySectionOrder()
                    KxkbToast.show(requireContext(), getString(R.string.chrome_reset_order_done))
                    true
                }
            }
        )

        maintenanceCategory.addPreference(
            KxkbActionPreference(context, main = false, opens = false, icon = ChromeIcons.Icon.RESET).apply {
                key = "kb_ui_reset_filter_order"
                title = resources.getString(R.string.filter_reset_order)
                summary = resources.getString(R.string.filter_reset_order_summary)
                setOnPreferenceClickListener {
                    com.urik.keyboard.chrome.FilterBar.resetOrders(requireContext())
                    KxkbToast.show(requireContext(), getString(R.string.filter_reset_order_done))
                    true
                }
            }
        )

        maintenanceCategory.addPreference(
            KxkbActionPreference(
                context, main = false, opens = false, icon = ChromeIcons.Icon.PALETTE,
                does = ChromeIcons.Does.DELETE, destructive = true
            ).apply {
                key = "chrome_colors_reset"
                title = resources.getString(R.string.chrome_colors_reset)
                summary = resources.getString(R.string.chrome_colors_reset_summary)
                setOnPreferenceClickListener {
                    ChromeColors.resetAll(requireContext())
                    KxkbToast.show(requireContext(), getString(R.string.chrome_colors_reset_done))
                    requireActivity().recreate()
                    true
                }
            }
        )

        // Every section starts folded; the stored order and fold state are applied over the built page.
        applySectionOrder()
        sections.forEach { applyFold(it) }

        preferenceScreen = screen
    }

    /** A top-level section header (big bold word-underlined heading with a full-width divider above it). */
    /**
     * The layouts offerable as the lock-screen (BFU) keyboard, as `id to label`: BUNDLED soft boards only —
     * the user's custom copies live in credential-protected storage and are unreadable before first unlock,
     * and hardware keymaps aren't soft boards at all. GNU (the no-prediction code boards, and where the hard
     * fallback lives) sorts first; the language boards follow, labelled with their native language name.
     */
    private fun bfuLayoutChoices(context: Context): List<Pair<String, String>> {
        val customIds = CustomLayoutStore.customEntries(context).map { it.id }.toSet()
        return LayoutRegistry
            .load(context)
            .entries
            .filter { it.id !in customIds && it.kind != "hwkeymap" }
            .sortedWith(compareBy({ if (it.lang == "gnu") 0 else 1 }, { it.lang }, { it.name }))
            .map { entry ->
                entry.id to
                    if (entry.lang == "gnu") {
                        entry.name
                    } else {
                        "${LanguageDisplayNames.nativeName(entry.lang)} · ${entry.name}"
                    }
            }
    }

    private fun sectionCategory(prefKey: String, titleRes: Int): PreferenceCategory =
        section(prefKey, resources.getString(titleRes))

    // ---- the page's arrangement: folding sections, their order, the chip index ------------------

    /** Every top-level section in the order it was built; the stored order is applied over this. */
    private val sections = mutableListOf<SectionCategory>()

    /** Rows hidden for a reason of their own (the automation token while no token is asked for). */
    private val hiddenRows = mutableSetOf<String>()

    private var linkPref: Preference? = null
    private var indexPref: SectionIndexPreference? = null
    private var aboutPref: AboutPreference? = null

    /** A section's icon and the section-icon colour it is drawn in — heading and chip both read this. */
    private fun lookOf(key: String): Pair<ChromeIcons.Icon, ChromeRole> =
        SECTION_LOOK[key] ?: (ChromeIcons.Icon.LIST to ChromeRole.SEC_BASE)

    /**
     * "About this app": one folding block under the chip index, headed by the app's own launcher icon in
     * its own colours. Not a section — no chip, no place in the order. Everything but author, origin,
     * licence and address is read from the installed package and the running process.
     */
    private inner class AboutPreference(context: Context) : Preference(context) {
        init {
            layoutResource = R.layout.preference_section_index_kxkb
            isPersistent = false
            isSelectable = false
        }

        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)
            val frame = holder.itemView as? ViewGroup ?: return
            frame.removeAllViews()
            frame.setPadding(0, 0, 0, 0)
            val c = context
            fun dp(v: Float) = Pills.dp(c, v)
            val open = ChromePageState.isOpen(c, PAGE, ABOUT)
            val pm = c.packageManager
            val info = try { pm.getPackageInfo(c.packageName, 0) } catch (_: Throwable) { null }
            val column = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
            column.addView(View(c).apply { setBackgroundColor(ChromeColors.divider) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
            // The heading: the app's icon, its label in the look of a section heading, › / ⌄.
            val heading = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(14f), dp(8f), dp(16f), dp(4f))
                isClickable = true
                setOnClickListener {
                    ChromePageState.setOpen(c, PAGE, ABOUT, !open)
                    notifyChanged()
                }
                addView(android.widget.ImageView(c).apply {
                    setImageDrawable(try { c.applicationInfo.loadIcon(pm) } catch (_: Throwable) { null })
                }, LinearLayout.LayoutParams(dp(25f), dp(25f)).apply { marginEnd = dp(9f) })
                addView(LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(TextView(c).apply {
                        text = try { c.applicationInfo.loadLabel(pm) } catch (_: Throwable) { "" }
                        setTextColor(ChromeColors.heading)
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20f)
                        setTypeface(null, Typeface.BOLD)
                    })
                    addView(View(c).apply { setBackgroundColor(ChromeColors.headingRule) },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2.5f)).apply { topMargin = dp(2f) })
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(View(c), LinearLayout.LayoutParams(0, 1, 1f))
                addView(TextView(c).apply {
                    text = if (open) "⌄" else "›"
                    setTextColor(ChromeColors.headingRule)
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22f)
                    setPadding(dp(10f), 0, dp(4f), 0)
                })
            }
            column.addView(heading)
            if (open) {
                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT)
                val versionName = info?.versionName.orEmpty()
                val started = System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime())
                val ran = (System.currentTimeMillis() - started) / 60000
                val rows = listOfNotNull(
                    R.string.chrome_about_package to c.packageName,
                    versionName.takeIf { it.isNotEmpty() }?.let { R.string.chrome_about_version to it },
                    info?.let { R.string.chrome_about_version_code to androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it).toString() },
                    versionName.substringBefore('+').takeIf { it.isNotEmpty() }?.let { R.string.chrome_about_upstream_version to "Urik $it" },
                    R.string.chrome_about_build to if (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) "debug" else "release",
                    info?.let { R.string.chrome_about_first_installed to stamp.format(java.util.Date(it.firstInstallTime)) },
                    info?.let { R.string.chrome_about_this_installed to stamp.format(java.util.Date(it.lastUpdateTime)) },
                    R.string.chrome_about_running_since to stamp.format(java.util.Date(started)) + " (" +
                        c.getString(R.string.chrome_about_running_for, (ran / 1440).toInt(), ((ran / 60) % 24).toInt(), (ran % 60).toInt()) + ")",
                    R.string.chrome_about_author to "白い熊",
                    R.string.chrome_about_based_on to c.getString(R.string.chrome_about_based_on_value),
                    R.string.chrome_about_licence to "GPL-3.0-or-later"
                )
                val table = android.widget.TableLayout(c).apply {
                    setPadding(dp(48f), dp(4f), dp(16f), dp(6f))
                    setColumnShrinkable(1, true)
                }
                rows.forEach { (label, value) ->
                    table.addView(android.widget.TableRow(c).apply {
                        addView(TextView(c).apply {
                            setText(label)
                            setTextColor(ChromeColors.note)
                            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                            setPadding(0, dp(2f), dp(14f), dp(2f))
                        })
                        addView(TextView(c).apply {
                            text = value
                            setTextColor(ChromeColors.text)
                            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
                            setTextIsSelectable(true)
                            setPadding(0, dp(2f), 0, dp(2f))
                        })
                    })
                }
                column.addView(table)
                val address = c.getString(R.string.chrome_about_repo)
                column.addView(LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(48f), dp(2f), dp(16f), dp(8f))
                    addView(Pills.iconPill(c, c.getString(R.string.chrome_about_source), ChromeIcons.Icon.EXPORT,
                        ChromeIcons.color(ChromeIcons.Does.SHARE), opens = true) {
                        try {
                            c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(address))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Throwable) {
                            KxkbToast.show(c, c.getString(R.string.chrome_about_no_browser))
                        }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    addView(TextView(c).apply {
                        text = address
                        setTextColor(ChromeColors.note)
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(dp(4f), dp(3f), 0, 0)
                    })
                })
            }
            frame.addView(column)
        }
    }

    /**
     * A top-level section: its heading folds and unfolds its rows (› folded, ⌄ open). Folded by default; the
     * state is remembered, and the thin line above the heading stays either way.
     */
    private inner class SectionCategory(context: Context) : PreferenceCategory(context) {
        init {
            layoutResource = R.layout.preference_category_kxkb
        }

        fun refresh() = notifyChanged()

        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)
            val open = ChromePageState.isOpen(context, PAGE, key)
            (holder.findViewById(R.id.kxkb_chevron) as? TextView)?.apply {
                text = if (open) "⌄" else "›"
                setTextColor(ChromeColors.headingRule)
            }
            (holder.findViewById(android.R.id.title) as? TextView)?.setTextColor(ChromeColors.heading)
            holder.findViewById(R.id.kxkb_divider)?.setBackgroundColor(ChromeColors.divider)
            holder.findViewById(R.id.kxkb_underline)?.setBackgroundColor(ChromeColors.headingRule)
            // The same drawable in the same colour as the section's chip (one registry: SECTION_LOOK).
            val look = lookOf(key)
            (holder.findViewById(R.id.kxkb_section_icon) as? android.widget.ImageView)
                ?.setImageDrawable(ChromeIcons.drawable(context, look.first, ChromeColors[look.second], 25f))
            holder.itemView.isClickable = true
            holder.itemView.setOnClickListener { setSectionOpen(this, !ChromePageState.isOpen(context, PAGE, key)) }
        }
    }

    private fun section(prefKey: String, title: String): SectionCategory =
        SectionCategory(preferenceManager.context).apply {
            key = prefKey
            this.title = title
            sections += this
        }

    /** The chip index under the settings link: one chip per section, in the sections' current order. */
    private inner class SectionIndexPreference(context: Context) : Preference(context) {
        init {
            layoutResource = R.layout.preference_section_index_kxkb
            isPersistent = false
            isSelectable = false
        }

        fun refresh() = notifyChanged()

        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)
            // The row's root view: binding a preference overwrites the root's id, so it cannot be looked up by it.
            val frame = holder.itemView as? ViewGroup ?: return
            frame.removeAllViews()
            val items = orderedSections().map {
                val look = lookOf(it.key)
                SectionIndex.Item(it.key, it.title ?: "", look.first, ChromeColors[look.second])
            }
            frame.addView(SectionIndex.build(context, items, object : SectionIndex.Listener {
                override fun onJump(key: String) {
                    sections.firstOrNull { it.key == key }?.let { jumpToSection(it) }
                }

                override fun onReordered(order: List<String>) {
                    // Posted: the drag is still being dispatched to the chips this rebuild replaces.
                    frame.post {
                        ChromePageState.setOrder(context, PAGE, order)
                        applySectionOrder()
                    }
                }
            }))
        }
    }

    private fun orderedSections(): List<SectionCategory> {
        val order = ChromePageState.order(requireContext(), PAGE, sections.map { it.key })
        return order.mapNotNull { k -> sections.firstOrNull { it.key == k } }
    }

    /** Pin the settings link and the index on top, then the sections in their stored order. */
    private fun applySectionOrder() {
        linkPref?.order = 0
        indexPref?.order = 1
        aboutPref?.order = 2
        orderedSections().forEachIndexed { i, cat -> cat.order = 10 + i }
        indexPref?.refresh()
    }

    private fun applyFold(cat: SectionCategory) {
        val open = ChromePageState.isOpen(requireContext(), PAGE, cat.key)
        for (i in 0 until cat.preferenceCount) {
            val row = cat.getPreference(i)
            row.isVisible = open && row.key !in hiddenRows
        }
    }

    private fun setSectionOpen(cat: SectionCategory, open: Boolean) {
        ChromePageState.setOpen(requireContext(), PAGE, cat.key, open)
        applyFold(cat)
        // Rebind the heading so its › / ⌄ follows.
        cat.refresh()
    }

    /** A tap on a chip: unfold the section and bring its heading to the top of the page. */
    private fun jumpToSection(cat: SectionCategory) {
        setSectionOpen(cat, true)
        listView?.post {
            val list = listView ?: return@post
            val position = (list.adapter as? PreferenceGroupAdapter)?.getPreferenceAdapterPosition(cat) ?: return@post
            if (position >= 0) {
                (list.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager)
                    ?.scrollToPositionWithOffset(position, 0)
            }
        }
    }

    /** A row's icon and what the row does (which colours the icon), told from what kind of row it is. */
    private fun iconOf(pref: Preference): Pair<ChromeIcons.Icon, ChromeIcons.Does>? {
        val key = pref.key.orEmpty()
        return when {
            pref is PreferenceCategory || pref is SectionIndexPreference || pref is KxkbActionPreference -> null
            pref.layoutResource == R.layout.preference_subcategory_kxkb -> null
            pref is ColorSwatchPreference -> ChromeIcons.Icon.PALETTE to ChromeIcons.Does.VIEW
            key.contains("automation_require") || key.contains("bfu") -> ChromeIcons.Icon.LOCK to ChromeIcons.Does.BLOCK
            key.contains("automation") -> ChromeIcons.Icon.EXPORT to ChromeIcons.Does.SHARE
            key == "kb_ui_apply_everywhere" -> ChromeIcons.Icon.COPY to ChromeIcons.Does.SHARE
            key == "kb_ui_geometry" -> ChromeIcons.Icon.DEVICE to ChromeIcons.Does.CONTACT
            key == "kb_ui_mode" -> ChromeIcons.Icon.KEYBOARD to ChromeIcons.Does.CONTACT
            key == "kb_ui_key_preview" -> ChromeIcons.Icon.EYE to ChromeIcons.Does.VIEW
            key == "kb_ui_char_card" || key == "kb_ui_char_card_compass" -> ChromeIcons.Icon.INFO to ChromeIcons.Does.VIEW
            key == "kb_ui_emoji_button" -> ChromeIcons.Icon.STAR to ChromeIcons.Does.VIEW
            pref is EditTextPreference -> ChromeIcons.Icon.EDIT to ChromeIcons.Does.MESSAGE
            pref is SeekBarPreference && key.contains("weight") -> ChromeIcons.Icon.TEXT to ChromeIcons.Does.MESSAGE
            pref is SeekBarPreference && (key.endsWith("size") || key.endsWith("_font") ||
                key == "kb_ui_font" || key == "kb_ui_hint") -> ChromeIcons.Icon.SIZE to ChromeIcons.Does.MESSAGE
            key.endsWith("font") || key.endsWith("font_family") -> ChromeIcons.Icon.TEXT to ChromeIcons.Does.MESSAGE
            pref is SeekBarPreference && (key.contains("off_") || key.contains("dist") || key.contains("cluster")) ->
                ChromeIcons.Icon.MOVE to ChromeIcons.Does.VIEW
            pref is SeekBarPreference -> ChromeIcons.Icon.SLIDERS to ChromeIcons.Does.VIEW
            pref is SwitchPreferenceCompat -> ChromeIcons.Icon.TOGGLE to ChromeIcons.Does.VIEW
            pref is ListPreference -> ChromeIcons.Icon.LIST to ChromeIcons.Does.VIEW
            else -> ChromeIcons.Icon.LIST to ChromeIcons.Does.VIEW
        }
    }

    /**
     * The colour roles, each in the section of its item — Buttons, Dialogs, Switches, … — as a swatch row
     * with its explanation. A tap opens the picker, whose "Default" button puts the role's default back.
     */
    private fun buildChromeColorsSection(context: Context, screen: PreferenceScreen) {
        COLOUR_AREAS.forEach { (area, titleRes) ->
            val cat = section(areaKey(area), resources.getString(titleRes))
            screen.addPreference(cat)
            if (area == ChromeArea.FOUNDATION) {
                cat.addPreference(
                    Preference(context).apply {
                        key = "chrome_colors_note"
                        isPersistent = false
                        isSelectable = false
                        layoutResource = R.layout.preference_item_kxkb
                        summary = resources.getString(R.string.chrome_colors_note)
                    }
                )
            }
            if (area == ChromeArea.FILTERS) {
                // The measures of the filter look, before its colours (the rule: every measure is a role too).
                com.urik.keyboard.chrome.FilterMeasure.entries.forEach { m ->
                    cat.addPreference(
                        SeekBarPreference(preferenceManager.context).apply {
                            layoutResource = R.layout.preference_seekbar_kxkb
                            key = "filter_measure_${m.key}"
                            isPersistent = false
                            title = resources.getString(m.labelRes)
                            min = m.min
                            max = m.max
                            value = m.units(context)
                            showSeekBarValue = false
                            isAdjustable = true
                            updatesContinuously = true
                            fun describe(v: Int) = resources.getString(R.string.filter_measure_summary, m.format(v), resources.getString(m.noteRes), m.format(m.default))
                            summary = describe(value)
                            setOnPreferenceChangeListener { p, v ->
                                m.set(requireContext(), v as Int)
                                p.summary = describe(v)
                                true
                            }
                        }
                    )
                }
            }
            ChromeRole.entries.filter { it.area == area }.forEach { role ->
                cat.addPreference(
                    ColorSwatchPreference(context).apply {
                        key = "chrome_role_${role.key}"
                        isPersistent = false
                        title = resources.getString(role.labelRes)
                        summary = resources.getString(role.noteRes)
                        color = ChromeColors[role]
                        setOnPreferenceClickListener {
                            ColorPicker.show(
                                requireContext(), ChromeColors[role],
                                onDefault = {
                                    ChromeColors.set(requireContext(), role, null)
                                    requireActivity().recreate()
                                }
                            ) { picked ->
                                ChromeColors.set(requireContext(), role, picked)
                                requireActivity().recreate()
                            }
                            true
                        }
                    }
                )
            }
        }
    }

    /**
     * The automation-token row: shows the token abbreviated, copies the WHOLE token to the clipboard on tap,
     * and carries a Regenerate action on the right (which warns that pasted copies must be updated). The token
     * is generated on first read, so this row always shows a value even before the switch is turned on.
     */
    private fun automationTokenPreference(context: Context): Preference {
        val pref = object : Preference(context) {
            override fun onBindViewHolder(holder: PreferenceViewHolder) {
                super.onBindViewHolder(holder)
                holder.findViewById(R.id.automation_regenerate)?.setOnClickListener {
                    val fresh = AutomationAuth.regenerateToken(context)
                    summary = AutomationAuth.abbreviate(fresh)
                    KxkbToast.show(
                        requireContext(),
                        resources.getString(R.string.automation_token_regenerated),
                        Toast.LENGTH_LONG
                    )
                }
            }
        }
        return pref.apply {
            key = "kb_ui_automation_token"
            isPersistent = false
            layoutResource = R.layout.preference_item_kxkb
            widgetLayoutResource = R.layout.preference_widget_regenerate
            title = resources.getString(R.string.automation_token_title)
            summary = AutomationAuth.abbreviate(AutomationAuth.token(context))
            setOnPreferenceClickListener {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(
                    ClipData.newPlainText("kxkb automation token", AutomationAuth.token(context))
                )
                KxkbToast.show(requireContext(), resources.getString(R.string.automation_token_copied))
                true
            }
        }
    }

    /** A non-clickable sub-category heading (one level under a section), indented + word-underlined. */
    private fun subHeader(titleRes: Int): Preference =
        Preference(preferenceManager.context).apply {
            isPersistent = false
            isSelectable = false
            layoutResource = R.layout.preference_subcategory_kxkb
            title = resources.getString(titleRes)
        }

    /**
     * Build one multi-line custom-suggestion editor per ACTIVE language (deduped by base code), each titled
     * with its native name. The text is bound from / saved to that language's per-language setting; the
     * effective value (override → built-in default) is filled in by the customSuggestionsByLang collector.
     */
    private fun buildCustomSuggestionLangPrefs(context: Context) {
        customSuggestionPrefs.clear()
        val langs = languageManager.activeLanguages.value.ifEmpty { listOf("en") }
        langs.forEach { lang ->
            val base = lang.substringBefore('-')
            if (customSuggestionPrefs.containsKey(base)) return@forEach
            val native = LanguageDisplayNames.nativeName(base)
            customSuggestionPrefs[base] =
                EditTextPreference(context).apply {
                    key = "kb_ui_custom_suggestions_$base"
                    isPersistent = false
                    layoutResource = R.layout.preference_item_kxkb_l2
                    title = native
                    dialogTitle = native
                    dialogMessage = resources.getString(R.string.keyboard_ui_custom_suggestions_dialog)
                    setOnBindEditTextListener { editText ->
                        editText.inputType =
                            InputType.TYPE_CLASS_TEXT or
                                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                        editText.minLines = 4
                        editText.setSelection(editText.text.length)
                    }
                    summaryProvider =
                        Preference.SummaryProvider<EditTextPreference> { pref ->
                            val entries = pref.text.orEmpty()
                            if (entries.isBlank()) {
                                resources.getString(R.string.keyboard_ui_custom_suggestions_lang_summary, native)
                            } else {
                                entries.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.joinToString("  ")
                            }
                        }
                    setOnPreferenceChangeListener { _, newValue ->
                        viewModel.updateCustomSuggestionsForLanguage(base, newValue as String)
                        true
                    }
                }
        }
    }

    private fun fontEntry(prefKey: String, titleRes: Int, sub: Boolean = false): Preference =
        Preference(preferenceManager.context).apply {
            key = prefKey
            isPersistent = false
            layoutResource = itemLayout(sub)
            title = resources.getString(titleRes)
        }

    private fun colorPref(prefKey: String, titleRes: Int, sub: Boolean = false): ColorSwatchPreference =
        ColorSwatchPreference(preferenceManager.context).apply {
            key = prefKey
            isPersistent = false
            layoutResource = itemLayout(sub)
            title = resources.getString(titleRes)
        }

    private fun itemLayout(sub: Boolean) =
        if (sub) R.layout.preference_item_kxkb_l2 else R.layout.preference_item_kxkb

    private fun hex(color: Int): String = String.format("#%08X", color)

    /** Open the font picker for [current], applying the choice (or a fresh import) via [apply]. */
    private fun showFontPicker(current: String, apply: (String) -> Unit) {
        FontPicker.show(
            requireContext(),
            current,
            onPick = apply,
            onImport = {
                onFontImported = apply
                importFontLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    private fun handleFontImport(uri: Uri) {
        val name = KeyboardFonts.importFont(requireContext(), uri)
        if (name != null) {
            onFontImported(name)
            KxkbToast.show(requireContext(), getString(R.string.font_imported, name))
        } else {
            KxkbToast.show(requireContext(), R.string.font_import_failed, android.widget.Toast.LENGTH_LONG)
        }
    }

    /** Let the correction alarm be felt at [strength], just as the keyboard gives it. */
    private fun playCorrectionAlarm(strength: Int) {
        val vibrator = androidx.core.content.ContextCompat
            .getSystemService(requireContext(), android.os.Vibrator::class.java) ?: return
        val amplitude =
            if (vibrator.hasAmplitudeControl()) strength.coerceIn(1, 255) else android.os.VibrationEffect.DEFAULT_AMPLITUDE
        vibrator.vibrate(
            HapticSignature.CorrectionAlarm.createEffect(amplitude, HapticSignature.durationScaleFor(strength))
        )
    }

    private fun seekBar(prefKey: String, titleRes: Int, min: Int, max: Int, sub: Boolean = false): SeekBarPreference =
        SeekBarPreference(preferenceManager.context).apply {
            layoutResource = if (sub) R.layout.preference_seekbar_kxkb_l2 else R.layout.preference_seekbar_kxkb
            key = prefKey
            isPersistent = false
            title = resources.getString(titleRes)
            this.min = min
            this.max = max
            showSeekBarValue = true
            isAdjustable = true
            updatesContinuously = true
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // The only lines on this page are the sections' own; the list's stock dividers doubled them.
        setDivider(null)
        setDividerHeight(0)

        applyEverywherePref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateApplyEverywhere(newValue as Boolean)
            true
        }
        geometryPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.selectGeometry(newValue as String)
            true
        }
        resetPref.setOnPreferenceClickListener {
            val app = viewModel.resetCurrentApp()
            val msg =
                if (app == null) {
                    getString(R.string.keyboard_ui_reset_layout_none)
                } else {
                    val pm = requireContext().packageManager
                    val label =
                        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(app, 0)).toString() }
                            .getOrNull() ?: app
                    getString(R.string.keyboard_ui_reset_layout_done, label)
                }
            KxkbToast.show(requireContext(), msg)
            true
        }
        modePref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateKeyboardDisplayMode(KeyboardDisplayMode.valueOf(newValue as String))
            true
        }
        heightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHeightScale(newValue as Int)
            true
        }
        topRowHeightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateTopRowHeight(newValue as Int)
            true
        }
        bottomRowHeightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateBottomRowHeight(newValue as Int)
            true
        }
        widthPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateWidth(newValue as Int)
            true
        }
        splitPref.setOnPreferenceChangeListener { _, v ->
            viewModel.updateSplitFraction(v as Int)
            true
        }
        splitSolidPref.setOnPreferenceChangeListener { _, v ->
            viewModel.updateSplitSolid(v as Boolean)
            true
        }
        liftPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateBottomLift(newValue as Int)
            true
        }
        spacingHPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateKeySpacingH(newValue as Int)
            true
        }
        spacingVPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateKeySpacingV(newValue as Int)
            true
        }
        fontFamilyPref.setOnPreferenceClickListener {
            showFontPicker(viewModel.uiState.value.fontFamily) { viewModel.updateFontFamily(it) }
            true
        }
        keyboardBgColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.keyboardBgColor) { viewModel.updateKeyboardBgColor(it) }
            true
        }
        keyBgColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.keyBgColor) { viewModel.updateKeyBgColor(it) }
            true
        }
        functionalKeyBgColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.functionalKeyBgColor) {
                viewModel.updateFunctionalKeyBgColor(it)
            }
            true
        }
        keyTextColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.keyTextColor) { viewModel.updateKeyTextColor(it) }
            true
        }
        keyBorderColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.keyBorderColor) { viewModel.updateKeyBorderColor(it) }
            true
        }
        capsLockShiftColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.capsLockShiftColor) { viewModel.updateCapsLockShiftColor(it) }
            true
        }
        keyPreviewPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateKeyPreviewEnabled(newValue as Boolean)
            true
        }
        charCardPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCharInfoCardEnabled(newValue as Boolean)
            true
        }
        charCardSizePref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCharInfoCardScale(newValue as Int)
            true
        }
        charCardCompassPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCharInfoCardOnCompass(newValue as Boolean)
            true
        }
        charCardBaselinePref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.charInfoCard.value.second) {
                viewModel.updateCharInfoCardBaselineColor(it)
            }
            true
        }
        emojiButtonPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateShowEmojiButton(newValue as Boolean)
            true
        }
        hintPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHintScale(newValue as Int)
            true
        }
        hintFontPref.setOnPreferenceClickListener {
            showFontPicker(viewModel.uiState.value.hintFont) { viewModel.updateHintFont(it) }
            true
        }
        hintWeightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHintWeight(newValue as Int)
            true
        }
        hintColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.hintColor) { viewModel.updateHintColor(it) }
            true
        }
        fontPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateFontScale(newValue as Int)
            true
        }
        primaryOffsetXPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updatePrimaryOffsetX(newValue as Int)
            true
        }
        primaryOffsetYPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updatePrimaryOffsetY(newValue as Int)
            true
        }
        cornerPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCornerRadius(newValue as Int)
            true
        }
        borderPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateBorderWidth(newValue as Int)
            true
        }
        weightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateLabelWeight(newValue as Int)
            true
        }
        hintTopColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.hintTopColor) { viewModel.updateHintTopColor(it) }
            true
        }
        hintTopScalePref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHintTopScale(newValue as Int)
            true
        }
        hintTopFontPref.setOnPreferenceClickListener {
            showFontPicker(viewModel.uiState.value.hintTopFont) { viewModel.updateHintTopFont(it) }
            true
        }
        hintBottomColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.hintBottomColor) { viewModel.updateHintBottomColor(it) }
            true
        }
        hintBottomScalePref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHintBottomScale(newValue as Int)
            true
        }
        hintBottomFontPref.setOnPreferenceClickListener {
            showFontPicker(viewModel.uiState.value.hintBottomFont) { viewModel.updateHintBottomFont(it) }
            true
        }
        compassFontPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCompassFontScale(newValue as Int)
            true
        }
        stripFontPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateExtraStripFontScale(newValue as Int)
            true
        }
        topRowPositionPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHintTopDistance(newValue as Int)
            true
        }
        bottomRowPositionPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHintBottomDistance(newValue as Int)
            true
        }
        leftColumnPositionPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHintLeftDistance(newValue as Int)
            true
        }
        rightColumnPositionPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateHintRightDistance(newValue as Int)
            true
        }
        clusterLeftPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateClusterLeft(newValue as Int)
            true
        }
        clusterRightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateClusterRight(newValue as Int)
            true
        }
        clusterSwipePref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateClusterSwipeDp(newValue as Int)
            true
        }
        correctionStripPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCorrectionStripEnabled(newValue as Boolean)
            true
        }
        correctionStripHeightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCorrectionStripHeight(newValue as Int)
            true
        }
        correctionAlarmPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCorrectionAlarmEnabled(newValue as Boolean)
            if (newValue) playCorrectionAlarm(correctionAlarmStrengthPref.value)
            true
        }
        correctionAlarmStrengthPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateCorrectionAlarmStrength(newValue as Int)
            playCorrectionAlarm(newValue)
            true
        }
        suggestionHeightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateSuggestionHeight(newValue as Int)
            true
        }
        suggestionBgPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.suggestionBgColor) { viewModel.updateSuggestionBgColor(it) }
            true
        }
        suggestionFontPref.setOnPreferenceClickListener {
            showFontPicker(viewModel.uiState.value.suggestionFont) { viewModel.updateSuggestionFont(it) }
            true
        }
        suggestionWeightPref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateSuggestionWeight(newValue as Int)
            true
        }
        suggestionSizePref.setOnPreferenceChangeListener { _, newValue ->
            viewModel.updateSuggestionSize(newValue as Int)
            true
        }
        voiceUnsurePref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.voiceMarkUnsureColor) {
                viewModel.updateVoiceMarkUnsureColor(it)
            }
            true
        }
        voiceUnknownPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.voiceMarkUnknownColor) {
                viewModel.updateVoiceMarkUnknownColor(it)
            }
            true
        }
        voiceReplacedPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.voiceMarkReplacedColor) {
                viewModel.updateVoiceMarkReplacedColor(it)
            }
            true
        }
        voiceCorrectedPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.voiceMarkCorrectedColor) {
                viewModel.updateVoiceMarkCorrectedColor(it)
            }
            true
        }
        suggestionColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.uiState.value.suggestionColor) { viewModel.updateSuggestionColor(it) }
            true
        }
        libSepColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.libraryState.value.separatorColor) { viewModel.updateLibSeparatorColor(it) }
            true
        }
        libSepThicknessPref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibSeparatorThickness(v as Int); true }
        libRowSpacingPref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibRowSpacing(v as Int); true }
        libIndentPref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibIndent(v as Int); true }
        libHeadingFontPref.setOnPreferenceClickListener {
            showFontPicker(viewModel.libraryState.value.headingFont) { viewModel.updateLibHeadingFont(it) }
            true
        }
        libHeadingWeightPref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibHeadingWeight(v as Int); true }
        libHeadingSizePref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibHeadingSize(v as Int); true }
        libHeadingColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.libraryState.value.headingColor) { viewModel.updateLibHeadingColor(it) }
            true
        }
        libNameFontPref.setOnPreferenceClickListener {
            showFontPicker(viewModel.libraryState.value.nameFont) { viewModel.updateLibNameFont(it) }
            true
        }
        libNameWeightPref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibNameWeight(v as Int); true }
        libNameSizePref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibNameSize(v as Int); true }
        libNameColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.libraryState.value.nameColor) { viewModel.updateLibNameColor(it) }
            true
        }
        libBadgeFontPref.setOnPreferenceClickListener {
            showFontPicker(viewModel.libraryState.value.badgeFont) { viewModel.updateLibBadgeFont(it) }
            true
        }
        libBadgeWeightPref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibBadgeWeight(v as Int); true }
        libBadgeSizePref.setOnPreferenceChangeListener { _, v -> viewModel.updateLibBadgeSize(v as Int); true }
        libBadgeColorPref.setOnPreferenceClickListener {
            ColorPicker.show(requireContext(), viewModel.libraryState.value.badgeColor) { viewModel.updateLibBadgeColor(it) }
            true
        }

        viewModel.selectGeometry(geometryPref.value ?: defaultGeometry())

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        geometryPref.value = state.geometry
                        heightPref.value = state.keyHeightScalePct
                        topRowHeightPref.value = state.topRowHeightPct
                        bottomRowHeightPref.value = state.bottomRowHeightPct
                        widthPref.value = state.keyboardWidthPct
                        splitPref.value = state.splitFractionPct
                        if (splitSolidPref.isChecked != state.splitSolid) splitSolidPref.isChecked = state.splitSolid
                        splitSolidPref.isEnabled = state.splitFractionPct > 0
                        liftPref.value = state.bottomLiftDp
                        spacingHPref.value = state.keySpacingHPct
                        spacingVPref.value = state.keySpacingVPct
                        fontPref.value = state.keyFontScalePct
                        primaryOffsetXPref.value = state.primaryOffsetXDp
                        primaryOffsetYPref.value = state.primaryOffsetYDp
                        hintPref.value = state.hintScalePct
                        hintFontPref.summary = KeyboardFonts.displayName(requireContext(), state.hintFont)
                        hintWeightPref.value = state.hintWeight
                        hintColorPref.summary = hex(state.hintColor)
                        hintColorPref.color = state.hintColor
                        fontFamilyPref.summary = KeyboardFonts.displayName(requireContext(), state.fontFamily)
                        keyboardBgColorPref.summary = hex(state.keyboardBgColor)
                        keyboardBgColorPref.color = state.keyboardBgColor
                        keyBgColorPref.summary = hex(state.keyBgColor)
                        keyBgColorPref.color = state.keyBgColor
                        functionalKeyBgColorPref.summary = hex(state.functionalKeyBgColor)
                        functionalKeyBgColorPref.color = state.functionalKeyBgColor
                        keyTextColorPref.summary = hex(state.keyTextColor)
                        keyTextColorPref.color = state.keyTextColor
                        keyBorderColorPref.summary = hex(state.keyBorderColor)
                        keyBorderColorPref.color = state.keyBorderColor
                        capsLockShiftColorPref.summary = hex(state.capsLockShiftColor)
                        capsLockShiftColorPref.color = state.capsLockShiftColor
                        cornerPref.value = state.cornerRadiusDp
                        borderPref.value = state.keyBorderWidthDp
                        weightPref.value = state.labelWeight
                        hintTopColorPref.summary = hex(state.hintTopColor)
                        hintTopColorPref.color = state.hintTopColor
                        hintTopScalePref.value = state.hintTopScalePct
                        hintTopFontPref.summary = KeyboardFonts.displayName(requireContext(), state.hintTopFont)
                        hintBottomColorPref.summary = hex(state.hintBottomColor)
                        hintBottomColorPref.color = state.hintBottomColor
                        hintBottomScalePref.value = state.hintBottomScalePct
                        hintBottomFontPref.summary = KeyboardFonts.displayName(requireContext(), state.hintBottomFont)
                        compassFontPref.value = state.compassFontScalePct
                        stripFontPref.value = state.extraStripFontScalePct
                        topRowPositionPref.value = state.hintTopDistanceDp
                        bottomRowPositionPref.value = state.hintBottomDistanceDp
                        leftColumnPositionPref.value = state.hintLeftDistanceDp
                        rightColumnPositionPref.value = state.hintRightDistanceDp
                        clusterLeftPref.value = state.clusterLeftDp
                        clusterRightPref.value = state.clusterRightDp
                        correctionStripHeightPref.value = state.correctionStripHeightDp
                        suggestionHeightPref.value = state.suggestionHeightPct
                        suggestionBgPref.summary = hex(state.suggestionBgColor)
                        suggestionBgPref.color = state.suggestionBgColor
                        suggestionFontPref.summary = KeyboardFonts.displayName(requireContext(), state.suggestionFont)
                        suggestionWeightPref.value = state.suggestionWeight
                        suggestionSizePref.value = state.suggestionSizePct
                        suggestionColorPref.summary = hex(state.suggestionColor)
                        suggestionColorPref.color = state.suggestionColor
                        voiceUnsurePref.summary = hex(state.voiceMarkUnsureColor)
                        voiceUnsurePref.color = state.voiceMarkUnsureColor
                        voiceUnknownPref.summary = hex(state.voiceMarkUnknownColor)
                        voiceUnknownPref.color = state.voiceMarkUnknownColor
                        voiceReplacedPref.summary = hex(state.voiceMarkReplacedColor)
                        voiceReplacedPref.color = state.voiceMarkReplacedColor
                        voiceCorrectedPref.summary = hex(state.voiceMarkCorrectedColor)
                        voiceCorrectedPref.color = state.voiceMarkCorrectedColor
                    }
                }
                launch {
                    viewModel.events.collect { event -> eventHandler.handle(event) }
                }
                launch {
                    viewModel.customSuggestionsByLang.collect { map ->
                        customSuggestionPrefs.forEach { (lang, pref) ->
                            val eff = CustomSuggestionDefaults.effective(lang, map)
                            if (pref.text != eff) pref.text = eff
                        }
                    }
                }
                launch {
                    viewModel.charInfoCard.collect { (enabled, baseline) ->
                        if (charCardPref.isChecked != enabled) charCardPref.isChecked = enabled
                        charCardBaselinePref.summary = hex(baseline)
                        charCardBaselinePref.color = baseline
                    }
                }
                launch {
                    viewModel.charInfoCardExtras.collect { (percent, onCompass) ->
                        if (charCardSizePref.value != percent) charCardSizePref.value = percent
                        if (charCardCompassPref.isChecked != onCompass) charCardCompassPref.isChecked = onCompass
                    }
                }
                launch {
                    viewModel.keyPreviewEnabled.collect { enabled ->
                        if (keyPreviewPref.isChecked != enabled) keyPreviewPref.isChecked = enabled
                    }
                }
                launch {
                    viewModel.correctionStripEnabled.collect { enabled ->
                        if (correctionStripPref.isChecked != enabled) correctionStripPref.isChecked = enabled
                    }
                }
                launch {
                    viewModel.correctionAlarmEnabled.collect { enabled ->
                        if (correctionAlarmPref.isChecked != enabled) correctionAlarmPref.isChecked = enabled
                    }
                }
                launch {
                    viewModel.clusterSwipeDp.collect { dp ->
                        if (clusterSwipePref.value != dp) clusterSwipePref.value = dp
                    }
                }
                launch {
                    viewModel.correctionAlarmStrength.collect { strength ->
                        if (correctionAlarmStrengthPref.value != strength) correctionAlarmStrengthPref.value = strength
                    }
                }
                launch {
                    viewModel.showEmojiButton.collect { enabled ->
                        if (emojiButtonPref.isChecked != enabled) emojiButtonPref.isChecked = enabled
                    }
                }
                launch {
                    viewModel.applyEverywhere.collect { enabled ->
                        if (applyEverywherePref.isChecked != enabled) applyEverywherePref.isChecked = enabled
                    }
                }
                launch {
                    viewModel.keyboardDisplayMode.collect { mode ->
                        modePref.value = mode.name
                    }
                }
                launch {
                    viewModel.libraryState.collect { lib ->
                        libSepColorPref.summary = hex(lib.separatorColor)
                        libSepColorPref.color = lib.separatorColor
                        libSepThicknessPref.value = lib.separatorThicknessDp
                        libRowSpacingPref.value = lib.rowSpacingDp
                        libIndentPref.value = lib.indentDp
                        libHeadingFontPref.summary = KeyboardFonts.displayName(requireContext(), lib.headingFont)
                        libHeadingWeightPref.value = lib.headingWeight
                        libHeadingSizePref.value = lib.headingSizeSp
                        libHeadingColorPref.summary = hex(lib.headingColor)
                        libHeadingColorPref.color = lib.headingColor
                        libNameFontPref.summary = KeyboardFonts.displayName(requireContext(), lib.nameFont)
                        libNameWeightPref.value = lib.nameWeight
                        libNameSizePref.value = lib.nameSizeSp
                        libNameColorPref.summary = hex(lib.nameColor)
                        libNameColorPref.color = lib.nameColor
                        libBadgeFontPref.summary = KeyboardFonts.displayName(requireContext(), lib.badgeFont)
                        libBadgeWeightPref.value = lib.badgeWeight
                        libBadgeSizePref.value = lib.badgeSizeSp
                        libBadgeColorPref.summary = hex(lib.badgeColor)
                        libBadgeColorPref.color = lib.badgeColor
                    }
                }
            }
        }
    }

    // Defaults to the bucket the running keyboard is actually using (large/fold-aware), so editing the
    // selected geometry immediately affects the visible keyboard. The selector still switches buckets.
    private fun defaultGeometry(): String =
        GeometryBucket.fromConfiguration(resources.configuration).key

    override fun onDestroyView() {
        super.onDestroyView()
        testField = null
    }
}

/** The key the kxkb UI page keeps its section order and fold state under. */
private const val PAGE = "kxkb_ui"

/** The fold key of the "About this app" block, kept with the sections' fold states. */
private const val ABOUT = "about"

private fun areaKey(area: ChromeArea) = "kb_ui_cat_colours_${area.name.lowercase()}"

/** The colour sections in page order (no two neighbours of one section-icon colour), with their titles. */
private val COLOUR_AREAS: List<Pair<ChromeArea, Int>> = listOf(
    ChromeArea.BUTTONS to R.string.chrome_area_buttons,
    ChromeArea.DIALOGS to R.string.chrome_area_dialogs,
    ChromeArea.SWITCHES to R.string.chrome_area_switches,
    ChromeArea.MENUS to R.string.chrome_area_menus,
    ChromeArea.LISTS to R.string.chrome_area_lists,
    ChromeArea.TEXT to R.string.chrome_area_text,
    ChromeArea.BARS to R.string.chrome_area_bars,
    ChromeArea.FOUNDATION to R.string.chrome_area_foundation,
    ChromeArea.TOASTS to R.string.chrome_area_toasts,
    ChromeArea.SECTION_ICONS to R.string.chrome_area_section_icons,
    ChromeArea.FILTERS to R.string.chrome_area_filters
)

/**
 * The section registry: each section's icon and its colour — one of the seven section-icon roles, by what
 * kind of thing the section is (base / controls / words / frame / reaches out / warning / a brief flash).
 * Heading and chip both read it. In the built order no two neighbours share a colour, and rose occurs once.
 */
private val SECTION_LOOK: Map<String, Pair<ChromeIcons.Icon, ChromeRole>> = mapOf(
    "kb_ui_cat_language" to (ChromeIcons.Icon.GLOBE to ChromeRole.SEC_WORDS),
    "kb_ui_cat_export_import" to (ChromeIcons.Icon.EXPORT to ChromeRole.SEC_REACH),
    "kb_ui_cat_lists" to (ChromeIcons.Icon.LIST to ChromeRole.SEC_BASE),
    "kb_ui_cat_voice" to (ChromeIcons.Icon.MIC to ChromeRole.SEC_WORDS),
    "kb_ui_cat_bfu" to (ChromeIcons.Icon.LOCK to ChromeRole.SEC_BASE),
    "kb_ui_cat_apply_everywhere" to (ChromeIcons.Icon.COPY to ChromeRole.SEC_REACH),
    "kb_ui_cat_geometry" to (ChromeIcons.Icon.DEVICE to ChromeRole.SEC_FRAME),
    "kb_ui_cat_keyboard" to (ChromeIcons.Icon.KEYBOARD to ChromeRole.SEC_BASE),
    "kb_ui_cat_keys" to (ChromeIcons.Icon.KEYCAP to ChromeRole.SEC_CONTROLS),
    "kb_ui_cat_rows" to (ChromeIcons.Icon.LAYERS to ChromeRole.SEC_FRAME),
    "kb_ui_cat_compass" to (ChromeIcons.Icon.MOVE to ChromeRole.SEC_CONTROLS),
    "kb_ui_cat_cluster" to (ChromeIcons.Icon.SPARK to ChromeRole.SEC_WORDS),
    "kb_ui_library_section" to (ChromeIcons.Icon.BOOK to ChromeRole.SEC_BASE),
    areaKey(ChromeArea.BUTTONS) to (ChromeIcons.Icon.POINTER to ChromeRole.SEC_CONTROLS),
    areaKey(ChromeArea.DIALOGS) to (ChromeIcons.Icon.INFO to ChromeRole.SEC_REACH),
    areaKey(ChromeArea.SWITCHES) to (ChromeIcons.Icon.TOGGLE to ChromeRole.SEC_CONTROLS),
    areaKey(ChromeArea.MENUS) to (ChromeIcons.Icon.LIST to ChromeRole.SEC_REACH),
    areaKey(ChromeArea.LISTS) to (ChromeIcons.Icon.CHECK to ChromeRole.SEC_FRAME),
    areaKey(ChromeArea.TEXT) to (ChromeIcons.Icon.TEXT to ChromeRole.SEC_WORDS),
    areaKey(ChromeArea.BARS) to (ChromeIcons.Icon.GAUGE to ChromeRole.SEC_FRAME),
    areaKey(ChromeArea.FOUNDATION) to (ChromeIcons.Icon.PALETTE to ChromeRole.SEC_BASE),
    areaKey(ChromeArea.TOASTS) to (ChromeIcons.Icon.EYE to ChromeRole.SEC_FLASH),
    areaKey(ChromeArea.SECTION_ICONS) to (ChromeIcons.Icon.STAR to ChromeRole.SEC_BASE),
    areaKey(ChromeArea.FILTERS) to (ChromeIcons.Icon.SLIDERS to ChromeRole.SEC_CONTROLS),
    "kb_ui_cat_maintenance" to (ChromeIcons.Icon.RESET to ChromeRole.SEC_WARNING)
)
