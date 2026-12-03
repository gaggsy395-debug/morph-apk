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
            .maximumColorCount(16)
            .generate()

        val dominantPop = palette.dominantSwatch?.population ?: 0
        val rawDominant = palette.getDarkMutedColor(
            palette.getMutedColor(
                palette.getDominantColor(0xFF0D1D30.toInt())
            )
        )

        val vibrantSwatch = palette.vibrantSwatch
        val lightVibrantSwatch = palette.lightVibrantSwatch
        val darkVibrantSwatch = palette.darkVibrantSwatch
        val mutedSwatch = palette.mutedSwatch

        val bestVibrant = when {
            vibrantSwatch != null && vibrantSwatch.population * 7 >= dominantPop -> vibrantSwatch.rgb
            lightVibrantSwatch != null && lightVibrantSwatch.population * 7 >= dominantPop -> lightVibrantSwatch.rgb
            darkVibrantSwatch != null && darkVibrantSwatch.population * 6 >= dominantPop -> darkVibrantSwatch.rgb
            else -> null
        }

        val rawAccent = bestVibrant
            ?: mutedSwatch?.rgb
            ?: palette.getVibrantColor(0xFF83B4FF.toInt())

        val rawMuted = palette.getDarkVibrantColor(
            palette.getMutedColor(
                palette.getDarkMutedColor(0xFF193B60.toInt())
            )
        )

        val darkenedDominant = refineBackgroundTone(
            argb = rawDominant,
            minSaturation = 0.16f,
            maxSaturation = 0.48f,
            minLightness = 0.045f,
            maxLightness = 0.105f
        )
        val refinedMuted = refineBackgroundTone(
            argb = rawMuted,
            minSaturation = 0.22f,
            maxSaturation = 0.56f,
            minLightness = 0.11f,
            maxLightness = 0.22f
        )
        val refinedAccent = refineAccentTone(rawAccent)

        return ExtractedColors(
            dominant = (darkenedDominant.toLong() and 0xFFFFFFFFL),
            accent = (refinedAccent.toLong() and 0xFFFFFFFFL),
            muted = (refinedMuted.toLong() and 0xFFFFFFFFL)
        )
    }

    private fun refineBackgroundTone(
        argb: Int,
        minSaturation: Float,
        maxSaturation: Float,
        minLightness: Float,
        maxLightness: Float
    ): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        // Retain subtle hue even on near-monochrome covers instead of flat grey/black
        hsl[1] = if (hsl[1] < 0.06f) minSaturation * 0.55f else hsl[1].coerceIn(minSaturation, maxSaturation)
        hsl[2] = (hsl[2] * 0.42f).coerceIn(minLightness, maxLightness)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun refineAccentTone(argb: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        hsl[1] = hsl[1].coerceIn(0.36f, 0.76f)
        hsl[2] = hsl[2].coerceIn(0.58f, 0.78f)
        return ColorUtils.HSLToColor(hsl)
    }
}
