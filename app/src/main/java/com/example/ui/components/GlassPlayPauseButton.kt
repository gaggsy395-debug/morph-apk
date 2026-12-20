package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.sharp.Pause
import androidx.compose.material.icons.sharp.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.utilities.HapticHelper
import com.example.domain.models.ControlIconStyle
import com.example.domain.models.PlayButtonShape
import com.example.domain.models.ThemeConfig

@Composable
fun GlassPlayPauseButton(
    isPlaying: Boolean,
    theme: ThemeConfig,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false
) {
    val view = LocalView.current
    val controls = theme.playbackControls
    val colors = theme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = if (theme.behavior.reducedMotion) {
            tween(90)
        } else {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "play_scale"
    )

    val buttonSize = controls.playButtonSizeDp.dp
    val buttonWidth = when (controls.playButtonShape) {
        PlayButtonShape.PILL -> buttonSize * 1.24f
        else -> buttonSize
    }
    val shape: Shape = when (controls.playButtonShape) {
        PlayButtonShape.CIRCLE -> CircleShape
        PlayButtonShape.SQUIRCLE -> RoundedCornerShape((controls.playButtonSizeDp * 0.30f).dp)
        PlayButtonShape.PILL -> RoundedCornerShape(50)
    }

    val playIcon = when (controls.iconStyle) {
        ControlIconStyle.ROUNDED -> Icons.Rounded.PlayArrow
        ControlIconStyle.OUTLINED -> Icons.Outlined.PlayArrow
        ControlIconStyle.SHARP -> Icons.Sharp.PlayArrow
    }
    val pauseIcon = when (controls.iconStyle) {
        ControlIconStyle.ROUNDED -> Icons.Rounded.Pause
        ControlIconStyle.OUTLINED -> Icons.Outlined.Pause
        ControlIconStyle.SHARP -> Icons.Sharp.Pause
    }

    val isLightTheme = colors.deepBackgroundColor.luminance() > 0.45f
    val glassAlpha = (0.76f + controls.glassIntensity * 0.16f).coerceIn(0.72f, 0.94f)
    val buttonGlassBase = if (isLightTheme) {
        colors.glassSurfaceColor.copy(alpha = glassAlpha)
    } else {
        lerpColor(colors.deepBackgroundColor, colors.glassSurfaceColor, 0.62f).copy(alpha = glassAlpha)
    }
    val glowAlpha = if (isPressed) 0.16f else if (isPlaying) 0.10f else 0.05f
    val themeGlow = lerpColor(colors.glassHighlightColor, colors.activeAccentColor, 0.28f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(buttonWidth)
            .height(buttonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.15f to themeGlow.copy(alpha = glowAlpha),
                        0.58f to colors.ambientBlueColor.copy(alpha = glowAlpha * 0.45f),
                        1.0f to Color.Transparent,
                        radius = size.maxDimension * 0.74f
                    ),
                    radius = size.maxDimension * 0.74f
                )
            }
            .testTag("play_pause_button")
    ) {
        Surface(
            shape = shape,
            color = buttonGlassBase,
            border = BorderStroke(
                width = 0.85.dp,
                brush = Brush.verticalGradient(
                    0f to colors.glassHighlightColor.copy(alpha = if (isPressed) 0.68f else 0.44f),
                    0.48f to colors.glassHighlightColor.copy(alpha = 0.18f),
                    1f to colors.glassHighlightColor.copy(alpha = 0.08f)
                )
            ),
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        HapticHelper.perform(
                            view = view,
                            enabled = controls.hapticEnabled,
                            intensity = controls.hapticIntensity,
                            event = HapticHelper.HapticEvent.PRIMARY_ACTION
                        )
                        onClick()
                    }
                )
                .drawWithContent {
                    if (!isLightTheme) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to colors.glassHighlightColor.copy(alpha = 0.09f),
                                0.5f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.18f)
                            )
                        )
                    }
                    drawContent()
                }
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        color = colors.activeAccentColor,
                        trackColor = colors.glassHighlightColor.copy(alpha = 0.14f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size((controls.playButtonSizeDp * 0.44f).dp)
                    )
                } else {
                    Crossfade(
                        targetState = isPlaying,
                        animationSpec = tween(durationMillis = if (theme.behavior.reducedMotion) 60 else 160),
                        label = "play_pause_icon"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) pauseIcon else playIcon,
                            contentDescription = stringResource(if (playing) R.string.pause_cd else R.string.play_cd),
                            tint = colors.primaryTextColor,
                            modifier = Modifier.size((controls.playButtonSizeDp * 0.43f).dp)
                        )
                    }
                }
            }
        }
    }
}
