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
    private lateinit var adapter: LearnedWordsAdapter
    private var filterBar: FilterBar? = null
    private var lastState: LearnedWordsUiState? = null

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

        adapter = LearnedWordsAdapter { row -> viewModel.deleteWord(row) }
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
                        filterBar?.stepState(if (vx < 0) 1 else -1)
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
            parent.addView(bar.head, at + 1)
            parent.addView(bar.panel, at + 2)
        }

        requireActivity().addMenuProvider(
            object : MenuProvider {
                override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                    menuInflater.inflate(R.menu.menu_learned_words, menu)
                    MenuPills.decorate(requireContext(), menu)
                }

                override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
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

    private fun spec(state: LearnedWordsUiState): FilterBar.Spec {
        val counts = state.allRows.groupingBy { it.languageTag }.eachCount()
        val states = state.tabs.mapIndexed { i, tab ->
            FilterBar.Option(tab.tag, tab.displayName, ChromeIcons.Icon.GLOBE, FilterBar.stateColor(i), counts[tab.tag] ?: 0)
        }
        val show = FilterBar.Group(
            SHOW, getString(R.string.filter_group_show_only), ChromeIcons.Icon.EYE, ChromeColors[ChromeRole.SEC_WORDS],
            listOf(
                FilterBar.Option(REGISTERED, getString(R.string.filter_learned_registered), ChromeIcons.Icon.ADD, ChromeColors[ChromeRole.SEC_REACH], state.allRows.count { it.userDictId != null }),
                FilterBar.Option(LEARNED, getString(R.string.filter_learned_typed), ChromeIcons.Icon.KEYBOARD, ChromeColors[ChromeRole.SEC_WORDS], state.allRows.count { it.userDictId == null })
            )
        )
        val sort = FilterBar.Group(
            SORT, getString(R.string.filter_group_sort), ChromeIcons.Icon.LIST, ChromeColors[ChromeRole.SEC_BASE],
            listOf(
                FilterBar.Option(AZ, getString(R.string.filter_sort_az), ChromeIcons.Icon.DOWN, ChromeColors[ChromeRole.SEC_BASE]),
                FilterBar.Option(ZA, getString(R.string.filter_sort_za), ChromeIcons.Icon.UP, ChromeColors[ChromeRole.SEC_BASE])
            ),
            sort = true, defaultKey = AZ, explain = R.string.filter_explain_sort
        )
        return FilterBar.Spec(states, listOf(show, sort))
    }

    private fun applyFilter() {
        val state = lastState ?: return
        val bar = filterBar ?: return
        val sel = bar.selection
        val q = sel.query.trim().lowercase()
        var rows = state.allRows.filter { row ->
            (sel.state == null || row.languageTag == sel.state) &&
                when (sel.on(SHOW)) {
                    REGISTERED -> row.userDictId != null
                    LEARNED -> row.userDictId == null
                    else -> true
                } &&
                (q.isEmpty() || row.word.lowercase().contains(q))
        }
        if (sel.on(SORT) == ZA) rows = rows.reversed()
        bar.setCounts(rows.size, state.allRows.size)
        val view = view ?: return
        val empty = rows.isEmpty()
        view.findViewById<View>(R.id.learned_words_list).visibility = if (empty) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.learned_words_empty).apply {
            visibility = if (empty) View.VISIBLE else View.GONE
            setText(if (state.allRows.isEmpty()) R.string.learned_words_empty else R.string.filter_nothing_found)
        }
        adapter.submitList(rows)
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
        const val SHOW = "show"
        const val REGISTERED = "registered"
        const val LEARNED = "learned"
        const val SORT = "sort"
        const val AZ = "az"
        const val ZA = "za"
    }
}
