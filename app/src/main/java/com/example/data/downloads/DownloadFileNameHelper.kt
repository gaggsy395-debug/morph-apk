package com.example.data.downloads

import java.security.MessageDigest

/**
 * Pure-Kotlin helper that turns arbitrary provider track IDs into safe, collision-resistant
 * filenames inside app-private storage, preventing path traversal or invalid filesystem characters.
 */
object DownloadFileNameHelper {

    private val allowedExtensions = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")

    fun safeBaseName(trackId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(trackId.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(32)
        for (i in 0 until 16) {
            hex.append(String.format("%02x", digest[i]))
        }
        return hex.toString()
    }

    fun extensionFromContentType(contentType: String?, fallbackUrl: String? = null): String {
        val lower = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        val byMime = when (lower) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
            "audio/aac" -> "aac"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/opus" -> "opus"
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/wav", "audio/x-wav" -> "wav"
            else -> null
        }
        if (byMime != null) return byMime

        val pathPart = fallbackUrl?.substringBefore('?')?.substringBefore('#').orEmpty()
        val ext = pathPart.substringAfterLast('.', "").lowercase()
        return if (ext in allowedExtensions) ext else "mp3"
    }

    fun safeAudioFileName(trackId: String, contentType: String?, fallbackUrl: String? = null): String {
        val base = safeBaseName(trackId)
        val ext = extensionFromContentType(contentType, fallbackUrl)
        return "$base.$ext"
    }

    fun safeArtworkFileName(trackId: String): String = "${safeBaseName(trackId)}_art.jpg"
}
