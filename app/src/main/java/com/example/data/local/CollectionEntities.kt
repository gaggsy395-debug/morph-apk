package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val collectionId: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val coverReference: String? = null,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "collection_tracks",
    primaryKeys = ["collectionId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["collectionId"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["collectionId"]),
        Index(value = ["trackId"]),
        Index(value = ["collectionId", "position"])
    ]
)
data class CollectionTrackCrossRef(
    val collectionId: String,
    val trackId: String,
    val position: Int,
    val addedAt: Long
)
