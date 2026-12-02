package com.example.domain.models

data class MusicSourceState(
    val folderUri: String? = null,
    val folderDisplayName: String? = null,
    val includeSubfolders: Boolean = true,
    val songCount: Int = 0,
    val isScanning: Boolean = false,
    val scanProgressCurrent: Int = 0,
    val scanProgressTotal: Int = 0,
    val lastScanTimestamp: Long = 0L,
    val permissionRevoked: Boolean = false,
    val errorMessage: String? = null
)
