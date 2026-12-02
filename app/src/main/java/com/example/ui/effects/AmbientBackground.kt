package com.example.ui.effects

import android.net.Uri
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.models.BackgroundMode
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun AmbientBackground(
    theme: ThemeConfig,
    activeSong: Song?,
    modifier: Modifier = Modifier
) {
    val bg = theme.background
    val colors = theme.colors
    val reducedMotion = theme.behavior.reducedMotion

    val targetDeep = when (bg.mode) {
        BackgroundMode.SOLID_COLOR -> Color(bg.solidColor)
        BackgroundMode.CUSTOM_GRADIENT -> Color(bg.gradientStartColor)
        else -> colors.deepBackgroundColor
    }
    val targetMid = when (bg.mode) {
        BackgroundMode.SOLID_COLOR -> Color(bg.solidColor)
        BackgroundMode.CUSTOM_GRADIENT -> Color(bg.gradientEndColor)
        else -> colors.midnightNavyColor
    }
    val targetGlow = when (bg.mode) {
        BackgroundMode.SOLID_COLOR -> Color(bg.solidColor)
        BackgroundMode.CUSTOM_GRADIENT -> Color(bg.gradientEndColor)
        else -> colors.ambientBlueColor
    }

    val duration = if (reducedMotion) 180 else 700
    val deepColor by animateColorAsState(targetDeep, animationSpec = tween(duration), label = "bg_deep")
    val midColor by animateColorAsState(targetMid, animationSpec = tween(duration), label = "bg_mid")
    val glowColor by animateColorAsState(targetGlow, animationSpec = tween(duration), label = "bg_glow")

    val driftPhase = if (bg.animatedAmbient && !reducedMotion && bg.mode != BackgroundMode.SOLID_COLOR) {
        val infiniteTransition = rememberInfiniteTransition(label = "ambient_drift")
        val phase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "drift_phase"
        )
        phase
    } else {
        0f
    }

    val grainPoints = remember {
        val rng = Random(42019)
        List(750) {
            Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat())
        }
    }

    val useBlurredSongCover = bg.mode == BackgroundMode.DYNAMIC_ARTWORK &&
        bg.blurredCoverBackground &&
        !activeSong?.artworkPath.isNullOrBlank()

    val blurredCover = if (useBlurredSongCover) {
        rememberBlurredArtwork(
            artworkPath = activeSong?.artworkPath,
            blurIntensity = bg.blurIntensity
        )
    } else {
        null
    }

    Box(modifier = modifier.fillMaxSize().background(deepColor)) {
        // 1. Blurred Cover Art Layer when Dynamic Artwork mode is active
        if (useBlurredSongCover) {
            Crossfade(
                targetState = blurredCover,
                animationSpec = tween(durationMillis = duration),
                label = "blurred_cover_crossfade",
                modifier = Modifier.fillMaxSize()
            ) { bitmap ->
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val panScale = if (bg.animatedAmbient && !reducedMotion) 1.12f else 1.04f
                                scaleX = panScale
                                scaleY = panScale
                                if (bg.animatedAmbient && !reducedMotion) {
                                    translationX = cos(driftPhase) * 16f
                                    translationY = sin(driftPhase) * 12f
                                }
                            }
                    )
                }
            }
        } else if (bg.mode == BackgroundMode.CUSTOM_IMAGE && !bg.customImageUri.isNullOrBlank()) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && bg.blurIntensity > 0.02f) {
                Modifier.blur((bg.blurIntensity * 28f).dp)
            } else {
                Modifier
            }
            AsyncImage(
                model = Uri.parse(bg.customImageUri),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(blurModifier)
            )
            // Controlled scrim so glass cards & controls always remain legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(deepColor.copy(alpha = (0.52f + (1f - bg.brightness) * 0.25f).coerceIn(0.32f, 0.82f)))
            )
        }

        // 2. Atmospheric lighting, depth scrim, vignette & subtle film grain
        val hasPhotoBackdrop = (useBlurredSongCover && blurredCover != null) ||
            (bg.mode == BackgroundMode.CUSTOM_IMAGE && !bg.customImageUri.isNullOrBlank())

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            if (!hasPhotoBackdrop) {
                // Base vertical depth gradient (darker lower region for playback controls legibility)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to deepColor,
                        0.38f to midColor.copy(alpha = (0.85f * bg.brightness).coerceIn(0.2f, 1f)),
                        0.68f to deepColor,
                        1.0f to if (deepColor == colors.deepBackgroundColor && colors.deepBackground == 0xFFD9E3EF) {
                            midColor
                        } else {
                            deepColor
                        }
                    )
                )
            } else if (useBlurredSongCover && blurredCover != null) {
                // Gentle depth wash so bright covers keep crisp white text & glass contrast
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to deepColor.copy(alpha = 0.30f),
                        0.36f to deepColor.copy(alpha = 0.14f),
                        0.72f to deepColor.copy(alpha = 0.24f),
                        1.0f to Color.Black.copy(alpha = 0.42f)
                    )
                )
            }

            // Atmospheric radial glow centered behind branding & carousel crown
            val glowMultiplier = if (useBlurredSongCover && blurredCover != null) 0.24f else 0.44f
            val glowAlpha = (glowMultiplier * bg.ambientGlowIntensity * bg.brightness).coerceIn(0f, 0.85f)
            if (glowAlpha > 0.01f && bg.mode != BackgroundMode.SOLID_COLOR) {
                val centerX = w * 0.5f + cos(driftPhase) * (w * 0.04f)
                val centerY = h * 0.36f + sin(driftPhase) * (h * 0.02f)
                val primaryRadius = maxOf(w, h) * 0.64f

                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to glowColor.copy(alpha = glowAlpha),
                        0.45f to midColor.copy(alpha = glowAlpha * 0.58f),
                        1.0f to Color.Transparent,
                        center = Offset(centerX, centerY),
                        radius = primaryRadius
                    ),
                    radius = primaryRadius,
                    center = Offset(centerX, centerY)
                )

                // Soft highlight crown behind MORPH branding & center card
                val crownX = w * 0.5f - cos(driftPhase) * (w * 0.06f)
                val crownY = h * 0.30f
                val crownRadius = w * 0.68f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to colors.glassHighlightColor.copy(alpha = glowAlpha * 0.18f),
                        0.55f to glowColor.copy(alpha = glowAlpha * 0.08f),
                        1.0f to Color.Transparent,
                        center = Offset(crownX, crownY),
                        radius = crownRadius
                    ),
                    radius = crownRadius,
                    center = Offset(crownX, crownY)
                )

                // Subtle lower-right ambient depth bloom when falling back to gradient
                if (!hasPhotoBackdrop && (bg.mode == BackgroundMode.DYNAMIC_ARTWORK || bg.ambientGlowIntensity > 0.45f)) {
                    val secX = w * 0.78f - cos(driftPhase) * (w * 0.05f)
                    val secY = h * 0.82f + sin(driftPhase) * (h * 0.025f)
                    val secRadius = maxOf(w, h) * 0.48f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to glowColor.copy(alpha = glowAlpha * 0.28f),
                            0.55f to midColor.copy(alpha = glowAlpha * 0.12f),
                            1.0f to Color.Transparent,
                            center = Offset(secX, secY),
                            radius = secRadius
                        ),
                        radius = secRadius,
                        center = Offset(secX, secY)
                    )
                }
            }

            // Subtle vignette & darkened lower region
            val vignetteAlpha = bg.vignetteIntensity.coerceIn(0f, 1f)
            if (vignetteAlpha > 0.01f) {
                val edgeMult = if (hasPhotoBackdrop) 0.42f else 0.55f
                val cornerMult = if (hasPhotoBackdrop) 0.68f else 0.88f
                drawRect(
                    brush = Brush.radialGradient(
                        0.45f to Color.Transparent,
                        0.85f to deepColor.copy(alpha = vignetteAlpha * edgeMult),
                        1.0f to deepColor.copy(alpha = vignetteAlpha * cornerMult),
                        center = Offset(w * 0.5f, h * 0.44f),
                        radius = maxOf(w, h) * 0.78f
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.64f to Color.Transparent,
                        0.86f to deepColor.copy(alpha = vignetteAlpha * 0.38f),
                        1.0f to deepColor.copy(alpha = vignetteAlpha * 0.68f)
                    )
                )
            }

            // Brightness adjustment veil
            if (bg.brightness < 0.99f) {
                drawRect(Color.Black.copy(alpha = ((1f - bg.brightness) * 0.7f).coerceIn(0f, 0.75f)))
            } else if (bg.brightness > 1.01f) {
                drawRect(Color.White.copy(alpha = ((bg.brightness - 1f) * 0.18f).coerceIn(0f, 0.25f)))
            }

            // Subtle film grain texture
            val grain = bg.grainIntensity.coerceIn(0f, 0.5f)
            if (grain > 0.015f) {
                val maxGrainAlpha = grain * 0.14f
                for ((nx, ny, lum) in grainPoints) {
                    val color = if (lum > 0.5f) Color.White else Color.Black
                    drawCircle(
                        color = color.copy(alpha = maxGrainAlpha * lum),
                        radius = 1.2f,
                        center = Offset(nx * w, ny * h)
                    )
                }
            }
        }
    }
}
