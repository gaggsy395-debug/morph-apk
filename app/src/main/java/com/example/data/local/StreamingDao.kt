package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StreamingDao {

    // Remote tracks metadata cache (never contains temporary stream URLs)
    @Query("SELECT * FROM remote_tracks")
    fun observeAllRemoteTracks(): Flow<List<RemoteTrackEntity>>

    @Query("SELECT * FROM remote_tracks")
    suspend fun getAllRemoteTracks(): List<RemoteTrackEntity>

    @Query("SELECT * FROM remote_tracks WHERE trackId = :trackId LIMIT 1")
    suspend fun getRemoteTrackById(trackId: String): RemoteTrackEntity?

    @Query("SELECT * FROM remote_tracks WHERE trackId IN (:trackIds)")
    suspend fun getRemoteTracksByIds(trackIds: List<String>): List<RemoteTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRemoteTrack(track: RemoteTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRemoteTracks(tracks: List<RemoteTrackEntity>)

    @Query("SELECT COUNT(*) FROM remote_tracks")
    suspend fun getRemoteTrackCount(): Int

    @Query("DELETE FROM remote_tracks WHERE providerId = :providerId AND trackId NOT IN (SELECT trackId FROM collection_tracks)")
    suspend fun clearUnreferencedByProvider(providerId: String)

    @Query("DELETE FROM remote_tracks WHERE trackId NOT IN (SELECT trackId FROM collection_tracks)")
    suspend fun clearUnreferencedRemoteTracks()

    // Search history
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecentSearches(limit: Int = 12): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchQuery(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    // Provider registry metadata
    @Query("SELECT * FROM music_providers")
    fun observeProviders(): Flow<List<MusicProviderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProvider(entity: MusicProviderEntity)

    // Queue persistence
    @Query("SELECT * FROM playback_queue_state WHERE queueId = :queueId LIMIT 1")
    suspend fun getQueueState(queueId: String = DEFAULT_QUEUE_ID): PlaybackQueueEntity?

    @Query("SELECT * FROM playback_queue_items WHERE queueId = :queueId ORDER BY position ASC")
    suspend fun getQueueItems(queueId: String = DEFAULT_QUEUE_ID): List<PlaybackQueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueueState(state: PlaybackQueueEntity)

    @Query("DELETE FROM playback_queue_items WHERE queueId = :queueId")
    suspend fun deleteQueueItems(queueId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItems(items: List<PlaybackQueueItemEntity>)

    @Transaction
    suspend fun saveQueueSnapshot(state: PlaybackQueueEntity, trackIds: List<String>) {
        upsertQueueState(state)
        deleteQueueItems(state.queueId)
        if (trackIds.isNotEmpty()) {
            val items = trackIds.mapIndexed { index, trackId ->
                PlaybackQueueItemEntity(
                    queueId = state.queueId,
                    position = index,
                    trackId = trackId
                )
            }
            insertQueueItems(items)
        }
    }

    // Offline downloaded tracks
    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    fun observeAllDownloads(): Flow<List<DownloadedTrackEntity>>

    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    suspend fun getAllDownloads(): List<DownloadedTrackEntity>

    @Query("SELECT * FROM downloaded_tracks WHERE trackId = :trackId LIMIT 1")
    suspend fun getDownloadByTrackId(trackId: String): DownloadedTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(entity: DownloadedTrackEntity)

    @Query("DELETE FROM downloaded_tracks WHERE trackId = :trackId")
    suspend fun deleteDownload(trackId: String)

    @Query("DELETE FROM downloaded_tracks")
    suspend fun deleteAllDownloads()

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM downloaded_tracks")
    suspend fun getTotalDownloadedBytes(): Long

    @Query("DELETE FROM remote_tracks WHERE trackId NOT IN (SELECT trackId FROM collection_tracks) AND trackId NOT IN (SELECT trackId FROM downloaded_tracks)")
    suspend fun clearUnreferencedKeepingDownloads()

    companion object {
        const val DEFAULT_QUEUE_ID = "primary_queue"
    }
}
