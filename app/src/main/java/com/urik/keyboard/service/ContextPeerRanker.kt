package com.urik.keyboard.service

/**
 * The word BEFORE decides between words that share their taps (白い熊, 2026-12-19: "Show me" offered "we").
 *
 * On a cluster board "me" and "we" are the same two taps, as are "do"/"go", "an"/"at", "it"/"in"/"on",
 * "of"/"if"/"or", "to"/"no" and some hundred and fifty more groups of common English words. The bar ranked
 * them by own usage and dictionary frequency alone — numbers that know nothing of the sentence — so two
 * words typed equally often stood in one fixed order whatever came before them.
 *
 * This re-orders ONLY the words the taps spell in full (the peers), and only on evidence:
 *  1. **Own pairs.** A pair typed at least [MIN_PAIR_COUNT] times ("show me") puts its word first after
 *     that previous word. Works in every language, and overrides the rules below (白い熊: an own pair wins
 *     from the second time it is typed).
 *  2. **Shipped rules** ([EnglishContextRules]), English only: closed, hand-written preferences keyed on the
 *     previous word or on the start of a sentence.
 * Without either, the order stands — Space commits the leading word, so a flip made on a guess costs a
 * correction.
 *
 * Held above all of it, exactly as in [SpellCheckManager]'s own hold-back rule: the strongly preferred
 * forms (confidence above 1.0), the user dictionary, and the typed lead of a flat board. Predictions the
 * taps merely begin are never touched.
 */
object ContextPeerRanker {
    /**
     * What stands before the word being typed. [previousWord] is lower-cased with a straight apostrophe and
     * set only when the word follows it directly; [pairKey] is what own pairs are stored under for this
     * place — the previous word, or the word with its mark when punctuation stands between
     * ([PairBoundary]). [wordBefore] is the word before [previousWord], set only when the two stand side
     * by side in one clause ("goal is"); the two-word rules of [EnglishContextRules] read it.
     */
    data class WordContext(
        val previousWord: String?,
        val sentenceStart: Boolean,
        val pairKey: String? = null,
        val wordBefore: String? = null
    )

    /** A pair must have been typed this often before it decides — once may have been a slip. */
    const val MIN_PAIR_COUNT = 2

    private const val LEAD_STEP = 1e-6
    private const val SENTENCE_END = ".!?…"

    /**
     * Read the context off the text before the cursor, [composing] being the word in progress that still
     * ends it. Null when nothing can be said — a number, an opening bracket or a quote stands before the
     * word, or the word is glued to the text before it — so that neither a pair nor a rule fires on a guess.
     * After a sentence end the rules see a sentence start; after a comma, a colon or a dash only own pairs
     * speak.
     */
    fun contextOf(textBeforeCursor: String, composing: String): WordContext? {
        val before =
            if (composing.isNotEmpty() && textBeforeCursor.endsWith(composing, ignoreCase = true)) {
                textBeforeCursor.dropLast(composing.length)
            } else {
                textBeforeCursor
            }
        val line = before.substringAfterLast('\n')
        if (line.isBlank()) return WordContext(null, sentenceStart = true)
        // No space or mark between the text and this word: the word is being continued, not started.
        if (line.last().isLetterOrDigit()) return null
        return when (val boundary = PairBoundary.of(line)) {
            is PairBoundary.Boundary.After -> {
                val mark = boundary.mark
                when {
                    mark == null ->
                        if (boundary.word.any { it.isDigit() }) {
                            null
                        } else {
                            WordContext(boundary.word, false, boundary.key, wordBefore(line))
                        }
                    mark in SENTENCE_END -> WordContext(null, sentenceStart = true, pairKey = boundary.key)
                    else -> WordContext(null, sentenceStart = false, pairKey = boundary.key)
                }
            }
            else -> null
        }
    }

    /** The word two back in [line], which ends "… <word before> <previous word> " — null across any mark. */
    private fun wordBefore(line: String): String? {
        val rest = line.trimEnd().dropLastWhile(PairBoundary::isWordChar)
        if (rest.isEmpty() || !rest.last().isWhitespace()) return null
        val boundary = PairBoundary.of(rest) as? PairBoundary.Boundary.After ?: return null
        return boundary.word.takeIf { boundary.mark == null && it.none(Char::isDigit) }
    }

