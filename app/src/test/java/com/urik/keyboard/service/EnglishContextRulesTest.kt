package com.urik.keyboard.service

import org.junit.Assert.assertTrue
import org.junit.Test

/** The rule table must never argue with itself: one previous word may not pull two rivals both ways. */
class EnglishContextRulesTest {
    @Test
    fun `no two rules contradict each other`() {
        val rules = EnglishContextRules.allRules()
        val clashes = mutableListOf<String>()
        for ((i, a) in rules.withIndex()) {
            for (b in rules.drop(i + 1)) {
                if (a.prefer == b.prefer) continue
                // Both could be asked about the same pair of rivals, in either direction.
                val sameContest = (a.prefer in b.over || b.over.any { it in a.over }) &&
                    (b.prefer in a.over || a.over.any { it in b.over })
                if (!sameContest) continue
                val shared = a.after intersect b.after
                if (shared.isNotEmpty()) clashes += "${a.prefer} / ${b.prefer} after $shared"
            }
        }
        assertTrue("Contradicting rules:\n" + clashes.joinToString("\n"), clashes.isEmpty())
    }

    @Test
    fun `a rule never prefers a word over itself`() {
        assertTrue(EnglishContextRules.allRules().none { it.prefer in it.over })
    }
}
