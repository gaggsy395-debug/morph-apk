package com.example.domain.models

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

enum class ShuffleMode(val label: String) {
    OFF("Shuffle Off"),
    SHUFFLE("Shuffle"),
    MAGIC_SHUFFLE("Magic Shuffle")
}

data class PlaybackState(
    val currentSong: Song? = null,
    val currentQueueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val favoritesOnlyMode: Boolean = false,
    val activePlaybackCollectionId: String? = null,
    val activePlaybackCollectionName: String? = null,
    val isConnected: Boolean = false,
    val playbackError: String? = null,
    val isRadioEnabled: Boolean = false,
    val radioSeedTitle: String? = null,
    val audioQuality: AudioQuality = AudioQuality.HIGH
) {
    val shuffleEnabled: Boolean
        get() = shuffleMode != ShuffleMode.OFF
}
