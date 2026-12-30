package com.urik.keyboard.chrome

import androidx.appcompat.widget.AppCompatImageView
import androidx.appcompat.widget.AppCompatImageButton
import android.widget.TextView
import android.widget.ImageView
import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.annotation.Keep
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatCheckedTextView
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.AppCompatSeekBar
import androidx.appcompat.widget.AppCompatTextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.theme.MaterialComponentsViewInflater

/**
 * The one place every inflated widget of the app passes through (the theme's `viewInflaterClass`), so the
 * button, switch and colour rules reach screens nobody restyled by hand — the stock dialog button bar
 * included: every `Button` becomes an outlined pill (a dialog's confirming button the main one), every
 * switch the outlined one, and text in the two theme yellows follows the settable text and note roles.
 */
@Keep
class KxkbViewInflater : MaterialComponentsViewInflater() {
    override fun createButton(context: Context, attrs: AttributeSet): AppCompatButton {
        val b = super.createButton(context, attrs)
        when (attrs.getAttributeResourceValue(ANDROID_NS, "id", 0)) {
            android.R.id.button1 -> Pills.styleDialogButton(b, main = true)
            android.R.id.button2, android.R.id.button3 -> Pills.styleDialogButton(b, main = false)
            else -> Pills.style(b, main = isMain(attrs))
        }
        return b
    }

    override fun createTextView(context: Context, attrs: AttributeSet?): AppCompatTextView {
        val t = super.createTextView(context, attrs)
        if (attrs != null && paintByTag(t, attrs)) return t
        if (ChromeColors.customised) {
            when (t.currentTextColor) {
                DEFAULT_TEXT -> t.setTextColor(ChromeColors.text)
                DEFAULT_NOTE -> t.setTextColor(ChromeColors.note)
            }
        }
        return t
    }

    // The stock controls of the plain settings pages take their colours from the theme; each is given the
    // roles of its own item here — a slider, a text field, a selection mark — whatever the roles are set to.
    override fun createSeekBar(context: Context, attrs: AttributeSet): AppCompatSeekBar =
        super.createSeekBar(context, attrs).also {
            it.progressTintList = ColorStateList.valueOf(ChromeColors[ChromeRole.SLIDER_ACTIVE])
            it.thumbTintList = ColorStateList.valueOf(ChromeColors[ChromeRole.SLIDER_ACTIVE])
            it.progressBackgroundTintList = ColorStateList.valueOf(ChromeColors[ChromeRole.SLIDER_REST])
        }

    override fun createEditText(context: Context, attrs: AttributeSet): AppCompatEditText =
        super.createEditText(context, attrs).also {
            it.setTextColor(ChromeColors[ChromeRole.FIELD_TEXT])
            it.setHintTextColor(ChromeColors[ChromeRole.FIELD_HINT])
            it.backgroundTintList = ColorStateList.valueOf(ChromeColors[ChromeRole.FIELD_LINE])
            it.highlightColor = ChromeColors[ChromeRole.SELECTION]
            paintByTag(it, attrs)
        }

    /** A selection mark stays a mark (never a switch): chosen and not chosen each have a role. */
    private fun marks() = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(ChromeColors[ChromeRole.MARK_ON], ChromeColors[ChromeRole.MARK_OFF])
    )

    override fun createCheckBox(context: Context, attrs: AttributeSet): AppCompatCheckBox =
        super.createCheckBox(context, attrs).also {
            it.buttonTintList = marks()
            it.setTextColor(ChromeColors.text)
        }

    override fun createRadioButton(context: Context, attrs: AttributeSet): AppCompatRadioButton =
        super.createRadioButton(context, attrs).also {
            it.buttonTintList = marks()
            it.setTextColor(ChromeColors.text)
        }

    override fun createCheckedTextView(context: Context, attrs: AttributeSet): AppCompatCheckedTextView =
        super.createCheckedTextView(context, attrs).also {
            it.checkMarkTintList = marks()
            it.setTextColor(ChromeColors[ChromeRole.DIALOG_TEXT])
        }

    override fun createImageButton(context: Context, attrs: AttributeSet): AppCompatImageButton =
        super.createImageButton(context, attrs).also { paintByTag(it, attrs) }

    override fun createImageView(context: Context, attrs: AttributeSet): AppCompatImageView =
        super.createImageView(context, attrs).also { paintByTag(it, attrs) }

    /**
     * The fork's own layouts hold no colour: a view names its ROLE in `android:tag` — `ink:<role>` for its
     * text, `bg:<role>` for its ground, `tint:<role>` for its image, `box:<role>` for a field framed all round — and is painted here, the one place
     * every inflated view passes through. Returns whether the tag named a role.
     */
    private fun paintByTag(view: View, attrs: AttributeSet): Boolean {
        val tag = attrs.getAttributeValue(ANDROID_NS, "tag") ?: return false
        val sep = tag.indexOf(':')
        if (sep <= 0) return false
        val role = ROLE_BY_KEY[tag.substring(sep + 1)] ?: return false
        val color = ChromeColors[role]
        when (tag.substring(0, sep)) {
            "ink" -> (view as? TextView)?.setTextColor(color) ?: return false
            "bg" -> view.setBackgroundColor(color)
            "box" -> {
                // The tint of a stock field colours its line; over a box it would fill the whole of it.
                view.backgroundTintList = null
                view.background = GradientDrawable().apply {
                    setColor(ChromeColors.background)
                    cornerRadius = Pills.dp(view.context, 14f).toFloat()
                    setStroke(Pills.dp(view.context, 1.5f), color)
                }
            }
            "tint" -> (view as? ImageView)?.imageTintList = ColorStateList.valueOf(color)
            else -> return false
        }
        return true
    }

    override fun createView(context: Context, name: String, attrs: AttributeSet): View? = when (name) {
        // A bare rule or divider of ours: a plain View whose ground is its role.
        "View" -> if (attrs.getAttributeValue(ANDROID_NS, "tag")?.startsWith("bg:") == true) {
            View(context, attrs).also { paintByTag(it, attrs) }
        } else {
            null
        }
        "androidx.appcompat.widget.SwitchCompat",
        "com.google.android.material.switchmaterial.SwitchMaterial" -> KxkbSwitch(context, attrs)
        "com.google.android.material.button.MaterialButton" ->
            MaterialButton(context, attrs).also { Pills.style(it, main = isMain(attrs)) }
        else -> null
    }

    /** A layout marks the main action of its block with `android:tag="main"`. */
    private fun isMain(attrs: AttributeSet): Boolean = attrs.getAttributeValue(ANDROID_NS, "tag") == "main"

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        val ROLE_BY_KEY: Map<String, ChromeRole> = ChromeRole.entries.associateBy { it.key }
        val DEFAULT_TEXT: Int get() = ChromeColors.defaultOf(ChromeRole.TEXT)
        val DEFAULT_NOTE: Int get() = ChromeColors.defaultOf(ChromeRole.NOTE)
    }
}
