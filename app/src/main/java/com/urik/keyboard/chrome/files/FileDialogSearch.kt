package com.urik.keyboard.chrome.files

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.FilterBar
import com.urik.keyboard.chrome.Pills
import com.urik.keyboard.chrome.SectionIndex

// The search of the file dialog as it is seen (白い熊, 2026-12-31; the black-yellow skill, “The search”): the field,
// the pills under it, the help with the tags, “How to search”, and the filters above what was found. What it finds,
// and how the text changes, is SkFileSearch.kt's.

/** The three ways to search; the sign of each stands in the place of an icon. */
internal enum class SearchWay(val sign: String, val label: Int, val title: Int, val role: ChromeRole) {
    NAME("Aa", R.string.files_search_name, R.string.files_search_how_name, ChromeRole.SEARCH_NAME),
    TAGS("--", R.string.files_search_tags, R.string.files_search_how_tags, ChromeRole.SEARCH_TAGS),
    REGEX("^…$", R.string.files_search_regex, R.string.files_search_how_regex, ChromeRole.SEARCH_REGEX)
}

/** What stands in the place of the path and the list while it is open. */
internal enum class SearchPanel { HOW, TAGS }

/**
 * One search, from the tap on its tool until it ends; it begins with the name. [onChange] is told whenever
 * something else is looked for, [onPanel] when the help or the panel of the tags opens or closes, [onEnd] when
 * the search is given up.
 */
