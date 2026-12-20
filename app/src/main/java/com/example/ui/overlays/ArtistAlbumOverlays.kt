package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.domain.models.AlbumDetail
import com.example.domain.models.ArtistDetail
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.ui.effects.ProceduralArtwork

@Composable
fun ArtistDetailOverlay(
    visible: Boolean,
    loading: Boolean,
    errorMessage: String?,
    detail: ArtistDetail?,
    playingSongId: String?,
    theme: ThemeConfig,
    onPlayTracks: (List<Song>, Int, Boolean) -> Unit,
    onSaveAsCollection: (String, List<Song>) -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenSongMenu: (Song) -> Unit,
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }
    DetailSheetContainer(
        visible = visible,
        theme = theme,
        testTag = "artist_detail_overlay",
        onDismiss = onDismiss
    ) {
        val colors = theme.colors
        val fontFamily = MorphFonts.resolve(theme.typography.fontFamily)
        val context = LocalContext.current

        when {
            loading -> DetailLoadingState("Loading artist…", theme, onDismiss)
            detail == null -> DetailErrorState(errorMessage ?: "Artist details unavailable.", theme, onDismiss)
            else -> {
                val artModel = remember(detail.artworkUrl) {
                    ArtworkHelper.toCoilModel(detail.artworkUrl, allowHttpForPersonalServer = true)
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryNavyColor)
                        ) {
                            if (artModel != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(artModel).crossfade(true).build(),
                                    contentDescription = detail.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = colors.activeAccentColor.copy(alpha = 0.78f),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detail.sourceType.displayLabel.uppercase(),
                                fontFamily = MorphFonts.SpaceGrotesk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.5.sp,
                                letterSpacing = 1.1.sp,
                                color = colors.activeAccentColor
                            )
                            Text(
                                text = detail.name,
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 20.sp,
                                color = colors.primaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildList {
                                detail.trackCount?.takeIf { it > 0 }?.let { add("$it tracks") }
                                detail.followerCount?.takeIf { it > 0 }?.let { add("$it followers") }
                            }.joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontSize = 11.5.sp,
                                    color = colors.secondaryTextColor
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.secondaryTextColor
                            )
                        }
                    }

                    if (!detail.bio.isNullOrBlank()) {
                        Text(
                            text = detail.bio,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 12.sp,
                            color = colors.secondaryTextColor,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }

                    if (detail.tracks.isNotEmpty()) {
                        DetailActionButtons(
                            theme = theme,
                            onPlay = { onPlayTracks(detail.tracks, 0, false) },
                            onShuffle = { onPlayTracks(detail.tracks, 0, true) },
                            onSaveCollection = { onSaveAsCollection(detail.name, detail.tracks) }
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = colors.glassHighlightColor.copy(alpha = 0.10f),
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (detail.albums.isNotEmpty()) {
                            item(key = "albums_header") {
                                Text(
                                    text = "ALBUMS & RELEASES",
                                    fontFamily = MorphFonts.SpaceGrotesk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.1.sp,
                                    color = colors.mutedTextColor,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                                )
                            }
                            itemsIndexed(detail.albums, key = { _, alb -> "alb_${alb.providerId}_${alb.albumId}" }) { _, alb ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clickable { onOpenAlbum(alb.providerId, alb.albumId) }
                                        .padding(horizontal = 20.dp, vertical = 8.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.secondaryNavyColor)
                                    ) {
                                        val albArt = ArtworkHelper.toCoilModel(alb.artworkUrl, allowHttpForPersonalServer = true)
                                        if (albArt != null) {
                                            AsyncImage(
                                                model = albArt,
                                                contentDescription = alb.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Album, null, tint = colors.secondaryTextColor, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = alb.title,
                                            fontFamily = fontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.5.sp,
                                            color = colors.primaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = listOfNotNull(alb.releaseYear, alb.trackCount.takeIf { it > 0 }?.let { "$it tracks" })
                                            .joinToString(" · ")
                                        if (sub.isNotBlank()) {
                                            Text(sub, fontFamily = MorphFonts.PlusJakartaSans, fontSize = 11.sp, color = colors.secondaryTextColor)
                                        }
                                    }
                                }
                            }
                        }

                        if (detail.tracks.isNotEmpty()) {
                            item(key = "tracks_header") {
                                Text(
                                    text = "TRACKS (${detail.tracks.size})",
                                    fontFamily = MorphFonts.SpaceGrotesk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.1.sp,
                                    color = colors.mutedTextColor,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                )
                            }
                            itemsIndexed(detail.tracks, key = { idx, t -> "${t.id}_$idx" }) { index, song ->
                                DetailTrackRow(
                                    song = song,
                                    isPlaying = song.id == playingSongId,
                                    theme = theme,
                                    onClick = { onPlayTracks(detail.tracks, index, false) },
                                    onOpenMenu = { onOpenSongMenu(song) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumDetailOverlay(
    visible: Boolean,
    loading: Boolean,
    errorMessage: String?,
    detail: AlbumDetail?,
    playingSongId: String?,
    theme: ThemeConfig,
    onPlayTracks: (List<Song>, Int, Boolean) -> Unit,
    onSaveAsCollection: (String, List<Song>) -> Unit,
    onOpenSongMenu: (Song) -> Unit,
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }
    DetailSheetContainer(
        visible = visible,
        theme = theme,
        testTag = "album_detail_overlay",
        onDismiss = onDismiss
    ) {
        val colors = theme.colors
        val fontFamily = MorphFonts.resolve(theme.typography.fontFamily)
        val context = LocalContext.current

        when {
            loading -> DetailLoadingState("Loading album…", theme, onDismiss)
            detail == null -> DetailErrorState(errorMessage ?: "Album details unavailable.", theme, onDismiss)
            else -> {
                val artModel = remember(detail.artworkUrl) {
                    ArtworkHelper.toCoilModel(detail.artworkUrl, allowHttpForPersonalServer = true)
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.secondaryNavyColor)
                        ) {
                            if (artModel != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(artModel).crossfade(true).build(),
                                    contentDescription = detail.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = null,
                                    tint = colors.activeAccentColor.copy(alpha = 0.78f),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detail.sourceType.displayLabel.uppercase(),
                                fontFamily = MorphFonts.SpaceGrotesk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.5.sp,
                                letterSpacing = 1.1.sp,
                                color = colors.activeAccentColor
                            )
                            Text(
                                text = detail.title,
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 19.sp,
                                color = colors.primaryTextColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = listOfNotNull(
                                detail.artist.takeIf { it.isNotBlank() },
                                detail.releaseDate?.take(4),
                                "${detail.tracks.size} tracks"
                            ).joinToString(" · ")
                            Text(
                                text = sub,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 11.5.sp,
                                color = colors.secondaryTextColor
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.secondaryTextColor
                            )
                        }
                    }

                    if (detail.tracks.isNotEmpty()) {
                        DetailActionButtons(
                            theme = theme,
                            onPlay = { onPlayTracks(detail.tracks, 0, false) },
                            onShuffle = { onPlayTracks(detail.tracks, 0, true) },
                            onSaveCollection = { onSaveAsCollection(detail.title, detail.tracks) }
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = colors.glassHighlightColor.copy(alpha = 0.10f),
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(detail.tracks, key = { idx, t -> "${t.id}_$idx" }) { index, song ->
                            DetailTrackRow(
                                song = song,
                                isPlaying = song.id == playingSongId,
                                theme = theme,
                                onClick = { onPlayTracks(detail.tracks, index, false) },
                                onOpenMenu = { onOpenSongMenu(song) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSheetContainer(
    visible: Boolean,
    theme: ThemeConfig,
    testTag: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = theme.colors
    val reducedMotion = theme.behavior.reducedMotion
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
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(tween(if (reducedMotion) 100 else 240)) { it / 2 } + fadeIn(),
                exit = slideOutVertically(tween(if (reducedMotion) 90 else 200)) { it / 2 } + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                    color = colors.midnightNavyColor.copy(alpha = 0.92f),
                    border = BorderStroke(
                        0.9.dp,
                        Brush.verticalGradient(
                            0f to colors.glassHighlightColor.copy(alpha = 0.34f),
                            1f to colors.glassHighlightColor.copy(alpha = 0.10f)
                        )
                    ),
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(0.84f)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag(testTag)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun DetailActionButtons(
    theme: ThemeConfig,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onSaveCollection: () -> Unit
) {
    val colors = theme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = colors.activeAccentColor.copy(alpha = 0.24f),
            border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.65f)),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onPlay)
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayArrow, null, tint = colors.activeAccentColor, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", fontFamily = MorphFonts.PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.activeAccentColor)
            }
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = colors.secondaryNavyColor.copy(alpha = 0.65f),
            border = BorderStroke(0.7.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onShuffle)
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shuffle, null, tint = colors.primaryTextColor, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Shuffle", fontFamily = MorphFonts.PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = colors.primaryTextColor)
            }
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = colors.secondaryNavyColor.copy(alpha = 0.65f),
            border = BorderStroke(0.7.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onSaveCollection)
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp)
            ) {
                Icon(Icons.Rounded.LibraryAdd, "Save as collection", tint = colors.primaryTextColor, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DetailTrackRow(
    song: Song,
    isPlaying: Boolean,
    theme: ThemeConfig,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit
) {
    val colors = theme.colors
    val fontFamily = MorphFonts.resolve(theme.typography.fontFamily)
    val artModel = remember(song.artworkPath, song.providerId) { ArtworkHelper.toCoilModel(song) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .background(if (isPlaying) colors.activeAccentColor.copy(alpha = 0.10f) else Color.Transparent)
            .padding(start = 20.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.secondaryNavyColor)
        ) {
            if (artModel != null) {
                AsyncImage(
                    model = artModel,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ProceduralArtwork(song, theme.carousel.fallbackArtworkStyle, theme, compact = true, modifier = Modifier.fillMaxSize())
            }
            if (isPlaying) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.44f))
                ) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = colors.activeAccentColor, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontFamily = fontFamily,
                fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.5.sp,
                color = if (isPlaying) colors.activeAccentColor else colors.primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist,
                fontFamily = fontFamily,
                fontSize = 11.5.sp,
                color = colors.secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = TimeFormatter.formatDuration(song.durationMs),
            fontFamily = MorphFonts.JetBrainsMono,
            fontSize = 11.sp,
            color = colors.mutedTextColor
        )
        IconButton(onClick = onOpenMenu, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Rounded.MoreVert, "More options", tint = colors.mutedTextColor, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DetailLoadingState(label: String, theme: ThemeConfig, onDismiss: () -> Unit) {
    val colors = theme.colors
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Rounded.Close, "Close", tint = colors.secondaryTextColor)
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            CircularProgressIndicator(color = colors.activeAccentColor, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(label, fontFamily = MorphFonts.PlusJakartaSans, fontSize = 13.sp, color = colors.secondaryTextColor)
        }
    }
}

@Composable
private fun DetailErrorState(message: String, theme: ThemeConfig, onDismiss: () -> Unit) {
    val colors = theme.colors
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Rounded.Close, "Close", tint = colors.secondaryTextColor)
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(32.dp)
        ) {
            Text(
                text = message,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 13.5.sp,
                color = colors.secondaryTextColor
            )
        }
    }
}
