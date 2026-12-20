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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.data.lyrics.LrcParser
import com.example.domain.models.LyricsData
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig

@Composable
fun LyricsOverlay(
    visible: Boolean,
    song: Song?,
    positionMs: Long,
    loading: Boolean,
    lyrics: LyricsData?,
    theme: ThemeConfig,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors
    val reducedMotion = theme.behavior.reducedMotion
    val fontFamily = MorphFonts.resolve(theme.typography.fontFamily)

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
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(tween(if (reducedMotion) 100 else 260)) { it / 2 } + fadeIn(),
                exit = slideOutVertically(tween(if (reducedMotion) 90 else 200)) { it / 2 } + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                    color = colors.midnightNavyColor.copy(alpha = 0.92f),
                    border = BorderStroke(
                        0.9.dp,
                        Brush.verticalGradient(
                            0f to colors.glassHighlightColor.copy(alpha = 0.34f),
                            1f to colors.glassHighlightColor.copy(alpha = 0.08f)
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
                        .testTag("lyrics_overlay")
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LYRICS",
                                    fontFamily = MorphFonts.SpaceGrotesk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.2.sp,
                                    color = colors.activeAccentColor
                                )
                                Text(
                                    text = song?.title ?: "No track",
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 18.sp,
                                    color = colors.primaryTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (song != null) {
                                    Text(
                                        text = song.artist,
                                        fontFamily = MorphFonts.PlusJakartaSans,
                                        fontSize = 12.sp,
                                        color = colors.secondaryTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Close, "Close lyrics", tint = colors.secondaryTextColor)
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = colors.glassHighlightColor.copy(alpha = 0.10f)
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when {
                                loading -> {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(
                                            color = colors.activeAccentColor,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "Finding lyrics…",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 13.sp,
                                            color = colors.secondaryTextColor
                                        )
                                    }
                                }
                                lyrics == null || !lyrics.hasLyrics -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = colors.mutedTextColor.copy(alpha = 0.6f),
                                            modifier = Modifier.size(30.dp)
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "No lyrics available for this track yet.",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 14.sp,
                                            color = colors.secondaryTextColor,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Lyrics are fetched only from authorized sources.",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 11.5.sp,
                                            color = colors.mutedTextColor,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                                lyrics.isInstrumental -> {
                                    Text(
                                        text = "Instrumental",
                                        fontFamily = fontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 20.sp,
                                        color = colors.secondaryTextColor
                                    )
                                }
                                lyrics.isSynced -> {
                                    val lines = lyrics.syncedLines
                                    val activeIndex = LrcParser.findActiveLineIndex(lines, positionMs)
                                    val listState = rememberLazyListState()

                                    LaunchedEffect(activeIndex) {
                                        if (activeIndex >= 0) {
                                            if (reducedMotion) {
                                                listState.scrollToItem((activeIndex - 2).coerceAtLeast(0))
                                            } else {
                                                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                                            }
                                        }
                                    }

                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
                                        verticalArrangement = Arrangement.spacedBy(18.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        itemsIndexed(lines, key = { idx, line -> "${line.timestampMs}_$idx" }) { index, line ->
                                            val isActive = index == activeIndex
                                            val isPast = index < activeIndex
                                            Text(
                                                text = line.text,
                                                fontFamily = fontFamily,
                                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                                fontSize = if (isActive) 21.sp else 16.5.sp,
                                                lineHeight = if (isActive) 28.sp else 23.sp,
                                                color = when {
                                                    isActive -> colors.primaryTextColor
                                                    isPast -> colors.secondaryTextColor.copy(alpha = 0.56f)
                                                    else -> colors.secondaryTextColor.copy(alpha = 0.72f)
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onSeekTo(line.timestampMs) }
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 24.dp, vertical = 24.dp)
                                    ) {
                                        Text(
                                            text = lyrics.plainLyrics.orEmpty(),
                                            fontFamily = fontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 16.5.sp,
                                            lineHeight = 27.sp,
                                            color = colors.primaryTextColor.copy(alpha = 0.88f)
                                        )
                                    }
                                }
                            }
                        }

                        if (lyrics != null && lyrics.hasLyrics) {
                            Text(
                                text = "Source: ${lyrics.sourceLabel}${if (lyrics.isSynced) " · Tap a line to seek" else ""}",
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 10.5.sp,
                                color = colors.mutedTextColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
