package com.urik.keyboard.service

object EnglishPronounCorrection {
    fun capitalize(lowercaseWord: String): String? = when (lowercaseWord.replace('\u2019', '\'')) {
        "i", "i'm", "i'll", "i've", "i'd" -> "I" + lowercaseWord.drop(1)
        else -> null
    }

    /**
     * A STORED word as it is to be read: counts and pairs are kept in lower case, but the English pronoun is
     * never shown as "i" (白い熊, 2026-12-30). A mark stored with the word ("i,") stays.
     */
    fun forDisplay(stored: String, languageTag: String): String {
        if (languageTag.substringBefore('-') != "en") return stored
        val core = stored.trimEnd { !it.isLetter() }
        return capitalize(core)?.plus(stored.drop(core.length)) ?: stored
    }
}
