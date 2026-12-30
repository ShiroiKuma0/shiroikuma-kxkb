package com.urik.keyboard.chrome

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The big tiles of a start page (白い熊, 2026-12-30: a short pill with a long line of text beneath did not
 * read as one thing). Everything about an action stands inside its one frame, and the whole frame is
 * pressed: a large icon in a ring of its own colour, the title, what it does, a › at the right.
 */
object Tiles {
    class Tile(
        val title: CharSequence,
        val note: CharSequence,
        val icon: ChromeIcons.Icon,
        val does: ChromeIcons.Does,
        val onClick: () -> Unit
    )

    private const val CORNER_DP = 20f
    private const val GAP_DP = 12f

    /** A page narrower than this, measured in the letters it holds, takes one tile to a row. */
    private const val TWO_COLUMNS_FROM_DP = 520f

    /** [main] over the whole width, with the thick frame; the [others] beneath it, two to a row where they fit. */
    fun grid(c: Context, main: Tile, others: List<Tile>): LinearLayout {
        val config = c.resources.configuration
        val columns = if (config.screenWidthDp / config.fontScale >= TWO_COLUMNS_FROM_DP) 2 else 1
        val gap = Pills.dp(c, GAP_DP)
        return LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            addView(tile(c, main, main = true), LinearLayout.LayoutParams(MATCH, WRAP))
            others.chunked(columns).forEach { row ->
                addView(
                    LinearLayout(c).apply {
                        orientation = LinearLayout.HORIZONTAL
                        // As tall as the taller of the two, both of them.
                        row.forEachIndexed { i, t ->
                            addView(tile(c, t, main = false), LinearLayout.LayoutParams(0, MATCH, 1f).apply {
                                if (i > 0) marginStart = gap
                            })
                        }
                    },
                    LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = gap }
                )
            }
        }
    }

    private fun tile(c: Context, t: Tile, main: Boolean): View = LinearLayout(c).apply {
        val tint = ChromeIcons.color(t.does)
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = frame(c, main)
        isClickable = true
        isFocusable = true
        minimumHeight = dp(if (main) 108f else 92f)
        setPadding(dp(18f), dp(14f), dp(16f), dp(14f))

        val ring = dp(if (main) 68f else 56f)
        addView(
            FrameLayout(c).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ChromeColors[ChromeRole.BUTTON_GROUND])
                    setStroke(dp(if (main) 2.5f else 1.75f), tint)
                }
                val size = dp(if (main) 38f else 30f)
                addView(
                    View(c).apply { background = ChromeIcons.drawable(c, t.icon, tint) },
                    FrameLayout.LayoutParams(size, size, Gravity.CENTER)
                )
            },
            LinearLayout.LayoutParams(ring, ring).apply { marginEnd = dp(16f) }
        )
        addView(
            LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(c).apply {
                    text = t.title
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (main) 22f else 18f)
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(ChromeColors.buttonText)
                })
                addView(TextView(c).apply {
                    text = t.note
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (main) 14f else 13f)
                    setTextColor(ChromeColors.note)
                    setPadding(0, dp(3f), 0, 0)
                })
            },
            LinearLayout.LayoutParams(0, WRAP, 1f)
        )
        addView(TextView(c).apply {
            text = "›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (main) 28f else 24f)
            setTextColor(ChromeColors.buttonText)
            setPadding(dp(10f), 0, 0, dp(3f))
        })
        setOnClickListener { t.onClick() }
    }

    private fun frame(c: Context, main: Boolean): RippleDrawable {
        val corner = Pills.dp(c, CORNER_DP).toFloat()
        val color = ChromeColors.buttonFrame
        val shape = GradientDrawable().apply {
            cornerRadius = corner
            setColor(ChromeColors[ChromeRole.BUTTON_GROUND])
            setStroke(Pills.dp(c, if (main) Pills.MAIN_DP else Pills.REGULAR_DP), color)
        }
        val mask = GradientDrawable().apply {
            cornerRadius = corner
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(ChromeColors.ripple(color)), shape, mask)
    }

    private fun View.dp(v: Float): Int = Pills.dp(context, v)

    private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
}
