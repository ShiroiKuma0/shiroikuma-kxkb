package com.urik.keyboard.chrome.files

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.Pills
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The list of the file dialog: its entries in five looks, the thin lines between them, and the scroll grip. The
// measures are 白い熊's (“make it tight”) and the same in every sister app — the black-yellow skill, “The list, its
// tools and the places”. None is made larger without asking.

/** The icon of a file, by what its name ends in. */
internal fun fileIcon(name: String): ChromeIcons.Icon = when (SkFiles.ending(name)) {
    "pdf" -> ChromeIcons.Icon.PDF
    "ttf", "otf", "ttc" -> ChromeIcons.Icon.FONT
    else -> when (SkFoundKind.of(name, false)) {
        SkFoundKind.PICTURES -> ChromeIcons.Icon.PICTURE
        SkFoundKind.VIDEOS -> ChromeIcons.Icon.VIDEO
        SkFoundKind.AUDIO -> ChromeIcons.Icon.SOUND
        SkFoundKind.DOCUMENTS -> ChromeIcons.Icon.DOCUMENT
        SkFoundKind.ARCHIVES -> ChromeIcons.Icon.ARCHIVE
        SkFoundKind.APPS -> ChromeIcons.Icon.PACKAGE
        else -> ChromeIcons.Icon.FILE
    }
}

/** An entry as the open form takes it: what a tap does (null: nothing), whether it is marked, whether it stands in full colour. */
internal class Stand(val tap: (() -> Unit)?, val marked: Boolean, val bright: Boolean)

/** One line of the list: an entry, or the heading of what a search found in one directory. */
internal class ListItem(val entry: SkFiles.Entry?, val heading: String = "", val count: Int = 0, val directory: String = "")

