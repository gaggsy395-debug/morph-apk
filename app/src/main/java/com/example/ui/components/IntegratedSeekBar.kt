package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.models.ProgressIndicatorStyle
import com.example.domain.models.ThemeConfig

@Composable
fun IntegratedSeekBar(
    progress: Float,
    durationMs: Long,
    theme: ThemeConfig,
    isBottom: Boolean,
    onSeekPreview: (Long?) -> Unit,
    onSeekCommit: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = theme.playbackBar.progressStyle
    if (style == ProgressIndicatorStyle.HIDDEN) return

    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val displayedFraction = (if (isDragging) dragFraction else progress).coerceIn(0f, 1f)
    val accent = theme.colors.activeAccentColor
    val highlight = theme.colors.glassHighlightColor
    val trackColor = highlight.copy(alpha = 0.16f)

    Box(
        contentAlignment = if (isBottom) Alignment.BottomCenter else Alignment.TopCenter,
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp) // Generous invisible touch strip for effortless seeking
            .padding(horizontal = (theme.playbackBar.cornerRadiusDp * 0.90f).coerceAtLeast(20f).dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    onSeekCommit((frac * durationMs).toLong())
                }
            }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                        dragFraction = frac
                        onSeekPreview((frac * durationMs).toLong())
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / widthPx).coerceIn(0f, 1f)
                        dragFraction = frac
                        onSeekPreview((frac * durationMs).toLong())
                    },
                    onDragEnd = {
                        isDragging = false
                        onSeekPreview(null)
                        onSeekCommit((dragFraction * durationMs).toLong())
                    },
                    onDragCancel = {
                        isDragging = false
                        onSeekPreview(null)
                    }
                )
            }
            .testTag("integrated_seek_bar")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
        ) {
            val y = if (isBottom) size.height - 0.9.dp.toPx() else 0.9.dp.toPx()
            val endX = size.width * displayedFraction
            val stroke = if (isDragging) 1.85.dp.toPx() else 1.45.dp.toPx()

            drawLine(
                color = trackColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )

            if (endX > 0f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        0f to accent.copy(alpha = 0.72f),
                        0.78f to accent,
                        1f to Color.White.copy(alpha = 0.92f)
                    ),
                    start = Offset(0f, y),
                    end = Offset(endX, y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )

                if (style == ProgressIndicatorStyle.TOP_LINE_GLOW || isDragging) {
                    drawCircle(
                        color = accent.copy(alpha = if (isDragging) 0.30f else 0.18f),
                        radius = if (isDragging) 5.5.dp.toPx() else 3.4.dp.toPx(),
                        center = Offset(endX, y)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.94f),
                        radius = if (isDragging) 2.4.dp.toPx() else 1.7.dp.toPx(),
                        center = Offset(endX, y)
                    )
                }
            }
        }
    }
}
