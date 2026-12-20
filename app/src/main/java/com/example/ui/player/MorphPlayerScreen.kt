package com.example.ui.player

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.MorphFonts
import com.example.core.security.UrlValidator
import com.example.domain.models.AppLibraryMode
import com.example.domain.models.BrowsingSource
import com.example.domain.models.OnlineBrowseTab
import com.example.domain.models.ShuffleMode
import com.example.ui.carousel.CoverFlowCarousel
import com.example.ui.components.CollectionSelector
import com.example.ui.components.FloatingPlaybackBar
import com.example.ui.components.LibraryModeSwitcher
import com.example.ui.components.MinimalSearchButton
import com.example.ui.components.MinimalSettingsButton
import com.example.ui.components.MorphWordmark
import com.example.ui.components.OnlineSearchStrip
import com.example.ui.components.PlaybackControls
import com.example.ui.effects.AmbientBackground
import com.example.ui.overlays.AddToCollectionOverlay
import com.example.ui.overlays.AlbumDetailOverlay
import com.example.ui.overlays.ArtistDetailOverlay
import com.example.ui.overlays.CollectionsOverlay
import com.example.ui.overlays.ConfirmGlassDialog
import com.example.ui.overlays.EchoOverlay
import com.example.ui.overlays.EditableComponentFrame
import com.example.ui.overlays.EditableLayoutElement
import com.example.ui.overlays.LayoutEditorOverlay
import com.example.ui.overlays.LyricsOverlay
import com.example.ui.overlays.MinimalSearchOverlay
import com.example.ui.overlays.MusicSourcesAndStreamingSection
import com.example.ui.overlays.SettingsOverlay
import com.example.ui.overlays.SongContextMenuOverlay
import com.example.ui.overlays.SongDetailsDialog
import com.example.ui.overlays.ThemedCollectionEditorDialog
import com.example.ui.theme.MorphTheme
import kotlinx.coroutines.launch

