package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.core.utilities.HapticHelper
import com.example.domain.models.AppLibraryMode
import com.example.domain.models.ThemeConfig

/**
 * Minimal frosted-glass pill switcher separating Local and Online screens while preserving
 * MORPH's single-canvas aesthetic.
 */
@Composable
fun LibraryModeSwitcher(
    selectedMode: AppLibraryMode,
    theme: ThemeConfig,
    onSelectMode: (AppLibraryMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = theme.colors
    val view = LocalView.current
    val isLight = colors.deepBackgroundColor.luminance() > 0.45f
    val containerColor = if (isLight) {
        colors.glassSurfaceColor.copy(alpha = 0.72f)
    } else {
        colors.midnightNavyColor.copy(alpha = 0.62f)
    }
    val pillColor = colors.activeAccentColor.copy(alpha = if (isLight) 0.20f else 0.22f)
    val pillBorder = colors.activeAccentColor.copy(alpha = 0.44f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("library_mode_switcher")
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = containerColor,
            border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = if (isLight) 0.26f else 0.16f)),
            modifier = Modifier
                .width(196.dp)
                .height(36.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            ) {
                val segmentWidth = maxWidth / 2f
                val targetOffset = if (selectedMode == AppLibraryMode.LOCAL) 0.dp else segmentWidth
                val animatedOffset by animateDpAsState(
                    targetValue = targetOffset,
                    animationSpec = if (theme.behavior.reducedMotion) {
                        tween(80)
                    } else {
                        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                    },
                    label = "library_mode_pill_offset"
                )

                // Sliding active indicator pill
                Box(
                    modifier = Modifier
                        .offset(x = animatedOffset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(pillColor)
                        .padding(0.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = androidx.compose.ui.graphics.Color.Transparent,
                        border = BorderStroke(0.65.dp, pillBorder),
                        modifier = Modifier.fillMaxSize()
                    ) {}
                }

                Row(modifier = Modifier.fillMaxSize()) {
                    AppLibraryMode.entries.forEach { mode ->
                        val isSelected = mode == selectedMode
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                colors.primaryTextColor
                            } else {
                                colors.secondaryTextColor.copy(alpha = 0.68f)
                            },
                            animationSpec = tween(160),
                            label = "mode_label_color_${mode.name}"
                        )
                        val iconTint by animateColorAsState(
                            targetValue = if (isSelected) {
                                colors.activeAccentColor
                            } else {
                                colors.secondaryTextColor.copy(alpha = 0.62f)
                            },
                            animationSpec = tween(160),
                            label = "mode_icon_color_${mode.name}"
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        if (!isSelected) {
                                            HapticHelper.perform(
                                                view = view,
                                                enabled = theme.playbackControls.hapticEnabled,
                                                intensity = theme.playbackControls.hapticIntensity * 0.7f,
                                                event = HapticHelper.HapticEvent.SNAP
                                            )
                                            onSelectMode(mode)
                                        }
                                    }
                                )
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                    contentDescription = "${mode.label} music screen"
                                }
                                .testTag("mode_tab_${mode.name.lowercase()}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (mode == AppLibraryMode.LOCAL) {
                                        Icons.Rounded.FolderOpen
                                    } else {
                                        Icons.Rounded.CloudQueue
                                    },
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(13.5.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = mode.label,
                                    fontFamily = MorphFonts.SpaceGrotesk,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    letterSpacing = 0.35.sp,
                                    color = contentColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
