package com.urik.keyboard.settings.learnedwords

import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.FilterBar
import com.urik.keyboard.chrome.MenuPills
import com.urik.keyboard.chrome.Pills
import android.os.Bundle
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.MotionEvent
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
import com.google.android.material.tabs.TabLayout
import com.urik.keyboard.R
import com.urik.keyboard.settings.SettingsEventHandler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class LearnedWordsFragment : Fragment() {
    private lateinit var viewModel: LearnedWordsViewModel
    private lateinit var eventHandler: SettingsEventHandler
    private lateinit var adapter: com.urik.keyboard.chrome.LetterList<LearnedWordRow>
    private var filterBar: FilterBar? = null
    private var lastState: LearnedWordsUiState? = null
    private var languageTabs: android.widget.FrameLayout? = null
    private var language: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[LearnedWordsViewModel::class.java]
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_learned_words, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        eventHandler = SettingsEventHandler(requireContext())

        val tabLayout = view.findViewById<TabLayout>(R.id.learned_words_tabs)
        val recyclerView = view.findViewById<RecyclerView>(R.id.learned_words_list)
        val emptyView = view.findViewById<TextView>(R.id.learned_words_empty)
        val loadingView = view.findViewById<ProgressBar>(R.id.learned_words_loading)

        adapter = com.urik.keyboard.chrome.LetterList(
            requireContext(), LETTERS_PAGE,
            createRow = { context ->
                val mark = com.urik.keyboard.chrome.LetterList.badge(context).apply { text = "＋" }
                com.urik.keyboard.chrome.LetterList.row(
                    context, com.urik.keyboard.chrome.LetterList.label(context).apply { tag = WORD }, mark.apply { tag = MARK }
                )
            },
            bindRow = { view, row ->
                // The icon and its colour say where the word comes from, as the filter chips do: a word
                // you registered (orange, with the ＋ badge) or one learned from your typing (light blue).
                val registered = row.userDictId != null
                val color = ChromeColors[if (registered) ChromeRole.SEC_REACH else ChromeRole.SEC_WORDS]
                com.urik.keyboard.chrome.LetterList.setIcon(
                    view, if (registered) ChromeIcons.Icon.ADD else ChromeIcons.Icon.KEYBOARD, color
                )
                view.findViewWithTag<TextView>(WORD).text = row.word
                view.findViewWithTag<TextView>(MARK).apply {
                    visibility = if (registered) View.VISIBLE else View.GONE
                    com.urik.keyboard.chrome.LetterList.paintBadge(this, color)
                }
                com.urik.keyboard.chrome.LetterList.onDelete(view) { viewModel.deleteWord(row) }
            }
        )
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

        // A horizontal fling anywhere on the list area changes the language tab (finger left = next
        // tab, finger right = previous). The item-touch-listener only OBSERVES — taps and vertical
        // scrolling stay untouched; the container listener covers the empty state.
        val flingDetector = GestureDetector(
            requireContext(),
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                    if (kotlin.math.abs(vx) > kotlin.math.abs(vy) * 1.5f && kotlin.math.abs(vx) > 800f) {
                        stepLanguage(if (vx < 0) 1 else -1)
                        return true
                    }
                    return false
                }
            }
        )
        recyclerView.addOnItemTouchListener(
            object : RecyclerView.SimpleOnItemTouchListener() {
                override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                    flingDetector.onTouchEvent(e)
                    return false
                }
            }
        )
        view.findViewById<View>(R.id.learned_words_swipe_area)?.setOnTouchListener { v, e ->
            flingDetector.onTouchEvent(e)
            if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick()
            true
        }

        // The tabs give way to the filter (白い熊, 2026-12-17): the share bar and the language token.
        tabLayout.visibility = View.GONE
        val bar = FilterBar(requireContext(), "learned_words") { applyFilter() }
        filterBar = bar
        (tabLayout.parent as ViewGroup).let { parent ->
            val at = parent.indexOfChild(tabLayout)
            val tabsHost = android.widget.FrameLayout(requireContext())
            languageTabs = tabsHost
            parent.addView(tabsHost, at + 1)
            parent.addView(bar.head, at + 2)
            parent.addView(bar.panel, at + 3)
        }

        requireActivity().addMenuProvider(
            object : MenuProvider {
                override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                    menuInflater.inflate(R.menu.menu_learned_words, menu)
                    MenuPills.decorate(requireContext(), menu)
                }

                override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                    if (menuItem.itemId == R.id.action_unfold_letters || menuItem.itemId == R.id.action_fold_letters) {
                        adapter.setAllOpen(menuItem.itemId == R.id.action_unfold_letters)
                        return true
                    }
                    if (menuItem.itemId == R.id.action_delete_all) {
                        showDeleteAllConfirmation()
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
                launch {
                    viewModel.uiState.collect { state ->
                        loadingView.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                        if (!state.isLoading) {
                            lastState = state
                            showLanguages(state)
                            filterBar?.setSpec(spec(state))
                            applyFilter()
                        }
                    }
                }

                launch {
                    viewModel.events.collect { event ->
                        eventHandler.handle(event)
                    }
                }
            }
        }
    }

    /** The language tabs: one per language that has words, the one last chosen (or the first) selected. */
    private fun showLanguages(state: LearnedWordsUiState) {
        val host = languageTabs ?: return
        val counts = state.allRows.groupingBy { it.languageTag }.eachCount()
        val tags = state.tabs.map { it.tag }
        if (language !in tags) {
            language = com.urik.keyboard.chrome.TabRow.stored(requireContext(), LANGUAGE_PREF)?.takeIf { it in tags }
                ?: state.selectedTag ?: tags.firstOrNull()
        }
        host.removeAllViews()
        host.addView(
            com.urik.keyboard.chrome.TabRow.sub(
                requireContext(),
                state.tabs.mapIndexed { i, tab ->
                    com.urik.keyboard.chrome.TabRow.Tab(
                        tab.tag, tab.displayName, ChromeIcons.Icon.GLOBE, FilterBar.stateColor(i), counts[tab.tag] ?: 0
                    )
                },
                language
            ) { chooseLanguage(it) }
        )
    }

    private fun chooseLanguage(tag: String) {
        val state = lastState ?: return
        language = tag
        com.urik.keyboard.chrome.TabRow.store(requireContext(), LANGUAGE_PREF, tag)
        showLanguages(state)
        filterBar?.setSpec(spec(state))
        applyFilter()
    }

    /** A fling moves one language tab on (finger left) or back. */
    private fun stepLanguage(delta: Int) {
        val tags = lastState?.tabs?.map { it.tag } ?: return
        val next = tags.getOrNull(tags.indexOf(language) + delta) ?: return
        chooseLanguage(next)
    }

    private fun spec(state: LearnedWordsUiState): FilterBar.Spec {
        // The share bar shows where the words of this language come from — every word is one or the other.
        val rows = state.allRows.filter { it.languageTag == language }
        val states = listOf(
            FilterBar.Option(LEARNED, getString(R.string.filter_learned_typed), ChromeIcons.Icon.KEYBOARD, ChromeColors[ChromeRole.SEC_WORDS], rows.count { it.userDictId == null }),
            FilterBar.Option(REGISTERED, getString(R.string.filter_learned_registered), ChromeIcons.Icon.ADD, ChromeColors[ChromeRole.SEC_REACH], rows.count { it.userDictId != null })
        )
        val sort = FilterBar.Group(
            SORT, getString(R.string.filter_group_sort), ChromeIcons.Icon.LIST, ChromeColors[ChromeRole.SEC_BASE],
            listOf(
                FilterBar.Option(AZ, getString(R.string.filter_sort_az), ChromeIcons.Icon.DOWN, ChromeColors[ChromeRole.SEC_BASE]),
                FilterBar.Option(ZA, getString(R.string.filter_sort_za), ChromeIcons.Icon.UP, ChromeColors[ChromeRole.SEC_BASE])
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
        var rows = state.allRows.filter { row ->
            row.languageTag == language &&
                when (sel.state) {
                    REGISTERED -> row.userDictId != null
                    LEARNED -> row.userDictId == null
                    else -> true
                } &&
                (q.isEmpty() || row.word.lowercase().contains(q))
        }
        // One alphabet over everything shown (白い熊, 2026-12-22), in the chosen language's own order.
        val collator = java.text.Collator.getInstance(
            language?.let { java.util.Locale.forLanguageTag(it) } ?: java.util.Locale.ROOT
        )
        rows = rows.sortedWith(compareBy(collator) { it.word })
        if (sel.on(SORT) == ZA) rows = rows.reversed()
        bar.setCounts(rows.size, state.allRows.count { it.languageTag == language })
        val view = view ?: return
        val empty = rows.isEmpty()
        view.findViewById<View>(R.id.learned_words_list).visibility = if (empty) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.learned_words_empty).apply {
            visibility = if (empty) View.VISIBLE else View.GONE
            setTextColor(ChromeColors.note)
            setText(if (state.allRows.isEmpty()) R.string.learned_words_empty else R.string.filter_nothing_found)
        }
        adapter.submit(rows, letterOf = { it.word }, allOpen = q.isNotEmpty())
    }

    private fun showDeleteAllConfirmation() {
        AlertDialog
            .Builder(requireContext())
            .setTitle(resources.getString(R.string.learned_words_delete_all))
            .setMessage(resources.getString(R.string.learned_words_delete_all_confirm))
            .setPositiveButton(android.R.string.ok) { _, _ -> viewModel.deleteAllWords() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
            .also { Pills.destructive(it) }
    }

    private companion object {
        /** The key the open letters of this page are kept under. */
        const val LETTERS_PAGE = "letters_learned_words"
        const val WORD = "word"
        const val MARK = "mark"
        const val LANGUAGE_PREF = "word_lists_language"
        const val REGISTERED = "registered"
        const val LEARNED = "learned"
        const val SORT = "sort"
        const val AZ = "az"
        const val ZA = "za"
    }
}
