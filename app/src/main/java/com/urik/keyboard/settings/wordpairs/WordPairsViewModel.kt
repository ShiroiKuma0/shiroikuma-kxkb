package com.urik.keyboard.settings.wordpairs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.urik.keyboard.data.WordFrequencyRepository
import com.urik.keyboard.data.database.UserWordBigram
import com.urik.keyboard.settings.SettingsRepository
import com.urik.keyboard.utils.LanguageDisplayNames
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** One language of the Word pairs page. */
data class PairLanguage(val tag: String, val displayName: String)

data class WordPairsUiState(
    val languages: List<PairLanguage> = emptyList(),
    val pairs: List<UserWordBigram> = emptyList(),
    val isLoading: Boolean = true
)

/**
 * The pairs of words the keyboard has seen typed one after the other (白い熊, 2026-12-22). A pair typed
 * twice decides between words that share their taps on a cluster board and fills the next-word row, so a
 * pair stored by mistake — "give we", from the days before the context rules — keeps coming back. This
 * page shows every pair with its count and lets each be corrected or forgotten.
 */
@HiltViewModel
class WordPairsViewModel
@Inject
constructor(
    private val wordFrequencyRepository: WordFrequencyRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(WordPairsUiState())
    val uiState: StateFlow<WordPairsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val pairs = try {
                wordFrequencyRepository.allPairs()
            } catch (e: Exception) {
                emptyList()
            }
            val active = settingsRepository.settings.first().activeLanguages
            val tags = (active.filter { tag -> pairs.any { it.languageTag == tag } } +
                pairs.map { it.languageTag }.filterNot { it in active }.sorted()).distinct()
            _uiState.value = WordPairsUiState(
                languages = tags.map { PairLanguage(it, LanguageDisplayNames.nativeName(it)) },
                pairs = pairs,
                isLoading = false
            )
        }
    }

    fun delete(pair: UserWordBigram) = delete(listOf(pair))

    fun delete(pairs: List<UserWordBigram>) {
        viewModelScope.launch {
            try {
                pairs.forEach { wordFrequencyRepository.deletePair(it) }
            } catch (_: Exception) {
                // The list is read again below and shows what is really left.
            }
            load()
        }
    }

    fun save(pair: UserWordBigram, wordA: String, wordB: String, count: Int) {
        viewModelScope.launch {
            try {
                wordFrequencyRepository.savePair(pair, wordA, wordB, count)
            } catch (_: Exception) {
                // As above.
            }
            load()
        }
    }
}
