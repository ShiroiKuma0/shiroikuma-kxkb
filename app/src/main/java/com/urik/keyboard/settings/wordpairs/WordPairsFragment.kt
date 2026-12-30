package com.urik.keyboard.settings.wordpairs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.urik.keyboard.R
import com.urik.keyboard.service.EnglishPronounCorrection
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.FilterBar
import com.urik.keyboard.chrome.LetterList
import com.urik.keyboard.chrome.MenuPills
import com.urik.keyboard.chrome.Pills
import com.urik.keyboard.chrome.TabRow
import com.urik.keyboard.data.database.UserWordBigram
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * The Word pairs page: every pair the keyboard has stored, narrowed by the house filter (language, search,
 * order), each row editable by a tap and deletable by its bin. The page of the learned words is its model
 * and lends it the layout.
 */
@AndroidEntryPoint
class WordPairsFragment : Fragment() {
    private lateinit var viewModel: WordPairsViewModel
    private lateinit var adapter: LetterList<UserWordBigram>
    private var filterBar: FilterBar? = null
    private var lastState: WordPairsUiState? = null
    private var languageTabs: android.widget.FrameLayout? = null
    private var language: String? = null
    private var shown: List<UserWordBigram> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[WordPairsViewModel::class.java]
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_learned_words, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val tabs = view.findViewById<View>(R.id.learned_words_tabs)
        val list = view.findViewById<RecyclerView>(R.id.learned_words_list)
        val loading = view.findViewById<ProgressBar>(R.id.learned_words_loading)

