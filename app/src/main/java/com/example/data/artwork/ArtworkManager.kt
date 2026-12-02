package com.example.data.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

class ArtworkManager(private val context: Context) {

    private val artworkDir: File by lazy {
        File(context.cacheDir, "artwork").apply { mkdirs() }
    }

    fun saveAndAnalyzeArtwork(songId: String, bytes: ByteArray): Pair<String?, ExtractedColors?> {
        val decoded = decodeSampledBitmap(bytes, maxDimension = 720) ?: return null to null
        return try {
            val colors = DynamicColorExtractor.extract(decoded)
            val file = File(artworkDir, "$songId.jpg")
            FileOutputStream(file).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            file.absolutePath to colors
        } catch (_: Exception) {
            null to null
        } finally {
            decoded.recycle()
        }
    }

    fun removeOrphanedArtwork(activeIds: Set<String>) {
        val files = artworkDir.listFiles() ?: return
        for (file in files) {
            val id = file.nameWithoutExtension
            if (id !in activeIds) {
                file.delete()
            }
        }
    }

    fun clearAll() {
        artworkDir.listFiles()?.forEach { it.delete() }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = 1
        while ((bounds.outWidth / inSampleSize) > maxDimension ||
            (bounds.outHeight / inSampleSize) > maxDimension
        ) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}
