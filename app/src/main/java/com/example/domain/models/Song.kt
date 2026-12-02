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
    val mutedColor: Long? = null
)
