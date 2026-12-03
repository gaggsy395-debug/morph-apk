package com.example.ui.effects

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws a soft, multi-layered floating drop shadow behind translucent glass surfaces.
 *
 * The interior of the target surface is excluded via [ClipOp.Difference] (with a slight inset so
 * it meets the border cleanly without seams), keeping translucent glass bright and un-muddied
 * while casting outward ambient and directional drop shadows onto background layers.
 */
@Composable
fun Modifier.floatingGlassShadow(
    cornerRadius: Dp,
    shadowIntensity: Float,
    surfaceWidth: Dp? = null,
    surfaceHeight: Dp? = null,
    elevationScale: Float = 1f,
    backgroundColor: Color = Color.Black
): Modifier {
    val clampedIntensity = shadowIntensity.coerceIn(0f, 1f)
    if (clampedIntensity <= 0.01f) return this

    val isLightSurface = backgroundColor.luminance() > 0.45f
    val shadowBaseColor = if (isLightSurface) {
        Color(0xFF0C1829)
    } else {
        androidx.compose.ui.graphics.lerp(Color.Black, backgroundColor, 0.18f)
    }
    val themeAlphaScale = if (isLightSurface) 0.44f else 1f

    val cutoutPath = remember { Path() }
    val frameworkPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            style = android.graphics.Paint.Style.FILL
        }
    }

    return this.drawBehind {
        val targetW = surfaceWidth?.toPx() ?: size.width
        val targetH = surfaceHeight?.toPx() ?: size.height
        val left = (size.width - targetW) * 0.5f
        val top = (size.height - targetH) * 0.5f
        val radiusPx = cornerRadius.toPx().coerceAtLeast(0f)

        drawMultiLayerFloatingShadow(
            left = left,
            top = top,
            width = targetW,
            height = targetH,
            cornerRadiusPx = radiusPx,
            intensity = clampedIntensity * themeAlphaScale,
            elevationScale = elevationScale.coerceIn(0.35f, 1.35f),
            shadowBaseColor = shadowBaseColor,
            cutoutPath = cutoutPath,
            frameworkPaint = frameworkPaint
        )
    }
}

private fun DrawScope.drawMultiLayerFloatingShadow(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    cornerRadiusPx: Float,
    intensity: Float,
    elevationScale: Float,
    shadowBaseColor: Color,
    cutoutPath: Path,
    frameworkPaint: android.graphics.Paint
) {
    if (width <= 1f || height <= 1f || intensity <= 0.005f) return

    val insetPx = 1.2.dp.toPx().coerceAtMost(minOf(width, height) * 0.1f)
    val cutoutRadius = (cornerRadiusPx - insetPx).coerceAtLeast(0f)
    cutoutPath.reset()
    cutoutPath.addRoundRect(
        RoundRect(
            rect = Rect(
                left = left + insetPx,
                top = top + insetPx,
                right = left + width - insetPx,
                bottom = top + height - insetPx
            ),
            cornerRadius = CornerRadius(cutoutRadius, cutoutRadius)
        )
    )

    clipPath(path = cutoutPath, clipOp = ClipOp.Difference) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas

                // 1. Soft diffuse ambient elevation shadow
                val ambientBlur = (26.dp.toPx() * elevationScale).coerceAtLeast(3f)
                val ambientSpread = 2.5.dp.toPx() * elevationScale
                val ambientOffsetY = 9.dp.toPx() * elevationScale
                frameworkPaint.color = shadowBaseColor
                    .copy(alpha = (0.22f * intensity).coerceIn(0f, 0.36f))
                    .toArgb()
                frameworkPaint.maskFilter = BlurMaskFilter(ambientBlur, BlurMaskFilter.Blur.NORMAL)
                native.drawRoundRect(
                    left - ambientSpread,
                    top - ambientSpread * 0.25f + ambientOffsetY,
                    left + width + ambientSpread,
                    top + height + ambientSpread + ambientOffsetY,
                    cornerRadiusPx,
                    cornerRadiusPx,
                    frameworkPaint
                )

                // 2. Gentle directional drop shadow
                val keyBlur = (12.dp.toPx() * elevationScale).coerceAtLeast(2f)
                val keyOffsetY = 5.5.dp.toPx() * elevationScale
                val keyInset = 2.dp.toPx()
                frameworkPaint.color = shadowBaseColor
                    .copy(alpha = (0.20f * intensity).coerceIn(0f, 0.34f))
                    .toArgb()
                frameworkPaint.maskFilter = BlurMaskFilter(keyBlur, BlurMaskFilter.Blur.NORMAL)
                native.drawRoundRect(
                    left + keyInset,
                    top + keyOffsetY,
                    left + width - keyInset,
                    top + height + keyOffsetY,
                    cornerRadiusPx,
                    cornerRadiusPx,
                    frameworkPaint
                )

                // 3. Subtle contact rim shadow
                val contactBlur = (3.5.dp.toPx() * elevationScale).coerceAtLeast(1f)
                val contactOffsetY = 1.8.dp.toPx() * elevationScale
                frameworkPaint.color = shadowBaseColor
                    .copy(alpha = (0.15f * intensity).coerceIn(0f, 0.26f))
                    .toArgb()
                frameworkPaint.maskFilter = BlurMaskFilter(contactBlur, BlurMaskFilter.Blur.NORMAL)
                native.drawRoundRect(
                    left,
                    top + contactOffsetY,
                    left + width,
                    top + height + contactOffsetY,
                    cornerRadiusPx,
                    cornerRadiusPx,
                    frameworkPaint
                )

                frameworkPaint.maskFilter = null
            }
        } else {
            // Smooth stepped fallback for API 24–27
            val steps = 8
            val maxSpreadPx = 20.dp.toPx() * elevationScale
            val maxOffsetYPx = 9.dp.toPx() * elevationScale
            for (i in 0 until steps) {
                val t = i / (steps - 1f)
                val spread = maxSpreadPx * t
                val offsetY = maxOffsetYPx * (0.2f + 0.8f * t)
                val falloff = (1f - t) * (1f - t)
                val stepAlpha = (0.048f * intensity * (0.35f + 0.65f * falloff)).coerceIn(0f, 0.14f)
                val stepRadius = cornerRadiusPx + spread * 0.75f
                drawRoundRect(
                    color = shadowBaseColor.copy(alpha = stepAlpha),
                    topLeft = Offset(left - spread, top - spread * 0.35f + offsetY),
                    size = Size(width + spread * 2f, height + spread * 1.45f),
                    cornerRadius = CornerRadius(stepRadius, stepRadius)
                )
            }
        }
    }
}
