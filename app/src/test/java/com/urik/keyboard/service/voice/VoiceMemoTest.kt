package com.urik.keyboard.service.voice

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The contract's word operations (`voice_correct`, `voice_accept`) on a memo, without engine or disk. */
@RunWith(RobolectricTestRunner::class)
class VoiceMemoTest {
    private fun heard(text: String, suspect: String = VoiceMemo.MARK_NONE, recognized: String = text) =
        VoiceMemo.Heard(text, recognized, 0.9f, suspect, emptyList(), replaced = recognized != text)

    private fun memo(language: String = "en", vararg words: VoiceMemo.Heard): VoiceMemo {
        val memo = VoiceMemo("u1", "memo.wav", language, "/x/memo.wav", 10, 20, "abc", 0)
        memo.cuts.add(VoiceMemo.Piece(1000, 5000))
        memo.planned = true
        memo.addCut(0, words.toList())
        memo.state = VoiceMemo.State.DONE
        return memo
    }

    private fun assertOrdered(memo: VoiceMemo) {
        var last = Long.MIN_VALUE
        for (w in memo.words) {
            assertTrue("start before end", w.startMs <= w.endMs)
            assertTrue("no overlap", w.startMs >= last)
            last = w.endMs
        }
    }

    @Test
    fun `words are spread through the piece by their lengths`() {
        val m = memo("en", heard("ab"), heard("abcdef"))
        assertEquals(1000, m.words[0].startMs)
        assertEquals(2000, m.words[0].endMs)
        assertEquals(2000, m.words[1].startMs)
        assertEquals(5000, m.words[1].endMs)
        assertEquals(VoiceMemo.TIMING_ESTIMATED, m.words[0].timing)
        assertEquals("ab abcdef", m.text())
    }

    @Test
    fun `phrase marks make the pieces, and a missing mark is filled from its neighbours`() {
        val m = VoiceMemo("u2", "m.wav", "en", null, 0, 0, "h", 0)
        m.cuts.add(VoiceMemo.Piece(10_000, 20_000))
        m.planned = true
        fun h(text: String, phrase: Int) =
            VoiceMemo.Heard(text, text, null, VoiceMemo.MARK_NONE, emptyList(), false, phrase)
        m.addCut(0, listOf(h("one", 0), h("two", 0), h("three", 1), h("four", 2)), listOf(0 to 3400, 3400 to -1, 7000 to -1))
        assertEquals(3, m.pieces.size)
        assertEquals(listOf(10_000L, 13_400L, 17_000L), m.pieces.map { it.startMs })
        assertEquals(listOf(13_400L, 17_000L, 20_000L), m.pieces.map { it.endMs })
        assertEquals(listOf(0, 0, 1, 2), m.words.map { it.piece })
        assertEquals(13_400L, m.words[2].startMs)
        assertEquals(17_000L, m.words[2].endMs)
        assertOrdered(m)
        assertEquals(100, m.apply { state = VoiceMemo.State.DONE }.progress)
    }

    @Test
    fun `Japanese reads without spaces`() {
        assertEquals("今日は晴れ", memo("ja", heard("今日は"), heard("晴れ")).text())
    }

    @Test
    fun `replace corrects and unchanged text confirms`() {
        val m = memo("en", heard("Helo,", VoiceMemo.MARK_UNKNOWN_WORD), heard("world"))
        val id = m.words[0].id
        val corrected = m.replace(id, "Hello,")
        assertNull(corrected.error)
        assertEquals(VoiceMemo.Lesson(0, "Helo", "Hello", 0.9f, "UNKNOWN_WORD"), corrected.lessons.single())
        assertEquals(VoiceMemo.MARK_CORRECTED, m.words[0].mark)
        assertEquals(id, m.words[0].id)
        assertEquals(1, m.revision)
        val confirmed = m.replace(m.words[1].id, "world")
        assertEquals("world", confirmed.lessons.single().corrected)
        assertEquals("world", confirmed.lessons.single().recognized)
    }

