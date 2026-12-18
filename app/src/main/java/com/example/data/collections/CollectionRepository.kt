package com.example.data.collections

import com.example.data.local.CollectionDao
import com.example.data.local.CollectionEntity
import com.example.data.local.SongDao
import com.example.domain.models.MusicCollection
import com.example.domain.models.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.UUID

class CollectionRepository(
    private val collectionDao: CollectionDao,
    private val songDao: SongDao
) {
    val collections: Flow<List<MusicCollection>> = combine(
        collectionDao.observeCollections(),
        collectionDao.observeAllCrossRefs(),
        songDao.observeAllSongs()
    ) { entities, crossRefs, songEntities ->
        val songsById = songEntities.associate { it.id to it.toDomain() }
        val refsByCollection = crossRefs.groupBy { it.collectionId }

        entities.map { entity ->
            val refs = refsByCollection[entity.collectionId].orEmpty().sortedBy { it.position }
            val orderedIds = refs.map { it.trackId }
            val availableSongs = orderedIds.mapNotNull { songsById[it] }
            val totalDuration = availableSongs.sumOf { it.durationMs.coerceAtLeast(0L) }
            val previewArt = availableSongs
                .mapNotNull { it.artworkPath }
                .distinct()
                .take(4)

            MusicCollection(
                id = entity.collectionId,
                name = entity.name,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                coverReference = entity.coverReference,
                sortOrder = entity.sortOrder,
                orderedTrackIds = orderedIds,
                availableSongs = availableSongs,
                totalDurationMs = totalDuration,
                previewArtworkPaths = previewArt
            )
        }
    }

    suspend fun createCollection(
        name: String,
        coverReference: String? = null,
        initialTrackIds: List<String> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a collection name."))
        }
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val sortOrder = collectionDao.getNextCollectionSortOrder()
        collectionDao.upsertCollection(
            CollectionEntity(
                collectionId = id,
                name = trimmed.take(60),
                createdAt = now,
                updatedAt = now,
                coverReference = coverReference,
                sortOrder = sortOrder
            )
        )
        if (initialTrackIds.isNotEmpty()) {
            collectionDao.addTracksToCollection(id, initialTrackIds, now)
        }
        Result.success(id)
    }

    suspend fun renameCollection(
        collectionId: String,
        newName: String,
        coverReference: String? = null,
        updateCover: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Collection name cannot be empty."))
        }
        val existing = collectionDao.getCollectionById(collectionId)
            ?: return@withContext Result.failure(IllegalStateException("Collection not found."))
        collectionDao.updateCollection(
            existing.copy(
                name = trimmed.take(60),
                coverReference = if (updateCover) coverReference else existing.coverReference,
                updatedAt = System.currentTimeMillis()
            )
        )
        Result.success(Unit)
    }

    suspend fun deleteCollection(collectionId: String) = withContext(Dispatchers.IO) {
        // Deletes only collection rows & membership cross-refs; never deletes audio files or listening history.
        collectionDao.deleteCollection(collectionId)
    }

    suspend fun addTrackToCollection(collectionId: String, trackId: String) = withContext(Dispatchers.IO) {
        collectionDao.addTracksToCollection(collectionId, listOf(trackId), System.currentTimeMillis())
    }

    suspend fun addTracksToCollection(collectionId: String, trackIds: List<String>) = withContext(Dispatchers.IO) {
        collectionDao.addTracksToCollection(collectionId, trackIds, System.currentTimeMillis())
    }

    suspend fun removeTrackFromCollection(collectionId: String, trackId: String) = withContext(Dispatchers.IO) {
        collectionDao.removeTrackAndReindex(collectionId, trackId, System.currentTimeMillis())
    }

    suspend fun reorderTracks(collectionId: String, orderedTrackIds: List<String>) = withContext(Dispatchers.IO) {
        collectionDao.reorderTracks(collectionId, orderedTrackIds, System.currentTimeMillis())
    }

    suspend fun setTrackMembership(
        trackId: String,
        collectionId: String,
        isMember: Boolean
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (isMember) {
            collectionDao.addTracksToCollection(collectionId, listOf(trackId), now)
        } else {
            collectionDao.removeTrackAndReindex(collectionId, trackId, now)
        }
    }

    fun observeCollectionNamesForTrack(trackId: String): Flow<List<String>> =
        collectionDao.observeCollectionIdsForTrack(trackId)

    data class GenreMergeSummary(
        val createdIds: List<String>,
        val updatedIds: List<String>,
        val addedTrackCount: Int
    )

    suspend fun mergeGenreBuckets(
        genreBuckets: Map<String, List<String>>
    ): GenreMergeSummary = withContext(Dispatchers.IO) {
        val entities = collectionDao.getCollectionsSnapshot()
        val snapshots = entities.map { entity ->
            val refs = collectionDao.getCrossRefsForCollection(entity.collectionId)
            MusicCollection(
                id = entity.collectionId,
                name = entity.name,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                coverReference = entity.coverReference,
                sortOrder = entity.sortOrder,
                orderedTrackIds = refs.map { it.trackId }
            )
        }
        val ops = com.example.data.ai.AiPlaylistPlanner.planGenreCollectionMerge(genreBuckets, snapshots)
        val createdIds = mutableListOf<String>()
        val updatedIds = mutableListOf<String>()
        var addedTrackCount = 0
        val now = System.currentTimeMillis()

        for (op in ops) {
            if (op.newTrackIdsToAdd.isEmpty()) continue
            if (op.existingCollectionId != null) {
                collectionDao.addTracksToCollection(op.existingCollectionId, op.newTrackIdsToAdd, now)
                updatedIds.add(op.existingCollectionId)
                addedTrackCount += op.newTrackIdsToAdd.size
            } else {
                val id = UUID.randomUUID().toString()
                val sortOrder = collectionDao.getNextCollectionSortOrder()
                collectionDao.upsertCollection(
                    CollectionEntity(
                        collectionId = id,
                        name = op.collectionName.take(60),
                        createdAt = now,
                        updatedAt = now,
                        coverReference = null,
                        sortOrder = sortOrder
                    )
                )
                collectionDao.addTracksToCollection(id, op.newTrackIdsToAdd, now)
                createdIds.add(id)
                addedTrackCount += op.newTrackIdsToAdd.size
            }
        }
        GenreMergeSummary(createdIds, updatedIds, addedTrackCount)
    }
}
