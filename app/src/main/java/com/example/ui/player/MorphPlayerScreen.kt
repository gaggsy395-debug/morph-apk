package com.example.ui.player

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.carousel.CoverFlowCarousel
import com.example.ui.components.FloatingPlaybackBar
import com.example.ui.components.MinimalSearchButton
import com.example.ui.components.MinimalSettingsButton
import com.example.ui.components.MorphWordmark
import com.example.ui.components.PlaybackControls
import com.example.ui.effects.AmbientBackground
import com.example.ui.overlays.EditableComponentFrame
import com.example.ui.overlays.EditableLayoutElement
import com.example.ui.overlays.LayoutEditorOverlay
import com.example.ui.overlays.MinimalSearchOverlay
import com.example.ui.overlays.SettingsOverlay
import com.example.ui.theme.MorphTheme

@Composable
fun MorphPlayerScreen(
    viewModel: MorphViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                viewModel.persistPlaybackMemory()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val theme by viewModel.activeTheme.collectAsStateWithLifecycle()
    val savedThemes by viewModel.savedThemes.collectAsStateWithLifecycle()
    val canUndoTheme by viewModel.canUndoTheme.collectAsStateWithLifecycle()
    val hasUnsavedThemeChanges by viewModel.hasUnsavedThemeChanges.collectAsStateWithLifecycle()
    val sourceState by viewModel.sourceState.collectAsStateWithLifecycle()
    val allLibrarySongs by viewModel.allLibrarySongs.collectAsStateWithLifecycle()
    val favoriteSongIds by viewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val queueSongs by viewModel.queueSongs.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val focusedIndex by viewModel.focusedIndex.collectAsStateWithLifecycle()
    val focusedSong by viewModel.focusedSong.collectAsStateWithLifecycle()
    val isSettingsOpen by viewModel.isSettingsOpen.collectAsStateWithLifecycle()
    val isSearchOpen by viewModel.isSearchOpen.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFavoritesOnly by viewModel.searchFavoritesOnly.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isLayoutEditorOpen by viewModel.isLayoutEditorOpen.collectAsStateWithLifecycle()
    val selectedLayoutElement by viewModel.selectedLayoutElement.collectAsStateWithLifecycle()
    val importExportStatus by viewModel.importExportStatus.collectAsStateWithLifecycle()
    val playbackModeCue by viewModel.playbackModeCue.collectAsStateWithLifecycle()

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onFolderSelected(uri)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            viewModel.previewThemeUpdate {
                it.copy(background = it.background.copy(customImageUri = uri.toString()))
            }
        }
    }

    val exportThemeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = viewModel.exportActiveThemeJson()
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray())
                }
                viewModel.setExportStatus("Exported '${theme.name}' JSON successfully.")
            } catch (e: Exception) {
                viewModel.setExportStatus("Export failed: ${e.localizedMessage}")
            }
        }
    }

    val importThemeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                viewModel.importThemeJson(json)
            } catch (e: Exception) {
                viewModel.setExportStatus("Import failed: ${e.localizedMessage}")
            }
        }
    }

    val activeBackgroundSong = playbackState.currentSong ?: focusedSong
    val adaptedTheme = com.example.core.design.rememberAdaptedTheme(
        baseTheme = theme,
        activeSong = activeBackgroundSong
    )

    MorphTheme(themeConfig = adaptedTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Edge-to-edge atmospheric background (blurred song cover + dynamic glow)
            AmbientBackground(
                theme = adaptedTheme,
                activeSong = activeBackgroundSong
            )

            // 2. Main single-page composition
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                val totalHeight = maxHeight
                val topSpacerHeight = (totalHeight * 0.022f).coerceIn(8.dp, 22.dp)
                val midBreathingHeight = (totalHeight * 0.022f).coerceIn(10.dp, 22.dp)
                val controlsGapHeight = (totalHeight * 0.022f).coerceIn(10.dp, 20.dp)
                val bottomSafeSpacer = (totalHeight * 0.026f).coerceIn(12.dp, 24.dp)

                // Top-left minimal search & top-right minimal settings buttons (hidden during layout editing)
                if (!isLayoutEditorOpen) {
                    MinimalSearchButton(
                        theme = adaptedTheme,
                        onClick = viewModel::openSearch,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 6.dp, start = 12.dp)
                    )
                    MinimalSettingsButton(
                        theme = adaptedTheme,
                        onClick = viewModel::openSettings,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 12.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Spacer(modifier = Modifier.height(topSpacerHeight + 10.dp))

                    // Branding (top visual zone)
                    if (adaptedTheme.visibility.showBranding) {
                        EditableComponentFrame(
                            element = EditableLayoutElement.BRANDING,
                            isEditing = isLayoutEditorOpen,
                            isSelected = selectedLayoutElement == EditableLayoutElement.BRANDING,
                            theme = adaptedTheme,
                            onSelect = { viewModel.selectLayoutElement(EditableLayoutElement.BRANDING) },
                            onDragVerticalDp = { delta ->
                                viewModel.previewThemeUpdate {
                                    it.copy(
                                        positions = it.positions.copy(
                                            brandingOffsetYDp = it.positions.brandingOffsetYDp + delta
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .offset(y = adaptedTheme.positions.brandingOffsetYDp.dp)
                                .padding(horizontal = 24.dp, vertical = 2.dp)
                        ) {
                            MorphWordmark(theme = adaptedTheme)
                        }
                    }

                    Spacer(modifier = Modifier.height((totalHeight * 0.016f).coerceIn(8.dp, 16.dp)))

                    // Signature 3D Cover-Flow Carousel (dominant 23–64% vertical zone)
                    EditableComponentFrame(
                        element = EditableLayoutElement.CAROUSEL,
                        isEditing = isLayoutEditorOpen,
                        isSelected = selectedLayoutElement == EditableLayoutElement.CAROUSEL,
                        theme = adaptedTheme,
                        onSelect = { viewModel.selectLayoutElement(EditableLayoutElement.CAROUSEL) },
                        onDragVerticalDp = { delta ->
                            viewModel.previewThemeUpdate {
                                it.copy(
                                    positions = it.positions.copy(
                                        carouselOffsetYDp = it.positions.carouselOffsetYDp + delta
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .offset(y = adaptedTheme.positions.carouselOffsetYDp.dp)
                    ) {
                        CoverFlowCarousel(
                            songs = queueSongs,
                            focusedIndex = focusedIndex,
                            playingSongId = playbackState.currentSong?.id,
                            favoriteSongIds = favoriteSongIds,
                            favoritesOnlyMode = playbackState.favoritesOnlyMode,
                            hasLibrarySongs = allLibrarySongs.isNotEmpty(),
                            theme = adaptedTheme,
                            sourceState = sourceState,
                            onFocusedIndexChanged = viewModel::onFocusedIndexChanged,
                            onFocusedCardTapped = viewModel::onFocusedCardTapped,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onDisableFavoritesFilter = { viewModel.setFavoritesOnlyMode(false) },
                            onDragStateChanged = viewModel::onCarouselDragStateChanged,
                            onChooseFolder = { folderPickerLauncher.launch(null) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(midBreathingHeight))

                    // Floating Playback Information Bar (70–78% vertical zone)
                    if (adaptedTheme.visibility.showPlaybackBar) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth()
                                .offset(y = adaptedTheme.positions.playbackBarOffsetYDp.dp)
                        ) {
                            EditableComponentFrame(
                                element = EditableLayoutElement.PLAYBACK_BAR,
                                isEditing = isLayoutEditorOpen,
                                isSelected = selectedLayoutElement == EditableLayoutElement.PLAYBACK_BAR,
                                theme = adaptedTheme,
                                onSelect = { viewModel.selectLayoutElement(EditableLayoutElement.PLAYBACK_BAR) },
                                onDragVerticalDp = { delta ->
                                    viewModel.previewThemeUpdate {
                                        it.copy(
                                            positions = it.positions.copy(
                                                playbackBarOffsetYDp = it.positions.playbackBarOffsetYDp + delta
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.padding(4.dp)
                            ) {
                                FloatingPlaybackBar(
                                    playbackState = playbackState,
                                    theme = adaptedTheme,
                                    isFavorite = playbackState.currentSong?.id?.let { it in favoriteSongIds } == true,
                                    onBarTapped = viewModel::onPlaybackBarTapped,
                                    onToggleFavorite = { playbackState.currentSong?.id?.let(viewModel::toggleFavorite) },
                                    onToggleFavoritesFilter = viewModel::toggleFavoritesOnlyMode,
                                    onSeekTo = viewModel::seekTo
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(controlsGapHeight))

                    // Primary Playback Controls (79–90% vertical zone)
                    if (adaptedTheme.visibility.showPlaybackControls) {
                        EditableComponentFrame(
                            element = EditableLayoutElement.CONTROLS,
                            isEditing = isLayoutEditorOpen,
                            isSelected = selectedLayoutElement == EditableLayoutElement.CONTROLS,
                            theme = adaptedTheme,
                            onSelect = { viewModel.selectLayoutElement(EditableLayoutElement.CONTROLS) },
                            onDragVerticalDp = { delta ->
                                viewModel.previewThemeUpdate {
                                    it.copy(
                                        positions = it.positions.copy(
                                            controlsOffsetYDp = it.positions.controlsOffsetYDp + delta
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .offset(y = adaptedTheme.positions.controlsOffsetYDp.dp)
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            PlaybackControls(
                                playbackState = playbackState,
                                theme = adaptedTheme,
                                onShuffleClick = viewModel::toggleShuffle,
                                onPreviousClick = viewModel::skipPrevious,
                                onPlayPauseClick = viewModel::togglePlayPause,
                                onNextClick = viewModel::skipNext,
                                onRepeatClick = viewModel::cycleRepeatMode
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(bottomSafeSpacer))
                }
            }

            // Subtle ephemeral mode feedback pill (e.g. "Magic Shuffle")
            AnimatedVisibility(
                visible = playbackModeCue != null && !isSettingsOpen && !isSearchOpen && !isLayoutEditorOpen,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(240)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 148.dp)
            ) {
                val cueText = playbackModeCue.orEmpty()
                val isMagicCue = cueText == com.example.domain.models.ShuffleMode.MAGIC_SHUFFLE.label
                val isFavoritesCue = cueText.contains("Favorites", ignoreCase = true)
                val highlightCue = isMagicCue || isFavoritesCue
                Surface(
                    shape = RoundedCornerShape(50),
                    color = adaptedTheme.colors.glassSurfaceColor.copy(alpha = 0.85f),
                    border = BorderStroke(
                        0.75.dp,
                        if (highlightCue) {
                            adaptedTheme.colors.activeAccentColor.copy(alpha = 0.6f)
                        } else {
                            adaptedTheme.colors.glassHighlightColor.copy(alpha = 0.25f)
                        }
                    )
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        if (isMagicCue) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = adaptedTheme.colors.activeAccentColor,
                                modifier = Modifier.size(13.dp)
                            )
                        } else if (isFavoritesCue) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = adaptedTheme.colors.activeAccentColor,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = cueText,
                            fontFamily = com.example.core.design.MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = if (highlightCue) adaptedTheme.colors.activeAccentColor else adaptedTheme.colors.primaryTextColor
                        )
                    }
                }
            }

            // 3. Same-screen Layout Editor Overlay
            if (isLayoutEditorOpen) {
                LayoutEditorOverlay(
                    theme = adaptedTheme,
                    selectedElement = selectedLayoutElement,
                    canUndo = canUndoTheme,
                    onSelectElement = viewModel::selectLayoutElement,
                    onPreviewUpdate = viewModel::previewThemeUpdate,
                    onUndo = viewModel::undoThemeChange,
                    onDone = viewModel::exitLayoutEditor
                )
            }

            // 4. Glass Settings & Customization Overlay
            SettingsOverlay(
                visible = isSettingsOpen,
                theme = adaptedTheme,
                baseAccentColorHex = theme.colors.activeAccent,
                savedThemes = savedThemes,
                sourceState = sourceState,
                shuffleMode = playbackState.shuffleMode,
                favoritesOnlyMode = playbackState.favoritesOnlyMode,
                favoritesCount = favoriteSongIds.size,
                canUndo = canUndoTheme,
                hasUnsavedChanges = hasUnsavedThemeChanges,
                importExportStatus = importExportStatus,
                onDismiss = viewModel::closeSettings,
                onEnterLayoutEditor = viewModel::enterLayoutEditor,
                onSelectShuffleMode = viewModel::setShuffleMode,
                onToggleFavoritesOnly = viewModel::setFavoritesOnlyMode,
                onPreviewUpdate = viewModel::previewThemeUpdate,
                onSelectTheme = viewModel::selectTheme,
                onSaveChanges = viewModel::saveThemeChanges,
                onCancelChanges = viewModel::cancelThemeChanges,
                onUndo = viewModel::undoThemeChange,
                onResetEntireTheme = viewModel::resetEntireTheme,
                onChooseFolder = { folderPickerLauncher.launch(null) },
                onRescanFolder = viewModel::rescanFolder,
                onToggleSubfolders = viewModel::setIncludeSubfolders,
                onPickBackgroundImage = {
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onSaveAsCustomTheme = viewModel::saveAsCustomTheme,
                onRenameTheme = viewModel::renameCustomTheme,
                onDuplicateTheme = viewModel::duplicateTheme,
                onDeleteTheme = viewModel::deleteCustomTheme,
                onExportTheme = {
                    val fileName = "${theme.name.lowercase().replace(" ", "_")}.json"
                    exportThemeLauncher.launch(fileName)
                },
                onImportTheme = {
                    importThemeLauncher.launch(arrayOf("application/json", "text/plain"))
                },
                onRestoreFactoryPresets = viewModel::restoreFactoryPresets
            )

            // 5. Minimal Quick-Search Overlay
            MinimalSearchOverlay(
                visible = isSearchOpen,
                query = searchQuery,
                results = searchResults,
                totalLibraryCount = allLibrarySongs.size,
                playingSongId = playbackState.currentSong?.id,
                favoriteSongIds = favoriteSongIds,
                favoritesOnly = searchFavoritesOnly,
                theme = adaptedTheme,
                onQueryChanged = viewModel::updateSearchQuery,
                onFavoritesFilterChanged = viewModel::setSearchFavoritesOnly,
                onToggleFavorite = viewModel::toggleFavorite,
                onSelectSong = viewModel::selectSongFromSearch,
                onChooseFolder = { folderPickerLauncher.launch(null) },
                onDismiss = viewModel::closeSearch
            )
        }
    }
}