@SuppressLint("NotifyDataSetChanged")
internal class FileDialogAdapter(
    private val scope: CoroutineScope,
    /** The file behind an entry of the open directory. */
    private val file: (SkFiles.Entry) -> File,
    private val stand: (SkFiles.Entry) -> Stand,
    private val onHeading: (String) -> Unit
) : RecyclerView.Adapter<FileDialogAdapter.Holder>() {
    private var items: List<ListItem> = emptyList()

    var look: SkFiles.Look = SkFiles.Look.COLUMNS
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    /** A panel of 560 dp and more: the compact look has room for the date too. */
    var wide = false
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    fun submit(new: List<ListItem>) {
        items = new
        notifyDataSetChanged()
    }

    fun marksChanged() = notifyItemRangeChanged(0, items.size, MARKS)

    fun isHeading(position: Int): Boolean = items.getOrNull(position)?.let { it.entry == null } ?: false

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = when {
        isHeading(position) -> HEADING
        look == SkFiles.Look.COMPACT -> COMPACT
        look == SkFiles.Look.TILES -> TILE
        look == SkFiles.Look.LARGE -> LARGE_TILE
        else -> ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder = when (viewType) {
        HEADING, COMPACT -> line(parent.context, viewType == HEADING)
        TILE, LARGE_TILE -> tile(parent.context, viewType == LARGE_TILE)
        else -> row(parent.context)
    }

    // The place of an entry with the entry in it: as high as the highest of its line, which the grid sees to. The
    // mark and the touch cover the entry, the thin line the whole place.
    private fun holder(
        inner: LinearLayout, margins: Rect, markDp: Float, name: TextView, icon: ImageView, about: TextView?, picture: ImageView? = null
    ): Holder {
        val place = FrameLayout(inner.context).apply { layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT) }
        place.addView(inner, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { setMargins(margins.left, margins.top, margins.right, margins.bottom) })
        return Holder(place, inner, markDp, name, icon, about, picture)
    }

    private fun row(context: Context): Holder {
        fun dp(v: Float) = Pills.dp(context, v)
        val icon = ImageView(context)
        val name = text(context, 16f, 19f, 2)
        val about = text(context, 13f, 15f, 1)
        val inner = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(40f)
            setPadding(dp(10f), dp(3f), dp(10f), dp(3f))
            addView(icon, LinearLayout.LayoutParams(dp(24f), dp(24f)))
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(name)
                    addView(about)
                },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12f) }
            )
        }
        return holder(inner, Rect(dp(4f), 0, dp(4f), 0), 3f, name, icon, about)
    }

    /** One line; also the heading of a group, which is a little higher and bold. */
    private fun line(context: Context, heading: Boolean): Holder {
        fun dp(v: Float) = Pills.dp(context, v)
        val icon = ImageView(context)
        val name = if (heading) text(context, 15f, 19f, 2) else text(context, 14f, 17f, 1)
        if (!heading) {
            name.isSingleLine = true
            name.ellipsize = TextUtils.TruncateAt.MIDDLE
        }
        val about = text(context, 12f, 16f, 1)
        val inner = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(if (heading) 32f else 19f)
            val side = dp(if (heading) 10f else 8f)
            val above = dp(if (heading) 4f else 1f)
            setPadding(side, above, side, above)
            val size = dp(if (heading) 20f else 16f)
            addView(icon, LinearLayout.LayoutParams(size, size))
            addView(name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(8f) })
            addView(about, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(10f) })
        }
        return holder(inner, Rect(dp(4f), 0, dp(4f), 0), 2f, name, icon, about)
    }

    private fun tile(context: Context, large: Boolean): Holder {
        fun dp(v: Float) = Pills.dp(context, v)
        val icon = ImageView(context)
        val picture = ImageView(context)
        val box = RatioBox(context, if (large) 4f / 3f else 5f / 4f).apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, dp(8f).toFloat())
            }
            addView(icon, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(picture, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        val name = text(context, 13f, 15f, 2).apply { gravity = Gravity.CENTER_HORIZONTAL }
        val about = if (large) text(context, 12f, 14f, 1).apply { gravity = Gravity.CENTER_HORIZONTAL } else null
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4f), dp(4f), dp(4f), dp(2f))
            addView(box, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(name, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(1f) })
            about?.let { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        }
        return holder(inner, Rect(dp(1f), dp(1f), dp(1f), dp(1f)), 3f, name, icon, about, picture)
    }

    private fun text(context: Context, sizeSp: Float, lineSp: Float, lines: Int): TextView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        includeFontPadding = false
        // Another script in the name does not make the line higher.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isFallbackLineSpacing = false
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
        TextViewCompat.setLineHeight(this, Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, lineSp, resources.displayMetrics)))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = bind(holder, position, false)

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: List<Any>) = bind(holder, position, payloads.isNotEmpty())

    private fun bind(holder: Holder, position: Int, marksOnly: Boolean) {
        val item = items[position]
        val e = item.entry
        if (e == null) {
            if (!marksOnly) bindHeading(holder, item)
            return
        }
        val s = stand(e)
        holder.inner.foreground = touch(holder.inner, holder.markDp, s.marked)
        holder.inner.isSelected = s.marked
        if (s.tap != null) {
            // Asked again at the tap: what a tap does depends on the marks of that moment.
            holder.inner.setOnClickListener { stand(e).tap?.invoke() }
        } else {
            holder.inner.setOnClickListener(null)
            holder.inner.isClickable = false
        }
        if (marksOnly) return
        val context = holder.inner.context
        val ink = ChromeColors[if (s.bright) ChromeRole.LIST_PRIMARY else ChromeRole.FILE_BACK]
        holder.name.text = e.name
        holder.name.setTextColor(ink)
        holder.icon.setImageDrawable(
            if (e.directory) ChromeIcons.drawable(context, ChromeIcons.Icon.DIRECTORY, ChromeColors[ChromeRole.FILE_DIRECTORY], 24f)
            else ChromeIcons.drawable(context, fileIcon(e.name), ink, 24f)
        )
        holder.about?.apply {
            text = about(e, holder.itemViewType)
            visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
            setTextColor(ChromeColors[ChromeRole.LIST_SECONDARY])
        }
        bindPicture(holder, e, s.bright)
    }

    private fun bindHeading(holder: Holder, item: ListItem) {
        val context = holder.inner.context
        holder.icon.setImageDrawable(ChromeIcons.drawable(context, ChromeIcons.Icon.DIRECTORY, ChromeColors[ChromeRole.FILE_DIRECTORY], 20f))
        val text = SpannableStringBuilder(item.heading)
        text.setSpan(StyleSpan(Typeface.BOLD), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val start = text.length
        text.append("  ").append(item.count.toString())
        text.setSpan(ForegroundColorSpan(ChromeColors[ChromeRole.LIST_SECONDARY]), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        holder.name.text = text
        holder.name.setTextColor(ChromeColors[ChromeRole.LIST_PRIMARY])
        holder.about?.visibility = View.GONE
        holder.inner.foreground = touch(holder.inner, holder.markDp, false)
        holder.inner.setOnClickListener { onHeading(item.directory) }
    }

    private fun about(e: SkFiles.Entry, viewType: Int): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date(e.changed))
        val size = if (e.directory) null else SkFiles.size(e.size)
        return when (viewType) {
            COMPACT -> if (wide) listOfNotNull(stamp, size).joinToString(" · ") else size.orEmpty()
            LARGE_TILE -> size ?: stamp
            else -> listOfNotNull(stamp, size).joinToString(" · ")
        }
    }

    // A picture or a video as it looks, a package by its icon, all else the icon of its kind.
    private fun bindPicture(holder: Holder, e: SkFiles.Entry, bright: Boolean) {
        val picture = holder.picture ?: return
        holder.loading?.cancel()
        // An icon is drawn with a margin inside its square; it is enlarged by just that margin.
        val scale = if (e.directory) 1.4f else 1.2f
        holder.icon.scaleX = scale
        holder.icon.scaleY = scale
        holder.icon.scaleType = ImageView.ScaleType.FIT_CENTER
        holder.icon.visibility = View.VISIBLE
        picture.setImageDrawable(null)
        picture.alpha = if (bright) 1f else 0.45f
        if (!SkFilePictures.canHave(e)) return
        val context = picture.context.applicationContext
        val at = file(e)
        holder.loading = scope.launch {
            val made = withContext(PICTURES) { SkFilePictures.picture(context, at, e) } ?: return@launch
            picture.scaleType = if (SkFoundKind.of(e.name, false) == SkFoundKind.APPS) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
            picture.setImageBitmap(made)
            holder.icon.visibility = View.INVISIBLE
        }
    }

    override fun onViewRecycled(holder: Holder) {
        holder.loading?.cancel()
    }

    // The touch feedback, and over it the frame of a marked file.
    private fun touch(view: View, markDp: Float, marked: Boolean): Drawable {
        fun shape(ground: Int) = GradientDrawable().apply {
            cornerRadius = Pills.dp(view.context, 12f).toFloat()
            setColor(ground)
        }
        val ripple = RippleDrawable(ColorStateList.valueOf(ChromeColors.ripple(ChromeColors.accent)), null, shape(Color.WHITE))
        if (!marked) return ripple
        val frame = shape(Color.TRANSPARENT).apply { setStroke(Pills.dp(view.context, markDp), ChromeColors[ChromeRole.FILE_MARK]) }
        return LayerDrawable(arrayOf(ripple, frame))
    }

    class Holder(
        place: View, val inner: LinearLayout, val markDp: Float, val name: TextView, val icon: ImageView, val about: TextView?, val picture: ImageView?
    ) : RecyclerView.ViewHolder(place) {
        var loading: Job? = null
    }

    private class RatioBox(context: Context, private val ratio: Float) : FrameLayout(context) {
        override fun onMeasure(widthSpec: Int, heightSpec: Int) =
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(Math.round(MeasureSpec.getSize(widthSpec) / ratio), MeasureSpec.EXACTLY))
    }

    companion object {
        private const val ROW = 0
        private const val COMPACT = 1
        private const val TILE = 2
        private const val LARGE_TILE = 3
        private const val HEADING = 4
        private val MARKS = Any()

        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        private val PICTURES = Dispatchers.IO.limitedParallelism(4)
    }
}

