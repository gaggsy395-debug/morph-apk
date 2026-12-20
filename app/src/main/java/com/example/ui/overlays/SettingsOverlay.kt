package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.design.MorphFonts
import com.example.domain.models.MusicSourceState
import com.example.domain.models.ShuffleMode
import com.example.domain.models.ThemeConfig
import kotlin.math.roundToInt

@Composable
fun SettingsOverlay(
    visible: Boolean,
    theme: ThemeConfig,
    baseAccentColorHex: Long = theme.colors.activeAccent,
    savedThemes: List<ThemeConfig>,
    sourceState: MusicSourceState,
    shuffleMode: ShuffleMode,
    favoritesOnlyMode: Boolean = false,
    favoritesCount: Int = 0,
    collectionsCount: Int = 0,
    echoTrackingEnabled: Boolean = true,
    showSmartCollections: Boolean = false,
    canUndo: Boolean,
    hasUnsavedChanges: Boolean,
    importExportStatus: String?,
    onDismiss: () -> Unit,
    onEnterLayoutEditor: () -> Unit,
    onSelectShuffleMode: (ShuffleMode) -> Unit,
    onToggleFavoritesOnly: (Boolean) -> Unit = {},
    onOpenCollections: () -> Unit = {},
    onOpenEcho: () -> Unit = {},
    onToggleEchoTracking: (Boolean) -> Unit = {},
    onToggleSmartCollections: (Boolean) -> Unit = {},
    onExportEchoData: () -> Unit = {},
    onRequestClearEchoHistory: () -> Unit = {},
    onPreviewUpdate: ((ThemeConfig) -> ThemeConfig) -> Unit,
    onSelectTheme: (String) -> Unit,
    onSaveChanges: () -> Unit,
    onCancelChanges: () -> Unit,
    onUndo: () -> Unit,
    onResetEntireTheme: () -> Unit,
    onChooseFolder: () -> Unit,
    onRescanFolder: () -> Unit,
    onToggleSubfolders: (Boolean) -> Unit,
    onPickBackgroundImage: () -> Unit,
    onSaveAsCustomTheme: (String) -> Unit,
    onRenameTheme: (String, String) -> Unit,
    onDuplicateTheme: (String) -> Unit,
    onDeleteTheme: (String) -> Unit,
    onExportTheme: () -> Unit,
    onImportTheme: () -> Unit,
    onRestoreFactoryPresets: () -> Unit,
    musicSourcesContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors
    val reducedMotion = theme.behavior.reducedMotion
    var dragOffsetY by remember(visible) { mutableFloatStateOf(0f) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reducedMotion) 100 else 260)),
        exit = fadeOut(tween(if (reducedMotion) 100 else 220)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    initialOffsetY = { it / 2 },
                    animationSpec = if (reducedMotion) {
                        tween(140)
                    } else {
                        spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                    }
                ) + fadeIn(tween(220)),
                exit = slideOutVertically(
                    targetOffsetY = { it / 2 },
                    animationSpec = tween(220)
                ) + fadeOut(tween(180))
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                    color = colors.midnightNavyColor.copy(alpha = 0.88f),
                    border = BorderStroke(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            0f to colors.glassHighlightColor.copy(alpha = 0.35f),
                            1f to colors.glassHighlightColor.copy(alpha = 0.08f)
                        )
                    ),
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(0.86f)
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .offset { IntOffset(0, dragOffsetY.roundToInt()) }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {} // Consume taps inside panel
                        )
                        .testTag("settings_overlay_panel")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        // Swipe-to-dismiss handle + header
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                                        },
                                        onDragEnd = {
                                            if (dragOffsetY > 180f) {
                                                onDismiss()
                                            }
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = { dragOffsetY = 0f }
                                    )
                                }
                                .padding(top = 10.dp, start = 18.dp, end = 12.dp, bottom = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(38.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.glassHighlightColor.copy(alpha = 0.32f))
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Settings",
                                        fontFamily = MorphFonts.PlusJakartaSans,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 20.sp,
                                        color = colors.primaryTextColor
                                    )
                                    Text(
                                        text = "${theme.name} · ${sourceState.songCount} tracks",
                                        fontFamily = MorphFonts.PlusJakartaSans,
                                        fontSize = 12.sp,
                                        color = colors.secondaryTextColor
                                    )
                                }

                                if (canUndo) {
                                    IconButton(
                                        onClick = onUndo,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                                            contentDescription = "Undo change",
                                            tint = colors.primaryTextColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_close_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.close_cd),
                                        tint = colors.primaryTextColor,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }

                        // Pinned 4-tab switcher + scrollable tab content
                        ThemeCustomizer(
                            theme = theme,
                            baseAccentColorHex = baseAccentColorHex,
                            savedThemes = savedThemes,
                            sourceState = sourceState,
                            shuffleMode = shuffleMode,
                            favoritesOnlyMode = favoritesOnlyMode,
                            favoritesCount = favoritesCount,
                            collectionsCount = collectionsCount,
                            echoTrackingEnabled = echoTrackingEnabled,
                            showSmartCollections = showSmartCollections,
                            importExportStatus = importExportStatus,
                            onEnterLayoutEditor = onEnterLayoutEditor,
                            onSelectShuffleMode = onSelectShuffleMode,
                            onToggleFavoritesOnly = onToggleFavoritesOnly,
                            onOpenCollections = onOpenCollections,
                            onOpenEcho = onOpenEcho,
                            onToggleEchoTracking = onToggleEchoTracking,
                            onToggleSmartCollections = onToggleSmartCollections,
                            onExportEchoData = onExportEchoData,
                            onRequestClearEchoHistory = onRequestClearEchoHistory,
                            onPreviewUpdate = onPreviewUpdate,
                            onSelectTheme = onSelectTheme,
                            onResetEntireTheme = onResetEntireTheme,
                            onChooseFolder = onChooseFolder,
                            onRescanFolder = onRescanFolder,
                            onToggleSubfolders = onToggleSubfolders,
                            onPickBackgroundImage = onPickBackgroundImage,
                            onSaveAsCustomTheme = onSaveAsCustomTheme,
                            onRenameTheme = onRenameTheme,
                            onDuplicateTheme = onDuplicateTheme,
                            onDeleteTheme = onDeleteTheme,
                            onExportTheme = onExportTheme,
                            onImportTheme = onImportTheme,
                            onRestoreFactoryPresets = onRestoreFactoryPresets,
                            musicSourcesContent = musicSourcesContent,
                            modifier = Modifier.weight(1f)
                        )

                        // Live preview commit bar
                        if (hasUnsavedChanges) {
                            Surface(
                                color = colors.deepBackgroundColor.copy(alpha = 0.86f),
                                border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.16f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = colors.secondaryNavyColor.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(50))
                                            .clickable(onClick = onCancelChanges)
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center,
                                            color = colors.secondaryTextColor,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 11.dp, horizontal = 16.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = colors.activeAccentColor.copy(alpha = 0.24f),
                                        border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.7f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(50))
                                            .clickable(onClick = onSaveChanges)
                                    ) {
                                        Text(
                                            text = "Save Changes",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center,
                                            color = colors.activeAccentColor,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 11.dp, horizontal = 16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