internal class FileDialogSearch(
    private val context: Context,
    private val onChange: () -> Unit,
    private val onPanel: () -> Unit,
    private val onEnd: () -> Unit
) {
    private var regex = false
    private var selection = FilterBar.Selection("", null, emptyMap())
    private var all = SkCounted()
    private var list: List<SkTag> = emptyList()

    var panel: SearchPanel? = null
        private set
    private var veryLittleRoom = false

    /** What is written in the field. */
    private val text: String
        get() = input.text.toString()

    /** The tags are searched as soon as “ -- ” stands in the text, and no longer when it is taken out. */
    private val way: SearchWay
        get() = when {
            regex -> SearchWay.REGEX
            SkSearchText.tagsFrom(text) >= 0 -> SearchWay.TAGS
            else -> SearchWay.NAME
        }

    /** What is looked for; null with an empty field, where the open directory stays in sight. */
    val spec: SkSearchSpec?
        get() {
            if (text.isBlank()) return null
            val tags = selection.many.values.flatten().toSet()
            return SkSearchSpec(
                if (regex) text else text.trim(), regex, selection.state?.let { SkFoundKind.valueOf(it) }, tags - UNTAGGED, UNTAGGED in tags
            )
        }

    private fun dp(v: Float) = Pills.dp(context, v)

    // ---- the field, the pills and the offers ---------------------------------------------------------------

    private val input = EditText(context)
    private val pills = SectionIndex.Flow(context, dp(6f))
    private val offers = LinearLayout(context)
    private val offersRow = LinearLayout(context)
    private val allTags = small(false, ChromeColors.buttonFrame) { toggle(SearchPanel.TAGS) }

    /** The field, the pills and the offers, one under the other. */
    val head = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14f), 0, dp(14f), dp(8f))
        addView(fieldRow(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(pills, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8f) })
        offersRow.gravity = Gravity.CENTER_VERTICAL
        offersRow.addView(
            HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(offers) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        )
        offersRow.addView(allTags, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(8f) })
        addView(offersRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8f) })
    }

    /** What the help and the panel of the tags are drawn in; it takes the place of the path and the list. */
    val panelBox = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = frame(context, ChromeColors.buttonFrame, 1.25f, 16f)
        clipToOutline = true
    }

    /** The filters above what was found; made anew when the search is emptied. */
    var filters: FilterBar = newFilters()
        private set
    val filterBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val filterScroll = MaxScroll(context)

    init {
        layFilters()
        refresh()
    }

    private fun newFilters() = FilterBar(context, "file_search", embedded = true) { selection = it; onChange() }

    private fun layFilters() {
        filterBox.removeAllViews()
        filterScroll.removeAllViews()
        filterBox.addView(filters.head)
        filterScroll.addView(filters.panel)
        filterBox.addView(filterScroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    /** In little room the share bar steps aside, in very little the pills and the offers; the filters take at most [most] px. */
    fun setRoom(low: Boolean, veryLow: Boolean, most: Int) {
        filters.littleRoom = low
        filterScroll.most = most
        if (veryLittleRoom != veryLow) {
            veryLittleRoom = veryLow
            refresh()
        }
    }

    private fun fieldRow(): View = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12f), 0, 0, 0)
        background = frame(context, ChromeColors[ChromeRole.FILTER_FIELD], 1.25f, 100f)
        val tool = ChromeColors[ChromeRole.FILE_TOOL]
        addView(iconView(context, ChromeIcons.Icon.SEARCH, tool, 20f), LinearLayout.LayoutParams(dp(20f), dp(20f)))
        input.apply {
            hint = context.getString(R.string.files_search_field)
            setHintTextColor(ChromeColors[ChromeRole.FIELD_HINT])
            setTextColor(ChromeColors[ChromeRole.FIELD_TEXT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dp(8f), dp(10f), 0, dp(10f))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable) = typed()
            })
        }
        addView(input, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(
            roundTap(context, ChromeIcons.Icon.CLOSE, R.string.files_search_empty) { if (text.isEmpty()) onEnd() else clear() },
            LinearLayout.LayoutParams(dp(40f), dp(40f))
        )
    }

    /** The field takes the focus at once. */
    fun focus() {
        input.requestFocus()
        input.post { ime()?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) }
    }

    private fun ime() = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

    fun hideKeyboard() {
        ime()?.hideSoftInputFromWindow(input.windowToken, 0)
        input.clearFocus()
    }

    private fun typed() {
        if (panel == SearchPanel.TAGS && way != SearchWay.TAGS) setPanel(null)
        refresh()
        onChange()
    }

    private fun write(new: String) {
        input.setText(new)
        input.setSelection(input.text.length)
    }

    private fun go(to: SearchWay) {
        if (to != SearchWay.TAGS && panel == SearchPanel.TAGS) setPanel(null)
        if (to == way) return
        val before = text
        val was = regex
        regex = to == SearchWay.REGEX
        val new = when (to) {
            SearchWay.NAME -> SkSearchText.toName(before)
            SearchWay.TAGS -> SkSearchText.toTags(before)
            // A sign with nothing behind it was only the way of the tags.
            SearchWay.REGEX -> if (!was && SkSearchText.word(before)?.isEmpty() == true && before.trimEnd().endsWith("--")) SkSearchText.toName(before) else before
        }
        write(new)
    }

    private fun clear() {
        regex = false
        setPanel(null)
        filters = newFilters()
        selection = filters.selection
        layFilters()
        write("")
    }

    private fun toggle(which: SearchPanel) = setPanel(if (panel == which) null else which)

    fun setPanel(which: SearchPanel?) {
        if (panel == which) return
        panel = which
        if (which != null) hideKeyboard()
        refresh()
        onPanel()
    }

    /** What the walk has counted so far, and the tag list. */
    fun setTags(all: SkCounted, list: List<SkTag>) {
        this.all = all
        this.list = list
        if (way == SearchWay.TAGS) refreshOffers()
        if (panel == SearchPanel.TAGS) fillPanel()
    }

    private fun refresh() {
        inkTags()
        pills.removeAllViews()
        if (!veryLittleRoom) {
            for (w in SearchWay.entries) {
                val on = w == way
                pills.addView(small(on, ChromeColors.buttonFrame) { go(w) }.apply { text = signed(w.sign, ChromeColors[w.role], context.getString(w.label), on) }, wrap())
            }
            val open = panel == SearchPanel.HOW
            pills.addView(
                small(open, ChromeColors.buttonFrame) { toggle(SearchPanel.HOW) }.apply {
                    text = context.getString(R.string.files_search_how)
                    setTypeface(null, if (open) Typeface.BOLD else Typeface.NORMAL)
                    setCompoundDrawablesWithIntrinsicBounds(
                        ChromeIcons.drawable(context, ChromeIcons.Icon.OPEN_BOOK, ChromeColors[ChromeRole.SEARCH_HOW], 18f), null, null, null
                    )
                    compoundDrawablePadding = dp(6f)
                },
                wrap()
            )
        }
        pills.visibility = if (veryLittleRoom) View.GONE else View.VISIBLE
        offersRow.visibility = if (!veryLittleRoom && way == SearchWay.TAGS && panel != SearchPanel.HOW) View.VISIBLE else View.GONE
        if (offersRow.visibility == View.VISIBLE) refreshOffers()
        if (panel != null) fillPanel()
    }

    /** The part of the text that asks for tags, bold and in their colour. */
    private fun inkTags() {
        val s = input.text
        s.getSpans(0, s.length, TagInk::class.java).forEach { s.removeSpan(it) }
        s.getSpans(0, s.length, TagBold::class.java).forEach { s.removeSpan(it) }
        val from = if (way == SearchWay.TAGS) SkSearchText.tagsFrom(text) else -1
        if (from < 0) return
        s.setSpan(TagInk(ChromeColors[ChromeRole.SEARCH_TAGS]), from, s.length, Spanned.SPAN_EXCLUSIVE_INCLUSIVE)
        s.setSpan(TagBold(), from, s.length, Spanned.SPAN_EXCLUSIVE_INCLUSIVE)
    }

    private class TagInk(color: Int) : ForegroundColorSpan(color)
    private class TagBold : StyleSpan(Typeface.BOLD)

    private fun refreshOffers() {
        offers.removeAllViews()
        SkSearchText.offers(text, all, list).forEach { o ->
            offers.addView(
                tagChip(o, false) { write(SkSearchText.completed(text, o.tag)) },
                LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(6f) }
            )
        }
        val open = panel == SearchPanel.TAGS
        allTags.text = context.getString(R.string.files_search_all_tags)
        allTags.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        allTags.setTypeface(null, if (open) Typeface.BOLD else Typeface.NORMAL)
        allTags.background = Pills.background(context, ChromeColors.buttonFrame, main = open)
        allTags.setCompoundDrawablesWithIntrinsicBounds(null, null, ChromeIcons.drawable(context, ChromeIcons.Icon.DROP, ChromeColors.buttonText, 18f), null)
    }

    private fun wrap() = ViewGroup.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)

    /** A small pill of the search: outlined, thick while it is [on]. */
    private fun small(on: Boolean, frame: Int, onClick: () -> Unit): TextView = TextView(context).apply {
        setTextColor(ChromeColors.buttonText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
        minHeight = dp(34f)
        setPadding(dp(11f), dp(5f), dp(11f), dp(5f))
        background = Pills.background(context, frame, main = on)
        isSelected = on
        setOnClickListener { onClick() }
    }

    private fun signed(sign: String, color: Int, label: String, on: Boolean): CharSequence = SpannableStringBuilder().apply {
        append(sign)
        setSpan(ForegroundColorSpan(color), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        append("  ")
        val from = length
        append(label)
        if (on) setSpan(StyleSpan(Typeface.BOLD), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun tagChip(o: SkSearchText.Offer, on: Boolean, onClick: () -> Unit): TextView {
        val blue = ChromeColors[ChromeRole.SEARCH_TAGS]
        return small(on, blue, onClick).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            text = SpannableStringBuilder().apply {
                append(o.tag)
                setSpan(ForegroundColorSpan(ChromeColors[ChromeRole.DIALOG_TEXT]), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (on) setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (o.also.isNotEmpty()) {
                    val from = length
                    append("  ").append(o.also)
                    setSpan(ForegroundColorSpan(ChromeColors.note), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                val from = length
                append("  ").append(o.count.toString())
                setSpan(ForegroundColorSpan(blue), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    // ---- the panels ----------------------------------------------------------------------------------------

    private var tagsAdapter: TagsAdapter? = null

    private fun fillPanel() {
        val which = panel ?: return
        val title = if (which == SearchPanel.TAGS) R.string.files_search_choose else way.title
        val key = "$which $title"
        if (panelBox.tag != key) {
            panelBox.tag = key
            panelBox.removeAllViews()
            tagsAdapter = null
            panelBox.addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16f), dp(6f), dp(6f), 0)
                addView(TextView(context).apply {
                    setText(title)
                    setTextColor(ChromeColors[ChromeRole.DIALOG_TITLE])
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    setTypeface(null, Typeface.BOLD)
                    ViewCompat.setAccessibilityHeading(this, true)
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(roundTap(context, ChromeIcons.Icon.CLOSE, R.string.files_search_panel_close) { setPanel(null) }, LinearLayout.LayoutParams(dp(40f), dp(40f)))
            })
            if (which == SearchPanel.TAGS) {
                tagsAdapter = TagsAdapter()
                panelBox.addView(RecyclerView(context).apply {
                    layoutManager = LinearLayoutManager(context)
                    itemAnimator = null
                    adapter = tagsAdapter
                    clipToPadding = false
                    setPadding(dp(16f), 0, dp(16f), dp(12f))
                }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            } else {
                panelBox.addView(ScrollView(context).apply { addView(how()) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            }
        }
        tagsAdapter?.show(SkSearchText.panel(text, all, list))
    }

    /** The headings and chips of the panel of the tags, in blocks, so that thousands of tags are not drawn at once. */
    private inner class TagsAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private var rows: List<Any> = emptyList()

        fun show(p: SkSearchText.Panel) {
            val out = mutableListOf<Any>(context.getString(R.string.files_search_choose_note))
            fun add(name: String, of: List<SkSearchText.Offer>) {
                if (of.isEmpty()) return
                out += Heading(name)
                out.addAll(of.chunked(60))
            }
            fun word(id: Int) = context.getString(id)
            add(word(R.string.files_search_chosen), p.chosen)
            p.groups.forEach { (name, of) -> add(name.ifEmpty { word(R.string.files_search_group_tags) }, of) }
            add(word(R.string.files_search_group_codes), p.codes)
            add(word(R.string.files_search_group_years), p.years)
            // Without a list every tag is only what was found.
            add(word(if (list.isEmpty()) R.string.files_search_group_tags else R.string.files_search_unlisted), p.unlisted)
            rows = out
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }

        override fun getItemCount() = rows.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(
            FrameLayout(context).apply { layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT); setPadding(0, 0, 0, dp(6f)) }
        ) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val place = holder.itemView as FrameLayout
            place.removeAllViews()
            when (val row = rows[position]) {
                is Heading -> place.addView(panelWord(row.name))
                is String -> place.addView(words(row, 14f, ChromeColors.note))
                is List<*> -> place.addView(SectionIndex.Flow(context, dp(6f)).apply {
                    row.filterIsInstance<SkSearchText.Offer>().forEach { o ->
                        addView(tagChip(o, SkSearchText.has(this@FileDialogSearch.text, o.tag, list)) { write(SkSearchText.toggled(this@FileDialogSearch.text, o.tag, list)) }, wrap())
                    }
                }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            }
        }
    }

    private class Heading(val name: String)

    private fun words(text: String, sp: Float, color: Int) = TextView(context).apply {
        this.text = text
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    private fun panelWord(text: String) = words(text, 14f, ChromeColors.note).apply {
        setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(8f), 0, 0)
    }

    /** How the way in use is searched; a tap on an example puts it into the field. */
    private fun how(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16f), 0, dp(16f), dp(12f))
        val ink = ChromeColors[ChromeRole.DIALOG_TEXT]
        fun put(v: View) = addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6f) })
        fun line(id: Int, color: Int = ink) = put(words(context.getString(id), 15f, color))
        val narrow = context.resources.configuration.screenWidthDp < 520
        fun explained(what: View, says: Int) = put(LinearLayout(context).apply {
            val text = words(context.getString(says), if (narrow) 14f else 15f, ink)
            if (narrow) {
                orientation = LinearLayout.VERTICAL
                addView(what, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
                addView(text, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = dp(12f); topMargin = dp(2f) })
            } else {
                gravity = Gravity.CENTER_VERTICAL
                addView(FrameLayout(context).apply { addView(what, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.35f))
                addView(text, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.65f))
            }
        })
        fun samples(of: List<Pair<String, Int>>, role: ChromeRole) {
            put(panelWord(context.getString(R.string.files_search_examples)))
            of.forEach { (sample, says) ->
                explained(small(false, ChromeColors[role]) { setPanel(null); write(sample) }.apply {
                    setText(sample)
                    setTextColor(ChromeColors[role])
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTypeface(null, Typeface.BOLD)
                }, says)
            }
        }
        when (way) {
            SearchWay.NAME -> {
                line(R.string.files_search_name_1)
                line(R.string.files_search_name_2)
                line(R.string.files_search_name_3, ChromeColors.note)
            }
            SearchWay.TAGS -> {
                line(R.string.files_search_tags_1)
                line(R.string.files_search_tags_2)
                samples(TAG_SAMPLES, ChromeRole.SEARCH_TAGS)
                line(R.string.files_search_tags_3, ChromeColors.note)
                line(R.string.files_search_tags_4, ChromeColors.note)
            }
            SearchWay.REGEX -> {
                line(R.string.files_search_regex_1)
                put(panelWord(context.getString(R.string.files_search_signs)))
                REGEX_SIGNS.forEach { (sign, says) ->
                    explained(words(sign, 15f, ChromeColors[ChromeRole.SEARCH_REGEX]).apply { setTypeface(null, Typeface.BOLD) }, says)
                }
                samples(REGEX_SAMPLES, ChromeRole.SEARCH_REGEX)
            }
        }
    }

    // ---- the filters ---------------------------------------------------------------------------------------

    /** The filters over what was found: the kinds as the states of the share bar, then codes, years and tags. */
    fun show(found: SkFound) {
        fun word(id: Int) = context.getString(id)
        val states = SkFoundKind.entries.filter { (found.kinds[it] ?: 0) > 0 || it.name == selection.state }.map { k ->
            val (label, role, icon) = look(k)
            FilterBar.Option(k.name, word(label), icon, ChromeColors[role], found.kinds[k] ?: 0)
        }
        fun group(key: String, label: Int, icon: ChromeIcons.Icon, role: ChromeRole, of: List<Pair<String, Int>>, first: FilterBar.Option? = null): FilterBar.Group? {
            val counts = of.toMap()
            val on = selection.many[key].orEmpty()
            // What is on stays in sight, although nothing that was found may carry it any more.
            val shown = (on - UNTAGGED).filter { it !in counts }.map { it to 0 } + of.filter { it.first in on } + of.filter { it.first !in on }.take(80)
            val options = listOfNotNull(first) + shown.map { (tag, n) -> FilterBar.Option(tag, tag, icon, ChromeColors[role], n) }
            if (options.isEmpty()) return null
            return FilterBar.Group(key, word(label), icon, ChromeColors[role], options, explain = R.string.files_search_only_tag, multi = true, fixedOrder = true)
        }
        val untagged = FilterBar.Option(UNTAGGED, word(R.string.files_search_untagged), ChromeIcons.Icon.TAG, ChromeColors[ChromeRole.SEARCH_TAGS], found.tags.untagged)
        filters.setSpec(
            FilterBar.Spec(
                states,
                listOfNotNull(
                    group("codes", R.string.files_search_group_codes, ChromeIcons.Icon.BRACKETS, ChromeRole.FOUND_CODES, found.tags.codes),
                    group("years", R.string.files_search_group_years, ChromeIcons.Icon.CALENDAR, ChromeRole.FOUND_YEARS, found.tags.years),
                    group("tags", R.string.files_search_group_tags, ChromeIcons.Icon.TAG, ChromeRole.SEARCH_TAGS, found.tags.words, untagged)
                ),
                stateLabel = word(R.string.filter_group_kind), stateIcon = ChromeIcons.Icon.SHAPES, stateColor = ChromeColors[ChromeRole.FOUND_KINDS],
                stateExplain = R.string.files_search_only
            )
        )
        filters.setCounts(found.count, found.total)
    }

    private fun look(kind: SkFoundKind): Triple<Int, ChromeRole, ChromeIcons.Icon> = when (kind) {
        SkFoundKind.DIRECTORIES -> Triple(R.string.files_search_kind_directories, ChromeRole.FOUND_DIRECTORIES, ChromeIcons.Icon.DIRECTORY)
        SkFoundKind.PICTURES -> Triple(R.string.files_search_kind_pictures, ChromeRole.FOUND_PICTURES, ChromeIcons.Icon.PICTURE)
        SkFoundKind.VIDEOS -> Triple(R.string.files_search_kind_videos, ChromeRole.FOUND_VIDEOS, ChromeIcons.Icon.VIDEO)
        SkFoundKind.AUDIO -> Triple(R.string.files_search_kind_audio, ChromeRole.FOUND_AUDIO, ChromeIcons.Icon.SOUND)
        SkFoundKind.DOCUMENTS -> Triple(R.string.files_search_kind_documents, ChromeRole.FOUND_DOCUMENTS, ChromeIcons.Icon.DOCUMENT)
        SkFoundKind.ARCHIVES -> Triple(R.string.files_search_kind_archives, ChromeRole.FOUND_ARCHIVES, ChromeIcons.Icon.ARCHIVE)
        SkFoundKind.APPS -> Triple(R.string.files_search_kind_apps, ChromeRole.FOUND_APPS, ChromeIcons.Icon.PACKAGE)
        SkFoundKind.OTHER -> Triple(R.string.files_search_kind_other, ChromeRole.FOUND_OTHER, ChromeIcons.Icon.MORE)
    }

    companion object {
        /** The key of “Untagged” among the tags: a tag never holds a space. */
        private const val UNTAGGED = " untagged"

        private val TAG_SAMPLES = listOf(
            "sumo -- 相撲" to R.string.files_search_eg_both, "-- [227]" to R.string.files_search_eg_code, "-- 2019" to R.string.files_search_eg_year,
            "-- 相撲 歴史" to R.string.files_search_eg_and, "-- 相撲|歴史" to R.string.files_search_eg_or, "-- 相撲 -歴史" to R.string.files_search_eg_not,
            "--" to R.string.files_search_eg_all
        )
        private val REGEX_SIGNS = listOf(
            "." to R.string.files_search_sign_any, ".*" to R.string.files_search_sign_many, "^   $" to R.string.files_search_sign_ends,
            "[abc]   [0-9]" to R.string.files_search_sign_set, "\\d" to R.string.files_search_sign_digit, "*   +   ?   {4}" to R.string.files_search_sign_times,
            "a|b   ( )" to R.string.files_search_sign_or, "\\.   \\[   \\(" to R.string.files_search_sign_self
        )
        private val REGEX_SAMPLES = listOf(
            "\\.pdf$" to R.string.files_search_eg_pdf, "^IMG_2026" to R.string.files_search_eg_img, "\\.(jpg|png)$" to R.string.files_search_eg_pictures,
            "\\[227\\]" to R.string.files_search_eg_contains
        )
    }
}

/** A frame without a filling. */
internal fun frame(context: Context, color: Int, widthDp: Float, radiusDp: Float, ground: Int = Color.TRANSPARENT) = GradientDrawable().apply {
    cornerRadius = Pills.dp(context, radiusDp).toFloat()
    setColor(ground)
    setStroke(maxOf(1, Pills.dp(context, widthDp)), color)
}

internal fun iconView(context: Context, icon: ChromeIcons.Icon, color: Int, sizeDp: Float) =
    ImageView(context).apply { setImageDrawable(ChromeIcons.drawable(context, icon, color, sizeDp)) }

/** A round place to touch with an icon of 20 dp in it. */
internal fun roundTap(context: Context, icon: ChromeIcons.Icon, label: Int, onClick: () -> Unit) =
    iconView(context, icon, ChromeColors[ChromeRole.FILE_TOOL], 20f).apply {
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = context.getString(label)
        setOnClickListener { onClick() }
    }

/** A scrolling box that is never higher than [most] px. */
internal class MaxScroll(context: Context) : ScrollView(context) {
    var most = Int.MAX_VALUE shr 2
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val given = if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) most else minOf(most, MeasureSpec.getSize(heightSpec))
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(given, MeasureSpec.AT_MOST))
    }
}
