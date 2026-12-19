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
        try {
            val now = System.currentTimeMillis()
            if (now - lastEmitMs < 33L) return // ~30 fps cap for low CPU/battery
            lastEmitMs = now

            val duplicate = buffer.asReadOnlyBuffer().order(buffer.order())
            val samples = extractMonoSamples(duplicate, maxSamples = 256)
            if (samples.size < 4) return

            // Compute RMS
            var sumSq = 0f
            for (s in samples) {
                if (s.isFinite()) {
                    sumSq += s * s
                }
            }
            val rawRms = sqrt(sumSq / samples.size).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f }
            val normalizedRms = (rawRms * 2.4f).coerceIn(0f, 1f)
            smoothedRms = sanitizeUnit(smoothedRms * 0.55f + normalizedRms * 0.45f)

            // Compute waveform points
            val step = (samples.size.toFloat() / WAVE_POINTS).coerceAtLeast(1f)
            for (i in 0 until WAVE_POINTS) {
                val idx = (i * step).toInt().coerceIn(0, samples.lastIndex)
                val target = (samples[idx] * 2.2f).let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
                val next = smoothedWave[i] * 0.45f + target * 0.55f
                smoothedWave[i] = if (next.isFinite()) next.coerceIn(-1f, 1f) else 0f
            }

            // Compute 16 frequency bands via lightweight DFT over downsampled window
            val windowSize = samples.size.coerceAtMost(128)
            val bands = FloatArray(BAND_COUNT)
            if (windowSize >= 4) {
                val maxBin = (windowSize / 2).coerceAtLeast(1)
                val denom = (windowSize - 1).coerceAtLeast(1)
                val magScale = (windowSize * 0.35f).coerceAtLeast(1e-4f)
                val ln9 = ln(9f)
                for (b in 0 until BAND_COUNT) {
                    // Map band index logarithmically across audible spectrum bins
                    val k = 1 + ((b * b) * 0.22f).toInt() + b
                    val freqBin = k.coerceIn(1, maxBin)
                    var real = 0f
                    var imag = 0f
                    val angularStep = (2.0 * PI * freqBin / windowSize).toFloat()
                    for (n in 0 until windowSize) {
                        val hann = 0.5f * (1f - cos((2.0 * PI * n / denom).toFloat()))
                        val windowed = samples[n] * hann
                        val angle = angularStep * n
                        real += windowed * cos(angle)
                        imag -= windowed * sin(angle)
                    }
                    val mag = sqrt(real * real + imag * imag) / magScale
                    val scaled = if (mag.isFinite() && mag >= 0f) {
                        (ln(1f + mag * 8f) / ln9).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f }
                    } else {
                        0f
                    }
                    smoothedBands[b] = sanitizeUnit(smoothedBands[b] * 0.50f + scaled * 0.50f)
                    bands[b] = smoothedBands[b]
                }
            }

            AudioSpectrumBus.publish(
                AudioSpectrumFrame(
                    waveform = smoothedWave.toList(),
                    bands = bands.toList(),
                    rms = smoothedRms,
                    isActive = smoothedRms > 0.005f
                )
            )
        } catch (_: Throwable) {
            // Never allow visualizer DSP errors to interrupt audio playback
        }
    }

    private fun sanitizeUnit(value: Float): Float {
        return if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
    }

    private fun extractMonoSamples(buffer: ByteBuffer, maxSamples: Int): FloatArray {
        val remaining = buffer.remaining()
        val channels = channelCount.coerceAtLeast(1)
        if (remaining <= 0 || maxSamples <= 0) return FloatArray(0)

        return when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val bytesPerFrame = 2 * channels
                if (bytesPerFrame <= 0) return FloatArray(0)
                val totalFrames = remaining / bytesPerFrame
                if (totalFrames <= 0) return FloatArray(0)
                val stride = (totalFrames / maxSamples).coerceAtLeast(1)
                val outSize = (totalFrames / stride).coerceAtMost(maxSamples)
                if (outSize <= 0) return FloatArray(0)
                val result = FloatArray(outSize)
                val startPos = buffer.position()
                val limit = buffer.limit()
                for (i in 0 until outSize) {
                    val frameIdx = i * stride
                    val byteOffset = startPos + frameIdx * bytesPerFrame
                    if (byteOffset >= startPos && byteOffset + 1 < limit) {
                        result[i] = (buffer.getShort(byteOffset) / 32768f).coerceIn(-1f, 1f)
                    }
                }
                result
            }
            C.ENCODING_PCM_FLOAT -> {
                val bytesPerFrame = 4 * channels
                if (bytesPerFrame <= 0) return FloatArray(0)
                val totalFrames = remaining / bytesPerFrame
                if (totalFrames <= 0) return FloatArray(0)
                val stride = (totalFrames / maxSamples).coerceAtLeast(1)
                val outSize = (totalFrames / stride).coerceAtMost(maxSamples)
                if (outSize <= 0) return FloatArray(0)
                val result = FloatArray(outSize)
                val startPos = buffer.position()
                val limit = buffer.limit()
                for (i in 0 until outSize) {
                    val frameIdx = i * stride
                    val byteOffset = startPos + frameIdx * bytesPerFrame
                    if (byteOffset >= startPos && byteOffset + 3 < limit) {
                        val raw = buffer.getFloat(byteOffset)
                        result[i] = if (raw.isFinite()) raw.coerceIn(-1f, 1f) else 0f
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
