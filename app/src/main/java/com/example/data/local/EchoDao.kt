package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface EchoDao {

    @Query("SELECT COUNT(*) FROM listening_sessions")
    fun observeSessionCount(): Flow<Int>

    @Query("SELECT MAX(endedAt) FROM listening_sessions")
    fun observeLastActivityTimestamp(): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ListeningSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<ListeningSegmentEntity>)

    @Query("DELETE FROM listening_segments WHERE sessionId = :sessionId")
    suspend fun deleteSegmentsForSession(sessionId: String)

    @Transaction
    suspend fun saveSessionSnapshot(
        session: ListeningSessionEntity,
        segments: List<ListeningSegmentEntity>
    ) {
        upsertSession(session)
        deleteSegmentsForSession(session.sessionId)
        if (segments.isNotEmpty()) {
            insertSegments(segments)
        }
    }

    @Query("SELECT * FROM listening_sessions WHERE endedAt >= :fromMs ORDER BY startedAt DESC")
    suspend fun getSessionsSince(fromMs: Long): List<ListeningSessionEntity>

    @Query("SELECT * FROM listening_sessions ORDER BY startedAt DESC")
    suspend fun getAllSessionsSnapshot(): List<ListeningSessionEntity>

    @Query("SELECT * FROM listening_sessions WHERE qualifiedPlay = 1 AND qualifiedAt >= :fromMs")
    suspend fun getQualifiedSessionsSince(fromMs: Long): List<ListeningSessionEntity>

    @Query("SELECT * FROM listening_sessions WHERE qualifiedPlay = 1")
    suspend fun getAllQualifiedSessions(): List<ListeningSessionEntity>

    @Query("SELECT * FROM listening_segments WHERE endedAt >= :fromMs ORDER BY startedAt ASC")
    suspend fun getSegmentsSince(fromMs: Long): List<ListeningSegmentEntity>

    @Query("SELECT * FROM listening_segments ORDER BY startedAt ASC")
    suspend fun getAllSegmentsSnapshot(): List<ListeningSegmentEntity>

    @Query(
        """
        SELECT * FROM listening_sessions
        WHERE activeListeningMs > 0
        ORDER BY startedAt DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getHistoryPage(limit: Int, offset: Int): List<ListeningSessionEntity>

    @Query("DELETE FROM listening_sessions")
    suspend fun clearAllSessions()

    @Query("DELETE FROM listening_segments")
    suspend fun clearAllSegments()

    @Transaction
    suspend fun clearListeningHistory() {
        clearAllSegments()
        clearAllSessions()
    }
}
