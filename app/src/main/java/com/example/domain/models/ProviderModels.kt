package com.example.domain.models

enum class TrackSourceType(
    val id: String,
    val displayLabel: String,
    val isRemote: Boolean
) {
    LOCAL("local", "On device", false),
    ONLINE_AUDIUS("audius", "Audius", true),
    PERSONAL_SUBSONIC("subsonic", "Personal server", true);

    companion object {
        fun fromId(value: String?): TrackSourceType {
            return entries.firstOrNull { it.id.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true) }
                ?: LOCAL
        }
    }
}

enum class TrackAvailability {
    AVAILABLE,
    TEMPORARILY_UNAVAILABLE,
    REQUIRES_NETWORK,
    REMOVED
}

enum class AudioQuality(
    val label: String,
    val subtitle: String,
    val maxBitrateKbps: Int
) {
    DATA_SAVER("Data saver", "Up to 96 kbps where supported", 96),
    NORMAL("Normal", "Up to 160 kbps", 160),
    HIGH("High", "Up to 320 kbps", 320),
    ORIGINAL("Original", "Source stream quality", 0)
}

enum class SearchSourceFilter(val label: String) {
    ALL("All"),
    LOCAL("On device"),
    ONLINE("Online")
}

enum class ProviderCapability {
    SEARCH_TRACKS,
    SEARCH_ARTISTS,
    SEARCH_ALBUMS,
    TRENDING,
    ARTIST_DETAILS,
    ALBUM_DETAILS,
    RELATED_TRACKS,
    STREAMING,
    LYRICS,
    ECHO_ANALYTICS,
    PERSONAL_SERVER_AUTH
}

enum class ProviderConnectionState {
    ACTIVE,
    DISABLED,
    NOT_CONFIGURED,
    CONNECTING,
    ERROR
}

data class MusicProviderInfo(
    val providerId: String,
    val sourceType: TrackSourceType,
    val displayName: String,
    val description: String,
    val isEnabled: Boolean,
    val connectionState: ProviderConnectionState,
    val capabilities: Set<ProviderCapability>,
    val statusDetail: String? = null,
    val catalogNote: String? = null
)

data class SubsonicServerConfig(
    val serverUrl: String = "",
    val username: String = "",
    val displayName: String = "Personal server",
    val isConfigured: Boolean = false
)

data class StreamingPreferences(
    val audiusEnabled: Boolean = true,
    val subsonicEnabled: Boolean = false,
    val subsonicDisplayName: String = "Personal server",
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val wifiOnlyStreaming: Boolean = false,
    val showDiscoverySuggestions: Boolean = true,
    val radioEnabled: Boolean = false
)

data class ArtistDetail(
    val artistId: String,
    val providerId: String,
    val sourceType: TrackSourceType,
    val name: String,
    val artworkUrl: String? = null,
    val bio: String? = null,
    val followerCount: Int? = null,
    val trackCount: Int? = null,
    val tracks: List<Song> = emptyList(),
    val albums: List<AlbumSummary> = emptyList()
)

data class AlbumSummary(
    val albumId: String,
    val providerId: String,
    val sourceType: TrackSourceType,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val releaseYear: String? = null,
    val trackCount: Int = 0
)

data class AlbumDetail(
    val albumId: String,
    val providerId: String,
    val sourceType: TrackSourceType,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val releaseDate: String? = null,
    val description: String? = null,
    val tracks: List<Song> = emptyList()
)

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class LyricsData(
    val trackId: String,
    val sourceLabel: String,
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val isInstrumental: Boolean = false
) {
    val hasLyrics: Boolean
        get() = syncedLines.isNotEmpty() || !plainLyrics.isNullOrBlank() || isInstrumental

    val isSynced: Boolean
        get() = syncedLines.isNotEmpty()
}

data class SearchPageResult(
    val tracks: List<Song> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val hasMoreOnline: Boolean = false,
    val nextOffset: Int = 0,
    val errorMessage: String? = null
)

data class ArtistSummary(
    val artistId: String,
    val providerId: String,
    val sourceType: TrackSourceType,
    val name: String,
    val artworkUrl: String? = null,
    val trackCount: Int = 0
)

data class RemoteStreamSpec(
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val mimeTypeHint: String? = null
)

enum class NetworkErrorKind {
    OFFLINE,
    WIFI_ONLY_BLOCKED,
    TIMEOUT,
    RATE_LIMITED,
    UNAUTHORIZED,
    NOT_FOUND,
    SERVER_ERROR,
    INVALID_URL,
    UNAVAILABLE_STREAM,
    UNKNOWN
}

data class ProviderFailure(
    val kind: NetworkErrorKind,
    val userMessage: String
)

object UserFacingErrorMapper {
    fun messageFor(kind: NetworkErrorKind, providerLabel: String = "music source"): String = when (kind) {
        NetworkErrorKind.OFFLINE -> "No internet connection. Local tracks still play offline."
        NetworkErrorKind.WIFI_ONLY_BLOCKED -> "Streaming paused by your Wi-Fi only preference."
        NetworkErrorKind.TIMEOUT -> "The $providerLabel took too long to respond. Tap to retry."
        NetworkErrorKind.RATE_LIMITED -> "Too many requests right now. Please try again in a moment."
        NetworkErrorKind.UNAUTHORIZED -> "Sign-in details for $providerLabel were rejected."
        NetworkErrorKind.NOT_FOUND -> "This track is no longer available from $providerLabel."
        NetworkErrorKind.SERVER_ERROR -> "The $providerLabel is temporarily unavailable."
        NetworkErrorKind.INVALID_URL -> "This stream address could not be verified safely."
        NetworkErrorKind.UNAVAILABLE_STREAM -> "Streaming is unavailable for this track."
        NetworkErrorKind.UNKNOWN -> "Could not reach $providerLabel. Tap to retry."
    }
}

data class CacheUsageSummary(
    val remoteTrackCount: Int = 0,
    val artworkCacheBytes: Long = 0L,
    val metadataCacheBytes: Long = 0L
) {
    val totalBytes: Long get() = artworkCacheBytes + metadataCacheBytes
}
