package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.models.Song
import com.example.domain.models.TrackAvailability
import com.example.domain.models.TrackSourceType

/**
 * Durable metadata cache for remote tracks (Audius, Subsonic/Navidrome) referenced in
 * Collections, Echo history, or the playback queue. Never stores temporary signed streaming URLs.
 */
@Entity(
    tableName = "remote_tracks",
    indices = [
        Index(value = ["providerId"]),
        Index(value = ["sourceType"]),
        Index(value = ["cachedAt"])
    ]
)
data class RemoteTrackEntity(
    @PrimaryKey val trackId: String,
    val providerId: String,
    val providerTrackId: String,
    val sourceType: String,
    val stableUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val genre: String,
    val artworkUrl: String?,
    val albumId: String?,
    val artistId: String?,
    val releaseDate: String?,
    val language: String?,
    val explicit: Boolean,
    val isStreamable: Boolean,
    val supportsAnalytics: Boolean,
    val supportsLyrics: Boolean,
    val supportsRadio: Boolean,
    val shareUrl: String?,
    val availabilityStatus: String,
    val cachedAt: Long
) {
    fun toDomain(): Song {
        val parsedSource = TrackSourceType.fromId(sourceType)
        val parsedAvailability = TrackAvailability.entries.firstOrNull {
            it.name.equals(availabilityStatus, ignoreCase = true)
        } ?: TrackAvailability.AVAILABLE
        return Song(
            id = trackId,
            contentUri = stableUri,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            genre = genre,
            artworkPath = artworkUrl,
            providerId = providerId,
            providerTrackId = providerTrackId,
            sourceType = parsedSource,
            releaseDate = releaseDate,
            language = language,
            explicit = explicit,
            availabilityStatus = parsedAvailability,
            albumId = albumId,
            artistId = artistId,
            isStreamable = isStreamable,
            supportsCache = false,
            supportsAnalytics = supportsAnalytics,
            supportsLyrics = supportsLyrics,
            supportsRadio = supportsRadio,
            shareUrl = shareUrl
        )
    }

    companion object {
        fun fromDomain(song: Song, nowMs: Long = System.currentTimeMillis()): RemoteTrackEntity {
            return RemoteTrackEntity(
                trackId = song.id,
                providerId = song.providerId,
                providerTrackId = song.effectiveProviderTrackId,
                sourceType = song.sourceType.id,
                stableUri = song.contentUri,
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = song.durationMs,
                genre = song.genre,
                artworkUrl = song.artworkPath,
                albumId = song.albumId,
                artistId = song.artistId,
                releaseDate = song.releaseDate,
                language = song.language,
                explicit = song.explicit,
                isStreamable = song.isStreamable,
                supportsAnalytics = song.supportsAnalytics,
                supportsLyrics = song.supportsLyrics,
                supportsRadio = song.supportsRadio,
                shareUrl = song.shareUrl,
                availabilityStatus = song.availabilityStatus.name,
                cachedAt = nowMs
            )
        }
    }
}

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["searchedAt"])]
)
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long
)

@Entity(tableName = "music_providers")
data class MusicProviderEntity(
    @PrimaryKey val providerId: String,
    val providerType: String,
    val displayName: String,
    val enabled: Boolean,
    val capabilitiesCsv: String,
    val updatedAt: Long
)

@Entity(tableName = "playback_queue_state")
data class PlaybackQueueEntity(
    @PrimaryKey val queueId: String,
    val playbackContext: String,
    val activeTrackId: String?,
    val playbackPositionMs: Long,
    val shuffleState: Int,
    val repeatMode: Int,
    val radioEnabled: Boolean,
    val updatedAt: Long
)

@Entity(
    tableName = "playback_queue_items",
    primaryKeys = ["queueId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = PlaybackQueueEntity::class,
            parentColumns = ["queueId"],
            childColumns = ["queueId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["queueId"])]
)
data class PlaybackQueueItemEntity(
    val queueId: String,
    val position: Int,
    val trackId: String
)

/**
 * Tracks online songs downloaded into app-private storage (`filesDir/morph_downloads/`)
 * so they can be played completely offline without requiring broad storage permissions.
 */
@Entity(
    tableName = "downloaded_tracks",
    indices = [
        Index(value = ["providerId"]),
        Index(value = ["downloadedAt"])
    ]
)
data class DownloadedTrackEntity(
    @PrimaryKey val trackId: String,
    val providerId: String,
    val sourceType: String,
    val localAudioPath: String,
    val localArtworkPath: String?,
    val fileSizeBytes: Long,
    val mimeType: String,
    val downloadedAt: Long
)
