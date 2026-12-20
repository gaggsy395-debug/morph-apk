package com.example.ui.carousel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.imageLoader
import coil.request.ImageRequest
import com.example.R
import com.example.core.design.MorphFonts
import com.example.core.utilities.ArtworkHelper
import com.example.core.utilities.HapticHelper
import com.example.domain.models.CarouselArrangement
import com.example.domain.models.MusicSourceState
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.domain.models.TrackDownloadState
import com.example.ui.effects.floatingGlassShadow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

@Composable
fun CoverFlowCarousel(
    songs: List<Song>,
    focusedIndex: Int,
    playingSongId: String?,
    favoriteSongIds: Set<String> = emptySet(),
    downloadStates: Map<String, TrackDownloadState> = emptyMap(),
    favoritesOnlyMode: Boolean = false,
    hasLibrarySongs: Boolean = songs.isNotEmpty(),
    theme: ThemeConfig,
    sourceState: MusicSourceState,
    onFocusedIndexChanged: (Int) -> Unit,
    onFocusedCardTapped: (Int) -> Unit,
    onCardLongPress: (Song) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onDownloadTrack: ((Song) -> Unit)? = null,
    onCancelDownload: ((String) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    onDisableFavoritesFilter: () -> Unit = {},
    emptyCollectionName: String? = null,
    onAddSongsToCollection: () -> Unit = {},
    isOnlineEmpty: Boolean = false,
    isOnlineLoading: Boolean = false,
    onlineEmptyTitle: String = "",
    onlineEmptySubtitle: String = "",
    onlineEmptyActionLabel: String? = null,
    onOnlineEmptyAction: (() -> Unit)? = null,
    onDragStateChanged: (Boolean) -> Unit,
    onChooseFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val carousel = theme.carousel
    val reducedMotion = theme.behavior.reducedMotion
    val hapticEnabled = theme.playbackControls.hapticEnabled
    val hapticIntensity = theme.playbackControls.hapticIntensity

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cover_flow_carousel"),
        contentAlignment = Alignment.Center
    ) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight

        val widthByScreen = availableWidth * carousel.cardWidthFraction
        val maxByHeight = (availableHeight * 0.96f) / carousel.cardAspectRatio
        val cardWidth = minOf(widthByScreen, maxByHeight).coerceIn(140.dp, 272.dp)
        val cardHeight = cardWidth * carousel.cardAspectRatio

        if (songs.isEmpty()) {
            EmptyStateCarousel(
                cardWidth = cardWidth,
                cardHeight = cardHeight,
                theme = theme,
                sourceState = sourceState,
                isFavoritesEmpty = favoritesOnlyMode && hasLibrarySongs && emptyCollectionName == null && !isOnlineEmpty,
                emptyCollectionName = emptyCollectionName,
                isOnlineEmpty = isOnlineEmpty,
                isOnlineLoading = isOnlineLoading,
                onlineEmptyTitle = onlineEmptyTitle,
                onlineEmptySubtitle = onlineEmptySubtitle,
                onlineEmptyActionLabel = onlineEmptyActionLabel,
                onOnlineEmptyAction = onOnlineEmptyAction,
                onAddSongsToCollection = onAddSongsToCollection,
                onChooseFolder = onChooseFolder,
                onDisableFavoritesFilter = onDisableFavoritesFilter
            )
            return@BoxWithConstraints
        }

        val continuousPos = remember { Animatable(focusedIndex.toFloat().coerceIn(0f, songs.lastIndex.toFloat())) }
        var isDragging by remember { mutableStateOf(false) }

        // Synchronize external focus changes (e.g., Next/Prev, tapping bar, shuffle toggle)
        LaunchedEffect(focusedIndex, songs.size) {
            if (!isDragging && songs.isNotEmpty()) {
                val target = focusedIndex.coerceIn(0, songs.lastIndex).toFloat()
                if (abs(continuousPos.value - target) > 0.005f) {
                    if (reducedMotion) {
                        continuousPos.snapTo(target)
                    } else {
                        continuousPos.animateTo(
                            targetValue = target,
                            animationSpec = spring(
                                dampingRatio = 0.84f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                }
            }
        }

        // Prefetch artwork for surrounding songs (handles both local files & validated HTTPS URLs)
        LaunchedEffect(focusedIndex, songs.size, theme.behavior.highQualityArtworkPrefetch) {
            if (theme.behavior.highQualityArtworkPrefetch && songs.isNotEmpty()) {
                val loader = context.imageLoader
                val start = (focusedIndex - 6).coerceAtLeast(0)
                val end = (focusedIndex + 6).coerceAtMost(songs.lastIndex)
                for (i in start..end) {
                    val model = ArtworkHelper.toCoilModel(songs[i]) ?: continue
                    loader.enqueue(
                        ImageRequest.Builder(context)
                            .data(model)
                            .build()
                    )
                }
            }
        }

        val cardWidthPx = with(density) { cardWidth.toPx() }
        val stepPx = (cardWidthPx * 0.78f * carousel.cardSpacingFactor).coerceAtLeast(80f)

        val visibleHalfRange = when (carousel.arrangement) {
            CarouselArrangement.SINGLE_CARD -> 1
            else -> ((carousel.visibleCardCount - 1) / 2 + 1).coerceIn(1, 4)
        }

        val visibleIndices by remember(songs.size, visibleHalfRange) {
            derivedStateOf {
                val pos = continuousPos.value
                val minIdx = (floor(pos).toInt() - visibleHalfRange).coerceAtLeast(0)
                val maxIdx = (ceil(pos).toInt() + visibleHalfRange).coerceAtMost(songs.lastIndex)
                if (minIdx <= maxIdx) (minIdx..maxIdx).toList() else emptyList()
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(songs.size, stepPx, reducedMotion) {
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            onDragStateChanged(true)
                            velocityTracker.resetTracking()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            scope.launch {
                                val deltaItems = -dragAmount / stepPx
                                val rawNext = continuousPos.value + deltaItems
                                val maxIndex = songs.lastIndex.toFloat()
                                val damped = when {
                                    rawNext < 0f -> rawNext * 0.35f
                                    rawNext > maxIndex -> maxIndex + (rawNext - maxIndex) * 0.35f
                                    else -> rawNext
                                }
                                val prevRounded = continuousPos.value.roundToInt()
                                continuousPos.snapTo(damped)
                                val nextRounded = damped.roundToInt().coerceIn(0, songs.lastIndex)
                                if (nextRounded != prevRounded) {
                                    HapticHelper.perform(
                                        view = view,
                                        enabled = hapticEnabled,
                                        intensity = hapticIntensity * 0.55f,
                                        event = HapticHelper.HapticEvent.SNAP
                                    )
                                }
                            }
                        },
                        onDragEnd = {
                            isDragging = false
                            onDragStateChanged(false)
                            val vx = velocityTracker.calculateVelocity().x
                            val itemVelocity = -vx / stepPx
                            val projected = continuousPos.value + itemVelocity * 0.19f
                            val targetIdx = projected.roundToInt().coerceIn(0, songs.lastIndex)
                            onFocusedIndexChanged(targetIdx)
                            HapticHelper.perform(
                                view = view,
                                enabled = hapticEnabled,
                                intensity = hapticIntensity,
                                event = HapticHelper.HapticEvent.SNAP
                            )
                            scope.launch {
                                if (reducedMotion) {
                                    continuousPos.snapTo(targetIdx.toFloat())
                                } else {
                                    continuousPos.animateTo(
                                        targetValue = targetIdx.toFloat(),
                                        initialVelocity = itemVelocity.coerceIn(-12f, 12f),
                                        animationSpec = spring(
                                            dampingRatio = 0.84f,
                                            stiffness = 340f
                                        )
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            onDragStateChanged(false)
                            val targetIdx = continuousPos.value.roundToInt().coerceIn(0, songs.lastIndex)
                            onFocusedIndexChanged(targetIdx)
                            scope.launch {
                                continuousPos.animateTo(
                                    targetValue = targetIdx.toFloat(),
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 340f)
                                )
                            }
                        }
                    )
                }
        ) {
            visibleIndices.forEach { index ->
                val song = songs.getOrNull(index) ?: return@forEach
                key(song.id) {
                    val pos = continuousPos.value
                    val distance = index - pos
                    val absDist = abs(distance)

                    val transform = computeCardTransform(
                        distance = distance,
                        absDist = absDist,
                        cardWidthPx = cardWidthPx,
                        density = density.density,
                        theme = theme
                    )

                    if (transform.alpha > 0.01f) {
                        val focusFactor = (1f - absDist).coerceIn(0f, 1f)
                        GlassSongCard(
                            song = song,
                            theme = theme,
                            cardWidth = cardWidth,
                            cardHeight = cardHeight,
                            brightness = transform.brightness,
                            focusFactor = focusFactor,
                            isPlayingSong = song.id == playingSongId,
                            isFocused = index == focusedIndex && absDist < 0.35f,
                            isFavorite = song.id in favoriteSongIds,
                            downloadState = downloadStates[song.id],
                            onClick = {
                                if (absDist < 0.35f && index == focusedIndex) {
                                    onFocusedCardTapped(index)
                                } else {
                                    onFocusedIndexChanged(index)
                                    HapticHelper.perform(
                                        view = view,
                                        enabled = hapticEnabled,
                                        intensity = hapticIntensity,
                                        event = HapticHelper.HapticEvent.SNAP
                                    )
                                    scope.launch {
                                        if (reducedMotion) {
                                            continuousPos.snapTo(index.toFloat())
                                        } else {
                                            continuousPos.animateTo(
                                                targetValue = index.toFloat(),
                                                animationSpec = spring(
                                                    dampingRatio = 0.84f,
                                                    stiffness = 320f
                                                )
                                            )
                                        }
                                    }
                                }
                            },
                            onToggleFavorite = { onToggleFavorite(song.id) },
                            onDownloadClick = onDownloadTrack?.let { cb -> { cb(song) } },
                            onCancelDownloadClick = onCancelDownload?.let { cb -> { cb(song.id) } },
                            onRemoveDownloadClick = onRemoveDownload?.let { cb -> { cb(song.id) } },
                            onLongPress = { onCardLongPress(song) },
                            modifier = Modifier
                                .requiredSize(
                                    width = cardWidth + 72.dp,
                                    height = cardHeight + 72.dp
                                )
                                .zIndex(transform.zOrder)
                                .graphicsLayer {
                                    translationX = transform.translationX
                                    translationY = transform.translationY
                                    scaleX = transform.scale
                                    scaleY = transform.scale
                                    rotationY = transform.rotationY
                                    alpha = transform.alpha
                                    cameraDistance = transform.cameraDistance
                                }
                        )
                    }
                }
            }
        }
    }
}

private data class CardTransform(
    val translationX: Float,
    val translationY: Float,
    val scale: Float,
    val rotationY: Float,
    val alpha: Float,
    val brightness: Float,
    val zOrder: Float,
    val cameraDistance: Float
)

private fun computeCardTransform(
    distance: Float,
    absDist: Float,
    cardWidthPx: Float,
    density: Float,
    theme: ThemeConfig
): CardTransform {
    val c = theme.carousel
    val reducedMotion = theme.behavior.reducedMotion
    val signDir = sign(distance)
    val camDist = (10.5f * density) / c.perspectiveDepth.coerceIn(0.5f, 1.8f)

    if (c.arrangement == CarouselArrangement.SINGLE_CARD) {
        val alpha = (1f - absDist * 1.15f).coerceIn(0f, 1f)
        return CardTransform(
            translationX = distance * cardWidthPx * 1.15f,
            translationY = 0f,
            scale = lerp(1f, 0.90f, absDist.coerceIn(0f, 1f)),
            rotationY = 0f,
            alpha = alpha,
            brightness = lerp(1f, 0.7f, absDist.coerceIn(0f, 1f)),
            zOrder = 100f - absDist * 10f,
            cameraDistance = camDist
        )
    }

    val maxVisibleHalf = (c.visibleCardCount - 1) / 2f
    // Keep ±1 and ±2 cards physically solid so cards behind don't ghost through; fade smoothly at outer edges
    val fadeOutAlpha = if (absDist <= maxVisibleHalf) {
        when {
            absDist <= 1f -> lerp(1f, 0.96f, absDist)
            absDist <= 2f -> lerp(0.96f, 0.82f, absDist - 1f)
            else -> lerp(0.82f, 0.45f, (absDist - 2f).coerceIn(0f, 1f))
        }
    } else {
        lerp(0.82f, 0f, ((absDist - maxVisibleHalf) / 0.75f).coerceIn(0f, 1f))
    }

    val outerTargetScale = (c.sideCardScale * 0.835f).coerceIn(0.66f, 0.78f)
    val baseScale = when {
        absDist <= 1f -> lerp(1f, c.sideCardScale, absDist)
        absDist <= 2f -> lerp(c.sideCardScale, outerTargetScale, absDist - 1f)
        else -> (outerTargetScale - (absDist - 2f) * 0.09f).coerceAtLeast(0.54f)
    }

    val brightness = when {
        absDist <= 1f -> lerp(1f, 0.72f, absDist)
        absDist <= 2f -> lerp(0.72f, 0.48f, absDist - 1f)
        else -> 0.38f
    }

    val spacing = c.cardSpacingFactor
    val baseAngle = if (reducedMotion) 0f else c.rotationAngleDeg

    return when (c.arrangement) {
        CarouselArrangement.CLASSIC_COVER_FLOW -> {
            // Concave amphitheater perspective:
            // Left cards angle outward-left (rotationY > 0), right cards angle outward-right (rotationY < 0)
            val outerAngle = (baseAngle * 1.46f).coerceIn(42f, 55f)
            val rotY = -signDir * when {
                absDist <= 1f -> lerp(0f, baseAngle, absDist)
                else -> lerp(baseAngle, outerAngle, (absDist - 1f).coerceIn(0f, 1f))
            }
            val offsetX = signDir * spacing * cardWidthPx * when {
                absDist <= 1f -> absDist * 0.57f
                absDist <= 2f -> 0.57f + (absDist - 1f) * 0.40f
                else -> 0.97f + (absDist - 2f) * 0.34f
            }
            CardTransform(
                translationX = offsetX,
                translationY = 0f,
                scale = baseScale,
                rotationY = rotY,
                alpha = fadeOutAlpha,
                brightness = brightness,
                zOrder = 100f - absDist * 10f,
                cameraDistance = camDist
            )
        }

        CarouselArrangement.DEEP_PERSPECTIVE -> {
            val rotY = signDir * (baseAngle * 1.38f).coerceAtMost(64f) * absDist.coerceIn(0f, 1.5f)
            val offsetX = signDir * spacing * cardWidthPx * (absDist * 0.58f)
            val deepScale = lerp(1f, (c.sideCardScale * 0.88f), absDist.coerceIn(0f, 2f) / 1.5f).coerceAtLeast(0.50f)
            CardTransform(
                translationX = offsetX,
                translationY = absDist * 6f * density,
                scale = deepScale,
                rotationY = rotY,
                alpha = fadeOutAlpha,
                brightness = brightness * 0.95f,
                zOrder = 100f - absDist * 12f,
                cameraDistance = camDist * 0.75f
            )
        }

        CarouselArrangement.CURVED_ARC -> {
            val rotY = signDir * baseAngle * 0.8f * absDist.coerceIn(0f, 1.6f)
            val offsetX = signDir * spacing * cardWidthPx * (absDist * 0.68f)
            val arcY = (absDist * absDist) * 14f * density
            CardTransform(
                translationX = offsetX,
                translationY = arcY,
                scale = baseScale,
                rotationY = rotY,
                alpha = fadeOutAlpha,
                brightness = brightness,
                zOrder = 100f - absDist * 10f,
                cameraDistance = camDist
            )
        }

        CarouselArrangement.FLOATING_STACK -> {
            val rotY = signDir * (baseAngle * 0.45f) * absDist.coerceIn(0f, 1.4f)
            val offsetX = signDir * spacing * cardWidthPx * (absDist * 0.44f)
            val stackY = absDist * 8f * density
            CardTransform(
                translationX = offsetX,
                translationY = stackY,
                scale = baseScale,
                rotationY = rotY,
                alpha = fadeOutAlpha,
                brightness = brightness,
                zOrder = 100f - absDist * 10f,
                cameraDistance = camDist
            )
        }

        CarouselArrangement.MINIMAL_FLAT -> {
            val offsetX = signDir * spacing * cardWidthPx * (absDist * 0.88f)
            CardTransform(
                translationX = offsetX,
                translationY = 0f,
                scale = lerp(1f, 0.90f, absDist.coerceIn(0f, 1f)),
                rotationY = 0f,
                alpha = fadeOutAlpha,
                brightness = lerp(1f, 0.82f, absDist.coerceIn(0f, 1f)),
                zOrder = 100f - absDist * 10f,
                cameraDistance = camDist
            )
        }

        CarouselArrangement.SINGLE_CARD -> unreachable()
    }
}

private fun unreachable(): Nothing = error("Handled above")

private fun lerp(start: Float, stop: Float, fraction: Float): Float {
    return start + (stop - start) * fraction.coerceIn(0f, 1f)
}

@Composable
private fun EmptyStateCarousel(
    cardWidth: Dp,
    cardHeight: Dp,
    theme: ThemeConfig,
    sourceState: MusicSourceState,
    isFavoritesEmpty: Boolean = false,
    emptyCollectionName: String? = null,
    isOnlineEmpty: Boolean = false,
    isOnlineLoading: Boolean = false,
    onlineEmptyTitle: String = "",
    onlineEmptySubtitle: String = "",
    onlineEmptyActionLabel: String? = null,
    onOnlineEmptyAction: (() -> Unit)? = null,
    onAddSongsToCollection: () -> Unit = {},
    onChooseFolder: () -> Unit,
    onDisableFavoritesFilter: () -> Unit = {}
) {
    val colors = theme.colors
    val carousel = theme.carousel
    val shape = RoundedCornerShape(carousel.cardCornerRadiusDp.dp)

    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        // Subtle ghosted side cards so the signature silhouette is immediately recognizable
        if (carousel.arrangement != CarouselArrangement.SINGLE_CARD) {
            listOf(-1f, 1f).forEach { dir ->
                Surface(
                    shape = shape,
                    color = colors.glassSurfaceColor.copy(alpha = 0.24f),
                    border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardHeight)
                        .graphicsLayer {
                            translationX = dir * cardWidth.value * 2.1f
                            scaleX = 0.84f
                            scaleY = 0.84f
                            rotationY = dir * 28f
                            alpha = 0.45f
                            cameraDistance = 14f * density
                        }
                ) {}
            }
        }

        // Central empty-state glass card
        Surface(
            shape = shape,
            color = colors.glassSurfaceColor.copy(alpha = carousel.glassTransparency),
            border = BorderStroke(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    0f to colors.glassHighlightColor.copy(alpha = 0.42f),
                    1f to colors.glassHighlightColor.copy(alpha = 0.10f)
                )
            ),
            modifier = Modifier
                .width(cardWidth)
                .height(cardHeight)
                .zIndex(10f)
                .floatingGlassShadow(
                    cornerRadius = carousel.cardCornerRadiusDp.dp,
                    shadowIntensity = carousel.shadowIntensity,
                    elevationScale = 1.0f,
                    backgroundColor = colors.deepBackgroundColor
                )
                .clip(shape)
                .clickable(
                    enabled = !isOnlineLoading && (
                        !isOnlineEmpty || onOnlineEmptyAction != null
                        ),
                    onClick = when {
                        isOnlineEmpty -> { { onOnlineEmptyAction?.invoke(); Unit } }
                        emptyCollectionName != null -> onAddSongsToCollection
                        isFavoritesEmpty -> onDisableFavoritesFilter
                        else -> onChooseFolder
                    }
                )
                .testTag("empty_state_choose_folder_card")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 20.dp)
            ) {
                if (isOnlineEmpty) {
                    if (isOnlineLoading) {
                        CircularProgressIndicator(
                            color = colors.activeAccentColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = onlineEmptyTitle.ifBlank { "Finding music…" },
                            fontFamily = MorphFonts.resolve(theme.typography.fontFamily),
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            color = colors.primaryTextColor,
                            textAlign = TextAlign.Center
                        )
                        if (onlineEmptySubtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = onlineEmptySubtitle,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 11.sp,
                                color = colors.secondaryTextColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = colors.activeAccentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = onlineEmptyTitle.ifBlank { "No online songs yet." },
                            fontFamily = MorphFonts.resolve(theme.typography.fontFamily),
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp,
                            color = colors.primaryTextColor,
                            textAlign = TextAlign.Center
                        )
                        if (onlineEmptySubtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = onlineEmptySubtitle,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = colors.secondaryTextColor,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (!onlineEmptyActionLabel.isNullOrBlank() && onOnlineEmptyAction != null) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.activeAccentColor.copy(alpha = 0.16f),
                                border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onOnlineEmptyAction)
                                    .testTag("online_empty_action_button")
                            ) {
                                Text(
                                    text = onlineEmptyActionLabel,
                                    fontFamily = MorphFonts.PlusJakartaSans,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = colors.activeAccentColor,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                } else if (emptyCollectionName != null) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = colors.activeAccentColor.copy(alpha = 0.88f),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "This collection is empty.",
                        fontFamily = MorphFonts.resolve(theme.typography.fontFamily),
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.5.sp,
                        lineHeight = 21.sp,
                        color = colors.primaryTextColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = emptyCollectionName,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 11.5.sp,
                        color = colors.secondaryTextColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.activeAccentColor.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onAddSongsToCollection)
                            .testTag("empty_collection_add_songs_button")
                    ) {
                        Text(
                            text = "Add songs",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = colors.activeAccentColor,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                } else if (isFavoritesEmpty) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = colors.activeAccentColor.copy(alpha = 0.90f),
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.favorites_empty_title),
                        fontFamily = MorphFonts.resolve(theme.typography.fontFamily),
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        color = colors.primaryTextColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.favorites_empty_subtitle),
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = colors.secondaryTextColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.activeAccentColor.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onDisableFavoritesFilter)
                            .testTag("favorites_empty_show_all_button")
                    ) {
                        Text(
                            text = stringResource(R.string.favorites_show_all_action),
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = colors.activeAccentColor,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                } else if (sourceState.isScanning) {
                    CircularProgressIndicator(
                        color = colors.activeAccentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    val progressText = if (sourceState.scanProgressTotal > 0) {
                        "Scanning ${sourceState.scanProgressCurrent} / ${sourceState.scanProgressTotal}"
                    } else {
                        "Scanning music folder..."
                    }
                    Text(
                        text = progressText,
                        fontFamily = MorphFonts.resolve(theme.typography.fontFamily),
                        fontSize = 13.sp,
                        color = colors.secondaryTextColor,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = stringResource(R.string.empty_state_action),
                        tint = colors.glassHighlightColor.copy(alpha = 0.88f),
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.empty_state_title),
                        fontFamily = MorphFonts.resolve(theme.typography.fontFamily),
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        color = colors.primaryTextColor,
                        textAlign = TextAlign.Center
                    )
                    if (!sourceState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = sourceState.errorMessage,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = colors.secondaryTextColor,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.activeAccentColor.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onChooseFolder)
                            .testTag("choose_music_folder_button")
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
            }
        }
    }
}
