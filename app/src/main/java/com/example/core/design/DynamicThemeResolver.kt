package com.example.core.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.domain.models.BackgroundMode
import com.example.domain.models.Song
import com.example.domain.models.ThemeColors
import com.example.domain.models.ThemeConfig
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Computes cohesive glassmorphism ThemeColors adapted to the currently playing song's
 * extracted artwork palette (or deterministic track palette when artwork is absent).
 */
object DynamicThemeResolver {

    fun resolveColors(baseTheme: ThemeConfig, activeSong: Song?): ThemeColors {
        if (baseTheme.background.mode != BackgroundMode.DYNAMIC_ARTWORK ||
            !baseTheme.background.adaptiveSongTheme ||
            activeSong == null
        ) {
            return baseTheme.colors
        }

        val (domArgb, mutedArgb, accentArgb) = extractSongArgbTriple(activeSong)

        val accentHsl = rgbToHsl(accentArgb)
        val mutedHsl = rgbToHsl(mutedArgb)
        val domHsl = rgbToHsl(domArgb)

        val baseThemeHue = blendHue(domHsl[0], mutedHsl[0], 0.52f)
        val hueDiff = hueDistance(baseThemeHue, accentHsl[0])
        // Prevent tiny outlier highlights (e.g. small yellow badge on a cool/crimson cover) from clashing
        val harmonizedHue = if (hueDiff > 55f) {
            blendHue(baseThemeHue, accentHsl[0], 0.36f)
        } else {
            blendHue(baseThemeHue, accentHsl[0], 0.72f)
        }
        val complementaryHue = blendHue(mutedHsl[0], harmonizedHue, 0.44f)

        val deep = hslColor(
            hue = domHsl[0],
            sat = domHsl[1].coerceIn(0.18f, 0.52f),
            light = domHsl[2].coerceIn(0.045f, 0.105f)
        )
        val midnight = hslColor(
            hue = mutedHsl[0],
            sat = mutedHsl[1].coerceIn(0.24f, 0.58f),
            light = (mutedHsl[2] * 0.76f).coerceIn(0.085f, 0.175f)
        )
        val secondary = hslColor(
            hue = complementaryHue,
            sat = ((mutedHsl[1] + accentHsl[1]) * 0.46f).coerceIn(0.24f, 0.60f),
            light = (mutedHsl[2] * 1.12f).coerceIn(0.135f, 0.24f)
        )
        val ambient = hslColor(
            hue = baseThemeHue,
            sat = ((mutedHsl[1] + domHsl[1]) * 0.56f).coerceIn(0.30f, 0.68f),
            light = (mutedHsl[2] * 1.55f).coerceIn(0.20f, 0.34f)
        )
        val glassSurface = hslColor(
            hue = blendHue(domHsl[0], mutedHsl[0], 0.42f),
            sat = ((domHsl[1] + mutedHsl[1]) * 0.48f).coerceIn(0.18f, 0.46f),
            light = ((domHsl[2] + mutedHsl[2]) * 0.62f).coerceIn(0.10f, 0.20f)
        )
        val glassHighlight = hslColor(
            hue = harmonizedHue,
            sat = (accentHsl[1] * 0.42f).coerceIn(0.16f, 0.48f),
            light = 0.86f
        )
        val activeAccent = hslColor(
            hue = harmonizedHue,
            sat = accentHsl[1].coerceIn(0.42f, 0.82f),
            light = accentHsl[2].coerceIn(0.62f, 0.79f)
        )
        val primaryText = hslColor(
            hue = harmonizedHue,
            sat = (accentHsl[1] * 0.16f).coerceIn(0.03f, 0.16f),
            light = 0.965f
        )
        val secondaryText = hslColor(
            hue = harmonizedHue,
            sat = (accentHsl[1] * 0.22f).coerceIn(0.05f, 0.22f),
            light = 0.75f
        )
        val mutedText = hslColor(
            hue = mutedHsl[0],
            sat = (mutedHsl[1] * 0.28f).coerceIn(0.06f, 0.24f),
            light = 0.52f
        )

        return ThemeColors(
            deepBackground = deep,
            midnightNavy = midnight,
            secondaryNavy = secondary,
            ambientBlue = ambient,
            glassSurface = glassSurface,
            glassHighlight = glassHighlight,
            primaryText = primaryText,
            secondaryText = secondaryText,
            mutedText = mutedText,
            activeAccent = activeAccent
        )
    }

