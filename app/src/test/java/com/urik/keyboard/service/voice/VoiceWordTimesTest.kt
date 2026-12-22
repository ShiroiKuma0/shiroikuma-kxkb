package com.urik.keyboard.service.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the words of a piece lie, given where somebody was speaking. */
class VoiceWordTimesTest {
    private val frame = 30

    /** Frames of speech from the given stretches (milliseconds), over [totalMs] of file. */
    private fun speech(totalMs: Int, vararg voiced: Pair<Int, Int>): BooleanArray {
        val out = BooleanArray(totalMs / frame)
        for ((from, to) in voiced) for (i in from / frame until to / frame) out[i] = true
        return out
    }

    private fun islands(speech: BooleanArray, from: Long, to: Long) = VoiceWordTimes.islands(speech, frame, from, to)

    @Test
    fun `a pause makes two islands, a short gap and a click make none`() {
        val s = speech(3000, 0 to 300, 600 to 900, 960 to 1740, 2400 to 2430)
        val found = islands(s, 0, 3000)
        assertEquals(listOf(VoiceWordTimes.Island(0, 300), VoiceWordTimes.Island(600, 1740)), found)
    }

    @Test
    fun `islands are cut to the span asked about`() {
        val s = speech(3000, 0 to 3000)
        assertEquals(listOf(VoiceWordTimes.Island(1000, 2000)), islands(s, 1000, 2000))
        assertTrue(VoiceWordTimes.islands(null, frame, 0, 1000).isEmpty())
    }

    @Test
    fun `without speech the words share the span by their lengths`() {
        val times = VoiceWordTimes.place(1000, 5000, listOf("ab", "abcdef"), emptyList())
        assertEquals(listOf(1000L to 2000L, 2000L to 5000L), times)
    }

    @Test
    fun `one island holds all the words and the silence around it none`() {
        val times = VoiceWordTimes.place(0, 3600, listOf("one", "two"), listOf(VoiceWordTimes.Island(600, 1800)))
        assertEquals(listOf(600L to 1200L, 1200L to 1800L), times)
    }

    @Test
    fun `the memo of 11-22 — the word before the pause ends where the speech stops`() {
        // Speech 0–0.30 s, a pause, speech 0.60–1.74 s, then silence to the end of the piece.
        val found = islands(speech(3600, 0 to 300, 600 to 1740), 0, 1890)
        val words = listOf("Well,", "this", "is", "a", "second", "test.")
        val times = VoiceWordTimes.place(0, 1890, words, found)
        assertEquals(0L to 300L, times[0])
        assertEquals(600L, times[1].first)
        assertEquals(1740L, times.last().second)
        for (i in 1 until times.size) assertTrue(times[i].first >= times[i - 1].second)
    }

    @Test
    fun `a pause far from every word boundary lies inside a word`() {
        // One long word and one short: the only boundary is at 5/6 of the speech, the pause at 1/6.
        val found = listOf(VoiceWordTimes.Island(0, 500), VoiceWordTimes.Island(1000, 3500))
        val times = VoiceWordTimes.place(0, 3500, listOf("abcdefghijklmnopqrstuvwxy", "abcde"), found)
        assertEquals(0L, times[0].first)
        assertEquals(3000L, times[0].second)
        assertEquals(3000L to 3500L, times[1])
    }

    @Test
    fun `two pauses claim two boundaries in order`() {
        val found = listOf(
            VoiceWordTimes.Island(0, 1000),
            VoiceWordTimes.Island(1500, 2500),
            VoiceWordTimes.Island(3000, 4000)
        )
        val times = VoiceWordTimes.place(0, 4000, listOf("aaaa", "bbbb", "cccc"), found)
        assertEquals(listOf(0L to 1000L, 1500L to 2500L, 3000L to 4000L), times)
    }

    @Test
    fun `punctuation draws the pause to itself`() {
        // The pause sits between the two candidate boundaries; the comma decides.
        val found = listOf(VoiceWordTimes.Island(0, 800), VoiceWordTimes.Island(1300, 2300))
        val times = VoiceWordTimes.place(0, 2300, listOf("abcdef,", "ab", "abcdefghi"), found)
        assertEquals(0L to 800L, times[0])
        assertEquals(1300L, times[1].first)
    }

    @Test
    fun `a phrase mark near a pause moves onto it`() {
        val found = listOf(VoiceWordTimes.Island(0, 1800), VoiceWordTimes.Island(2300, 4000))
        val spans = VoiceWordTimes.snapMarks(listOf(0L to 2000L, 2000L to 4000L), found)
        assertEquals(listOf(0L to 1800L, 2300L to 4000L), spans)
        val far = VoiceWordTimes.snapMarks(listOf(0L to 1000L, 1000L to 4000L), found)
        assertEquals(listOf(0L to 1000L, 1000L to 4000L), far)
    }

    @Test
    fun `a kanji weighs two kana`() {
        assertEquals(4, VoiceWordTimes.weightOf("試合"))
        assertEquals(3, VoiceWordTimes.weightOf("これも"))
        assertEquals(1, VoiceWordTimes.weightOf(""))
    }

    /** The detector's verdicts as it gave them on a real memo: `#` speech, `.` none, 30 ms each. */
    private fun verdicts(drawn: String) = BooleanArray(drawn.length) { drawn[it] == '#' }

    @Test
    fun `the microphone's thump at the start of a memo is not the first word`() {
        // memo_2026-12-22_11-16-22: "well", a pause, "so this is a test".
        val s = verdicts("###.............................#####..............#########################################....")
        val found = islands(s, 0, 2910)
        assertEquals(listOf(VoiceWordTimes.Island(960, 1110), VoiceWordTimes.Island(1530, 2760)), found)
        val times = VoiceWordTimes.place(0, 2910, listOf("well", "so", "this", "is", "a", "test"), found)
        assertEquals(960L to 1110L, times[0])
        assertEquals(1530L, times[1].first)
        assertEquals(2760L, times.last().second)
    }

    @Test
    fun `gaps too short to be pauses leave one island`() {
        // 音声覚書_2026-12-22_12-47-14: "Well this is a third test", spoken in one go.
        val s = verdicts("###.........................###################..########....#########....")
        assertEquals(listOf(VoiceWordTimes.Island(840, 2100)), islands(s, 0, 2250))
    }
}
