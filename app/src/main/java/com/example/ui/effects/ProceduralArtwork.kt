package com.example.ui.effects

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.example.core.design.MorphFonts
import com.example.domain.models.FallbackArtworkStyle
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import kotlin.math.abs
import kotlin.random.Random

@Composable
fun ProceduralArtwork(
    song: Song,
    style: FallbackArtworkStyle,
    theme: ThemeConfig,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val seed = remember(song.id, song.title, song.artist) {
        (song.id + "|" + song.title + "|" + song.artist).hashCode()
    }

    val palette = remember(seed, style, theme.colors) {
        val rng = Random(seed)
        val baseHue = rng.nextFloat() * 360f
        when (style) {
            FallbackArtworkStyle.MONOCHROMATIC -> {
                val base = theme.colors.ambientBlueColor
                listOf(
                    theme.colors.midnightNavyColor,
                    base.copy(alpha = 0.85f),
                    theme.colors.glassHighlightColor.copy(alpha = 0.45f)
                )
            }
            FallbackArtworkStyle.ANALOG_TEXTURE -> {
                val c1 = Color(ColorUtils.HSLToColor(floatArrayOf((baseHue + 20f) % 360f, 0.34f, 0.16f)))
                val c2 = Color(ColorUtils.HSLToColor(floatArrayOf((baseHue + 45f) % 360f, 0.42f, 0.28f)))
                val c3 = Color(ColorUtils.HSLToColor(floatArrayOf((baseHue + 10f) % 360f, 0.25f, 0.62f)))
                listOf(c1, c2, c3)
            }
            else -> {
                val c1 = Color(ColorUtils.HSLToColor(floatArrayOf(baseHue, 0.48f, 0.16f)))
                val c2 = Color(ColorUtils.HSLToColor(floatArrayOf((baseHue + 38f) % 360f, 0.56f, 0.30f)))
                val c3 = Color(ColorUtils.HSLToColor(floatArrayOf((baseHue + 185f) % 360f, 0.52f, 0.52f)))
                listOf(c1, c2, c3)
            }
        }
    }

    val monogram = remember(song.title, song.artist) {
        val words = song.title.trim().split(" ", "_", "-").filter { it.isNotBlank() }
        when {
            words.size >= 2 -> "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
            words.size == 1 && words[0].length >= 2 -> words[0].take(2).uppercase()
            else -> song.title.take(1).uppercase().ifBlank { "M" }
        }
    }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val rng = Random(seed)

            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(palette[0], palette[1]),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )

            when (style) {
                FallbackArtworkStyle.ABSTRACT_GRADIENT -> {
                    val c1 = Offset(w * (0.25f + rng.nextFloat() * 0.5f), h * (0.2f + rng.nextFloat() * 0.4f))
                    val c2 = Offset(w * (0.2f + rng.nextFloat() * 0.6f), h * (0.5f + rng.nextFloat() * 0.4f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to palette[2].copy(alpha = 0.65f),
                            1f to Color.Transparent,
                            center = c1,
                            radius = w * 0.72f
                        ),
                        radius = w * 0.72f,
                        center = c1
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to palette[1].copy(alpha = 0.75f),
                            1f to Color.Transparent,
                            center = c2,
                            radius = w * 0.65f
                        ),
                        radius = w * 0.65f,
                        center = c2
                    )
                }

                FallbackArtworkStyle.MINIMAL_GEOMETRIC -> {
                    val center = Offset(w * 0.5f, h * 0.5f)
                    val radius = minOf(w, h) * 0.34f
                    drawCircle(
                        color = palette[2].copy(alpha = 0.38f),
                        radius = radius,
                        center = center
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.25f),
                        radius = radius * 1.32f,
                        center = center,
                        style = Stroke(width = (w * 0.014f).coerceAtLeast(1.5f))
                    )
                    val splitY = h * (0.42f + (abs(seed % 20) / 100f))
                    drawRect(
                        color = palette[0].copy(alpha = 0.42f),
                        topLeft = Offset(0f, splitY),
                        size = Size(w, h - splitY)
                    )
                }

                FallbackArtworkStyle.ANALOG_TEXTURE -> {
                    val center = Offset(w * 0.5f, h * 0.5f)
                    val maxR = minOf(w, h) * 0.44f
                    for (i in 1..6) {
                        drawCircle(
                            color = palette[2].copy(alpha = 0.14f),
                            radius = maxR * (i / 6f),
                            center = center,
                            style = Stroke(width = 1.2f)
                        )
                    }
                    drawLine(
                        color = palette[2].copy(alpha = 0.35f),
                        start = Offset(w * 0.12f, h * 0.82f),
                        end = Offset(w * 0.88f, h * 0.82f),
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                }

                FallbackArtworkStyle.MONOCHROMATIC -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to Color.White.copy(alpha = 0.22f),
                            0.7f to palette[2].copy(alpha = 0.12f),
                            1f to Color.Transparent,
                            center = Offset(w * 0.5f, h * 0.38f),
                            radius = w * 0.65f
                        ),
                        radius = w * 0.65f,
                        center = Offset(w * 0.5f, h * 0.38f)
                    )
                }

                FallbackArtworkStyle.TYPOGRAPHY -> {
                    drawCircle(
                        color = palette[2].copy(alpha = 0.16f),
                        radius = w * 0.48f,
                        center = Offset(w * 0.85f, h * 0.15f)
                    )
                }
            }
        }

        if (style == FallbackArtworkStyle.TYPOGRAPHY && !compact) {
            Text(
                text = monogram,
                fontFamily = MorphFonts.resolve(theme.typography.fontFamily),
                fontWeight = FontWeight.SemiBold,
                fontSize = 34.sp,
                letterSpacing = 3.sp,
                color = Color.White.copy(alpha = 0.84f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(8.dp)
            )
        }
    }
}
