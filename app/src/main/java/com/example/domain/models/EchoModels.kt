package com.example.domain.models

enum class EchoPeriod(val label: String, val subtitle: String) {
    TODAY("Today", "Today · Hourly activity"),
    LAST_7_DAYS("Last 7 days", "Rolling 7 days"),
    LAST_30_DAYS("Last 30 days", "Rolling 30 days"),
    THIS_YEAR("This year", "Calendar year to date"),
    ALL_TIME("All time", "Since tracking began")
}

enum class TrackRankMode(val label: String) {
    LISTENING_TIME("Time"),
    PLAY_COUNT("Plays")
}

data class EchoActivityBucket(
    val label: String,
    val fullLabel: String,
    val startMs: Long,
    val endMs: Long,
    val listeningMs: Long
)

data class EchoSongStat(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkPath: String?,
    val listeningMs: Long,
    val qualifiedPlays: Int,
    val isAvailable: Boolean,
    val rank: Int,
    val sourceType: TrackSourceType = TrackSourceType.LOCAL
)

data class EchoArtistStat(
    val normalizedKey: String,
    val artistName: String,
    val listeningMs: Long,
    val distinctTracks: Int,
    val qualifiedPlays: Int,
    val artworkPath: String?
)

data class EchoAlbumStat(
    val albumName: String,
    val artistName: String,
    val listeningMs: Long,
    val distinctTracks: Int,
    val qualifiedPlays: Int,
    val artworkPath: String?
)

data class EchoInsight(
    val headline: String,
    val detail: String,
    val tag: String
)

data class EchoHistoryItem(
    val sessionId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val collectionName: String?,
    val artworkPath: String?,
    val startedAt: Long,
    val activeListeningMs: Long,
    val qualifiedPlay: Boolean,
    val isAvailable: Boolean,
    val sourceType: TrackSourceType = TrackSourceType.LOCAL
)

data class EchoHistoryDayGroup(
    val dateKey: String,
    val dateLabel: String,
    val totalListeningMs: Long,
    val items: List<EchoHistoryItem>
)

data class EchoSummary(
    val period: EchoPeriod,
    val totalListeningMs: Long = 0L,
    val localListeningMs: Long = 0L,
    val onlineListeningMs: Long = 0L,
    val uniqueTracks: Int = 0,
    val qualifiedPlays: Int = 0,
    val uniqueArtists: Int = 0,
    val averageDailyMs: Long = 0L,
    val mostActiveDayLabel: String? = null,
    val mostActiveHourRange: String? = null,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val mostListenedCollectionName: String? = null,
    val activityBuckets: List<EchoActivityBucket> = emptyList(),
    val topSongsByTime: List<EchoSongStat> = emptyList(),
    val topSongsByPlays: List<EchoSongStat> = emptyList(),
    val topArtists: List<EchoArtistStat> = emptyList(),
    val topAlbums: List<EchoAlbumStat> = emptyList(),
    val insights: List<EchoInsight> = emptyList(),
    val historyGroups: List<EchoHistoryDayGroup> = emptyList(),
    val hasSufficientData: Boolean = false,
    val analyticsNote: String? = null
)
