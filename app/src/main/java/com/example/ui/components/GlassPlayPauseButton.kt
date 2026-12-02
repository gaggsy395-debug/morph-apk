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
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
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
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val controls = theme.playbackControls
    val colors = theme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = if (theme.behavior.reducedMotion) {
            tween(90)
        } else {
            spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium)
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

    val glassAlpha = (controls.glassIntensity * 0.85f).coerceIn(0.2f, 0.9f)
    val glowAlpha = if (isPressed) 0.28f else if (isPlaying) 0.18f else 0.10f
    val themeGlow = androidx.compose.ui.graphics.lerp(
        colors.glassHighlightColor,
        colors.activeAccentColor,
        0.35f
    )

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
                        0.55f to colors.ambientBlueColor.copy(alpha = glowAlpha * 0.55f),
                        1.0f to Color.Transparent,
                        radius = size.maxDimension * 0.82f
                    ),
                    radius = size.maxDimension * 0.82f
                )
            }
            .testTag("play_pause_button")
    ) {
        Surface(
            shape = shape,
            color = colors.glassSurfaceColor.copy(alpha = glassAlpha),
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    0f to colors.glassHighlightColor.copy(alpha = if (isPressed) 0.82f else 0.56f),
                    0.5f to colors.glassHighlightColor.copy(alpha = 0.22f),
                    1f to colors.glassHighlightColor.copy(alpha = 0.12f)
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
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Crossfade(
                    targetState = isPlaying,
                    animationSpec = tween(durationMillis = if (theme.behavior.reducedMotion) 60 else 160),
                    label = "play_pause_icon"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) pauseIcon else playIcon,
                        contentDescription = stringResource(if (playing) R.string.pause_cd else R.string.play_cd),
                        tint = colors.primaryTextColor,
                        modifier = Modifier.size((controls.playButtonSizeDp * 0.44f).dp)
                    )
                }
            }
        }
    }
}
