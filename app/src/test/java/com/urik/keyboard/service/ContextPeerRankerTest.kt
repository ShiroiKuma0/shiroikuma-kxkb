package com.urik.keyboard.service

import com.urik.keyboard.service.ContextPeerRanker.WordContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * The word before decides between words that share their taps (白い熊, 2026-12-19: "Show me" offered
 * "we"). Own pairs first, from the second time a pair is typed; then the shipped English rules; without
 * either the order stands.
 */
class ContextPeerRankerTest {
    private fun bar(vararg words: String): List<SpellingSuggestion> =
        words.mapIndexed { index, word -> SpellingSuggestion(word, 0.99 - index * 0.01, 0, "cluster") }

    private fun lead(
        words: List<SpellingSuggestion>,
        taps: Int,
        before: String,
        pairs: Map<String, Int> = emptyMap(),
        language: String = "en"
    ): List<String> {
        val composing = "x".repeat(taps)
        val context = ContextPeerRanker.contextOf(before + composing, composing)
        return ContextPeerRanker.rerank(words, taps, context, language, pairs) { true }.map { it.word }
    }

    @Test
    fun `show me, not show we`() {
        assertEquals(listOf("me", "we", "week"), lead(bar("we", "me", "week"), 2, "Show "))
    }

    @Test
    fun `we leads at the start of a sentence and after a conjunction`() {
        assertEquals("we", lead(bar("me", "we"), 2, "").first())
        assertEquals("we", lead(bar("me", "we"), 2, "It was late. ").first())
        assertEquals("we", lead(bar("me", "we"), 2, "and when ").first())
    }

    @Test
    fun `the rules of the proposal`() {
        assertEquals("to", lead(bar("no", "to"), 2, "I want ").first())
        assertEquals("no", lead(bar("to", "no"), 2, "Oh ").first())
        assertEquals("of", lead(bar("if", "of", "or"), 2, "one ").first())
        assertEquals("if", lead(bar("of", "if", "or"), 2, "even ").first())
        assertEquals("than", lead(bar("that", "then", "than"), 4, "more ").first())
        assertEquals("am", lead(bar("em", "am"), 2, "I ").first())
        assertEquals("is", lead(bar("oh", "is"), 2, "it ").first())
        assertEquals("get", lead(bar("yet", "get"), 3, "to ").first())
        assertEquals("yet", lead(bar("get", "yet"), 3, "not ").first())
        assertEquals("go", lead(bar("do", "go"), 2, "Let's ").first())
        assertEquals("do", lead(bar("go", "do"), 2, "What ").first())
    }

    @Test
    fun `no rule and no pair leaves the order alone`() {
        val words = bar("we", "me")
        val context = ContextPeerRanker.contextOf("you know xx", "xx")
        assertSame(words, ContextPeerRanker.rerank(words, 2, context, "en", emptyMap()) { true })
    }

    @Test
    fun `an own pair typed twice beats the rule, typed once it does not`() {
        // The rule says "show me"; the pair says this user types "show we".
        assertEquals("we", lead(bar("me", "we"), 2, "show ", mapOf("we" to 2)).first())
        assertEquals("me", lead(bar("we", "me"), 2, "show ", mapOf("we" to 1)).first())
        // A pair confirming the leader keeps the rule from flipping it.
        assertEquals("we", lead(bar("we", "me"), 2, "show ", mapOf("we" to 3, "me" to 2)).first())
    }

    @Test
    fun `own pairs work in any language, the rules only in English`() {
        assertEquals("go", lead(bar("do", "go"), 2, "to ", mapOf("go" to 4), language = "cs").first())
        assertEquals("we", lead(bar("we", "me"), 2, "show ", language = "cs").first())
    }

    @Test
    fun `only the words the taps spell in full move`() {
        // "week" is a prediction, "I'm" a preferred form above 1.0, the user dictionary entry its own.
        val words = listOf(
            SpellingSuggestion("I'm", 1.05, 0, "preferred"),
            SpellingSuggestion("omw", 1.0, 0, "userdict"),
            SpellingSuggestion("we", 0.99, 0, "cluster"),
            SpellingSuggestion("week", 0.98, 0, "history"),
            SpellingSuggestion("me", 0.97, 0, "cluster")
        )
        val context = ContextPeerRanker.contextOf("Show xx", "xx")
        val ranked = ContextPeerRanker.rerank(words, 2, context, "en", emptyMap()) { true }
        assertEquals(listOf("I'm", "omw", "me", "we", "week"), ranked.map { it.word })
        // The promoted word outranks the old leader by confidence too, so a later sort keeps the order.
        assertEquals(ranked[2].confidence > ranked[3].confidence, true)
    }

