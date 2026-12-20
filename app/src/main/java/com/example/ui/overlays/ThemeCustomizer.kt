package com.example.ui.overlays

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.BackgroundMode
import com.example.domain.models.BackgroundSettings
import com.example.domain.models.MotionAndBehaviorSettings
import com.example.domain.models.MusicSourceState
import com.example.domain.models.ShuffleMode
import com.example.domain.models.ThemeConfig
import com.example.domain.models.ThemePresets
import kotlin.math.roundToInt

enum class SettingsTab(
    val label: String,
    val icon: ImageVector
) {
    LIBRARY("Library", Icons.Rounded.FolderOpen),
    LOOK("Look", Icons.Rounded.Palette),
    PLAYER("Player", Icons.Rounded.Tune),
    STYLE("Style", Icons.Rounded.TextFields)
}

@Composable
fun ThemeCustomizer(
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
    importExportStatus: String?,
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
    var activeTab by remember {
        mutableStateOf(
            if (sourceState.folderUri == null) SettingsTab.LIBRARY else SettingsTab.LOOK
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Pinned 4-tab pill bar
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = theme.colors.secondaryNavyColor.copy(alpha = 0.55f),
            border = BorderStroke(0.75.dp, theme.colors.glassHighlightColor.copy(alpha = 0.14f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
            ) {
                SettingsTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) {
                            theme.colors.activeAccentColor.copy(alpha = 0.22f)
                        } else {
                            Color.Transparent
                        },
                        border = if (selected) {
                            BorderStroke(0.75.dp, theme.colors.activeAccentColor.copy(alpha = 0.55f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { activeTab = tab }
                            .testTag("settings_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = if (selected) theme.colors.activeAccentColor else theme.colors.secondaryTextColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = tab.label,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 11.sp,
                                color = if (selected) theme.colors.activeAccentColor else theme.colors.secondaryTextColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Scrollable content for selected tab
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Crossfade(
                targetState = activeTab,
                animationSpec = tween(durationMillis = if (theme.behavior.reducedMotion) 60 else 180),
                label = "settings_tab_crossfade"
            ) { tab ->
                when (tab) {
                    SettingsTab.LIBRARY -> LibrarySettingsTab(
                        theme = theme,
                        sourceState = sourceState,
                        shuffleMode = shuffleMode,
                        favoritesOnlyMode = favoritesOnlyMode,
                        favoritesCount = favoritesCount,
                        collectionsCount = collectionsCount,
                        echoTrackingEnabled = echoTrackingEnabled,
                        showSmartCollections = showSmartCollections,
                        onSelectShuffleMode = onSelectShuffleMode,
                        onToggleFavoritesOnly = onToggleFavoritesOnly,
                        onOpenCollections = onOpenCollections,
                        onOpenEcho = onOpenEcho,
                        onToggleEchoTracking = onToggleEchoTracking,
                        onToggleSmartCollections = onToggleSmartCollections,
                        onExportEchoData = onExportEchoData,
                        onRequestClearEchoHistory = onRequestClearEchoHistory,
                        onPreviewUpdate = onPreviewUpdate,
                        onChooseFolder = onChooseFolder,
                        onRescanFolder = onRescanFolder,
                        onToggleSubfolders = onToggleSubfolders,
                        musicSourcesContent = musicSourcesContent
                    )

                    SettingsTab.LOOK -> LookSettingsTab(
                        theme = theme,
                        baseAccentColorHex = baseAccentColorHex,
                        savedThemes = savedThemes,
                        importExportStatus = importExportStatus,
                        onPreviewUpdate = onPreviewUpdate,
                        onSelectTheme = onSelectTheme,
                        onResetEntireTheme = onResetEntireTheme,
                        onPickBackgroundImage = onPickBackgroundImage,
                        onSaveAsCustomTheme = onSaveAsCustomTheme,
                        onRenameTheme = onRenameTheme,
                        onDuplicateTheme = onDuplicateTheme,
                        onDeleteTheme = onDeleteTheme,
                        onExportTheme = onExportTheme,
                        onImportTheme = onImportTheme,
                        onRestoreFactoryPresets = onRestoreFactoryPresets
                    )

                    SettingsTab.PLAYER -> PlayerSettingsTab(
                        theme = theme,
                        onEnterLayoutEditor = onEnterLayoutEditor,
                        onPreviewUpdate = onPreviewUpdate
                    )

                    SettingsTab.STYLE -> StyleSettingsTab(
                        theme = theme,
                        onPreviewUpdate = onPreviewUpdate
                    )
                }
            }
        }
    }
}

@Composable
private fun LibrarySettingsTab(
    theme: ThemeConfig,
    sourceState: MusicSourceState,
    shuffleMode: ShuffleMode,
    favoritesOnlyMode: Boolean,
    favoritesCount: Int,
    collectionsCount: Int,
    echoTrackingEnabled: Boolean,
    showSmartCollections: Boolean,
    onSelectShuffleMode: (ShuffleMode) -> Unit,
    onToggleFavoritesOnly: (Boolean) -> Unit,
    onOpenCollections: () -> Unit,
    onOpenEcho: () -> Unit,
    onToggleEchoTracking: (Boolean) -> Unit,
    onToggleSmartCollections: (Boolean) -> Unit,
    onExportEchoData: () -> Unit,
    onRequestClearEchoHistory: () -> Unit,
    onPreviewUpdate: ((ThemeConfig) -> ThemeConfig) -> Unit,
    onChooseFolder: () -> Unit,
    onRescanFolder: () -> Unit,
    onToggleSubfolders: (Boolean) -> Unit,
    musicSourcesContent: (@Composable () -> Unit)? = null
) {
    var showPlaybackTweaks by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MorphSettingsCard(
            title = "Music Folder",
            subtitle = sourceState.folderDisplayName ?: "Select local audio folder",
            theme = theme
        ) {
            MusicSourceSettings(
                sourceState = sourceState,
                theme = theme,
                onChooseFolder = onChooseFolder,
                onRescan = onRescanFolder,
                onToggleSubfolders = onToggleSubfolders
            )
        }

        if (musicSourcesContent != null) {
            musicSourcesContent()
        }

        MorphSettingsCard(
            title = "Playback & Shuffle",
            subtitle = if (favoritesOnlyMode) "${shuffleMode.label} · Favorites Only" else shuffleMode.label,
            theme = theme,
            onReset = { onPreviewUpdate { it.copy(behavior = MotionAndBehaviorSettings()) } }
        ) {
            MorphChipSelector(
                label = "Shuffle Mode",
                options = ShuffleMode.entries,
                selected = shuffleMode,
                optionLabel = { it.label },
                theme = theme,
                onSelect = onSelectShuffleMode
            )
            MorphToggleRow(
                label = "Play favorites only",
                description = if (favoritesCount == 0) {
                    "No favorites saved yet — tap the heart icon on any card"
                } else {
                    "$favoritesCount favorite track${if (favoritesCount == 1) "" else "s"}"
                },
                checked = favoritesOnlyMode,
                theme = theme,
                onCheckedChange = onToggleFavoritesOnly
            )
            MorphToggleRow(
                label = "Play on swipe",
                description = "Automatically play when the carousel settles on a song",
                checked = theme.behavior.playOnSwipe,
                theme = theme,
                onCheckedChange = { v -> onPreviewUpdate { it.copy(behavior = it.behavior.copy(playOnSwipe = v)) } }
            )
            MorphExpandableTweaks(
                label = "More playback & caching options",
                expanded = showPlaybackTweaks,
                theme = theme,
                onToggle = { showPlaybackTweaks = !showPlaybackTweaks }
            ) {
                MorphToggleRow(
                    label = "Include Magic Shuffle in button cycle",
                    description = "Tap Shuffle to cycle Off → Shuffle → Magic Shuffle",
                    checked = theme.behavior.enableMagicShuffle,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(behavior = it.behavior.copy(enableMagicShuffle = v)) } }
                )
                MorphToggleRow(
                    label = "Auto-sync carousel on track change",
                    description = "Follow playback when tracks advance automatically",
                    checked = theme.behavior.autoSyncCarouselOnTrackChange,
                    theme = theme,
                    onCheckedChange = { v ->
                        onPreviewUpdate { it.copy(behavior = it.behavior.copy(autoSyncCarouselOnTrackChange = v)) }
                    }
                )
                MorphToggleRow(
                    label = "Prefetch adjacent artwork",
                    description = "Keeps large local libraries smooth while swiping",
                    checked = theme.behavior.highQualityArtworkPrefetch,
                    theme = theme,
                    onCheckedChange = { v ->
                        onPreviewUpdate { it.copy(behavior = it.behavior.copy(highQualityArtworkPrefetch = v)) }
                    }
                )
            }
        }

        MorphSettingsCard(
            title = "Collections & Echo",
            subtitle = "Private playlists & on-device listening insights",
            theme = theme
        ) {
            SettingsNavigationActionRow(
                icon = Icons.Rounded.LibraryMusic,
                label = "Collections",
                description = if (collectionsCount == 0) "Create and organize playlists" else "$collectionsCount collection${if (collectionsCount == 1) "" else "s"}",
                theme = theme,
                onClick = onOpenCollections,
                modifier = Modifier.testTag("settings_open_collections")
            )
            SettingsNavigationActionRow(
                icon = Icons.Rounded.GraphicEq,
                label = "Listening insights",
                description = "Open MORPH Echo listening story",
                theme = theme,
                onClick = onOpenEcho,
                modifier = Modifier.testTag("settings_open_echo")
            )
            MorphToggleRow(
                label = "Smart collections",
                description = "Show On Repeat, Most Loved & Rediscover in Collections",
                checked = showSmartCollections,
                theme = theme,
                onCheckedChange = onToggleSmartCollections
            )
            MorphToggleRow(
                label = "Track listening history",
                description = "Stored privately on this device for Echo insights",
                checked = echoTrackingEnabled,
                theme = theme,
                onCheckedChange = onToggleEchoTracking
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = theme.colors.secondaryNavyColor.copy(alpha = 0.52f),
                    border = BorderStroke(0.7.dp, theme.colors.glassHighlightColor.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onExportEchoData)
                        .testTag("settings_export_echo")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = theme.colors.secondaryTextColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export data",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = theme.colors.primaryTextColor
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFF7182).copy(alpha = 0.10f),
                    border = BorderStroke(0.7.dp, Color(0xFFFF7182).copy(alpha = 0.28f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onRequestClearEchoHistory)
                        .testTag("settings_clear_echo")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF7182),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Clear history",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = Color(0xFFFF7182)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavigationActionRow(
    icon: ImageVector,
    label: String,
    description: String,
    theme: ThemeConfig,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = theme.colors.secondaryNavyColor.copy(alpha = 0.44f),
        border = BorderStroke(0.65.dp, theme.colors.glassHighlightColor.copy(alpha = 0.12f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = theme.colors.activeAccentColor,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = theme.colors.primaryTextColor
                )
                Text(
                    text = description,
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontSize = 11.sp,
                    color = theme.colors.secondaryTextColor
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = theme.colors.mutedTextColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun LookSettingsTab(
    theme: ThemeConfig,
    baseAccentColorHex: Long,
    savedThemes: List<ThemeConfig>,
    importExportStatus: String?,
    onPreviewUpdate: ((ThemeConfig) -> ThemeConfig) -> Unit,
    onSelectTheme: (String) -> Unit,
    onResetEntireTheme: () -> Unit,
    onPickBackgroundImage: () -> Unit,
    onSaveAsCustomTheme: (String) -> Unit,
    onRenameTheme: (String, String) -> Unit,
    onDuplicateTheme: (String) -> Unit,
    onDeleteTheme: (String) -> Unit,
    onExportTheme: () -> Unit,
    onImportTheme: () -> Unit,
    onRestoreFactoryPresets: () -> Unit
) {
    var showAtmosphereTweaks by remember { mutableStateOf(false) }
    var showManageThemes by remember { mutableStateOf(false) }

    val accentSwatches = remember {
        listOf(
            0xFF83B4FF, 0xFF56D4FF, 0xFF4CE3AD, 0xFFFF5C7C,
            0xFFE5A952, 0xFFB794FF, 0xFFD9E3F2, 0xFF286BE6
        )
    }
    val surfaceSwatches = remember {
        listOf(
            0xFF030711, 0xFF000000, 0xFF081321, 0xFF15040A,
            0xFF061A12, 0xFF100C09, 0xFF1A1426, 0xFFD9E3EF
        )
    }
    val glowSwatches = remember {
        listOf(
            0xFF193B60, 0xFF1A1D24, 0xFF5C1427, 0xFF14563F,
            0xFF664425, 0xFF33265C, 0xFF0D4A6B, 0xFFB0CAE8
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MorphSettingsCard(
            title = "Theme & Background",
            subtitle = "${theme.name} · ${theme.background.mode.displayName}",
            theme = theme,
            onReset = {
                val base = ThemePresets.byId(theme.id) ?: ThemePresets.MidnightGlass
                onPreviewUpdate {
                    it.copy(
                        colors = base.colors,
                        background = BackgroundSettings()
                    )
                }
            }
        ) {
            ThemePresetSelector(
                themes = savedThemes,
                activeTheme = theme,
                onSelectTheme = onSelectTheme
            )

            MorphChipSelector(
                label = "Background Mode",
                options = BackgroundMode.entries,
                selected = theme.background.mode,
                optionLabel = { it.displayName },
                theme = theme,
                onSelect = { mode ->
                    onPreviewUpdate { it.copy(background = it.background.copy(mode = mode)) }
                }
            )

            if (theme.background.mode == BackgroundMode.DYNAMIC_ARTWORK) {
                MorphToggleRow(
                    label = "Blurred cover background",
                    description = "Use the playing song's blurred artwork behind the player",
                    checked = theme.background.blurredCoverBackground,
                    theme = theme,
                    onCheckedChange = { v ->
                        onPreviewUpdate { it.copy(background = it.background.copy(blurredCoverBackground = v)) }
                    }
                )
                MorphToggleRow(
                    label = "Adaptive song colors",
                    description = "Match glass cards, borders, and accents to the playing song",
                    checked = theme.background.adaptiveSongTheme,
                    theme = theme,
                    onCheckedChange = { v ->
                        onPreviewUpdate { it.copy(background = it.background.copy(adaptiveSongTheme = v)) }
                    }
                )
                if (theme.background.blurredCoverBackground) {
                    MorphSliderRow(
                        label = "Cover Blur",
                        value = theme.background.blurIntensity,
                        valueRange = 0f..1f,
                        valueLabel = "${(theme.background.blurIntensity * 100).roundToInt()}%",
                        theme = theme,
                        onValueChange = { v ->
                            onPreviewUpdate { it.copy(background = it.background.copy(blurIntensity = v)) }
                        }
                    )
                }
            }

            if (theme.background.mode == BackgroundMode.CUSTOM_IMAGE) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = theme.colors.activeAccentColor.copy(alpha = 0.16f),
                    border = BorderStroke(0.75.dp, theme.colors.activeAccentColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onPickBackgroundImage)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = theme.colors.activeAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (theme.background.customImageUri == null) "Choose Wallpaper Image" else "Change Wallpaper Image",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = theme.colors.activeAccentColor
                        )
                    }
                }
                MorphSliderRow(
                    label = "Image Blur",
                    value = theme.background.blurIntensity,
                    valueRange = 0f..1f,
                    valueLabel = "${(theme.background.blurIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(background = it.background.copy(blurIntensity = v)) } }
                )
            }

            if (theme.background.mode == BackgroundMode.SOLID_COLOR) {
                MorphColorSwatchRow(
                    label = "Solid Color",
                    selectedColorHex = theme.background.solidColor,
                    swatches = surfaceSwatches,
                    theme = theme,
                    onSelect = { hex -> onPreviewUpdate { it.copy(background = it.background.copy(solidColor = hex)) } }
                )
            }

            if (theme.background.mode == BackgroundMode.CUSTOM_GRADIENT) {
                MorphColorSwatchRow(
                    label = "Gradient Top Color",
                    selectedColorHex = theme.background.gradientStartColor,
                    swatches = surfaceSwatches,
                    theme = theme,
                    onSelect = { hex -> onPreviewUpdate { it.copy(background = it.background.copy(gradientStartColor = hex)) } }
                )
                MorphColorSwatchRow(
                    label = "Gradient Ambient Color",
                    selectedColorHex = theme.background.gradientEndColor,
                    swatches = glowSwatches,
                    theme = theme,
                    onSelect = { hex -> onPreviewUpdate { it.copy(background = it.background.copy(gradientEndColor = hex)) } }
                )
            }

            if (theme.background.mode != BackgroundMode.DYNAMIC_ARTWORK || !theme.background.adaptiveSongTheme) {
                MorphColorSwatchRow(
                    label = "Accent Color",
                    selectedColorHex = baseAccentColorHex,
                    swatches = accentSwatches,
                    theme = theme,
                    onSelect = { hex -> onPreviewUpdate { it.copy(colors = it.colors.copy(activeAccent = hex)) } }
                )
            }

            MorphToggleRow(
                label = "Show MORPH branding",
                checked = theme.visibility.showBranding,
                theme = theme,
                onCheckedChange = { v -> onPreviewUpdate { it.copy(visibility = it.visibility.copy(showBranding = v)) } }
            )
            MorphToggleRow(
                label = "Show \"by akhil\" credit",
                checked = theme.visibility.showCreatorCredit,
                theme = theme,
                onCheckedChange = { v -> onPreviewUpdate { it.copy(visibility = it.visibility.copy(showCreatorCredit = v)) } }
            )

            MorphExpandableTweaks(
                label = "Fine-tune lighting, vignette & grain",
                expanded = showAtmosphereTweaks,
                theme = theme,
                onToggle = { showAtmosphereTweaks = !showAtmosphereTweaks }
            ) {
                MorphToggleRow(
                    label = "Animated ambient drift",
                    description = "Subtle slow background glow motion",
                    checked = theme.background.animatedAmbient,
                    theme = theme,
                    onCheckedChange = { v -> onPreviewUpdate { it.copy(background = it.background.copy(animatedAmbient = v)) } }
                )
                MorphSliderRow(
                    label = "Brightness",
                    value = theme.background.brightness,
                    valueRange = 0.4f..1.35f,
                    valueLabel = "${(theme.background.brightness * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(background = it.background.copy(brightness = v)) } }
                )
                MorphSliderRow(
                    label = "Ambient Glow",
                    value = theme.background.ambientGlowIntensity,
                    valueRange = 0f..1.5f,
                    valueLabel = "${(theme.background.ambientGlowIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(background = it.background.copy(ambientGlowIntensity = v)) } }
                )
                MorphSliderRow(
                    label = "Vignette Depth",
                    value = theme.background.vignetteIntensity,
                    valueRange = 0f..1f,
                    valueLabel = "${(theme.background.vignetteIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(background = it.background.copy(vignetteIntensity = v)) } }
                )
                MorphSliderRow(
                    label = "Film Grain",
                    value = theme.background.grainIntensity,
                    valueRange = 0f..0.45f,
                    valueLabel = "${(theme.background.grainIntensity * 100).roundToInt()}%",
                    theme = theme,
                    onValueChange = { v -> onPreviewUpdate { it.copy(background = it.background.copy(grainIntensity = v)) } }
                )
            }

            MorphExpandableTweaks(
                label = "Save, share & manage themes",
                expanded = showManageThemes,
                theme = theme,
                onToggle = { showManageThemes = !showManageThemes }
            ) {
                ThemeManagementSection(
                    activeTheme = theme,
                    themes = savedThemes,
                    importExportStatus = importExportStatus,
                    onSaveAsCustom = onSaveAsCustomTheme,
                    onRenameTheme = onRenameTheme,
                    onDuplicateTheme = onDuplicateTheme,
                    onDeleteTheme = onDeleteTheme,
                    onExportTheme = onExportTheme,
                    onImportTheme = onImportTheme,
                    onRestoreFactoryPresets = onRestoreFactoryPresets
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = theme.colors.secondaryNavyColor.copy(alpha = 0.5f),
                    border = BorderStroke(0.75.dp, theme.colors.glassHighlightColor.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onResetEntireTheme)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = theme.colors.secondaryTextColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reset Current Theme to Defaults",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = theme.colors.secondaryTextColor
                        )
                    }
                }
            }
        }
    }
}
