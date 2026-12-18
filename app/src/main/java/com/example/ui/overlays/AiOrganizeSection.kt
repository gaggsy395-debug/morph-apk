package com.example.ui.overlays

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.data.ai.AiPlaylistState
import com.example.domain.models.ThemeConfig

@Composable
fun AiOrganizeSection(
    hasLibrarySongs: Boolean,
    aiState: AiPlaylistState,
    theme: ThemeConfig,
    onSortByGenre: () -> Unit,
    onOpenMoodPlaylist: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = theme.colors
    val isRunning = aiState is AiPlaylistState.RunningGenreSort || aiState is AiPlaylistState.RunningMoodPlaylist
    val actionsEnabled = hasLibrarySongs && !isRunning

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.secondaryNavyColor.copy(alpha = 0.42f),
        border = BorderStroke(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                0f to colors.glassHighlightColor.copy(alpha = 0.22f),
                1f to colors.glassHighlightColor.copy(alpha = 0.06f)
            )
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag("ai_organize_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Text(
                text = "ORGANIZE WITH AI",
                fontFamily = MorphFonts.SpaceGrotesk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 1.1.sp,
                color = colors.mutedTextColor
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.activeAccentColor.copy(alpha = if (actionsEnabled) 0.16f else 0.07f),
                    border = BorderStroke(
                        0.7.dp,
                        colors.activeAccentColor.copy(alpha = if (actionsEnabled) 0.44f else 0.18f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .alpha(if (actionsEnabled) 1f else 0.5f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = actionsEnabled, onClick = onSortByGenre)
                        .testTag("ai_sort_by_genre_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Category,
                            contentDescription = "Sort library by genre",
                            tint = colors.activeAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sort by genre",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = colors.primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.glassSurfaceColor.copy(alpha = if (actionsEnabled) 0.62f else 0.30f),
                    border = BorderStroke(
                        0.7.dp,
                        colors.glassHighlightColor.copy(alpha = if (actionsEnabled) 0.24f else 0.10f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .alpha(if (actionsEnabled) 1f else 0.5f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = actionsEnabled, onClick = onOpenMoodPlaylist)
                        .testTag("ai_mood_playlist_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Create mood playlist",
                            tint = colors.activeAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Mood playlist",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = colors.primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (hasLibrarySongs) {
                    "Uses song titles & artists only. Audio never leaves your device."
                } else {
                    "Add a music folder first to organize with AI."
                },
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = colors.secondaryTextColor.copy(alpha = 0.78f)
            )

            AnimatedVisibility(
                visible = aiState !is AiPlaylistState.Idle,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    when (aiState) {
                        is AiPlaylistState.RunningGenreSort -> {
                            val progress = if (aiState.totalTracks > 0) {
                                (aiState.completedTracks.toFloat() / aiState.totalTracks.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val rangeStart = (aiState.completedTracks + 1).coerceAtMost(aiState.totalTracks.coerceAtLeast(1))
                            val rangeEnd = (aiState.completedTracks + 50).coerceAtMost(aiState.totalTracks)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.midnightNavyColor.copy(alpha = 0.56f))
                                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                    .testTag("ai_genre_progress_banner")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Grouping tracks $rangeStart–$rangeEnd of ${aiState.totalTracks}…",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = colors.primaryTextColor
                                        )
                                        Text(
                                            text = "Batch ${aiState.currentBatch}/${aiState.totalBatches}",
                                            fontFamily = MorphFonts.JetBrainsMono,
                                            fontSize = 10.5.sp,
                                            color = colors.secondaryTextColor
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.Transparent,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable(onClick = onCancel)
                                            .testTag("ai_cancel_button")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            color = colors.secondaryTextColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = colors.activeAccentColor,
                                    trackColor = colors.glassHighlightColor.copy(alpha = 0.14f),
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 6.dp)
                                        .height(3.dp)
                                )
                            }
                        }

                        is AiPlaylistState.RunningMoodPlaylist -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.midnightNavyColor.copy(alpha = 0.56f))
                                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                    .testTag("ai_mood_progress_banner")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Curating \"${aiState.moodPrompt}\"…",
                                        fontFamily = MorphFonts.PlusJakartaSans,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = colors.primaryTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.Transparent,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable(onClick = onCancel)
                                            .testTag("ai_cancel_button")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            color = colors.secondaryTextColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    color = colors.activeAccentColor,
                                    trackColor = colors.glassHighlightColor.copy(alpha = 0.14f),
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 6.dp)
                                        .height(3.dp)
                                )
                            }
                        }

                        is AiPlaylistState.Success -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.activeAccentColor.copy(alpha = 0.12f))
                                    .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                                    .testTag("ai_success_banner")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircleOutline,
                                    contentDescription = null,
                                    tint = colors.activeAccentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = aiState.message,
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontSize = 11.5.sp,
                                    color = colors.primaryTextColor,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissStatus,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss message",
                                        tint = colors.secondaryTextColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        is AiPlaylistState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFFF6B7A).copy(alpha = 0.12f))
                                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)
                                    .testTag("ai_error_banner")
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = Color(0xFFFF7A8A),
                                        modifier = Modifier
                                            .padding(top = 1.dp)
                                            .size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = aiState.message,
                                        fontFamily = MorphFonts.PlusJakartaSans,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        color = colors.primaryTextColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.Transparent,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable(onClick = onDismissStatus)
                                    ) {
                                        Text(
                                            text = "Dismiss",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 11.5.sp,
                                            color = colors.secondaryTextColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFFFF7A8A).copy(alpha = 0.18f),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable(onClick = onRetry)
                                            .testTag("ai_retry_button")
                                    ) {
                                        Text(
                                            text = "Try again",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            color = Color(0xFFFF9AA6),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        AiPlaylistState.Idle -> Unit
                    }
                }
            }
        }
    }
}
