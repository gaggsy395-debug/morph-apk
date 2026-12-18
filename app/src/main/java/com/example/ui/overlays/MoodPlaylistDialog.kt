package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.ThemeConfig

private val MOOD_SUGGESTIONS = listOf(
    "Late-night drive",
    "Rainy focus",
    "Morning energy",
    "Soft acoustic",
    "Midnight chill"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodPlaylistDialog(
    visible: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    theme: ThemeConfig,
    onCreate: (moodPrompt: String) -> Unit,
    onCancelLoading: () -> Unit,
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler {
            if (isLoading) onCancelLoading() else onDismiss()
        }
    }

    val colors = theme.colors
    var moodText by remember(visible) { mutableStateOf("") }
    var localError by remember(visible) { mutableStateOf<String?>(null) }
    val displayError = errorMessage ?: localError
    val canSubmit = moodText.trim().isNotEmpty() && !isLoading

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.64f))
                .imePadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isLoading) onDismiss() }
                )
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = colors.midnightNavyColor.copy(alpha = 0.96f),
                border = BorderStroke(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        0f to colors.glassHighlightColor.copy(alpha = 0.34f),
                        1f to colors.glassHighlightColor.copy(alpha = 0.10f)
                    )
                ),
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("mood_playlist_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.activeAccentColor,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(19.dp)
                        )
                        Text(
                            text = "Mood playlist",
                            fontFamily = MorphFonts.SpaceGrotesk,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = colors.primaryTextColor,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { if (isLoading) onCancelLoading() else onDismiss() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mood_dialog_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close mood playlist dialog",
                                tint = colors.secondaryTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.secondaryNavyColor.copy(alpha = 0.56f),
                        border = BorderStroke(
                            0.75.dp,
                            if (displayError != null) Color(0xFFFF6B7A)
                            else colors.glassHighlightColor.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            if (moodText.isEmpty()) {
                                Text(
                                    text = "Describe a mood or moment…",
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontSize = 14.sp,
                                    color = colors.secondaryTextColor.copy(alpha = 0.68f)
                                )
                            }
                            BasicTextField(
                                value = moodText,
                                onValueChange = {
                                    if (!isLoading) {
                                        moodText = it.take(120)
                                        localError = null
                                    }
                                },
                                enabled = !isLoading,
                                maxLines = 3,
                                textStyle = TextStyle(
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = colors.primaryTextColor
                                ),
                                cursorBrush = SolidColor(colors.activeAccentColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mood_prompt_input")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "QUICK IDEAS",
                        fontFamily = MorphFonts.SpaceGrotesk,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 9.5.sp,
                        letterSpacing = 1.0.sp,
                        color = colors.mutedTextColor
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MOOD_SUGGESTIONS.forEach { chipLabel ->
                            val isSelected = moodText.equals(chipLabel, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isSelected) {
                                    colors.activeAccentColor.copy(alpha = 0.22f)
                                } else {
                                    colors.secondaryNavyColor.copy(alpha = 0.50f)
                                },
                                border = BorderStroke(
                                    0.65.dp,
                                    if (isSelected) {
                                        colors.activeAccentColor.copy(alpha = 0.62f)
                                    } else {
                                        colors.glassHighlightColor.copy(alpha = 0.16f)
                                    }
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable(enabled = !isLoading) {
                                        moodText = chipLabel
                                        localError = null
                                    }
                                    .testTag("mood_chip_${chipLabel.lowercase().replace(" ", "_")}")
                            ) {
                                Text(
                                    text = chipLabel,
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                    color = if (isSelected) colors.activeAccentColor else colors.primaryTextColor.copy(alpha = 0.9f),
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Uses song titles & artists only. Audio never leaves your device.",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = colors.secondaryTextColor.copy(alpha = 0.78f)
                    )

                    if (isLoading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            color = colors.activeAccentColor,
                            trackColor = colors.glassHighlightColor.copy(alpha = 0.14f),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Matching songs from your library…",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 11.5.sp,
                            color = colors.secondaryTextColor
                        )
                    } else if (displayError != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = displayError,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = Color(0xFFFF7A8A),
                            modifier = Modifier.testTag("mood_dialog_error")
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.secondaryNavyColor.copy(alpha = 0.7f),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable { if (isLoading) onCancelLoading() else onDismiss() }
                        ) {
                            Text(
                                text = "Cancel",
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                color = colors.secondaryTextColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.activeAccentColor.copy(alpha = if (canSubmit) 0.24f else 0.10f),
                            border = BorderStroke(
                                0.75.dp,
                                colors.activeAccentColor.copy(alpha = if (canSubmit) 0.72f else 0.24f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .alpha(if (canSubmit) 1f else 0.55f)
                                .clip(RoundedCornerShape(50))
                                .clickable(enabled = !isLoading) {
                                    val trimmed = moodText.trim()
                                    if (trimmed.isEmpty()) {
                                        localError = "Describe a mood or pick a quick idea."
                                    } else {
                                        onCreate(trimmed)
                                    }
                                }
                                .testTag("mood_create_playlist_button")
                        ) {
                            Text(
                                text = "Create playlist",
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                color = colors.activeAccentColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
