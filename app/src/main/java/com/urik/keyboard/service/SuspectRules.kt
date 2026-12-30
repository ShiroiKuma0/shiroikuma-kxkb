package com.urik.keyboard.service

/**
 * When does the word that FOLLOWS show that the word before it was the wrong one of its same-tap rivals
 * (白い熊, 2026-12-26)? "it the" is hardly ever meant, "in the" is. English only, and deliberately short: a
 * false alarm costs more than a missed one, because an alarm that is often wrong is soon ignored.
 *
 * The word before has a say too: "give it the" is right, so a rule stays silent wherever
 * [EnglishContextRules] asks for the word that was typed, and after the words of its own [Rule.notAfter].
 */
object SuspectRules {
    class Rule(val wrong: String, val right: String, val before: Set<String>, val notAfter: Set<String> = emptySet())

    private fun words(list: String): Set<String> = list.trim().split(Regex("\\s+")).toSet()

    private val rules = listOf(
        Rule(
            "it", "in",
            before = words(
                """
                the my your our their his this these those which order fact front case general particular
                addition terms spite
                """
            ),
            notAfter = words(
                """
                is was isn't wasn't are were if when that because as do does did don't doesn't didn't will would
                can could should shall must may might what's that's who's bring brings brought teach taught offer
                offered lend lent hand handed cost costs owe owes and or but than be been being
                """
            )
        ),
        Rule(
            "in", "it",
            before = words(
                """
                is was isn't wasn't has hasn't had will won't would can can't could couldn't should shouldn't
                doesn't didn't does did may might must seems seemed looks looked works worked makes takes took
                goes needs became becomes happens happened sounds feels says anyway
                """
            ),
            notAfter = words(
                """
                got get gets getting go goes going went gone come comes came coming let put puts be we're i'm
                he's she's they're you're it's fit fits log logged move moved believe believed
                """
            )
        ),
        Rule(
            "its", "it's",
            before = words(
                """
                a an the not been just so always never also really because going gonna my your his her our their
                fine ok okay here there possible impossible true supposed worth in on at for from with that what
                how why where when if about called
                """
            )
        ),
        Rule(
            "it's", "its",
            before = words(
                """
                own name contents content value size users members owner parent children position height width
                color colour purpose origin predecessor successor counterpart surroundings
                """
            )
        ),
        Rule(
            "me", "we",
            before = words("are have will can can't don't didn't should could would need want know think must"),
            notAfter = words("and or of like than him her them you all what how where when why who that")
        )
    )

    fun allRules(): List<Rule> = rules

    /**
     * The one of [rivals] that [next] calls for instead of [word], or null when nothing is suspicious.
     * [context] is what stood before [word]; all words lower-cased with a straight apostrophe.
     */
    fun suspect(
        word: String,
        next: String,
        context: ContextPeerRanker.WordContext?,
        rivals: Collection<String>
    ): String? {
        val rule = rules.firstOrNull { it.wrong == word && next in it.before && it.right in rivals } ?: return null
        if (context == null || supports(word, rule.right, context)) return null
        if (context.previousWord != null && context.previousWord in rule.notAfter) return null
        return rule.right
    }

    /** Does the word before ask for [word] rather than [rival]? A sentence start does not count: "It the". */
    fun supports(word: String, rival: String, context: ContextPeerRanker.WordContext?): Boolean =
        context != null && !context.sentenceStart &&
            EnglishContextRules.preferred(context, rival, listOf(word, rival)) == word
}
