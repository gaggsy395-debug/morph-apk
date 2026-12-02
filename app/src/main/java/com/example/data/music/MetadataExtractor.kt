package com.example.data.music

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.data.artwork.ArtworkManager
import com.example.domain.models.Song

class MetadataExtractor(
    private val context: Context,
    private val artworkManager: ArtworkManager
) {
    fun extract(
        songId: String,
        contentUri: Uri,
        fileName: String,
        lastModified: Long,
        sizeBytes: Long
    ): Song? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, contentUri)

            val rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
            val rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()
            val rawAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
            val rawDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            val rawDisc = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
            val rawGenre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.trim().orEmpty()

            val title = rawTitle?.takeIf { it.isNotBlank() } ?: cleanFileName(fileName)
            val artist = rawArtist?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
            val album = rawAlbum?.takeIf { it.isNotBlank() } ?: ""

            val artBytes = try {
                retriever.embeddedPicture
            } catch (_: Exception) {
                null
            }

            val (artworkPath, extractedColors) = if (artBytes != null && artBytes.isNotEmpty()) {
                artworkManager.saveAndAnalyzeArtwork(songId, artBytes)
            } else {
                null to null
            }

            Song(
                id = songId,
                contentUri = contentUri.toString(),
                title = title,
                artist = artist,
                album = album,
                durationMs = rawDuration.coerceAtLeast(0L),
                trackNumber = parseFractionPrefix(rawTrack),
                discNumber = parseFractionPrefix(rawDisc),
                genre = rawGenre,
                fileName = fileName,
                lastModified = lastModified,
                sizeBytes = sizeBytes,
                artworkPath = artworkPath,
                dominantColor = extractedColors?.dominant,
                accentColor = extractedColors?.accent,
                mutedColor = extractedColors?.muted
            )
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun parseFractionPrefix(value: String?): Int {
        if (value.isNullOrBlank()) return 0
        return value.substringBefore('/').trim().toIntOrNull() ?: 0
    }

    private fun cleanFileName(name: String): String {
        val withoutExt = name.substringBeforeLast('.')
        return withoutExt.ifBlank { name }
    }
}
