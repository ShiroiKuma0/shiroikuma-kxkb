package com.urik.keyboard.ui.keyboard.components

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.urik.keyboard.R
import com.urik.keyboard.service.CorrectionItem
import kotlin.math.roundToInt

/**
 * The row above the suggestion bar: the last words typed, each followed by the words the same taps spell, as
 * outlined pills — "it → (in) (on)". The newest stands at the right; the oldest that do not fit are left out.
 * One tap on a pill corrects the word (白い熊, 2026-12-26). The row never changes its height, so nothing jumps.
 */
class CorrectionStripView(context: Context) : LinearLayout(context) {
    /** What the row takes from the keyboard's look. */
    data class Look(val accent: Int, val background: Int, val typeface: Typeface, val textScale: Float)

    /** A pill was tapped: the word's id, and the rival to put in its place (null = undo). */
    var onPick: ((id: Long, rival: String?) -> Unit)? = null

    private var items: List<CorrectionItem> = emptyList()
    private var look = Look(Color.YELLOW, Color.BLACK, Typeface.DEFAULT, 1f)
    private var heightPx = 0
    private var shownWidth = -1

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        clipChildren = true
    }

    fun setLook(look: Look, heightPx: Int) {
        if (look == this.look && heightPx == this.heightPx) return
        this.look = look
        this.heightPx = heightPx
        setBackgroundColor(look.background)
        rebuild()
    }

    fun setItems(items: List<CorrectionItem>) {
        if (items == this.items) return
        this.items = items
        rebuild()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Views cannot be exchanged in the middle of a layout pass.
        if (w != shownWidth) post { rebuild() }
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private fun rebuild() {
        removeAllViews()
        shownWidth = width
        if (width <= 0 || heightPx <= 0) return
        var room = width - 2 * dp(SIDE_DP)
        val groups = mutableListOf<View>()
        for (item in items.asReversed()) {
            val group = groupOf(item)
            group.measure(
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(heightPx, MeasureSpec.EXACTLY)
            )
            val needed = group.measuredWidth + if (groups.isEmpty()) 0 else dp(GROUP_GAP_DP)
            if (needed > room) break
            room -= needed
            groups.add(0, group)
        }
        groups.forEachIndexed { index, group ->
            addView(
                group,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                    leftMargin = if (index == 0) 0 else dp(GROUP_GAP_DP)
                    if (index == groups.lastIndex) rightMargin = dp(SIDE_DP)
                }
            )
        }
    }

    private fun groupOf(item: CorrectionItem): LinearLayout = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val undo = item.undo
        addView(label(if (undo != null) "✓ ${item.word}" else "${item.word} →", item.suspected))
        if (undo != null) {
            addView(pill("↺ $undo", false, context.getString(R.string.correction_strip_undo, item.word, undo)) {
                onPick?.invoke(item.id, null)
            })
        } else {
            item.rivals.forEach { rival ->
                addView(
                    pill(rival, item.suspected, context.getString(R.string.correction_strip_replace, item.word, rival)) {
                        onPick?.invoke(item.id, rival)
                    }
                )
            }
        }
    }

    private fun text(value: String, bold: Boolean) = TextView(context).apply {
        text = value
        maxLines = 1
        includeFontPadding = false
        gravity = Gravity.CENTER
        // Sized by the row, not by the system's font scale: a higher row gives larger words.
        setTextSize(TypedValue.COMPLEX_UNIT_PX, heightPx * TEXT_SHARE * look.textScale.coerceIn(0.5f, MAX_TEXT_SCALE))
        setTypeface(look.typeface, if (bold) Typeface.BOLD else look.typeface.style)
    }

    private fun label(value: String, suspected: Boolean) = text(value, suspected).apply {
        setTextColor(if (suspected) look.accent else dimmed(look.accent))
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
    }

    private fun pill(value: String, suspected: Boolean, description: String, onTap: () -> Unit) =
        text(value, suspected).apply {
            setTextColor(look.accent)
            contentDescription = description
            val side = dp(PILL_SIDE_DP)
            setPadding(side, 0, side, 0)
            minWidth = dp(PILL_MIN_WIDTH_DP)
            // The frame is drawn inside the view, whose whole height answers the finger.
            background = android.graphics.drawable.InsetDrawable(
                GradientDrawable().apply {
                    cornerRadius = heightPx.toFloat()
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(if (suspected) 3f else 1.25f), look.accent)
                },
                0, dp(PILL_INSET_DP), 0, dp(PILL_INSET_DP)
            )
            // An InsetDrawable brings its insets as padding.
            setPadding(side, 0, side, 0)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                leftMargin = dp(PILL_GAP_DP)
            }
            setOnClickListener { onTap() }
        }

    private fun dimmed(color: Int) = Color.argb(0xB4, Color.red(color), Color.green(color), Color.blue(color))

    companion object {
        const val DEFAULT_HEIGHT_DP = 36
        const val MIN_HEIGHT_DP = 24
        const val MAX_HEIGHT_DP = 64

        private const val TEXT_SHARE = 0.47f
        private const val MAX_TEXT_SCALE = 1.4f
        private const val SIDE_DP = 8f
        private const val GROUP_GAP_DP = 18f
        private const val PILL_GAP_DP = 6f
        private const val PILL_SIDE_DP = 12f
        private const val PILL_MIN_WIDTH_DP = 44f
        private const val PILL_INSET_DP = 4f
    }
}
