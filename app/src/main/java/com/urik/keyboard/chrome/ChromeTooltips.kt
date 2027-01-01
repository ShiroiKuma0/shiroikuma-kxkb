package com.urik.keyboard.chrome

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import android.widget.TextView
import com.urik.keyboard.R

/**
 * The hint a long-press shows on an icon of a bar. The platform draws its tooltip from theme attributes an
 * app cannot set — a light grey box — so every view that carries one hands its text over to a small popup
 * of ours, in the toast roles: ground, frame and text.
 *
 * The views come and go (a menu is rebuilt), so the window is looked through again after every layout
 * pass. From Android 11 on; older systems keep the platform's tooltip, since a view's own long-press
 * cannot be told apart there.
 */
object ChromeTooltips {
    private const val SHOWN_MS = 2500L

    fun watch(activity: Activity) = watch(activity.window.decorView)

    /** The same for a window of its own, as the file dialog has one. */
    fun watch(decor: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        decor.viewTreeObserver.addOnGlobalLayoutListener { adopt(decor) }
    }

    private fun adopt(view: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val text = view.tooltipText
        if (text != null) {
            view.tooltipText = null
            val ours = view.getTag(R.id.kxkb_tooltip_text) != null
            // A view with a long-press of its own keeps it, and simply has no hint.
            if (ours || !view.hasOnLongClickListeners()) {
                view.setTag(R.id.kxkb_tooltip_text, text)
                if (!ours) {
                    view.setOnLongClickListener {
                        (it.getTag(R.id.kxkb_tooltip_text) as? CharSequence)?.let { hint -> show(it, hint) }
                        true
                    }
                }
            }
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) adopt(view.getChildAt(i))
    }

    private fun show(anchor: View, text: CharSequence) {
        val context = anchor.context
        fun dp(v: Float) = Pills.dp(context, v)
        val hint = TextView(context).apply {
            this.text = text
            maxLines = 1
            setTextColor(ChromeColors[ChromeRole.TOAST_TEXT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPaddingRelative(dp(12f), dp(6f), dp(12f), dp(6f))
            background = GradientDrawable().apply {
                cornerRadius = dp(8f).toFloat()
                setColor(ChromeColors[ChromeRole.TOAST_GROUND])
                setStroke(maxOf(1, dp(1.25f)), ChromeColors[ChromeRole.TOAST_FRAME])
            }
        }
        hint.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        // A pure overlay: it takes no touches, and the platform keeps it on the screen.
        val popup = PopupWindow(hint, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        popup.isTouchable = false
        val shown = runCatching { popup.showAsDropDown(anchor, (anchor.width - hint.measuredWidth) / 2, dp(4f)) }
        if (shown.isSuccess) anchor.postDelayed({ if (popup.isShowing) runCatching { popup.dismiss() } }, SHOWN_MS)
    }
}
