package com.urik.keyboard.service.voice

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A recording in a format other than the corpus's own — FLAC, Opus in an Ogg, a WAV of another rate —
 * brought to what the recogniser and the corpus keep: 16 kHz, mono, 16-bit PCM in a WAV.
 *
 * The platform's own extractor and decoders do the reading, so nothing is added to the APK; what is ours is
 * the mix-down to one channel and the change of rate ([Resampler]). Streamed from end to end: an hour of
 * FLAC passes through a few buffers, never through memory as a whole.
 */
object VoiceAudioIntake {
    const val RATE = 16_000

    /** Whether [file] holds sound the platform can read — asked before a memo is made of it. */
    fun hasAudio(file: File): Boolean = try {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            audioTrack(extractor) >= 0
        } finally {
            extractor.release()
        }
    } catch (e: Exception) {
        false
    }

    /**
     * [source] decoded into [target] as a 16 kHz mono 16-bit WAV. False — and no [target] — where the file
     * holds no sound, the platform cannot decode it, or it decodes to nothing.
     */
    fun toWav(source: File, target: File): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var written = 0L
        try {
            extractor.setDataSource(source.absolutePath)
            val track = audioTrack(extractor)
            if (track < 0) return false
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
            RandomAccessFile(target, "rw").use { out ->
                out.setLength(0)
                out.write(ByteArray(HEADER_BYTES))
                val sink = Sink(out)
                if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
                    // Some extractors (FLAC and WAV on newer systems) hand out PCM themselves.
                    sink.format(format)
                    val buffer = ByteBuffer.allocate(maxOf(format.intOr(MediaFormat.KEY_MAX_INPUT_SIZE, 0), 1 shl 16))
                    while (true) {
                        buffer.clear()
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        buffer.position(0).limit(size)
                        sink.take(buffer)
                        extractor.advance()
                    }
                } else {
                    val decoder = MediaCodec.createDecoderByType(mime).also { codec = it }
                    decoder.configure(format, null, null, 0)
                    decoder.start()
                    sink.format(decoder.outputFormat)
                    val info = MediaCodec.BufferInfo()
                    var inputDone = false
                    var outputDone = false
                    var idle = 0
                    while (!outputDone) {
                        var fed = false
                        if (!inputDone) {
                            val index = decoder.dequeueInputBuffer(TIMEOUT_US)
                            if (index >= 0) {
                                fed = true
                                val input = decoder.getInputBuffer(index)!!
                                val size = extractor.readSampleData(input, 0)
                                if (size < 0) {
                                    decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        // Wait for output only when there is nothing to feed: Opus comes in 20 ms packets,
                        // and a wait after each one made ten minutes of it take over a minute.
                        val index = decoder.dequeueOutputBuffer(info, if (fed) 0L else TIMEOUT_US)
                        when {
                            index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> sink.format(decoder.outputFormat)
                            index >= 0 -> {
                                idle = 0
                                if (info.size > 0) {
                                    val output = decoder.getOutputBuffer(index)!!
                                    output.position(info.offset).limit(info.offset + info.size)
                                    sink.take(output)
                                }
                                decoder.releaseOutputBuffer(index, false)
                                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                            }
                            // A decoder that neither takes nor gives for a minute is wedged, not working.
                            inputDone && ++idle > MAX_IDLE -> return false.also { target.delete() }
                        }
                    }
                }
                sink.finish()
                written = sink.written
                out.seek(0)
                out.write(header(written))
                out.fd.sync()
            }
        } catch (e: Exception) {
            target.delete()
            return false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
        if (written <= 0L) {
            target.delete()
            return false
        }
        return true
    }

    private fun audioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun MediaFormat.intOr(key: String, fallback: Int): Int =
        if (containsKey(key)) getInteger(key) else fallback

    /** Decoded PCM in, 16 kHz mono 16-bit out, straight into the file. */
    private class Sink(private val out: RandomAccessFile) {
        var written = 0L
            private set
        private var channels = 1
        private var encoding = AudioFormat.ENCODING_PCM_16BIT
        private var resampler: Resampler? = null
        private var rate = 0

        fun format(format: MediaFormat) {
            channels = format.intOr(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1)
            encoding = format.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            val newRate = format.intOr(MediaFormat.KEY_SAMPLE_RATE, RATE)
            if (newRate != rate) {
                resampler?.let { write(it.finish()) }
                rate = newRate
                resampler = Resampler(rate, RATE)
            }
        }

        fun take(buffer: ByteBuffer) {
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            val bytesPerSample = when (encoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> 4
                AudioFormat.ENCODING_PCM_8BIT -> 1
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
                AudioFormat.ENCODING_PCM_32BIT -> 4
                else -> 2
            }
            val frames = buffer.remaining() / (bytesPerSample * channels)
            if (frames <= 0) return
            val mono = FloatArray(frames)
            for (f in 0 until frames) {
                var sum = 0f
                repeat(channels) {
                    sum += when (encoding) {
                        AudioFormat.ENCODING_PCM_FLOAT -> buffer.float
                        AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get().toInt() and 0xFF) - 128) / 128f
                        AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                            val low = buffer.get().toInt() and 0xFF
                            val mid = buffer.get().toInt() and 0xFF
                            val high = buffer.get().toInt()
                            ((high shl 16) or (mid shl 8) or low) / 8_388_608f
                        }
                        AudioFormat.ENCODING_PCM_32BIT -> buffer.int / 2_147_483_648f
                        else -> buffer.short / 32_768f
                    }
                }
                mono[f] = sum / channels
            }
            write((resampler ?: Resampler(RATE, RATE).also { resampler = it }).feed(mono))
        }

        fun finish() {
            resampler?.let { write(it.finish()) }
        }

        private fun write(samples: FloatArray) {
            if (samples.isEmpty()) return
            val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            // The same scale the samples were read with, rounded: 16-bit sound at 16 kHz comes out as it
            // went in, to the bit.
            for (s in samples) bytes.putShort(Math.round(s * 32_768f).coerceIn(-32_768, 32_767).toShort())
            out.write(bytes.array())
            written += bytes.capacity()
        }
    }

    private fun header(dataBytes: Long): ByteArray {
        val b = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray(Charsets.US_ASCII))
        b.putInt((36 + dataBytes).toInt())
        b.put("WAVE".toByteArray(Charsets.US_ASCII))
        b.put("fmt ".toByteArray(Charsets.US_ASCII))
        b.putInt(16)
        b.putShort(1)
        b.putShort(1)
        b.putInt(RATE)
        b.putInt(RATE * 2)
        b.putShort(2)
        b.putShort(16)
        b.put("data".toByteArray(Charsets.US_ASCII))
        b.putInt(dataBytes.toInt())
        return b.array()
    }

    private const val HEADER_BYTES = 44
    private const val TIMEOUT_US = 10_000L
    private const val MAX_IDLE = 6_000
}