    /**
     * "it's" or "its", "we're" or "were": the taps are the same, so the place decides (白い熊, 2026-12-26 —
     * until then the contraction always led). Asked in this order: what 白い熊 corrected here
     * ([corrections], wrong → right, lower-cased), the English rules, own pairs — the bare word must have
     * been typed here at least [MIN_PAIR_COUNT] times and more often than the contraction. When nothing
     * speaks the contraction keeps the lead. Rules come before pairs here because the pairs stored while the
     * contraction always led are mostly its own.
     */
    fun rankContractions(
        suggestions: List<SpellingSuggestion>,
        context: WordContext?,
        languageCode: String,
        pairCounts: Map<String, Int>,
        corrections: List<Pair<String, String>>
    ): List<SpellingSuggestion> {
        if (context == null) return suggestions
        val at = suggestions.indexOfFirst { it.source == "contraction" }
        if (at < 0) return suggestions
        val contraction = suggestions[at]
        val full = contraction.word.lowercase()
        val bareWord = full.replace("'", "")
        val bareAt = suggestions.indexOfFirst { it.word.lowercase() == bareWord }
        if (bareAt < 0 || bareAt < at) return suggestions
        val corrected = corrections.firstOrNull { (w, r) -> setOf(w, r) == setOf(full, bareWord) }?.second
        val ruled = if (languageCode == "en" && corrected == null) {
            EnglishContextRules.preferred(context, full, listOf(full, bareWord))
        } else {
            null
        }
        val bareCount = pairCounts[bareWord] ?: 0
        val bareLeads = when {
            corrected != null -> corrected == bareWord
            ruled != null -> ruled == bareWord
            else -> bareCount >= MIN_PAIR_COUNT && bareCount > (pairCounts[full] ?: 0)
        }
        if (!bareLeads) return suggestions
        val result = suggestions.toMutableList()
        result.removeAt(bareAt)
        result.add(at, suggestions[bareAt].copy(confidence = contraction.confidence + LEAD_STEP))
        return result
    }

    private fun letterCount(word: String) = word.count { it != '\'' && it != '\u2019' }

    /**
     * A peer is a word the taps spell in full: undecided, as long as the taps, and — [spellsTaps] — with
     * every letter on the key that was tapped for it. The last test matters: the bar also carries
     * corrections reached by edit distance, as long as the taps but NOT spelled by them ("what" beside
     * "kept"), and an own pair once promoted such a word over the one actually typed ("it what" for
     * "it kept", 白い熊, 2026-12-19).
     */
    private fun isPeer(suggestion: SpellingSuggestion, taps: Int, spellsTaps: (String) -> Boolean): Boolean =
        suggestion.confidence <= 1.0 &&
            suggestion.source != "userdict" &&
            suggestion.source != "typed" &&
            letterCount(suggestion.word) == taps &&
            suggestion.word.all { it.isLetter() } &&
            spellsTaps(suggestion.word)

    /** The words of [suggestions] that [taps] taps spell in full — the only ones context may re-order. */
    fun peerWords(suggestions: List<SpellingSuggestion>, taps: Int, spellsTaps: (String) -> Boolean): List<String> =
        suggestions.filter { isPeer(it, taps, spellsTaps) }.map { it.word.lowercase() }.distinct()

