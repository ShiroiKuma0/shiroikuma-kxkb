package com.urik.keyboard.chrome

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.DragEvent
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.urik.keyboard.R
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The one look of every list that is narrowed (白い熊, 2026-12-15 — the black-yellow skill, “Filters”):
 *
 * 1. the search field, always visible, with the count “found / total”, a ✕ beside it that clears every filter
 *    (shown only while something is on) and the field's own ✕ that empties the text;
 * 2. the share bar, where the items fall into exclusive states: one segment per state, as wide as its share;
 *    a tap chooses that state, a tap on the chosen one goes back to “All”; held, a segment names itself;
 * 3. the filter row: only what is on, as tokens with a ✕ — or, when nothing is on, the pinned filters as thin
 *    chips — and at the right the fold button with the number of things that are on;
 * 4. the fold-under: in place under the row, one line per group (“State” first, “Sort by” last), two sizes,
 *    a foot with the size pill, a line of help and “Clear”. It stays open until it is folded.
 *
 * Chips are dragged: within their own group they are rearranged, carried up into the row they are pinned and
 * carried back down unpinned; group lines are reordered by their heading. Held and let go, a chip says what it
 * does. Order, pins, the open state and the size are kept per screen in the chrome preferences — with the
 * colours, so they travel in the export — and “Reset filter order” on the UI page puts them back.
 *
 * The host places [head] above its list and [panel] either right under the head or as the list's first item
 * (so that it scrolls away with the list), gives the filters with [setSpec] and the counts with [setCounts],
 * and filters its list in [Listener.onFilterChanged]. Filtering is live: there is no “Apply”.
 */
