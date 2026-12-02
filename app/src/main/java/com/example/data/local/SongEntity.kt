package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.models.Song

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: String,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val trackNumber: Int,
    val discNumber: Int,
    val genre: String,
    val fileName: String,
    val lastModified: Long,
    val sizeBytes: Long,
    val artworkPath: String?,
    val dominantColor: Long?,
    val accentColor: Long?,
    val mutedColor: Long?
) {
    fun toDomain(): Song = Song(
        id = id,
        contentUri = contentUri,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        trackNumber = trackNumber,
        discNumber = discNumber,
        genre = genre,
        fileName = fileName,
        lastModified = lastModified,
        sizeBytes = sizeBytes,
        artworkPath = artworkPath,
        dominantColor = dominantColor,
        accentColor = accentColor,
        mutedColor = mutedColor
    )

    companion object {
        fun fromDomain(song: Song): SongEntity = SongEntity(
            id = song.id,
            contentUri = song.contentUri,
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationMs = song.durationMs,
            trackNumber = song.trackNumber,
            discNumber = song.discNumber,
            genre = song.genre,
            fileName = song.fileName,
            lastModified = song.lastModified,
            sizeBytes = song.sizeBytes,
            artworkPath = song.artworkPath,
            dominantColor = song.dominantColor,
            accentColor = song.accentColor,
            mutedColor = song.mutedColor
        )
    }
}
