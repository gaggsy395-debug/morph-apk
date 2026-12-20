package com.example.core.utilities

import com.example.core.security.UrlValidator
import com.example.domain.models.Song
import java.io.File

/**
 * Resolves either a local artwork File or a validated remote artwork URL for Coil.
 * Returns null if the artwork path/URL is absent, missing on disk, or uses an unsafe scheme.
 */
object ArtworkHelper {

    fun toCoilModel(artworkPath: String?, allowHttpForPersonalServer: Boolean = true): Any? {
        if (artworkPath.isNullOrBlank()) return null
        val trimmed = artworkPath.trim()
        return if (UrlValidator.isHttpOrHttps(trimmed)) {
            if (UrlValidator.isValidRemoteArtworkUrl(trimmed, allowHttp = allowHttpForPersonalServer)) {
                trimmed
            } else {
                null
            }
        } else {
            val file = File(trimmed)
            if (file.exists() && file.isFile) file else null
        }
    }

    fun toCoilModel(song: Song): Any? =
        toCoilModel(
            artworkPath = song.artworkPath,
            allowHttpForPersonalServer = song.providerId.startsWith("subsonic")
        )
}
