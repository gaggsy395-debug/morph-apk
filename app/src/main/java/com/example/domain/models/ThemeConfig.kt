package com.example.domain.models

import androidx.compose.ui.graphics.Color
import com.example.core.design.MorphFontChoice
import com.example.core.design.MorphFontWeightChoice
import com.example.core.design.MorphTextAlignChoice

enum class BackgroundMode(val displayName: String) {
    DYNAMIC_ARTWORK("Dynamic Artwork"),
    FIXED_THEME("Fixed Theme"),
    CUSTOM_IMAGE("Custom Image"),
    SOLID_COLOR("Solid Color"),
    CUSTOM_GRADIENT("Custom Gradient")
}

enum class CarouselArrangement(val displayName: String) {
    CLASSIC_COVER_FLOW("Classic 3D Cover Flow"),
    DEEP_PERSPECTIVE("Deep Perspective"),
    CURVED_ARC("Curved Arc"),
    FLOATING_STACK("Floating Stack"),
    MINIMAL_FLAT("Minimal Flat"),
    SINGLE_CARD("Single Card")
}

enum class FallbackArtworkStyle(val displayName: String) {
    ABSTRACT_GRADIENT("Abstract Gradient"),
    MINIMAL_GEOMETRIC("Minimal Geometric"),
    ANALOG_TEXTURE("Analog Texture"),
    MONOCHROMATIC("Monochromatic"),
    TYPOGRAPHY("Typography")
}

enum class ProgressIndicatorStyle(val displayName: String) {
    TOP_LINE_GLOW("Top Glow Line"),
    TOP_LINE_MINIMAL("Top Minimal Line"),
    BOTTOM_LINE("Bottom Line"),
    HIDDEN("Hidden")
}

enum class ControlIconStyle(val displayName: String) {
    ROUNDED("Rounded"),
    OUTLINED("Outlined"),
    SHARP("Minimal Sharp")
}

enum class PlayButtonShape(val displayName: String) {
    CIRCLE("Circle"),
    SQUIRCLE("Soft Squircle"),
    PILL("Wide Pill")
}

enum class VisualizerStyle(val displayName: String) {
    WAVEFORM("Waveform"),
    FREQUENCY_BARS("Frequency Bars"),
    OSCILLOSCOPE("Oscilloscope"),
    MINIMAL_PULSE("Minimal Pulse"),
    CIRCULAR_SPECTRUM("Circular Spectrum"),
    DISABLED("Disabled")
}

data class ThemeColors(
    val deepBackground: Long = 0xFF030711,
    val midnightNavy: Long = 0xFF081321,
    val secondaryNavy: Long = 0xFF0D1D30,
    val ambientBlue: Long = 0xFF193B60,
    val glassSurface: Long = 0xFF101C2B,
    val glassHighlight: Long = 0xFFA8C7E8,
    val primaryText: Long = 0xFFF4F7FC,
    val secondaryText: Long = 0xFF9AA8BA,
    val mutedText: Long = 0xFF657487,
    val activeAccent: Long = 0xFF83B4FF
) {
    val deepBackgroundColor: Color get() = Color(deepBackground)
    val midnightNavyColor: Color get() = Color(midnightNavy)
    val secondaryNavyColor: Color get() = Color(secondaryNavy)
    val ambientBlueColor: Color get() = Color(ambientBlue)
    val glassSurfaceColor: Color get() = Color(glassSurface)
    val glassHighlightColor: Color get() = Color(glassHighlight)
    val primaryTextColor: Color get() = Color(primaryText)
    val secondaryTextColor: Color get() = Color(secondaryText)
    val mutedTextColor: Color get() = Color(mutedText)
    val activeAccentColor: Color get() = Color(activeAccent)
}

data class BackgroundSettings(
    val mode: BackgroundMode = BackgroundMode.DYNAMIC_ARTWORK,
    val customImageUri: String? = null,
    val solidColor: Long = 0xFF030711,
    val gradientStartColor: Long = 0xFF081321,
    val gradientEndColor: Long = 0xFF193B60,
    val brightness: Float = 1.0f,
    val blurIntensity: Float = 0.68f,
    val blurredCoverBackground: Boolean = true,
    val adaptiveSongTheme: Boolean = true,
    val ambientGlowIntensity: Float = 1.0f,
    val vignetteIntensity: Float = 0.55f,
    val grainIntensity: Float = 0.08f,
    val animatedAmbient: Boolean = true
)

