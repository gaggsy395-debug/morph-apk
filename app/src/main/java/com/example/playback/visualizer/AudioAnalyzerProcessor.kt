package com.example.playback.visualizer

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class AudioAnalyzerSink : TeeAudioProcessor.AudioBufferSink {

    private var sampleRateHz = 44100
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT
    private var lastEmitMs = 0L

    private val smoothedBands = FloatArray(BAND_COUNT)
    private val smoothedWave = FloatArray(WAVE_POINTS)
    private var smoothedRms = 0f

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceAtLeast(1)
        this.encoding = encoding
        smoothedBands.fill(0f)
        smoothedWave.fill(0f)
        smoothedRms = 0f
        AudioSpectrumBus.clear()
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val now = System.currentTimeMillis()
        if (now - lastEmitMs < 33L) return // ~30 fps cap for low CPU/battery
        lastEmitMs = now

        val duplicate = buffer.asReadOnlyBuffer().order(buffer.order())
        val samples = extractMonoSamples(duplicate, maxSamples = 256)
        if (samples.isEmpty()) return

        // Compute RMS
        var sumSq = 0f
        for (s in samples) {
            sumSq += s * s
        }
        val rawRms = sqrt(sumSq / samples.size).coerceIn(0f, 1f)
        val normalizedRms = (rawRms * 2.4f).coerceIn(0f, 1f)
        smoothedRms = smoothedRms * 0.55f + normalizedRms * 0.45f

        // Compute waveform points
        val step = (samples.size.toFloat() / WAVE_POINTS).coerceAtLeast(1f)
        for (i in 0 until WAVE_POINTS) {
            val idx = (i * step).toInt().coerceIn(0, samples.lastIndex)
            val target = (samples[idx] * 2.2f).coerceIn(-1f, 1f)
            smoothedWave[i] = smoothedWave[i] * 0.45f + target * 0.55f
        }

        // Compute 16 frequency bands via lightweight DFT over downsampled window
        val windowSize = samples.size.coerceAtMost(128)
        val bands = FloatArray(BAND_COUNT)
        for (b in 0 until BAND_COUNT) {
            // Map band index logarithmically across audible spectrum bins
            val k = 1 + ((b * b) * 0.22f).toInt() + b
            val freqBin = k.coerceIn(1, windowSize / 2)
            var real = 0f
            var imag = 0f
            val angularStep = (2.0 * PI * freqBin / windowSize).toFloat()
            for (n in 0 until windowSize) {
                val hann = 0.5f * (1f - cos((2.0 * PI * n / (windowSize - 1)).toFloat()))
                val windowed = samples[n] * hann
                val angle = angularStep * n
                real += windowed * cos(angle)
                imag -= windowed * sin(angle)
            }
            val mag = sqrt(real * real + imag * imag) / (windowSize * 0.35f)
            val scaled = (ln(1f + mag * 8f) / ln(9f)).coerceIn(0f, 1f)
            smoothedBands[b] = smoothedBands[b] * 0.50f + scaled * 0.50f
            bands[b] = smoothedBands[b]
        }

        AudioSpectrumBus.publish(
            AudioSpectrumFrame(
                waveform = smoothedWave.toList(),
                bands = bands.toList(),
                rms = smoothedRms,
                isActive = smoothedRms > 0.005f
            )
        )
    }

    private fun extractMonoSamples(buffer: ByteBuffer, maxSamples: Int): FloatArray {
        val remaining = buffer.remaining()
        if (remaining <= 0) return FloatArray(0)

        return when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val bytesPerFrame = 2 * channelCount
                val totalFrames = remaining / bytesPerFrame
                if (totalFrames <= 0) return FloatArray(0)
                val stride = (totalFrames / maxSamples).coerceAtLeast(1)
                val outSize = (totalFrames / stride).coerceAtMost(maxSamples)
                val result = FloatArray(outSize)
                val startPos = buffer.position()
                for (i in 0 until outSize) {
                    val frameIdx = i * stride
                    val byteOffset = startPos + frameIdx * bytesPerFrame
                    if (byteOffset + 1 < buffer.limit()) {
                        val sample = buffer.getShort(byteOffset) / 32768f
                        result[i] = sample
                    }
                }
                result
            }
            C.ENCODING_PCM_FLOAT -> {
                val bytesPerFrame = 4 * channelCount
                val totalFrames = remaining / bytesPerFrame
                if (totalFrames <= 0) return FloatArray(0)
                val stride = (totalFrames / maxSamples).coerceAtLeast(1)
                val outSize = (totalFrames / stride).coerceAtMost(maxSamples)
                val result = FloatArray(outSize)
                val startPos = buffer.position()
                for (i in 0 until outSize) {
                    val frameIdx = i * stride
                    val byteOffset = startPos + frameIdx * bytesPerFrame
                    if (byteOffset + 3 < buffer.limit()) {
                        result[i] = buffer.getFloat(byteOffset).coerceIn(-1f, 1f)
                    }
                }
                result
            }
            else -> FloatArray(0)
        }
    }

    companion object {
        private const val WAVE_POINTS = 24
        private const val BAND_COUNT = 16
    }
}