    private fun extractSongArgbTriple(song: Song): Triple<Int, Int, Int> {
        val dom = song.dominantColor?.toInt()
        val muted = song.mutedColor?.toInt()
        val accent = song.accentColor?.toInt()
        if (dom != null && muted != null && accent != null) {
            return Triple(dom, muted, accent)
        }

        val seed = (song.id + "|" + song.title + "|" + song.artist).hashCode()
        val baseHue = Random(seed).nextFloat() * 360f
        val d = hslToArgb(baseHue, 0.44f, 0.085f)
        val m = hslToArgb((baseHue + 28f) % 360f, 0.52f, 0.18f)
        val a = hslToArgb((baseHue + 36f) % 360f, 0.68f, 0.68f)
        return Triple(dom ?: d, muted ?: m, accent ?: a)
    }

    private fun hslColor(hue: Float, sat: Float, light: Float): Long {
        val argb = hslToArgb(
            ((hue % 360f) + 360f) % 360f,
            sat.coerceIn(0f, 1f),
            light.coerceIn(0f, 1f)
        )
        return argb.toLong() and 0xFFFFFFFFL
    }

    private fun rgbToHsl(argb: Int): FloatArray {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f

        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val l = (max + min) * 0.5f

        val s = if (delta == 0f) {
            0f
        } else {
            delta / (1f - abs(2f * l - 1f)).coerceAtLeast(0.0001f)
        }

        var h = when {
            delta == 0f -> 0f
            max == r -> ((g - b) / delta) % 6f
            max == g -> ((b - r) / delta) + 2f
            else -> ((r - g) / delta) + 4f
        } * 60f
        if (h < 0f) h += 360f

        return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    private fun hslToArgb(hue: Float, sat: Float, light: Float): Int {
        val c = (1f - abs(2f * light - 1f)) * sat
        val x = c * (1f - abs(((hue / 60f) % 2f) - 1f))
        val m = light - c * 0.5f

        val (r1, g1, b1) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun hueDistance(h1: Float, h2: Float): Float {
        val diff = abs(h2 - h1) % 360f
        return if (diff > 180f) 360f - diff else diff
    }

    private fun blendHue(h1: Float, h2: Float, fraction: Float): Float {
        var diff = h2 - h1
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return ((h1 + diff * fraction) % 360f + 360f) % 360f
    }
}

@Composable
fun rememberAdaptedTheme(
    baseTheme: ThemeConfig,
    activeSong: Song?
): ThemeConfig {
    val target = DynamicThemeResolver.resolveColors(baseTheme, activeSong)
    val animDuration = if (baseTheme.behavior.reducedMotion) 180 else 850

    val deep by animateColorAsState(Color(target.deepBackground), tween(animDuration), label = "th_deep")
    val midnight by animateColorAsState(Color(target.midnightNavy), tween(animDuration), label = "th_midnight")
    val secondary by animateColorAsState(Color(target.secondaryNavy), tween(animDuration), label = "th_secondary")
    val ambient by animateColorAsState(Color(target.ambientBlue), tween(animDuration), label = "th_ambient")
    val glassSurface by animateColorAsState(Color(target.glassSurface), tween(animDuration), label = "th_surface")
    val glassHighlight by animateColorAsState(Color(target.glassHighlight), tween(animDuration), label = "th_highlight")
    val primaryText by animateColorAsState(Color(target.primaryText), tween(animDuration), label = "th_p_text")
    val secondaryText by animateColorAsState(Color(target.secondaryText), tween(animDuration), label = "th_s_text")
    val mutedText by animateColorAsState(Color(target.mutedText), tween(animDuration), label = "th_m_text")
    val activeAccent by animateColorAsState(Color(target.activeAccent), tween(animDuration), label = "th_accent")

    return baseTheme.copy(
        colors = ThemeColors(
            deepBackground = deep.toArgb().toLong() and 0xFFFFFFFFL,
            midnightNavy = midnight.toArgb().toLong() and 0xFFFFFFFFL,
            secondaryNavy = secondary.toArgb().toLong() and 0xFFFFFFFFL,
            ambientBlue = ambient.toArgb().toLong() and 0xFFFFFFFFL,
            glassSurface = glassSurface.toArgb().toLong() and 0xFFFFFFFFL,
            glassHighlight = glassHighlight.toArgb().toLong() and 0xFFFFFFFFL,
            primaryText = primaryText.toArgb().toLong() and 0xFFFFFFFFL,
            secondaryText = secondaryText.toArgb().toLong() and 0xFFFFFFFFL,
            mutedText = mutedText.toArgb().toLong() and 0xFFFFFFFFL,
            activeAccent = activeAccent.toArgb().toLong() and 0xFFFFFFFFL
        )
    )
}
