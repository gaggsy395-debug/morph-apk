package com.example.domain.models

data class MusicCollection(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val coverReference: String? = null,
    val sortOrder: Int = 0,
    val orderedTrackIds: List<String> = emptyList(),
    val availableSongs: List<Song> = emptyList(),
    val totalDurationMs: Long = 0L,
    val previewArtworkPaths: List<String> = emptyList()
) {
    val trackCount: Int
        get() = orderedTrackIds.size

    val unavailableCount: Int
        get() = (orderedTrackIds.size - availableSongs.size).coerceAtLeast(0)
}

enum class SmartCollectionType(val id: String, val displayName: String, val description: String) {
    ON_REPEAT("smart_on_repeat", "On Repeat", "Most qualified plays in the last 30 days"),
    MOST_LOVED("smart_most_loved", "Most Loved", "Ranked by total listening time"),
    RECENTLY_PLAYED("smart_recently_played", "Recently Played", "Most recently played tracks"),
    REDISCOVER("smart_rediscover", "Rediscover", "Heard before, quiet for 14+ days")
}

data class SmartCollection(
    val type: SmartCollectionType,
    val songs: List<Song>,
    val totalDurationMs: Long,
    val previewArtworkPaths: List<String>
)

sealed interface BrowsingSource {
    val key: String
    val label: String

    data object AllMusic : BrowsingSource {
        override val key: String = "all_music"
        override val label: String = "All music"
    }

    data class CustomCollection(
        val collectionId: String,
        val name: String
    ) : BrowsingSource {
        override val key: String = "collection:$collectionId"
        override val label: String = name
    }

    data class Smart(
        val type: SmartCollectionType
    ) : BrowsingSource {
        override val key: String = type.id
        override val label: String = type.displayName
    }
}