@Composable
fun MorphPlayerScreen(
    viewModel: MorphViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
    val echoPrefs by viewModel.echoPrefs.collectAsStateWithLifecycle()
    val displayedSongs by viewModel.displayedCarouselSongs.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val focusedIndex by viewModel.focusedIndex.collectAsStateWithLifecycle()
    val focusedSong by viewModel.focusedSong.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val smartCollections by viewModel.smartCollections.collectAsStateWithLifecycle()
    val browsingSource by viewModel.browsingSource.collectAsStateWithLifecycle()

    val libraryMode by viewModel.libraryMode.collectAsStateWithLifecycle()
    val onlineBrowseTab by viewModel.onlineBrowseTab.collectAsStateWithLifecycle()
    val onlineCarouselQuery by viewModel.onlineCarouselQuery.collectAsStateWithLifecycle()
    val onlineCarouselTracks by viewModel.onlineCarouselTracks.collectAsStateWithLifecycle()
    val onlineFocusedIndex by viewModel.onlineFocusedIndex.collectAsStateWithLifecycle()
    val isOnlineCarouselLoading by viewModel.isOnlineCarouselLoading.collectAsStateWithLifecycle()
    val onlineCarouselError by viewModel.onlineCarouselError.collectAsStateWithLifecycle()
    val onlineCarouselHasMore by viewModel.onlineCarouselHasMore.collectAsStateWithLifecycle()
    val downloadStates by viewModel.downloadStates.collectAsStateWithLifecycle()
    val downloadedSongs by viewModel.downloadedSongs.collectAsStateWithLifecycle()
    val downloadedTotalBytes by viewModel.downloadedTotalBytes.collectAsStateWithLifecycle()

    val isSettingsOpen by viewModel.isSettingsOpen.collectAsStateWithLifecycle()
    val isSearchOpen by viewModel.isSearchOpen.collectAsStateWithLifecycle()
    val isCollectionsOpen by viewModel.isCollectionsOpen.collectAsStateWithLifecycle()
    val editingCollectionId by viewModel.editingCollectionId.collectAsStateWithLifecycle()
    val isEchoOpen by viewModel.isEchoOpen.collectAsStateWithLifecycle()
    val echoPeriod by viewModel.echoPeriod.collectAsStateWithLifecycle()
    val echoSummary by viewModel.echoSummary.collectAsStateWithLifecycle()

    val contextMenuSong by viewModel.contextMenuSong.collectAsStateWithLifecycle()
    val addToCollectionSong by viewModel.addToCollectionSong.collectAsStateWithLifecycle()
    val songDetailsTarget by viewModel.songDetailsTarget.collectAsStateWithLifecycle()
    val collectionEditorState by viewModel.collectionEditorState.collectAsStateWithLifecycle()
    val pickedCollectionCoverUri by viewModel.pickedCollectionCoverUri.collectAsStateWithLifecycle()
    val confirmDeleteCollection by viewModel.confirmDeleteCollection.collectAsStateWithLifecycle()
    val confirmClearEcho by viewModel.confirmClearEcho.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFavoritesOnly by viewModel.searchFavoritesOnly.collectAsStateWithLifecycle()
    val searchSourceFilter by viewModel.searchSourceFilter.collectAsStateWithLifecycle()
    val isSearchingOnline by viewModel.isSearchingOnline.collectAsStateWithLifecycle()
    val onlineErrorMessage by viewModel.onlineErrorMessage.collectAsStateWithLifecycle()
    val hasMoreOnline by viewModel.hasMoreOnline.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val trendingTracks by viewModel.trendingTracks.collectAsStateWithLifecycle()
    val artistResults by viewModel.artistResults.collectAsStateWithLifecycle()
    val albumResults by viewModel.albumResults.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    val streamingPrefs by viewModel.streamingPrefs.collectAsStateWithLifecycle()
    val providerStatuses by viewModel.providerStatuses.collectAsStateWithLifecycle()
    val subsonicConfig by viewModel.subsonicConfig.collectAsStateWithLifecycle()
    val subsonicStatusMessage by viewModel.subsonicStatusMessage.collectAsStateWithLifecycle()
    val subsonicTesting by viewModel.subsonicTesting.collectAsStateWithLifecycle()
    val cacheUsage by viewModel.cacheUsage.collectAsStateWithLifecycle()

    val artistDetailOpen by viewModel.artistDetailOpen.collectAsStateWithLifecycle()
    val artistDetailLoading by viewModel.artistDetailLoading.collectAsStateWithLifecycle()
    val artistDetailError by viewModel.artistDetailError.collectAsStateWithLifecycle()
    val artistDetail by viewModel.artistDetail.collectAsStateWithLifecycle()

    val albumDetailOpen by viewModel.albumDetailOpen.collectAsStateWithLifecycle()
    val albumDetailLoading by viewModel.albumDetailLoading.collectAsStateWithLifecycle()
    val albumDetailError by viewModel.albumDetailError.collectAsStateWithLifecycle()
    val albumDetail by viewModel.albumDetail.collectAsStateWithLifecycle()

    val lyricsOpen by viewModel.lyricsOpen.collectAsStateWithLifecycle()
    val lyricsLoading by viewModel.lyricsLoading.collectAsStateWithLifecycle()
    val lyricsData by viewModel.lyricsData.collectAsStateWithLifecycle()
    val lyricsTargetSong by viewModel.lyricsTargetSong.collectAsStateWithLifecycle()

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

    val collectionCoverPickerLauncher = rememberLauncherForActivityResult(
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
            viewModel.onCollectionCoverPicked(uri.toString())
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

    val exportEchoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = viewModel.exportEchoDataJson()
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray())
                    }
                    viewModel.setExportStatus("Exported listening history JSON.")
                } catch (e: Exception) {
                    viewModel.setExportStatus("Export failed: ${e.localizedMessage}")
                }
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

    val anyOverlayOpen = isSettingsOpen || isSearchOpen || isLayoutEditorOpen ||
        isCollectionsOpen || isEchoOpen || artistDetailOpen || albumDetailOpen || lyricsOpen ||
        contextMenuSong != null || addToCollectionSong != null || songDetailsTarget != null ||
        collectionEditorState != null || confirmDeleteCollection != null || confirmClearEcho

    BackHandler(enabled = !anyOverlayOpen && libraryMode == AppLibraryMode.ONLINE) {
        viewModel.handleOnlineBackPress()
    }

    val playbackSourceLabel = playbackState.activePlaybackCollectionName?.takeIf { activeName ->
        if (libraryMode == AppLibraryMode.ONLINE) {
            activeName.isNotBlank() && activeName != "Online"
        } else {
            when (val browse = browsingSource) {
                is BrowsingSource.AllMusic -> true
                is BrowsingSource.CustomCollection -> browse.collectionId != playbackState.activePlaybackCollectionId
                is BrowsingSource.Smart -> browse.type.id != playbackState.activePlaybackCollectionId
            } && activeName.isNotBlank()
        }
    }

    val emptyCollectionName = (browsingSource as? BrowsingSource.CustomCollection)?.name?.takeIf {
        displayedSongs.isEmpty()
    }

    val onlineResultSummary = when {
        onlineBrowseTab == OnlineBrowseTab.OFFLINE && onlineCarouselQuery.isNotBlank() -> {
            "${onlineCarouselTracks.size} saved"
        }
        onlineBrowseTab == OnlineBrowseTab.OFFLINE && downloadedSongs.isNotEmpty() -> {
            "${downloadedSongs.size} offline"
        }
        onlineBrowseTab == OnlineBrowseTab.DISCOVER && isOnlineCarouselLoading -> {
            if (onlineCarouselQuery.isNotBlank()) "Searching…" else "Loading…"
        }
        onlineBrowseTab == OnlineBrowseTab.DISCOVER && !onlineCarouselError.isNullOrBlank() -> null
        onlineBrowseTab == OnlineBrowseTab.DISCOVER && onlineCarouselQuery.isNotBlank() -> {
            "${onlineCarouselTracks.size} result${if (onlineCarouselTracks.size == 1) "" else "s"}"
        }
        onlineBrowseTab == OnlineBrowseTab.DISCOVER && onlineCarouselTracks.isNotEmpty() -> {
            "Suggestions · ${onlineCarouselTracks.size}"
        }
        else -> null
    }

    val (onlineEmptyTitle, onlineEmptySubtitle, onlineEmptyActionLabel) = when {
        onlineBrowseTab == OnlineBrowseTab.OFFLINE && onlineCarouselQuery.isNotBlank() -> Triple(
            "No offline matches",
            "No downloaded songs match \"${onlineCarouselQuery.trim()}\".",
            "Clear search"
        )
        onlineBrowseTab == OnlineBrowseTab.OFFLINE -> Triple(
            "No offline songs yet",
            "Tap the download icon on any online card to save it for offline playback.",
            "Browse Discover"
        )
        isOnlineCarouselLoading -> Triple(
            if (onlineCarouselQuery.isNotBlank()) "Searching online…" else "Finding suggestions…",
            "Fetching tracks across connected sources.",
            null
        )
        !onlineCarouselError.isNullOrBlank() -> Triple(
            "Couldn't load online music",
            onlineCarouselError.orEmpty(),
            "Retry"
        )
        onlineCarouselQuery.isNotBlank() -> Triple(
            "No songs found",
            "Try a different song title or artist name.",
            "Clear search"
        )
        else -> Triple(
            "No suggestions yet",
            "Check your connection or open Settings → Music sources.",
            "Refresh"
        )
    }

    val onlineEmptyAction: (() -> Unit)? = when {
        onlineBrowseTab == OnlineBrowseTab.OFFLINE && onlineCarouselQuery.isNotBlank() -> viewModel::clearOnlineCarouselSearch
        onlineBrowseTab == OnlineBrowseTab.OFFLINE -> { { viewModel.selectOnlineTab(OnlineBrowseTab.DISCOVER) } }
        isOnlineCarouselLoading -> null
        !onlineCarouselError.isNullOrBlank() -> viewModel::retryOnlineCarousel
        onlineCarouselQuery.isNotBlank() -> viewModel::clearOnlineCarouselSearch
        else -> viewModel::retryOnlineCarousel
    }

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
                val topSpacerHeight = (totalHeight * 0.020f).coerceIn(8.dp, 20.dp)
                val midBreathingHeight = (totalHeight * 0.020f).coerceIn(10.dp, 20.dp)
                val controlsGapHeight = (totalHeight * 0.020f).coerceIn(10.dp, 20.dp)
                val bottomSafeSpacer = (totalHeight * 0.024f).coerceIn(12.dp, 22.dp)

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
                    Spacer(modifier = Modifier.height(topSpacerHeight + 8.dp))

                    // Branding (tap opens Echo listening story) + Local/Online mode switcher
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
                                .padding(horizontal = 24.dp, vertical = 1.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                MorphWordmark(
                                    theme = adaptedTheme,
                                    onClick = if (isLayoutEditorOpen) null else viewModel::openEcho
                                )
                                if (!isLayoutEditorOpen) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    LibraryModeSwitcher(
                                        selectedMode = libraryMode,
                                        theme = adaptedTheme,
                                        onSelectMode = viewModel::selectLibraryMode
                                    )
                                }
                            }
                        }
                    } else if (!isLayoutEditorOpen) {
                        LibraryModeSwitcher(
                            selectedMode = libraryMode,
                            theme = adaptedTheme,
                            onSelectMode = viewModel::selectLibraryMode
                        )
                    }

                    // Screen-specific quiet header (Local: Collection selector | Online: inline search + Discover/Offline)
                    if (!isLayoutEditorOpen) {
                        Spacer(modifier = Modifier.height(4.dp))
                        AnimatedContent(
                            targetState = libraryMode,
                            transitionSpec = {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                            },
                            label = "library_mode_header"
                        ) { mode ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (mode == AppLibraryMode.LOCAL) {
                                    CollectionSelector(
                                        label = browsingSource.label,
                                        theme = adaptedTheme,
                                        onClick = viewModel::openCollections
                                    )
                                } else {
                                    OnlineSearchStrip(
                                        query = onlineCarouselQuery,
                                        activeTab = onlineBrowseTab,
                                        isSearching = isOnlineCarouselLoading,
                                        downloadedCount = downloadedSongs.size,
                                        resultSummary = onlineResultSummary,
                                        errorMessage = onlineCarouselError,
                                        hasMore = onlineCarouselHasMore,
                                        theme = adaptedTheme,
                                        onQueryChanged = viewModel::updateOnlineCarouselQuery,
                                        onSubmitSearch = viewModel::submitOnlineCarouselSearch,
                                        onClearQuery = viewModel::clearOnlineCarouselSearch,
                                        onSelectTab = viewModel::selectOnlineTab,
                                        onRetry = viewModel::retryOnlineCarousel,
                                        onLoadMore = viewModel::loadMoreOnlineCarousel
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height((totalHeight * 0.008f).coerceIn(4.dp, 10.dp)))

                    // Signature 3D Cover-Flow Carousel (separate deck for Local vs Online screens)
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
                        AnimatedContent(
                            targetState = libraryMode,
                            transitionSpec = {
                                fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                            },
                            label = "library_mode_carousel",
                            modifier = Modifier.fillMaxSize()
                        ) { mode ->
                            if (mode == AppLibraryMode.LOCAL) {
                                CoverFlowCarousel(
                                    songs = displayedSongs,
                                    focusedIndex = focusedIndex,
                                    playingSongId = playbackState.currentSong?.id,
                                    favoriteSongIds = favoriteSongIds,
                                    downloadStates = downloadStates,
                                    favoritesOnlyMode = playbackState.favoritesOnlyMode && browsingSource is BrowsingSource.AllMusic,
                                    hasLibrarySongs = allLibrarySongs.isNotEmpty(),
                                    theme = adaptedTheme,
                                    sourceState = sourceState,
                                    onFocusedIndexChanged = viewModel::onFocusedIndexChanged,
                                    onFocusedCardTapped = viewModel::onFocusedCardTapped,
                                    onCardLongPress = viewModel::openSongContextMenu,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onDownloadTrack = viewModel::downloadTrack,
                                    onCancelDownload = viewModel::cancelDownload,
                                    onRemoveDownload = viewModel::removeDownload,
                                    onDisableFavoritesFilter = { viewModel.setFavoritesOnlyMode(false) },
                                    emptyCollectionName = emptyCollectionName,
                                    onAddSongsToCollection = viewModel::openAddSongsForCurrentEmptyBrowseCollection,
                                    onDragStateChanged = viewModel::onCarouselDragStateChanged,
                                    onChooseFolder = { folderPickerLauncher.launch(null) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                CoverFlowCarousel(
                                    songs = onlineCarouselTracks,
                                    focusedIndex = onlineFocusedIndex,
                                    playingSongId = playbackState.currentSong?.id,
                                    favoriteSongIds = favoriteSongIds,
                                    downloadStates = downloadStates,
                                    favoritesOnlyMode = false,
                                    hasLibrarySongs = onlineCarouselTracks.isNotEmpty(),
                                    theme = adaptedTheme,
                                    sourceState = sourceState,
                                    onFocusedIndexChanged = viewModel::onOnlineFocusedIndexChanged,
                                    onFocusedCardTapped = viewModel::onOnlineCardTapped,
                                    onCardLongPress = viewModel::openSongContextMenu,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onDownloadTrack = viewModel::downloadTrack,
                                    onCancelDownload = viewModel::cancelDownload,
                                    onRemoveDownload = viewModel::removeDownload,
                                    isOnlineEmpty = onlineCarouselTracks.isEmpty(),
                                    isOnlineLoading = isOnlineCarouselLoading,
                                    onlineEmptyTitle = onlineEmptyTitle,
                                    onlineEmptySubtitle = onlineEmptySubtitle,
                                    onlineEmptyActionLabel = onlineEmptyActionLabel,
                                    onOnlineEmptyAction = onlineEmptyAction,
                                    onDragStateChanged = viewModel::onCarouselDragStateChanged,
                                    onChooseFolder = { folderPickerLauncher.launch(null) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(midBreathingHeight))

                    // Floating Playback Information Bar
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
                                    playbackSourceLabel = playbackSourceLabel,
                                    onBarTapped = viewModel::onPlaybackBarTapped,
                                    onLongPress = playbackState.currentSong?.let { song ->
                                        { viewModel.openSongContextMenu(song) }
                                    },
                                    onToggleFavorite = { playbackState.currentSong?.id?.let(viewModel::toggleFavorite) },
                                    onToggleFavoritesFilter = viewModel::toggleFavoritesOnlyMode,
                                    onSeekTo = viewModel::seekTo
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(controlsGapHeight))

                    // Primary Playback Controls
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

            // Quiet one-time dismissible discovery hint (Local screen only)
            val showEchoHint = libraryMode == AppLibraryMode.LOCAL &&
                !echoPrefs.echoHintDismissed && !anyOverlayOpen && allLibrarySongs.isNotEmpty()
            val showCollectionsHint = libraryMode == AppLibraryMode.LOCAL &&
                echoPrefs.echoHintDismissed && !echoPrefs.collectionsHintDismissed &&
                !anyOverlayOpen && allLibrarySongs.isNotEmpty()
            val activeHintText = when {
                playbackModeCue != null -> null
                showEchoHint -> "Tap MORPH to explore your listening story."
                showCollectionsHint -> "Long-press a card to add it to a collection."
                else -> null
            }

            AnimatedVisibility(
                visible = activeHintText != null && !anyOverlayOpen,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 152.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = adaptedTheme.colors.midnightNavyColor.copy(alpha = 0.84f),
                    border = BorderStroke(0.65.dp, adaptedTheme.colors.glassHighlightColor.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            if (showEchoHint) viewModel.dismissEchoHint()
                            else viewModel.dismissCollectionsHint()
                        }
                ) {
                    Text(
                        text = activeHintText.orEmpty(),
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 11.sp,
                        color = adaptedTheme.colors.secondaryTextColor,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Subtle dismissible streaming/playback error pill with Retry
            val activePlaybackError = playbackState.playbackError
            AnimatedVisibility(
                visible = activePlaybackError != null && !anyOverlayOpen,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 148.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = adaptedTheme.colors.midnightNavyColor.copy(alpha = 0.92f),
                    border = BorderStroke(0.8.dp, adaptedTheme.colors.activeAccentColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .testTag("playback_error_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = adaptedTheme.colors.activeAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = activePlaybackError.orEmpty(),
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 11.5.sp,
                            color = adaptedTheme.colors.primaryTextColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Retry",
                            fontFamily = MorphFonts.SpaceGrotesk,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = adaptedTheme.colors.activeAccentColor,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = viewModel::retryPlayback)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("playback_error_retry")
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss playback error",
                            tint = adaptedTheme.colors.mutedTextColor,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = viewModel::clearPlaybackError)
                                .padding(6.dp)
                        )
                    }
                }
            }

            // Subtle ephemeral mode feedback pill
            AnimatedVisibility(
                visible = playbackModeCue != null && activePlaybackError == null && !anyOverlayOpen,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(240)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 148.dp)
            ) {
                val cueText = playbackModeCue.orEmpty()
                val isMagicCue = cueText == ShuffleMode.MAGIC_SHUFFLE.label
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
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = if (highlightCue) adaptedTheme.colors.activeAccentColor else adaptedTheme.colors.primaryTextColor
                        )
                    }
                }
            }

            // Layer 2: Same-screen Layout Editor Overlay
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

            // Layer 2: Glass Settings & Customization Overlay
            SettingsOverlay(
                visible = isSettingsOpen,
                theme = adaptedTheme,
                baseAccentColorHex = theme.colors.activeAccent,
                savedThemes = savedThemes,
                sourceState = sourceState,
                shuffleMode = playbackState.shuffleMode,
                favoritesOnlyMode = playbackState.favoritesOnlyMode,
                favoritesCount = favoriteSongIds.size,
                collectionsCount = collections.size,
                echoTrackingEnabled = echoPrefs.trackingEnabled,
                showSmartCollections = echoPrefs.showSmartCollections,
                canUndo = canUndoTheme,
                hasUnsavedChanges = hasUnsavedThemeChanges,
                importExportStatus = importExportStatus,
                onDismiss = viewModel::closeSettings,
                onEnterLayoutEditor = viewModel::enterLayoutEditor,
                onSelectShuffleMode = viewModel::setShuffleMode,
                onToggleFavoritesOnly = viewModel::setFavoritesOnlyMode,
                onOpenCollections = viewModel::openCollections,
                onOpenEcho = viewModel::openEcho,
                onToggleEchoTracking = viewModel::setEchoTrackingEnabled,
                onToggleSmartCollections = viewModel::setShowSmartCollections,
                onExportEchoData = {
                    exportEchoLauncher.launch("morph_echo_history.json")
                },
                onRequestClearEchoHistory = viewModel::requestClearEchoHistory,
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
                onRestoreFactoryPresets = viewModel::restoreFactoryPresets,
                musicSourcesContent = {
                    MusicSourcesAndStreamingSection(
                        theme = adaptedTheme,
                        providers = providerStatuses,
                        streamingPrefs = streamingPrefs,
                        subsonicConfig = subsonicConfig,
                        subsonicStatusMessage = subsonicStatusMessage,
                        subsonicTesting = subsonicTesting,
                        cacheUsage = cacheUsage,
                        downloadedCount = downloadedSongs.size,
                        downloadedBytes = downloadedTotalBytes,
                        onToggleAudius = viewModel::toggleAudius,
                        onToggleSubsonic = viewModel::toggleSubsonic,
                        onTestAndSaveSubsonic = viewModel::testAndSaveSubsonic,
                        onDisconnectSubsonic = viewModel::disconnectSubsonic,
                        onSelectAudioQuality = viewModel::selectAudioQuality,
                        onToggleWifiOnly = viewModel::toggleWifiOnly,
                        onToggleDiscoverySuggestions = viewModel::toggleDiscoverySuggestions,
                        onToggleRadio = viewModel::toggleRadioEnabled,
                        onClearCache = viewModel::clearCache,
                        onClearSearchHistory = viewModel::clearSearchHistory,
                        onClearDownloads = viewModel::removeAllDownloads
                    )
                }
            )

            // Layer 2: Minimal Quick-Search Overlay
            MinimalSearchOverlay(
                visible = isSearchOpen,
                query = searchQuery,
                results = searchResults,
                totalLibraryCount = allLibrarySongs.size,
                playingSongId = playbackState.currentSong?.id,
                favoriteSongIds = favoriteSongIds,
                favoritesOnly = searchFavoritesOnly,
                sourceFilter = searchSourceFilter,
                isSearchingOnline = isSearchingOnline,
                onlineErrorMessage = onlineErrorMessage,
                hasMoreOnline = hasMoreOnline,
                recentSearches = recentSearches,
                trendingTracks = trendingTracks,
                artistResults = artistResults,
                albumResults = albumResults,
                showDiscoverySuggestions = streamingPrefs.showDiscoverySuggestions && streamingPrefs.audiusEnabled,
                theme = adaptedTheme,
                onQueryChanged = viewModel::updateSearchQuery,
                onSubmitSearch = viewModel::submitSearchQuery,
                onSourceFilterChanged = viewModel::setSearchSourceFilter,
                onFavoritesFilterChanged = viewModel::setSearchFavoritesOnly,
                onRetryOnlineSearch = viewModel::retryOnlineSearch,
                onLoadMoreOnline = viewModel::loadMoreOnlineResults,
                onRemoveRecentSearch = viewModel::removeRecentSearch,
                onOpenArtist = viewModel::openArtistSummary,
                onOpenAlbum = viewModel::openAlbumSummary,
                onToggleFavorite = viewModel::toggleFavorite,
                onOpenSongMenu = viewModel::openSongContextMenu,
                onSelectSong = viewModel::selectSongFromSearch,
                onChooseFolder = { folderPickerLauncher.launch(null) },
                onDismiss = viewModel::closeSearch
            )

            // Layer 2: Collections Switcher & Reorder Overlay
            CollectionsOverlay(
                visible = isCollectionsOpen,
                browsingSource = browsingSource,
                activePlaybackCollectionId = playbackState.activePlaybackCollectionId,
                activePlaybackCollectionName = playbackState.activePlaybackCollectionName,
                allLibrarySongs = allLibrarySongs,
                collections = collections,
                smartCollections = smartCollections,
                showSmartCollections = echoPrefs.showSmartCollections,
                editingCollectionId = editingCollectionId,
                theme = adaptedTheme,
                onSelectBrowseSource = viewModel::selectBrowseSource,
                onPlayAllMusic = viewModel::playAllMusic,
                onPlayCollection = viewModel::playCollection,
                onPlayCollectionTrack = viewModel::playCollectionTrack,
                onPlaySmartCollection = viewModel::playSmartCollection,
                onCreateCollection = { viewModel.openCreateCollectionDialog() },
                onOpenCollectionEditor = viewModel::setEditingCollectionId,
                onRenameCollection = viewModel::openRenameCollectionDialog,
                onDeleteCollection = viewModel::requestDeleteCollection,
                onAddSongsToCollection = viewModel::openAddSongsDialog,
                onRemoveSongFromCollection = viewModel::removeSongFromCollection,
                onReorderCollectionTracks = viewModel::reorderCollectionTracks,
                onDismiss = viewModel::closeCollections
            )

            // Layer 2: MORPH Echo Listening Insights Overlay
            EchoOverlay(
                visible = isEchoOpen,
                summary = echoSummary,
                period = echoPeriod,
                trackingEnabled = echoPrefs.trackingEnabled,
                theme = adaptedTheme,
                onSelectPeriod = viewModel::selectEchoPeriod,
                onTapSong = viewModel::onEchoSongTapped,
                onSaveTopTracksAsCollection = { name, ids -> viewModel.saveTracksAsCollection(name, ids) },
                onSaveRecentAsCollection = { ids -> viewModel.saveTracksAsCollection("Recently Played", ids) },
                onDismiss = viewModel::closeEcho
            )

            // Layer 2: Artist & Album Detail Overlays
            ArtistDetailOverlay(
                visible = artistDetailOpen,
                loading = artistDetailLoading,
                errorMessage = artistDetailError,
                detail = artistDetail,
                playingSongId = playbackState.currentSong?.id,
                theme = adaptedTheme,
                onPlayTracks = { tracks, index, shuffle ->
                    viewModel.playTrackListFromDetail(artistDetail?.name ?: "Artist", tracks, index, shuffle)
                },
                onSaveAsCollection = viewModel::saveRemoteListAsCollection,
                onOpenAlbum = { albumId, _ ->
                    artistDetail?.providerId?.let { pid ->
                        viewModel.openAlbumById(pid, albumId)
                    }
                },
                onOpenSongMenu = viewModel::openSongContextMenu,
                onDismiss = viewModel::closeArtistDetail
            )

            AlbumDetailOverlay(
                visible = albumDetailOpen,
                loading = albumDetailLoading,
                errorMessage = albumDetailError,
                detail = albumDetail,
                playingSongId = playbackState.currentSong?.id,
                theme = adaptedTheme,
                onPlayTracks = { tracks, index, shuffle ->
                    viewModel.playTrackListFromDetail(albumDetail?.title ?: "Album", tracks, index, shuffle)
                },
                onSaveAsCollection = viewModel::saveRemoteListAsCollection,
                onOpenSongMenu = viewModel::openSongContextMenu,
                onDismiss = viewModel::closeAlbumDetail
            )

            // Layer 2: Synchronized Lyrics Overlay
            LyricsOverlay(
                visible = lyricsOpen,
                song = lyricsTargetSong,
                positionMs = if (playbackState.currentSong?.id == lyricsTargetSong?.id) playbackState.positionMs else 0L,
                loading = lyricsLoading,
                lyrics = lyricsData,
                theme = adaptedTheme,
                onSeekTo = { targetMs ->
                    if (playbackState.currentSong?.id == lyricsTargetSong?.id) {
                        viewModel.seekTo(targetMs)
                    }
                },
                onDismiss = viewModel::closeLyrics
            )

            // Layer 1/3: Contextual Song Menu
            SongContextMenuOverlay(
                song = contextMenuSong,
                isFavorite = contextMenuSong?.id?.let { it in favoriteSongIds } == true,
                downloadState = contextMenuSong?.id?.let { downloadStates[it] },
                currentCollectionName = viewModel.currentBrowseCollectionName,
                theme = adaptedTheme,
                onDismiss = viewModel::closeSongContextMenu,
                onAddToCollection = viewModel::openAddToCollectionForSong,
                onRemoveFromCurrentCollection = if (viewModel.currentBrowseCollectionName != null) {
                    viewModel::removeFromCurrentBrowseCollection
                } else null,
                onPlayNext = viewModel::playNextSong,
                onAddToQueue = viewModel::addToQueue,
                onStartRadio = viewModel::startRadio,
                onDownloadTrack = viewModel::downloadTrack,
                onCancelDownload = viewModel::cancelDownload,
                onRemoveDownload = viewModel::removeDownload,
                onViewArtist = viewModel::openArtistForSong,
                onViewAlbum = viewModel::openAlbumForSong,
                onViewLyrics = viewModel::openLyrics,
                onShareSong = { song ->
                    val safeUrl = song.shareUrl?.takeIf { UrlValidator.isSafeShareUrl(it) }
                    if (safeUrl != null) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${song.title} — ${song.artist}")
                            putExtra(Intent.EXTRA_TEXT, "${song.title} by ${song.artist}\n$safeUrl")
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share track"))
                        }
                    }
                },
                onPlayNow = viewModel::playSongNowFromMenu,
                onToggleFavorite = { viewModel.toggleFavorite(it.id) },
                onViewInfo = viewModel::openSongDetails
            )

            // Layer 3: Add To Collection Sheet
            AddToCollectionOverlay(
                song = addToCollectionSong,
                collections = collections,
                theme = adaptedTheme,
                onToggleMembership = viewModel::toggleTrackMembership,
                onCreateNewCollection = { song ->
                    viewModel.closeAddToCollection()
                    viewModel.openCreateCollectionDialog(initialSongIds = listOf(song.id))
                },
                onDismiss = viewModel::closeAddToCollection
            )

            // Layer 3: Song Details Dialog
            SongDetailsDialog(
                song = songDetailsTarget,
                theme = adaptedTheme,
                onDismiss = viewModel::closeSongDetails
            )

            // Layer 3: Create / Rename / Add Songs Collection Dialog
            val editor = collectionEditorState
            ThemedCollectionEditorDialog(
                visible = editor != null,
                theme = adaptedTheme,
                title = when (editor) {
                    is CollectionEditorState.Create -> "New collection"
                    is CollectionEditorState.Rename -> "Rename collection"
                    is CollectionEditorState.AddSongs -> "Edit songs"
                    null -> ""
                },
                initialName = when (editor) {
                    is CollectionEditorState.Create -> editor.defaultName
                    is CollectionEditorState.Rename -> editor.collection.name
                    is CollectionEditorState.AddSongs -> editor.collection.name
                    null -> ""
                },
                initialCoverUri = when (editor) {
                    is CollectionEditorState.Rename -> editor.collection.coverReference
                    is CollectionEditorState.AddSongs -> editor.collection.coverReference
                    else -> null
                },
                allSongs = allLibrarySongs,
                initialSelectedSongIds = when (editor) {
                    is CollectionEditorState.Create -> editor.initialSongIds
                    is CollectionEditorState.AddSongs -> editor.collection.orderedTrackIds
                    else -> emptyList()
                },
                showSongPicker = editor !is CollectionEditorState.Rename,
                confirmLabel = when (editor) {
                    is CollectionEditorState.Create -> "Create"
                    else -> "Save"
                },
                pickedCoverUriOverride = pickedCollectionCoverUri,
                onPickCoverImage = {
                    collectionCoverPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onConfirm = viewModel::confirmCollectionEditor,
                onDismiss = viewModel::dismissCollectionEditor
            )

            // Layer 3: Delete Collection Confirmation
            ConfirmGlassDialog(
                visible = confirmDeleteCollection != null,
                theme = adaptedTheme,
                title = "Delete collection?",
                message = "Remove \"${confirmDeleteCollection?.name.orEmpty()}\" from your collections. Your music files and listening history will not be deleted.",
                confirmLabel = "Delete",
                isDestructive = true,
                onConfirm = viewModel::confirmDeleteCollection,
                onDismiss = viewModel::dismissDeleteCollection
            )

            // Layer 3: Clear Echo Listening History Confirmation
            ConfirmGlassDialog(
                visible = confirmClearEcho,
                theme = adaptedTheme,
                title = "Clear listening history?",
                message = "This permanently removes all MORPH Echo listening stats and history stored on this device. Your songs and collections remain untouched.",
                confirmLabel = "Clear history",
                isDestructive = true,
                onConfirm = viewModel::confirmClearEchoHistory,
                onDismiss = viewModel::dismissClearEchoHistory
            )
        }
    }
}