/** The thin line under each entry and between two columns; the tiles have none. */
internal class FileDialogLines : RecyclerView.ItemDecoration() {
    private val paint = Paint()

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val adapter = parent.adapter as? FileDialogAdapter ?: return
        val lines = adapter.look != SkFiles.Look.TILES && adapter.look != SkFiles.Look.LARGE
        val spans = (parent.layoutManager as GridLayoutManager).spanCount
        val thick = max(1f, parent.resources.displayMetrics.density)
        paint.color = ChromeColors[ChromeRole.FILE_ROW_LINE]
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (!lines && !adapter.isHeading(parent.getChildAdapterPosition(child))) continue
            canvas.drawRect(child.left.toFloat(), child.bottom - thick, child.right.toFloat(), child.bottom.toFloat(), paint)
            val lp = child.layoutParams as GridLayoutManager.LayoutParams
            if (lp.spanIndex + lp.spanSize < spans) {
                canvas.drawRect(child.right - thick, child.top.toFloat(), child.right.toFloat(), child.bottom.toFloat(), paint)
            }
        }
    }
}

/**
 * The scroll grip over the right edge of a list that does not fit: a grip on a thin line. Only the grip is
 * dragged; every other touch goes through to the list. While it is held it follows the finger, and the list it.
 */
@SuppressLint("ViewConstructor")
internal class FileDialogGrip(context: Context, private val list: RecyclerView) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private var there = false
    private var gripHeight = 0f
    private var gripTop = 0f
    private var down = false
    private var held = false
    private var downY = 0f
    private var heldAt = 0f
    private var heldPart = 0f

    init {
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = invalidate()
        })
        list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> invalidate() }
    }

    private fun px(v: Float): Float = v * density

    private fun measureGrip() {
        val more = list.computeVerticalScrollRange() - list.computeVerticalScrollExtent()
        there = held || (more > 0 && (list.canScrollVertically(1) || list.canScrollVertically(-1)))
        gripHeight = min(px(72f), height / 3f)
        val part = when {
            held -> heldPart
            more <= 0 -> 0f
            !list.canScrollVertically(1) -> 1f
            else -> (list.computeVerticalScrollOffset() / more.toFloat()).coerceIn(0f, 1f)
        }
        gripTop = part * (height - gripHeight)
    }

    override fun onDraw(canvas: Canvas) {
        measureGrip()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            systemGestureExclusionRects =
                if (there) listOf(Rect((width - px(20f)).toInt(), (gripTop - px(10f)).toInt(), width, (gripTop + gripHeight + px(10f)).toInt()))
                else emptyList()
        }
        if (!there) return
        val right = width - px(2f)
        val middle = right - px(3f)
        paint.color = ChromeColors.divider
        canvas.drawRect(middle - px(0.625f), 0f, middle + px(0.625f), height.toFloat(), paint)
        val wide = px(if (held) 8f else 6f)
        paint.color = ChromeColors[ChromeRole.FILE_GRIP]
        box.set(right - wide, gripTop, right, gripTop + gripHeight)
        canvas.drawRoundRect(box, wide / 2, wide / 2, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                measureGrip()
                if (!there || event.x < width - px(20f) || event.y < gripTop - px(10f) || event.y > gripTop + gripHeight + px(10f)) return false
                down = true
                downY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!down) return false
                if (!held) {
                    if (abs(event.y - downY) < px(4f)) return true
                    measureGrip()
                    // From here on, so that the grip does not jump.
                    heldAt = event.y - gripTop
                    held = true
                }
                heldPart = ((event.y - heldAt) / max(1f, height - gripHeight)).coerceIn(0f, 1f)
                scrollTo(heldPart)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                down = false
                held = false
                invalidate()
            }
        }
        return true
    }

    private fun scrollTo(part: Float) {
        val manager = list.layoutManager as GridLayoutManager
        val total = list.adapter?.itemCount ?: 0
        val more = total - max(0, manager.findLastVisibleItemPosition() - manager.findFirstVisibleItemPosition())
        if (more <= 0) return
        list.stopScroll()
        if (part >= 1f) list.scrollToPosition(total - 1) else manager.scrollToPositionWithOffset(Math.round(part * more), 0)
    }
}
