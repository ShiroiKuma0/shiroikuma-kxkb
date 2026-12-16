package com.urik.keyboard.settings.userdictionary

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.FilterBar
import com.urik.keyboard.data.database.UserDictionaryKind
import java.text.Collator
import java.util.Locale
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * The User Dictionary editor: every entry (words, shortcuts, Japanese reading→kanji) across all languages,
 * with add (the bottom button), edit (tap a row) and delete (the trailing button). Entries are offered first
 * as you type in the matching language — see the suggestion path's user-dictionary query.
 */
@AndroidEntryPoint
class UserDictionaryFragment : Fragment() {
    private lateinit var viewModel: UserDictionaryViewModel
    private lateinit var adapter: UserDictionaryAdapter
    private var filterBar: FilterBar? = null
    private var entries: List<UserDictionaryRow> = emptyList()
    private var languages: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[UserDictionaryViewModel::class.java]
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_user_dictionary, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val recyclerView = view.findViewById<RecyclerView>(R.id.user_dictionary_list)
        val emptyView = view.findViewById<TextView>(R.id.user_dictionary_empty)
        val loadingView = view.findViewById<ProgressBar>(R.id.user_dictionary_loading)
        val addButton = view.findViewById<View>(R.id.user_dictionary_add_button)

        adapter = UserDictionaryAdapter(
            onRowClick = { row -> showEntryDialog(row) },
            onDeleteClick = { row -> viewModel.delete(row) }
        )
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

        addButton.setOnClickListener { showEntryDialog(null) }

        val bar = FilterBar(requireContext(), "user_dictionary") { applyFilter() }
        filterBar = bar
        (view as ViewGroup).addView(bar.head, 0)
        view.addView(bar.panel, 1)

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    loadingView.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    if (!state.isLoading) {
                        entries = state.entries
                        languages = (viewModel.availableLanguages() + entries.map { it.languageTag }.sorted()).distinct()
                        bar.setSpec(spec())
                        applyFilter()
                    }
                }
            }
        }
    }

    private fun spec(): FilterBar.Spec {
        val counts = entries.groupingBy { it.languageTag }.eachCount()
        val states = languages.mapIndexed { i, tag ->
            FilterBar.Option(tag, nativeName(tag), ChromeIcons.Icon.GLOBE, FilterBar.stateColor(i), counts[tag] ?: 0)
        }
        fun kind(k: UserDictionaryKind, label: Int, icon: ChromeIcons.Icon, role: ChromeRole) =
            FilterBar.Option(k.tag, getString(label), icon, ChromeColors[role], entries.count { it.kind == k })
        val kinds = FilterBar.Group(
            KIND, getString(R.string.filter_group_kind), ChromeIcons.Icon.LAYERS, ChromeColors[ChromeRole.SEC_WORDS],
            listOf(
                kind(UserDictionaryKind.WORD, R.string.filter_kind_words, ChromeIcons.Icon.TEXT, ChromeRole.SEC_WORDS),
                kind(UserDictionaryKind.SHORTCUT, R.string.filter_kind_shortcuts, ChromeIcons.Icon.SPARK, ChromeRole.SEC_REACH),
                kind(UserDictionaryKind.JAPANESE, R.string.filter_kind_readings, ChromeIcons.Icon.BOOK, ChromeRole.SEC_FLASH)
            )
        )
        val sort = FilterBar.Group(
            SORT, getString(R.string.filter_group_sort), ChromeIcons.Icon.LIST, ChromeColors[ChromeRole.SEC_BASE],
            listOf(
                FilterBar.Option(BY_LANGUAGE, getString(R.string.filter_sort_language), ChromeIcons.Icon.GLOBE, ChromeColors[ChromeRole.SEC_BASE]),
                FilterBar.Option(AZ, getString(R.string.filter_sort_az), ChromeIcons.Icon.DOWN, ChromeColors[ChromeRole.SEC_BASE]),
                FilterBar.Option(MOST_USED, getString(R.string.filter_sort_most_used), ChromeIcons.Icon.STAR, ChromeColors[ChromeRole.SEC_BASE])
            ),
            sort = true, defaultKey = BY_LANGUAGE, explain = R.string.filter_explain_sort
        )
        return FilterBar.Spec(states, listOf(kinds, sort), defaultPins = listOf("$KIND:word", "$KIND:shortcut"))
    }

    private fun applyFilter() {
        val bar = filterBar ?: return
        val sel = bar.selection
        val q = sel.query.trim().lowercase()
        val kind = sel.on(KIND)
        var rows = entries.filter { row ->
            (sel.state == null || row.languageTag == sel.state) &&
                (kind == null || row.kind.tag == kind) &&
                (q.isEmpty() || row.value.lowercase().contains(q) || row.matchKey.lowercase().contains(q))
        }
        val collator = Collator.getInstance(Locale.forLanguageTag(sel.state ?: Locale.getDefault().toLanguageTag()))
        rows = when (sel.on(SORT)) {
            AZ -> rows.sortedWith(compareBy(collator) { it.value })
            MOST_USED -> rows.sortedWith(compareByDescending<UserDictionaryRow> { it.frequency }.thenBy(collator) { it.value })
            else -> rows
        }
        bar.setCounts(rows.size, entries.size)
        val view = view ?: return
        val empty = rows.isEmpty()
        view.findViewById<View>(R.id.user_dictionary_list).visibility = if (empty) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.user_dictionary_empty).apply {
            visibility = if (empty) View.VISIBLE else View.GONE
            setText(if (entries.isEmpty()) R.string.user_dictionary_empty else R.string.filter_nothing_found)
        }
        adapter.submitList(rows)
    }

    /** The language's own native name, as the space bar shows it. */
    private fun nativeName(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        val native = locale.getDisplayLanguage(locale).ifEmpty { tag }
        return native.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadEntries()
    }

    private fun showEntryDialog(existing: UserDictionaryRow?) {
        viewLifecycleOwner.lifecycleScope.launch {
            val languages = viewModel.availableLanguages()
            val default = existing?.languageTag ?: viewModel.defaultLanguage()
            UserDictionaryEntryDialog.show(
                context = requireContext(),
                languages = languages,
                defaultLanguage = default,
                existing = existing
            ) { id, languageTag, kind, matchKey, value ->
                if (id == null) {
                    viewModel.saveNew(languageTag, kind, matchKey, value)
                } else {
                    viewModel.saveEdit(id, languageTag, matchKey, value)
                }
            }
        }
    }

    private companion object {
        const val KIND = "kind"
        const val SORT = "sort"
        const val BY_LANGUAGE = "language"
        const val AZ = "az"
        const val MOST_USED = "most_used"
    }
}