        adapter = LetterList(
            requireContext(), LETTERS_PAGE,
            createRow = { context ->
                LetterList.row(
                    context, LetterList.label(context).apply { tag = PAIR }, LetterList.badge(context).apply { tag = COUNT }
                ).apply {
                    // A tap on the row opens the pair for editing; its ripple says that it can be pressed.
                    background = android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(ChromeColors.ripple(ChromeColors.accent)),
                        null,
                        android.graphics.drawable.GradientDrawable().apply { setColor(android.graphics.Color.WHITE) }
                    )
                }
            },
            bindRow = { view, pair ->
                // Colour says what the pair does, as the filter chips do: typed twice or more, it decides
                // (orange, a check); typed once, it is only remembered (light blue).
                val decides = pair.frequency >= DECIDES_FROM
                val color = ChromeColors[if (decides) ChromeRole.SEC_REACH else ChromeRole.SEC_WORDS]
                LetterList.setIcon(view, if (decides) ChromeIcons.Icon.CHECK else ChromeIcons.Icon.HISTORY, color)
                view.findViewWithTag<TextView>(PAIR).text = pairLabel(pair)
                view.findViewWithTag<TextView>(COUNT).apply {
                    text = pair.frequency.toString()
                    LetterList.paintBadge(this, color)
                }
                view.setOnClickListener {
                    WordPairDialog.show(requireContext(), pair) { a, b, n -> viewModel.save(pair, a, b, n) }
                }
                LetterList.onDelete(view) { viewModel.delete(pair) }
            }
        )
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        tabs.visibility = View.GONE
        val bar = FilterBar(requireContext(), "word_pairs") { applyFilter() }
        filterBar = bar
        (tabs.parent as ViewGroup).let { parent ->
            val at = parent.indexOfChild(tabs)
            val tabsHost = android.widget.FrameLayout(requireContext())
            languageTabs = tabsHost
            parent.addView(tabsHost, at + 1)
            parent.addView(bar.head, at + 2)
            parent.addView(bar.panel, at + 3)
        }

        requireActivity().addMenuProvider(
            object : MenuProvider {
                override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                    menuInflater.inflate(R.menu.menu_word_pairs, menu)
                    MenuPills.decorate(requireContext(), menu)
                }

                override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                    if (menuItem.itemId == R.id.action_unfold_letters || menuItem.itemId == R.id.action_fold_letters) {
                        adapter.setAllOpen(menuItem.itemId == R.id.action_unfold_letters)
                        return true
                    }
                    if (menuItem.itemId == R.id.action_delete_shown_pairs) {
                        confirmDeleteShown()
                        return true
                    }
                    return false
                }
            },
            viewLifecycleOwner,
            Lifecycle.State.RESUMED
        )

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    loading.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    if (!state.isLoading) {
                        lastState = state
                        showLanguages(state)
                        filterBar?.setSpec(spec(state))
                        applyFilter()
                    }
                }
            }
        }
    }

    /** The language tabs: one per language that has pairs, the one last chosen (or the first) selected. */
    private fun showLanguages(state: WordPairsUiState) {
        val host = languageTabs ?: return
        val counts = state.pairs.groupingBy { it.languageTag }.eachCount()
        val tags = state.languages.map { it.tag }
        if (language !in tags) {
            language = TabRow.stored(requireContext(), LANGUAGE_PREF)?.takeIf { it in tags } ?: tags.firstOrNull()
        }
        host.removeAllViews()
        host.addView(
            TabRow.sub(
                requireContext(),
                state.languages.mapIndexed { i, l ->
                    TabRow.Tab(l.tag, l.displayName, ChromeIcons.Icon.GLOBE, FilterBar.stateColor(i), counts[l.tag] ?: 0)
                },
                language
            ) { tag ->
                language = tag
                TabRow.store(requireContext(), LANGUAGE_PREF, tag)
                showLanguages(state)
                filterBar?.setSpec(spec(state))
                applyFilter()
            }
        )
    }

    private fun spec(state: WordPairsUiState): FilterBar.Spec {
        // The share bar shows what the pairs of this language do — every pair is one or the other.
        val pairs = state.pairs.filter { it.languageTag == language }
        val base = ChromeColors[ChromeRole.SEC_BASE]
        val states = listOf(
            FilterBar.Option(
                DECIDING, getString(R.string.word_pairs_filter_deciding), ChromeIcons.Icon.CHECK,
                ChromeColors[ChromeRole.SEC_REACH], pairs.count { it.frequency >= DECIDES_FROM }
            ),
            FilterBar.Option(
                ONCE, getString(R.string.word_pairs_filter_once), ChromeIcons.Icon.HISTORY,
                ChromeColors[ChromeRole.SEC_WORDS], pairs.count { it.frequency < DECIDES_FROM }
            )
        )
        val sort = FilterBar.Group(
            SORT, getString(R.string.filter_group_sort), ChromeIcons.Icon.LIST, base,
            listOf(
                FilterBar.Option(AZ, getString(R.string.word_pairs_sort_first), ChromeIcons.Icon.LEFT, base),
                FilterBar.Option(SECOND, getString(R.string.word_pairs_sort_second), ChromeIcons.Icon.RIGHT, base),
                FilterBar.Option(MOST, getString(R.string.filter_sort_most_used), ChromeIcons.Icon.GAUGE, base)
            ),
            sort = true, defaultKey = AZ, explain = R.string.filter_explain_sort
        )
        return FilterBar.Spec(states, listOf(sort))
    }

    private fun applyFilter() {
        val state = lastState ?: return
        val bar = filterBar ?: return
        val sel = bar.selection
        val q = sel.query.trim().lowercase()
        val rows = state.pairs.filter { pair ->
            pair.languageTag == language &&
                when (sel.state) {
                    DECIDING -> pair.frequency >= DECIDES_FROM
                    ONCE -> pair.frequency < DECIDES_FROM
                    else -> true
                } &&
                (q.isEmpty() || pair.wordANormalized.contains(q) || pair.wordBNormalized.contains(q))
        }
        // Alphabetical by default (白い熊, 2026-12-22), under folding letters; by count the list is flat.
        val collator = java.text.Collator.getInstance(
            language?.let { java.util.Locale.forLanguageTag(it) } ?: java.util.Locale.ROOT
        )
        val sort = sel.on(SORT)
        shown = when (sort) {
            MOST -> rows.sortedWith(compareByDescending<UserWordBigram> { it.frequency }.thenBy(collator) { it.wordANormalized })
            SECOND -> rows.sortedWith(compareBy<UserWordBigram, String>(collator) { it.wordBNormalized }.thenBy(collator) { it.wordANormalized })
            else -> rows.sortedWith(compareBy<UserWordBigram, String>(collator) { it.wordANormalized }.thenBy(collator) { it.wordBNormalized })
        }
        val letterOf: ((UserWordBigram) -> String)? = when (sort) {
            MOST -> null
            SECOND -> { pair -> pair.wordBNormalized }
            else -> { pair -> pair.wordANormalized }
        }
        bar.setCounts(shown.size, state.pairs.count { it.languageTag == language })
        val view = view ?: return
        val empty = shown.isEmpty()
        view.findViewById<View>(R.id.learned_words_list).visibility = if (empty) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.learned_words_empty).apply {
            visibility = if (empty) View.VISIBLE else View.GONE
            setTextColor(ChromeColors.note)
            setText(if (state.pairs.isEmpty()) R.string.word_pairs_empty else R.string.filter_nothing_found)
        }
        adapter.submit(shown, letterOf, allOpen = q.isNotEmpty())
    }

    /** Deletes what the filter shows — the way to drop, say, every pair that begins with one word. */
    private fun confirmDeleteShown() {
        val pairs = shown
        if (pairs.isEmpty()) return
        AlertDialog
            .Builder(requireContext())
            .setTitle(R.string.word_pairs_delete_shown)
            .setMessage(getString(R.string.word_pairs_delete_shown_confirm, pairs.size))
            .setPositiveButton(android.R.string.ok) { _, _ -> viewModel.delete(pairs) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
            .also { Pills.destructive(it) }
    }

    /** "give → me": the word before in bold, the arrow in the note colour, the word after plain. */
    private fun pairLabel(pair: UserWordBigram): CharSequence = android.text.SpannableStringBuilder().apply {
        append(EnglishPronounCorrection.forDisplay(pair.wordANormalized, pair.languageTag))
        setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, length, 0)
        val at = length
        append("  →  ")
        setSpan(android.text.style.ForegroundColorSpan(ChromeColors.note), at, length, 0)
        append(EnglishPronounCorrection.forDisplay(pair.wordBNormalized, pair.languageTag))
    }

    private companion object {
        /** The key the open letters of this page are kept under. */
        const val LETTERS_PAGE = "letters_word_pairs"
        const val PAIR = "pair"
        const val COUNT = "count"
        /** A pair typed this often decides — [com.urik.keyboard.service.ContextPeerRanker.MIN_PAIR_COUNT]. */
        const val DECIDES_FROM = com.urik.keyboard.service.ContextPeerRanker.MIN_PAIR_COUNT
        const val LANGUAGE_PREF = "word_lists_language"
        const val DECIDING = "deciding"
        const val ONCE = "once"
        const val SORT = "sort"
        const val MOST = "most"
        const val AZ = "az"
        const val SECOND = "second"
    }
}
