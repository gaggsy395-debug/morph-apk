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
    val targetSecondaryGlow = when (bg.mode) {
        BackgroundMode.SOLID_COLOR -> Color(bg.solidColor)
        BackgroundMode.CUSTOM_GRADIENT -> Color(bg.gradientStartColor)
        else -> colors.secondaryNavyColor
    }

    val duration = if (reducedMotion) 180 else 850
    val deepColor by animateColorAsState(targetDeep, animationSpec = tween(duration), label = "bg_deep")
    val midColor by animateColorAsState(targetMid, animationSpec = tween(duration), label = "bg_mid")
    val glowColor by animateColorAsState(targetGlow, animationSpec = tween(duration), label = "bg_glow")
    val secondaryGlowColor by animateColorAsState(targetSecondaryGlow, animationSpec = tween(duration), label = "bg_sec_glow")

    val driftPhase = if (bg.animatedAmbient && !reducedMotion && bg.mode != BackgroundMode.SOLID_COLOR) {
        val infiniteTransition = rememberInfiniteTransition(label = "ambient_drift")
        val phase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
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
        List(900) {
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
        // Layer 1 & 2: Softened blurred album cover or custom image foundation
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
                        // Restrained cover opacity keeps dark studio mood & prevents bright covers washing out UI
                        alpha = (0.44f + bg.brightness * 0.12f).coerceIn(0.32f, 0.62f),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val panScale = if (bg.animatedAmbient && !reducedMotion) 1.14f else 1.06f
                                scaleX = panScale
                                scaleY = panScale
                                if (bg.animatedAmbient && !reducedMotion) {
                                    translationX = cos(driftPhase) * 14f
                                    translationY = sin(driftPhase) * 10f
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
                    .background(deepColor.copy(alpha = (0.56f + (1f - bg.brightness) * 0.24f).coerceIn(0.36f, 0.84f)))
            )
        }

        // Layers 3–7: Concentrated lighting, complementary bloom, lower depth gradient, vignette & dithering
        val hasPhotoBackdrop = (useBlurredSongCover && blurredCover != null) ||
            (bg.mode == BackgroundMode.CUSTOM_IMAGE && !bg.customImageUri.isNullOrBlank())

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f || !w.isFinite() || !h.isFinite()) return@Canvas

            val isLightBase = deepColor == colors.deepBackgroundColor && colors.deepBackground == 0xFFD9E3EF

            if (!hasPhotoBackdrop) {
                // Foundation vertical gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to deepColor,
                        0.36f to midColor.copy(alpha = (0.86f * bg.brightness).coerceIn(0.24f, 1f)),
                        0.68f to deepColor,
                        1.0f to if (isLightBase) midColor else deepColor
                    )
                )
            } else if (useBlurredSongCover && blurredCover != null) {
                // Cinematic studio wash over blurred album cover to preserve concentrated contrast
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to deepColor.copy(alpha = 0.56f),
                        0.36f to deepColor.copy(alpha = 0.28f),
                        0.68f to deepColor.copy(alpha = 0.52f),
                        1.0f to deepColor.copy(alpha = 0.78f)
                    )
                )
            }

            // Layer 3 & 4: Concentrated primary spotlight behind central card + secondary complementary glow
            val glowMultiplier = if (useBlurredSongCover && blurredCover != null) 0.42f else 0.58f
            val glowAlpha = (glowMultiplier * bg.ambientGlowIntensity * bg.brightness).coerceIn(0f, 0.88f)
            if (glowAlpha > 0.01f && bg.mode != BackgroundMode.SOLID_COLOR) {
                // Primary radial ambient light concentrated behind the central card
                val centerX = w * 0.5f + cos(driftPhase) * (w * 0.032f)
                val centerY = h * 0.37f + sin(driftPhase) * (h * 0.018f)
                val primaryRadius = maxOf(w, h) * 0.58f

                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to glowColor.copy(alpha = glowAlpha),
                        0.42f to midColor.copy(alpha = glowAlpha * 0.55f),
                        1.0f to Color.Transparent,
                        center = Offset(centerX, centerY),
                        radius = primaryRadius
                    ),
                    radius = primaryRadius,
                    center = Offset(centerX, centerY)
                )

                // Soft luminous crown just behind the hero card & wordmark
                val crownX = w * 0.5f - cos(driftPhase) * (w * 0.045f)
                val crownY = h * 0.33f
                val crownRadius = w * 0.58f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to colors.glassHighlightColor.copy(alpha = glowAlpha * 0.16f),
                        0.52f to glowColor.copy(alpha = glowAlpha * 0.09f),
                        1.0f to Color.Transparent,
                        center = Offset(crownX, crownY),
                        radius = crownRadius
                    ),
                    radius = crownRadius,
                    center = Offset(crownX, crownY)
                )

                // Secondary complementary artwork glow offset for two-tone atmospheric depth
                val secX = w * 0.24f - cos(driftPhase) * (w * 0.04f)
                val secY = h * 0.26f + sin(driftPhase) * (h * 0.02f)
                val secRadius = maxOf(w, h) * 0.44f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to colors.activeAccentColor.copy(alpha = glowAlpha * 0.18f),
                        0.50f to secondaryGlowColor.copy(alpha = glowAlpha * 0.14f),
                        1.0f to Color.Transparent,
                        center = Offset(secX, secY),
                        radius = secRadius
                    ),
                    radius = secRadius,
                    center = Offset(secX, secY)
                )

                // Gentle lower-right ambient fill so bottom zone isn't flat black
                val lowerX = w * 0.78f + cos(driftPhase) * (w * 0.03f)
                val lowerY = h * 0.76f
                val lowerRadius = maxOf(w, h) * 0.42f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to secondaryGlowColor.copy(alpha = glowAlpha * 0.22f),
                        0.60f to midColor.copy(alpha = glowAlpha * 0.08f),
                        1.0f to Color.Transparent,
                        center = Offset(lowerX, lowerY),
                        radius = lowerRadius
                    ),
                    radius = lowerRadius,
                    center = Offset(lowerX, lowerY)
                )
            }

            // Layer 5 & 6: Lower depth gradient (for playback controls legibility) & soft corner vignette
            val vignetteAlpha = bg.vignetteIntensity.coerceIn(0f, 1f)
            if (vignetteAlpha > 0.01f && !isLightBase) {
                val edgeMult = if (hasPhotoBackdrop) 0.48f else 0.58f
                val cornerMult = if (hasPhotoBackdrop) 0.76f else 0.90f
                drawRect(
                    brush = Brush.radialGradient(
                        0.42f to Color.Transparent,
                        0.82f to deepColor.copy(alpha = vignetteAlpha * edgeMult),
                        1.0f to deepColor.copy(alpha = vignetteAlpha * cornerMult),
                        center = Offset(w * 0.5f, h * 0.40f),
                        radius = maxOf(w, h) * 0.76f
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.56f to Color.Transparent,
                        0.80f to deepColor.copy(alpha = vignetteAlpha * 0.42f),
                        1.0f to Color.Black.copy(alpha = vignetteAlpha * 0.52f)
                    )
                )
            } else if (vignetteAlpha > 0.01f && isLightBase) {
                drawRect(
                    brush = Brush.radialGradient(
                        0.50f to Color.Transparent,
                        1.0f to deepColor.copy(alpha = vignetteAlpha * 0.35f),
                        center = Offset(w * 0.5f, h * 0.42f),
                        radius = maxOf(w, h) * 0.78f
                    )
                )
            }

            // Brightness veil
            if (bg.brightness < 0.99f) {
                drawRect(Color.Black.copy(alpha = ((1f - bg.brightness) * 0.7f).coerceIn(0f, 0.75f)))
            } else if (bg.brightness > 1.01f) {
                drawRect(Color.White.copy(alpha = ((bg.brightness - 1f) * 0.16f).coerceIn(0f, 0.22f)))
            }

            // Layer 7: Subtle film grain / micro-dithering to eliminate gradient banding
            val grain = bg.grainIntensity.coerceIn(0.015f, 0.5f)
            val maxGrainAlpha = if (bg.grainIntensity <= 0.01f) 0.018f else grain * 0.13f
            for ((nx, ny, lum) in grainPoints) {
                val color = if (lum > 0.5f) Color.White else Color.Black
                drawCircle(
                    color = color.copy(alpha = maxGrainAlpha * lum),
                    radius = 1.15f,
                    center = Offset(nx * w, ny * h)
                )
            }
        }
    }
}
