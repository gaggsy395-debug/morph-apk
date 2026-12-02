package com.example.data.artwork

import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette

data class ExtractedColors(
    val dominant: Long,
    val accent: Long,
    val muted: Long
)

object DynamicColorExtractor {
    fun extract(bitmap: Bitmap): ExtractedColors {
        val palette = Palette.from(bitmap)
            .maximumColorCount(14)
            .generate()

        val rawDominant = palette.getDarkMutedColor(
            palette.getMutedColor(
                palette.getDominantColor(0xFF0D1D30.toInt())
            )
        )
        val dominantPop = palette.dominantSwatch?.population ?: 0
        val vibrantSwatch = palette.vibrantSwatch
        val lightVibrantSwatch = palette.lightVibrantSwatch
        val bestVibrant = when {
            vibrantSwatch != null && vibrantSwatch.population * 6 >= dominantPop -> vibrantSwatch.rgb
            lightVibrantSwatch != null && lightVibrantSwatch.population * 6 >= dominantPop -> lightVibrantSwatch.rgb
            else -> null
        }
        val rawAccent = bestVibrant ?: palette.getMutedColor(
            palette.getVibrantColor(0xFF83B4FF.toInt())
        )
        val rawMuted = palette.getDarkVibrantColor(
            palette.getDarkMutedColor(0xFF193B60.toInt())
        )

        val darkenedDominant = refineBackgroundTone(rawDominant, maxSaturation = 0.42f, targetLightness = 0.08f)
        val refinedMuted = refineBackgroundTone(rawMuted, maxSaturation = 0.50f, targetLightness = 0.19f)
        val refinedAccent = refineAccentTone(rawAccent)

        return ExtractedColors(
            dominant = (darkenedDominant.toLong() and 0xFFFFFFFFL),
            accent = (refinedAccent.toLong() and 0xFFFFFFFFL),
            muted = (refinedMuted.toLong() and 0xFFFFFFFFL)
        )
    }

    private fun refineBackgroundTone(
        argb: Int,
        maxSaturation: Float,
        targetLightness: Float
    ): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        hsl[1] = hsl[1].coerceAtMost(maxSaturation)
        hsl[2] = (hsl[2] * 0.45f).coerceIn(0.03f, targetLightness)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun refineAccentTone(argb: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        hsl[1] = hsl[1].coerceIn(0.32f, 0.72f)
        hsl[2] = hsl[2].coerceIn(0.58f, 0.78f)
        return ColorUtils.HSLToColor(hsl)
    }
}