data class CarouselSettings(
    val arrangement: CarouselArrangement = CarouselArrangement.CLASSIC_COVER_FLOW,
    val cardWidthFraction: Float = 0.50f,
    val cardAspectRatio: Float = 1.56f,
    val cardCornerRadiusDp: Float = 20f,
    val cardSpacingFactor: Float = 1.0f,
    val perspectiveDepth: Float = 1.0f,
    val rotationAngleDeg: Float = 33f,
    val sideCardScale: Float = 0.86f,
    val visibleCardCount: Int = 5,
    val glassTransparency: Float = 0.78f,
    val borderOpacity: Float = 0.28f,
    val reflectionIntensity: Float = 0.48f,
    val shadowIntensity: Float = 0.52f,
    val artworkCornerRadiusDp: Float = 12f,
    val showCardText: Boolean = true,
    val showCardBranding: Boolean = true,
    val fallbackArtworkStyle: FallbackArtworkStyle = FallbackArtworkStyle.ABSTRACT_GRADIENT
)

data class PlaybackBarSettings(
    val widthFraction: Float = 0.86f,
    val heightDp: Float = 56f,
    val cornerRadiusDp: Float = 28f,
    val glassTransparency: Float = 0.74f,
    val borderIntensity: Float = 0.24f,
    val showArtworkThumbnail: Boolean = true,
    val showArtist: Boolean = true,
    val showDuration: Boolean = true,
    val showVisualizer: Boolean = true,
    val progressStyle: ProgressIndicatorStyle = ProgressIndicatorStyle.TOP_LINE_GLOW
)

data class PlaybackControlsSettings(
    val playButtonSizeDp: Float = 64f,
    val secondaryIconSizeDp: Float = 22f,
    val buttonSpacingDp: Float = 18f,
    val iconStyle: ControlIconStyle = ControlIconStyle.ROUNDED,
    val playButtonShape: PlayButtonShape = PlayButtonShape.CIRCLE,
    val glassIntensity: Float = 0.72f,
    val hapticEnabled: Boolean = true,
    val hapticIntensity: Float = 0.75f,
    val showShuffle: Boolean = true,
    val showRepeat: Boolean = true
)

data class TypographySettings(
    val fontFamily: MorphFontChoice = MorphFontChoice.PLUS_JAKARTA_SANS,
    val fontWeight: MorphFontWeightChoice = MorphFontWeightChoice.SEMIBOLD,
    val titleSizeSp: Float = 15f,
    val artistSizeSp: Float = 12f,
    val letterSpacingSp: Float = 0.1f,
    val textAlignment: MorphTextAlignChoice = MorphTextAlignChoice.START
)

data class VisualizerSettings(
    val style: VisualizerStyle = VisualizerStyle.WAVEFORM,
    val sensitivity: Float = 1.0f
)

data class ComponentPositions(
    val brandingOffsetYDp: Float = 0f,
    val carouselOffsetYDp: Float = 0f,
    val playbackBarOffsetYDp: Float = 0f,
    val controlsOffsetYDp: Float = 0f
)

data class ComponentVisibility(
    val showBranding: Boolean = true,
    val showCreatorCredit: Boolean = true,
    val showPlaybackBar: Boolean = true,
    val showPlaybackControls: Boolean = true
)

data class MotionAndBehaviorSettings(
    val playOnSwipe: Boolean = false,
    val reducedMotion: Boolean = false,
    val autoSyncCarouselOnTrackChange: Boolean = true,
    val highQualityArtworkPrefetch: Boolean = true,
    val enableMagicShuffle: Boolean = true
)

