package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.design.MorphFonts
import com.example.core.utilities.ArtworkHelper
import com.example.core.utilities.HapticHelper
import com.example.core.utilities.TimeFormatter
import com.example.domain.models.AlbumSummary
import com.example.domain.models.ArtistSummary
import com.example.domain.models.SearchSourceFilter
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.ui.effects.ProceduralArtwork
import com.example.ui.effects.floatingGlassShadow
import kotlinx.coroutines.delay

@Composable
fun MinimalSearchOverlay(
    visible: Boolean,
    query: String,
    results: List<Song>,
    totalLibraryCount: Int,
    playingSongId: String?,
    favoriteSongIds: Set<String> = emptySet(),
    favoritesOnly: Boolean = false,
    sourceFilter: SearchSourceFilter = SearchSourceFilter.ALL,
    isSearchingOnline: Boolean = false,
    onlineErrorMessage: String? = null,
    hasMoreOnline: Boolean = false,
    recentSearches: List<String> = emptyList(),
    trendingTracks: List<Song> = emptyList(),
    artistResults: List<ArtistSummary> = emptyList(),
    albumResults: List<AlbumSummary> = emptyList(),
    showDiscoverySuggestions: Boolean = true,
    theme: ThemeConfig,
    onQueryChanged: (String) -> Unit,
    onSubmitSearch: (String) -> Unit = {},
    onSourceFilterChanged: (SearchSourceFilter) -> Unit = {},
    onFavoritesFilterChanged: (Boolean) -> Unit = {},
    onRetryOnlineSearch: () -> Unit = {},
    onLoadMoreOnline: () -> Unit = {},
    onRemoveRecentSearch: (String) -> Unit = {},
    onOpenArtist: (ArtistSummary) -> Unit = {},
    onOpenAlbum: (AlbumSummary) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onOpenSongMenu: (Song) -> Unit = {},
    onSelectSong: (Song) -> Unit,
    onChooseFolder: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors
    val reducedMotion = theme.behavior.reducedMotion
    val fontFamily = MorphFonts.resolve(theme.typography.fontFamily)
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val view = LocalView.current

    LaunchedEffect(visible) {
        if (visible) {
            delay(80L)
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reducedMotion) 90 else 200)) +
            slideInVertically(tween(if (reducedMotion) 90 else 220)) { -it / 10 },
        exit = fadeOut(tween(if (reducedMotion) 80 else 160)) +
            slideOutVertically(tween(if (reducedMotion) 80 else 160)) { -it / 12 },
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                // 1. Minimal Frosted Search Capsule
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = colors.midnightNavyColor.copy(alpha = 0.90f),
                    border = BorderStroke(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            0f to colors.glassHighlightColor.copy(alpha = 0.42f),
                            1f to colors.glassHighlightColor.copy(alpha = 0.14f)
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .floatingGlassShadow(
                            cornerRadius = 26.dp,
                            shadowIntensity = 0.75f,
                            elevationScale = 0.9f,
                            backgroundColor = colors.deepBackgroundColor
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp)
                    ) {
                        if (isSearchingOnline) {
                            CircularProgressIndicator(
                                color = colors.activeAccentColor,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = colors.activeAccentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Search songs, artists, online…",
                                    fontFamily = fontFamily,
                                    fontSize = 14.sp,
                                    color = colors.secondaryTextColor.copy(alpha = 0.75f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChanged,
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = colors.primaryTextColor
                                ),
                                cursorBrush = SolidColor(colors.activeAccentColor),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        onSubmitSearch(query)
                                        focusManager.clearFocus()
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("search_input_field")
                            )
                        }

                        if (query.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.glassHighlightColor.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onQueryChanged("") }
                                    .testTag("search_clear_button")
                            ) {
                                Text(
                                    text = "Clear",
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = colors.secondaryTextColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("search_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close_cd),
                                tint = colors.secondaryTextColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Translucent Results Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.midnightNavyColor.copy(alpha = 0.90f),
                    border = BorderStroke(
                        width = 0.85.dp,
                        brush = Brush.verticalGradient(
                            0f to colors.glassHighlightColor.copy(alpha = 0.30f),
                            1f to colors.glassHighlightColor.copy(alpha = 0.10f)
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 470.dp)
                        .floatingGlassShadow(
                            cornerRadius = 22.dp,
                            shadowIntensity = 0.72f,
                            elevationScale = 0.95f,
                            backgroundColor = colors.deepBackgroundColor
                        )
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Filter pills: All | On device | Online | Favorites
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            SearchSourceFilter.entries.forEach { filter ->
                                SearchFilterPill(
                                    label = filter.label,
                                    selected = sourceFilter == filter && !favoritesOnly,
                                    theme = theme,
                                    onClick = {
                                        onFavoritesFilterChanged(false)
                                        onSourceFilterChanged(filter)
                                    },
                                    modifier = Modifier.testTag("search_filter_${filter.name.lowercase()}")
                                )
                            }
                            SearchFilterPill(
                                label = "Favorites",
                                selected = favoritesOnly,
                                theme = theme,
                                showHeart = true,
                                onClick = { onFavoritesFilterChanged(!favoritesOnly) },
                                modifier = Modifier.testTag("search_filter_favorites")
                            )
                        }

                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = colors.glassHighlightColor.copy(alpha = 0.10f)
                        )

                        if (!onlineErrorMessage.isNullOrBlank() && sourceFilter != SearchSourceFilter.LOCAL) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFFF7182).copy(alpha = 0.08f))
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = onlineErrorMessage,
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontSize = 11.5.sp,
                                    color = colors.secondaryTextColor,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Retry",
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = colors.activeAccentColor,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onRetryOnlineSearch)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        val showingEmptyQueryDiscovery = query.isBlank() && !favoritesOnly &&
                            (sourceFilter == SearchSourceFilter.ONLINE || totalLibraryCount == 0 || recentSearches.isNotEmpty() || trendingTracks.isNotEmpty())

                        if (totalLibraryCount == 0 && query.isBlank() && sourceFilter == SearchSourceFilter.LOCAL) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = colors.activeAccentColor.copy(alpha = 0.85f),
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.search_empty_library),
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontSize = 13.sp,
                                    color = colors.secondaryTextColor
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = colors.activeAccentColor.copy(alpha = 0.18f),
                                    border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            onDismiss()
                                            onChooseFolder()
                                        }
                                ) {
                                    Text(
                                        text = stringResource(R.string.empty_state_action),
                                        fontFamily = MorphFonts.PlusJakartaSans,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = colors.activeAccentColor,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(vertical = 6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Recent searches when query is empty
                                if (query.isBlank() && recentSearches.isNotEmpty() && !favoritesOnly) {
                                    item(key = "recent_header") {
                                        SectionHeaderLabel("RECENT SEARCHES", theme)
                                    }
                                    item(key = "recent_chips") {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                        ) {
                                            recentSearches.take(8).forEach { recent ->
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = colors.secondaryNavyColor.copy(alpha = 0.56f),
                                                    border = BorderStroke(0.6.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(50))
                                                        .clickable {
                                                            onQueryChanged(recent)
                                                            onSubmitSearch(recent)
                                                        }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.History, null, tint = colors.mutedTextColor, modifier = Modifier.size(13.dp))
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text(
                                                            text = recent,
                                                            fontFamily = MorphFonts.PlusJakartaSans,
                                                            fontSize = 11.5.sp,
                                                            color = colors.primaryTextColor,
                                                            maxLines = 1
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = "Remove search",
                                                            tint = colors.mutedTextColor,
                                                            modifier = Modifier
                                                                .size(13.dp)
                                                                .clickable { onRemoveRecentSearch(recent) }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Artist quick matches when searching
                                if (query.isNotBlank() && artistResults.isNotEmpty() && !favoritesOnly) {
                                    item(key = "artists_header") {
                                        SectionHeaderLabel("ARTISTS", theme)
                                    }
                                    item(key = "artists_row") {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                        ) {
                                            artistResults.take(6).forEach { artist ->
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = colors.secondaryNavyColor.copy(alpha = 0.50f),
                                                    border = BorderStroke(0.6.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable { onOpenArtist(artist) }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.size(26.dp).clip(CircleShape).background(colors.deepBackgroundColor)
                                                        ) {
                                                            val model = ArtworkHelper.toCoilModel(artist.artworkUrl)
                                                            if (model != null) {
                                                                AsyncImage(model, artist.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                                            } else {
                                                                Icon(Icons.Rounded.Person, null, tint = colors.activeAccentColor, modifier = Modifier.size(15.dp))
                                                            }
                                                        }
                                                        Spacer(modifier = Modifier.width(7.dp))
                                                        Text(
                                                            text = artist.name,
                                                            fontFamily = MorphFonts.PlusJakartaSans,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 12.sp,
                                                            color = colors.primaryTextColor,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Album quick matches when searching
                                if (query.isNotBlank() && albumResults.isNotEmpty() && !favoritesOnly) {
                                    item(key = "albums_header") {
                                        SectionHeaderLabel("ALBUMS", theme)
                                    }
                                    item(key = "albums_row") {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                        ) {
                                            albumResults.take(6).forEach { album ->
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = colors.secondaryNavyColor.copy(alpha = 0.50f),
                                                    border = BorderStroke(0.6.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable { onOpenAlbum(album) }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Album, null, tint = colors.activeAccentColor, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = album.title,
                                                            fontFamily = MorphFonts.PlusJakartaSans,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 12.sp,
                                                            color = colors.primaryTextColor,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Trending discovery suggestions when query is empty & allowed
                                if (showingEmptyQueryDiscovery && showDiscoverySuggestions && trendingTracks.isNotEmpty() && sourceFilter != SearchSourceFilter.LOCAL) {
                                    item(key = "trending_header") {
                                        SectionHeaderLabel("DISCOVER ONLINE · AUDIUS", theme)
                                    }
                                    items(items = trendingTracks.take(12), key = { "trend_${it.id}" }) { song ->
                                        SearchTrackRow(
                                            song = song,
                                            isPlaying = song.id == playingSongId,
                                            isFavorite = song.id in favoriteSongIds,
                                            showSourceTag = true,
                                            theme = theme,
                                            onToggleFavorite = { onToggleFavorite(song.id) },
                                            onOpenMenu = { onOpenSongMenu(song) },
                                            onClick = {
                                                HapticHelper.perform(
                                                    view = view,
                                                    enabled = theme.playbackControls.hapticEnabled,
                                                    intensity = theme.playbackControls.hapticIntensity,
                                                    event = HapticHelper.HapticEvent.SECONDARY_ACTION
                                                )
                                                focusManager.clearFocus()
                                                onSelectSong(song)
                                            }
                                        )
                                    }
                                }

                                // Track results section
                                if (results.isNotEmpty() && !(query.isBlank() && sourceFilter == SearchSourceFilter.ONLINE)) {
                                    item(key = "tracks_header") {
                                        val label = if (query.isBlank()) {
                                            if (favoritesOnly) "FAVORITES (${results.size})" else "ON DEVICE (${results.size})"
                                        } else {
                                            "${results.size} RESULT${if (results.size == 1) "" else "S"}"
                                        }
                                        SectionHeaderLabel(label, theme)
                                    }
                                    items(
                                        items = results,
                                        key = { it.id }
                                    ) { song ->
                                        SearchTrackRow(
                                            song = song,
                                            isPlaying = song.id == playingSongId,
                                            isFavorite = song.id in favoriteSongIds,
                                            showSourceTag = sourceFilter == SearchSourceFilter.ALL || song.isRemote,
                                            theme = theme,
                                            onToggleFavorite = { onToggleFavorite(song.id) },
                                            onOpenMenu = { onOpenSongMenu(song) },
                                            onClick = {
                                                HapticHelper.perform(
                                                    view = view,
                                                    enabled = theme.playbackControls.hapticEnabled,
                                                    intensity = theme.playbackControls.hapticIntensity,
                                                    event = HapticHelper.HapticEvent.SECONDARY_ACTION
                                                )
                                                focusManager.clearFocus()
                                                if (query.isNotBlank()) onSubmitSearch(query)
                                                onSelectSong(song)
                                            }
                                        )
                                    }

                                    if (hasMoreOnline && query.isNotBlank() && sourceFilter != SearchSourceFilter.LOCAL) {
                                        item(key = "load_more") {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = colors.secondaryNavyColor.copy(alpha = 0.56f),
                                                border = BorderStroke(0.7.dp, colors.glassHighlightColor.copy(alpha = 0.16f)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable(enabled = !isSearchingOnline, onClick = onLoadMoreOnline)
                                            ) {
                                                Text(
                                                    text = if (isSearchingOnline) "Loading more…" else "Load more online results",
                                                    fontFamily = MorphFonts.PlusJakartaSans,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 12.sp,
                                                    color = colors.activeAccentColor,
                                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                    modifier = Modifier.padding(vertical = 10.dp)
                                                )
                                            }
                                        }
                                    }
                                } else if (query.isNotBlank() && !isSearchingOnline && results.isEmpty()) {
                                    item(key = "no_matches") {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 28.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.search_no_matches),
                                                fontFamily = MorphFonts.PlusJakartaSans,
                                                fontSize = 13.sp,
                                                color = colors.secondaryTextColor
                                            )
                                        }
                                    }
                                } else if (favoritesOnly && results.isEmpty()) {
                                    item(key = "empty_favs") {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 28.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.favorites_empty_subtitle),
                                                fontFamily = MorphFonts.PlusJakartaSans,
                                                fontSize = 13.sp,
                                                color = colors.secondaryTextColor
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
private fun SectionHeaderLabel(label: String, theme: ThemeConfig) {
    Text(
        text = label,
        fontFamily = MorphFonts.SpaceGrotesk,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 1.1.sp,
        color = theme.colors.mutedTextColor,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)
    )
}

@Composable
private fun SearchFilterPill(
    label: String,
    selected: Boolean,
    theme: ThemeConfig,
    showHeart: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = theme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) {
            colors.activeAccentColor.copy(alpha = 0.22f)
        } else {
            colors.secondaryNavyColor.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            0.7.dp,
            if (selected) {
                colors.activeAccentColor.copy(alpha = 0.65f)
            } else {
                colors.glassHighlightColor.copy(alpha = 0.14f)
            }
        ),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            if (showHeart) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = if (selected) colors.activeAccentColor else colors.secondaryTextColor,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = label,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 11.sp,
                color = if (selected) colors.activeAccentColor else colors.secondaryTextColor,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchTrackRow(
    song: Song,
    isPlaying: Boolean,
    isFavorite: Boolean,
    showSourceTag: Boolean,
    theme: ThemeConfig,
    onToggleFavorite: () -> Unit,
    onOpenMenu: () -> Unit,
    onClick: () -> Unit
) {
    val colors = theme.colors
    val fontFamily = MorphFonts.resolve(theme.typography.fontFamily)
    val context = LocalContext.current
    val view = LocalView.current
    val artworkRequest = remember(song.artworkPath, song.providerId) {
        ArtworkHelper.toCoilModel(song)?.let { model ->
            ImageRequest.Builder(context).data(model).crossfade(true).build()
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    HapticHelper.perform(
                        view = view,
                        enabled = theme.playbackControls.hapticEnabled,
                        intensity = theme.playbackControls.hapticIntensity,
                        event = HapticHelper.HapticEvent.SECONDARY_ACTION
                    )
                    onOpenMenu()
                }
            )
            .background(
                if (isPlaying) colors.activeAccentColor.copy(alpha = 0.10f) else Color.Transparent
            )
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("search_result_${song.id}")
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.secondaryNavyColor)
        ) {
            if (artworkRequest != null) {
                AsyncImage(
                    model = artworkRequest,
                    contentDescription = "${song.title} artwork",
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
            if (isPlaying) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = colors.activeAccentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontFamily = fontFamily,
                fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.sp,
                color = if (isPlaying) colors.activeAccentColor else colors.primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val subtitle = buildList {
                add(song.artist)
                if (showSourceTag) {
                    add(song.sourceBadgeLabel)
                } else if (song.album.isNotBlank() && !song.album.equals("Unknown Album", ignoreCase = true)) {
                    add(song.album)
                }
            }.joinToString(" · ")
            Text(
                text = subtitle,
                fontFamily = fontFamily,
                fontSize = 11.sp,
                color = colors.secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(34.dp)
                .clip(CircleShape)
                .clickable {
                    HapticHelper.perform(
                        view = view,
                        enabled = theme.playbackControls.hapticEnabled,
                        intensity = theme.playbackControls.hapticIntensity,
                        event = HapticHelper.HapticEvent.SECONDARY_ACTION
                    )
                    onToggleFavorite()
                }
                .testTag("search_favorite_${song.id}")
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = stringResource(
                    if (isFavorite) R.string.favorite_remove_cd else R.string.favorite_add_cd
                ),
                tint = if (isFavorite) {
                    colors.activeAccentColor
                } else {
                    colors.mutedTextColor.copy(alpha = 0.65f)
                },
                modifier = Modifier.size(16.dp)
            )
        }

        Text(
            text = TimeFormatter.formatDuration(song.durationMs),
            fontFamily = MorphFonts.JetBrainsMono,
            fontSize = 10.5.sp,
            color = if (isPlaying) colors.activeAccentColor else colors.mutedTextColor
        )

        IconButton(
            onClick = onOpenMenu,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("search_menu_${song.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More options for ${song.title}",
                tint = colors.mutedTextColor.copy(alpha = 0.78f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