/**
 * One channel of sound from [inRate] to [outRate], fed in pieces of any size.
 *
 * A windowed sinc: every output sample is the sum of the input around its place, weighted by a sinc cut at
 * the lower of the two rates and faded by a Hann window — which is what keeps the 8 kHz and above of a
 * 48 kHz decode from folding back into the speech band when two samples in three are dropped. Equal rates
 * pass through untouched.
 */
class Resampler(private val inRate: Int, private val outRate: Int) {
    private val same = inRate == outRate || inRate <= 0
    private val step = if (same) 1.0 else inRate.toDouble() / outRate
    private val cutoff = if (step > 1.0) 1.0 / step else 1.0
    private val half = (ZERO_CROSSINGS / cutoff).toInt() + 1

    private var buffer = FloatArray(0)

    /** The index in the whole input of [buffer]'s first sample; negative while the lead-in is silence. */
    private var bufferStart = -half.toLong()
    private var produced = 0L
    private var fed = 0L

    init {
        if (!same) buffer = FloatArray(half)
    }

    fun feed(input: FloatArray): FloatArray {
        if (same) return input
        fed += input.size
        buffer += input
        return drain(fed - half)
    }

    /** What is still owed once the input has ended. */
    fun finish(): FloatArray {
        if (same) return FloatArray(0)
        buffer += FloatArray(half + 1)
        return drain(fed).also { buffer = FloatArray(0) }
    }

    /** The kernel's weights for one fraction of a sample, made once: a fixed ratio has few fractions. */
    private val weights = HashMap<Int, FloatArray>()

    /** Every output sample whose place lies before input index [until] and whose window is in hand. */
    private fun drain(until: Long): FloatArray {
        var out = FloatArray(maxOf(16, ((until - produced * step) / step).toInt() + 2))
        var count = 0
        while (true) {
            val place = produced * step
            if (place >= until) break
            val centre = Math.floor(place).toLong()
            val from = centre - half + 1
            if (centre + half - bufferStart >= buffer.size) break
            val phase = ((place - centre) * PHASES).toInt()
            val taps = weights.getOrPut(phase) {
                val fraction = phase.toDouble() / PHASES
                FloatArray(2 * half) { n -> kernel(n - half + 1 - fraction).toFloat() }
            }
            var sum = 0f
            val base = (from - bufferStart).toInt()
            for (n in taps.indices) {
                val at = base + n
                if (at >= 0) sum += buffer[at] * taps[n]
            }
            if (count == out.size) out = out.copyOf(out.size * 2)
            out[count++] = sum
            produced++
        }
        // What no later sample will reach back to is let go.
        val keepFrom = Math.floor(produced * step).toLong() - half
        val drop = (keepFrom - bufferStart).coerceIn(0L, buffer.size.toLong()).toInt()
        if (drop > 0) {
            buffer = buffer.copyOfRange(drop, buffer.size)
            bufferStart += drop
        }
        return out.copyOf(count)
    }

    private fun kernel(x: Double): Double {
        val reach = half.toDouble()
        if (x <= -reach || x >= reach) return 0.0
        val t = x * cutoff
        val sinc = if (Math.abs(t) < 1e-9) 1.0 else Math.sin(Math.PI * t) / (Math.PI * t)
        val window = 0.5 * (1.0 + Math.cos(Math.PI * x / reach))
        return cutoff * sinc * window
    }

    private companion object {
        const val ZERO_CROSSINGS = 12

        /** How finely a place between two input samples is told apart. */
        const val PHASES = 4096
    }
}