data class ThemeConfig(
    val id: String = "midnight_glass",
    val name: String = "Midnight Glass",
    val version: Int = CURRENT_VERSION,
    val isBuiltIn: Boolean = true,
    val colors: ThemeColors = ThemeColors(),
    val background: BackgroundSettings = BackgroundSettings(),
    val carousel: CarouselSettings = CarouselSettings(),
    val playbackBar: PlaybackBarSettings = PlaybackBarSettings(),
    val playbackControls: PlaybackControlsSettings = PlaybackControlsSettings(),
    val typography: TypographySettings = TypographySettings(),
    val visualizer: VisualizerSettings = VisualizerSettings(),
    val positions: ComponentPositions = ComponentPositions(),
    val visibility: ComponentVisibility = ComponentVisibility(),
    val behavior: MotionAndBehaviorSettings = MotionAndBehaviorSettings()
) {
    fun sanitized(): ThemeConfig {
        return copy(
            id = id.take(64).ifBlank { "custom_${System.currentTimeMillis()}" },
            name = name.trim().take(40).ifBlank { "Custom Theme" },
            version = CURRENT_VERSION,
            background = background.copy(
                brightness = background.brightness.coerceIn(0.35f, 1.4f),
                blurIntensity = background.blurIntensity.coerceIn(0f, 1f),
                ambientGlowIntensity = background.ambientGlowIntensity.coerceIn(0f, 1.5f),
                vignetteIntensity = background.vignetteIntensity.coerceIn(0f, 1f),
                grainIntensity = background.grainIntensity.coerceIn(0f, 0.5f)
            ),
            carousel = carousel.copy(
                cardWidthFraction = carousel.cardWidthFraction.coerceIn(0.34f, 0.58f),
                cardAspectRatio = carousel.cardAspectRatio.coerceIn(1.35f, 1.90f),
                cardCornerRadiusDp = carousel.cardCornerRadiusDp.coerceIn(6f, 32f),
                cardSpacingFactor = carousel.cardSpacingFactor.coerceIn(0.65f, 1.45f),
                perspectiveDepth = carousel.perspectiveDepth.coerceIn(0.5f, 1.8f),
                rotationAngleDeg = carousel.rotationAngleDeg.coerceIn(0f, 52f),
                sideCardScale = carousel.sideCardScale.coerceIn(0.62f, 0.96f),
                visibleCardCount = carousel.visibleCardCount.coerceIn(1, 7),
                glassTransparency = carousel.glassTransparency.coerceIn(0.15f, 0.95f),
                borderOpacity = carousel.borderOpacity.coerceIn(0f, 0.8f),
                reflectionIntensity = carousel.reflectionIntensity.coerceIn(0f, 1f),
                shadowIntensity = carousel.shadowIntensity.coerceIn(0f, 1f),
                artworkCornerRadiusDp = carousel.artworkCornerRadiusDp.coerceIn(2f, 24f)
            ),
            playbackBar = playbackBar.copy(
                widthFraction = playbackBar.widthFraction.coerceIn(0.68f, 0.94f),
                heightDp = playbackBar.heightDp.coerceIn(48f, 76f),
                cornerRadiusDp = playbackBar.cornerRadiusDp.coerceIn(10f, 38f),
                glassTransparency = playbackBar.glassTransparency.coerceIn(0.2f, 0.95f),
                borderIntensity = playbackBar.borderIntensity.coerceIn(0f, 0.8f)
            ),
            playbackControls = playbackControls.copy(
                playButtonSizeDp = playbackControls.playButtonSizeDp.coerceIn(50f, 78f),
                secondaryIconSizeDp = playbackControls.secondaryIconSizeDp.coerceIn(18f, 30f),
                buttonSpacingDp = playbackControls.buttonSpacingDp.coerceIn(6f, 32f),
                glassIntensity = playbackControls.glassIntensity.coerceIn(0.15f, 1f),
                hapticIntensity = playbackControls.hapticIntensity.coerceIn(0f, 1f)
            ),
            typography = typography.copy(
                titleSizeSp = typography.titleSizeSp.coerceIn(12f, 22f),
                artistSizeSp = typography.artistSizeSp.coerceIn(10f, 17f),
                letterSpacingSp = typography.letterSpacingSp.coerceIn(-0.5f, 2.5f)
            ),
            visualizer = visualizer.copy(
                sensitivity = visualizer.sensitivity.coerceIn(0.4f, 2.0f)
            ),
            positions = positions.copy(
                brandingOffsetYDp = positions.brandingOffsetYDp.coerceIn(-40f, 60f),
                carouselOffsetYDp = positions.carouselOffsetYDp.coerceIn(-48f, 48f),
                playbackBarOffsetYDp = positions.playbackBarOffsetYDp.coerceIn(-48f, 48f),
                controlsOffsetYDp = positions.controlsOffsetYDp.coerceIn(-48f, 40f)
            )
        )
    }

    companion object {
        const val CURRENT_VERSION = 1
    }
}
