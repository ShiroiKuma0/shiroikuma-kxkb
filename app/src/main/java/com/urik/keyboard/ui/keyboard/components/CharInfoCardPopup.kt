package com.urik.keyboard.ui.keyboard.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.PopupWindow
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import com.urik.keyboard.R
import com.urik.keyboard.theme.ThemeManager
import com.urik.keyboard.unicode.UnicodeInfo
import com.urik.keyboard.unicode.UnicodeJa
import java.util.Locale

/**
 * The character card: what the character under the finger IS, shown above a long-press (XK) strip while the
 * finger slides along it — so that "@" and "＠", or "a" and "а", can be told apart (白い熊, 2026-12-10).
 *
 * A specification sheet. Title line: the official name and the code point. Left, at the full height of the
 * card: the glyph in a measured cell (baseline, advance box, width class, advance in em). Middle: the Japanese
 * name and the property table. Right, also at full height: what the character is a variant of, drawn at the
 * same scale — or, in the other direction, the characters that are variants of it. With neither, the table
 * takes the room.
 *
 * While its strip is up the card never takes a touch and keeps ONE size, so nothing jumps while the highlight
 * rolls. It is a window of its own; the strips are untouched by it.
 *
 * **Held** ([pin] — the finger was pulled up before the release, so nothing was entered) the card stays on
 * screen and takes touches: a tap on it enters its character; a tap on a variant shows that variant's card,
 * with a back arrow to return, and a tap there enters the variant; a tap on the code point copies it; a long
 * press on any text — or on the glyph — copies that text; ✕ or a touch outside closes it. With 白い熊 文字
 * installed, a pill opens the character there ([openInMoji]).
 */
