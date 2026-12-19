package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.domain.models.ThemeConfig
import com.example.domain.models.VisualizerStyle
import com.example.playback.visualizer.AudioSpectrumBus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AudioVisualizer(
    theme: ThemeConfig,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val style = theme.visualizer.style
    if (style == VisualizerStyle.DISABLED) return

    val frame by AudioSpectrumBus.frames.collectAsState()
    val sensitivity = theme.visualizer.sensitivity
    val reducedMotion = theme.behavior.reducedMotion
    val primary = theme.colors.primaryTextColor
    val accent = theme.colors.activeAccentColor
    val idleColor = theme.colors.secondaryTextColor.copy(alpha = 0.44f)

    // Smooth transition between active playback energy and calm resting silhouette
    val playActivity by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 90 else 360),
        label = "visualizer_play_activity"
    )
    val smoothedBars = remember { FloatArray(12) { 0.25f } }

    Canvas(
        modifier = modifier.size(width = 36.dp, height = 20.dp)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || !w.isFinite() || !h.isFinite()) return@Canvas
        val centerY = h / 2f

        val hasSpectrum = frame.bands.isNotEmpty() && frame.waveform.isNotEmpty()
        val safeRms = if (frame.rms.isFinite()) frame.rms.coerceIn(0f, 1f) else 0f
        val activeSignal = isPlaying && !reducedMotion && frame.isActive && hasSpectrum
        val barColor = if (isPlaying) accent.copy(alpha = 0.88f) else idleColor

        when (style) {
            VisualizerStyle.WAVEFORM -> {
                val envelope = floatArrayOf(0.18f, 0.32f, 0.56f, 0.84f, 0.96f, 0.72f, 0.90f, 0.58f, 0.36f, 0.18f)
                val count = envelope.size
                val barW = 1.75.dp.toPx()
                val gap = (w - count * barW) / (count - 1).coerceAtLeast(1)
                val waveformColor = androidx.compose.ui.graphics.lerp(
                    idleColor,
                    primary.copy(alpha = 0.90f),
                    playActivity
                )
                for (i in 0 until count) {
                    val env = envelope[i]
                    val targetMod = if (activeSignal) {
                        val bandIdx = (i * frame.bands.size / count).coerceIn(0, frame.bands.lastIndex)
                        val waveIdx = (i * frame.waveform.size / count).coerceIn(0, frame.waveform.lastIndex)
                        val bandVal = frame.bands[bandIdx].let { if (it.isFinite()) it else 0f }
                        val waveVal = kotlin.math.abs(frame.waveform[waveIdx].let { if (it.isFinite()) it else 0f })
                        val energy = (bandVal * 0.55f + waveVal * 0.45f + safeRms * 0.30f) * sensitivity
                        val safeEnergy = if (energy.isFinite()) energy.coerceIn(0f, 0.68f) else 0f
                        (env * (0.44f + safeEnergy)).coerceIn(0.14f, 0.96f)
                    } else {
                        val rest = env * 0.46f
                        val gentle = env * 0.66f
                        (rest + (gentle - rest) * playActivity).coerceIn(0.14f, 0.90f)
                    }
                    val prev = smoothedBars[i].let { if (it.isFinite()) it else 0.25f }
                    val next = (prev + (targetMod - prev) * 0.36f).coerceIn(0.12f, 1f)
                    smoothedBars[i] = next
                    val barH = (h * next).coerceAtLeast(barW)
                    val x = i * (barW + gap)
                    drawRoundRect(
                        color = waveformColor,
                        topLeft = Offset(x, centerY - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            VisualizerStyle.FREQUENCY_BARS -> {
                val count = 10
                val barW = 2.2.dp.toPx()
                val gap = (w - count * barW) / (count - 1).coerceAtLeast(1)
                for (i in 0 until count) {
                    val targetLevel = if (activeSignal) {
                        val bandIdx = (i * frame.bands.size / count).coerceIn(0, frame.bands.lastIndex)
                        val bandVal = frame.bands[bandIdx].let { if (it.isFinite()) it else 0f }
                        (bandVal * sensitivity * 0.92f).let { if (it.isFinite()) it.coerceIn(0.12f, 0.96f) else 0.12f }
                    } else {
                        0.10f + 0.14f * playActivity
                    }
                    val prev = smoothedBars[i].let { if (it.isFinite()) it else 0.25f }
                    val next = (prev + (targetLevel - prev) * 0.38f).coerceIn(0.08f, 1f)
                    smoothedBars[i] = next
                    val barH = (h * next).coerceAtLeast(2.3.dp.toPx())
                    val x = i * (barW + gap)
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, h - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            VisualizerStyle.OSCILLOSCOPE -> {
                val path = Path()
                val pts = frame.waveform
                val count = pts.size.coerceAtLeast(2)
                for (i in 0 until count) {
                    val x = w * (i / (count - 1f))
                    val raw = pts.getOrElse(i) { 0f }.let { if (it.isFinite()) it else 0f }
                    val amp = if (activeSignal) (raw * sensitivity).let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f } else 0f
                    val y = centerY + amp * (h * 0.44f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = barColor,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            VisualizerStyle.MINIMAL_PULSE -> {
                val radius = if (activeSignal) {
                    val scaled = h * 0.16f + safeRms * sensitivity * h * 0.28f
                    if (scaled.isFinite()) scaled.coerceIn(3.dp.toPx(), (h * 0.45f).coerceAtLeast(3.dp.toPx())) else h * 0.20f
                } else {
                    h * 0.20f
                }
                drawCircle(
                    color = barColor.copy(alpha = 0.25f),
                    radius = (radius * 1.45f).coerceAtMost(h * 0.48f),
                    center = Offset(w * 0.5f, centerY)
                )
                drawCircle(
                    color = barColor,
                    radius = radius,
                    center = Offset(w * 0.5f, centerY)
                )
            }

            VisualizerStyle.CIRCULAR_SPECTRUM -> {
                val cx = w * 0.5f
                val cy = centerY
                val innerR = h * 0.22f
                val count = 12
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i / count).toFloat()
                    val len = if (activeSignal) {
                        val bandIdx = (i * frame.bands.size / count).coerceIn(0, frame.bands.lastIndex)
                        val bandVal = frame.bands[bandIdx].let { if (it.isFinite()) it else 0f }
                        val rawLen = bandVal * sensitivity * h * 0.24f
                        val maxLen = (h * 0.25f).coerceAtLeast(2.dp.toPx())
                        if (rawLen.isFinite()) rawLen.coerceIn(2.dp.toPx(), maxLen) else 2.dp.toPx()
                    } else {
                        2.dp.toPx()
                    }
                    val sx = cx + cos(angle) * innerR
                    val sy = cy + sin(angle) * innerR
                    val ex = cx + cos(angle) * (innerR + len)
                    val ey = cy + sin(angle) * (innerR + len)
                    drawLine(
                        color = barColor,
                        start = Offset(sx, sy),
                        end = Offset(ex, ey),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            VisualizerStyle.DISABLED -> Unit
        }
    }
}
