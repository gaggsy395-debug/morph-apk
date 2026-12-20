package com.example.domain.models

/**
 * Top-level mode separating on-device local music and online discovery/streaming.
 */
enum class AppLibraryMode(val label: String) {
    LOCAL("Local"),
    ONLINE("Online")
}

/**
 * View mode within the dedicated Online screen.
 */
enum class OnlineBrowseTab(val label: String) {
    DISCOVER("Discover"),
    OFFLINE("Offline")
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    DOWNLOADED,
    FAILED
}

data class TrackDownloadState(
    val trackId: String,
    val status: DownloadStatus,
    val progress: Float = 0f,
    val localAudioPath: String? = null,
    val localArtworkPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null
) {
    val isDownloaded: Boolean
        get() = status == DownloadStatus.DOWNLOADED && !localAudioPath.isNullOrBlank()

    val isActive: Boolean
        get() = status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING
}
