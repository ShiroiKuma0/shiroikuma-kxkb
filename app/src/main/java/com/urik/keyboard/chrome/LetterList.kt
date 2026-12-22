package com.urik.keyboard.chrome

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

/**
 * An alphabetical list under folding letter headings (白い熊, 2026-12-22: "Letters foldable, fold-state
 * persistent") — the list look of the Learned words and the Word pairs pages.
 *
 * The rows come already sorted; consecutive rows that share their first letter stand under one heading
 * with the letter, the number of rows and › (folded) or ⌄ (open). A letter is folded until it is opened;
 * which letters are open is kept per page in the chrome preferences ([ChromePageState]), so it survives a
 * restart and travels in the export. A search opens every letter it finds something under, without
 * touching the stored state. Without grouping (a list sorted by something other than the alphabet) the
 * rows stand flat.
 *
 * Every colour is a role; nothing here comes from XML.
 */
class LetterList<T : Any>(
    private val context: Context,
    /** The key the open letters are stored under. */
    private val page: String,
    private val createRow: (Context) -> View,
    private val bindRow: (View, T) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private sealed interface Item
    private class Header(val letter: String, val count: Int, val open: Boolean) : Item
    private class Row<T>(val value: T) : Item

    private var rows: List<T> = emptyList()
    private var letterOf: ((T) -> String)? = null
    private var allOpen = false
    private var items: List<Item> = emptyList()

    /** The letters of the list as it stands — what "Unfold all" opens. */
    var letters: List<String> = emptyList()
        private set

    /**
     * Show [rows]. [letterOf] gives the word a row is filed under, or is null for a flat list; [allOpen]
     * shows every letter open whatever is stored (a search).
     */
    fun submit(rows: List<T>, letterOf: ((T) -> String)?, allOpen: Boolean) {
        this.rows = rows
        this.letterOf = letterOf
        this.allOpen = allOpen
        rebuild()
    }

    fun setAllOpen(open: Boolean) {
        ChromePageState.setOpenSet(context, page, if (open) letters.toSet() else emptySet())
        rebuild()
    }

    @Suppress("NotifyDataSetChanged")
    private fun rebuild() {
        val by = letterOf
        if (by == null) {
            letters = emptyList()
            items = rows.map { Row(it) }
        } else {
            // One heading per letter, in the order each letter first occurs. Not one per RUN of rows: a
            // collator ignores punctuation and accents, so "…x", "1", "(2" or "c", "č", "ce" come interleaved,
            // and the first build of this list (1.2.3+005) showed "#" and "0–9" five times each.
            val groups = LinkedHashMap<String, MutableList<T>>()
            for (row in rows) groups.getOrPut(letter(by(row))) { mutableListOf() } += row
            // Marks and digits lead; the letters follow in the order the sorted rows bring them.
            letters = listOf(OTHER, DIGITS).filter { it in groups } + groups.keys.filter { it != OTHER && it != DIGITS }
            val result = ArrayList<Item>()
            for (letter in letters) {
                val members = groups.getValue(letter)
                val open = allOpen || ChromePageState.isOpen(context, page, letter)
                result += Header(letter, members.size, open)
                if (open) members.forEach { result += Row(it) }
            }
            items = result
        }
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun getItemViewType(position: Int) = if (items[position] is Header) HEADER else ROW

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val view = if (viewType == HEADER) headerView() else createRow(context)
        view.layoutParams = RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return object : RecyclerView.ViewHolder(view) {}
    }

    @Suppress("UNCHECKED_CAST")
    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Header -> bindHeader(holder.itemView, item)
            is Row<*> -> bindRow(holder.itemView, item.value as T)
        }
    }

    // ---- The letter heading ----------------------------------------------------------------------------

    private fun headerView(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        // The thin line between two letters stays, folded or open.
        addView(
            View(context).apply { setBackgroundColor(ChromeColors.divider) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Pills.dp(context, 14f), Pills.dp(context, 6f), Pills.dp(context, 18f), Pills.dp(context, 6f))
                background = rowRipple(context)
                // The letter is a heading as the UI page writes its section headings: bold, underlined as
                // wide as its text, with › or ⌄ at the right end of the row.
                addView(
                    TextView(context).apply {
                        tag = LETTER
                        setTextColor(ChromeColors.heading)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                        setTypeface(null, Typeface.BOLD)
                        paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                    }
                )
                addView(
                    TextView(context).apply {
                        tag = COUNT
                        setTextColor(ChromeColors.note)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        setPadding(Pills.dp(context, 12f), 0, 0, 0)
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                addView(
                    TextView(context).apply {
                        tag = CHEVRON
                        setTextColor(ChromeColors.heading)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                        setTypeface(null, Typeface.BOLD)
                    }
                )
            }
        )
    }

    private fun bindHeader(view: View, header: Header) {
        view.findViewWithTag<TextView>(LETTER).text = header.letter
        view.findViewWithTag<TextView>(COUNT).text = header.count.toString()
        view.findViewWithTag<TextView>(CHEVRON).text = if (header.open) "⌄" else "›"
        (view as ViewGroup).getChildAt(1).setOnClickListener {
            // While a search holds every letter open there is nothing to fold.
            if (allOpen) return@setOnClickListener
            ChromePageState.setOpen(context, page, header.letter, !header.open)
            rebuild()
        }
    }

    companion object {
        private const val HEADER = 0
        private const val ROW = 1
        private const val LETTER = "letter"
        private const val COUNT = "count"
        private const val CHEVRON = "chevron"
        const val DIGITS = "0–9"
        const val OTHER = "#"

        /** The heading [word] is filed under: its first letter in upper case, "0–9", or "#". */
        fun letter(word: String): String {
            val first = word.firstOrNull { !it.isWhitespace() } ?: return OTHER
            return when {
                first.isDigit() -> DIGITS
                first.isLetter() -> first.toString().uppercase(Locale.ROOT)
                else -> OTHER
            }
        }

        private fun rowRipple(context: Context) = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(ChromeColors.ripple(ChromeColors.accent)),
            null,
            GradientDrawable().apply { setColor(android.graphics.Color.WHITE) }
        )

        /**
         * The frame of a list row: [icon] at the left, [middle] taking the room, then whatever [trailing]
         * adds, and at the right end the delete pill — a red-framed round button large enough to hit
         * (白い熊, 2026-12-22: "The delete on the right too tiny"). The parts are found again by tag.
         */
        fun row(context: Context, middle: View, vararg trailing: View): LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Pills.dp(context, 22f), Pills.dp(context, 2f), Pills.dp(context, 12f), Pills.dp(context, 2f))
            addView(
                View(context).apply { tag = ROW_ICON },
                LinearLayout.LayoutParams(Pills.dp(context, 22f), Pills.dp(context, 22f)).apply {
                    marginEnd = Pills.dp(context, 12f)
                }
            )
            addView(middle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            trailing.forEach { addView(it) }
            addView(
                FrameLayout(context).apply {
                    tag = ROW_DELETE
                    background = Pills.background(context, ChromeColors.delete)
                    isClickable = true
                    isFocusable = true
                    contentDescription = context.getString(com.urik.keyboard.R.string.remove_confirm)
                    addView(
                        View(context).apply {
                            background = ChromeIcons.drawable(context, ChromeIcons.Icon.DELETE, ChromeColors.delete, 24f)
                        },
                        FrameLayout.LayoutParams(Pills.dp(context, 24f), Pills.dp(context, 24f), Gravity.CENTER)
                    )
                },
                LinearLayout.LayoutParams(Pills.dp(context, 64f), Pills.dp(context, 40f)).apply {
                    marginStart = Pills.dp(context, 10f)
                    topMargin = Pills.dp(context, 3f)
                    bottomMargin = Pills.dp(context, 3f)
                }
            )
        }

        fun setIcon(row: View, icon: ChromeIcons.Icon, color: Int) {
            row.findViewWithTag<View>(ROW_ICON).background = ChromeIcons.drawable(row.context, icon, color, 22f)
        }

        fun onDelete(row: View, action: () -> Unit) {
            row.findViewWithTag<View>(ROW_DELETE).setOnClickListener { action() }
        }

        /** The label of a row: the list's primary text, one line. */
        fun label(context: Context): TextView = TextView(context).apply {
            setTextColor(ChromeColors.listPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            paintFlags = paintFlags or Paint.ANTI_ALIAS_FLAG
        }

        /** A small outlined badge beside the label (a count, a mark), framed and written in [color]. */
        fun badge(context: Context): TextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = Pills.dp(context, 34f)
            setPadding(Pills.dp(context, 9f), Pills.dp(context, 2f), Pills.dp(context, 9f), Pills.dp(context, 2f))
        }

        fun paintBadge(badge: TextView, color: Int) {
            badge.setTextColor(color)
            badge.background = GradientDrawable().apply {
                cornerRadius = Pills.dp(badge.context, 100f).toFloat()
                setStroke(maxOf(1, Pills.dp(badge.context, Pills.REGULAR_DP)), color)
            }
        }

        private const val ROW_ICON = "row_icon"
        private const val ROW_DELETE = "row_delete"
    }
}
