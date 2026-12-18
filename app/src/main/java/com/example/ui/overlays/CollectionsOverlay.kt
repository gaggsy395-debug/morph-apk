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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.design.MorphFonts
import com.example.data.ai.AiPlaylistState
import com.example.data.echo.EchoTimeCalculator
import com.example.domain.models.BrowsingSource
import com.example.domain.models.MusicCollection
import com.example.domain.models.SmartCollection
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.ui.effects.ProceduralArtwork
import java.io.File

@Composable
fun CollectionsOverlay(
    visible: Boolean,
    browsingSource: BrowsingSource,
    activePlaybackCollectionId: String?,
    activePlaybackCollectionName: String?,
    allLibrarySongs: List<Song>,
    collections: List<MusicCollection>,
    smartCollections: List<SmartCollection>,
    showSmartCollections: Boolean,
    editingCollectionId: String?,
    theme: ThemeConfig,
    onSelectBrowseSource: (BrowsingSource) -> Unit,
    onPlayAllMusic: () -> Unit,
    onPlayCollection: (MusicCollection, Boolean) -> Unit,
    onPlayCollectionTrack: (MusicCollection, Int) -> Unit,
    onPlaySmartCollection: (SmartCollection, Boolean) -> Unit,
    onCreateCollection: () -> Unit,
    onOpenCollectionEditor: (String?) -> Unit,
    onRenameCollection: (MusicCollection) -> Unit,
    onDeleteCollection: (MusicCollection) -> Unit,
    onAddSongsToCollection: (MusicCollection) -> Unit,
    onRemoveSongFromCollection: (String, String) -> Unit,
    onReorderCollectionTracks: (String, List<String>) -> Unit,
    aiPlaylistState: AiPlaylistState = AiPlaylistState.Idle,
    onAiSortByGenre: () -> Unit = {},
    onAiOpenMoodPlaylist: () -> Unit = {},
    onAiCancel: () -> Unit = {},
    onAiRetry: () -> Unit = {},
    onAiDismissStatus: () -> Unit = {},
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler {
            if (editingCollectionId != null) {
                onOpenCollectionEditor(null)
            } else {
                onDismiss()
            }
        }
    }

    val colors = theme.colors
    val reducedMotion = theme.behavior.reducedMotion
    val activeDetailCollection = remember(collections, editingCollectionId) {
        editingCollectionId?.let { id -> collections.firstOrNull { it.id == id } }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reducedMotion) 90 else 220)),
        exit = fadeOut(tween(if (reducedMotion) 80 else 180)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.54f))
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
                    animationSpec = if (reducedMotion) tween(120)
                    else spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(tween(200)),
                exit = slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(200)) + fadeOut(tween(160))
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                    color = colors.midnightNavyColor.copy(alpha = 0.90f),
                    border = BorderStroke(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            0f to colors.glassHighlightColor.copy(alpha = 0.34f),
                            1f to colors.glassHighlightColor.copy(alpha = 0.08f)
                        )
                    ),
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(0.80f)
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("collections_overlay_panel")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .width(38.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(colors.glassHighlightColor.copy(alpha = 0.28f))
                                .align(Alignment.CenterHorizontally)
                        )

                        if (activeDetailCollection != null) {
                            CollectionDetailContent(
                                collection = activeDetailCollection,
                                isPlayingFromThis = activePlaybackCollectionId == activeDetailCollection.id,
                                theme = theme,
                                onBack = { onOpenCollectionEditor(null) },
                                onClose = onDismiss,
                                onPlay = { onPlayCollection(activeDetailCollection, false) },
                                onShuffle = { onPlayCollection(activeDetailCollection, true) },
                                onPlayTrackAt = { idx -> onPlayCollectionTrack(activeDetailCollection, idx) },
                                onAddSongs = { onAddSongsToCollection(activeDetailCollection) },
                                onRename = { onRenameCollection(activeDetailCollection) },
                                onDelete = { onDeleteCollection(activeDetailCollection) },
                                onRemoveSong = { trackId -> onRemoveSongFromCollection(activeDetailCollection.id, trackId) },
                                onReorder = { ordered -> onReorderCollectionTracks(activeDetailCollection.id, ordered) }
                            )
                        } else {
                            CollectionSwitcherContent(
                                browsingSource = browsingSource,
                                activePlaybackCollectionId = activePlaybackCollectionId,
                                activePlaybackCollectionName = activePlaybackCollectionName,
                                allLibrarySongs = allLibrarySongs,
                                collections = collections,
                                smartCollections = smartCollections,
                                showSmartCollections = showSmartCollections,
                                theme = theme,
                                onClose = onDismiss,
                                onSelectBrowse = { source ->
                                    onSelectBrowseSource(source)
                                    onDismiss()
                                },
                                onPlayAllMusic = {
                                    onPlayAllMusic()
                                    onDismiss()
                                },
                                onPlayCollection = { col, shuffle ->
                                    onPlayCollection(col, shuffle)
                                    onDismiss()
                                },
                                onPlaySmart = { sc, shuffle ->
                                    onPlaySmartCollection(sc, shuffle)
                                    onDismiss()
                                },
                                onOpenEditor = { col -> onOpenCollectionEditor(col.id) },
                                onRename = onRenameCollection,
                                onDelete = onDeleteCollection,
                                onCreateCollection = onCreateCollection,
                                aiPlaylistState = aiPlaylistState,
                                onAiSortByGenre = onAiSortByGenre,
                                onAiOpenMoodPlaylist = onAiOpenMoodPlaylist,
                                onAiCancel = onAiCancel,
                                onAiRetry = onAiRetry,
                                onAiDismissStatus = onAiDismissStatus
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionSwitcherContent(
    browsingSource: BrowsingSource,
    activePlaybackCollectionId: String?,
    activePlaybackCollectionName: String?,
    allLibrarySongs: List<Song>,
    collections: List<MusicCollection>,
    smartCollections: List<SmartCollection>,
    showSmartCollections: Boolean,
    theme: ThemeConfig,
    onClose: () -> Unit,
    onSelectBrowse: (BrowsingSource) -> Unit,
    onPlayAllMusic: () -> Unit,
    onPlayCollection: (MusicCollection, Boolean) -> Unit,
    onPlaySmart: (SmartCollection, Boolean) -> Unit,
    onOpenEditor: (MusicCollection) -> Unit,
    onRename: (MusicCollection) -> Unit,
    onDelete: (MusicCollection) -> Unit,
    onCreateCollection: () -> Unit,
    aiPlaylistState: AiPlaylistState,
    onAiSortByGenre: () -> Unit,
    onAiOpenMoodPlaylist: () -> Unit,
    onAiCancel: () -> Unit,
    onAiRetry: () -> Unit,
    onAiDismissStatus: () -> Unit
) {
    val colors = theme.colors
    val allDuration = remember(allLibrarySongs) { allLibrarySongs.sumOf { it.durationMs.coerceAtLeast(0L) } }
    val allArtwork = remember(allLibrarySongs) { allLibrarySongs.mapNotNull { it.artworkPath }.distinct().take(4) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 10.dp, top = 8.dp, bottom = 6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Your collections",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    color = colors.primaryTextColor
                )
                if (!activePlaybackCollectionName.isNullOrBlank()) {
                    Text(
                        text = "Playing from $activePlaybackCollectionName",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 11.5.sp,
                        color = colors.activeAccentColor.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("collections_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close collections",
                    tint = colors.primaryTextColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.weight(1f)
        ) {
            // All music row
            item(key = "all_music_row") {
                val isSelected = browsingSource is BrowsingSource.AllMusic
                val isPlayingSource = activePlaybackCollectionId == null
                CollectionRowItem(
                    name = "All music",
                    subtitle = buildMetaLine(allLibrarySongs.size, allDuration, isPlayingSource && !isSelected),
                    coverUri = null,
                    mosaicPaths = allArtwork,
                    fallbackSong = allLibrarySongs.firstOrNull(),
                    isSelected = isSelected,
                    badge = null,
                    theme = theme,
                    onClick = { onSelectBrowse(BrowsingSource.AllMusic) },
                    trailingContent = {
                        IconButton(
                            onClick = onPlayAllMusic,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play all music",
                                tint = colors.secondaryTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    modifier = Modifier.testTag("collection_row_all_music")
                )
            }

            if (collections.isNotEmpty()) {
                item(key = "manual_divider") {
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = colors.glassHighlightColor.copy(alpha = 0.10f),
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp)
                    )
                }
                itemsIndexed(items = collections, key = { _, col -> col.id }) { _, col ->
                    var menuOpen by remember { mutableStateOf(false) }
                    val isSelected = (browsingSource as? BrowsingSource.CustomCollection)?.collectionId == col.id
                    val isPlayingSource = activePlaybackCollectionId == col.id
                    CollectionRowItem(
                        name = col.name,
                        subtitle = buildMetaLine(col.trackCount, col.totalDurationMs, isPlayingSource && !isSelected),
                        coverUri = col.coverReference,
                        mosaicPaths = col.previewArtworkPaths,
                        fallbackSong = col.availableSongs.firstOrNull(),
                        isSelected = isSelected,
                        badge = if (isPlayingSource) "Playing" else null,
                        theme = theme,
                        onClick = { onSelectBrowse(BrowsingSource.CustomCollection(col.id, col.name)) },
                        trailingContent = {
                            Box {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("collection_menu_${col.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Manage ${col.name}",
                                        tint = colors.secondaryTextColor,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                    containerColor = colors.midnightNavyColor
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Play collection", color = colors.primaryTextColor) },
                                        onClick = {
                                            menuOpen = false
                                            onPlayCollection(col, false)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Shuffle collection", color = colors.primaryTextColor) },
                                        onClick = {
                                            menuOpen = false
                                            onPlayCollection(col, true)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Browse & reorder", color = colors.primaryTextColor) },
                                        onClick = {
                                            menuOpen = false
                                            onOpenEditor(col)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Rename", color = colors.primaryTextColor) },
                                        onClick = {
                                            menuOpen = false
                                            onRename(col)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = Color(0xFFFF7182)) },
                                        onClick = {
                                            menuOpen = false
                                            onDelete(col)
                                        }
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("collection_row_${col.id}")
                    )
                }
            } else {
                item(key = "collections_empty") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 36.dp, vertical = 34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = colors.secondaryTextColor.copy(alpha = 0.55f),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Your music, your way.",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            color = colors.primaryTextColor,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Create a collection for the songs that belong together.",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 12.5.sp,
                            color = colors.secondaryTextColor,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Optional smart collections (disabled by default in Settings)
            if (showSmartCollections && smartCollections.isNotEmpty()) {
                item(key = "smart_header") {
                    Text(
                        text = "SMART COLLECTIONS",
                        fontFamily = MorphFonts.SpaceGrotesk,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 1.1.sp,
                        color = colors.mutedTextColor,
                        modifier = Modifier.padding(start = 22.dp, top = 16.dp, bottom = 6.dp)
                    )
                }
                itemsIndexed(items = smartCollections, key = { _, sc -> sc.type.id }) { _, sc ->
                    val isSelected = (browsingSource as? BrowsingSource.Smart)?.type == sc.type
                    val isPlayingSource = activePlaybackCollectionId == sc.type.id
                    CollectionRowItem(
                        name = sc.type.displayName,
                        subtitle = "${sc.songs.size} tracks · Smart",
                        coverUri = null,
                        mosaicPaths = sc.previewArtworkPaths,
                        fallbackSong = sc.songs.firstOrNull(),
                        isSelected = isSelected,
                        badge = if (isPlayingSource) "Playing" else null,
                        theme = theme,
                        onClick = { onSelectBrowse(BrowsingSource.Smart(sc.type)) },
                        trailingContent = {
                            IconButton(
                                onClick = { onPlaySmart(sc, false) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play ${sc.type.displayName}",
                                    tint = colors.secondaryTextColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    )
                }
            }

            // Subtle Create collection action
            item(key = "create_collection_row") {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(onClick = onCreateCollection)
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .testTag("create_collection_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.secondaryNavyColor.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colors.activeAccentColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "Create collection",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.5.sp,
                        color = colors.activeAccentColor
                    )
                }
            }

            // Quiet on-demand AI organization tools inside Collections overlay only
            item(key = "ai_organize_section") {
                AiOrganizeSection(
                    hasLibrarySongs = allLibrarySongs.isNotEmpty(),
                    aiState = aiPlaylistState,
                    theme = theme,
                    onSortByGenre = onAiSortByGenre,
                    onOpenMoodPlaylist = onAiOpenMoodPlaylist,
                    onCancel = onAiCancel,
                    onRetry = onAiRetry,
                    onDismissStatus = onAiDismissStatus
                )
            }
        }
    }
}

@Composable
private fun CollectionDetailContent(
    collection: MusicCollection,
    isPlayingFromThis: Boolean,
    theme: ThemeConfig,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onAddSongs: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onRemoveSong: (String) -> Unit,
    onReorder: (List<String>) -> Unit
) {
    val colors = theme.colors
    val songs = remember(collection.availableSongs) {
        mutableStateListOf<Song>().apply { addAll(collection.availableSongs) }
    }
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to collections",
                    tint = colors.primaryTextColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = collection.name,
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = colors.primaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildMetaLine(collection.trackCount, collection.totalDurationMs, isPlayingFromThis),
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontSize = 11.5.sp,
                    color = colors.secondaryTextColor
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = colors.primaryTextColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Play / Shuffle / Add actions
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.activeAccentColor.copy(alpha = 0.22f),
                border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = songs.isNotEmpty(), onClick = onPlay)
                    .testTag("collection_detail_play")
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = colors.activeAccentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Play",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.activeAccentColor
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.secondaryNavyColor.copy(alpha = 0.6f),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = songs.isNotEmpty(), onClick = onShuffle)
                    .testTag("collection_detail_shuffle")
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = null,
                        tint = colors.primaryTextColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Shuffle",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = colors.primaryTextColor
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.secondaryNavyColor.copy(alpha = 0.6f),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAddSongs)
                    .testTag("collection_detail_add_songs")
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add songs",
                        tint = colors.primaryTextColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 2.dp)
        ) {
            Text(
                text = "Rename",
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 12.sp,
                color = colors.secondaryTextColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onRename)
                    .padding(vertical = 6.dp, horizontal = 4.dp)
            )
            Text(
                text = "Delete",
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 12.sp,
                color = Color(0xFFFF7182).copy(alpha = 0.9f),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onDelete)
                    .padding(vertical = 6.dp, horizontal = 4.dp)
            )
            if (songs.size > 1) {
                Text(
                    text = "Hold handle to reorder",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontSize = 11.sp,
                    color = colors.mutedTextColor,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }

        HorizontalDivider(
            thickness = 0.6.dp,
            color = colors.glassHighlightColor.copy(alpha = 0.10f),
            modifier = Modifier.padding(top = 6.dp)
        )

        if (songs.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp)
            ) {
                Text(
                    text = "This collection is empty.",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    color = colors.primaryTextColor
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Add songs to build a listening queue just for this moment.",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontSize = 12.5.sp,
                    color = colors.secondaryTextColor,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.activeAccentColor.copy(alpha = 0.18f),
                    border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onAddSongs)
                ) {
                    Text(
                        text = "Add songs",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = colors.activeAccentColor,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(items = songs, key = { _, s -> s.id }) { index, song ->
                    val isDragging = draggedIndex == index
                    val context = LocalContext.current
                    val artReq = remember(song.artworkPath) {
                        song.artworkPath?.let { ImageRequest.Builder(context).data(File(it)).build() }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 10f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragDeltaY else 0f
                                scaleX = if (isDragging) 1.02f else 1f
                                scaleY = if (isDragging) 1.02f else 1f
                            }
                            .background(if (isDragging) colors.glassSurfaceColor.copy(alpha = 0.85f) else Color.Transparent)
                            .clickable { onPlayTrackAt(index) }
                            .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = "Drag to reorder ${song.title}",
                            tint = colors.mutedTextColor.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(32.dp)
                                .padding(6.dp)
                                .pointerInput(songs.size) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggedIndex = index
                                            dragDeltaY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val curr = draggedIndex ?: return@detectDragGesturesAfterLongPress
                                            dragDeltaY += dragAmount.y
                                            val rowHeightPx = 156f
                                            if (dragDeltaY > rowHeightPx && curr < songs.lastIndex) {
                                                val moved = songs.removeAt(curr)
                                                songs.add(curr + 1, moved)
                                                draggedIndex = curr + 1
                                                dragDeltaY -= rowHeightPx
                                            } else if (dragDeltaY < -rowHeightPx && curr > 0) {
                                                val moved = songs.removeAt(curr)
                                                songs.add(curr - 1, moved)
                                                draggedIndex = curr - 1
                                                dragDeltaY += rowHeightPx
                                            }
                                        },
                                        onDragEnd = {
                                            draggedIndex = null
                                            dragDeltaY = 0f
                                            onReorder(songs.map { it.id })
                                        },
                                        onDragCancel = {
                                            draggedIndex = null
                                            dragDeltaY = 0f
                                        }
                                    )
                                }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.secondaryNavyColor)
                        ) {
                            if (artReq != null) {
                                AsyncImage(
                                    model = artReq,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                ProceduralArtwork(
                                    song = song,
                                    style = theme.carousel.fallbackArtworkStyle,
                                    theme = theme,
                                    compact = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.5.sp,
                                color = colors.primaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.artist,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 11.5.sp,
                                color = colors.secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // Accessible move buttons for users who prefer taps over drag
                        if (index > 0) {
                            IconButton(
                                onClick = {
                                    val moved = songs.removeAt(index)
                                    songs.add(index - 1, moved)
                                    onReorder(songs.map { it.id })
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = "Move ${song.title} up",
                                    tint = colors.mutedTextColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (index < songs.lastIndex) {
                            IconButton(
                                onClick = {
                                    val moved = songs.removeAt(index)
                                    songs.add(index + 1, moved)
                                    onReorder(songs.map { it.id })
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Move ${song.title} down",
                                    tint = colors.mutedTextColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { onRemoveSong(song.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RemoveCircleOutline,
                                contentDescription = "Remove ${song.title} from collection",
                                tint = colors.secondaryTextColor.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionRowItem(
    name: String,
    subtitle: String,
    coverUri: String?,
    mosaicPaths: List<String>,
    fallbackSong: Song?,
    isSelected: Boolean,
    badge: String?,
    theme: ThemeConfig,
    onClick: () -> Unit,
    trailingContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = theme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(if (isSelected) colors.activeAccentColor.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 22.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
    ) {
        CollectionPreviewArt(
            coverUri = coverUri,
            mosaicPaths = mosaicPaths,
            fallbackSong = fallbackSong,
            theme = theme
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = name,
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 15.sp,
                    color = if (isSelected) colors.primaryTextColor else colors.primaryTextColor.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (badge != null) {
                    Text(
                        text = badge,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        color = colors.activeAccentColor
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 12.sp,
                color = colors.secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = colors.activeAccentColor,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(18.dp)
            )
        }
        trailingContent()
    }
}

@Composable
private fun CollectionPreviewArt(
    coverUri: String?,
    mosaicPaths: List<String>,
    fallbackSong: Song?,
    theme: ThemeConfig
) {
    val colors = theme.colors
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.secondaryNavyColor.copy(alpha = 0.8f))
    ) {
        when {
            !coverUri.isNullOrBlank() -> {
                AsyncImage(
                    model = coverUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            mosaicPaths.size >= 4 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f)) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(File(mosaicPaths[0])).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(File(mosaicPaths[1])).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                    Row(modifier = Modifier.weight(1f)) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(File(mosaicPaths[2])).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(File(mosaicPaths[3])).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
            mosaicPaths.isNotEmpty() -> {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(File(mosaicPaths.first())).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            fallbackSong != null -> {
                ProceduralArtwork(
                    song = fallbackSong,
                    style = theme.carousel.fallbackArtworkStyle,
                    theme = theme,
                    compact = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    tint = colors.secondaryTextColor.copy(alpha = 0.5f),
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.Center)
                )
            }
        }
    }
}

private fun buildMetaLine(trackCount: Int, totalDurationMs: Long, playingIndicator: Boolean): String {
    val countPart = "$trackCount track${if (trackCount == 1) "" else "s"}"
    val durPart = if (totalDurationMs > 0L) " · ${EchoTimeCalculator.formatDurationHuman(totalDurationMs)}" else ""
    val playPart = if (playingIndicator) " · Active queue" else ""
    return countPart + durPart + playPart
}
