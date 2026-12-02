package com.example.ui.overlays

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFontChoice
import com.example.core.design.MorphFontWeightChoice
import com.example.core.design.MorphFonts
import com.example.core.design.MorphTextAlignChoice
import com.example.domain.models.CarouselArrangement
import com.example.domain.models.CarouselSettings
import com.example.domain.models.ControlIconStyle
import com.example.domain.models.FallbackArtworkStyle
import com.example.domain.models.PlayButtonShape
import com.example.domain.models.PlaybackBarSettings
import com.example.domain.models.PlaybackControlsSettings
import com.example.domain.models.ProgressIndicatorStyle
import com.example.domain.models.ThemeConfig
import com.example.domain.models.TypographySettings
import com.example.domain.models.VisualizerSettings
import com.example.domain.models.VisualizerStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PlayerSettingsTab(
    theme: ThemeConfig,
    onEnterLayoutEditor: () -> Unit,
    onPreviewUpdate: ((ThemeConfig) -> ThemeConfig) -> Unit
) {
    val colors = theme.colors
    var showCarouselTweaks by remember { mutableStateOf(false) }
    var showBarTweaks by remember { mutableStateOf(false) }
    var showControlTweaks by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Direct entry to visual drag-to-arrange layout editor
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.activeAccentColor.copy(alpha = 0.14f),
            border = BorderStroke(0.8.dp, colors.activeAccentColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onEnterLayoutEditor)
                .testTag("enter_layout_editor_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DashboardCustomize,
                    contentDescription = null,
                    tint = colors.activeAccentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Arrange Screen Layout",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.primaryTextColor
                    )
                    Text(
                        text = "Drag branding, carousel, bar, or controls directly",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 11.sp,
                        color = colors.secondaryTextColor
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.activeAccentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Carousel essentials + fine-tune drawer
        MorphSettingsCard(
            title = "3D Carousel",
            subtitle = theme.carousel.arrangement.displayName,
            theme = theme,
            onReset = { onPreviewUpdate { it.copy(carousel = CarouselSettings()) } }
        ) {
            MorphChipSelector(
                label = "Layout Style",
                options = CarouselArrangement.entries,
                selected = theme.carousel.arrangement,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { arr -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(arrangement = arr)) } }
            )
            MorphChipSelector(
                label = "Visible Cards",
                options = listOf(1, 3, 5, 7),
                selected = theme.carousel.visibleCardCount,
                optionLabel = { "$it" },
                theme = theme,
                onSelect = { cnt -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(visibleCardCount = cnt)) } }
            )
            MorphChipSelector(
                label = "Missing Artwork Style",
                options = FallbackArtworkStyle.entries,
                selected = theme.carousel.fallbackArtworkStyle,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { st -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(fallbackArtworkStyle = st)) } }
            )
            MorphExpandableTweaks(
                label = "Fine-tune card geometry & glass",
                expanded = showCarouselTweaks,
                theme = theme,
                onToggle = { showCarouselTweaks = !showCarouselTweaks }
            ) {
                MorphSliderRow(
                    label = "Card Width",
                    value = theme.carousel.cardWidthFraction,
                    valueRange = 0.35f..0.55f,
                    valueLabel = "${(theme.carousel.cardWidthFraction * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(cardWidthFraction = v)) } }
                )
                MorphSliderRow(
                    label = "Card Height Ratio",
                    value = theme.carousel.cardAspectRatio,
                    valueRange = 1.40f..1.85f,
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(cardAspectRatio = v)) } }
                )
                MorphSliderRow(
                    label = "Card Corner Radius",
                    value = theme.carousel.cardCornerRadiusDp,
                    valueRange = 8f..30f,
                    valueLabel = "${theme.carousel.cardCornerRadiusDp.roundToInt()} dp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(cardCornerRadiusDp = v)) } }
                )
                MorphSliderRow(
                    label = "Artwork Corner Radius",
                    value = theme.carousel.artworkCornerRadiusDp,
                    valueRange = 4f..22f,
                    valueLabel = "${theme.carousel.artworkCornerRadiusDp.roundToInt()} dp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(artworkCornerRadiusDp = v)) } }
                )
                MorphSliderRow(
                    label = "Card Spacing",
                    value = theme.carousel.cardSpacingFactor,
                    valueRange = 0.70f..1.35f,
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(cardSpacingFactor = v)) } }
                )
                MorphSliderRow(
                    label = "Perspective Depth",
                    value = theme.carousel.perspectiveDepth,
                    valueRange = 0.6f..1.6f,
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(perspectiveDepth = v)) } }
                )
                MorphSliderRow(
                    label = "Y-Axis Rotation Angle",
                    value = theme.carousel.rotationAngleDeg,
                    valueRange = 0f..48f,
                    valueLabel = "${theme.carousel.rotationAngleDeg.roundToInt()}°",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(rotationAngleDeg = v)) } }
                )
                MorphSliderRow(
                    label = "Side Card Scale",
                    value = theme.carousel.sideCardScale,
                    valueRange = 0.68f..0.95f,
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(sideCardScale = v)) } }
                )
                MorphSliderRow(
                    label = "Glass Opacity",
                    value = theme.carousel.glassTransparency,
                    valueRange = 0.2f..0.95f,
                    valueLabel = "${(theme.carousel.glassTransparency * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(glassTransparency = v)) } }
                )
                MorphSliderRow(
                    label = "Border Highlight",
                    value = theme.carousel.borderOpacity,
                    valueRange = 0f..0.75f,
                    valueLabel = "${(theme.carousel.borderOpacity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(borderOpacity = v)) } }
                )
                MorphSliderRow(
                    label = "Surface Reflection",
                    value = theme.carousel.reflectionIntensity,
                    valueRange = 0f..1f,
                    valueLabel = "${(theme.carousel.reflectionIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(reflectionIntensity = v)) } }
                )
                MorphSliderRow(
                    label = "Card Shadow Depth",
                    value = theme.carousel.shadowIntensity,
                    valueRange = 0f..1f,
                    valueLabel = "${(theme.carousel.shadowIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(shadowIntensity = v)) } }
                )
                MorphToggleRow(
                    label = "Show song & artist text",
                    checked = theme.carousel.showCardText,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(showCardText = v)) } }
                )
                MorphToggleRow(
                    label = "Show card footer mark",
                    checked = theme.carousel.showCardBranding,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(carousel = it.carousel.copy(showCardBranding = v)) } }
                )
            }
        }

        // Playback Bar & Visualizer
        MorphSettingsCard(
            title = "Playback Bar & Visualizer",
            subtitle = "${theme.playbackBar.progressStyle.displayName} · ${theme.visualizer.style.displayName}",
            theme = theme,
            onReset = {
                onPreviewUpdate {
                    it.copy(
                        playbackBar = PlaybackBarSettings(),
                        visualizer = VisualizerSettings()
                    )
                }
            }
        ) {
            MorphToggleRow(
                label = "Show floating playback bar",
                checked = theme.visibility.showPlaybackBar,
                theme = theme,
                onCheckedChange = { v -> onPreviewUpdate { it.copy(visibility = it.visibility.copy(showPlaybackBar = v)) } }
            )
            MorphChipSelector(
                label = "Progress Bar Position",
                options = ProgressIndicatorStyle.entries,
                selected = theme.playbackBar.progressStyle,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { st -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(progressStyle = st)) } }
            )
            MorphChipSelector(
                label = "Audio Visualizer",
                options = VisualizerStyle.entries,
                selected = theme.visualizer.style,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { st -> onPreviewUpdate { it.copy(visualizer = it.visualizer.copy(style = st)) } }
            )
            MorphExpandableTweaks(
                label = "Fine-tune bar & visualizer",
                expanded = showBarTweaks,
                theme = theme,
                onToggle = { showBarTweaks = !showBarTweaks }
            ) {
                MorphSliderRow(
                    label = "Capsule Width",
                    value = theme.playbackBar.widthFraction,
                    valueRange = 0.70f..0.94f,
                    valueLabel = "${(theme.playbackBar.widthFraction * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(widthFraction = v)) } }
                )
                MorphSliderRow(
                    label = "Capsule Height",
                    value = theme.playbackBar.heightDp,
                    valueRange = 48f..74f,
                    valueLabel = "${theme.playbackBar.heightDp.roundToInt()} dp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(heightDp = v)) } }
                )
                MorphSliderRow(
                    label = "Corner Radius",
                    value = theme.playbackBar.cornerRadiusDp,
                    valueRange = 12f..36f,
                    valueLabel = "${theme.playbackBar.cornerRadiusDp.roundToInt()} dp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(cornerRadiusDp = v)) } }
                )
                MorphSliderRow(
                    label = "Glass Opacity",
                    value = theme.playbackBar.glassTransparency,
                    valueRange = 0.25f..0.95f,
                    valueLabel = "${(theme.playbackBar.glassTransparency * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(glassTransparency = v)) } }
                )
                MorphSliderRow(
                    label = "Border Intensity",
                    value = theme.playbackBar.borderIntensity,
                    valueRange = 0f..0.75f,
                    valueLabel = "${(theme.playbackBar.borderIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(borderIntensity = v)) } }
                )
                MorphSliderRow(
                    label = "Visualizer Sensitivity",
                    value = theme.visualizer.sensitivity,
                    valueRange = 0.4f..2.0f,
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(visualizer = it.visualizer.copy(sensitivity = v)) } }
                )
                MorphToggleRow(
                    label = "Artwork thumbnail",
                    checked = theme.playbackBar.showArtworkThumbnail,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(showArtworkThumbnail = v)) } }
                )
                MorphToggleRow(
                    label = "Artist name",
                    checked = theme.playbackBar.showArtist,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(showArtist = v)) } }
                )
                MorphToggleRow(
                    label = "Time & duration",
                    checked = theme.playbackBar.showDuration,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(showDuration = v)) } }
                )
                MorphToggleRow(
                    label = "Inline visualizer",
                    checked = theme.playbackBar.showVisualizer,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(playbackBar = it.playbackBar.copy(showVisualizer = v)) } }
                )
            }
        }

        // Playback Controls
        MorphSettingsCard(
            title = "Controls",
            subtitle = "${theme.playbackControls.playButtonShape.displayName} · ${theme.playbackControls.iconStyle.displayName}",
            theme = theme,
            onReset = { onPreviewUpdate { it.copy(playbackControls = PlaybackControlsSettings()) } }
        ) {
            MorphToggleRow(
                label = "Show playback controls",
                checked = theme.visibility.showPlaybackControls,
                theme = theme,
                onCheckedChange = { v -> onPreviewUpdate { it.copy(visibility = it.visibility.copy(showPlaybackControls = v)) } }
            )
            MorphChipSelector(
                label = "Play Button Shape",
                options = PlayButtonShape.entries,
                selected = theme.playbackControls.playButtonShape,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { shape -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(playButtonShape = shape)) } }
            )
            MorphChipSelector(
                label = "Icon Style",
                options = ControlIconStyle.entries,
                selected = theme.playbackControls.iconStyle,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { style -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(iconStyle = style)) } }
            )
            MorphExpandableTweaks(
                label = "Fine-tune sizes & visibility",
                expanded = showControlTweaks,
                theme = theme,
                onToggle = { showControlTweaks = !showControlTweaks }
            ) {
                MorphSliderRow(
                    label = "Play Button Size",
                    value = theme.playbackControls.playButtonSizeDp,
                    valueRange = 52f..76f,
                    valueLabel = "${theme.playbackControls.playButtonSizeDp.roundToInt()} dp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(playButtonSizeDp = v)) } }
                )
                MorphSliderRow(
                    label = "Secondary Icon Size",
                    value = theme.playbackControls.secondaryIconSizeDp,
                    valueRange = 18f..28f,
                    valueLabel = "${theme.playbackControls.secondaryIconSizeDp.roundToInt()} dp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(secondaryIconSizeDp = v)) } }
                )
                MorphSliderRow(
                    label = "Button Spacing",
                    value = theme.playbackControls.buttonSpacingDp,
                    valueRange = 8f..30f,
                    valueLabel = "${theme.playbackControls.buttonSpacingDp.roundToInt()} dp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(buttonSpacingDp = v)) } }
                )
                MorphSliderRow(
                    label = "Glass Intensity",
                    value = theme.playbackControls.glassIntensity,
                    valueRange = 0.2f..1f,
                    valueLabel = "${(theme.playbackControls.glassIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(glassIntensity = v)) } }
                )
                MorphToggleRow(
                    label = "Show shuffle button",
                    checked = theme.playbackControls.showShuffle,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(showShuffle = v)) } }
                )
                MorphToggleRow(
                    label = "Show repeat button",
                    checked = theme.playbackControls.showRepeat,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(showRepeat = v)) } }
                )
            }
        }
    }
}

