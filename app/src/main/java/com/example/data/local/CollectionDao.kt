package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {

    @Query("SELECT * FROM collections ORDER BY sortOrder ASC, createdAt ASC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getCollectionsSnapshot(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE collectionId = :collectionId LIMIT 1")
    suspend fun getCollectionById(collectionId: String): CollectionEntity?

    @Query("SELECT * FROM collection_tracks ORDER BY collectionId ASC, position ASC")
    fun observeAllCrossRefs(): Flow<List<CollectionTrackCrossRef>>

    @Query("SELECT * FROM collection_tracks WHERE collectionId = :collectionId ORDER BY position ASC")
    suspend fun getCrossRefsForCollection(collectionId: String): List<CollectionTrackCrossRef>

    @Query("SELECT collectionId FROM collection_tracks WHERE trackId = :trackId")
    fun observeCollectionIdsForTrack(trackId: String): Flow<List<String>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM collections")
    suspend fun getNextCollectionSortOrder(): Int

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM collection_tracks WHERE collectionId = :collectionId")
    suspend fun getNextTrackPosition(collectionId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollection(collection: CollectionEntity)

    @Update
    suspend fun updateCollection(collection: CollectionEntity)

    @Query("DELETE FROM collections WHERE collectionId = :collectionId")
    suspend fun deleteCollection(collectionId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRefIgnore(ref: CollectionTrackCrossRef): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCrossRefs(refs: List<CollectionTrackCrossRef>)

    @Query("DELETE FROM collection_tracks WHERE collectionId = :collectionId AND trackId = :trackId")
    suspend fun removeTrackFromCollection(collectionId: String, trackId: String)

    @Query("DELETE FROM collection_tracks WHERE collectionId = :collectionId")
    suspend fun clearTracksForCollection(collectionId: String)

    @Query("UPDATE collections SET updatedAt = :updatedAt WHERE collectionId = :collectionId")
    suspend fun touchCollection(collectionId: String, updatedAt: Long)

    @Transaction
    suspend fun addTracksToCollection(collectionId: String, trackIds: List<String>, nowMs: Long) {
        if (trackIds.isEmpty()) return
        val existing = getCrossRefsForCollection(collectionId).mapTo(HashSet()) { it.trackId }
        var nextPos = getNextTrackPosition(collectionId)
        var added = false
        for (trackId in trackIds.distinct()) {
            if (trackId !in existing) {
                val inserted = insertCrossRefIgnore(
                    CollectionTrackCrossRef(
                        collectionId = collectionId,
                        trackId = trackId,
                        position = nextPos,
                        addedAt = nowMs
                    )
                )
                if (inserted != -1L) {
                    nextPos++
                    added = true
                }
            }
        }
        if (added) {
            touchCollection(collectionId, nowMs)
        }
    }

    @Transaction
    suspend fun removeTrackAndReindex(collectionId: String, trackId: String, nowMs: Long) {
        removeTrackFromCollection(collectionId, trackId)
        val remaining = getCrossRefsForCollection(collectionId)
        val reindexed = remaining.mapIndexed { index, ref ->
            ref.copy(position = index)
        }
        if (reindexed.isNotEmpty()) {
            upsertCrossRefs(reindexed)
        }
        touchCollection(collectionId, nowMs)
    }

    @Transaction
    suspend fun reorderTracks(collectionId: String, orderedTrackIds: List<String>, nowMs: Long) {
        val currentMap = getCrossRefsForCollection(collectionId).associateBy { it.trackId }
        val updated = mutableListOf<CollectionTrackCrossRef>()
        val seen = HashSet<String>()
        var pos = 0
        for (trackId in orderedTrackIds) {
            val existing = currentMap[trackId] ?: continue
            if (seen.add(trackId)) {
                updated.add(existing.copy(position = pos++))
            }
        }
        for ((trackId, existing) in currentMap) {
            if (seen.add(trackId)) {
                updated.add(existing.copy(position = pos++))
            }
        }
        clearTracksForCollection(collectionId)
        if (updated.isNotEmpty()) {
            upsertCrossRefs(updated)
        }
        touchCollection(collectionId, nowMs)
    }
}