    /**
     * [suggestions] with the peer that [context] calls for moved to the head of the peers. [pairCounts] is
     * how often each peer (lower-cased) has been typed after the previous word; [spellsTaps] says whether
     * a word is what the taps spell on the board. The list comes back untouched when there is nothing to
     * decide.
     */
    fun rerank(
        suggestions: List<SpellingSuggestion>,
        taps: Int,
        context: WordContext?,
        languageCode: String,
        pairCounts: Map<String, Int>,
        spellsTaps: (String) -> Boolean
    ): List<SpellingSuggestion> {
        if (context == null || taps <= 0) return suggestions
        val peers = suggestions.filter { isPeer(it, taps, spellsTaps) }
        if (peers.size < 2) return suggestions
        val leader = peers.first()
        val words = peers.map { it.word.lowercase() }

        val byPair = peers
            .map { it to (pairCounts[it.word.lowercase()] ?: 0) }
            .filter { (_, count) -> count >= MIN_PAIR_COUNT }
            .maxByOrNull { (_, count) -> count }
            ?.first
        val winner = when {
            // An own pair settles it — also when it merely confirms the leader against a rule.
            byPair != null -> byPair
            languageCode == "en" ->
                EnglishContextRules.preferred(context, leader.word.lowercase(), words)
                    ?.let { preferred -> peers.first { it.word.lowercase() == preferred } }
            else -> null
        } ?: return suggestions
        if (winner === leader) return suggestions

        val promoted = winner.copy(confidence = leader.confidence + LEAD_STEP)
        val result = ArrayList<SpellingSuggestion>(suggestions.size)
        for (suggestion in suggestions) {
            if (suggestion === winner) continue
            if (suggestion === leader) result.add(promoted)
            result.add(suggestion)
        }
        return result
    }
}

/**
 * Where a word pair begins (白い熊, 2026-12-19). Pairs used to be stored for any two words committed one
 * after the other, whatever stood between them, so "… do it. What …" taught the keyboard "it → what" — a
 * pair nobody types — and that false pair then decided between same-tap words and filled the next-word
 * row after a plain "it".
 *
 * Now punctuation is part of the place: a word that follows another directly is stored under that word
 * ("it" → "now"), a word that follows across a mark under the word WITH its mark ("it." → "What",
 * "it," → "but"). So after "it" the row offers what follows "it" inside a sentence, and after "it." what
 * usually opens the next one. Across a new line, a bracket or a quotation mark alone no pair is kept at
 * all.
 */
object PairBoundary {
    sealed interface Boundary {
        /** The text could not be read (the field returns nothing): nothing is known. */
        data object Unknown : Boundary

        /** Start of a line, or only brackets and quotes before the word: no pair. */
        data object None : Boundary

        /** The word follows [word], directly or across [mark]. */
        data class After(val word: String, val mark: Char?) : Boundary {
            /** What the pair is stored under: "it", "it.", "it,". */
            val key: String get() = if (mark == null) word else "$word$mark"
        }
    }

    private const val MARKS = ".,!?…:;–—-"

    internal fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '\u2019'

    /** The boundary at the end of [textBefore], which must end right where the new word begins. */
    fun of(textBefore: String): Boundary {
        if (textBefore.isEmpty()) return Boundary.Unknown
        val line = textBefore.substringAfterLast('\n')
        val tail = line.takeLastWhile { !it.isLetterOrDigit() }
        val head = line.dropLast(tail.length)
        val word = head.takeLastWhile(::isWordChar).replace('\u2019', '\'').trim('\'').lowercase()
        if (word.isEmpty()) return Boundary.None
        if (tail.isBlank()) return Boundary.After(word, null)
        val mark = tail.firstOrNull { it in MARKS } ?: return Boundary.None
        return Boundary.After(word, if (mark == '—' || mark == '-') '–' else mark)
    }

    /**
     * The boundary before [word], which is still the last thing in [textBeforeCursor] — composing, or just
     * committed, perhaps already followed by the space or the mark that committed it.
     */
    fun before(textBeforeCursor: String, word: String): Boundary {
        if (textBeforeCursor.isEmpty()) return Boundary.Unknown
        val trimmed = textBeforeCursor.trimEnd { !isWordChar(it) && it != '\n' }
        if (trimmed.isEmpty() || trimmed.last() == '\n') return Boundary.None
        val rest =
            if (word.isNotEmpty() && trimmed.endsWith(word, ignoreCase = true)) {
                trimmed.dropLast(word.length)
            } else {
                trimmed.dropLastWhile(::isWordChar)
            }
        if (rest.isEmpty()) return Boundary.None
        // Still a letter before the word: it was not found whole, so say nothing rather than guess.
        if (isWordChar(rest.last())) return Boundary.Unknown
        return of(rest)
    }
}
