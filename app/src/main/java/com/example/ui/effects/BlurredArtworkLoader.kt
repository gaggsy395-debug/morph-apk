package com.example.ui.effects

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.core.security.UrlValidator
import com.example.data.network.MorphHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Decodes local or validated remote album artwork at a small memory-friendly resolution and
 * applies a fast edge-clamped multi-pass box blur compatible with all Android API levels (24+).
 */
object BlurredArtworkCache {
    private val cache = LruCache<String, ImageBitmap>(10)
    private val httpClient by lazy { MorphHttpClient() }

    suspend fun loadBlurred(
        artworkPath: String?,
        blurIntensity: Float
    ): ImageBitmap? {
        if (artworkPath.isNullOrBlank()) return null
        val radius = (blurIntensity.coerceIn(0f, 1f) * 32f).roundToInt().coerceIn(0, 32)
        val cacheKey = "$artworkPath#$radius"
        cache.get(cacheKey)?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val sampled = if (UrlValidator.isHttpOrHttps(artworkPath)) {
                    val bytes = httpClient.getBytes(artworkPath, allowHttp = true, maxBytes = 1_500_000)
                        ?: return@withContext null
                    decodeSmallBitmapFromBytes(bytes, targetMaxDim = 136)
                } else {
                    val file = File(artworkPath)
                    if (!file.exists()) return@withContext null
                    decodeSmallBitmap(file.absolutePath, targetMaxDim = 136)
                } ?: return@withContext null

                val copied = sampled.copy(Bitmap.Config.ARGB_8888, true)
                val working = if (copied != null) {
                    if (copied !== sampled) {
                        sampled.recycle()
                    }
                    copied
                } else {
                    sampled
                }

                if (radius >= 1 && working.isMutable) {
                    val passRadius = (radius * 0.72f).roundToInt().coerceAtLeast(1)
                    fastBoxBlur(working, passRadius)
                    fastBoxBlur(working, passRadius)
                    fastBoxBlur(working, (passRadius * 0.75f).roundToInt().coerceAtLeast(1))
                }

                val imageBitmap = working.asImageBitmap()
                cache.put(cacheKey, imageBitmap)
                imageBitmap
            } catch (_: OutOfMemoryError) {
                cache.evictAll()
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun decodeSmallBitmap(path: String, targetMaxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = 1
        while ((bounds.outWidth / inSampleSize) > targetMaxDim * 2 ||
            (bounds.outHeight / inSampleSize) > targetMaxDim * 2
        ) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
        return scaleDownIfNeeded(raw, targetMaxDim)
    }

    private fun decodeSmallBitmapFromBytes(bytes: ByteArray, targetMaxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = 1
        while ((bounds.outWidth / inSampleSize) > targetMaxDim * 2 ||
            (bounds.outHeight / inSampleSize) > targetMaxDim * 2
        ) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        return scaleDownIfNeeded(raw, targetMaxDim)
    }

    private fun scaleDownIfNeeded(raw: Bitmap, targetMaxDim: Int): Bitmap {
        val maxCurrent = maxOf(raw.width, raw.height)
        if (maxCurrent <= targetMaxDim) return raw
        val scale = targetMaxDim.toFloat() / maxCurrent.toFloat()
        val dstW = (raw.width * scale).roundToInt().coerceAtLeast(1)
        val dstH = (raw.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, dstW, dstH, true)
        if (scaled !== raw) {
            raw.recycle()
        }
        return scaled
    }

    private fun fastBoxBlur(bitmap: Bitmap, radius: Int) {
        if (radius < 1) return
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 1 || h <= 1) return

        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val window = radius * 2 + 1

        for (y in 0 until h) {
            val rowOffset = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (dx in -radius..radius) {
                val x = dx.coerceIn(0, w - 1)
                val px = pixels[rowOffset + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }

            for (x in 0 until w) {
                temp[rowOffset + x] =
                    (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)

                val outX = (x - radius).coerceIn(0, w - 1)
                val inX = (x + radius + 1).coerceIn(0, w - 1)
                val outPx = pixels[rowOffset + outX]
                val inPx = pixels[rowOffset + inX]

                rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }

        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (dy in -radius..radius) {
                val y = dy.coerceIn(0, h - 1)
                val px = temp[y * w + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }

            for (y in 0 until h) {
                pixels[y * w + x] =
                    (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)

                val outY = (y - radius).coerceIn(0, h - 1)
                val inY = (y + radius + 1).coerceIn(0, h - 1)
                val outPx = temp[outY * w + x]
                val inPx = temp[inY * w + x]

                rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }

        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }
}

@Composable
fun rememberBlurredArtwork(
    artworkPath: String?,
    blurIntensity: Float
): ImageBitmap? {
    var bitmap by remember(artworkPath) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(artworkPath, (blurIntensity * 20f).roundToInt()) {
        bitmap = BlurredArtworkCache.loadBlurred(artworkPath, blurIntensity)
    }

    return bitmap
}
