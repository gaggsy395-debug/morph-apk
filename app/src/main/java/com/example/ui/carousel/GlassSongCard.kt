package com.example.ui.carousel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.design.MorphFonts
import com.example.core.utilities.HapticHelper
import com.example.domain.models.DownloadStatus
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.domain.models.TrackDownloadState
import com.example.ui.effects.ProceduralArtwork
import com.example.ui.effects.floatingGlassShadow
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassSongCard(
    song: Song,
    theme: ThemeConfig,
    cardWidth: Dp,
    cardHeight: Dp,
    brightness: Float,
    focusFactor: Float = 1f,
    isPlayingSong: Boolean,
    isFocused: Boolean,
    isFavorite: Boolean = false,
    downloadState: TrackDownloadState? = null,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onDownloadClick: (() -> Unit)? = null,
    onCancelDownloadClick: (() -> Unit)? = null,
    onRemoveDownloadClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val carousel = theme.carousel
    val colors = theme.colors
    val typo = theme.typography
    val shape = RoundedCornerShape(carousel.cardCornerRadiusDp.dp)
    val artShape = RoundedCornerShape(carousel.artworkCornerRadiusDp.dp)
    val fontFamily = MorphFonts.resolve(typo.fontFamily)

    val horizontalAlign = when (typo.textAlignment.textAlign) {
        TextAlign.Start -> Alignment.Start
        TextAlign.End -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val textBoxAlignment = when (typo.textAlignment.textAlign) {
        TextAlign.Start -> Alignment.TopStart
        TextAlign.End -> Alignment.TopEnd
        else -> Alignment.TopCenter
    }
    val rowArrangement = when (typo.textAlignment.textAlign) {
        TextAlign.Start -> Arrangement.Start
        TextAlign.End -> Arrangement.End
        else -> Arrangement.Center
    }

    val view = LocalView.current
    val context = LocalContext.current
    val artworkRequest = remember(song.artworkPath, song.providerId) {
        com.example.core.utilities.ArtworkHelper.toCoilModel(song)?.let { model ->
            ImageRequest.Builder(context)
                .data(model)
                .crossfade(true)
                .build()
        }
    }

    var prevFavorite by remember(song.id) { mutableStateOf(isFavorite) }
    val bloomAlpha = remember(song.id) { Animatable(0f) }
    val bloomScale = remember(song.id) { Animatable(0.6f) }

    LaunchedEffect(isFavorite) {
        if (isFavorite && !prevFavorite) {
            bloomAlpha.snapTo(1f)
            bloomScale.snapTo(0.65f)
            bloomScale.animateTo(
                targetValue = 1.08f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
            )
            delay(180L)
            bloomAlpha.animateTo(0f, animationSpec = tween(260))
        }
        prevFavorite = isFavorite
    }

    val isLightTheme = colors.deepBackgroundColor.luminance() > 0.45f
    val glassAlpha = carousel.glassTransparency.coerceIn(0.15f, 0.95f)
    val clampedFocus = focusFactor.coerceIn(0f, 1f)

    // Layer 1 (Smoked-glass occlusion foundation): high opacity on focused & near cards eliminates neighbor bleed-through
    val foundationBaseColor = if (isLightTheme) {
        colors.glassSurfaceColor
    } else {
        lerpColor(colors.deepBackgroundColor, colors.glassSurfaceColor, 0.42f)
    }
    val focusedOcclusion = (0.89f + glassAlpha * 0.08f).coerceIn(0.89f, 0.97f)
    val sideOcclusion = (0.82f + glassAlpha * 0.11f).coerceIn(0.82f, 0.94f)
    val foundationAlpha = sideOcclusion + (focusedOcclusion - sideOcclusion) * clampedFocus

    // Layer 2 (Tinted glass gradient): luminous top tint transitioning into deeper bottom smoked glass
    val glassTintTop = colors.glassSurfaceColor.copy(alpha = (0.58f + glassAlpha * 0.28f).coerceIn(0.45f, 0.88f))
    val glassTintBottom = if (isLightTheme) {
        colors.secondaryNavyColor.copy(alpha = (0.55f + glassAlpha * 0.30f).coerceIn(0.45f, 0.88f))
    } else {
        lerpColor(colors.midnightNavyColor, colors.glassSurfaceColor, 0.32f)
            .copy(alpha = (0.68f + glassAlpha * 0.24f).coerceIn(0.55f, 0.94f))
    }

    val dimOverlayAlpha = (1f - brightness).coerceIn(0f, 0.72f)
    val borderAlpha = carousel.borderOpacity.coerceIn(0f, 0.8f)
    val effectiveBorderAlpha = borderAlpha * (0.62f + 0.38f * clampedFocus)
    val topEdgeColor = if (isPlayingSong && clampedFocus > 0.5f) {
        lerpColor(colors.glassHighlightColor, colors.activeAccentColor, 0.28f)
    } else {
        colors.glassHighlightColor
    }

    val effectiveShadow = carousel.shadowIntensity.coerceIn(0f, 1f) *
        (0.56f + 0.44f * clampedFocus) *
        brightness.coerceIn(0.48f, 1f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .floatingGlassShadow(
                cornerRadius = carousel.cardCornerRadiusDp.dp,
                shadowIntensity = effectiveShadow,
                surfaceWidth = cardWidth,
                surfaceHeight = cardHeight,
                elevationScale = 0.72f + 0.28f * clampedFocus,
                backgroundColor = colors.deepBackgroundColor
            )
    ) {
        Surface(
            shape = shape,
            color = foundationBaseColor.copy(alpha = foundationAlpha),
            border = if (effectiveBorderAlpha > 0.01f) {
                BorderStroke(
                    width = if (isFocused) 0.9.dp else 0.7.dp,
                    brush = Brush.linearGradient(
                        0.0f to topEdgeColor.copy(alpha = (effectiveBorderAlpha * 1.75f).coerceAtMost(0.88f)),
                        0.30f to colors.glassHighlightColor.copy(alpha = effectiveBorderAlpha * 0.95f),
                        0.70f to colors.glassHighlightColor.copy(alpha = effectiveBorderAlpha * 0.32f),
                        1.0f to colors.glassHighlightColor.copy(alpha = effectiveBorderAlpha * 0.16f)
                    )
                )
            } else null,
            modifier = Modifier
                .width(cardWidth)
                .height(cardHeight)
                .testTag(if (isFocused) "carousel_focused_card" else "carousel_card_${song.id}")
                .clip(shape)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                    onLongClick = {
                        HapticHelper.perform(
                            view = view,
                            enabled = theme.playbackControls.hapticEnabled,
                            intensity = theme.playbackControls.hapticIntensity,
                            event = HapticHelper.HapticEvent.SECONDARY_ACTION
                        )
                        if (onLongPress != null) {
                            onLongPress()
                        } else if (isFocused) {
                            onToggleFavorite()
                        }
                    }
                )
                .drawWithContent {
                    // Tinted glass body & subtle internal top illumination before foreground content
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to glassTintTop,
                            0.55f to colors.glassSurfaceColor.copy(alpha = 0.36f),
                            1f to glassTintBottom
                        )
                    )
                    if (!isLightTheme) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to colors.glassHighlightColor.copy(alpha = 0.065f * (0.4f + 0.6f * clampedFocus)),
                                0.35f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.12f)
                            )
                        )
                    }

                    drawContent()

                    // Layer 3: Controlled diagonal glass reflection (never washes out artwork or typography)
                    if (carousel.reflectionIntensity > 0.01f) {
                        val refAlpha = carousel.reflectionIntensity * (0.055f + 0.045f * clampedFocus)
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    colors.glassHighlightColor.copy(alpha = refAlpha),
                                    Color.Transparent,
                                    colors.glassHighlightColor.copy(alpha = refAlpha * 0.18f)
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(size.width * 0.78f, size.height * 0.48f)
                            )
                        )
                    }

                    // Layer 4: Spatial brightness falloff for receding side cards
                    if (dimOverlayAlpha > 0.01f) {
                        drawRect(color = colors.deepBackgroundColor.copy(alpha = dimOverlayAlpha * 0.84f))
                    }
                }
        ) {
            Column(
                horizontalAlignment = horizontalAlign,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = (cardWidth * 0.068f).coerceIn(11.dp, 16.dp),
                        vertical = (cardHeight * 0.044f).coerceIn(11.dp, 16.dp)
                    )
            ) {
                // Square album artwork with delicate hairline rim so dark covers stay distinct from smoked glass
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(artShape)
                        .background(colors.secondaryNavyColor.copy(alpha = 0.72f))
                        .border(
                            width = 0.6.dp,
                            color = colors.glassHighlightColor.copy(alpha = if (isLightTheme) 0.25f else 0.14f),
                            shape = artShape
                        )
                ) {
                    if (artworkRequest != null) {
                        AsyncImage(
                            model = artworkRequest,
                            contentDescription = "${song.title} album artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        ProceduralArtwork(
                            song = song,
                            style = carousel.fallbackArtworkStyle,
                            theme = theme,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Quiet source/offline badge on remote cards so online vs downloaded is immediately clear
                    if (song.isRemote || downloadState?.isDownloaded == true) {
                        val isSavedOffline = downloadState?.isDownloaded == true
                        val badgeLabel = if (isSavedOffline) "Offline" else song.sourceBadgeLabel
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.midnightNavyColor.copy(alpha = 0.72f),
                            border = BorderStroke(
                                0.55.dp,
                                if (isSavedOffline) {
                                    colors.activeAccentColor.copy(alpha = 0.55f)
                                } else {
                                    colors.glassHighlightColor.copy(alpha = 0.24f)
                                }
                            ),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                if (isSavedOffline) {
                                    Icon(
                                        imageVector = Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = colors.activeAccentColor,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                                Text(
                                    text = badgeLabel,
                                    fontFamily = MorphFonts.SpaceGrotesk,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 8.5.sp,
                                    letterSpacing = 0.5.sp,
                                    color = if (isSavedOffline) colors.activeAccentColor else colors.primaryTextColor.copy(alpha = 0.9f),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Brief tactile heart bloom when favorited via card gesture
                    if (bloomAlpha.value > 0.01f) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(54.dp)
                                    .graphicsLayer {
                                        alpha = bloomAlpha.value
                                        scaleX = bloomScale.value
                                        scaleY = bloomScale.value
                                    }
                                    .clip(CircleShape)
                                    .background(colors.midnightNavyColor.copy(alpha = 0.68f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = colors.activeAccentColor,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height((cardHeight * 0.036f).coerceIn(8.dp, 13.dp)))

                // Song title & artist inside weight(1f) container so long titles/artists never collide with footer
                Box(
                    contentAlignment = textBoxAlignment,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (carousel.showCardText) {
                        Column(
                            horizontalAlignment = horizontalAlign,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                        ) {
                            Text(
                                text = song.title,
                                fontFamily = fontFamily,
                                fontWeight = typo.fontWeight.weight,
                                fontSize = typo.titleSizeSp.sp,
                                lineHeight = (typo.titleSizeSp + 3.5f).sp,
                                letterSpacing = typo.letterSpacingSp.sp,
                                textAlign = typo.textAlignment.textAlign,
                                color = if (isPlayingSong && isFocused) {
                                    colors.primaryTextColor
                                } else {
                                    colors.primaryTextColor.copy(alpha = 0.94f)
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = song.artist,
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = typo.artistSizeSp.sp,
                                lineHeight = (typo.artistSizeSp + 2.8f).sp,
                                letterSpacing = (typo.letterSpacingSp * 0.45f).sp,
                                textAlign = typo.textAlignment.textAlign,
                                color = colors.secondaryTextColor.copy(alpha = 0.86f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Subtle MORPH signature footer mark + quiet favorite heart indicator
                if (carousel.showCardBranding || isFocused || isFavorite) {
                    val footerColor = if (isPlayingSong && isFocused) {
                        colors.activeAccentColor.copy(alpha = 0.88f)
                    } else {
                        colors.secondaryTextColor.copy(alpha = 0.64f)
                    }
                    val heartScale by animateFloatAsState(
                        targetValue = if (isFavorite) 1.08f else 0.95f,
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                        label = "card_heart_scale"
                    )
                    Row(
                        horizontalArrangement = if (carousel.showCardBranding) {
                            Arrangement.SpaceBetween
                        } else {
                            Arrangement.End
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (carousel.showCardBranding) {
                            Row(
                                horizontalArrangement = rowArrangement,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MorphMiniGlyph(color = footerColor, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "MORPH",
                                    fontFamily = MorphFonts.SpaceGrotesk,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 1.1.sp,
                                    color = footerColor,
                                    maxLines = 1
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Offline download button for remote online cards
                            if (song.isRemote && isFocused && (onDownloadClick != null || onRemoveDownloadClick != null)) {
                                val isActive = downloadState?.isActive == true
                                val isDone = downloadState?.isDownloaded == true
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            enabled = isFocused,
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                HapticHelper.perform(
                                                    view = view,
                                                    enabled = theme.playbackControls.hapticEnabled,
                                                    intensity = theme.playbackControls.hapticIntensity,
                                                    event = HapticHelper.HapticEvent.SECONDARY_ACTION
                                                )
                                                when {
                                                    isActive -> onCancelDownloadClick?.invoke()
                                                    isDone -> onRemoveDownloadClick?.invoke()
                                                    else -> onDownloadClick?.invoke()
                                                }
                                            }
                                        )
                                        .testTag("focused_card_download_button")
                                ) {
                                    when {
                                        isActive -> {
                                            val prog = downloadState?.progress ?: 0f
                                            if (prog > 0.03f) {
                                                CircularProgressIndicator(
                                                    progress = { prog.coerceIn(0f, 1f) },
                                                    color = colors.activeAccentColor,
                                                    trackColor = colors.glassHighlightColor.copy(alpha = 0.18f),
                                                    strokeWidth = 1.8.dp,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            } else {
                                                CircularProgressIndicator(
                                                    color = colors.activeAccentColor,
                                                    strokeWidth = 1.8.dp,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        isDone -> {
                                            Icon(
                                                imageVector = Icons.Rounded.OfflinePin,
                                                contentDescription = "Saved offline. Tap to remove.",
                                                tint = colors.activeAccentColor,
                                                modifier = Modifier.size(14.5.dp)
                                            )
                                        }
                                        else -> {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Download for offline playback",
                                                tint = if (downloadState?.status == DownloadStatus.FAILED) {
                                                    colors.activeAccentColor.copy(alpha = 0.85f)
                                                } else {
                                                    colors.secondaryTextColor.copy(alpha = 0.62f)
                                                },
                                                modifier = Modifier.size(14.5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (isFocused || isFavorite) {
                                val favCd = stringResource(
                                    if (isFavorite) R.string.favorite_remove_cd else R.string.favorite_add_cd
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            enabled = isFocused,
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
                                        .testTag(if (isFocused) "focused_card_favorite_button" else "card_favorite_${song.id}")
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = favCd,
                                        tint = if (isFavorite) {
                                            colors.activeAccentColor
                                        } else {
                                            colors.secondaryTextColor.copy(alpha = 0.50f)
                                        },
                                        modifier = Modifier
                                            .size(14.5.dp)
                                            .graphicsLayer {
                                                scaleX = heartScale
                                                scaleY = heartScale
                                            }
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

@Composable
fun MorphMiniGlyph(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawCircle(color = color.copy(alpha = 0.22f), radius = w * 0.48f)
        val bars = listOf(0.26f to 0.34f, 0.42f to 0.62f, 0.58f to 0.78f, 0.74f to 0.46f)
        bars.forEach { (xFrac, hFrac) ->
            val x = w * xFrac
            val halfH = (h * hFrac) * 0.38f
            drawLine(
                color = color,
                start = Offset(x, h * 0.5f - halfH),
                end = Offset(x, h * 0.5f + halfH),
                strokeWidth = (w * 0.11f).coerceAtLeast(1.4f),
                cap = StrokeCap.Round
            )
        }
    }
}
