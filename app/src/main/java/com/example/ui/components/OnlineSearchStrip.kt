package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.OnlineBrowseTab
import com.example.domain.models.ThemeConfig

/**
 * Compact inline glass search bar + quiet Discover/Offline selector displayed directly above
 * the 3D MORPH card carousel on the dedicated Online screen.
 */
@Composable
fun OnlineSearchStrip(
    query: String,
    activeTab: OnlineBrowseTab,
    isSearching: Boolean,
    downloadedCount: Int,
    resultSummary: String?,
    errorMessage: String?,
    hasMore: Boolean,
    theme: ThemeConfig,
    onQueryChanged: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSelectTab: (OnlineBrowseTab) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = theme.colors
    val focusManager = LocalFocusManager.current
    val isLight = colors.deepBackgroundColor.luminance() > 0.45f
    val capsuleColor = if (isLight) {
        colors.glassSurfaceColor.copy(alpha = 0.78f)
    } else {
        colors.midnightNavyColor.copy(alpha = 0.66f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .padding(horizontal = 24.dp)
    ) {
        // Inline glass search capsule
        Surface(
            shape = RoundedCornerShape(50),
            color = capsuleColor,
            border = BorderStroke(
                0.75.dp,
                if (query.isNotBlank()) {
                    colors.activeAccentColor.copy(alpha = 0.48f)
                } else {
                    colors.glassHighlightColor.copy(alpha = if (isLight) 0.28f else 0.16f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .testTag("online_inline_search_bar")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp)
            ) {
                if (isSearching) {
                    CircularProgressIndicator(
                        color = colors.activeAccentColor,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.secondaryTextColor.copy(alpha = 0.78f),
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.weight(1f)
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (activeTab == OnlineBrowseTab.OFFLINE) {
                                "Filter offline songs…"
                            } else {
                                "Search online songs or artists…"
                            },
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 12.5.sp,
                            color = colors.mutedTextColor.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChanged,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.primaryTextColor
                        ),
                        cursorBrush = SolidColor(colors.activeAccentColor),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                onSubmitSearch(query)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("online_inline_search_input")
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClearQuery)
                            .testTag("online_inline_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = colors.secondaryTextColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Quiet sub-row: Discover | Offline (N) + live summary / retry / load more
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OnlineSubChip(
                label = "Discover",
                icon = Icons.Rounded.AutoAwesome,
                selected = activeTab == OnlineBrowseTab.DISCOVER,
                theme = theme,
                onClick = { onSelectTab(OnlineBrowseTab.DISCOVER) },
                testTag = "online_tab_discover"
            )
            OnlineSubChip(
                label = if (downloadedCount > 0) "Offline ($downloadedCount)" else "Offline",
                icon = Icons.Rounded.OfflinePin,
                selected = activeTab == OnlineBrowseTab.OFFLINE,
                theme = theme,
                onClick = { onSelectTab(OnlineBrowseTab.OFFLINE) },
                testTag = "online_tab_offline"
            )
            Spacer(modifier = Modifier.weight(1f))

            when {
                !errorMessage.isNullOrBlank() && activeTab == OnlineBrowseTab.DISCOVER -> {
                    Text(
                        text = "Retry",
                        fontFamily = MorphFonts.SpaceGrotesk,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = colors.activeAccentColor,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onRetry)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("online_retry_button")
                    )
                }
                hasMore && activeTab == OnlineBrowseTab.DISCOVER && query.isNotBlank() && !isSearching -> {
                    Text(
                        text = "More +",
                        fontFamily = MorphFonts.SpaceGrotesk,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = colors.activeAccentColor,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onLoadMore)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("online_load_more_button")
                    )
                }
                !resultSummary.isNullOrBlank() -> {
                    Text(
                        text = resultSummary,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 10.5.sp,
                        color = colors.mutedTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlineSubChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    theme: ThemeConfig,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = theme.colors
    val bg = if (selected) {
        colors.activeAccentColor.copy(alpha = 0.16f)
    } else {
        colors.glassSurfaceColor.copy(alpha = 0.34f)
    }
    val border = if (selected) {
        colors.activeAccentColor.copy(alpha = 0.45f)
    } else {
        colors.glassHighlightColor.copy(alpha = 0.14f)
    }
    val fg = if (selected) colors.activeAccentColor else colors.secondaryTextColor.copy(alpha = 0.78f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = bg,
            border = BorderStroke(0.65.dp, border)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = label,
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 11.sp,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}
