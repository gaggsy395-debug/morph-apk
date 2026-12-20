package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import com.example.domain.models.PlaybackState
import com.example.domain.models.ProgressIndicatorStyle
import com.example.domain.models.ThemeConfig
import com.example.ui.effects.ProceduralArtwork
import com.example.ui.effects.floatingGlassShadow

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingPlaybackBar(
    playbackState: PlaybackState,
    theme: ThemeConfig,
    isFavorite: Boolean = false,
    playbackSourceLabel: String? = null,
    onBarTapped: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    onToggleFavorite: () -> Unit = {},
    onToggleFavoritesFilter: () -> Unit = {},
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val bar = theme.playbackBar
    val colors = theme.colors
    val song = playbackState.currentSong
    val shape = RoundedCornerShape(bar.cornerRadiusDp.dp)
    val fontFamily = MorphFonts.resolve(theme.typography.fontFamily)

    var previewSeekMs by remember { mutableStateOf<Long?>(null) }
    val activePositionMs = previewSeekMs ?: playbackState.positionMs
    val durationMs = playbackState.durationMs.coerceAtLeast(song?.durationMs ?: 0L)
    val progress = if (durationMs > 0L) {
        (activePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val context = LocalContext.current
    val artRequest = remember(song?.artworkPath, song?.providerId) {
        val model = song?.let { ArtworkHelper.toCoilModel(it) }
        model?.let {
            ImageRequest.Builder(context).data(it).crossfade(true).build()
        }
    }

    val isBottomProgress = bar.progressStyle == ProgressIndicatorStyle.BOTTOM_LINE
    val isLightTheme = colors.deepBackgroundColor.luminance() > 0.45f

    val barShadowIntensity = if (theme.carousel.shadowIntensity <= 0.01f) {
        0f
    } else {
        (0.24f + theme.carousel.shadowIntensity * 0.36f).coerceIn(0f, 0.72f)
    }

    val glassAlpha = bar.glassTransparency.coerceIn(0.2f, 0.95f)
    val capsuleBaseColor = if (isLightTheme) {
        colors.glassSurfaceColor.copy(alpha = (0.72f + glassAlpha * 0.22f).coerceIn(0.65f, 0.95f))
    } else {
        lerpColor(colors.deepBackgroundColor, colors.glassSurfaceColor, 0.56f)
            .copy(alpha = (0.76f + glassAlpha * 0.16f).coerceIn(0.72f, 0.94f))
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth(bar.widthFraction)
            .height(bar.heightDp.dp)
            .floatingGlassShadow(
                cornerRadius = bar.cornerRadiusDp.dp,
                shadowIntensity = barShadowIntensity,
                elevationScale = 0.72f,
                backgroundColor = colors.deepBackgroundColor
            )
            .testTag("floating_playback_bar")
    ) {
        val activeBorderColor = if (playbackState.favoritesOnlyMode) {
            colors.activeAccentColor
        } else {
            colors.glassHighlightColor
        }
        val topBorderAlpha = if (playbackState.favoritesOnlyMode) {
            0.58f
        } else {
            (bar.borderIntensity * 1.45f).coerceAtMost(0.75f)
        }
        val bottomBorderAlpha = if (playbackState.favoritesOnlyMode) {
            0.24f
        } else {
            bar.borderIntensity * 0.24f
        }
        Surface(
            shape = shape,
            color = capsuleBaseColor,
            border = if (bar.borderIntensity > 0.01f || playbackState.favoritesOnlyMode) {
                BorderStroke(
                    width = if (playbackState.favoritesOnlyMode) 0.95.dp else 0.8.dp,
                    brush = Brush.verticalGradient(
                        0f to activeBorderColor.copy(alpha = topBorderAlpha),
                        1f to activeBorderColor.copy(alpha = bottomBorderAlpha)
                    )
                )
            } else null,
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onBarTapped,
                    onLongClick = {
                        HapticHelper.perform(
                            view = view,
                            enabled = theme.playbackControls.hapticEnabled,
                            intensity = theme.playbackControls.hapticIntensity,
                            event = HapticHelper.HapticEvent.SECONDARY_ACTION
                        )
                        if (onLongPress != null) {
                            onLongPress()
                        } else {
                            onToggleFavoritesFilter()
                        }
                    }
                )
                .drawWithContent {
                    if (!isLightTheme) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to colors.glassHighlightColor.copy(alpha = 0.055f),
                                0.45f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.14f)
                            )
                        )
                    }
                    drawContent()
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 11.dp)
            ) {
                if (bar.showArtworkThumbnail) {
                    val thumbSize = (bar.heightDp - 16f).coerceIn(30f, 46f).dp
                    val thumbShape = RoundedCornerShape((bar.cornerRadiusDp * 0.45f).coerceIn(8f, 18f).dp)
                    Box(
                        modifier = Modifier
                            .size(thumbSize)
                            .clip(thumbShape)
                            .background(colors.secondaryNavyColor)
                            .border(
                                width = 0.5.dp,
                                color = colors.glassHighlightColor.copy(alpha = if (isLightTheme) 0.22f else 0.14f),
                                shape = thumbShape
                            )
                    ) {
                        if (song != null && artRequest != null) {
                            AsyncImage(
                                model = artRequest,
                                contentDescription = "${song.title} thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (song != null) {
                            ProceduralArtwork(
                                song = song,
                                style = theme.carousel.fallbackArtworkStyle,
                                theme = theme,
                                compact = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }

                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = song?.title ?: "No track selected",
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        color = colors.primaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (bar.showArtist && song != null) {
                        val artistLine = if (!playbackSourceLabel.isNullOrBlank()) {
                            "${song.artist} · $playbackSourceLabel"
                        } else {
                            song.artist
                        }
                        Text(
                            text = artistLine,
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 11.sp,
                            color = colors.secondaryTextColor.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (song != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    HapticHelper.perform(
                                        view = view,
                                        enabled = theme.playbackControls.hapticEnabled,
                                        intensity = theme.playbackControls.hapticIntensity,
                                        event = HapticHelper.HapticEvent.SECONDARY_ACTION
                                    )
                                    onToggleFavorite()
                                }
                            )
                            .testTag("playback_bar_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(
                                if (isFavorite) R.string.favorite_remove_cd else R.string.favorite_add_cd
                            ),
                            tint = if (isFavorite) {
                                colors.activeAccentColor
                            } else {
                                colors.secondaryTextColor.copy(alpha = 0.54f)
                            },
                            modifier = Modifier.size(15.5.dp)
                        )
                    }
                }

                if (bar.showVisualizer && song != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    AudioVisualizer(
                        theme = theme,
                        isPlaying = playbackState.isPlaying
                    )
                }

                if (bar.showDuration) {
                    Spacer(modifier = Modifier.width(7.dp))
                    val timeLabel = if (previewSeekMs != null) {
                        TimeFormatter.formatDuration(activePositionMs)
                    } else if (durationMs > 0L) {
                        "${TimeFormatter.formatDuration(activePositionMs)} / ${TimeFormatter.formatDuration(durationMs)}"
                    } else {
                        TimeFormatter.formatDuration(activePositionMs)
                    }
                    Text(
                        text = timeLabel,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        fontFamily = MorphFonts.JetBrainsMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        color = if (previewSeekMs != null) {
                            colors.activeAccentColor
                        } else {
                            colors.secondaryTextColor.copy(alpha = 0.88f)
                        },
                        maxLines = 1
                    )
                }
            }
        }

        // Integrated edge progress bar (top by default, or bottom)
        IntegratedSeekBar(
            progress = progress,
            durationMs = durationMs,
            theme = theme,
            isBottom = isBottomProgress,
            onSeekPreview = { previewSeekMs = it },
            onSeekCommit = onSeekTo,
            modifier = Modifier.align(if (isBottomProgress) Alignment.BottomCenter else Alignment.TopCenter)
        )
    }
}
