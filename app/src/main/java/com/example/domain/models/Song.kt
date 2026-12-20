package com.example.domain.models

data class Song(
    val id: String,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val genre: String = "",
    val fileName: String = "",
    val lastModified: Long = 0L,
    val sizeBytes: Long = 0L,
    val artworkPath: String? = null,
    val dominantColor: Long? = null,
    val accentColor: Long? = null,
    val mutedColor: Long? = null,
    // MORPH 2.0 hybrid source metadata (defaults keep existing local songs fully compatible)
    val providerId: String = "local",
    val providerTrackId: String = "",
    val sourceType: TrackSourceType = TrackSourceType.LOCAL,
    val releaseDate: String? = null,
    val language: String? = null,
    val explicit: Boolean = false,
    val availabilityStatus: TrackAvailability = TrackAvailability.AVAILABLE,
    val albumId: String? = null,
    val artistId: String? = null,
    val isStreamable: Boolean = true,
    val supportsCache: Boolean = false,
    val supportsAnalytics: Boolean = true,
    val supportsLyrics: Boolean = true,
    val supportsRadio: Boolean = false,
    val shareUrl: String? = null
) {
    val effectiveProviderTrackId: String
        get() = providerTrackId.ifBlank { id }

    val isRemote: Boolean
        get() = sourceType.isRemote

    val sourceBadgeLabel: String
        get() = when (sourceType) {
            TrackSourceType.LOCAL -> "On device"
            TrackSourceType.ONLINE_AUDIUS -> "Audius"
            TrackSourceType.PERSONAL_SUBSONIC -> "Server"
        }
}
