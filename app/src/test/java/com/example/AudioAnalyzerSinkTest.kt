package com.example

import androidx.media3.common.C
import com.example.playback.visualizer.AudioAnalyzerSink
import com.example.playback.visualizer.AudioSpectrumBus
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioAnalyzerSinkTest {

    @Test
    fun singleSamplePcm16Buffer_doesNotCrashOrEmitNaN() {
        val sink = AudioAnalyzerSink()
        sink.flush(sampleRateHz = 44100, channelCount = 2, encoding = C.ENCODING_PCM_16BIT)

        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(12000)
        buf.putShort(-12000)
        buf.flip()

        sink.handleBuffer(buf)
        val frame = AudioSpectrumBus.frames.value
        assertTrue(frame.rms.isFinite())
        assertTrue(frame.bands.all { it.isFinite() })
        assertTrue(frame.waveform.all { it.isFinite() })
    }

    @Test
    fun floatBufferWithNaNAndInfinity_sanitizesOutput() {
        val sink = AudioAnalyzerSink()
        sink.flush(sampleRateHz = 48000, channelCount = 1, encoding = C.ENCODING_PCM_FLOAT)

        val buf = ByteBuffer.allocate(64 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(64) { i ->
            val sample = when (i % 4) {
                0 -> Float.NaN
                1 -> Float.POSITIVE_INFINITY
                2 -> Float.NEGATIVE_INFINITY
                else -> 0.5f
            }
            buf.putFloat(sample)
        }
        buf.flip()

        sink.handleBuffer(buf)
        val frame = AudioSpectrumBus.frames.value
        assertTrue(frame.rms.isFinite())
        assertTrue(frame.rms in 0f..1f)
        assertTrue(frame.bands.all { it.isFinite() && it in 0f..1f })
        assertTrue(frame.waveform.all { it.isFinite() && it in -1f..1f })
    }

    @Test
    fun zeroChannelFlushAndNormalBuffer_emitsFiniteFrame() {
        val sink = AudioAnalyzerSink()
        sink.flush(sampleRateHz = 0, channelCount = 0, encoding = C.ENCODING_PCM_16BIT)

        val buf = ByteBuffer.allocate(256 * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(256) { i ->
            val v = if (i % 2 == 0) 16000 else -16000
            buf.putShort(v.toShort())
        }
        buf.flip()

        sink.handleBuffer(buf)
        val frame = AudioSpectrumBus.frames.value
        assertTrue(frame.rms.isFinite())
        assertTrue(frame.isActive)
        assertTrue(frame.bands.all { it.isFinite() && it in 0f..1f })
    }
}
