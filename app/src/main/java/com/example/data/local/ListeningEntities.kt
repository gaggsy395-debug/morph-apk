package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "listening_sessions",
    indices = [
        Index(value = ["trackId"]),
        Index(value = ["collectionId"]),
        Index(value = ["startedAt"]),
        Index(value = ["qualifiedAt"])
    ]
)
data class ListeningSessionEntity(
    @PrimaryKey val sessionId: String,
    val trackId: String,
    val collectionId: String?,
    val trackTitleSnapshot: String,
    val artistSnapshot: String,
    val albumSnapshot: String,
    val collectionNameSnapshot: String?,
    val startedAt: Long,
    val endedAt: Long,
    val activeListeningMs: Long,
    val consumedMediaMs: Long,
    val trackDurationMs: Long,
    val qualifiedPlay: Boolean,
    val qualifiedAt: Long?,
    val terminationReason: String,
    val providerId: String = "local",
    val sourceType: String = "local"
)

@Entity(
    tableName = "listening_segments",
    foreignKeys = [
        ForeignKey(
            entity = ListeningSessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["startedAt"]),
        Index(value = ["trackId"])
    ]
)
data class ListeningSegmentEntity(
    @PrimaryKey(autoGenerate = true) val segmentId: Long = 0L,
    val sessionId: String,
    val trackId: String,
    val startedAt: Long,
    val endedAt: Long,
    val activeListeningMs: Long,
    val timeZoneId: String
)
