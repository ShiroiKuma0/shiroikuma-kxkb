package com.urik.keyboard.chrome.share

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeDialogs
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.Pills
import com.urik.keyboard.utils.KxkbToast
import java.text.Collator
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The house's own share dialog in place of the system's sheet (白い熊, 2026-12-31; the black-yellow skill, “Share
 * dialog”): every app that takes what is shared, as an outlined pill with its own icon, in two columns where the
 * screen is wide. A pill is held and moved to its place, and the order is kept; held and let go, it shows its menu.
 * “Add…” is always the last one. The list runs to the frame and fades where more follows; Cancel and the count
 * float over it.
 */
class ShareDialog internal constructor(
    private val activity: ComponentActivity,
    private val send: Intent,
    targets: List<Target>
) : ComponentDialog(activity, R.style.Theme_Urik_Dialog) {
    internal class Target(val component: ComponentName?, val link: ShareTargets.Link?, val label: String, val icon: Drawable?) {
        val key: String get() = link?.key ?: component!!.flattenToString()
    }

    private val session = ShareSession.of(activity)
    private val edits = ShareTargets.edits(activity)
    internal var closed: () -> Unit = {}
    private val targets = targets.toMutableList()
    private val columns = if (activity.resources.configuration.screenWidthDp >= 600) 2 else 1
    private val adapter = Adapter()
    private val list = RecyclerView(activity)
    private val cancel = TextView(activity)
    private val fade = Fade(activity)
    private val bar = Bar(activity)
    private val away = object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = dismiss()
    }

    private fun dp(v: Float) = Pills.dp(activity, v)

    init {
        setContentView(build())
        window?.setBackgroundDrawable(frameDrawable())
        activity.lifecycle.addObserver(away)
        setOnDismissListener {
            activity.lifecycle.removeObserver(away)
            closed()
        }
    }

    override fun onStart() {
        super.onStart()
        fit()
    }

    private fun frameDrawable() = GradientDrawable().apply {
        cornerRadius = dp(24f).toFloat()
        setColor(ChromeColors[ChromeRole.DIALOG_GROUND])
        setStroke(dp(FRAME), ChromeColors[ChromeRole.DIALOG_FRAME])
    }

    // ---- the panel -----------------------------------------------------------------------------------------

    private fun build(): View {
        list.layoutManager = GridLayoutManager(activity, columns)
        list.adapter = adapter
        // Below the last line there is room for the button that floats over the list.
        list.setPadding(dp(13f) - dp(FRAME), dp(4f), dp(13f) - dp(FRAME), dp(46f))
        list.clipToPadding = false
        ItemTouchHelper(Drag()).attachToRecyclerView(list)
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = moved()
        })
        list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> moved() }

        cancel.setText(android.R.string.cancel)
        Pills.style(cancel)
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        cancel.minHeight = dp(36f)
        cancel.gravity = Gravity.CENTER
        // It floats over the list: the ground stands behind it.
        val ground = GradientDrawable().apply { setColor(ChromeColors[ChromeRole.DIALOG_GROUND]); cornerRadius = dp(100f).toFloat() }
        cancel.background = LayerDrawable(arrayOf(ground, cancel.background))
        cancel.setOnClickListener { dismiss() }

        val pane = Pane(activity)
        // The frame of the window is drawn behind its contents.
        pane.setPadding(dp(FRAME), 0, dp(FRAME), dp(FRAME))
        pane.addView(list, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        pane.addView(fade, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        pane.addView(bar, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { rightMargin = dp(3f); bottomMargin = dp(4f) })
        pane.addView(cancel, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.RIGHT).apply {
            rightMargin = dp(16f) - dp(FRAME)
            bottomMargin = dp(8f) - dp(FRAME)
        })

        val title = TextView(activity).apply {
            setText(R.string.share_title)
            setTextColor(ChromeColors[ChromeRole.DIALOG_TITLE])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20f), dp(14f), dp(20f), dp(8f))
            setCompoundDrawablesWithIntrinsicBounds(
                ChromeIcons.drawable(activity, ChromeIcons.Icon.EXPORT, ChromeColors[ChromeRole.SHARE], 24f), null, null, null
            )
            compoundDrawablePadding = dp(10f)
            ViewCompat.setAccessibilityHeading(this, true)
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(pane, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1f))
        }
    }

    /** As tall as the list; what lies over it takes its size from it. */
    private inner class Pane(context: Context) : FrameLayout(context) {
        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            var height = MeasureSpec.getSize(heightSpec)
            if (MeasureSpec.getMode(heightSpec) != MeasureSpec.EXACTLY) {
                measureChildWithMargins(list, widthSpec, 0, heightSpec, 0)
                height = list.measuredHeight + paddingTop + paddingBottom
            }
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }
    }

    // The window is centred on the whole screen, the status bar included: one as tall as the screen lets it be has
    // its top frame beneath that bar. So it stays clear of the higher bar at both ends, and the list scrolls inside.
    private fun fit() {
        val screen = activity.window.decorView
        val bars = ViewCompat.getRootWindowInsets(screen)?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        if (screen.height == 0) return
        val clear = max(bars?.top ?: 0, bars?.bottom ?: 0)
        val width = min(screen.width - dp(32f), dp(if (columns == 2) 620f else 420f))
        val content = (findViewById<ViewGroup>(android.R.id.content)).getChildAt(0)
        content.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screen.height - 2 * (clear + dp(8f)), View.MeasureSpec.AT_MOST)
        )
        window?.setLayout(width, content.measuredHeight)
    }

    private fun moved() {
        bar.invalidate()
        fade.invalidate()
    }

    /** Pixels of the list above what is shown of it, or below. */
    private fun lines(above: Boolean): Float {
        val first = list.getChildAt(0) ?: return 0f
        val at = list.getChildAdapterPosition(first)
        if (at < 0) return 0f
        val line = first.height + 2f * dp(3f)
        val gone = at / columns * line - (first.top - dp(3f) - list.paddingTop)
        if (above) return if (list.canScrollVertically(-1)) max(0f, gone) else 0f
        val all = (adapter.itemCount + columns - 1) / columns * line + list.paddingTop + list.paddingBottom
        return if (list.canScrollVertically(1)) max(0f, all - list.height - gone) else 0f
    }

    /** The list comes out of the ground and goes back into it, wherever more of it follows. */
    private inner class Fade(context: Context) : View(context) {
        private val paint = Paint()

        override fun onDraw(canvas: Canvas) {
            val above = lines(true)
            val below = lines(false)
            val top = dp(48f).toFloat()
            val bottom = dp(80f).toFloat()
            if (above > 0) band(canvas, 0f, top, min(1f, above / top), 0f)
            if (below > 0) band(canvas, height - bottom, height.toFloat(), 0f, min(1f, below / bottom))
        }

        private fun band(canvas: Canvas, from: Float, to: Float, first: Float, last: Float) {
            val ground = ChromeColors[ChromeRole.DIALOG_GROUND]
            paint.shader = LinearGradient(0f, from, 0f, to, ChromeColors.withAlpha(ground, first), ChromeColors.withAlpha(ground, last), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, from, width.toFloat(), to, paint)
        }
    }

    /** The scroll grip in the gap between the pills and the frame, and the floating count beside Cancel: bare digits. */
    private inner class Bar(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, resources.displayMetrics)
            textAlign = Paint.Align.RIGHT
        }
        private val box = RectF()
        private val d = resources.displayMetrics.density
        private var there = false
        private var gripHeight = 0f
        private var gripTop = 0f
        private var held = false
        private var heldAt = 0f
        private var heldPart = 0f

        private fun part(): Float {
            val above = lines(true)
            val room = above + lines(false)
            return if (room <= 0) -1f else above / room
        }

        private fun measureGrip() {
            val part = if (held) heldPart else part()
            there = part >= 0
            gripHeight = min(72 * d, height / 3f)
            gripTop = max(0f, part) * (height - gripHeight)
        }

        override fun onDraw(canvas: Canvas) {
            measureGrip()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                systemGestureExclusionRects =
                    if (there) listOf(Rect((width - 20 * d).toInt(), (gripTop - 10 * d).toInt(), width, (gripTop + gripHeight + 10 * d).toInt())) else emptyList()
            }
            if (!there) return
            val right = width.toFloat()
            val middle = right - 3 * d
            paint.color = ChromeColors.divider
            canvas.drawRect(middle - 0.625f * d, 0f, middle + 0.625f * d, height.toFloat(), paint)
            val wide = (if (held) 8 else 6) * d
            paint.color = ChromeColors[ChromeRole.FILE_GRIP]
            box.set(right - wide, gripTop, right, gripTop + gripHeight)
            canvas.drawRoundRect(box, wide / 2, wide / 2, paint)
            drawCount(canvas)
        }

        // “Add…” is not counted.
        private fun drawCount(canvas: Canvas) {
            val last = (list.layoutManager as GridLayoutManager).findLastVisibleItemPosition()
            if (last < 0) return
            val text = "${min(last + 1, targets.size)}/${targets.size}"
            val right = cancel.left - left - 12 * d
            val middle = (cancel.top - top).toFloat()
            halo(canvas, right - letters.measureText(text), right, middle)
            letters.color = ChromeColors[ChromeRole.COUNT_TEXT]
            canvas.drawText(text, right, middle - (letters.ascent() + letters.descent()) / 2, letters)
        }

        // The ground behind the digits, whole beneath them and gone 14 dp further out, in layers from the outside in.
        private fun halo(canvas: Canvas, left: Float, right: Float, middle: Float) {
            val ground = ChromeColors[ChromeRole.COUNT_GROUND]
            val half = 10 * d
            var covered = 0f
            for (i in 1..HALO) {
                val t = i / HALO.toFloat()
                val cover = t * t * (3 - 2 * t) * 0.97f
                val out = 3 * d + 11 * d * (1 - t)
                paint.color = ChromeColors.withAlpha(ground, (cover - covered) / (1 - covered))
                covered = cover
                box.set(left - out, middle - half - out, right + out, middle + half + out)
                canvas.drawRoundRect(box, half + out, half + out, paint)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    measureGrip()
                    if (!there || event.x < width - 20 * d || event.y < gripTop - 10 * d || event.y > gripTop + gripHeight + 10 * d) return false
                    heldAt = event.y - gripTop
                    heldPart = part()
                    held = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                MotionEvent.ACTION_MOVE -> {
                    heldPart = ((event.y - heldAt) / max(1f, height - gripHeight)).coerceIn(0f, 1f)
                    val above = lines(true)
                    list.scrollBy(0, (heldPart * (above + lines(false)) - above).roundToInt())
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> held = false
            }
            invalidate()
            return true
        }
    }

    // ---- the pills -----------------------------------------------------------------------------------------

    private fun pill(held: Boolean, t: Target? = null) = Pills.background(activity, SharePill.frame(edits[t?.key]), main = held)

    private class Holder(row: View, val icon: ImageView, val label: TextView) : RecyclerView.ViewHolder(row)

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = targets.size + 1 // the last one is “Add…”

        override fun getItemViewType(position: Int) = if (position < targets.size) APP else ADD

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ink = ChromeColors[ChromeRole.MENU_LABEL]
            val icon = ImageView(activity)
            val label = TextView(activity).apply {
                setTextColor(ink)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
            val row = LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12f), dp(7f), dp(14f), dp(7f))
                background = pill(false)
                layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(3f), dp(3f), dp(3f), dp(3f)) }
                addView(icon, LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(10f) })
                addView(label, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            if (viewType == ADD) {
                icon.setImageDrawable(ChromeIcons.drawable(activity, ChromeIcons.Icon.ADD_CIRCLE, ChromeColors[ChromeRole.SHARE], 28f))
                label.setText(R.string.share_add)
                row.addView(TextView(activity).apply { text = "›"; setTextColor(ink); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f) })
                row.setOnClickListener { add() }
            }
            return Holder(row, icon, label)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val t = targets.getOrNull(position) ?: return
            val edit = edits[t.key]
            holder.icon.setImageDrawable(SharePill.icon(activity, t, edit))
            holder.label.text = edit?.name ?: t.label
            holder.label.setTextColor(SharePill.text(edit))
            holder.itemView.background = pill(false, t)
            holder.itemView.setOnClickListener { sendTo(t) }
        }
    }

    private fun move(from: Int, to: Int) {
        targets.add(to, targets.removeAt(from))
        adapter.notifyItemMoved(from, to)
    }

    private fun moveAndKeep(from: Int, to: Int) {
        move(from, to)
        list.scrollToPosition(to)
        keepOrder()
    }

    private fun keepOrder() = ShareTargets.setOrder(activity, ShareTargets.merged(ShareTargets.order(activity), targets.map { it.key }))

    private inner class Drag : ItemTouchHelper.Callback() {
        private var wasMoved = false
        private var held: Target? = null

        override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
            if (viewHolder.itemViewType == ADD) return 0
            val aside = if (columns > 1) ItemTouchHelper.START or ItemTouchHelper.END else 0
            return makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN or aside, 0)
        }

        override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
            val from = viewHolder.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            if (from < 0 || to < 0 || to >= targets.size) return false
            move(from, to)
            wasMoved = true
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState != ItemTouchHelper.ACTION_STATE_DRAG || viewHolder == null) return
            wasMoved = false
            held = targets.getOrNull(viewHolder.bindingAdapterPosition)
            viewHolder.itemView.background = pill(true, held)
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            val t = held
            viewHolder.itemView.background = pill(false, t)
            if (t == null) return
            held = null
            if (!isShowing) return
            if (wasMoved) keepOrder() else menu(t)
        }
    }

    // ---- sending -------------------------------------------------------------------------------------------

    private fun sendTo(t: Target) {
        dismiss()
        val link = t.link
        if (link != null) {
            sendTo(link)
            return
        }
        // A task of its own for the other app, as the system's sheet gives it.
        val intent = Intent(send).setComponent(t.component).addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        if (intent.hasExtra(Intent.EXTRA_STREAM)) intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        start(intent)
    }

    private fun sendTo(link: ShareTargets.Link) {
        val text = send.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        if (!send.hasExtra(Intent.EXTRA_STREAM) && text.isNotEmpty()) {
            val asItIs = ShareTargets.sendingText(activity, link, text)
            if (asItIs != null) {
                start(asItIs)
                return
            }
        }
        val file = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)
            ?: runCatching {
                ShareTargets.textFile(activity, activity.getString(R.string.share_text_name), text)
            }.getOrNull()
        if (file == null) {
            KxkbToast.show(activity, R.string.share_failed)
            return
        }
        val intent = ShareTargets.sending(activity, link, file, if (send.hasExtra(Intent.EXTRA_STREAM)) activity.contentResolver.getType(file) ?: send.type ?: "*/*" else "text/plain")
        if (intent == null) {
            KxkbToast.show(activity, R.string.share_app_gone)
            return
        }
        // The transfer may outlive the window it began in, and with it the right to read.
        runCatching { activity.grantUriPermission(link.app, file, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        start(intent)
    }

    private fun start(intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            KxkbToast.show(activity, R.string.share_failed)
        } catch (_: SecurityException) {
            KxkbToast.show(activity, R.string.share_failed)
        }
    }

    // ---- the menus -----------------------------------------------------------------------------------------

    private fun again() = session.refresh()

    private class Item(val row: ChromeDialogs.Row, val act: () -> Unit)

    private fun menu(title: String, items: List<Item>) {
        ChromeDialogs.actions(activity, title, items.map { it.row }) { items[it].act() }
    }

    private fun menu(t: Target) {
        val at = targets.indexOf(t)
        val end = targets.size - 1
        fun word(id: Int) = activity.getString(id)
        menu(edits[t.key]?.name ?: t.label, buildList {
            add(Item(ChromeDialogs.Row(word(R.string.share_edit), ChromeIcons.Icon.EDIT, ChromeIcons.Does.MESSAGE, opens = true)) { session.edit(t) })
            if (at > 0) add(Item(ChromeDialogs.Row(word(R.string.share_to_top), ChromeIcons.Icon.UP)) { moveAndKeep(at, 0) })
            if (at < end) add(Item(ChromeDialogs.Row(word(R.string.share_to_bottom), ChromeIcons.Icon.DOWN)) { moveAndKeep(at, end) })
            if (ShareTargets.order(activity).isNotEmpty()) {
                add(Item(ChromeDialogs.Row(word(R.string.share_reset_order), ChromeIcons.Icon.RESET, ChromeIcons.Does.CONNECT)) {
                    ShareTargets.setOrder(activity, emptyList())
                    again()
                })
            }
            val link = t.link
            if (link != null) {
                add(Item(ChromeDialogs.Row(word(R.string.share_remove), ChromeIcons.Icon.DELETE, ChromeIcons.Does.DELETE, destructive = true)) {
                    ShareTargets.remove(activity, link)
                    again()
                })
            } else {
                add(Item(ChromeDialogs.Row(word(R.string.share_hide), ChromeIcons.Icon.EYE_OFF, ChromeIcons.Does.BLOCK)) {
                    ShareTargets.setHidden(activity, t.key, true)
                    again()
                })
            }
        })
    }

    /** The menu of “Add…”: the apps that offer places of their own, and the hidden apps. */
    private fun add() {
        val hidden = ShareTargets.hidden(activity)
        val items = ShareTargets.offering(activity).map { (app, name) ->
            Item(ChromeDialogs.Row(activity.getString(R.string.share_target_in, name), ChromeIcons.Icon.ADD_CIRCLE, ChromeIcons.Does.SHARE, opens = true)) { session.pick(app) }
        } + if (hidden.isEmpty()) emptyList() else listOf(
            Item(ChromeDialogs.Row(activity.getString(R.string.share_hidden, hidden.size), ChromeIcons.Icon.EYE, opens = true)) { showHidden(hidden) }
        )
        if (items.isEmpty()) KxkbToast.show(activity, R.string.share_nothing_to_add) else menu(activity.getString(R.string.share_add_title), items)
    }

    private fun showHidden(hidden: List<String>) {
        val pm = activity.packageManager
        menu(activity.getString(R.string.share_hidden_title), hidden.map { key ->
            // No longer installed: its address stands for the name.
            val label = runCatching { pm.getActivityInfo(ComponentName.unflattenFromString(key)!!, 0).loadLabel(pm).toString() }.getOrDefault(key)
            Item(ChromeDialogs.Row(label, ChromeIcons.Icon.EYE)) {
                ShareTargets.setHidden(activity, key, false)
                again()
            }
        })
    }

    companion object {
        private const val FRAME = 2f
        private const val HALO = 12
        private const val APP = 0
        private const val ADD = 1

        /** Offers what [send], an ACTION_SEND that is not wrapped into a chooser, carries. */
        fun show(activity: ComponentActivity, send: Intent) = ShareSession.of(activity).show(send)

        /** To be called in the onCreate of a screen that shares, after super: what was open before a fold opens again. */
        fun attach(activity: ComponentActivity) {
            ShareSession.of(activity)
        }

        internal fun targets(context: Context, send: Intent): List<Target> {
            val pm = context.packageManager
            val hidden = ShareTargets.hidden(context)
            val collator = Collator.getInstance()
            val apps = pm.queryIntentActivities(send, PackageManager.MATCH_DEFAULT_ONLY)
                .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
                .map { Target(ComponentName(it.activityInfo.packageName, it.activityInfo.name), null, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
                .filter { it.key !in hidden }
                .sortedWith { a, b -> collator.compare(a.label, b.label) }
            // Where the app of a direct target is gone the pill stays, so that it can be removed.
            val links = ShareTargets.links(context).map { Target(null, it, it.name, runCatching { pm.getApplicationIcon(it.app) }.getOrNull()) }
            // An app without a place, a new one, keeps to the alphabet behind those that have one.
            val places = ShareTargets.order(context).withIndex().associate { it.value to it.index }
            return (links + apps).sortedBy { places[it.key] ?: Int.MAX_VALUE }
        }
    }
}