class FilterBar(
    private val context: Context,
    /** The key the screen's filter state is kept under. */
    private val screen: String,
    /**
     * For a list that brings a search field of its own (the file dialog): [head] is the share bar and the filter
     * row only, with the count at the row's left; what is on belongs to that one search and is not kept.
     */
    private val embedded: Boolean = false,
    private val listener: Listener
) {
    /** One chip: a state, a “show only” value or a sort order. [count] only where it is cheap to know. */
    data class Option(
        val key: String,
        val label: CharSequence,
        val icon: ChromeIcons.Icon,
        val color: Int,
        val count: Int? = null
    )

    /**
     * A group line of the fold-under. A [sort] group always has one chosen option ([defaultKey] when nothing
     * else is), stands last and its default is never a token; any other group has at most one chosen option,
     * and a tap on the chosen one switches it off.
     */
    data class Group(
        val key: String,
        val label: CharSequence,
        val icon: ChromeIcons.Icon,
        val color: Int,
        val options: List<Option>,
        val sort: Boolean = false,
        val defaultKey: String? = null,
        /** What a held chip of this group says; `%1$s` is the chip's label. */
        val explain: Int = R.string.filter_explain_show_only,
        /** Several options may be on at once ([Selection.many]). */
        val multi: Boolean = false,
        /** The options stand in the order given (the most used first); they are pinned, not rearranged. */
        val fixedOrder: Boolean = false
    )

    /**
     * [states]: the exclusive states (null: the screen has none — then there is no share bar and no “State”
     * group). [defaultPins]: the `group:option` keys pinned until the user pins their own.
     */
    data class Spec(
        val states: List<Option>?,
        val groups: List<Group>,
        val defaultPins: List<String> = emptyList(),
        /** What the line of the states is called, where it is not “State”. */
        val stateLabel: CharSequence? = null,
        val stateIcon: ChromeIcons.Icon = ChromeIcons.Icon.LAYERS,
        val stateColor: Int? = null,
        val stateExplain: Int = R.string.filter_explain_state
    )

    /** What is on: the search text, the chosen state (null = All) and per group its chosen option. */
    data class Selection(
        val query: String,
        val state: String?,
        val chosen: Map<String, String>,
        /** Per [Group.multi] group everything that is on in it. */
        val many: Map<String, Set<String>> = emptyMap()
    ) {
        fun on(group: String): String? = chosen[group]
    }

    fun interface Listener {
        fun onFilterChanged(selection: Selection)
    }

    private fun dp(v: Float) = Pills.dp(context, v)

    /** A settable measure in px (at least 1 px where it is a line). */
    private fun px(m: FilterMeasure) = maxOf(if (m == FilterMeasure.GLOW_WIDTH) 0 else 1, dp(m.dp(context)))

    /** The tick of a chip or heading that is ready to move — and only then (the rule's “drag tick”). */
    private fun tick(v: View) = v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)

    private val prefs get() = ChromeColors.prefs(context)

    private fun key(name: String) = "flt_${screen}_$name"

    private fun read(name: String): String? = try { prefs?.getString(key(name), null) } catch (_: Throwable) { null }

    private fun write(name: String, value: String?) {
        try {
            val e = prefs?.edit() ?: return
            if (value == null) e.remove(key(name)) else e.putString(key(name), value)
            e.apply()
        } catch (_: Throwable) {
        }
    }

    // ---- state ---------------------------------------------------------------------------------------------

    private var spec = Spec(null, emptyList())
    private var query = ""
    private var state: String? = if (embedded) null else read("state")?.takeIf { it.isNotEmpty() }
    private val many = mutableMapOf<String, LinkedHashSet<String>>()

    /** A chip or a heading is being dragged: its line must not be rebuilt under the finger. */
    private var dragging = false
    private val chosen: MutableMap<String, String> =
        (if (embedded) "" else read("on").orEmpty()).split(";").mapNotNull { p -> p.split("=").takeIf { it.size == 2 }?.let { it[0] to it[1] } }
            .toMap().toMutableMap()
    private var open = read("open") == "1"
    private var allSize = read("size") == "all"
    private var found = 0
    private var total = 0

    val selection: Selection get() = Selection(query, state, effectiveChosen(), many.mapValues { it.value.toSet() })

    private fun effectiveChosen(): Map<String, String> {
        val out = chosen.toMutableMap()
        spec.groups.filter { it.sort }.forEach { g -> if (g.key !in out) g.defaultKey?.let { out[g.key] = it } }
        return out
    }

    private fun persistSelection() {
        if (embedded) return
        write("state", state ?: "")
        write("on", chosen.entries.joinToString(";") { "${it.key}=${it.value}" })
    }

    private fun changed() {
        persistSelection()
        refresh()
        listener.onFilterChanged(selection)
    }

    // ---- the views -----------------------------------------------------------------------------------------

    private val field = EditText(context)
    private val clearText = TextView(context)
    private val clearAll = TextView(context)
    private val count = TextView(context)
    private val shareBar = ShareBar()
    private val rowItems = LinearLayout(context)
    private val rowScroll = HorizontalScrollView(context)
    private val foldButton = FoldButton()
    private val groupsBox = LinearLayout(context)
    private val sizePill = TextView(context)

    /** Search field, share bar and filter row: the host puts it above the list. */
    val head: View
    /** The fold-under: the host puts it under [head] or as the list's first item. GONE while folded. */
    val panel: View

    init {
        head = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (embedded) setPadding(dp(14f), dp(2f), dp(14f), 0) else setPadding(dp(10f), dp(6f), dp(10f), dp(2f))
            val field = searchField()
            if (!embedded) addView(field)
            addView(shareBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(FilterMeasure.BAR_HEIGHT)).apply { topMargin = dp(6f) })
            addView(filterRow())
        }
        panel = buildPanel()
        panel.visibility = if (open) View.VISIBLE else View.GONE
    }

    /** The filters, with fresh counts. Keeps what is on where it still exists. */
    fun setSpec(newSpec: Spec) {
        spec = newSpec
        if (state != null && newSpec.states?.none { it.key == state } != false) state = null
        chosen.keys.toList().forEach { g ->
            val group = newSpec.groups.firstOrNull { it.key == g }
            if (group == null || group.options.none { it.key == chosen[g] }) chosen.remove(g)
        }
        if (dragging) refreshCount() else refresh()
    }

    fun setCounts(found: Int, total: Int) {
        this.found = found
        this.total = total
        refreshCount()
    }

    /** Choose a state from code (a sideways swipe over the list); null = All. */
    fun chooseState(key: String?) {
        if (key == state) return
        state = key
        changed()
    }

    /** Move the chosen state by [delta] along All, state 1, state 2, … (clamped). */
    fun stepState(delta: Int) {
        val keys = listOf<String?>(null) + spec.states.orEmpty().map { it.key }
        val i = keys.indexOf(state).coerceAtLeast(0)
        chooseState(keys[(i + delta).coerceIn(0, keys.size - 1)])
    }

    private fun clearEverything() {
        state = null
        chosen.clear()
        many.clear()
        if (query.isNotEmpty()) field.setText("") else changed()
    }

    // ---- 1. the search field -------------------------------------------------------------------------------

    private fun searchField(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14f), dp(2f), dp(12f), dp(2f))
        background = GradientDrawable().apply {
            cornerRadius = dp(24f).toFloat()
            setColor(Color.TRANSPARENT)
            setStroke(px(FilterMeasure.OFF_FRAME), ChromeColors[ChromeRole.FILTER_FIELD])
        }
        addView(View(context).apply { background = MagnifierDrawable(ChromeColors[ChromeRole.FILTER_FIELD], dp(18f)) }, LinearLayout.LayoutParams(dp(18f), dp(18f)))
        field.apply {
            hint = context.getString(R.string.filter_search_hint)
            setHintTextColor(ChromeColors[ChromeRole.FIELD_HINT])
            setTextColor(ChromeColors[ChromeRole.FIELD_TEXT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dp(10f), dp(8f), dp(6f), dp(8f))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString().orEmpty()
                    clearText.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
                    changed()
                }
            })
        }
        addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        clearText.apply {
            text = "×"
            setTextColor(ChromeColors[ChromeRole.FIELD_HINT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setPadding(dp(6f), 0, dp(6f), 0)
            visibility = View.GONE
            contentDescription = context.getString(R.string.filter_clear_text)
            setOnClickListener { field.setText("") }
        }
        addView(clearText)
        clearAll.apply {
            text = "✕"
            setTextColor(ChromeColors[ChromeRole.FILTER_COUNT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(8f), dp(4f), dp(6f), dp(4f))
            contentDescription = context.getString(R.string.filter_clear_all)
            setOnClickListener { clearEverything() }
        }
        addView(clearAll)
        count.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(4f), 0, dp(2f), 0)
        }
        addView(count)
    }

    private fun refreshCount() {
        val dim = ChromeColors[ChromeRole.FILTER_HELP]
        val sb = SpannableStringBuilder()
        sb.append(found.toString(), StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(ChromeColors[ChromeRole.FILTER_COUNT]), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val start = sb.length
        sb.append(" / $total")
        sb.setSpan(ForegroundColorSpan(dim), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        count.text = sb
    }

    // ---- 3. the filter row ---------------------------------------------------------------------------------

    private fun filterRow(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6f), 0, dp(4f))
        rowItems.orientation = LinearLayout.HORIZONTAL
        rowItems.gravity = Gravity.CENTER_VERTICAL
        rowScroll.isHorizontalScrollBarEnabled = false
        if (embedded) {
            (count.parent as ViewGroup).removeView(count)
            addView(count, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) })
        }
        rowScroll.addView(rowItems)
        // Carried up into the row, a chip of the fold-under is pinned; pinned chips are rearranged here.
        rowScroll.setOnDragListener { _, e -> onRowDrag(e) }
        addView(rowScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (embedded) {
            (clearAll.parent as ViewGroup).removeView(clearAll)
            addView(clearAll)
        }
        foldButton.setOnClickListener { setOpen(!open) }
        foldButton.contentDescription = context.getString(R.string.filter_fold)
        addView(foldButton, LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginStart = dp(6f) })
    }

    private fun setOpen(value: Boolean) {
        open = value
        write("open", if (open) "1" else "0")
        panel.visibility = if (open) View.VISIBLE else View.GONE
        if (open) scrollLinesToChosen()
        showBar()
        foldButton.invalidate()
    }

    /** The tokens: the chosen state first, then what is switched on, then a sort order that is not the default. */
    private fun tokens(): List<Pair<String, Option>> {
        val out = mutableListOf<Pair<String, Option>>()
        state?.let { s -> spec.states?.firstOrNull { it.key == s }?.let { out += "state:$s" to it } }
        orderedGroups().filter { !it.sort }.forEach { g ->
            chosen[g.key]?.let { o -> g.options.firstOrNull { it.key == o }?.let { out += "${g.key}:$o" to it } }
            many[g.key]?.forEach { o -> g.options.firstOrNull { it.key == o }?.let { out += "${g.key}:$o" to it } }
        }
        spec.groups.filter { it.sort }.forEach { g ->
            chosen[g.key]?.takeIf { it != g.defaultKey }?.let { o ->
                g.options.firstOrNull { it.key == o }?.let { out += "${g.key}:$o" to it }
            }
        }
        return out
    }

    /** Every pin, also of a chip that is not among the filters at present (a tag nothing found carries). */
    private fun allPins(): List<String> = read("pins")?.split(",")?.filter { it.isNotEmpty() } ?: spec.defaultPins

    private fun pins(): List<String> = allPins().filter { optionOf(it) != null }

    private fun setPins(list: List<String>) = write("pins", list.joinToString(","))

    private fun optionOf(id: String): Option? {
        val (g, o) = id.split(":", limit = 2).takeIf { it.size == 2 } ?: return null
        return if (g == "state") spec.states?.firstOrNull { it.key == o } else spec.groups.firstOrNull { it.key == g }?.options?.firstOrNull { it.key == o }
    }

    private fun isOn(id: String): Boolean {
        val (g, o) = id.split(":", limit = 2)
        return if (g == "state") state == o else effectiveChosen()[g] == o || many[g]?.contains(o) == true
    }

    /** A tap on a chip: choose it, or — chosen already — switch it off. */
    private fun toggle(id: String) {
        val (g, o) = id.split(":", limit = 2)
        if (g == "state") {
            state = if (o == "all" || state == o) null else o
        } else {
            val group = spec.groups.firstOrNull { it.key == g } ?: return
            if (group.multi) {
                val on = many.getOrPut(g) { LinkedHashSet() }
                if (!on.remove(o)) on += o
            } else if (group.sort) {
                if (o == group.defaultKey) chosen.remove(g) else chosen[g] = o
            } else if (chosen[g] == o) {
                chosen.remove(g)
            } else {
                chosen[g] = o
            }
        }
        changed()
    }

    private fun switchOff(id: String) {
        val (g, o) = id.split(":", limit = 2)
        if (g == "state") state = null else if (many[g]?.remove(o) != true) chosen.remove(g)
        changed()
    }

    private fun refreshRow() {
        rowItems.removeAllViews()
        val tokens = tokens()
        if (tokens.isNotEmpty()) {
            tokens.forEach { (id, opt) ->
                rowItems.addView(chipView(id, opt, on = true, closable = true, inRow = true), rowLp())
            }
        } else {
            rowItems.addView(TextView(context).apply {
                text = context.getString(R.string.filter_nothing_on)
                setTextColor(ChromeColors[ChromeRole.FILTER_HELP])
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(4f), 0, dp(8f), 0)
            })
            pins().forEach { id -> optionOf(id)?.let { rowItems.addView(chipView(id, it, on = false, closable = false, inRow = true), rowLp()) } }
        }
        clearAll.visibility = if (tokens.isNotEmpty() || query.isNotEmpty()) View.VISIBLE else View.GONE
        foldButton.badge = tokens.size
        foldButton.invalidate()
    }

    private fun rowLp() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) }

    // ---- 4. the fold-under ---------------------------------------------------------------------------------

    private fun buildPanel(): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(8f), dp(10f), dp(6f))
            background = GradientDrawable().apply {
                cornerRadius = dp(FilterMeasure.PANEL_RADIUS.dp(context)).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(px(FilterMeasure.PANEL_FRAME), ChromeColors[ChromeRole.FILTER_PANEL])
            }
        }
        groupsBox.orientation = LinearLayout.VERTICAL
        groupsBox.setOnDragListener { _, e -> onGroupsDrag(e) }
        box.addView(groupsBox)
        box.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6f), 0, 0)
            sizePill.apply {
                setTextColor(ChromeColors.buttonText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
                background = Pills.background(context, ChromeColors.buttonFrame, main = false)
                setOnClickListener {
                    allSize = !allSize
                    write("size", if (allSize) "all" else "less")
                    refreshGroups()
                }
            }
            addView(sizePill)
            addView(TextView(context).apply {
                text = context.getString(R.string.filter_help)
                setTextColor(ChromeColors[ChromeRole.FILTER_HELP])
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(10f), 0, dp(10f), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(context).apply {
                text = context.getString(R.string.filter_clear)
                setTextColor(ChromeColors.buttonText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
                background = Pills.background(context, ChromeColors.buttonFrame, main = false)
                setOnClickListener { clearEverything() }
            })
        })
        // Carried back down into the fold-under, a pinned chip is unpinned.
        box.setOnDragListener { _, e -> onPanelDrag(e) }
        return FrameLayout(context).apply {
            setPadding(dp(10f), dp(2f), dp(10f), dp(8f))
            addView(box)
        }
    }

    /** The groups in their stored order; “State” is not one of them, “Sort by” is always last. */
    private fun orderedGroups(): List<Group> {
        val built = spec.groups.filter { !it.sort }.map { it.key }
        val order = ChromePageState.merge(read("gorder")?.split(",").orEmpty(), built)
        return order.mapNotNull { k -> spec.groups.firstOrNull { it.key == k } } + spec.groups.filter { it.sort }
    }

    private fun orderedOptions(groupKey: String, options: List<Option>): List<Option> {
        val built = options.map { it.key }
        // “All” stays first: it is not in the stored order of the state line.
        val order = ChromePageState.merge(read("order_$groupKey")?.split(",").orEmpty(), built)
        return order.mapNotNull { k -> options.firstOrNull { it.key == k } }
    }

    private val lineScrolls = mutableListOf<Pair<HorizontalScrollView, View?>>()

    private fun refreshGroups() {
        groupsBox.removeAllViews()
        lineScrolls.clear()
        sizePill.text = context.getString(if (allSize) R.string.filter_size_less else R.string.filter_size_all)
        spec.states?.let { states ->
            val stateColor = spec.stateColor ?: ChromeColors[ChromeRole.SEC_BASE]
            val all = Option("all", context.getString(R.string.filter_all), ChromeIcons.Icon.LIST, stateColor, states.sumOf { it.count ?: 0 }.takeIf { states.all { s -> s.count != null } })
            groupsBox.addView(line("state", spec.stateLabel ?: context.getString(R.string.filter_group_state), spec.stateIcon, stateColor, listOf(all) + orderedOptions("state", states), draggableHeading = false))
        }
        orderedGroups().forEach { g ->
            groupsBox.addView(line(g.key, g.label, g.icon, g.color, if (g.fixedOrder) g.options else orderedOptions(g.key, g.options), draggableHeading = !g.sort))
        }
        if (open) scrollLinesToChosen()
    }

    private fun line(groupKey: String, label: CharSequence, icon: ChromeIcons.Icon, color: Int, options: List<Option>, draggableHeading: Boolean): View {
        val heading = TextView(context).apply {
            text = label
            setTextColor(color)
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setCompoundDrawablesRelativeWithIntrinsicBounds(ChromeIcons.drawable(context, icon, color, 15f), null, null, null)
            compoundDrawablePadding = dp(5f)
            minWidth = dp(96f)
            setPadding(0, dp(6f), dp(8f), dp(6f))
            tag = groupKey
            if (draggableHeading) {
                setOnLongClickListener { v ->
                    tick(v)
                    dragging = v.startDragAndDrop(ClipData.newPlainText("kxkb_filter_group", groupKey), View.DragShadowBuilder(v), GroupDrag(groupKey), 0)
                    true
                }
            }
        }
        val chips: ViewGroup = if (allSize) SectionIndex.Flow(context, dp(6f)) else LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        var chosenView: View? = null
        options.forEach { opt ->
            val id = "$groupKey:${opt.key}"
            val on = if (groupKey == "state" && opt.key == "all") state == null else isOn(id)
            val v = chipView(id, opt, on = on, closable = false, inRow = false)
            if (on) chosenView = v
            chips.addView(v, if (allSize) ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT) else rowLp())
        }
        chips.tag = groupKey
        chips.setOnDragListener { _, e -> onLineDrag(chips, e) }
        return LinearLayout(context).apply {
            orientation = if (allSize) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (allSize) Gravity.START else Gravity.CENTER_VERTICAL
            setPadding(0, dp(2f), 0, dp(2f))
            tag = groupKey
            addView(heading)
            if (allSize) {
                addView(chips, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            } else {
                val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(chips) }
                lineScrolls += scroll to chosenView
                addView(scroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        }
    }

    /** On opening, each line scrolls to its chosen chip. */
    private fun scrollLinesToChosen() {
        lineScrolls.forEach { (scroll, chosenView) -> chosenView?.let { v -> scroll.post { scroll.smoothScrollTo(maxOf(0, v.left - dp(24f)), 0) } } }
    }

    /** In little room the share bar steps aside while the filters are folded. */
    var littleRoom = false
        set(value) {
            if (field != value) {
                field = value
                showBar()
            }
        }

    private fun showBar() {
        shareBar.visibility = if (spec.states.isNullOrEmpty() || (littleRoom && !open)) View.GONE else View.VISIBLE
    }

    private fun refresh() {
        refreshRow()
        refreshGroups()
        showBar()
        shareBar.invalidate()
        refreshCount()
    }

    // ---- chips ---------------------------------------------------------------------------------------------

    private class ChipDrag(val id: String, val fromRow: Boolean, val view: View) {
        var startX = Float.NaN
        var startY = Float.NaN
        var moved = false
    }

    private class GroupDrag(val key: String)

    private fun chipView(id: String, opt: Option, on: Boolean, closable: Boolean, inRow: Boolean): TextView = TextView(context).apply {
        val label = SpannableStringBuilder(opt.label)
        opt.count?.let { c ->
            label.append("  │ ")
            val s = label.length
            label.append(c.toString())
            label.setSpan(StyleSpan(Typeface.BOLD), s, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (closable) label.append("  ✕")
        text = label
        setTextColor(if (on) opt.color else ChromeColors[ChromeRole.CHIP_TEXT])
        if (on) setTypeface(typeface, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        isSingleLine = true
        gravity = Gravity.CENTER
        setPadding(dp(10f), dp(5f), dp(12f), dp(5f))
        setCompoundDrawablesRelativeWithIntrinsicBounds(ChromeIcons.drawable(context, opt.icon, opt.color, 14f), null, null, null)
        compoundDrawablePadding = dp(5f)
        background = chipBackground(opt.color, on)
        tag = id
        setOnClickListener { if (closable) switchOff(id) else toggle(id) }
        setOnLongClickListener { v ->
            v.alpha = 0.4f
            tick(v)
            dragging = v.startDragAndDrop(ClipData.newPlainText("kxkb_filter_chip", id), View.DragShadowBuilder(v), ChipDrag(id, inRow, v), 0)
            true
        }
    }

    /** On = a 3 dp frame in the filter's colour and a soft glow (never a fill); off = a thin frame. */
    private fun chipBackground(color: Int, on: Boolean): Drawable = frame(context, color, on)

    private fun track(drag: ChipDrag, x: Float, y: Float, view: View) {
        // Positions in the screen, so that the row and the panel compare.
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val sx = loc[0] + x
        val sy = loc[1] + y
        if (drag.startX.isNaN()) {
            drag.startX = sx
            drag.startY = sy
        } else if (hypot(sx - drag.startX, sy - drag.startY) > dp(16f)) {
            drag.moved = true
        }
    }

    private fun onLineDrag(chips: ViewGroup, e: DragEvent): Boolean {
        val drag = e.localState as? ChipDrag ?: return false
        when (e.action) {
            DragEvent.ACTION_DRAG_LOCATION -> {
                track(drag, e.x, e.y, chips)
                // Inside the fold-under a chip moves only within its own group.
                if (!drag.fromRow && drag.view.parent === chips && spec.groups.none { it.key == chips.tag && it.fixedOrder }) {
                    val to = nearest(chips, e.x, e.y)
                    val from = chips.indexOfChild(drag.view)
                    val first = if (chips.tag == "state") 1 else 0 // “All” stays first.
                    if (to >= first && to != from) {
                        runCatching { chips.removeView(drag.view); chips.addView(drag.view, minOf(to, chips.childCount)) }
                    }
                }
            }
            DragEvent.ACTION_DROP -> if (drag.fromRow) unpin(drag.id)
            DragEvent.ACTION_DRAG_ENDED -> endChipDrag(drag)
        }
        return true
    }

    private fun endChipDrag(drag: ChipDrag) {
        if (drag.view.alpha == 1f) return // already ended (every listener gets ENDED)
        drag.view.alpha = 1f
        dragging = false
        // What was counted meanwhile was held back.
        if (embedded) head.post { refresh() }
        if (!drag.moved) {
            explain(drag.id)
            return
        }
        // Whichever listener hears the end first: the chip's own line is where it now stands.
        val chips = drag.view.parent as? ViewGroup
        if (!drag.fromRow && chips != null && chips !== rowItems && chips.tag is String) {
            val g = chips.tag as String
            if (spec.groups.any { it.key == g && it.fixedOrder }) return
            val keys = (0 until chips.childCount).map { (chips.getChildAt(it).tag as String).substringAfter(":") }.filter { it != "all" }
            write("order_$g", keys.joinToString(","))
        }
    }

    private fun onRowDrag(e: DragEvent): Boolean {
        val drag = e.localState as? ChipDrag ?: return false
        when (e.action) {
            DragEvent.ACTION_DRAG_LOCATION -> {
                track(drag, e.x, e.y, rowScroll)
                if (drag.fromRow && drag.view.parent === rowItems) {
                    val to = nearest(rowItems, e.x + rowScroll.scrollX, e.y)
                    val from = rowItems.indexOfChild(drag.view)
                    if (to >= 1 && to != from) runCatching { rowItems.removeView(drag.view); rowItems.addView(drag.view, minOf(to, rowItems.childCount)) }
                }
            }
            DragEvent.ACTION_DROP -> {
                if (!drag.fromRow) pin(drag.id)
                else if (tokens().isEmpty()) {
                    val shown = (0 until rowItems.childCount).mapNotNull { rowItems.getChildAt(it).tag as? String }
                    setPins(shown + allPins().filter { it !in shown })
                }
            }
            DragEvent.ACTION_DRAG_ENDED -> endChipDrag(drag)
        }
        return true
    }

    private fun onPanelDrag(e: DragEvent): Boolean {
        val drag = e.localState as? ChipDrag ?: return e.localState is GroupDrag
        when (e.action) {
            DragEvent.ACTION_DRAG_LOCATION -> track(drag, e.x, e.y, panel)
            DragEvent.ACTION_DROP -> if (drag.fromRow) unpin(drag.id)
            DragEvent.ACTION_DRAG_ENDED -> endChipDrag(drag)
        }
        return true
    }

    private fun onGroupsDrag(e: DragEvent): Boolean {
        val drag = e.localState as? GroupDrag ?: return onPanelDrag(e)
        when (e.action) {
            DragEvent.ACTION_DRAG_LOCATION -> {
                val dragged = (0 until groupsBox.childCount).map { groupsBox.getChildAt(it) }.firstOrNull { it.tag == drag.key } ?: return true
                val movable = (0 until groupsBox.childCount).filter { i ->
                    val k = groupsBox.getChildAt(i).tag
                    k != "state" && spec.groups.firstOrNull { it.key == k }?.sort != true
                }
                val to = (0 until groupsBox.childCount).minByOrNull { i ->
                    val c = groupsBox.getChildAt(i)
                    abs(e.y - (c.top + c.bottom) / 2f)
                } ?: return true
                val from = groupsBox.indexOfChild(dragged)
                if (to in movable && to != from) runCatching { groupsBox.removeView(dragged); groupsBox.addView(dragged, to) }
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                dragging = false
                if (embedded) head.post { refresh() }
                val keys = (0 until groupsBox.childCount).map { groupsBox.getChildAt(it).tag as String }
                    .filter { k -> k != "state" && spec.groups.firstOrNull { it.key == k }?.sort != true }
                write("gorder", keys.joinToString(","))
            }
        }
        return true
    }

    private fun pin(id: String) {
        val list = allPins().toMutableList()
        if (id !in list && !id.endsWith(":all")) list += id
        setPins(list)
        refreshRow()
    }

    private fun unpin(id: String) {
        setPins(allPins() - id)
        refreshRow()
    }

    private fun nearest(group: ViewGroup, x: Float, y: Float): Int {
        var best = -1
        var bestDist = Double.MAX_VALUE
        for (i in 0 until group.childCount) {
            val ch = group.getChildAt(i)
            if (x >= ch.left && x <= ch.right && y >= ch.top && y <= ch.bottom) return i
            val d = hypot(x - (ch.left + ch.right) / 2.0, y - (ch.top + ch.bottom) / 2.0)
            if (d < bestDist) { bestDist = d; best = i }
        }
        return best
    }

    /** Held and let go, a chip says what it does — with a way to the UI page, where its colours are set. */
    private fun explain(id: String) {
        val opt = optionOf(id) ?: if (id.endsWith(":all")) Option("all", context.getString(R.string.filter_all), ChromeIcons.Icon.LIST, 0) else return
        val g = id.substringBefore(":")
        val res = when {
            g == "state" && opt.key == "all" -> R.string.filter_explain_all
            g == "state" -> spec.stateExplain
            else -> spec.groups.firstOrNull { it.key == g }?.explain ?: R.string.filter_explain_show_only
        }
        val message = context.getString(res, opt.label) + "\n\n" + context.getString(R.string.filter_explain_drag)
        AlertDialog.Builder(context, R.style.Theme_Urik_Dialog)
            .setTitle(opt.label)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton(R.string.filter_ui_page) { _, _ ->
                runCatching {
                    context.startActivity(
                        com.urik.keyboard.settings.SettingsActivity.createIntent(context, com.urik.keyboard.settings.SettingsActivity.PAGE_KEYBOARD_UI)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            .show()
            .also { d -> d.getButton(AlertDialog.BUTTON_POSITIVE)?.let { Pills.styleDialogButton(it, main = true) }; d.getButton(AlertDialog.BUTTON_NEUTRAL)?.let { Pills.styleDialogButton(it, main = false) } }
    }

    // ---- 2. the share bar ----------------------------------------------------------------------------------

    /**
     * One rounded segment per state, as wide as its share (with a smallest width, so a state of four items can
     * still be hit), in its state's colour. The chosen one is thicker and glows, the others dim to 38 %; with
     * “All” every segment is bright. Hidden on a screen without states.
     */
    private inner class ShareBar : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(maxOf(1, px(FilterMeasure.GLOW_WIDTH)).toFloat(), BlurMaskFilter.Blur.NORMAL)
        }
        private val rects = mutableListOf<Pair<RectF, Option>>()
        private var bubble: PopupWindow? = null

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null) // the glow's blur
        }

        private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                hit(e.x)?.let { opt -> chooseState(if (state == opt.key) null else opt.key) }
                return true
            }
            override fun onLongPress(e: MotionEvent) {
                hit(e.x)?.let { showBubble(it, e.x) }
            }
        })

        private fun hit(x: Float): Option? = rects.firstOrNull { x >= it.first.left - dp(3f) && x <= it.first.right + dp(3f) }?.second

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                postDelayed({ bubble?.dismiss(); bubble = null }, 1200)
            }
            return detector.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            rects.clear()
            val states = spec.states
            if (states.isNullOrEmpty()) return
            val counts = states.map { maxOf(0, it.count ?: 0) }
            val sum = counts.sum().takeIf { it > 0 } ?: states.size
            val gap = dp(4f).toFloat()
            val minW = dp(14f).toFloat()
            val avail = width - gap * (states.size - 1)
            val raw = states.indices.map { i -> if (counts.sum() > 0) avail * counts[i] / sum else avail / states.size }
            // The smallest width is taken from the wide segments, so the bar still ends at its edge.
            val small = raw.count { it < minW }
            val spare = raw.filter { it >= minW }.sum()
            val need = small * minW + spare
            val widths = raw.map { w -> if (w < minW) minW else w * (avail - small * minW) / maxOf(1f, need - small * minW) }
            var x = 0f
            val mid = height / 2f
            states.forEachIndexed { i, opt ->
                val w = widths[i]
                val chosen = state == opt.key
                val dimmed = state != null && !chosen
                val thick = if (chosen) height * 0.8f else height * 0.45f
                val r = RectF(x, mid - thick / 2, x + w, mid + thick / 2)
                if (chosen && px(FilterMeasure.GLOW_WIDTH) > 0) {
                    glowPaint.color = ChromeColors.withAlpha(opt.color, (FilterMeasure.GLOW_STRENGTH.fraction(context) * 2f).coerceAtMost(1f))
                    canvas.drawRoundRect(RectF(r.left - 2, r.top - 2, r.right + 2, r.bottom + 2), thick, thick, glowPaint)
                }
                paint.color = if (dimmed) ChromeColors.withAlpha(opt.color, FilterMeasure.BAR_DIM.fraction(context)) else opt.color
                canvas.drawRoundRect(r, thick / 2, thick / 2, paint)
                rects += RectF(x, 0f, x + w, height.toFloat()) to opt
                x += w + gap
            }
        }

        private fun showBubble(opt: Option, x: Float) {
            bubble?.dismiss()
            val tv = TextView(context).apply {
                text = buildString { append(opt.label); opt.count?.let { append("  ").append(it) } }
                setTextColor(opt.color)
                setTypeface(typeface, Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setCompoundDrawablesRelativeWithIntrinsicBounds(ChromeIcons.drawable(context, opt.icon, opt.color, 14f), null, null, null)
                compoundDrawablePadding = dp(5f)
                setPadding(dp(10f), dp(4f), dp(12f), dp(4f))
                background = chipBackground(opt.color, true)
            }
            tv.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
            bubble = PopupWindow(tv, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { isTouchable = false }
            runCatching { bubble?.showAsDropDown(this, (x - tv.measuredWidth / 2).toInt(), dp(4f)) }
        }
    }

    // ---- the fold button -----------------------------------------------------------------------------------

    /** Round, with a chevron (down folded, up unfolded; a 3 dp frame while unfolded) and the badge. */
    private inner class FoldButton : View(context) {
        var badge = 0
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            isClickable = true
            isFocusable = true
        }

        override fun onDraw(canvas: Canvas) {
            val accent = ChromeColors[ChromeRole.ACCENT]
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f - dp(4f)
            paint.style = Paint.Style.STROKE
            paint.color = accent
            paint.strokeWidth = (if (open) px(FilterMeasure.ON_FRAME) else px(FilterMeasure.OFF_FRAME)).toFloat()
            canvas.drawCircle(cx, cy, r, paint)
            paint.strokeWidth = dp(2.5f).toFloat()
            paint.strokeCap = Paint.Cap.ROUND
            val s = r * 0.4f
            if (open) {
                canvas.drawLine(cx - s, cy + s / 2, cx, cy - s / 2, paint)
                canvas.drawLine(cx, cy - s / 2, cx + s, cy + s / 2, paint)
            } else {
                canvas.drawLine(cx - s, cy - s / 2, cx, cy + s / 2, paint)
                canvas.drawLine(cx, cy + s / 2, cx + s, cy - s / 2, paint)
            }
            if (badge > 0) {
                val br = dp(FilterMeasure.BADGE_SIZE.dp(context)) / 2f
                paint.style = Paint.Style.FILL
                paint.color = ChromeColors[ChromeRole.FILTER_BADGE]
                canvas.drawCircle(width - br, br, br, paint)
                paint.color = ChromeColors[ChromeRole.FILTER_BADGE_TEXT]
                paint.textSize = br * 1.35f
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.DEFAULT_BOLD
                canvas.drawText(badge.toString(), width - br, br - (paint.descent() + paint.ascent()) / 2, paint)
            }
        }
    }

    /** The magnifier at the left of the search field. */
    private class MagnifierDrawable(color: Int, private val size: Int) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            this.color = color
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val s = minOf(b.width(), b.height()).toFloat()
            p.strokeWidth = s * 0.12f
            val r = s * 0.32f
            val cx = b.left + s * 0.42f
            val cy = b.top + s * 0.42f
            canvas.drawCircle(cx, cy, r, p)
            canvas.drawLine(cx + r * 0.72f, cy + r * 0.72f, b.left + s * 0.92f, b.top + s * 0.92f, p)
        }

        override fun getIntrinsicWidth() = size
        override fun getIntrinsicHeight() = size
        override fun setAlpha(alpha: Int) { p.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { p.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    companion object {
        /** The colour of the [index]-th state of a list (a language, by its place): the six state roles in turn. */
        /** The frame of a filter: on, 3 dp and a soft glow (never a fill); off, thin. */
        internal fun frame(context: Context, color: Int, on: Boolean): Drawable {
            fun dp(v: Float) = Pills.dp(context, v)
            fun px(m: FilterMeasure) = maxOf(if (m == FilterMeasure.GLOW_WIDTH) 0 else 1, dp(m.dp(context)))
            val r = dp(16f).toFloat()
            val frame = GradientDrawable().apply {
                cornerRadius = r
                setColor(ChromeColors[ChromeRole.BACKGROUND])
                setStroke(if (on) px(FilterMeasure.ON_FRAME) else px(FilterMeasure.OFF_FRAME), if (on) color else ChromeColors.withAlpha(color, 0.75f))
            }
            val glowW = px(FilterMeasure.GLOW_WIDTH)
            val strength = FilterMeasure.GLOW_STRENGTH.fraction(context)
            if (!on || glowW == 0 || strength <= 0f) return frame
            // The soft glow: a few fading rings outside the frame — never a fill.
            val rings = 3
            val layers = (rings downTo 1).map { i ->
                GradientDrawable().apply {
                    cornerRadius = r + glowW * i / rings
                    setColor(Color.TRANSPARENT)
                    setStroke(maxOf(1, glowW / rings + 1), ChromeColors.withAlpha(color, strength * (rings + 1 - i) / rings))
                }
            } + frame
            return LayerDrawable(layers.toTypedArray()).apply {
                layers.indices.forEach { i ->
                    val inset = glowW - glowW * (rings - i).coerceAtLeast(0) / rings
                    setLayerInset(i, inset, inset, inset, inset)
                }
            }
        }

        fun stateColor(index: Int): Int = ChromeColors[STATE_ROLES[index % STATE_ROLES.size]]

        private val STATE_ROLES = listOf(
            ChromeRole.FILTER_STATE_1, ChromeRole.FILTER_STATE_2, ChromeRole.FILTER_STATE_3,
            ChromeRole.FILTER_STATE_4, ChromeRole.FILTER_STATE_5, ChromeRole.FILTER_STATE_6
        )

        /** Forget every screen's chip order, group order and pins (“Reset filter order” on the UI page). */
        fun resetOrders(context: Context) {
            try {
                val p = ChromeColors.prefs(context) ?: return
                val e = p.edit()
                p.all.keys.filter { it.startsWith("flt_") && (it.endsWith("_pins") || it.endsWith("_gorder") || it.contains("_order_")) }
                    .forEach { e.remove(it) }
                e.commit()
            } catch (_: Throwable) {
            }
        }
    }
}
