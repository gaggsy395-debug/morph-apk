package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.design.MorphFonts
import com.example.core.utilities.ArtworkHelper
import com.example.core.utilities.TimeFormatter
import com.example.domain.models.MusicCollection
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.domain.models.TrackDownloadState
import com.example.ui.effects.ProceduralArtwork
import com.example.ui.effects.floatingGlassShadow

@Composable
fun SongContextMenuOverlay(
    song: Song?,
    isFavorite: Boolean,
    currentCollectionName: String?,
    theme: ThemeConfig,
    downloadState: TrackDownloadState? = null,
    onDismiss: () -> Unit,
    onAddToCollection: (Song) -> Unit,
    onRemoveFromCurrentCollection: ((Song) -> Unit)? = null,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: ((Song) -> Unit)? = null,
    onStartRadio: ((Song) -> Unit)? = null,
    onDownloadTrack: ((Song) -> Unit)? = null,
    onCancelDownload: ((String) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    onViewArtist: ((Song) -> Unit)? = null,
    onViewAlbum: ((Song) -> Unit)? = null,
    onViewLyrics: ((Song) -> Unit)? = null,
    onShareSong: ((Song) -> Unit)? = null,
    onPlayNow: ((Song) -> Unit)? = null,
    onToggleFavorite: (Song) -> Unit,
    onViewInfo: (Song) -> Unit
) {
    if (song != null) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors
    val reducedMotion = theme.behavior.reducedMotion
    val fontFamily = MorphFonts.resolve(theme.typography.fontFamily)

    AnimatedVisibility(
        visible = song != null,
        enter = fadeIn(tween(if (reducedMotion) 80 else 180)),
        exit = fadeOut(tween(if (reducedMotion) 80 else 140)),
        modifier = Modifier.fillMaxSize()
    ) {
        val currentSong = song ?: return@AnimatedVisibility
        val context = LocalContext.current
        val artworkRequest = remember(currentSong.artworkPath, currentSong.providerId) {
            ArtworkHelper.toCoilModel(currentSong)?.let { model ->
                ImageRequest.Builder(context).data(model).crossfade(true).build()
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 24.dp)
        ) {
            AnimatedVisibility(
                visible = song != null,
                enter = scaleIn(initialScale = 0.94f, animationSpec = tween(if (reducedMotion) 80 else 200)) + fadeIn(),
                exit = scaleOut(targetScale = 0.95f, animationSpec = tween(if (reducedMotion) 70 else 140)) + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.midnightNavyColor.copy(alpha = 0.94f),
                    border = BorderStroke(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            0f to colors.glassHighlightColor.copy(alpha = 0.36f),
                            1f to colors.glassHighlightColor.copy(alpha = 0.10f)
                        )
                    ),
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .floatingGlassShadow(
                            cornerRadius = 24.dp,
                            shadowIntensity = 0.65f,
                            elevationScale = 0.9f,
                            backgroundColor = colors.deepBackgroundColor
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("song_context_menu")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        // Song preview header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.secondaryNavyColor)
                            ) {
                                if (artworkRequest != null) {
                                    AsyncImage(
                                        model = artworkRequest,
                                        contentDescription = "${currentSong.title} artwork",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    ProceduralArtwork(
                                        song = currentSong,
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
                                    text = currentSong.title,
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp,
                                    color = colors.primaryTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = currentSong.artist,
                                    fontFamily = fontFamily,
                                    fontSize = 12.sp,
                                    color = colors.secondaryTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = colors.glassHighlightColor.copy(alpha = 0.12f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )

                        if (onPlayNow != null) {
                            ContextMenuRow(
                                icon = Icons.Rounded.PlayArrow,
                                label = "Play track",
                                theme = theme,
                                onClick = {
                                    onDismiss()
                                    onPlayNow(currentSong)
                                },
                                modifier = Modifier.testTag("context_play_now")
                            )
                        }

                        ContextMenuRow(
                            icon = Icons.Rounded.LibraryMusic,
                            label = "Add to collection…",
                            theme = theme,
                            onClick = {
                                onDismiss()
                                onAddToCollection(currentSong)
                            },
                            modifier = Modifier.testTag("context_add_to_collection")
                        )

                        if (onRemoveFromCurrentCollection != null && !currentCollectionName.isNullOrBlank()) {
                            ContextMenuRow(
                                icon = Icons.Rounded.RemoveCircleOutline,
                                label = "Remove from $currentCollectionName",
                                theme = theme,
                                onClick = {
                                    onDismiss()
                                    onRemoveFromCurrentCollection(currentSong)
                                },
                                modifier = Modifier.testTag("context_remove_from_collection")
                            )
                        }

                        ContextMenuRow(
                            icon = Icons.Rounded.QueueMusic,
                            label = "Play next",
                            theme = theme,
                            onClick = {
                                onDismiss()
                                onPlayNext(currentSong)
                            },
                            modifier = Modifier.testTag("context_play_next")
                        )

                        if (onAddToQueue != null) {
                            ContextMenuRow(
                                icon = Icons.Rounded.PlaylistAdd,
                                label = "Add to queue",
                                theme = theme,
                                onClick = {
                                    onDismiss()
                                    onAddToQueue(currentSong)
                                },
                                modifier = Modifier.testTag("context_add_to_queue")
                            )
                        }

                        if (onStartRadio != null) {
                            ContextMenuRow(
                                icon = Icons.Rounded.Radio,
                                label = "Start radio",
                                theme = theme,
                                onClick = {
                                    onDismiss()
                                    onStartRadio(currentSong)
                                },
                                modifier = Modifier.testTag("context_start_radio")
                            )
                        }

                        if (currentSong.isRemote && (onDownloadTrack != null || onRemoveDownload != null)) {
                            val isActive = downloadState?.isActive == true
                            val isDone = downloadState?.isDownloaded == true
                            val pct = ((downloadState?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                            when {
                                isActive && onCancelDownload != null -> {
                                    ContextMenuRow(
                                        icon = Icons.Rounded.Close,
                                        label = if (pct > 0) "Cancel download ($pct%)" else "Cancel download",
                                        theme = theme,
                                        onClick = {
                                            onDismiss()
                                            onCancelDownload(currentSong.id)
                                        },
                                        modifier = Modifier.testTag("context_cancel_download")
                                    )
                                }
                                isDone && onRemoveDownload != null -> {
                                    ContextMenuRow(
                                        icon = Icons.Rounded.DeleteOutline,
                                        label = "Remove offline download",
                                        theme = theme,
                                        onClick = {
                                            onDismiss()
                                            onRemoveDownload(currentSong.id)
                                        },
                                        modifier = Modifier.testTag("context_remove_download")
                                    )
                                }
                                onDownloadTrack != null -> {
                                    ContextMenuRow(
                                        icon = Icons.Rounded.Download,
                                        label = "Download for offline",
                                        theme = theme,
                                        onClick = {
                                            onDismiss()
                                            onDownloadTrack(currentSong)
                                        },
                                        modifier = Modifier.testTag("context_download_offline")
                                    )
                                }
                            }
                        }

                        if (onViewLyrics != null && currentSong.supportsLyrics) {
                            ContextMenuRow(
                                icon = Icons.Rounded.Lyrics,
                                label = "Lyrics",
                                theme = theme,
                                onClick = {
                                    onDismiss()
                                    onViewLyrics(currentSong)
                                },
                                modifier = Modifier.testTag("context_lyrics")
                            )
                        }

                        if (onViewArtist != null && currentSong.artist.isNotBlank() && !currentSong.artist.equals("Unknown artist", ignoreCase = true)) {
                            ContextMenuRow(
                                icon = Icons.Rounded.Person,
                                label = "View artist",
                                theme = theme,
                                onClick = {
                                    onDismiss()
                                    onViewArtist(currentSong)
                                },
                                modifier = Modifier.testTag("context_view_artist")
                            )
                        }

                        if (onViewAlbum != null && (!currentSong.albumId.isNullOrBlank() || (!currentSong.isRemote && currentSong.album.isNotBlank()))) {
                            ContextMenuRow(
                                icon = Icons.Rounded.Album,
                                label = "View album",
                                theme = theme,
                                onClick = {
                                    onDismiss()
                                    onViewAlbum(currentSong)
                                },
                                modifier = Modifier.testTag("context_view_album")
                            )
                        }

                        ContextMenuRow(
                            icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            label = if (isFavorite) "Remove from favorites" else "Add to favorites",
                            theme = theme,
                            accent = isFavorite,
                            onClick = {
                                onDismiss()
                                onToggleFavorite(currentSong)
                            },
                            modifier = Modifier.testTag("context_toggle_favorite")
                        )

                        if (onShareSong != null && !currentSong.shareUrl.isNullOrBlank()) {
                            ContextMenuRow(
                                icon = Icons.Rounded.Share,
                                label = "Share track",
                                theme = theme,
                                onClick = {
                                    onDismiss()
                                    onShareSong(currentSong)
                                },
                                modifier = Modifier.testTag("context_share_track")
                            )
                        }

                        ContextMenuRow(
                            icon = Icons.Rounded.Info,
                            label = "Song details",
                            theme = theme,
                            onClick = {
                                onDismiss()
                                onViewInfo(currentSong)
                            },
                            modifier = Modifier.testTag("context_song_details")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRow(
    icon: ImageVector,
    label: String,
    theme: ThemeConfig,
    accent: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = theme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (accent) colors.activeAccentColor else colors.primaryTextColor.copy(alpha = 0.85f),
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            fontFamily = MorphFonts.PlusJakartaSans,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            color = if (accent) colors.activeAccentColor else colors.primaryTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AddToCollectionOverlay(
    song: Song?,
    collections: List<MusicCollection>,
    theme: ThemeConfig,
    onToggleMembership: (songId: String, collectionId: String, shouldBeMember: Boolean) -> Unit,
    onCreateNewCollection: (Song) -> Unit,
    onDismiss: () -> Unit
) {
    if (song != null) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors

    AnimatedVisibility(
        visible = song != null,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize()
    ) {
        val targetSong = song ?: return@AnimatedVisibility
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.midnightNavyColor.copy(alpha = 0.94f),
                border = BorderStroke(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        0f to colors.glassHighlightColor.copy(alpha = 0.34f),
                        1f to colors.glassHighlightColor.copy(alpha = 0.10f)
                    )
                ),
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .navigationBarsPadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("add_to_collection_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Add to collection",
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp,
                                color = colors.primaryTextColor
                            )
                            Text(
                                text = targetSong.title,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 12.sp,
                                color = colors.secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.secondaryTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = colors.glassHighlightColor.copy(alpha = 0.12f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clickable { onCreateNewCollection(targetSong) }
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .testTag("add_to_collection_new_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(colors.activeAccentColor.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = colors.activeAccentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "New collection",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = colors.activeAccentColor
                        )
                    }

                    if (collections.isEmpty()) {
                        Text(
                            text = "No collections yet. Create one above to keep this song close.",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 12.5.sp,
                            color = colors.secondaryTextColor,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                            items(items = collections, key = { it.id }) { collection ->
                                val isMember = targetSong.id in collection.orderedTrackIds
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clickable {
                                            onToggleMembership(targetSong.id, collection.id, !isMember)
                                        }
                                        .padding(horizontal = 20.dp, vertical = 10.dp)
                                        .testTag("membership_row_${collection.id}")
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = collection.name,
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp,
                                            color = colors.primaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${collection.trackCount} track${if (collection.trackCount == 1) "" else "s"}",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 11.5.sp,
                                            color = colors.secondaryTextColor
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isMember) colors.activeAccentColor.copy(alpha = 0.22f)
                                                else colors.secondaryNavyColor.copy(alpha = 0.65f)
                                            )
                                    ) {
                                        if (isMember) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "In collection",
                                                tint = colors.activeAccentColor,
                                                modifier = Modifier.size(16.dp)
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
}

@Composable
fun SongDetailsDialog(
    song: Song?,
    theme: ThemeConfig,
    onDismiss: () -> Unit
) {
    if (song != null) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors
    AnimatedVisibility(
        visible = song != null,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(130)),
        modifier = Modifier.fillMaxSize()
    ) {
        val item = song ?: return@AnimatedVisibility
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.midnightNavyColor.copy(alpha = 0.94f),
                border = BorderStroke(0.9.dp, colors.glassHighlightColor.copy(alpha = 0.26f)),
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("song_details_dialog")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Text(
                        text = "Song details",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = colors.primaryTextColor
                    )
                    DetailLine("Title", item.title, theme)
                    DetailLine("Artist", item.artist.ifBlank { "Unknown Artist" }, theme)
                    if (item.album.isNotBlank()) DetailLine("Album", item.album, theme)
                    if (item.genre.isNotBlank()) DetailLine("Genre", item.genre, theme)
                    DetailLine("Source", item.sourceBadgeLabel, theme)
                    DetailLine("Duration", TimeFormatter.formatDuration(item.durationMs), theme)
                    if (!item.releaseDate.isNullOrBlank()) DetailLine("Release", item.releaseDate.take(10), theme)
                    if (item.fileName.isNotBlank()) DetailLine("File", item.fileName, theme)
                    if (item.sizeBytes > 0L) {
                        val mb = item.sizeBytes / (1024f * 1024f)
                        DetailLine("Size", String.format("%.1f MB", mb), theme)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.secondaryNavyColor.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onDismiss)
                    ) {
                        Text(
                            text = "Done",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = colors.primaryTextColor,
                            modifier = Modifier
                                .padding(vertical = 11.dp)
                                .align(Alignment.CenterHorizontally)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, theme: ThemeConfig) {
    val colors = theme.colors
    Column {
        Text(
            text = label.uppercase(),
            fontFamily = MorphFonts.SpaceGrotesk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.5.sp,
            letterSpacing = 1.0.sp,
            color = colors.mutedTextColor
        )
        Text(
            text = value,
            fontFamily = MorphFonts.PlusJakartaSans,
            fontSize = 13.sp,
            color = colors.primaryTextColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
