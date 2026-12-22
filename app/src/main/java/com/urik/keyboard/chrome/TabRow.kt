package com.urik.keyboard.chrome

import android.content.Context
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The house tab bar — folder tabs, the look 白い熊 天気, 白い熊 書類管理, 白い熊 応用管理 and 白い熊 時間
 * share (白い熊, 2026-12-22): one line runs along the bottom of the bar, turns up the left side of the
 * chosen tab, along its top, slants down on its right and runs on. The tabs behind are lower and show
 * their own outline, shaded. The chosen label is bold in the tab-label colour, the others dim. Nothing
 * is filled. The row scrolls sideways and brings the chosen tab into view.
 *
 * [top] is the first level of a screen; [sub] the second level beneath it, the same tab in a smaller
 * size. A tab may carry its icon before the label and the number of things behind it after.
 */
object TabRow {
    class Tab(
        val key: String,
        val label: CharSequence,
        val icon: ChromeIcons.Icon? = null,
        val color: Int = 0,
        val count: Int? = null
    )

    /** The measures of one level, in dp and sp. */
    private class Level(val textSp: Float, val restDp: Float, val barDp: Float, val iconDp: Float)

    private val TOP = Level(textSp = 15f, restDp = 34f, barDp = 42f, iconDp = 18f)
    private val SUB = Level(textSp = 13f, restDp = 28f, barDp = 35f, iconDp = 15f)

    fun top(context: Context, tabs: List<Tab>, selected: String?, onSelect: (String) -> Unit): View =
        bar(context, tabs, selected, TOP, onSelect)

    fun sub(context: Context, tabs: List<Tab>, selected: String?, onSelect: (String) -> Unit): View =
        bar(context, tabs, selected, SUB, onSelect)

    private fun bar(context: Context, tabs: List<Tab>, selected: String?, level: Level, onSelect: (String) -> Unit): View {
        val row = Row(context, level)
        row.build(tabs, selected, onSelect)
        return object : HorizontalScrollView(context) {
            private var downX = 0f
            private var downY = 0f

            // A row wider than the screen keeps a sideways drag for itself, so that a page which steps
            // through its tabs on a fling does not take the drag that reaches the tabs cut off at the edge.
            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                val scrollable = canScrollHorizontally(1) || canScrollHorizontally(-1)
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        downX = ev.x
                        downY = ev.y
                        if (scrollable) parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = kotlin.math.abs(ev.x - downX)
                        val dy = kotlin.math.abs(ev.y - downY)
                        if (scrollable && dy > dx && dy > Pills.dp(context, 8f)) {
                            parent?.requestDisallowInterceptTouchEvent(false)
                        }
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            setPadding(Pills.dp(context, 8f), Pills.dp(context, 4f), 0, 0)
            clipToPadding = false
            addView(
                row,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Pills.dp(context, level.barDp))
            )
            post { row.chosen?.let { smoothScrollTo((it.left - width / 4).coerceAtLeast(0), 0) } }
        }
    }

    private class Row(context: Context, private val level: Level) : LinearLayout(context) {
        private val density = resources.displayMetrics.density
        private val slant = 10f * density
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
            pathEffect = CornerPathEffect(8f * density)
        }
        private val shaded = Paint(line)
        var chosen: View? = null
            private set

        init {
            orientation = HORIZONTAL
            gravity = Gravity.BOTTOM
            setWillNotDraw(false)
        }

        fun build(tabs: List<Tab>, selected: String?, onSelect: (String) -> Unit) {
            removeAllViews()
            chosen = null
            line.color = ChromeColors[ChromeRole.TAB_FRAME]
            shaded.color = ChromeColors.withAlpha(ChromeColors[ChromeRole.TAB_FRAME], 100f / 255f)
            for (tab in tabs) {
                val on = tab.key == selected
                val view = tabView(tab, on).apply { setOnClickListener { if (!on) onSelect(tab.key) } }
                addView(
                    view,
                    LayoutParams(
                        LayoutParams.WRAP_CONTENT,
                        if (on) LayoutParams.MATCH_PARENT else (level.restDp * density).toInt()
                    ).apply {
                        marginEnd = slant.toInt()
                        if (on) topMargin = (4f * density).toInt()
                    }
                )
                if (on) chosen = view
            }
            invalidate()
        }

        private fun tabView(tab: Tab, on: Boolean): View = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12f * density).toInt(), 0, (8f * density).toInt(), 0)
            val ink = ChromeColors[if (on) ChromeRole.TAB_LABEL else ChromeRole.TAB_DIM]
            tab.icon?.let { icon ->
                val side = (level.iconDp * density).toInt()
                addView(
                    ImageView(context).apply {
                        setImageDrawable(ChromeIcons.drawable(context, icon, tab.color, level.iconDp))
                        alpha = if (on) 1f else 0.6f
                    },
                    LayoutParams(side, side).apply { marginEnd = (6f * density).toInt() }
                )
            }
            addView(
                TextView(context).apply {
                    text = SpannableStringBuilder(tab.label).apply {
                        if (on) setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        tab.count?.let { append("  ").append(it.toString()) }
                    }
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    maxWidth = (200f * density).toInt()
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, level.textSp)
                    setTextColor(ink)
                }
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val bottom = height - line.strokeWidth / 2
            val end = width.toFloat()
            val on = chosen
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child === on) continue
                val top = child.top + line.strokeWidth / 2
                canvas.drawPath(
                    Path().apply {
                        moveTo(child.left.toFloat(), bottom)
                        lineTo(child.left.toFloat(), top)
                        lineTo(child.right.toFloat(), top)
                        lineTo(child.right + slant, bottom)
                    },
                    shaded
                )
            }
            canvas.drawPath(
                Path().apply {
                    moveTo(0f, bottom)
                    if (on != null) {
                        val top = on.top + line.strokeWidth / 2
                        lineTo(on.left.toFloat(), bottom)
                        lineTo(on.left.toFloat(), top)
                        lineTo(on.right.toFloat(), top)
                        lineTo(on.right + slant, bottom)
                    }
                    lineTo(end, bottom)
                },
                line
            )
        }
    }

    /** The tab a screen was last left on, kept with the chrome preferences so it travels in the export. */
    fun stored(context: Context, key: String): String? = try {
        ChromeColors.prefs(context)?.getString("tab_$key", null)
    } catch (_: Throwable) {
        null
    }

    fun store(context: Context, key: String, value: String) {
        try { ChromeColors.prefs(context)?.edit()?.putString("tab_$key", value)?.apply() } catch (_: Throwable) {}
    }
}
