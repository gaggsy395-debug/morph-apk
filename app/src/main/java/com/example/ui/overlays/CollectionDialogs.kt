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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.design.MorphFonts
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.ui.effects.ProceduralArtwork
import java.io.File

@Composable
fun ThemedCollectionEditorDialog(
    visible: Boolean,
    theme: ThemeConfig,
    title: String,
    initialName: String = "",
    initialCoverUri: String? = null,
    allSongs: List<Song>,
    initialSelectedSongIds: List<String> = emptyList(),
    showSongPicker: Boolean = true,
    confirmLabel: String = "Create",
    pickedCoverUriOverride: String? = null,
    onPickCoverImage: () -> Unit,
    onConfirm: (name: String, coverUri: String?, selectedSongIds: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors
    var name by remember(visible, initialName) { mutableStateOf(initialName) }
    var coverUri by remember(visible, initialCoverUri) { mutableStateOf(initialCoverUri) }
    var query by remember(visible) { mutableStateOf("") }
    var errorText by remember(visible) { mutableStateOf<String?>(null) }
    val selectedIds = remember(visible, initialSelectedSongIds) {
        mutableStateListOf<String>().apply { addAll(initialSelectedSongIds) }
    }

    LaunchedEffect(pickedCoverUriOverride) {
        if (pickedCoverUriOverride != null) {
            coverUri = pickedCoverUriOverride
        }
    }

    val filteredSongs = remember(allSongs, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allSongs
        else allSongs.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
    }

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
                    onClick = onDismiss
                )
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = colors.midnightNavyColor.copy(alpha = 0.95f),
                border = BorderStroke(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        0f to colors.glassHighlightColor.copy(alpha = 0.34f),
                        1f to colors.glassHighlightColor.copy(alpha = 0.10f)
                    )
                ),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("collection_editor_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp)
                    ) {
                        Text(
                            text = title,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            color = colors.primaryTextColor,
                            modifier = Modifier.weight(1f)
                        )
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

                    // Name + optional custom artwork row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.secondaryNavyColor.copy(alpha = 0.85f))
                                .clickable(onClick = onPickCoverImage)
                                .testTag("collection_pick_cover_button")
                        ) {
                            if (!coverUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = coverUri,
                                    contentDescription = "Collection cover",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = "Add custom cover",
                                    tint = colors.secondaryTextColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.secondaryNavyColor.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    0.75.dp,
                                    if (errorText != null) Color(0xFFFF6B7A)
                                    else colors.glassHighlightColor.copy(alpha = 0.18f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                    if (name.isEmpty()) {
                                        Text(
                                            text = "Collection name",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 14.sp,
                                            color = colors.secondaryTextColor.copy(alpha = 0.7f)
                                        )
                                    }
                                    BasicTextField(
                                        value = name,
                                        onValueChange = {
                                            name = it.take(60)
                                            errorText = null
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp,
                                            color = colors.primaryTextColor
                                        ),
                                        cursorBrush = SolidColor(colors.activeAccentColor),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("collection_name_input")
                                    )
                                }
                            }
                            if (errorText != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = errorText.orEmpty(),
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontSize = 11.sp,
                                    color = Color(0xFFFF6B7A)
                                )
                            }
                        }
                    }

                    if (showSongPicker && allSongs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "ADD SONGS (OPTIONAL)",
                                fontFamily = MorphFonts.SpaceGrotesk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                letterSpacing = 1.0.sp,
                                color = colors.mutedTextColor
                            )
                            Text(
                                text = "${selectedIds.size} selected",
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.5.sp,
                                color = if (selectedIds.isNotEmpty()) colors.activeAccentColor else colors.secondaryTextColor
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.secondaryNavyColor.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colors.secondaryTextColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = "Filter your library…",
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 12.5.sp,
                                            color = colors.secondaryTextColor.copy(alpha = 0.7f)
                                        )
                                    }
                                    BasicTextField(
                                        value = query,
                                        onValueChange = { query = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 12.5.sp,
                                            color = colors.primaryTextColor
                                        ),
                                        cursorBrush = SolidColor(colors.activeAccentColor),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = colors.glassHighlightColor.copy(alpha = 0.10f)
                        )

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 260.dp)
                        ) {
                            items(items = filteredSongs, key = { it.id }) { song ->
                                val checked = song.id in selectedIds
                                val context = LocalContext.current
                                val artReq = remember(song.artworkPath) {
                                    song.artworkPath?.let { path ->
                                        com.example.core.utilities.ArtworkHelper.toCoilModel(path)?.let { model ->
                                            ImageRequest.Builder(context).data(model).build()
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clickable {
                                            if (checked) selectedIds.remove(song.id)
                                            else selectedIds.add(song.id)
                                        }
                                        .padding(horizontal = 20.dp, vertical = 7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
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
                                            fontSize = 13.sp,
                                            color = colors.primaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = song.artist,
                                            fontFamily = MorphFonts.PlusJakartaSans,
                                            fontSize = 11.sp,
                                            color = colors.secondaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (checked) colors.activeAccentColor.copy(alpha = 0.24f)
                                                else colors.secondaryNavyColor.copy(alpha = 0.6f)
                                            )
                                    ) {
                                        if (checked) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = colors.activeAccentColor,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.secondaryNavyColor.copy(alpha = 0.7f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onDismiss)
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
                            color = colors.activeAccentColor.copy(alpha = 0.24f),
                            border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    val trimmed = name.trim()
                                    if (trimmed.isEmpty()) {
                                        errorText = "Please enter a name."
                                    } else {
                                        onConfirm(trimmed, coverUri, selectedIds.toList())
                                    }
                                }
                                .testTag("collection_confirm_button")
                        ) {
                            Text(
                                text = confirmLabel,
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

@Composable
fun ConfirmGlassDialog(
    visible: Boolean,
    theme: ThemeConfig,
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val colors = theme.colors
    val actionColor = if (isDestructive) Color(0xFFFF7182) else colors.activeAccentColor

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 28.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.midnightNavyColor.copy(alpha = 0.95f),
                border = BorderStroke(0.9.dp, colors.glassHighlightColor.copy(alpha = 0.24f)),
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("confirm_glass_dialog")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(22.dp)
                ) {
                    Text(
                        text = title,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = colors.primaryTextColor
                    )
                    Text(
                        text = message,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = colors.secondaryTextColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.secondaryNavyColor.copy(alpha = 0.7f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onDismiss)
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
                                    .padding(vertical = 11.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = actionColor.copy(alpha = 0.20f),
                            border = BorderStroke(0.75.dp, actionColor.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onConfirm)
                                .testTag("confirm_dialog_primary_button")
                        ) {
                            Text(
                                text = confirmLabel,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                color = actionColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 11.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
