package com.urik.keyboard.service.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** 48 kHz (what an Opus decoder gives) and other rates brought to the corpus's 16 kHz. */
class ResamplerTest {
    private fun tone(hz: Double, rate: Int, seconds: Double): FloatArray =
        FloatArray((rate * seconds).toInt()) { (0.5 * sin(2 * PI * hz * it / rate)).toFloat() }

    private fun resample(input: FloatArray, from: Int, to: Int, chunk: Int): FloatArray {
        val r = Resampler(from, to)
        var out = FloatArray(0)
        var at = 0
        while (at < input.size) {
            val end = minOf(at + chunk, input.size)
            out += r.feed(input.copyOfRange(at, end))
            at = end
        }
        return out + r.finish()
    }

    private fun peak(samples: FloatArray, from: Int, to: Int): Float {
        var peak = 0f
        for (i in from until to) peak = maxOf(peak, abs(samples[i]))
        return peak
    }

    @Test
    fun `equal rates pass through untouched`() {
        val input = tone(440.0, 16_000, 0.1)
        assertSame(input, Resampler(16_000, 16_000).feed(input))
    }

    @Test
    fun `a second stays a second, however it is fed`() {
        val input = tone(440.0, 48_000, 1.0)
        assertEquals(16_000, resample(input, 48_000, 16_000, 4096).size)
        assertEquals(16_000, resample(input, 48_000, 16_000, 7).size)
        assertEquals(16_000, resample(tone(440.0, 44_100, 1.0), 44_100, 16_000, 1000).size)
        assertEquals(16_000, resample(tone(440.0, 8_000, 1.0), 8_000, 16_000, 1000).size)
    }

    @Test
    fun `speech frequencies keep their level and their place`() {
        val out = resample(tone(1000.0, 48_000, 1.0), 48_000, 16_000, 4096)
        val expected = tone(1000.0, 16_000, 1.0)
        for (i in 500 until 15_500) assertEquals(expected[i], out[i], 0.01f)
    }

    @Test
    fun `what lies above the new rate's reach does not fold back`() {
        // 11 kHz at 48 kHz would land on 5 kHz at 16 kHz if two samples in three were simply dropped.
        val out = resample(tone(11_000.0, 48_000, 1.0), 48_000, 16_000, 4096)
        assertTrue(peak(out, 500, 15_500) < 0.01f)
    }

    @Test
    fun `chunks of any size give the same sound`() {
        val input = tone(700.0, 44_100, 0.5)
        val whole = resample(input, 44_100, 16_000, input.size)
        val pieces = resample(input, 44_100, 16_000, 333)
        assertEquals(whole.size, pieces.size)
        for (i in whole.indices) assertEquals(whole[i], pieces[i], 1e-5f)
    }
}
