package com.urik.keyboard.chrome.share

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AlertDialog
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.KxkbSwitch
import com.urik.keyboard.chrome.Pills
import com.urik.keyboard.chrome.SectionIndex
import com.urik.keyboard.utils.KxkbToast

/**
 * The editor of a pill of the share dialog, “Edit…” in its menu (the black-yellow skill, “The editor of a share
 * pill”): everything open, nothing behind a further tap. It opens by itself on a target not saved yet ([isNew]) when
 * its app says that it is a protected one; Cancel then keeps nothing of it. Nothing is written before Save.
 *
 * [asks] does what needs another app or the file dialog; the answers come back through [takeDestination] and
 * [takePicture]. [state] holds everything entered so far, for the next one after a fold.
 */
internal class ShareEditor(
    private val activity: ComponentActivity,
    private var target: ShareDialog.Target,
    private val isNew: Boolean,
    isProtected: Boolean,
    private val asks: Asks,
    saved: Bundle? = null
) {
    interface Asks {
        fun destination(link: ShareTargets.Link)
        fun picture()
        fun saved()
        fun closed()
    }

    private val oldKey = saved?.getString(OLD_KEY) ?: target.key
    private var icon: String?
    private var color: Int?
    private var colorsFrame: Boolean
    private var colorsText: Boolean
    private var picture: String?
    private var isAppIcon: Boolean
    private var noted = isProtected
    private var colorPicker: ShareColorPicker? = null
    private var appPicker: AppIconPicker? = null

    private val note = TextView(activity)
    private val preview = FrameLayout(activity)
    private val sendTo = FrameLayout(activity)
    private val name = EditText(activity)
    private val icons = SectionIndex.Flow(activity, dp(6f))
    private val otherIcons = SectionIndex.Flow(activity, dp(8f))
    private val colors = SectionIndex.Flow(activity, dp(6f))
    private val frameSwitch = KxkbSwitch(activity)
    private val textSwitch = KxkbSwitch(activity)
    private val frameRow = switchRow(frameSwitch, R.string.share_color_frame)
    private val textRow = switchRow(textSwitch, R.string.share_color_text)
    private val reset = TextView(activity)
    private val dialog: AlertDialog

    private fun dp(v: Float) = Pills.dp(activity, v)

    init {
        val edit = if (saved != null) editOf(saved) else if (isNew) null else ShareTargets.edits(activity)[target.key]
        icon = edit?.icon
        color = edit?.color
        colorsFrame = edit?.colorsFrame ?: false
        colorsText = edit?.colorsText ?: false
        picture = edit?.picture
        isAppIcon = edit?.isAppIcon ?: false

        val caution = ChromeColors[ChromeRole.SHARE]
        note.apply {
            setText(R.string.share_protected)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(caution)
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            background = box(caution, 1.25f)
            setCompoundDrawablesWithIntrinsicBounds(ChromeIcons.drawable(activity, ChromeIcons.Icon.LOCK, caution, 22f), null, null, null)
            compoundDrawablePadding = dp(10f)
            visibility = if (noted) View.VISIBLE else View.GONE
        }
        name.apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isSingleLine = true
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(ChromeColors[ChromeRole.FIELD_TEXT])
            setHintTextColor(ChromeColors[ChromeRole.FIELD_HINT])
            setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
            fun frame(focused: Boolean) { background = box(ChromeColors[ChromeRole.FIELD_LINE], if (focused) 2f else 1.25f) }
            frame(false)
            setOnFocusChangeListener { _, has -> frame(has) }
            setText(saved?.getString(NAME) ?: edit?.name ?: target.label)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) = refresh()
            })
        }
        frameSwitch.isChecked = colorsFrame
        textSwitch.isChecked = colorsText
        frameSwitch.setOnCheckedChangeListener { _, on -> colorsFrame = on; refresh() }
        textSwitch.setOnCheckedChangeListener { _, on -> colorsText = on; refresh() }

        val form = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(4f), dp(20f), dp(8f))
            // The field is not to open the keyboard by itself.
            isFocusableInTouchMode = true
            fun row(v: View, above: Float = 0f) = addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(above) })
            row(note)
            row(preview)
            if (target.link != null) {
                row(caption(R.string.share_send_to))
                row(sendTo)
            }
            row(caption(R.string.share_name))
            row(name)
            row(caption(R.string.share_icon))
            row(icons)
            row(otherIcons, 8f)
            row(caption(R.string.share_color))
            row(colors)
            row(frameRow)
            row(textRow)
        }
        // What does not fit scrolls, the foot stays.
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(ScrollView(activity).apply { addView(form) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(foot(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        rebuild()
        dialog = AlertDialog.Builder(activity, R.style.Theme_Urik_Dialog)
            .setTitle(R.string.share_editor_title)
            .setIcon(ChromeIcons.drawable(activity, ChromeIcons.Icon.EDIT, ChromeIcons.Does.SHARE, 24f))
            .setView(content)
            .setOnDismissListener { asks.closed() }
            .show()
        if (saved?.containsKey(PICKING) == true) pickColor(saved.getInt(PICKING))
        saved?.getString(APPS)?.let { pickApp(it, saved.getBoolean(SISTERS)) }
    }

    fun dismiss() {
        colorPicker?.dismiss()
        appPicker?.dismiss()
        dialog.dismiss()
    }

    // ---- the parts -----------------------------------------------------------------------------------------

    private fun box(frame: Int, wide: Float) = GradientDrawable().apply {
        cornerRadius = dp(14f).toFloat()
        setColor(Color.TRANSPARENT)
        setStroke(maxOf(1, dp(wide)), frame)
    }

    private fun caption(text: Int) = TextView(activity).apply {
        setText(text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(ChromeColors[ChromeRole.NOTE])
        setPadding(0, dp(12f), 0, dp(4f))
    }

    private fun label(t: CharSequence, size: Float, ink: Int, bold: Boolean = false) = TextView(activity).apply {
        text = t
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(ink)
        setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun switchRow(switch: KxkbSwitch, text: Int): View = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(4f), 0, dp(4f))
        addView(switch)
        addView(label(activity.getString(text), 16f, ChromeColors[ChromeRole.DIALOG_TEXT]),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12f) })
        setOnClickListener { if (switch.isEnabled) switch.toggle() }
    }

    private fun foot(): View {
        fun pill(text: Int, main: Boolean, v: TextView = TextView(activity), act: () -> Unit) = v.apply {
            setText(text)
            Pills.style(this, main)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 1
            setOnClickListener { act() }
        }
        return Foot(
            activity, pill(R.string.share_editor_reset, false, reset) { reset() }, pill(android.R.string.cancel, false) { dialog.dismiss() },
            pill(if (isNew) R.string.share_editor_add else R.string.share_editor_save, true) { save() }
        ).apply { setPadding(dp(20f), dp(8f), dp(20f), dp(16f)) }
    }

    /** A pill with an icon, a word and a ›, as “Send to” and the two other icons are. */
    private fun opener(image: Drawable, text: CharSequence, chosen: Boolean, wide: Boolean, act: () -> Unit) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12f), dp(7f), dp(14f), dp(7f))
        background = Pills.background(activity, if (chosen) ChromeColors[ChromeRole.ACCENT] else ChromeColors.buttonFrame, main = chosen)
        isSelected = chosen
        addView(ImageView(activity).apply { setImageDrawable(image) }, LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { marginEnd = dp(8f) })
        addView(label(text, 15f, ChromeColors.buttonText, chosen).apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.END },
            LinearLayout.LayoutParams(if (wide) 0 else WRAP_CONTENT, WRAP_CONTENT, if (wide) 1f else 0f))
        addView(label("›", 18f, ChromeColors.buttonText).apply { setPadding(dp(10f), 0, 0, 0) })
        setOnClickListener { act() }
    }

    private fun rebuild() {
        target.link?.let { link ->
            sendTo.removeAllViews()
            val image = target.icon?.let { SharePill.fresh(activity, it) } ?: SharePill.glyph(activity, "send", null)
            sendTo.addView(opener(image, link.name, chosen = false, wide = true) { asks.destination(link) })
        }
        rebuildIcons()
        rebuildColors()
        refresh()
    }

    private fun rebuildIcons() {
        icons.removeAllViews()
        (listOf<String?>(null) + SharePill.GLYPHS.map { it.first }).forEachIndexed { i, key ->
            val chosen = picture == null && key == icon
            icons.addView(ImageView(activity).apply {
                setImageDrawable(if (key == null) SharePill.ownIcon(activity, target) else SharePill.glyph(activity, key, color))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10f).toFloat()
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(if (chosen) 3f else 1f), if (chosen) ChromeColors[ChromeRole.ACCENT] else ChromeColors.divider)
                }
                isSelected = chosen
                contentDescription = activity.getString(R.string.share_icon_spoken, i + 1)
                setOnClickListener { icon = key; picture = null; rebuild() }
            }, ViewGroup.LayoutParams(dp(44f), dp(44f)))
        }
        otherIcons.removeAllViews()
        val worn = picture?.let { SharePicture.decode(activity, it) }
        fun other(text: Int, i: ChromeIcons.Icon, mine: Boolean, act: () -> Unit) = otherIcons.addView(
            opener(worn?.takeIf { mine } ?: ChromeIcons.drawable(activity, i, ChromeColors.buttonText, 22f), activity.getString(text), worn != null && mine, wide = false, act)
        )
        other(R.string.share_app_icon, ChromeIcons.Icon.LOOK_TILES, isAppIcon) { pickApp("", false) }
        other(R.string.share_picture, ChromeIcons.Icon.PICTURE, !isAppIcon) { asks.picture() }
    }

    private fun rebuildColors() {
        colors.removeAllViews()
        val own = color
        // First the colours the icon has by itself.
        val ownFill = if (icon != null) swatch(activity, SharePill.glyphColor) else GradientDrawable(
            GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFFF6090.toInt(), 0xFFFF8800.toInt(), 0xFF00DDEE.toInt(), 0xFF3399FF.toInt())
        ).apply { shape = GradientDrawable.OVAL; setStroke(maxOf(1, dp(1f)), ChromeColors.divider) }
        colors.addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4f), dp(4f), dp(12f), dp(4f))
            background = Pills.background(activity, if (own == null) ChromeColors[ChromeRole.ACCENT] else ChromeColors.buttonFrame, main = own == null)
            isSelected = own == null
            addView(View(activity).apply { background = ownFill }, LinearLayout.LayoutParams(dp(26f), dp(26f)).apply { marginEnd = dp(6f) })
            addView(label(activity.getString(R.string.share_own_colors), 14f, ChromeColors.buttonText, own == null))
            setOnClickListener { take(null) }
        })
        fun round(v: View) = colors.addView(v, ViewGroup.LayoutParams(dp(34f), dp(34f)))
        SharePill.COLORS.forEachIndexed { i, c ->
            round(View(activity).apply {
                background = ringed(swatch(activity, c), own == c)
                isSelected = own == c
                contentDescription = activity.getString(R.string.share_color_spoken, i + 1)
                setOnClickListener { take(c) }
            })
        }
        // Last any other colour; it shows the one in use when that is none of the swatches.
        val other = own?.takeIf { it !in SharePill.COLORS }
        round(label("…", 16f, if (other != null && light(other)) Color.BLACK else ChromeColors.buttonText).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = ringed(swatch(activity, other ?: Color.TRANSPARENT), other != null)
            isSelected = other != null
            contentDescription = activity.getString(R.string.share_color_other)
            setOnClickListener { pickColor(own ?: SharePill.glyphColor) }
        })
    }

    private fun light(c: Int) = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c) > 128

    // The chosen one has a ring around it with the ground between, so that yellow shows it too.
    private fun ringed(fill: Drawable, chosen: Boolean): Drawable {
        if (!chosen) return fill
        val ring = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(dp(3f), ChromeColors[ChromeRole.ACCENT])
        }
        return LayerDrawable(arrayOf(ring, InsetDrawable(fill, dp(5f))))
    }

    private fun take(value: Int?) {
        color = value
        rebuild()
    }

    private fun pickColor(from: Int) {
        colorPicker = ShareColorPicker(activity, from, { pill(edit(it)) }, { colorPicker = null }) { take(it) }
    }

    private fun pickApp(words: String, sisters: Boolean) {
        appPicker = AppIconPicker(activity, words, sisters, { appPicker = null }) { take(SharePicture.ofIcon(it), ofApp = true) }
    }

    private fun take(taken: String, ofApp: Boolean) {
        picture = taken
        isAppIcon = ofApp
        icon = null
        rebuild()
    }

    fun takePicture(taken: String) = take(taken, ofApp = false)

    // ---- what it holds -------------------------------------------------------------------------------------

    /** What differs from the pill as it is by itself; null for nothing. */
    internal fun edit(color: Int? = this.color): ShareTargets.Edit? = ShareTargets.Edit(
        name.text.toString().trim().takeIf { it.isNotEmpty() && it != target.label },
        icon, color, color != null && colorsFrame, color != null && colorsText, picture, picture != null && isAppIcon
    ).takeIf { it.changes }

    fun state() = Bundle().apply {
        putString(OLD_KEY, oldKey)
        putString(KEY, target.key)
        target.link?.let { putStringArray(LINK, arrayOf(it.app, it.destination, it.name, it.picture)) }
        putBoolean(NEW, isNew)
        putBoolean(NOTED, noted)
        putString(NAME, name.text.toString())
        putString(ICON, icon)
        color?.let { putInt(COLOR, it) }
        putBoolean(FRAME, colorsFrame)
        putBoolean(TEXT, colorsText)
        putString(PICTURE, picture)
        putBoolean(APP_ICON, isAppIcon)
        colorPicker?.let { putInt(PICKING, it.color) }
        appPicker?.state()?.let { (words, sisters) -> putString(APPS, words); putBoolean(SISTERS, sisters) }
    }

    private fun refresh() {
        val edit = edit()
        name.hint = target.label
        reset.visibility = if (edit == null) View.GONE else View.VISIBLE
        for ((row, switch) in listOf(frameRow to frameSwitch, textRow to textSwitch)) {
            switch.isEnabled = color != null
            // The switch dims itself.
            (row as ViewGroup).getChildAt(1).alpha = if (color != null) 1f else 0.38f
        }
        preview.removeAllViews()
        preview.addView(pill(edit), FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8f) })
    }

    /** The pill as it looks with [edit]. */
    private fun pill(edit: ShareTargets.Edit?): View = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12f), dp(7f), dp(14f), dp(7f))
        background = Pills.background(activity, SharePill.frame(edit), main = true)
        addView(ImageView(activity).apply { setImageDrawable(SharePill.icon(activity, target, edit)) },
            LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(10f) })
        addView(label(edit?.name ?: target.label, 16f, SharePill.text(edit), bold = true).apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
    }

    private fun reset() {
        icon = null
        picture = null
        color = null
        frameSwitch.isChecked = false
        textSwitch.isChecked = false
        name.setText(target.label)
        name.setSelection(name.length())
        rebuild()
    }

    fun takeDestination(link: ShareTargets.Link, isProtected: Boolean) {
        if (link.key != oldKey && ShareTargets.links(activity).any { it.key == link.key }) {
            KxkbToast.show(activity, R.string.share_link_exists)
            return
        }
        // A name of one's own stays; the name of the old destination does not.
        val ownName = edit()?.name != null
        target = ShareDialog.Target(null, link, link.name, target.icon)
        if (!ownName) name.setText(link.name)
        noted = isProtected
        note.visibility = if (noted) View.VISIBLE else View.GONE
        rebuild()
    }

    private fun save() {
        val link = target.link
        if (link == null) {
            ShareTargets.setEdit(activity, target.key, edit())
        } else if (!ShareTargets.saveLink(activity, if (isNew) null else oldKey, link, edit())) {
            KxkbToast.show(activity, R.string.share_link_exists)
            return
        }
        dialog.dismiss()
        asks.saved()
    }

    /** Reset at the left, the others at the right; Reset on a line of its own where that is too narrow. */
    private class Foot(context: Context, private val reset: View, private val cancel: View, private val save: View) : ViewGroup(context) {
        private val gap = Pills.dp(context, 8f)
        private var stacked = false

        init {
            addView(reset)
            addView(cancel)
            addView(save)
        }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val width = MeasureSpec.getSize(widthSpec)
            val inner = width - paddingLeft - paddingRight
            for (v in listOf(reset, cancel, save)) {
                v.measure(MeasureSpec.makeMeasureSpec(inner, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            }
            stacked = reset.visibility == VISIBLE && reset.measuredWidth + cancel.measuredWidth + save.measuredWidth + 2 * gap > inner
            val above = if (stacked) reset.measuredHeight + gap else 0
            setMeasuredDimension(width, paddingTop + above + maxOf(cancel.measuredHeight, save.measuredHeight) + paddingBottom)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            fun place(v: View, x: Int, y: Int) = v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
            val y = paddingTop + if (stacked) reset.measuredHeight + gap else 0
            if (reset.visibility == VISIBLE) place(reset, paddingLeft, paddingTop)
            val x = width - paddingRight - save.measuredWidth
            place(save, x, y)
            place(cancel, x - gap - cancel.measuredWidth, y)
        }
    }

    companion object {
        private const val OLD_KEY = "oldKey"
        const val KEY = "key"
        private const val LINK = "link"
        const val NEW = "new"
        const val NOTED = "noted"
        private const val NAME = "name"
        private const val ICON = "icon"
        private const val COLOR = "color"
        private const val FRAME = "frame"
        private const val TEXT = "text"
        private const val PICTURE = "picture"
        private const val APP_ICON = "appIcon"
        private const val PICKING = "picking"
        private const val APPS = "apps"
        private const val SISTERS = "sisters"

        fun linkOf(b: Bundle): ShareTargets.Link? =
            b.getStringArray(LINK)?.let { ShareTargets.Link(it[0]!!, it[1]!!, it[2]!!, it[3]) }

        private fun editOf(b: Bundle) = ShareTargets.Edit(
            null, b.getString(ICON), if (b.containsKey(COLOR)) b.getInt(COLOR) else null,
            b.getBoolean(FRAME), b.getBoolean(TEXT), b.getString(PICTURE), b.getBoolean(APP_ICON)
        )

        fun swatch(context: Context, c: Int): Drawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(c)
            setStroke(maxOf(1, Pills.dp(context, 1f)), ChromeColors.divider)
        }
    }
}
