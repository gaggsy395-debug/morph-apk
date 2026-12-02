package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.ComponentPositions
import com.example.domain.models.ThemeConfig

enum class EditableLayoutElement(val label: String) {
    BRANDING("Branding"),
    CAROUSEL("3D Carousel"),
    PLAYBACK_BAR("Playback Bar"),
    CONTROLS("Controls")
}

@Composable
fun LayoutEditorOverlay(
    theme: ThemeConfig,
    selectedElement: EditableLayoutElement,
    canUndo: Boolean,
    onSelectElement: (EditableLayoutElement) -> Unit,
    onPreviewUpdate: ((ThemeConfig) -> ThemeConfig) -> Unit,
    onUndo: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDone)

    val colors = theme.colors

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle vertical center alignment guide
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            drawLine(
                color = colors.activeAccentColor.copy(alpha = 0.25f),
                start = Offset(size.width * 0.5f, 0f),
                end = Offset(size.width * 0.5f, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
        }

        // Top editing status & resize controls for selected component
        Surface(
            shape = RoundedCornerShape(50),
            color = colors.midnightNavyColor.copy(alpha = 0.86f),
            border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Editing: ${selectedElement.label}",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = colors.primaryTextColor
                )

                if (selectedElement != EditableLayoutElement.BRANDING) {
                    IconButton(
                        onClick = { adjustSelectedScale(selectedElement, -1f, onPreviewUpdate) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Decrease size",
                            tint = colors.activeAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { adjustSelectedScale(selectedElement, 1f, onPreviewUpdate) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Increase size",
                            tint = colors.activeAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Bottom editor toolbar
        Surface(
            shape = RoundedCornerShape(50),
            color = colors.midnightNavyColor.copy(alpha = 0.90f),
            border = BorderStroke(0.85.dp, colors.glassHighlightColor.copy(alpha = 0.28f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                if (canUndo) {
                    IconButton(onClick = onUndo, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo layout edit",
                            tint = colors.primaryTextColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.secondaryNavyColor.copy(alpha = 0.7f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            onPreviewUpdate { it.copy(positions = ComponentPositions()) }
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset positions",
                            tint = colors.secondaryTextColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Reset",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 12.sp,
                            color = colors.secondaryTextColor
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.activeAccentColor.copy(alpha = 0.24f),
                    border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onDone)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Finish editing layout",
                            tint = colors.activeAccentColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Done",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = colors.activeAccentColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditableComponentFrame(
    element: EditableLayoutElement,
    isEditing: Boolean,
    isSelected: Boolean,
    theme: ThemeConfig,
    onSelect: () -> Unit,
    onDragVerticalDp: (Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (!isEditing) {
        Box(modifier = modifier) { content() }
        return
    }

    val density = LocalDensity.current
    val accent = theme.colors.activeAccentColor
    val outlineColor = if (isSelected) accent else theme.colors.glassHighlightColor.copy(alpha = 0.4f)

    Box(
        modifier = modifier
            .clickable(onClick = onSelect)
            .pointerInput(element) {
                detectVerticalDragGestures(
                    onDragStart = { onSelect() },
                    onVerticalDrag = { change, dragAmountPx ->
                        change.consume()
                        val deltaDp = dragAmountPx / density.density
                        onDragVerticalDp(deltaDp)
                    }
                )
            }
    ) {
        content()
        Canvas(modifier = Modifier.matchParentSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            drawRoundRect(
                color = outlineColor,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = if (isSelected) 1.5.dp.toPx() else 1.dp.toPx(),
                    pathEffect = dash
                )
            )
        }
    }
}

private fun adjustSelectedScale(
    element: EditableLayoutElement,
    direction: Float,
    onPreviewUpdate: ((ThemeConfig) -> ThemeConfig) -> Unit
) {
    when (element) {
        EditableLayoutElement.CAROUSEL -> onPreviewUpdate {
            it.copy(
                carousel = it.carousel.copy(
                    cardWidthFraction = (it.carousel.cardWidthFraction + direction * 0.02f).coerceIn(0.35f, 0.55f)
                )
            )
        }
        EditableLayoutElement.PLAYBACK_BAR -> onPreviewUpdate {
            it.copy(
                playbackBar = it.playbackBar.copy(
                    widthFraction = (it.playbackBar.widthFraction + direction * 0.03f).coerceIn(0.70f, 0.94f)
                )
            )
        }
        EditableLayoutElement.CONTROLS -> onPreviewUpdate {
            it.copy(
                playbackControls = it.playbackControls.copy(
                    playButtonSizeDp = (it.playbackControls.playButtonSizeDp + direction * 3f).coerceIn(52f, 76f)
                )
            )
        }
        EditableLayoutElement.BRANDING -> Unit
    }
}
