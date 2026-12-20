package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.sharp.Repeat
import androidx.compose.material.icons.sharp.RepeatOne
import androidx.compose.material.icons.sharp.Shuffle
import androidx.compose.material.icons.sharp.SkipNext
import androidx.compose.material.icons.sharp.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.utilities.HapticHelper
import com.example.domain.models.ControlIconStyle
import com.example.domain.models.PlaybackState
import com.example.domain.models.RepeatMode
import com.example.domain.models.ShuffleMode
import com.example.domain.models.ThemeConfig

@Composable
fun PlaybackControls(
    playbackState: PlaybackState,
    theme: ThemeConfig,
    onShuffleClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onRepeatClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val controls = theme.playbackControls
    val colors = theme.colors
    val iconSize = controls.secondaryIconSizeDp.dp
    val spacing = controls.buttonSpacingDp.dp

    val shuffleIcon = when (controls.iconStyle) {
        ControlIconStyle.ROUNDED -> Icons.Rounded.Shuffle
        ControlIconStyle.OUTLINED -> Icons.Outlined.Shuffle
        ControlIconStyle.SHARP -> Icons.Sharp.Shuffle
    }
    val prevIcon = when (controls.iconStyle) {
        ControlIconStyle.ROUNDED -> Icons.Rounded.SkipPrevious
        ControlIconStyle.OUTLINED -> Icons.Outlined.SkipPrevious
        ControlIconStyle.SHARP -> Icons.Sharp.SkipPrevious
    }
    val nextIcon = when (controls.iconStyle) {
        ControlIconStyle.ROUNDED -> Icons.Rounded.SkipNext
        ControlIconStyle.OUTLINED -> Icons.Outlined.SkipNext
        ControlIconStyle.SHARP -> Icons.Sharp.SkipNext
    }
    val repeatIcon = when (playbackState.repeatMode) {
        RepeatMode.ONE -> when (controls.iconStyle) {
            ControlIconStyle.ROUNDED -> Icons.Rounded.RepeatOne
            ControlIconStyle.OUTLINED -> Icons.Outlined.RepeatOne
            ControlIconStyle.SHARP -> Icons.Sharp.RepeatOne
        }
        else -> when (controls.iconStyle) {
            ControlIconStyle.ROUNDED -> Icons.Rounded.Repeat
            ControlIconStyle.OUTLINED -> Icons.Outlined.Repeat
            ControlIconStyle.SHARP -> Icons.Sharp.Repeat
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.testTag("playback_controls_row")
    ) {
        if (controls.showShuffle) {
            val isMagic = playbackState.shuffleMode == ShuffleMode.MAGIC_SHUFFLE
            val isShuffleActive = playbackState.shuffleMode != ShuffleMode.OFF
            MinimalControlIcon(
                icon = shuffleIcon,
                contentDescription = stringResource(
                    if (isMagic) R.string.magic_shuffle_cd else R.string.shuffle_cd
                ),
                tint = if (isShuffleActive) colors.activeAccentColor else colors.secondaryTextColor,
                iconSize = iconSize,
                theme = theme,
                showMagicSparkle = isMagic,
                testTag = "shuffle_button",
                onClick = onShuffleClick
            )
        }

        MinimalControlIcon(
            icon = prevIcon,
            contentDescription = stringResource(R.string.previous_cd),
            tint = colors.primaryTextColor.copy(alpha = 0.88f),
            iconSize = iconSize + 3.dp,
            theme = theme,
            testTag = "previous_button",
            onClick = onPreviousClick
        )

        GlassPlayPauseButton(
            isPlaying = playbackState.isPlaying,
            theme = theme,
            isBuffering = playbackState.isBuffering,
            onClick = onPlayPauseClick
        )

        MinimalControlIcon(
            icon = nextIcon,
            contentDescription = stringResource(R.string.next_cd),
            tint = colors.primaryTextColor.copy(alpha = 0.88f),
            iconSize = iconSize + 3.dp,
            theme = theme,
            testTag = "next_button",
            onClick = onNextClick
        )

        if (controls.showRepeat) {
            MinimalControlIcon(
                icon = repeatIcon,
                contentDescription = stringResource(R.string.repeat_cd),
                tint = if (playbackState.repeatMode != RepeatMode.OFF) {
                    colors.activeAccentColor
                } else {
                    colors.secondaryTextColor
                },
                iconSize = iconSize,
                theme = theme,
                testTag = "repeat_button",
                onClick = onRepeatClick
            )
        }
    }
}

@Composable
private fun MinimalControlIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    iconSize: Dp,
    theme: ThemeConfig,
    testTag: String,
    showMagicSparkle: Boolean = false,
    onClick: () -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = if (theme.behavior.reducedMotion) {
            tween(90)
        } else {
            spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "ctrl_scale"
    )

    val themeGlow = androidx.compose.ui.graphics.lerp(
        theme.colors.glassHighlightColor,
        theme.colors.activeAccentColor,
        0.30f
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                if (showMagicSparkle) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to themeGlow.copy(alpha = 0.13f),
                            0.55f to theme.colors.ambientBlueColor.copy(alpha = 0.08f),
                            1f to Color.Transparent,
                            radius = size.minDimension * 0.46f
                        ),
                        radius = size.minDimension * 0.46f
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    HapticHelper.perform(
                        view = view,
                        enabled = theme.playbackControls.hapticEnabled,
                        intensity = theme.playbackControls.hapticIntensity,
                        event = HapticHelper.HapticEvent.SECONDARY_ACTION
                    )
                    onClick()
                }
            )
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
            if (showMagicSparkle) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-5).dp)
                        .size((iconSize.value * 0.46f).coerceIn(9f, 13f).dp)
                )
            }
        }
    }
}