    @Test
    fun `a replaced word confirmed as it stands is the correction once more`() {
        val m = memo("en", heard("Praha", recognized = "braha"))
        assertEquals(VoiceMemo.MARK_REPLACED, m.words[0].mark)
        val lesson = m.accept(m.words[0].id).lessons.single()
        assertEquals("braha", lesson.recognized)
        assertEquals("Praha", lesson.corrected)
    }

    @Test
    fun `split gives two new ids and a set boundary clamped into the word`() {
        val m = memo("en", heard("jsemtady"), heard("ted"))
        val old = m.words[0].id
        val out = m.split(old, "jsem tady", 99_000)
        assertEquals(VoiceMemo.Lesson(0, "jsemtady", "jsem tady", 0.9f, null), out.lessons.single())
        assertEquals(3, m.words.size)
        assertFalse(m.words.any { it.id == old })
        assertEquals(m.words[0].endMs, m.words[1].startMs)
        assertEquals(VoiceMemo.TIMING_SET, m.words[0].timing)
        assertEquals(VoiceMemo.TIMING_SET, m.words[1].timing)
        assertEquals(VoiceMemo.TIMING_ESTIMATED, m.words[2].timing)
        assertOrdered(m)
        assertEquals("jsem tady ted", m.text())
    }

    @Test
    fun `merge joins neighbours and refuses others`() {
        val m = memo("en", heard("lukou"), heard("i"), heard("ostupu"))
        val ids = m.words.map { it.id }
        assertEquals(VoiceMemo.ERR_NOT_ADJACENT, m.merge(listOf(ids[0], ids[2]), null).error)
        val out = m.merge(listOf(ids[0], ids[1]), "Lukoui")
        assertEquals("lukou i", out.lessons.single().recognized)
        assertEquals("Lukoui", out.lessons.single().corrected)
        assertEquals(2, m.words.size)
        assertEquals(ids[2], m.words[1].id)
        assertEquals("lukou i", m.words[0].recognized)
        assertOrdered(m)
    }

    @Test
    fun `insert finds room, teaches nothing, and becomes vocabulary on acceptance`() {
        val m = memo("en", heard("one"), heard("three"))
        val out = m.insert(m.words[0].id, "two", null)
        assertTrue(out.lessons.isEmpty())
        assertEquals("one two three", m.text())
        assertTrue(m.words[1].endMs - m.words[1].startMs > 0)
        assertOrdered(m)
        m.insert(null, "zero", 0)
        assertEquals("zero one two three", m.text())
        assertEquals(VoiceMemo.TIMING_SET, m.words[0].timing)
        assertOrdered(m)
        val accepted = m.acceptAll()
        assertEquals(setOf("zero", "two"), accepted.lessons.map { it.corrected }.toSet())
        assertTrue(m.reviewed)
    }

    @Test
    fun `delete teaches nothing and unknown words are refused`() {
        val m = memo("en", heard("a"), heard("b"))
        assertEquals(VoiceMemo.ERR_UNKNOWN_WORD, m.delete("nope").error)
        assertEquals(0, m.revision)
        assertTrue(m.delete(m.words[0].id).lessons.isEmpty())
        assertEquals("b", m.text())
    }

    @Test
    fun `acceptance confirms the suspects left standing`() {
        val m = memo("en", heard("fine"), heard("Vokoun", VoiceMemo.MARK_UNKNOWN_WORD))
        val lessons = m.acceptAll().lessons
        assertEquals(listOf("Vokoun"), lessons.map { it.recognized })
        assertEquals(VoiceMemo.MARK_NONE, m.words[1].mark)
    }

    @Test
    fun `a memo survives the store's JSON`() {
        val m = memo("cs", heard("Ahoj,", VoiceMemo.MARK_LOW_CONFIDENCE), heard("světe"))
        m.split(m.words[1].id, "svě te", null)
        val back = VoiceMemo.fromJson(m.toJson())
        assertEquals(m.wordsJson(), back.wordsJson())
        assertEquals(m.piecesJson(), back.piecesJson())
        assertEquals(m.revision, back.revision)
        assertEquals(VoiceMemo.State.DONE, back.state)
        // A word made after the round trip must not reuse an id.
        back.insert(null, "x", null)
        assertEquals(back.words.size, back.words.map { it.id }.toSet().size)
        assertEquals("low_confidence", JSONArray(back.wordsJson()).getJSONObject(1).getString("mark"))
    }

