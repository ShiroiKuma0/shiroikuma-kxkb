package com.urik.keyboard.settings

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeIcons.Does
import com.urik.keyboard.chrome.ChromeIcons.Icon
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.Pills

/** The gestures worth knowing, pulled up over the start page: a black sheet in the dialog frame. */
object TipsSheet {
    private class Tip(val title: Int, val note: Int, val icon: Icon, val does: Does)

    private val tips = listOf(
        Tip(R.string.tip_1_title, R.string.tip_1_description, Icon.BOOK, Does.MESSAGE),
        Tip(R.string.tip_2_title, R.string.tip_2_description, Icon.TEXT, Does.CONTACT),
        Tip(R.string.tip_3_title, R.string.tip_3_description, Icon.KEYCAP, Does.VIEW),
        Tip(R.string.tip_4_title, R.string.tip_4_description, Icon.BLOCK, Does.BLOCK),
        Tip(R.string.tip_5_title, R.string.tip_5_description, Icon.COPY, Does.SHARE),
        Tip(R.string.tip_space_title, R.string.tip_space_description, Icon.MOVE, Does.CONNECT),
        Tip(R.string.tip_7_title, R.string.tip_7_description, Icon.DELETE, Does.DELETE)
    )

    fun show(context: Context): BottomSheetDialog {
        val dialog = BottomSheetDialog(context)
        dialog.setContentView(NestedScrollView(context).apply { addView(contents(context)) })
        // The library's own ground goes, so that the frame's round corners stand free.
        dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.apply {
            backgroundTintList = null
            background = panel(context)
        }
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.show()
        return dialog
    }

    private fun panel(c: Context) = GradientDrawable().apply {
        val r = dp(c, 22f).toFloat()
        cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        setColor(ChromeColors[ChromeRole.DIALOG_GROUND])
        setStroke(dp(c, 2f), ChromeColors[ChromeRole.DIALOG_FRAME])
    }

    internal fun contents(c: Context): View = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(c, 20f), dp(c, 14f), dp(c, 20f), dp(c, 20f))
        // The grip that says the sheet can be pulled.
        addView(
            View(c).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(c, 2f).toFloat()
                    setColor(ChromeColors[ChromeRole.DIALOG_FRAME])
                }
            },
            LinearLayout.LayoutParams(dp(c, 36f), dp(c, 4f)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        )
        addView(LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(c, 10f), 0, dp(c, 6f))
            addView(
                View(c).apply { background = ChromeIcons.drawable(c, Icon.INFO, Does.SHARE) },
                LinearLayout.LayoutParams(dp(c, 25f), dp(c, 25f)).apply { marginEnd = dp(c, 10f) }
            )
            addView(TextView(c).apply {
                setText(R.string.tips_title)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(ChromeColors[ChromeRole.DIALOG_TITLE])
            })
        })
        tips.forEach { addView(row(c, it)) }
    }

    private fun row(c: Context, tip: Tip): View = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.TOP
        setPadding(0, dp(c, 7f), 0, dp(c, 7f))
        val label = TextView(context).apply {
            setText(tip.title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(ChromeColors.text)
        }
        // The icon follows the label's text size, and stands on the label's line.
        val icon = maxOf(dp(c, 18f), (label.textSize * 1.25f).toInt())
        addView(
            View(context).apply { background = ChromeIcons.drawable(context, tip.icon, tip.does) },
            LinearLayout.LayoutParams(icon, icon)
        )
        addView(
            View(context).apply { setBackgroundColor(ChromeColors.note) },
            LinearLayout.LayoutParams(dp(c, 2f), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                marginStart = dp(c, 12f)
                marginEnd = dp(c, 10f)
            }
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(label)
                addView(TextView(context).apply {
                    setText(tip.note)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(ChromeColors.note)
                })
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
    }

    private fun dp(c: Context, v: Float): Int = Pills.dp(c, v)
}
