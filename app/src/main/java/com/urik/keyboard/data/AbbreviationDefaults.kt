package com.urik.keyboard.data

/**
 * The starter set of abbreviations written with punctuation — "i.e.", "např." — which no dictionary holds,
 * because a period ends a word (白い熊, 2026-12-10). They are offered, at a modest rank, when the letters
 * alone are typed ("ie", "napr"); the first one chosen moves into the user dictionary and ranks like any
 * entry of 白い熊's own from then on.
 */
object AbbreviationDefaults {
    private val sets: Map<String, List<String>> = mapOf(
        "en" to listOf(
            "i.e.", "e.g.", "a.m.", "p.m.", "etc.", "vs.", "approx.", "incl.", "excl.", "no.", "cf.", "ca.",
            "a.k.a.", "P.S.", "U.S.", "U.K.", "Ph.D.", "w/o", "n/a"
        ),
        "cs" to listOf(
            "tj.", "tzn.", "např.", "atd.", "apod.", "atp.", "popř.", "resp.", "př.", "mj.", "tzv.", "cca.",
            "č.", "str.", "viz.", "ap.", "aj.", "kupř.", "event.", "s.r.o.", "a.s.", "P.S.", "n.l."
        )
    )

    fun forLanguage(languageTag: String): List<String> = sets[languageTag].orEmpty()

    fun contains(languageTag: String, word: String): Boolean = word in forLanguage(languageTag)
}
