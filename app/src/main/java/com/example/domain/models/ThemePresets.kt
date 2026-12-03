package com.example.domain.models

import com.example.core.design.MorphFontChoice
import com.example.core.design.MorphFontWeightChoice

object ThemePresets {
    val MidnightGlass = ThemeConfig(
        id = "midnight_glass",
        name = "Midnight Glass",
        isBuiltIn = true,
        colors = ThemeColors(
            deepBackground = 0xFF030711,
            midnightNavy = 0xFF081321,
            secondaryNavy = 0xFF0D1D30,
            ambientBlue = 0xFF193B60,
            glassSurface = 0xFF101C2B,
            glassHighlight = 0xFFA8C7E8,
            primaryText = 0xFFF4F7FC,
            secondaryText = 0xFF9AA8BA,
            mutedText = 0xFF657487,
            activeAccent = 0xFF83B4FF
        ),
        background = BackgroundSettings(
            mode = BackgroundMode.DYNAMIC_ARTWORK,
            blurIntensity = 0.68f,
            blurredCoverBackground = true,
            adaptiveSongTheme = true,
            ambientGlowIntensity = 1.0f,
            vignetteIntensity = 0.55f,
            grainIntensity = 0.06f
        ),
        carousel = CarouselSettings(
            arrangement = CarouselArrangement.CLASSIC_COVER_FLOW,
            glassTransparency = 0.76f,
            borderOpacity = 0.28f,
            reflectionIntensity = 0.48f,
            shadowIntensity = 0.50f
        )
    )

    val Amoled = ThemeConfig(
        id = "amoled",
        name = "AMOLED",
        isBuiltIn = true,
        colors = ThemeColors(
            deepBackground = 0xFF000000,
            midnightNavy = 0xFF020203,
            secondaryNavy = 0xFF09090C,
            ambientBlue = 0xFF1A1D24,
            glassSurface = 0xFF090A0D,
            glassHighlight = 0xFF7B8291,
            primaryText = 0xFFFFFFFF,
            secondaryText = 0xFFA2A8B4,
            mutedText = 0xFF5D626E,
            activeAccent = 0xFFD9E3F2
        ),
        background = BackgroundSettings(
            mode = BackgroundMode.FIXED_THEME,
            solidColor = 0xFF000000,
            ambientGlowIntensity = 0.25f,
            vignetteIntensity = 0.85f,
            grainIntensity = 0f,
            animatedAmbient = false
        ),
        carousel = CarouselSettings(
            glassTransparency = 0.86f,
            borderOpacity = 0.18f,
            reflectionIntensity = 0.24f,
            shadowIntensity = 0.24f
        ),
        playbackBar = PlaybackBarSettings(
            glassTransparency = 0.84f,
            borderIntensity = 0.20f
        )
    )

    val Crimson = ThemeConfig(
        id = "crimson",
        name = "Crimson",
        isBuiltIn = true,
        colors = ThemeColors(
            deepBackground = 0xFF070204,
            midnightNavy = 0xFF15040A,
            secondaryNavy = 0xFF250811,
            ambientBlue = 0xFF5C1427,
            glassSurface = 0xFF19070D,
            glassHighlight = 0xFFE696A8,
            primaryText = 0xFFFDF2F4,
            secondaryText = 0xFFC295A0,
            mutedText = 0xFF78515C,
            activeAccent = 0xFFFF5C7C
        ),
        background = BackgroundSettings(
            mode = BackgroundMode.FIXED_THEME,
            ambientGlowIntensity = 1.05f,
            vignetteIntensity = 0.72f,
            grainIntensity = 0.08f
        ),
        carousel = CarouselSettings(
            glassTransparency = 0.76f,
            borderOpacity = 0.28f,
            reflectionIntensity = 0.48f,
            shadowIntensity = 0.50f
        )
    )

    val Emerald = ThemeConfig(
        id = "emerald",
        name = "Emerald",
        isBuiltIn = true,
        colors = ThemeColors(
            deepBackground = 0xFF020A07,
            midnightNavy = 0xFF061A12,
            secondaryNavy = 0xFF0B2B1E,
            ambientBlue = 0xFF14563F,
            glassSurface = 0xFF092118,
            glassHighlight = 0xFF90DEC3,
            primaryText = 0xFFEFFAF5,
            secondaryText = 0xFF9BC2B4,
            mutedText = 0xFF56786B,
            activeAccent = 0xFF4CE3AD
        ),
        background = BackgroundSettings(
            mode = BackgroundMode.FIXED_THEME,
            ambientGlowIntensity = 1.0f,
            vignetteIntensity = 0.68f,
            grainIntensity = 0.07f
        ),
        carousel = CarouselSettings(
            glassTransparency = 0.76f,
            borderOpacity = 0.27f,
            reflectionIntensity = 0.50f,
            shadowIntensity = 0.48f
        )
    )

    val Frost = ThemeConfig(
        id = "frost",
        name = "Frost",
        isBuiltIn = true,
        colors = ThemeColors(
            deepBackground = 0xFFD9E3EF,
            midnightNavy = 0xFFE8EFF8,
            secondaryNavy = 0xFFF4F8FD,
            ambientBlue = 0xFFB0CAE8,
            glassSurface = 0xFFFFFFFF,
            glassHighlight = 0xFFFFFFFF,
            primaryText = 0xFF0E1B2B,
            secondaryText = 0xFF465B74,
            mutedText = 0xFF7B8FA7,
            activeAccent = 0xFF286BE6
        ),
        background = BackgroundSettings(
            mode = BackgroundMode.FIXED_THEME,
            ambientGlowIntensity = 0.85f,
            vignetteIntensity = 0.25f,
            grainIntensity = 0.03f
        ),
        carousel = CarouselSettings(
            glassTransparency = 0.74f,
            borderOpacity = 0.52f,
            reflectionIntensity = 0.62f,
            shadowIntensity = 0.24f
        ),
        playbackBar = PlaybackBarSettings(
            glassTransparency = 0.76f,
            borderIntensity = 0.48f
        )
    )

    val Vintage = ThemeConfig(
        id = "vintage",
        name = "Vintage",
        isBuiltIn = true,
        colors = ThemeColors(
            deepBackground = 0xFF100C09,
            midnightNavy = 0xFF1D1611,
            secondaryNavy = 0xFF2B2018,
            ambientBlue = 0xFF664425,
            glassSurface = 0xFF201812,
            glassHighlight = 0xFFE5BF8A,
            primaryText = 0xFFF5EAD8,
            secondaryText = 0xFFC2AE90,
            mutedText = 0xFF7D6951,
            activeAccent = 0xFFE5A952
        ),
        background = BackgroundSettings(
            mode = BackgroundMode.FIXED_THEME,
            ambientGlowIntensity = 0.95f,
            vignetteIntensity = 0.76f,
            grainIntensity = 0.22f
        ),
        carousel = CarouselSettings(
            glassTransparency = 0.78f,
            borderOpacity = 0.26f,
            reflectionIntensity = 0.40f,
            shadowIntensity = 0.48f,
            fallbackArtworkStyle = FallbackArtworkStyle.ANALOG_TEXTURE
        ),
        typography = TypographySettings(
            fontFamily = MorphFontChoice.PLAYFAIR_DISPLAY,
            fontWeight = MorphFontWeightChoice.SEMIBOLD,
            letterSpacingSp = 0.35f
        )
    )

    val all: List<ThemeConfig> = listOf(
        MidnightGlass,
        Amoled,
        Crimson,
        Emerald,
        Frost,
        Vintage
    )

    fun byId(id: String): ThemeConfig? = all.firstOrNull { it.id == id }
}
