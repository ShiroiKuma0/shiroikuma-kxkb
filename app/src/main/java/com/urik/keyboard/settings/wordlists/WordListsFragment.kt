package com.urik.keyboard.settings.wordlists

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.TabRow
import com.urik.keyboard.settings.learnedwords.LearnedWordsFragment
import com.urik.keyboard.settings.wordpairs.WordPairsFragment

/**
 * One screen for what the keyboard has learned from your typing (白い熊, 2026-12-22): the tabs "Learned
 * words" and "Word pairs" at the top, each with its own row of language tabs beneath. The tab last shown
 * is remembered; a caller may ask for one of the two.
 */
class WordListsFragment : Fragment() {
    private lateinit var tabHost: FrameLayout

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        tabHost = FrameLayout(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(tabHost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(
                FrameLayout(context).apply { id = R.id.word_lists_container },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            )
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val asked = arguments?.getString(ARG_TAB).also { arguments?.remove(ARG_TAB) }
        val tab = asked ?: TabRow.stored(requireContext(), PREF) ?: TAB_WORDS
        show(tab, replace = savedInstanceState == null || asked != null)
    }

    private fun show(tab: String, replace: Boolean) {
        val context = requireContext()
        TabRow.store(context, PREF, tab)
        tabHost.removeAllViews()
        tabHost.addView(
            TabRow.top(
                context,
                listOf(
                    TabRow.Tab(
                        TAB_WORDS, getString(R.string.learned_words_title), ChromeIcons.Icon.SPARK,
                        ChromeColors[ChromeRole.SEC_WORDS]
                    ),
                    TabRow.Tab(
                        TAB_PAIRS, getString(R.string.word_pairs_title), ChromeIcons.Icon.BRANCH,
                        ChromeColors[ChromeRole.SEC_REACH]
                    )
                ),
                tab
            ) { show(it, replace = true) }
        )
        if (replace) {
            childFragmentManager.beginTransaction()
                .replace(R.id.word_lists_container, if (tab == TAB_PAIRS) WordPairsFragment() else LearnedWordsFragment())
                .commit()
        }
    }

    companion object {
        const val TAB_WORDS = "words"
        const val TAB_PAIRS = "pairs"
        private const val ARG_TAB = "tab"
        private const val PREF = "word_lists"

        fun newInstance(tab: String? = null) = WordListsFragment().apply {
            arguments = Bundle().apply { tab?.let { putString(ARG_TAB, it) } }
        }
    }
}
