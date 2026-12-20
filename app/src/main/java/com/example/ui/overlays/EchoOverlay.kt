package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.design.MorphFonts
import com.example.data.echo.EchoTimeCalculator
import com.example.domain.models.EchoActivityBucket
import com.example.domain.models.EchoAlbumStat
import com.example.domain.models.EchoArtistStat
import com.example.domain.models.EchoHistoryItem
import com.example.domain.models.EchoInsight
import com.example.domain.models.EchoPeriod
import com.example.domain.models.EchoSongStat
import com.example.domain.models.EchoSummary
import com.example.domain.models.ThemeConfig
import com.example.domain.models.TrackRankMode
import java.io.File
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun EchoOverlay(
    visible: Boolean,
    summary: EchoSummary,
    period: EchoPeriod,
    trackingEnabled: Boolean,
    theme: ThemeConfig,
    onSelectPeriod: (EchoPeriod) -> Unit,
    onTapSong: (trackId: String, isAvailable: Boolean) -> Unit,
    onSaveTopTracksAsCollection: (String, List<String>) -> Unit,
    onSaveRecentAsCollection: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors
    val reducedMotion = theme.behavior.reducedMotion
    var rankMode by remember { mutableStateOf(TrackRankMode.LISTENING_TIME) }
    var showAllTopTracks by remember { mutableStateOf(false) }
    var selectedBucketIndex by remember(period, summary.activityBuckets.size) { mutableIntStateOf(-1) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reducedMotion) 100 else 280)) +
            slideInVertically(tween(if (reducedMotion) 100 else 300)) { it / 10 },
        exit = fadeOut(tween(if (reducedMotion) 90 else 220)) +
            slideOutVertically(tween(if (reducedMotion) 90 else 220)) { it / 12 },
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colors.deepBackgroundColor.copy(alpha = 0.96f),
                        0.45f to colors.midnightNavyColor.copy(alpha = 0.95f),
                        1f to colors.deepBackgroundColor.copy(alpha = 0.98f)
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("echo_overlay")
        ) {
            // Subtle atmospheric accent halo behind editorial hero
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                colors.activeAccentColor.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            radius = 700f
                        )
                    )
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 10.dp, top = 12.dp, bottom = 6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MORPH ECHO",
                            fontFamily = MorphFonts.SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            letterSpacing = 2.4.sp,
                            color = colors.primaryTextColor
                        )
                        Text(
                            text = "Your listening story.",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 11.5.sp,
                            color = colors.secondaryTextColor.copy(alpha = 0.78f)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("echo_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Echo",
                            tint = colors.primaryTextColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                // Period selector pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                ) {
                    EchoPeriod.entries.forEach { item ->
                        val selected = item == period
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) colors.activeAccentColor.copy(alpha = 0.20f) else Color.Transparent,
                            border = if (selected) {
                                BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.55f))
                            } else {
                                BorderStroke(0.6.dp, colors.glassHighlightColor.copy(alpha = 0.14f))
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { onSelectPeriod(item) }
                                .testTag("echo_period_${item.name.lowercase()}")
                        ) {
                            Text(
                                text = item.label,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 11.5.sp,
                                color = if (selected) colors.activeAccentColor else colors.secondaryTextColor,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 44.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (!summary.hasSufficientData) {
                        item(key = "echo_empty") {
                            EchoEmptyState(
                                trackingEnabled = trackingEnabled,
                                period = period,
                                theme = theme
                            )
                        }
                    } else {
                        // 1. Editorial Hero Statistic
                        item(key = "echo_hero") {
                            EchoHeroSection(summary = summary, reducedMotion = reducedMotion, theme = theme)
                        }

                        if (summary.onlineListeningMs > 0L) {
                            item(key = "echo_source_split") {
                                val total = (summary.localListeningMs + summary.onlineListeningMs).coerceAtLeast(1L)
                                val onlineFrac = (summary.onlineListeningMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                val localPct = ((1f - onlineFrac) * 100f).toInt()
                                val onlinePct = 100 - localPct
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "On device $localPct%",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 11.5.sp,
                                            color = colors.secondaryTextColor
                                        )
                                        Text(
                                            text = "Online $onlinePct%",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            color = colors.activeAccentColor
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(colors.glassHighlightColor.copy(alpha = 0.14f))
                                    ) {
                                        if (1f - onlineFrac > 0.01f) {
                                            Box(
                                                modifier = Modifier
                                                    .weight((1f - onlineFrac).coerceAtLeast(0.01f))
                                                    .fillMaxHeight()
                                                    .background(colors.secondaryTextColor.copy(alpha = 0.52f))
                                            )
                                        }
                                        if (onlineFrac > 0.01f) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(onlineFrac.coerceAtLeast(0.01f))
                                                    .fillMaxHeight()
                                                    .background(colors.activeAccentColor)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Listening Activity Visualization
                        if (summary.activityBuckets.isNotEmpty()) {
                            item(key = "echo_activity") {
                                EchoActivityChartSection(
                                    period = period,
                                    buckets = summary.activityBuckets,
                                    selectedIndex = selectedBucketIndex,
                                    onSelectBucket = { idx ->
                                        selectedBucketIndex = if (selectedBucketIndex == idx) -1 else idx
                                    },
                                    reducedMotion = reducedMotion,
                                    theme = theme
                                )
                            }
                        }

                        // 3. Most Listened Songs ("Always coming back to...")
                        val rankedSongs = if (rankMode == TrackRankMode.LISTENING_TIME) {
                            summary.topSongsByTime
                        } else {
                            summary.topSongsByPlays
                        }
                        if (rankedSongs.isNotEmpty()) {
                            item(key = "echo_top_songs") {
                                val displayed = if (showAllTopTracks) rankedSongs.take(20) else rankedSongs.take(5)
                                EchoTopSongsSection(
                                    songs = displayed,
                                    totalAvailable = rankedSongs.size,
                                    expanded = showAllTopTracks,
                                    rankMode = rankMode,
                                    period = period,
                                    theme = theme,
                                    onChangeRankMode = { rankMode = it },
                                    onToggleExpand = { showAllTopTracks = !showAllTopTracks },
                                    onTapSong = onTapSong,
                                    onSaveAsCollection = {
                                        val availableIds = rankedSongs.filter { it.isAvailable }.take(15).map { it.trackId }
                                        if (availableIds.isNotEmpty()) {
                                            onSaveTopTracksAsCollection("Top Tracks · ${period.label}", availableIds)
                                        }
                                    }
                                )
                            }
                        }

                        // 4. Listening Patterns (factual only)
                        if (summary.insights.isNotEmpty()) {
                            item(key = "echo_insights") {
                                EchoInsightsSection(insights = summary.insights, theme = theme)
                            }
                        }

                        // 5. Favorite Artists
                        if (summary.topArtists.isNotEmpty()) {
                            item(key = "echo_artists") {
                                EchoArtistsSection(artists = summary.topArtists, theme = theme)
                            }
                        }

                        // 6. Favorite Albums (hidden if no album metadata)
                        if (summary.topAlbums.isNotEmpty()) {
                            item(key = "echo_albums") {
                                EchoAlbumsSection(albums = summary.topAlbums, theme = theme)
                            }
                        }

                        // 7. Grouped Listening History
                        if (summary.historyGroups.isNotEmpty()) {
                            item(key = "echo_history_header") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "RECENTLY PLAYED",
                                        fontFamily = MorphFonts.SpaceGrotesk,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.5.sp,
                                        letterSpacing = 1.4.sp,
                                        color = colors.mutedTextColor
                                    )
                                    val recentAvailableIds = summary.historyGroups
                                        .flatMap { it.items }
                                        .filter { it.isAvailable }
                                        .map { it.trackId }
                                        .distinct()
                                        .take(15)
                                    if (recentAvailableIds.isNotEmpty()) {
                                        Text(
                                            text = "Save as collection",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            color = colors.activeAccentColor,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onSaveRecentAsCollection(recentAvailableIds) }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            items(items = summary.historyGroups, key = { it.dateKey }) { group ->
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = group.dateLabel,
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            color = colors.primaryTextColor
                                        )
                                        Text(
                                            text = EchoTimeCalculator.formatDurationHuman(group.totalListeningMs),
                                            fontFamily = MorphFonts.JetBrainsMono,
                                            fontSize = 11.sp,
                                            color = colors.secondaryTextColor
                                        )
                                    }
                                    group.items.forEach { entry ->
                                        EchoHistoryRow(
                                            item = entry,
                                            theme = theme,
                                            onClick = { onTapSong(entry.trackId, entry.isAvailable) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Qualified play rule + privacy note
                    item(key = "echo_privacy_footer") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                        ) {
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = colors.glassHighlightColor.copy(alpha = 0.10f)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "A play qualifies after listening for at least 30 seconds or 50% of the track, whichever comes first. Paused time, buffering, and seeking are never counted.",
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = colors.mutedTextColor,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = colors.mutedTextColor.copy(alpha = 0.75f),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Your music. Your memories. Only yours.",
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    color = colors.secondaryTextColor.copy(alpha = 0.8f)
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
private fun EchoHeroSection(
    summary: EchoSummary,
    reducedMotion: Boolean,
    theme: ThemeConfig
) {
    val colors = theme.colors
    val totalMinutes = (summary.totalListeningMs / 60_000L).toInt()
    val animatedMinutes by animateIntAsState(
        targetValue = totalMinutes,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 650, easing = FastOutSlowInEasing),
        label = "echo_minutes"
    )
    val nf = remember { NumberFormat.getIntegerInstance() }
    val hours = summary.totalListeningMs / 3_600_000f
    val hoursLabel = if (hours >= 1f) {
        String.format(Locale.getDefault(), "%.1f hours of music", hours)
    } else {
        "${EchoTimeCalculator.formatDurationHuman(summary.totalListeningMs)} of active listening"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Text(
            text = "TIME LOST IN MUSIC",
            fontFamily = MorphFonts.SpaceGrotesk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.5.sp,
            letterSpacing = 1.8.sp,
            color = colors.activeAccentColor.copy(alpha = 0.88f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = nf.format(animatedMinutes),
            fontFamily = MorphFonts.SpaceGrotesk,
            fontWeight = FontWeight.Bold,
            fontSize = 58.sp,
            lineHeight = 62.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
            color = colors.primaryTextColor
        )
        Text(
            text = if (animatedMinutes == 1) "minute listened" else "minutes listened",
            fontFamily = MorphFonts.PlusJakartaSans,
            fontWeight = FontWeight.Normal,
            fontSize = 17.sp,
            color = colors.primaryTextColor.copy(alpha = 0.82f)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = hoursLabel,
            fontFamily = MorphFonts.PlusJakartaSans,
            fontSize = 13.sp,
            color = colors.secondaryTextColor
        )

        Spacer(modifier = Modifier.height(22.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            EditorialStatPair(value = summary.qualifiedPlays.toString(), label = "plays", theme = theme)
            EditorialStatPair(value = summary.uniqueTracks.toString(), label = "tracks", theme = theme)
            EditorialStatPair(value = summary.uniqueArtists.toString(), label = "artists", theme = theme)
            EditorialStatPair(
                value = EchoTimeCalculator.formatDurationHuman(summary.averageDailyMs),
                label = "daily avg",
                theme = theme
            )
        }
    }
}

@Composable
private fun EditorialStatPair(value: String, label: String, theme: ThemeConfig) {
    val colors = theme.colors
    Column {
        Text(
            text = value,
            fontFamily = MorphFonts.SpaceGrotesk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            color = colors.primaryTextColor,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = label,
            fontFamily = MorphFonts.PlusJakartaSans,
            fontSize = 11.sp,
            color = colors.secondaryTextColor
        )
    }
}

@Composable
private fun EchoActivityChartSection(
    period: EchoPeriod,
    buckets: List<EchoActivityBucket>,
    selectedIndex: Int,
    onSelectBucket: (Int) -> Unit,
    reducedMotion: Boolean,
    theme: ThemeConfig
) {
    val colors = theme.colors
    val maxMs = remember(buckets) { buckets.maxOfOrNull { it.listeningMs }?.coerceAtLeast(1L) ?: 1L }
    val selected = buckets.getOrNull(selectedIndex)
    val summaryDescription = remember(period, buckets) {
        val total = EchoTimeCalculator.formatDurationHuman(buckets.sumOf { it.listeningMs })
        "Listening activity chart for ${period.label}, total $total across ${buckets.size} intervals."
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.glassSurfaceColor.copy(alpha = 0.34f),
        border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = summaryDescription }
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = period.subtitle.uppercase(),
                    fontFamily = MorphFonts.SpaceGrotesk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    color = colors.mutedTextColor
                )
                Text(
                    text = if (selected != null) {
                        "${selected.fullLabel} · ${EchoTimeCalculator.formatDurationHuman(selected.listeningMs)}"
                    } else {
                        "Tap bar for detail"
                    },
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    color = if (selected != null) colors.activeAccentColor else colors.mutedTextColor
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (buckets.size > 16) 3.dp else 6.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                buckets.forEachIndexed { idx, bucket ->
                    val targetRatio = if (bucket.listeningMs > 0L) {
                        (bucket.listeningMs.toFloat() / maxMs.toFloat()).coerceIn(0.08f, 1f)
                    } else {
                        0.03f
                    }
                    val animRatio by animateFloatAsState(
                        targetValue = targetRatio,
                        animationSpec = tween(if (reducedMotion) 0 else 420),
                        label = "echo_bar_$idx"
                    )
                    val isSelected = idx == selectedIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectBucket(idx) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(animRatio * 0.84f)
                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(
                                    if (bucket.listeningMs > 0L) {
                                        Brush.verticalGradient(
                                            0f to colors.activeAccentColor.copy(alpha = if (isSelected) 1f else 0.78f),
                                            1f to colors.activeAccentColor.copy(alpha = if (isSelected) 0.55f else 0.24f)
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            0f to colors.glassHighlightColor.copy(alpha = 0.08f),
                                            1f to colors.glassHighlightColor.copy(alpha = 0.04f)
                                        )
                                    }
                                )
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                buckets.forEach { bucket ->
                    Text(
                        text = bucket.label,
                        fontFamily = MorphFonts.JetBrainsMono,
                        fontSize = 8.5.sp,
                        color = colors.mutedTextColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EchoTopSongsSection(
    songs: List<EchoSongStat>,
    totalAvailable: Int,
    expanded: Boolean,
    rankMode: TrackRankMode,
    period: EchoPeriod,
    theme: ThemeConfig,
    onChangeRankMode: (TrackRankMode) -> Unit,
    onToggleExpand: () -> Unit,
    onTapSong: (trackId: String, isAvailable: Boolean) -> Unit,
    onSaveAsCollection: () -> Unit
) {
    val colors = theme.colors
    val context = LocalContext.current
    val hero = songs.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Always coming back to…",
                fontFamily = MorphFonts.PlayfairDisplay,
                fontWeight = FontWeight.Medium,
                fontSize = 22.sp,
                color = colors.primaryTextColor
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TrackRankMode.entries.forEach { mode ->
                    val sel = mode == rankMode
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (sel) colors.activeAccentColor.copy(alpha = 0.2f) else Color.Transparent,
                        border = BorderStroke(
                            0.6.dp,
                            if (sel) colors.activeAccentColor.copy(alpha = 0.55f) else colors.glassHighlightColor.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onChangeRankMode(mode) }
                    ) {
                        Text(
                            text = mode.label,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 10.5.sp,
                            color = if (sel) colors.activeAccentColor else colors.secondaryTextColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Visually prominent #1 track card
        if (hero != null) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.glassSurfaceColor.copy(alpha = 0.44f),
                border = BorderStroke(0.8.dp, colors.glassHighlightColor.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onTapSong(hero.trackId, hero.isAvailable) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.secondaryNavyColor)
                    ) {
                        if (hero.artworkPath != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(com.example.core.utilities.ArtworkHelper.toCoilModel(hero.artworkPath)).build(),
                                contentDescription = hero.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colors.activeAccentColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(28.dp).align(Alignment.Center)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "#1 · ${period.label.uppercase()}",
                            fontFamily = MorphFonts.SpaceGrotesk,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            letterSpacing = 1.1.sp,
                            color = colors.activeAccentColor
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = hero.title,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = colors.primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = hero.artist,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 12.5.sp,
                            color = colors.secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${EchoTimeCalculator.formatDurationHuman(hero.listeningMs)} · ${hero.qualifiedPlays} play${if (hero.qualifiedPlays == 1) "" else "s"}" +
                                if (!hero.isAvailable) " · Unavailable" else "",
                            fontFamily = MorphFonts.JetBrainsMono,
                            fontSize = 10.5.sp,
                            color = colors.mutedTextColor
                        )
                    }
                }
            }
        }

        // Remaining ranked tracks
        songs.drop(1).forEach { stat ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onTapSong(stat.trackId, stat.isAvailable) }
                    .padding(vertical = 7.dp, horizontal = 4.dp)
            ) {
                Text(
                    text = "${stat.rank}",
                    fontFamily = MorphFonts.JetBrainsMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = colors.mutedTextColor,
                    modifier = Modifier.width(24.dp)
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.secondaryNavyColor)
                ) {
                    if (stat.artworkPath != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(com.example.core.utilities.ArtworkHelper.toCoilModel(stat.artworkPath)).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = colors.secondaryTextColor.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp).align(Alignment.Center)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stat.title,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        color = if (stat.isAvailable) colors.primaryTextColor else colors.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stat.artist + if (!stat.isAvailable) " · Unavailable" else "",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 11.5.sp,
                        color = colors.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (rankMode == TrackRankMode.LISTENING_TIME) {
                        EchoTimeCalculator.formatDurationHuman(stat.listeningMs)
                    } else {
                        "${stat.qualifiedPlays}"
                    },
                    fontFamily = MorphFonts.JetBrainsMono,
                    fontSize = 11.sp,
                    color = colors.secondaryTextColor
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (totalAvailable > 5) {
                Text(
                    text = if (expanded) "Show less" else "Show top ${minOf(totalAvailable, 20)}",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = colors.secondaryTextColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleExpand)
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                )
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onSaveAsCollection)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("echo_save_top_as_collection")
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryAdd,
                    contentDescription = null,
                    tint = colors.activeAccentColor,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Save as collection",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = colors.activeAccentColor
                )
            }
        }
    }
}

@Composable
private fun EchoInsightsSection(insights: List<EchoInsight>, theme: ThemeConfig) {
    val colors = theme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "LISTENING PATTERNS",
            fontFamily = MorphFonts.SpaceGrotesk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.5.sp,
            letterSpacing = 1.4.sp,
            color = colors.mutedTextColor
        )
        insights.forEach { insight ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.glassSurfaceColor.copy(alpha = 0.30f),
                border = BorderStroke(0.7.dp, colors.glassHighlightColor.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = insight.tag,
                        fontFamily = MorphFonts.SpaceGrotesk,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 9.5.sp,
                        letterSpacing = 1.1.sp,
                        color = colors.activeAccentColor.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = insight.headline,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = colors.primaryTextColor
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = insight.detail,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 12.sp,
                        color = colors.secondaryTextColor
                    )
                }
            }
        }
    }
}

@Composable
private fun EchoArtistsSection(artists: List<EchoArtistStat>, theme: ThemeConfig) {
    val colors = theme.colors
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "FAVORITE ARTISTS",
            fontFamily = MorphFonts.SpaceGrotesk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.5.sp,
            letterSpacing = 1.4.sp,
            color = colors.mutedTextColor
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(items = artists, key = { it.normalizedKey }) { artist ->
                Column(modifier = Modifier.width(104.dp)) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.secondaryNavyColor.copy(alpha = 0.75f))
                    ) {
                        if (artist.artworkPath != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(com.example.core.utilities.ArtworkHelper.toCoilModel(artist.artworkPath)).build(),
                                contentDescription = artist.artistName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = colors.activeAccentColor.copy(alpha = 0.6f),
                                modifier = Modifier.size(30.dp).align(Alignment.Center)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = artist.artistName,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = colors.primaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${EchoTimeCalculator.formatDurationHuman(artist.listeningMs)} · ${artist.distinctTracks} trk",
                        fontFamily = MorphFonts.JetBrainsMono,
                        fontSize = 10.sp,
                        color = colors.secondaryTextColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun EchoAlbumsSection(albums: List<EchoAlbumStat>, theme: ThemeConfig) {
    val colors = theme.colors
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "FAVORITE ALBUMS",
            fontFamily = MorphFonts.SpaceGrotesk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.5.sp,
            letterSpacing = 1.4.sp,
            color = colors.mutedTextColor
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(items = albums, key = { "${it.albumName}::${it.artistName}" }) { album ->
                Column(modifier = Modifier.width(120.dp)) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.secondaryNavyColor.copy(alpha = 0.75f))
                    ) {
                        if (album.artworkPath != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(com.example.core.utilities.ArtworkHelper.toCoilModel(album.artworkPath)).build(),
                                contentDescription = album.albumName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colors.secondaryTextColor.copy(alpha = 0.55f),
                                modifier = Modifier.size(28.dp).align(Alignment.Center)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = album.albumName,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = colors.primaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${album.artistName} · ${EchoTimeCalculator.formatDurationHuman(album.listeningMs)}",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 10.5.sp,
                        color = colors.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EchoHistoryRow(
    item: EchoHistoryItem,
    theme: ThemeConfig,
    onClick: () -> Unit
) {
    val colors = theme.colors
    val context = LocalContext.current
    val timeText = remember(item.startedAt) {
        val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        Instant.ofEpochMilli(item.startedAt).atZone(ZoneId.systemDefault()).format(fmt)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.secondaryNavyColor)
        ) {
            if (item.artworkPath != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(com.example.core.utilities.ArtworkHelper.toCoilModel(item.artworkPath)).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colors.secondaryTextColor.copy(alpha = 0.5f),
                    modifier = Modifier.size(16.dp).align(Alignment.Center)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = if (item.isAvailable) colors.primaryTextColor else colors.secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = buildString {
                append(item.artist)
                if (!item.isAvailable) append(" · Unavailable")
                else if (!item.collectionName.isNullOrBlank()) append(" · ${item.collectionName}")
            }
            Text(
                text = sub,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 11.sp,
                color = colors.secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = EchoTimeCalculator.formatDurationHuman(item.activeListeningMs),
                fontFamily = MorphFonts.JetBrainsMono,
                fontSize = 10.5.sp,
                color = colors.primaryTextColor.copy(alpha = 0.85f)
            )
            Text(
                text = timeText,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 10.sp,
                color = colors.mutedTextColor
            )
        }
    }
}

@Composable
private fun EchoEmptyState(
    trackingEnabled: Boolean,
    period: EchoPeriod,
    theme: ThemeConfig
) {
    val colors = theme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 68.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = colors.activeAccentColor.copy(alpha = 0.55f),
            modifier = Modifier.size(38.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Your listening story starts here.",
            fontFamily = MorphFonts.PlayfairDisplay,
            fontWeight = FontWeight.Medium,
            fontSize = 23.sp,
            color = colors.primaryTextColor,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = when {
                !trackingEnabled -> "Listening tracking is currently paused in Settings."
                period == EchoPeriod.TODAY -> "Play a song and today's listening timeline will unfold here."
                else -> "Every song adds another chapter."
            },
            fontFamily = MorphFonts.PlusJakartaSans,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = colors.secondaryTextColor,
            textAlign = TextAlign.Center
        )
    }
}