@Composable
fun StyleSettingsTab(
    theme: ThemeConfig,
    onPreviewUpdate: ((ThemeConfig) -> ThemeConfig) -> Unit
) {
    var showTypeTweaks by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MorphSettingsCard(
            title = "Typography",
            subtitle = theme.typography.fontFamily.displayName,
            theme = theme,
            onReset = { onPreviewUpdate { it.copy(typography = TypographySettings()) } }
        ) {
            MorphChipSelector(
                label = "Font Family",
                options = MorphFontChoice.entries,
                selected = theme.typography.fontFamily,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { ff -> onPreviewUpdate { it.copy(typography = it.typography.copy(fontFamily = ff)) } }
            )
            MorphChipSelector(
                label = "Title Weight",
                options = MorphFontWeightChoice.entries,
                selected = theme.typography.fontWeight,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { fw -> onPreviewUpdate { it.copy(typography = it.typography.copy(fontWeight = fw)) } }
            )
            MorphChipSelector(
                label = "Text Alignment",
                options = MorphTextAlignChoice.entries,
                selected = theme.typography.textAlignment,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { al -> onPreviewUpdate { it.copy(typography = it.typography.copy(textAlignment = al)) } }
            )
            MorphExpandableTweaks(
                label = "Fine-tune sizes & letter spacing",
                expanded = showTypeTweaks,
                theme = theme,
                onToggle = { showTypeTweaks = !showTypeTweaks }
            ) {
                MorphSliderRow(
                    label = "Song Title Size",
                    value = theme.typography.titleSizeSp,
                    valueRange = 12f..21f,
                    valueLabel = "${theme.typography.titleSizeSp.roundToInt()} sp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(typography = it.typography.copy(titleSizeSp = v)) } }
                )
                MorphSliderRow(
                    label = "Artist Name Size",
                    value = theme.typography.artistSizeSp,
                    valueRange = 10f..16f,
                    valueLabel = "${theme.typography.artistSizeSp.roundToInt()} sp",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(typography = it.typography.copy(artistSizeSp = v)) } }
                )
                MorphSliderRow(
                    label = "Letter Spacing",
                    value = theme.typography.letterSpacingSp,
                    valueRange = -0.5f..2.2f,
                    valueLabel = String.format(Locale.US, "%.1f sp", theme.typography.letterSpacingSp),
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(typography = it.typography.copy(letterSpacingSp = v)) } }
                )
            }
        }

        MorphSettingsCard(
            title = "Motion & Haptics",
            subtitle = if (theme.behavior.reducedMotion) "Reduced motion active" else "Fluid spring physics",
            theme = theme
        ) {
            MorphToggleRow(
                label = "Reduced motion",
                description = "Minimizes 3D rotation, ambient drift, and spring physics",
                checked = theme.behavior.reducedMotion,
                theme = theme,
                onCheckedChange = { v -> onPreviewUpdate { it.copy(behavior = it.behavior.copy(reducedMotion = v)) } }
            )
            MorphToggleRow(
                label = "Haptic feedback",
                checked = theme.playbackControls.hapticEnabled,
                theme = theme,
                onCheckedChange = { v -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(hapticEnabled = v)) } }
            )
            if (theme.playbackControls.hapticEnabled) {
                MorphSliderRow(
                    label = "Haptic Intensity",
                    value = theme.playbackControls.hapticIntensity,
                    valueRange = 0.2f..1f,
                    valueLabel = "${(theme.playbackControls.hapticIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(playbackControls = it.playbackControls.copy(hapticIntensity = v)) } }
                )
            }
        }
    }
}