class CharInfoCardPopup(private val context: Context, themeManager: ThemeManager, private val japanese: UnicodeJa) :
    PopupWindow() {
    private val card = CardView(context, themeManager)
    private val density = context.resources.displayMetrics.density
    private var shownText: String? = null
    private var scale = 1f
    private var pinned = false
    private val history = ArrayDeque<String>()
    private var onEnter: ((String) -> Unit)? = null

    /** The size 白い熊 set for the card (1 = as designed); set before [showAbove]. */
    var userScale = 1f

    /**
     * The long-press list of the key this card was raised from (its own character first), and what appends a
     * character to that list in the layout. With both set, a held card offers "Add to this key" for a
     * character that is not in the list yet.
     */
    var keyList: List<String>? = null
    var onAddToKey: ((String) -> Unit)? = null

    /** Colour of the baseline drawn through the glyph cells. */
    var baselineColor: Int
        get() = card.baselineColor
        set(value) { card.baselineColor = value }

    init {
        contentView = card
        isTouchable = false
        isFocusable = false
        isOutsideTouchable = false
        animationStyle = 0
        setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        inputMethodMode = INPUT_METHOD_NOT_NEEDED
    }

    /**
     * Raise the card above a strip that hangs from [anchor] by [stripYOffset] (the strip's own `showAsDropDown`
     * offset, so its top edge is `anchor.bottom + stripYOffset`). Too little room above the strip scales the
     * card down; far too little, and it stays away.
     */
    fun showAbove(anchor: View, stripYOffset: Int, text: String, held: Boolean = false) {
        if (!anchor.isAttachedToWindow || anchor.windowToken == null) return
        val metrics = context.resources.displayMetrics
        val gap = (6 * density).toInt()
        val margin = (8 * density).toInt()
        val cardWidth = minOf(metrics.widthPixels - margin * 2, (MAX_WIDTH_DP * density * userScale).toInt())
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val stripTop = location[1] + anchor.height + stripYOffset
        val room = stripTop - gap - margin
        val natural = card.configure(cardWidth, userScale, footer = held)
        var cardHeight = natural
        scale = userScale
        if (natural > room) {
            val fit = room.toFloat() / natural
            if (fit < MIN_SCALE) return
            scale = userScale * fit
            cardHeight = card.configure(cardWidth, scale, footer = held)
        }
        width = cardWidth
        height = cardHeight
        setText(text)
        val xOffset = (metrics.widthPixels - cardWidth) / 2 - location[0]
        runCatching { showAsDropDown(anchor, xOffset, stripYOffset - gap - cardHeight) }
    }

    /** The card laid out at [widthPx] and describing [text], without a window — for tests that draw it. */
    @androidx.annotation.VisibleForTesting
    internal fun prepare(widthPx: Int, text: String, held: Boolean = false, page: Int = 0): View {
        width = widthPx
        height = card.configure(widthPx, userScale, footer = held)
        pinned = held
        if (held) onEnter = {}
        setText(text)
        card.page = page
        return card
    }

    /** The finger is in the hold zone: show that a release now keeps the card instead of entering. */
    fun setArmed(armed: Boolean) {
        card.armed = armed
    }

    /**
     * Hold the card: it now takes touches and stays until it is used, closed or touched outside. It grows by a
     * line of instructions at its lower edge — downward, into the room its strip leaves. [onEnter] commits a
     * character — null for a card raised to look at text that is already typed, where a tap enters nothing;
     * [onClosed] is told when the card is gone, however it went.
     */
    fun pin(onEnter: ((String) -> Unit)?, onClosed: () -> Unit) {
        if (!isShowing) return
        pinned = true
        this.onEnter = onEnter
        card.armed = false
        isTouchable = true
        isOutsideTouchable = true
        setOnDismissListener {
            this.onEnter = null
            onClosed()
        }
        height = card.configure(width, scale, footer = true)
        runCatching { update(width, height) }
        card.invalidate()
    }

    /** Show another character in the held card, remembering the one it replaces for the back arrow. */
    private fun open(text: String) {
        val from = shownText ?: return
        if (text == from) return
        history.addLast(from)
        setText(text)
    }

    /** Leave a page of the card first; then step back through the characters looked at. */
    private fun back() {
        if (card.page != PAGE_CARD) {
            card.page = PAGE_CARD
            card.invalidate()
        } else {
            history.removeLastOrNull()?.let { setText(it) }
        }
    }

    private fun enter() {
        val text = shownText
        val commit = onEnter ?: return
        dismiss()
        if (!text.isNullOrEmpty()) commit.invoke(text)
    }

    private fun addToKey() {
        val text = shownText ?: return
        val add = onAddToKey ?: return
        dismiss() // the layout is rewritten and the keyboard rebuilt: the card could not outlive that
        add(text)
    }

    /** Whether 白い熊 文字 is installed (the manifest names it under `<queries>`); asked once per card. */
    private val mojiInstalled: Boolean by lazy {
        runCatching { context.packageManager.getPackageInfo(MOJI_PACKAGE, 0) }.isSuccess
    }

    /**
     * Open the shown text in 白い熊 文字: one code point opens its page there, a sequence the text inspector.
     * The card closes first — the app comes up over the keyboard. A keyboard has no activity, hence the new task.
     */
    private fun openInMoji() {
        val text = shownText?.takeIf { it.isNotEmpty() } ?: return
        val intent = Intent(MOJI_ACTION_SHOW)
            .setClassName(MOJI_PACKAGE, MOJI_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (text.codePointCount(0, text.length) == 1) {
            intent.putExtra(MOJI_EXTRA_CODE_POINT, text.codePointAt(0))
        } else {
            intent.putExtra(MOJI_EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(intent) }
            .onSuccess { dismiss() }
            .onFailure { card.notice(context.getString(R.string.unicode_open_in_moji_failed)) }
    }

    private fun copy(value: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("kxkb", value)) }
            .onSuccess { card.notice(context.getString(R.string.unicode_copied, value)) }
    }

    /** The highlight moved: describe [text], or blank the card while the finger is on no character. */
    fun setText(text: String?) {
        if (text == shownText) return
        shownText = text
        card.variantPage = 0
        card.page = PAGE_CARD
        card.galleryPage = 0
        if (text.isNullOrEmpty()) {
            card.show(null)
            return
        }
        val codePoints = UnicodeInfo.codePoints(text).map { UnicodeInfo.describe(it) }
        val single = codePoints.singleOrNull()
        val variants = if (single != null && single.variantOf == null) UnicodeInfo.variantsOf(single.codePoint) else emptyList()
        card.show(Model(text, codePoints, variants, null))
        japanese.lookup(text) { entry ->
            if (shownText == text) card.show(Model(text, codePoints, variants, entry))
        }
    }

    /** A touch target of the held card: what it is, the text it stands for, and where it lies. */
    private class Hit(val kind: Int, val value: String, val l: Float, val t: Float, val r: Float, val b: Float)

    private class Model(
        val text: String,
        val codePoints: List<UnicodeInfo.CodePoint>,
        val variants: List<Int>,
        val japanese: UnicodeJa.Entry?
    )

    private inner class CardView(context: Context, private val themeManager: ThemeManager) : View(context) {
        var baselineColor: Int = DEFAULT_BASELINE_COLOR
            set(value) { field = value; invalidate() }

        /** The finger is in the hold zone: the frame is drawn thick, as on a main pill. */
        var armed = false
            set(value) { if (field != value) { field = value; invalidate() } }

        /** Which pair of the variant list is shown; the "more" line of a held card turns the page. */
        var variantPage = 0

        /** What the body shows: the card itself, the lookalikes, or the notations of the code point. */
        var page = PAGE_CARD
        var galleryPage = 0

        private var footer = false
        private var notice: String? = null
        private val clearNotice = Runnable { notice = null; invalidate() }
        private val hits = ArrayList<Hit>()

        private var model: Model? = null
        private var cardW = 0
        private var cardH = 0
        private var k = 1f // density × the fit-to-room scale × the (capped) system font scale

        private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val mono = Typeface.MONOSPACE
        private val bold = Typeface.DEFAULT_BOLD
        private val widthClasses = context.resources.getStringArray(R.array.unicode_width_classes)
        private val categories = context.resources.getStringArray(R.array.unicode_categories)
        private val directions = context.resources.getStringArray(R.array.unicode_directions)
        private val variantKinds = context.resources.getStringArray(R.array.unicode_variant_kinds)
        private val locale: Locale = context.resources.configuration.locales[0]
        private val inJapanese = locale.language == "ja"

        // Measures, in card units (multiply by k).
        private val pad = 10f
        private val titleSize = 15f
        private val bodySize = 12.5f
        private val smallSize = 10.5f
        private val rowStep = bodySize * 1.36f
        private val titleStep = titleSize * 1.22f
        private val jaSize = 14f
        private val jaStep = jaSize * 1.25f
        private val cellWidth = 86f
        private val gap = 8f
        private val footerStep = smallSize * 2f
        private val pillStep = bodySize * 2.5f

        private val gestures = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent) = true

                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    val hit = hitAt(e.x, e.y)
                    when (hit?.kind) {
                        HIT_BACK -> back()
                        HIT_CLOSE -> dismiss()
                        HIT_CODE -> copy(hit.value)
                        HIT_VARIANT -> open(hit.value)
                        HIT_MORE -> { variantPage++; invalidate() }
                        HIT_GALLERY -> { page = PAGE_LOOKALIKES; galleryPage = 0; invalidate() }
                        HIT_GALLERY_MORE -> { galleryPage++; invalidate() }
                        HIT_NOTATIONS -> { page = PAGE_NOTATIONS; invalidate() }
                        HIT_COPY -> { copy(hit.value); page = PAGE_CARD; invalidate() }
                        HIT_ADD -> addToKey()
                        HIT_MOJI -> openInMoji()
                        HIT_NONE -> Unit
                        else -> if (page == PAGE_CARD) enter()
                    }
                    return true
                }

                override fun onLongPress(e: MotionEvent) {
                    val hit = hitAt(e.x, e.y) ?: return
                    when (hit.kind) {
                        // the code point: its other notations, to choose from
                        HIT_CODE -> { page = PAGE_NOTATIONS; invalidate() }
                        HIT_TEXT, HIT_VARIANT, HIT_GALLERY, HIT_COPY -> copy(hit.value)
                        else -> return
                    }
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
            }
        )

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!pinned) return false
            gestures.onTouchEvent(event)
            return true
        }

        /** The innermost touch target under (x, y): later-registered targets lie on top. */
        private fun hitAt(x: Float, y: Float): Hit? = hits.lastOrNull { x >= it.l && x <= it.r && y >= it.t && y <= it.b }

        private fun hit(kind: Int, value: String, l: Float, t: Float, r: Float, b: Float) {
            if (value.isNotEmpty() || kind >= HIT_MORE) {
                hits.add(Hit(kind, value, l, t, r, b))
            }
        }

        /** Say [message] in the footer for a moment (a copy was made). */
        fun notice(message: String) {
            notice = message
            removeCallbacks(clearNotice)
            postDelayed(clearNotice, NOTICE_MS)
            invalidate()
        }

        /** Fix the card's size for this strip; returns its height in px. A held card has a [footer] line. */
        fun configure(widthPx: Int, scale: Float, footer: Boolean): Int {
            this.footer = footer
            val fontScale = context.resources.configuration.fontScale.coerceIn(1f, 1.3f)
            k = density * scale * fontScale
            page = PAGE_CARD
            cardW = widthPx
            // title: two lines; body: two Japanese lines + the table rows — every slot reserved. Held: a row of
            // action pills and the line of instructions beneath.
            val body = jaStep * 2 + 4f + rowStep * TABLE_ROWS
            cardH = ((pad + titleStep * 2 + 6f + gap + body + pad + (if (footer) footerStep + pillStep else 0f)) * k).toInt()
            requestLayout()
            return cardH
        }

        fun show(next: Model?) {
            model = next
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(cardW, cardH)

        override fun onDraw(canvas: Canvas) {
            val colors = themeManager.currentTheme.value.colors
            val ground = colors.keyBackgroundAction
            val ink = colors.keyTextCharacter
            val dim = ColorUtils.blendARGB(ground, ink, 0.6f)
            val faint = ColorUtils.blendARGB(ground, ink, 0.22f)
            val radius = 8f * k

            fill.color = ground
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fill)
            line.pathEffect = null
            line.color = ink
            // A held card, and one about to be held, wears the thick frame of a main pill.
            line.strokeWidth = (if (pinned || armed) 3f else 1.5f) * k
            val half = line.strokeWidth / 2
            canvas.drawRoundRect(half, half, width - half, height - half, radius, radius, line)

            hits.clear()
            val m = model ?: return
            val single = m.codePoints.singleOrNull()
            val left = pad * k
            val right = width - pad * k

            // --- title line: name left, code point right ---
            text.typeface = Typeface.create(mono, Typeface.BOLD)
            text.textSize = titleSize * 0.92f * k
            text.textScaleX = 1f
            text.color = ink
            val label = single?.label ?: context.getString(R.string.unicode_code_points, m.codePoints.size)
            val labelW = text.measureText(label)
            val titleBase = pad * k + titleSize * k
            val ruleY = (pad + titleStep * 2 + 3f) * k
            val icon = titleSize * 1.15f * k
            // held: a close cross at the far right, and a back arrow at the far left once a variant is open
            val closeW = if (pinned) icon + gap * k else 0f
            val backW = if (pinned && (history.isNotEmpty() || page != PAGE_CARD)) icon + gap * k else 0f
            canvas.drawText(label, right - closeW - labelW, titleBase, text)
            if (pinned) {
                val cy = titleBase - titleSize * 0.36f * k
                drawCross(canvas, right - icon / 2, cy, icon * 0.32f, ink)
                if (backW > 0f) drawBackArrow(canvas, left + icon / 2, cy, icon * 0.36f, ink)
            }

            text.typeface = bold
            text.textSize = titleSize * k
            val title = single?.name ?: m.codePoints.joinToString(" + ") { it.label }
            val titleLeft = left + backW
            wrap(title, text, right - closeW - titleLeft - labelW - gap * k, 2).forEachIndexed { i, s ->
                canvas.drawText(s, titleLeft, titleBase + i * titleStep * k, text)
            }
            hit(HIT_TEXT, title, titleLeft, 0f, right - closeW - labelW - gap * k, ruleY)
            hit(HIT_CODE, label, right - closeW - labelW - gap * k / 2, 0f, right - closeW, ruleY)
            if (pinned) {
                hit(HIT_CLOSE, "", right - closeW, 0f, width.toFloat(), ruleY)
                if (backW > 0f) hit(HIT_BACK, "", 0f, 0f, left + backW, ruleY)
            }
            line.strokeWidth = 2f * k
            canvas.drawLine(half, ruleY, width - half, ruleY, line)

            // --- body ---
            val top = ruleY + (3f + gap) * k
            val footTop = height - pad * k - (if (footer) footerStep * k else 0f)
            if (footer) drawFooter(canvas, left, right, footTop, dim, faint, ink)
            val lookalikes = m.japanese?.lookalikes.orEmpty()
            if (pinned && page == PAGE_LOOKALIKES && single != null) {
                drawGallery(canvas, left, top, right, footTop, m.text, lookalikes, ink, dim, faint)
                return
            }
            if (pinned && page == PAGE_NOTATIONS && single != null) {
                drawNotations(canvas, left, top, right, footTop, single.codePoint, ink, dim)
                return
            }
            val bottom = footTop - (if (footer) pillStep * k else 0f)
            if (footer) drawPills(canvas, left, right, bottom, m, single, lookalikes, ink)
            val cellW = cellWidth * k
            val variantOf = single?.variantOf
            val hasVariants = single != null && m.variants.isNotEmpty()
            val rightW = when {
                variantOf != null -> cellW
                hasVariants -> cellW * 1.15f
                else -> 0f
            }
            val midLeft = left + cellW + gap * k
            val midRight = if (rightW > 0f) right - rightW - gap * k else right

            // glyph size: one size for both cells, so the two compare
            val shown = display(m.text, single)
            val other = variantOf?.let { display(it, null) }
            val glyphSize = minOf(
                glyphSizeFor(shown, cellW, bottom - top),
                other?.let { glyphSizeFor(it, cellW, bottom - top) } ?: Float.MAX_VALUE
            )
            drawCell(
                canvas, left, top, cellW, bottom - top, shown, glyphSize, ink, ink, faint,
                listOfNotNull(single?.let { widthClasses.getOrNull(it.widthClass) }),
                invisible = single?.invisible == true
            )
            hit(HIT_TEXT, m.text, left, top, left + cellW, bottom)

            // --- middle: Japanese name, then the table ---
            var y = top + jaSize * k
            text.typeface = Typeface.DEFAULT
            text.textSize = jaSize * k
            text.color = ink
            val midW = midRight - midLeft
            val ja = m.japanese
            val jaLines: List<String> = when {
                ja?.readings != null -> listOfNotNull(
                    ja.readings.on.takeIf { it.isNotEmpty() }
                        ?.let { context.getString(R.string.unicode_kanji_on) + " " + it.joinToString("・") },
                    ja.readings.kun.takeIf { it.isNotEmpty() }
                        ?.let { context.getString(R.string.unicode_kanji_kun) + " " + it.joinToString("・") }
                ).map { TextUtils.ellipsize(it, text, midW, TextUtils.TruncateAt.END).toString() }
                // a name that nearly fits is narrowed onto one line — a second line of one bracket reads badly
                ja?.name != null && text.measureText(ja.name) <= midW / JA_NARROWEST -> listOf(ja.name)
                ja?.name != null -> wrap(ja.name, text, midW, 2)
                else -> emptyList()
            }
            jaLines.forEachIndexed { i, s -> drawFitted(canvas, s, midLeft, y + i * jaStep * k, midW) }
            val jaFull = when {
                ja?.readings != null -> (ja.readings.on + ja.readings.kun).joinToString(" ")
                else -> ja?.name.orEmpty()
            }
            hit(HIT_TEXT, jaFull, midLeft, top, midRight, top + jaStep * 2 * k)
            y = top + (jaStep * 2 + 4f) * k + bodySize * k

            text.textSize = bodySize * k
            val rows = if (single != null) rows(single, m.variants, lookalikes) else
                m.codePoints.take(TABLE_ROWS).map { it.label to it.name }
            val labelCol = rows.maxOfOrNull { text.measureText(it.first) }?.plus(8f * k) ?: 0f
            for ((name, value) in rows) {
                text.typeface = Typeface.DEFAULT
                text.textScaleX = 1f
                text.color = dim
                canvas.drawText(name, midLeft, y, text)
                text.color = ink
                if (name == UTF8) text.typeface = mono
                drawFitted(canvas, value, midLeft + labelCol, y, midW - labelCol)
                val kind = when {
                    value == "—" -> HIT_NONE
                    name == lookalikesLabel -> HIT_GALLERY
                    name == caseLabel && value.codePointCount(0, value.length) == 1 -> HIT_VARIANT
                    else -> HIT_TEXT
                }
                hit(kind, value, midLeft, y - bodySize * k, midRight, y + (rowStep - bodySize) * k)
                y += rowStep * k
            }
            text.textScaleX = 1f
            text.typeface = Typeface.DEFAULT

            // --- right: what it is a variant of, or its variants ---
            if (single == null || rightW == 0f) return
            val rx = right - rightW
            if (other != null && variantOf != null) {
                val target = variantOf.takeIf { it.codePointCount(0, it.length) == 1 }
                    ?.let { UnicodeInfo.describe(it.codePointAt(0)) }
                val tags = listOfNotNull(
                    context.getString(R.string.unicode_variant_of),
                    target?.let { it.label + " · " + widthClasses.getOrNull(it.widthClass).orEmpty() }
                )
                drawCell(canvas, rx, top, rightW, bottom - top, other, glyphSize, dim, dim, faint, tags, false)
                hit(HIT_VARIANT, variantOf, rx, top, rx + rightW, bottom)
            } else {
                drawVariants(canvas, rx, top, rightW, bottom - top, m.variants, ink, dim, faint)
            }
        }

        private val lookalikesLabel = context.getString(R.string.unicode_row_lookalikes)
        private val caseLabel = context.getString(R.string.unicode_row_case)

        private fun rows(c: UnicodeInfo.CodePoint, variants: List<Int>, lookalikes: List<Int>): List<Pair<String, String>> {
            val out = ArrayList<Pair<String, String>>(TABLE_ROWS)
            fun s(id: Int) = context.getString(id)
            out += s(R.string.unicode_row_width) to widthClasses.getOrNull(c.widthClass).orEmpty()
            when {
                c.variantOf != null -> {
                    val kind = variantKinds.getOrNull(c.variantKind).orEmpty()
                    val target = c.variantOf.takeIf { it.codePointCount(0, it.length) == 1 }
                        ?.let { " " + UnicodeInfo.label(it.codePointAt(0)) }.orEmpty()
                    out += s(R.string.unicode_row_variant_of) to "${c.variantOf}$target · $kind"
                }
                variants.isNotEmpty() -> out += s(R.string.unicode_row_variants) to variants.size.toString()
                c.composedOf != null -> out += s(R.string.unicode_row_composed_of) to
                    UnicodeInfo.codePoints(c.composedOf).joinToString(" + ") { part ->
                        val ch = String(Character.toChars(part))
                        if (UnicodeInfo.describe(part).combining) "◌$ch" else ch
                    }
                else -> out += s(R.string.unicode_row_variant_of) to "—"
            }
            val text = String(Character.toChars(c.codePoint))
            out += caseLabel to (UnicodeInfo.caseForms(text).joinToString(" ").ifEmpty { "—" })
            out += lookalikesLabel to if (lookalikes.isEmpty()) "—" else
                lookalikes.take(ROW_LOOKALIKES).joinToString(" ") { String(Character.toChars(it)) } +
                    (if (lookalikes.size > ROW_LOOKALIKES) "  +${lookalikes.size - ROW_LOOKALIKES}" else "")
            val block = japanese.block(c.blockKey)
            out += s(R.string.unicode_row_block) to
                (block?.let { if (inJapanese && it[1].isNotEmpty()) it[1] else it[0] } ?: c.block)
            out += s(R.string.unicode_row_category) to
                categories.getOrNull(c.category).orEmpty() + " (" + UnicodeInfo.categoryCode(c.category) + ")"
            out += s(R.string.unicode_row_script) to UnicodeInfo.scriptName(c.script, locale)
            out += s(R.string.unicode_row_direction) to directions.getOrNull(c.direction).orEmpty()
            out += s(R.string.unicode_row_since) to
                if (c.since.isEmpty()) "—" else context.getString(R.string.unicode_since_value, c.since)
            out += UTF8 to c.utf8
            return out
        }

        /** What a cell draws for [value]: a combining mark sits on a dotted circle. */
        private fun display(value: String, c: UnicodeInfo.CodePoint?): String =
            if (c?.combining == true) "◌$value" else value

        private fun glyphSizeFor(value: String, w: Float, h: Float): Float {
            text.typeface = Typeface.DEFAULT
            text.textScaleX = 1f
            text.textSize = 100f
            val advanceEm = (text.measureText(value) / 100f).coerceAtLeast(0.3f)
            val fm = text.fontMetrics
            val lineEm = (fm.descent - fm.ascent) / 100f
            val tagRoom = (smallSize * 1.25f * 2 + smallSize * 1.4f + 10f) * k
            return minOf((w - 14f * k) / advanceEm, (h - tagRoom) / lineEm)
        }

        /**
         * A measured cell: grid, the glyph at [size], its advance as a dashed box, the baseline across the cell,
         * [tags] at the top and the advance in em at the bottom.
         */
        private fun drawCell(
            canvas: Canvas, x: Float, y: Float, w: Float, h: Float, value: String, size: Float,
            ink: Int, frame: Int, faint: Int, tags: List<String>, invisible: Boolean
        ) {
            line.pathEffect = null
            line.color = faint
            line.strokeWidth = 1f * k
            for (i in 1..3) {
                canvas.drawLine(x + w * i / 4, y, x + w * i / 4, y + h, line)
                canvas.drawLine(x, y + h * i / 4, x + w, y + h * i / 4, line)
            }
            canvas.drawRoundRect(x, y, x + w, y + h, 4f * k, 4f * k, line)

            text.typeface = Typeface.DEFAULT
            text.textScaleX = 1f
            text.textSize = smallSize * k
            text.color = frame
            val tagStep = smallSize * 1.25f * k
            tags.forEachIndexed { i, tag ->
                val t = TextUtils.ellipsize(tag, text, w - 6f * k, TextUtils.TruncateAt.END).toString()
                canvas.drawText(t, x + (w - text.measureText(t)) / 2, y + tagStep * (i + 0.85f), text)
            }
            val tagsH = tagStep * 2 + 3f * k
            val emH = smallSize * 1.4f * k

            text.textSize = size
            val fm = text.fontMetrics
            val advance = text.measureText(value)
            val boxH = fm.descent - fm.ascent
            val boxTop = y + tagsH + ((h - tagsH - emH) - boxH) / 2
            val baseline = boxTop - fm.ascent
            val gx = x + (w - advance) / 2

            line.color = baselineColor
            line.strokeWidth = 1.5f * k
            canvas.drawLine(x + 3f * k, baseline, x + w - 3f * k, baseline, line)

            line.color = frame
            line.strokeWidth = 1.25f * k
            line.pathEffect = DashPathEffect(floatArrayOf(4f * k, 3f * k), 0f)
            canvas.drawRect(gx, boxTop, gx + advance, boxTop + boxH, line)
            line.pathEffect = null

            if (!invisible) {
                text.color = ink
                canvas.drawText(value, gx, baseline, text)
            }

            text.textSize = smallSize * k
            text.color = frame
            val em = if (invisible) context.getString(R.string.unicode_invisible) + " · " else ""
            val emText = em + context.getString(R.string.unicode_em, String.format(Locale.ROOT, "%.2f", advance / size))
            canvas.drawText(emText, x + (w - text.measureText(emText)) / 2, y + h - 4f * k, text)
        }

        /** The reverse direction: a heading, the first variants each in a small cell with code point and kind. */
        private fun drawVariants(
            canvas: Canvas, x: Float, y: Float, w: Float, h: Float, variants: List<Int>, ink: Int, dim: Int, faint: Int
        ) {
            text.typeface = Typeface.DEFAULT
            text.textScaleX = 1f
            text.textSize = smallSize * 1.05f * k
            text.color = ink
            val headStep = smallSize * 1.5f * k
            canvas.drawText(
                TextUtils.ellipsize(context.getString(R.string.unicode_its_variants), text, w, TextUtils.TruncateAt.END)
                    .toString(),
                x, y + smallSize * 1.05f * k, text
            )
            val more = variants.size > MAX_VARIANTS
            val listTop = y + headStep
            val listH = h - headStep - (if (more) headStep else 0f)
            val pages = (variants.size + MAX_VARIANTS - 1) / MAX_VARIANTS
            val first = (variantPage % pages.coerceAtLeast(1)) * MAX_VARIANTS
            val shown = variants.drop(first).take(MAX_VARIANTS)
            val slot = listH / MAX_VARIANTS
            val side = minOf(slot - 4f * k, w * 0.46f)
            shown.forEachIndexed { i, cp ->
                val cy = listTop + i * slot
                line.pathEffect = null
                line.color = faint
                line.strokeWidth = 1f * k
                canvas.drawRoundRect(x, cy, x + side, cy + side, 3f * k, 3f * k, line)
                val glyph = String(Character.toChars(cp))
                text.textSize = 100f
                val advEm = (text.measureText(glyph) / 100f).coerceAtLeast(0.3f)
                text.textSize = minOf(side * 0.62f, (side - 6f * k) / advEm)
                val fm = text.fontMetrics
                val base = cy + (side - (fm.descent - fm.ascent)) / 2 - fm.ascent
                line.color = baselineColor
                canvas.drawLine(x + 2f * k, base, x + side - 2f * k, base, line)
                text.color = dim
                canvas.drawText(glyph, x + (side - text.measureText(glyph)) / 2, base, text)

                val info = UnicodeInfo.describe(cp)
                val tx = x + side + 5f * k
                val tw = w - side - 5f * k
                text.textSize = smallSize * k
                text.typeface = mono
                drawFitted(canvas, info.label, tx, cy + side / 2 - 2f * k, tw)
                text.typeface = Typeface.DEFAULT
                drawFitted(canvas, variantKinds.getOrNull(info.variantKind).orEmpty(), tx, cy + side / 2 + smallSize * 1.15f * k, tw)
                text.textScaleX = 1f
                hit(HIT_VARIANT, glyph, x, cy, x + w, cy + slot)
            }
            if (more) {
                text.textSize = smallSize * k
                text.color = if (pinned) ink else dim
                val line = if (first == 0 && !pinned) {
                    context.getString(R.string.unicode_more_variants, variants.size - MAX_VARIANTS)
                } else {
                    context.getString(R.string.unicode_variants_page, first + 1, first + shown.size, variants.size) +
                        (if (pinned) " ›" else "")
                }
                drawFitted(canvas, line, x, y + h - 3f * k, w)
                if (pinned) hit(HIT_MORE, "", x, y + h - headStep, x + w, y + h + pad * k)
            }
        }

        /** The held card's actions, as outlined pills that hug their labels, in one row above the instructions. */
        private fun drawPills(
            canvas: Canvas, left: Float, right: Float, top: Float, m: Model, single: UnicodeInfo.CodePoint?,
            lookalikes: List<Int>, ink: Int
        ) {
            val pills = ArrayList<Pair<Int, String>>(4)
            val list = keyList
            if (onAddToKey != null && list != null && m.text !in list) {
                pills += HIT_ADD to "＋ " + context.getString(R.string.unicode_add_to_key)
            }
            if (single != null && lookalikes.isNotEmpty()) {
                pills += HIT_GALLERY to context.getString(R.string.unicode_lookalikes_pill, lookalikes.size) + " ›"
            }
            if (single != null) pills += HIT_NOTATIONS to context.getString(R.string.unicode_copy_code_as) + " ›"
            if (mojiInstalled) pills += HIT_MOJI to context.getString(R.string.unicode_open_in_moji) + " ›"
            if (pills.isEmpty()) return
            text.typeface = Typeface.DEFAULT
            text.textSize = bodySize * 0.95f * k
            text.textScaleX = 1f
            val padH = 10f * k
            val between = 6f * k
            val natural = pills.sumOf { (text.measureText(it.second) + padH * 2).toDouble() }.toFloat() +
                between * (pills.size - 1)
            if (natural > right - left) text.textScaleX = ((right - left) / natural * 0.97f).coerceAtLeast(0.6f)
            val h = pillStep * 0.72f * k
            val y = top + (pillStep * k - h) / 2
            var x = left
            line.pathEffect = null
            line.color = ink
            line.strokeWidth = 1.25f * k
            text.color = ink
            val fm = text.fontMetrics
            for ((kind, label) in pills) {
                val w = text.measureText(label) + padH * 2
                canvas.drawRoundRect(x, y, x + w, y + h, h / 2, h / 2, line)
                canvas.drawText(label, x + padH, y + h / 2 - (fm.ascent + fm.descent) / 2, text)
                hit(kind, if (kind == HIT_GALLERY) lookalikes.joinToString(" ") { String(Character.toChars(it)) } else "",
                    x, top, x + w, top + pillStep * k)
                x += w + between
            }
            text.textScaleX = 1f
        }

        /** The lookalikes of [of], eight to a page: each in a cell with its code point and its script. */
        private fun drawGallery(
            canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, of: String, all: List<Int>,
            ink: Int, dim: Int, faint: Int
        ) {
            hit(HIT_NONE, "", 0f, top, width.toFloat(), bottom)
            text.typeface = bold
            text.textScaleX = 1f
            text.textSize = bodySize * k
            text.color = ink
            val headBase = top + bodySize * k
            val pages = ((all.size + GALLERY_CELLS - 1) / GALLERY_CELLS).coerceAtLeast(1)
            val first = (galleryPage % pages) * GALLERY_CELLS
            val shown = all.drop(first).take(GALLERY_CELLS)
            var pagerW = 0f
            if (pages > 1) {
                val pager = context.getString(R.string.unicode_variants_page, first + 1, first + shown.size, all.size) + " ›"
                pagerW = text.measureText(pager) + gap * k
                canvas.drawText(pager, right - pagerW + gap * k, headBase, text)
                hit(HIT_GALLERY_MORE, "", right - pagerW, top - gap * k, width.toFloat(), top + rowStep * 1.4f * k)
            }
            drawFitted(canvas, context.getString(R.string.unicode_lookalikes_of, of), left, headBase, right - left - pagerW)
            val gridTop = top + rowStep * 1.5f * k
            val cols = GALLERY_CELLS / 2
            val cw = (right - left - gap * k * (cols - 1)) / cols
            val ch = (bottom - gridTop - gap * k) / 2
            shown.forEachIndexed { i, cp ->
                val x = left + (i % cols) * (cw + gap * k)
                val y = gridTop + (i / cols) * (ch + gap * k)
                line.pathEffect = null
                line.color = faint
                line.strokeWidth = 1f * k
                canvas.drawRoundRect(x, y, x + cw, y + ch, 4f * k, 4f * k, line)
                val glyph = String(Character.toChars(cp))
                val info = UnicodeInfo.describe(cp)
                val labelsH = smallSize * 2.5f * k
                text.typeface = Typeface.DEFAULT
                text.textSize = 100f
                val advEm = (text.measureText(glyph) / 100f).coerceAtLeast(0.3f)
                text.textSize = minOf((ch - labelsH) * 0.72f, (cw - 8f * k) / advEm)
                val fm = text.fontMetrics
                val base = y + ((ch - labelsH) - (fm.descent - fm.ascent)) / 2 - fm.ascent
                line.color = baselineColor
                canvas.drawLine(x + 3f * k, base, x + cw - 3f * k, base, line)
                text.color = ink
                canvas.drawText(glyph, x + (cw - text.measureText(glyph)) / 2, base, text)
                text.textSize = smallSize * k
                text.typeface = mono
                text.color = dim
                drawFitted(canvas, info.label, x + 4f * k, y + ch - smallSize * 1.5f * k, cw - 8f * k)
                text.typeface = Typeface.DEFAULT
                drawFitted(canvas, UnicodeInfo.scriptName(info.script, locale), x + 4f * k, y + ch - smallSize * 0.35f * k, cw - 8f * k)
                hit(HIT_VARIANT, glyph, x, y, x + cw, y + ch)
            }
        }

        /** The code point in the notations text and code use — each a full-width pill; a tap copies it. */
        private fun drawNotations(
            canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, codePoint: Int, ink: Int, dim: Int
        ) {
            hit(HIT_NONE, "", 0f, top, width.toFloat(), bottom)
            text.typeface = bold
            text.textScaleX = 1f
            text.textSize = bodySize * k
            text.color = ink
            canvas.drawText(context.getString(R.string.unicode_copy_code_as), left, top + bodySize * k, text)
            val all = UnicodeInfo.notations(codePoint)
            val gridTop = top + rowStep * 1.5f * k
            val cols = 2
            val rowsN = (all.size + cols - 1) / cols
            val cw = (right - left - gap * k) / cols
            val slot = (bottom - gridTop) / rowsN
            val h = minOf(slot - 6f * k, bodySize * 2.4f * k)
            text.typeface = mono
            text.textSize = bodySize * 1.05f * k
            val fm = text.fontMetrics
            all.forEachIndexed { i, value ->
                val x = left + (i % cols) * (cw + gap * k)
                val y = gridTop + (i / cols) * slot
                line.pathEffect = null
                line.color = ink
                line.strokeWidth = 1.25f * k
                canvas.drawRoundRect(x, y, x + cw, y + h, h / 2, h / 2, line)
                text.color = ink
                drawFitted(canvas, value, x + 12f * k, y + h / 2 - (fm.ascent + fm.descent) / 2, cw - 24f * k)
                hit(HIT_COPY, value, x, y, x + cw, y + h)
            }
            text.typeface = Typeface.DEFAULT
        }

        /** The held card's last line: what a tap and a long press do, or what was just copied. */
        private fun drawFooter(canvas: Canvas, left: Float, right: Float, top: Float, dim: Int, faint: Int, ink: Int) {
            line.pathEffect = null
            line.color = faint
            line.strokeWidth = 1f * k
            canvas.drawLine(left, top + footerStep * 0.3f * k, right, top + footerStep * 0.3f * k, line)
            text.typeface = Typeface.DEFAULT
            text.textSize = smallSize * k
            val said = notice
            text.color = if (said != null) ink else dim
            val hint = if (onEnter != null) R.string.unicode_card_hint else R.string.unicode_card_hint_inspect
            drawFitted(canvas, said ?: context.getString(hint), left, top + footerStep * 0.95f * k, right - left)
        }

        private fun drawCross(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
            line.pathEffect = null
            line.color = color
            line.strokeWidth = 2f * k
            canvas.drawLine(cx - r, cy - r, cx + r, cy + r, line)
            canvas.drawLine(cx - r, cy + r, cx + r, cy - r, line)
        }

        private fun drawBackArrow(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
            line.pathEffect = null
            line.color = color
            line.strokeWidth = 2f * k
            canvas.drawLine(cx - r, cy, cx + r, cy, line)
            canvas.drawLine(cx - r, cy, cx - r * 0.2f, cy - r * 0.8f, line)
            canvas.drawLine(cx - r, cy, cx - r * 0.2f, cy + r * 0.8f, line)
        }

        /** One line within [maxW]: narrowed to [NARROWEST] at most, then cut with an ellipsis. */
        private fun drawFitted(canvas: Canvas, value: String, x: Float, y: Float, maxW: Float) {
            text.textScaleX = 1f
            val w = text.measureText(value)
            var out = value
            if (w > maxW && maxW > 0f) {
                text.textScaleX = (maxW / w * 0.985f).coerceAtLeast(NARROWEST) // a hair under: scaled widths round up
                if (text.measureText(value) > maxW) {
                    out = TextUtils.ellipsize(value, text, maxW, TextUtils.TruncateAt.END).toString()
                }
            }
            canvas.drawText(out, x, y, text)
            text.textScaleX = 1f
        }

        /** Break [value] into [maxLines] lines of [maxW], at a space where one is near; the last line is cut. */
        private fun wrap(value: String, paint: TextPaint, maxW: Float, maxLines: Int): List<String> {
            if (maxW <= 0f) return emptyList()
            val out = ArrayList<String>(maxLines)
            var rest = value
            while (rest.isNotEmpty() && out.size < maxLines) {
                if (out.size == maxLines - 1 || paint.measureText(rest) <= maxW) {
                    out.add(TextUtils.ellipsize(rest, paint, maxW, TextUtils.TruncateAt.END).toString())
                    break
                }
                var n = paint.breakText(rest, true, maxW, null).coerceAtLeast(1)
                val space = rest.lastIndexOf(' ', n)
                if (space > 0) n = space
                out.add(rest.substring(0, n))
                rest = rest.substring(n).trimStart()
            }
            return out
        }
    }

    companion object {
        /** The settled default of the baseline through the glyph cells; settable in the kxkb UI page. */
        const val DEFAULT_BASELINE_COLOR = 0xFFDD3333.toInt()
        private const val MAX_WIDTH_DP = 440
        private const val MIN_SCALE = 0.6f
        private const val TABLE_ROWS = 10
        private const val ROW_LOOKALIKES = 6
        private const val GALLERY_CELLS = 8
        private const val PAGE_CARD = 0
        private const val PAGE_LOOKALIKES = 1
        private const val PAGE_NOTATIONS = 2
        private const val MAX_VARIANTS = 2
        private const val UTF8 = "UTF-8"
        private const val NARROWEST = 0.66f
        private const val JA_NARROWEST = 0.8f
        private const val NOTICE_MS = 1800L
        // Touch targets. Those from HIT_MORE on need no text of their own.
        private const val HIT_TEXT = 0
        private const val HIT_CODE = 1
        private const val HIT_VARIANT = 2
        private const val HIT_COPY = 3
        private const val HIT_MORE = 4
        private const val HIT_BACK = 5
        private const val HIT_CLOSE = 6
        private const val HIT_GALLERY = 7
        private const val HIT_GALLERY_MORE = 8
        private const val HIT_NOTATIONS = 9
        private const val HIT_ADD = 10
        private const val HIT_NONE = 11
        private const val HIT_MOJI = 12

        // 白い熊 文字 (shiroikuma.moji): its contract for opening a character from outside.
        private const val MOJI_PACKAGE = "shiroikuma.moji"
        private const val MOJI_ACTIVITY = "shiroikuma.moji.MainActivity"
        private const val MOJI_ACTION_SHOW = "shiroikuma.moji.action.SHOW"
        private const val MOJI_EXTRA_CODE_POINT = "codePoint"
        private const val MOJI_EXTRA_TEXT = "text"
    }
}
