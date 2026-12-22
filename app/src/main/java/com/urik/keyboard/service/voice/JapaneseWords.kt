package com.urik.keyboard.service.voice

/**
 * A Japanese sentence cut into words a correction can take hold of — phrase units, the particle staying
 * with the word it follows: 「これも試してみます」 is これも / 試してみます.
 *
 * Japanese is written without spaces, and the keyboard's Japanese dictionary cannot find the words either:
 * it is a kana→kanji conversion list, with no plain-kana words and no grammar in it. What the writing
 * itself shows is where a content word begins — kanji, katakana, Latin letters or digits after hiragana —
 * and that is the rule here. Its limit is stated, not hidden: a stretch written in hiragana alone stays one
 * word, and a kanji compound stays whole. Both are what `split` and `merge` are for.
 *
 * No Android, no dictionary: every rule is a unit test.
 */
object JapaneseWords {
    private enum class Kind { HIRAGANA, KATAKANA, KANJI, LATIN, CLOSING, OPENING, OTHER }

    /** [text] — one stretch without spaces — as its words, in order; joined again they are [text]. */
    fun split(text: String): List<String> {
        if (text.length < 2) return listOfNotNull(text.takeIf { it.isNotEmpty() })
        val kinds = kindsOf(text)
        val out = ArrayList<String>()
        var start = 0
        for (i in 1 until text.length) {
            if (!beginsWord(text, kinds, start, i)) continue
            out.add(text.substring(start, i))
            start = i
        }
        out.add(text.substring(start))
        return out
    }

    /** Whether [text] is written in Japanese at all — kana or kanji in it. */
    fun isJapanese(text: String): Boolean = kindsOf(text).any {
        it == Kind.HIRAGANA || it == Kind.KATAKANA || it == Kind.KANJI
    }

    private fun beginsWord(text: String, kinds: List<Kind>, wordStart: Int, i: Int): Boolean {
        val before = kinds[i - 1]
        val here = kinds[i]
        // Punctuation closes the word before it, and nothing begins with it.
        if (here == Kind.CLOSING) return false
        // … but a particle after a closing quotation belongs to it: 「行く」と.
        if (before == Kind.CLOSING) return !(text[i - 1] in CLOSING_BRACKETS && here == Kind.HIRAGANA)
        // A quotation opens a word of its own, and stays with what it opens.
        if (here == Kind.OPENING) return before != Kind.OPENING
        if (before == Kind.OPENING) return false
        // を is never anything but the particle.
        if (text[i - 1] == 'を') return true
        val content = here == Kind.KANJI || here == Kind.KATAKANA || here == Kind.LATIN
        if (before == Kind.HIRAGANA && content) {
            val run = i - firstOfRun(kinds, i - 1)
            // お and ご at the head of a word are its own polite prefix: お願い, ご飯.
            if (run == 1 && i - 1 == wordStart && text[i - 1] in PREFIXES) return false
            // One kana between two kanji belongs to the word (取り扱い, 申し込み) unless it is a particle.
            if (run == 1 && here == Kind.KANJI && i >= 2 && kinds[i - 2] == Kind.KANJI) {
                return text[i - 1] in PARTICLES
            }
            return true
        }
        // Latin letters and digits stand apart from kanji and katakana (3rd / 試合), not from kana (3つ).
        if (before == Kind.LATIN && (here == Kind.KANJI || here == Kind.KATAKANA)) return true
        if ((before == Kind.KANJI || before == Kind.KATAKANA) && here == Kind.LATIN) return true
        return false
    }

    private fun firstOfRun(kinds: List<Kind>, at: Int): Int {
        var first = at
        while (first > 0 && kinds[first - 1] == kinds[at]) first--
        return first
    }

    /** The kind of every character; the long-vowel mark and the repeat marks take the kind before them. */
    private fun kindsOf(text: String): List<Kind> {
        val out = ArrayList<Kind>(text.length)
        for (c in text) {
            val kind = when {
                c == 'ー' || c == 'ゝ' || c == 'ゞ' || c == 'ヽ' || c == 'ヾ' -> out.lastOrNull() ?: Kind.KATAKANA
                c in '\u3041'..'\u309F' -> Kind.HIRAGANA
                c in '\u30A0'..'\u30FF' || c in '\uFF66'..'\uFF9F' -> Kind.KATAKANA
                c in '\u4E00'..'\u9FFF' || c in '\u3400'..'\u4DBF' || c == '々' || c == '〆' -> Kind.KANJI
                c.isLetterOrDigit() -> Kind.LATIN
                c in OPENINGS -> Kind.OPENING
                c in CLOSINGS -> Kind.CLOSING
                else -> Kind.OTHER
            }
            out.add(kind)
        }
        return out
    }

    private const val PREFIXES = "おご"
    private const val PARTICLES = "のはがをにでともへやか"
    private const val OPENINGS = "「『（(［[【〈《"
    private const val CLOSING_BRACKETS = "」』）)］]】〉》"
    private const val CLOSINGS = "、。，．！？!?,.…‥」』）)］]】〉》・：；:;"
}