    @Test
    fun `with the speech known the words lie on it and break at the pause`() {
        val m = VoiceMemo("u3", "m.wav", "en", null, 0, 0, "h", 0)
        m.cuts.add(VoiceMemo.Piece(0, 1890))
        m.planned = true
        val speech = BooleanArray(120)
        for (i in 0 until 10) speech[i] = true
        for (i in 20 until 58) speech[i] = true
        m.addCut(0, listOf(heard("Well,"), heard("this"), heard("is"), heard("a"), heard("second"), heard("test.")), null, speech, 30)
        assertEquals(0L, m.words[0].startMs)
        assertEquals(300L, m.words[0].endMs)
        assertEquals(600L, m.words[1].startMs)
        assertEquals(1740L, m.words.last().endMs)
        assertEquals(VoiceMemo.TIMING_ESTIMATED, m.words[0].timing)
        assertOrdered(m)
    }

    @Test
    fun `decoded again a memo keeps its id and its revision goes on, its words are gone`() {
        val m = memo("ja", heard("one"), heard("two"))
        m.replace(m.words[0].id, "won")
        m.acceptAll()
        val revision = m.revision
        val lastId = m.words.last().id
        m.languageConfidence = 0.4f
        m.restart("en")
        assertEquals("u1", m.id)
        assertEquals(VoiceMemo.State.QUEUED, m.state)
        assertEquals("en", m.language)
        assertNull(m.languageConfidence)
        assertFalse(m.reviewed)
        assertFalse(m.planned)
        assertTrue(m.words.isEmpty() && m.pieces.isEmpty() && m.cuts.isEmpty())
        assertEquals(revision + 1, m.revision)
        m.cuts.add(VoiceMemo.Piece(0, 1000))
        m.addCut(0, listOf(heard("three")))
        assertTrue("word ids are never used twice", m.words[0].id != lastId && m.words[0].id != "w1")
        val back = VoiceMemo.fromJson(m.toJson())
        assertEquals(m.revision, back.revision)
        assertEquals("three", back.text())
    }

    @Test
    fun `the detection's confidence survives the store`() {
        val m = memo("en", heard("one"))
        m.languageConfidence = 0.75f
        assertEquals(0.75f, VoiceMemo.fromJson(m.toJson()).languageConfidence!!, 1e-6f)
        m.languageConfidence = null
        assertNull(VoiceMemo.fromJson(m.toJson()).languageConfidence)
    }

    @Test
    fun `a change of the text after the acceptance makes the memo unreviewed, a confirmation does not`() {
        fun accepted(): VoiceMemo = memo("en", heard("one"), heard("two"), heard("three")).also { it.acceptAll() }

        accepted().let { m ->
            m.replace(m.words[0].id, "one")
            m.accept(m.words[1].id)
            assertTrue("confirmations leave it", m.reviewed)
        }
        accepted().let { m ->
            m.replace(m.words[0].id, "won")
            assertFalse("replace with a new text", m.reviewed)
            m.acceptAll()
            assertTrue("accepted again", m.reviewed)
        }
        accepted().let { m ->
            m.split(m.words[1].id, "t wo", null)
            assertFalse("split", m.reviewed)
        }
        accepted().let { m ->
            m.merge(listOf(m.words[0].id, m.words[1].id), null)
            assertFalse("merge", m.reviewed)
        }
        accepted().let { m ->
            m.insert(m.words[0].id, "and", null)
            assertFalse("insert", m.reviewed)
        }
        accepted().let { m ->
            m.delete(m.words[2].id)
            assertFalse("delete", m.reviewed)
        }
        accepted().let { m ->
            m.replace("nope", "x")
            m.split(m.words[0].id, "onlyone", null)
            assertTrue("a refused operation changes nothing", m.reviewed)
        }
    }
}
