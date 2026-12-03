package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.utilities.HapticHelper
import com.example.domain.models.ThemeConfig

@Composable
fun MinimalSettingsButton(
    theme: ThemeConfig,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cd = stringResource(R.string.settings_cd)

    val alpha by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0.76f,
        animationSpec = tween(140),
        label = "settings_alpha"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = if (theme.behavior.reducedMotion) {
            tween(90)
        } else {
            androidx.compose.animation.core.spring(
                dampingRatio = 0.72f,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
            )
        },
        label = "settings_scale"
    )

    val tint = theme.colors.glassHighlightColor.copy(alpha = alpha)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .semantics { contentDescription = cd }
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
            .testTag("settings_button")
    ) {
        // Custom minimal precision-slider emblem matching glass aesthetic
        Canvas(
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            val w = size.width
            val h = size.height
            val stroke = 1.45.dp.toPx()

            val rows = listOf(0.24f to 0.68f, 0.50f to 0.34f, 0.76f to 0.62f)
            rows.forEach { (yFrac, knobXFrac) ->
                val y = h * yFrac
                val kx = w * knobXFrac
                val r = 2.1.dp.toPx()

                if (kx - r > w * 0.12f) {
                    drawLine(
                        color = tint,
                        start = Offset(w * 0.12f, y),
                        end = Offset(kx - r, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                if (kx + r < w * 0.88f) {
                    drawLine(
                        color = tint,
                        start = Offset(kx + r, y),
                        end = Offset(w * 0.88f, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(
                    color = tint,
                    radius = r,
                    center = Offset(kx, y),
                    style = Stroke(width = stroke)
                )
            }
        }
    }
}