    @Test
    fun `a correction the taps do not spell is no rival`() {
        // The taps spell "kept"; "what" is an edit-distance guess of the same length. A pair "it what",
        // typed often, must not put it first (白い熊, 2026-12-19: "it what" should be "it kept").
        val words = bar("kept", "what", "wept")
        val context = ContextPeerRanker.contextOf("it xxxx", "xxxx")
        val ranked = ContextPeerRanker.rerank(words, 4, context, "en", mapOf("what" to 40)) { it != "what" }
        assertSame(words, ranked)
        // Between the words the taps do spell, the pair still decides.
        val wept = ContextPeerRanker.rerank(words, 4, context, "en", mapOf("what" to 40, "wept" to 2)) { it != "what" }
        assertEquals(listOf("wept", "kept", "what"), wept.map { it.word })
    }

    @Test
    fun `a pair is stored under the word with its mark, never across a sentence end as a plain pair`() {
        fun key(text: String, word: String) =
            (PairBoundary.before(text, word) as? PairBoundary.Boundary.After)?.key
        // "do it. What": "it" follows "do", "What" follows "it." — and nothing follows a plain "it".
        assertEquals("do", key("do it", "it"))
        assertEquals("it.", key("do it. What", "What"))
        assertEquals("it.", key("do it. What ", "What"))
        assertEquals("it.", key("do it. What?", "what"))
        assertEquals("it,", key("do it, but", "but"))
        assertEquals("it–", key("do it — but", "but"))
        assertEquals("it?", key("like it?\u201D What", "What"))
        // The word in the field may differ from the committed one (centre letters, a correction).
        assertEquals("it.", key("do it. weut", "what"))
        // No pair across a new line, or across a bracket or a quotation mark alone.
        assertEquals(PairBoundary.Boundary.None, PairBoundary.before("do it.\nWhat", "What"))
        assertEquals(PairBoundary.Boundary.None, PairBoundary.before("see (what", "what"))
        assertEquals(PairBoundary.Boundary.None, PairBoundary.before("What", "What"))
        // An unreadable field says nothing, and the caller falls back to what it remembers.
        assertEquals(PairBoundary.Boundary.Unknown, PairBoundary.before("", "what"))
    }

    @Test
    fun `the next-word row is looked up under what stands before the cursor`() {
        fun key(text: String) = (PairBoundary.of(text) as? PairBoundary.Boundary.After)?.key
        assertEquals("do", key("do "))
        assertEquals("it", key("do it "))
        assertEquals("it.", key("do it. "))
        assertEquals("it.", key("do it."))
        assertEquals("it,", key("do it, "))
        assertNull(key("do it (\u201C"))
    }

    @Test
    fun `context is read off the text before the word`() {
        assertEquals(WordContext("show", false, "show", "please"), ContextPeerRanker.contextOf("Please Show wa", "wa"))
        assertEquals(WordContext("don't", false, "don't", "i"), ContextPeerRanker.contextOf("I don\u2019t wa", "wa"))
        assertEquals(WordContext(null, true), ContextPeerRanker.contextOf("wa", "wa"))
        assertEquals(WordContext(null, true), ContextPeerRanker.contextOf("Done.\nwa", "wa"))
        // A sentence end is a sentence start for the rules; own pairs are looked up under the marked word.
        assertEquals(WordContext(null, true, "really?"), ContextPeerRanker.contextOf("Really? wa", "wa"))
        assertEquals(WordContext(null, true, "left."), ContextPeerRanker.contextOf("He left.\u201D wa", "wa"))
        // After a comma no rule speaks, but an own pair may.
        assertEquals(WordContext(null, false, "well,"), ContextPeerRanker.contextOf("well, wa", "wa"))
        // Nothing can be said after a number, a bracket — or when the word is glued to the text.
        assertNull(ContextPeerRanker.contextOf("at 9 wa", "wa"))
        assertNull(ContextPeerRanker.contextOf("see (wa", "wa"))
        assertNull(ContextPeerRanker.contextOf("show wa", "xy"))
    }

    @Test
    fun `two words before decide where one cannot`() {
        // "is" alone goes with both; the word before it tells (白い熊, 2026-12-22: "The goal is no").
        assertEquals("to", lead(bar("no", "to"), 2, "The goal is ").first())
        assertEquals("to", lead(bar("no", "to"), 2, "My plan was ").first())
        assertEquals("to", lead(bar("no", "to"), 2, "the options are ").first())
        assertEquals("no", lead(bar("to", "no"), 2, "There is ").first())
        assertEquals("no", lead(bar("to", "no"), 2, "it was ").first())
        // Unknown subject: the order stands after "is", the one-word rule after "are".
        assertEquals("no", lead(bar("no", "to"), 2, "the cat is ").first())
        assertEquals("to", lead(bar("to", "no"), 2, "the cat is ").first())
        assertEquals("no", lead(bar("to", "no"), 2, "the cats are ").first())
        // A mark between the two words breaks the pair of words.
        assertEquals("no", lead(bar("no", "to"), 2, "the goal, is ").first())
    }

    @Test
    fun `give me`() {
        assertEquals("me", lead(bar("we", "me"), 2, "Give ").first())
    }
}
