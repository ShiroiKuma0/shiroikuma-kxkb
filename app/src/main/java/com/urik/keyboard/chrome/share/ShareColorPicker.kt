package com.urik.keyboard.chrome.share

import android.app.Activity
import android.graphics.Color
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.Pills
import com.urik.keyboard.chrome.SectionIndex

/**
 * Any colour for a share pill: the pill itself as it will look, the swatches, three sliders with their values and the
 * code. All of them follow each other; nothing is taken before OK.
 */
internal class ShareColorPicker(
    private val activity: Activity,
    initial: Int,
    private val previewOf: (Int) -> View,
    onClosed: () -> Unit,
    onColor: (Int) -> Unit
) {
    var color = initial
        private set

    private var following = false
    private val preview = FrameLayout(activity)
    private val code = EditText(activity)
    private val channels = listOf(Channel("R", R.string.color_red, 16), Channel("G", R.string.color_green, 8), Channel("B", R.string.color_blue, 0))
    private val dialog: AlertDialog

    private fun dp(v: Float) = Pills.dp(activity, v)

    init {
        val swatches = SectionIndex.Flow(activity, dp(6f))
        SharePill.COLORS.forEachIndexed { i, c ->
            swatches.addView(View(activity).apply {
                background = ShareEditor.swatch(activity, c)
                contentDescription = activity.getString(R.string.share_color_spoken, i + 1)
                setOnClickListener { follow(c) }
            }, ViewGroup.LayoutParams(dp(32f), dp(32f)))
        }
        code.apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            contentDescription = activity.getString(R.string.color_hex)
            setTextColor(ChromeColors[ChromeRole.FIELD_TEXT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    // Half a code is no colour yet: the last whole one stays.
                    if (!following) parse(s.toString())?.let { follow(it, typed = true) }
                }
            })
        }
        val controls = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), 0, dp(20f), 0)
            // The field is not to open the keyboard by itself.
            isFocusableInTouchMode = true
            fun row(v: View, above: Float) = addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(above) })
            row(swatches, 8f)
            channels.forEach { row(it.row, 8f) }
            row(code, 8f)
        }
        // The preview stays in sight when the controls scroll.
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            preview.setPadding(dp(20f), dp(10f), dp(20f), dp(4f))
            addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(ScrollView(activity).apply { addView(controls) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        follow(initial)
        dialog = AlertDialog.Builder(activity, R.style.Theme_Urik_Dialog)
            .setTitle(R.string.share_color)
            .setIcon(ChromeIcons.drawable(activity, ChromeIcons.Icon.PALETTE, ChromeIcons.Does.SHARE, 24f))
            .setView(content)
            .setPositiveButton(android.R.string.ok) { _, _ -> onColor(color) }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { onClosed() }
            .show()
    }

    fun dismiss() = dialog.dismiss()

    private fun follow(to: Int, typed: Boolean = false) {
        color = to
        following = true
        // Not under the hand that is typing.
        if (!typed) {
            code.setText(String.format("#%06X", to and 0xFFFFFF))
            code.setSelection(code.length())
        }
        channels.forEach { it.show(to) }
        following = false
        preview.removeAllViews()
        preview.addView(previewOf(to), FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    }

    /** One slider, 0 to 255: the eight bits of the colour above [shift]. */
    private inner class Channel(letter: String, name: Int, private val shift: Int) {
        private val value = text("").apply { gravity = Gravity.END }
        private val slider = SeekBar(activity).apply {
            max = 255
            contentDescription = activity.getString(name)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (!following) follow((color and (0xFF shl shift).inv()) or (progress shl shift))
                }

                override fun onStartTrackingTouch(bar: SeekBar) = Unit

                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        val row = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(text(letter), LinearLayout.LayoutParams(dp(22f), WRAP_CONTENT))
            addView(slider, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            // As wide as the widest value, so that the slider keeps its length.
            addView(value, LinearLayout.LayoutParams(value.paint.measureText("000").toInt() + 2, WRAP_CONTENT))
        }

        private fun text(t: String) = TextView(activity).apply {
            text = t
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(ChromeColors[ChromeRole.DIALOG_TEXT])
        }

        fun show(color: Int) {
            val part = (color ushr shift) and 0xFF
            slider.progress = part
            value.text = part.toString()
        }
    }

    companion object {
        /** “#RRGGBB”, with or without its sign; a pill has no half-clear colours. */
        fun parse(text: String): Int? =
            text.trim().removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let { it or Color.BLACK }
    }
}
