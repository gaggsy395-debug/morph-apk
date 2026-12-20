package com.example.playback.tracking

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import com.example.data.echo.EchoTimeCalculator
import com.example.data.local.EchoDao
import com.example.data.local.ListeningSegmentEntity
import com.example.data.local.ListeningSessionEntity
import com.example.data.settings.SettingsDataStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import java.util.UUID

/**
 * Service-level listening tracker for MORPH Echo.
 *
 * Uses [SystemClock.elapsedRealtime] exclusively for active playback duration so
 * paused time, buffering, seeking, and device clock changes never inflate totals.
 * Periodic checkpoints run every 12 seconds ONLY while the player is actively playing.
 *
 * Threading model:
 * - All player callbacks, checkpoint ticks, and mutations to [activeSession] execute
 *   exclusively on [Dispatchers.Main.immediate] to match ExoPlayer's application looper.
 * - Immutable snapshots are persisted on [Dispatchers.IO] behind a [Mutex] with error
 *   handling so database failures never crash playback.
 */
class EchoListeningTracker(
    private val player: Player,
    private val echoDao: EchoDao,
    private val settingsDataStore: SettingsDataStore
) {
    companion object {
        private const val TAG = "EchoListeningTracker"
        const val EXTRA_COLLECTION_ID = "morph_collection_id"
        const val EXTRA_COLLECTION_NAME = "morph_collection_name"
        const val EXTRA_TRACK_DURATION_MS = "morph_track_duration_ms"
        const val EXTRA_PROVIDER_ID = "morph_provider_id"
        const val EXTRA_SOURCE_TYPE = "morph_source_type"
        const val EXTRA_ANALYTICS_ALLOWED = "morph_analytics_allowed"
        private const val CHECKPOINT_INTERVAL_MS = 12_000L
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled Echo tracking coroutine error", throwable)
    }
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val dbWriteMutex = Mutex()
    private var checkpointJob: Job? = null

    @Volatile
    private var trackingEnabled: Boolean = true

    @Volatile
    private var isReleased: Boolean = false

    private var activeSession: MutableSession? = null
    private var currentSpeed: Float = 1f

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isReleased) return
            if (isPlaying) {
                startOrResumeActiveSlice()
            } else {
                val reason = when (player.playbackState) {
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_ENDED -> "ENDED"
                    Player.STATE_IDLE -> "STOPPED"
                    else -> "PAUSED"
                }
                pauseActiveSlice(reason)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (isReleased) return
            when (playbackState) {
                Player.STATE_BUFFERING -> pauseActiveSlice("BUFFERING")
                Player.STATE_ENDED -> finalizeCurrentSession("COMPLETED")
                Player.STATE_IDLE -> finalizeCurrentSession("STOPPED")
                Player.STATE_READY -> if (player.isPlaying) startOrResumeActiveSlice()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (isReleased) return
            val termReason = when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "REPEAT"
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "AUTO_NEXT"
                else -> "TRANSITION"
            }
            finalizeCurrentSession(termReason)
            if (mediaItem != null && player.isPlaying) {
                startNewSessionFor(mediaItem)
                startOrResumeActiveSlice()
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (isReleased) return
            val session = activeSession ?: return
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                // Capture elapsed time strictly before the seek jump; never count skipped media!
                val wasPlaying = session.sliceStartElapsedMs != null
                if (wasPlaying) {
                    accumulateCurrentSliceAndFlush("SEEK")
                }
                // Deliberate restart to near-beginning of the same track starts a new occurrence
                if (
                    oldPosition.mediaItem?.mediaId == newPosition.mediaItem?.mediaId &&
                    oldPosition.positionMs > 5_000L &&
                    newPosition.positionMs <= 1_000L
                ) {
                    finalizeCurrentSession("RESTART")
                    newPosition.mediaItem?.let {
                        if (player.isPlaying) {
                            startNewSessionFor(it)
                            startOrResumeActiveSlice()
                        }
                    }
                } else if (wasPlaying && player.isPlaying) {
                    session.sliceStartElapsedMs = SystemClock.elapsedRealtime()
                    session.sliceStartWallMs = System.currentTimeMillis()
                    ensureCheckpointLoop()
                }
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            if (isReleased) return
            val session = activeSession
            if (session != null && session.sliceStartElapsedMs != null) {
                commitSliceDelta(session)
                session.sliceStartElapsedMs = SystemClock.elapsedRealtime()
                session.sliceStartWallMs = System.currentTimeMillis()
            }
            currentSpeed = playbackParameters.speed.takeIf { it.isFinite() }?.coerceIn(0.25f, 4.0f) ?: 1f
        }

        override fun onPlayerError(error: PlaybackException) {
            if (isReleased) return
            finalizeCurrentSession("ERROR")
        }
    }

    init {
        currentSpeed = player.playbackParameters.speed.takeIf { it.isFinite() }?.coerceIn(0.25f, 4.0f) ?: 1f
        mainScope.launch {
            try {
                settingsDataStore.echoPrefs
                    .map { it.trackingEnabled }
                    .distinctUntilChanged()
                    .collect { enabled ->
                        if (isReleased) return@collect
                        val changedToDisabled = trackingEnabled && !enabled
                        trackingEnabled = enabled
                        if (changedToDisabled) {
                            finalizeCurrentSession("TRACKING_DISABLED")
                        }
                    }
            } catch (e: Exception) {
                Log.e(TAG, "Failed observing echoPrefs", e)
            }
        }
        player.addListener(listener)
    }

    private fun startNewSessionFor(mediaItem: MediaItem) {
        if (!trackingEnabled) return
        val metadata = mediaItem.mediaMetadata
        val extras = metadata.extras
        val analyticsAllowed = extras?.getBoolean(EXTRA_ANALYTICS_ALLOWED, true) ?: true
        if (!analyticsAllowed) {
            activeSession = null
            return
        }
        val collectionId = extras?.getString(EXTRA_COLLECTION_ID)?.takeIf { it.isNotBlank() }
        val collectionName = extras?.getString(EXTRA_COLLECTION_NAME)?.takeIf { it.isNotBlank() }
        val providerId = extras?.getString(EXTRA_PROVIDER_ID)?.takeIf { it.isNotBlank() } ?: "local"
        val sourceType = extras?.getString(EXTRA_SOURCE_TYPE)?.takeIf { it.isNotBlank() } ?: "local"
        val extraDur = extras?.getLong(EXTRA_TRACK_DURATION_MS, 0L) ?: 0L
        val playerDur = player.duration.takeIf { it > 0L } ?: 0L
        val durationMs = if (playerDur > 0L) playerDur else extraDur
        val nowWall = System.currentTimeMillis()

        activeSession = MutableSession(
            sessionId = UUID.randomUUID().toString(),
            trackId = mediaItem.mediaId,
            collectionId = collectionId,
            title = metadata.title?.toString()?.ifBlank { "Unknown Track" } ?: "Unknown Track",
            artist = metadata.artist?.toString()?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
            album = metadata.albumTitle?.toString().orEmpty(),
            collectionName = collectionName,
            providerId = providerId,
            sourceType = sourceType,
            trackDurationMs = durationMs.coerceAtLeast(0L),
            startedAtWallMs = nowWall,
            lastEndedAtWallMs = nowWall
        )
    }

    private fun startOrResumeActiveSlice() {
        if (!trackingEnabled) return
        val mediaItem = player.currentMediaItem ?: return
        val current = activeSession
        if (current == null || current.trackId != mediaItem.mediaId) {
            finalizeCurrentSession("TRANSITION")
            startNewSessionFor(mediaItem)
        }
        val session = activeSession ?: return
        if (session.trackDurationMs <= 0L && player.duration > 0L) {
            session.trackDurationMs = player.duration
        }
        if (session.sliceStartElapsedMs == null) {
            session.sliceStartElapsedMs = SystemClock.elapsedRealtime()
            session.sliceStartWallMs = System.currentTimeMillis()
            session.terminationReason = "PLAYING"
        }
        ensureCheckpointLoop()
    }

    private fun pauseActiveSlice(reason: String) {
        stopCheckpointLoop()
        val session = activeSession ?: return
        if (session.sliceStartElapsedMs != null) {
            accumulateCurrentSliceAndFlush(reason)
        }
    }

    private fun accumulateCurrentSliceAndFlush(reason: String) {
        val session = activeSession ?: return
        commitSliceDelta(session)
        session.sliceStartElapsedMs = null
        session.sliceStartWallMs = null
        session.terminationReason = reason
        persistSnapshot(session)
    }

    private fun finalizeCurrentSession(reason: String) {
        stopCheckpointLoop()
        val session = activeSession ?: return
        if (session.sliceStartElapsedMs != null) {
            commitSliceDelta(session)
            session.sliceStartElapsedMs = null
            session.sliceStartWallMs = null
        }
        session.terminationReason = reason
        if (session.activeListeningMs >= 500L) {
            persistSnapshot(session)
        }
        activeSession = null
    }

    private fun commitSliceDelta(session: MutableSession) {
        val startElapsed = session.sliceStartElapsedMs ?: return
        val startWall = session.sliceStartWallMs ?: System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val deltaElapsed = (nowElapsed - startElapsed).coerceAtLeast(0L)
        if (deltaElapsed <= 0L) return

        val deltaMedia = (deltaElapsed * currentSpeed).toLong().coerceAtLeast(0L)
        session.activeListeningMs += deltaElapsed
        session.consumedMediaMs += deltaMedia
        val endWall = startWall + deltaElapsed
        session.lastEndedAtWallMs = maxOf(session.lastEndedAtWallMs, endWall)

        if (!session.qualifiedPlay && EchoTimeCalculator.isQualifiedPlay(session.activeListeningMs, session.trackDurationMs)) {
            session.qualifiedPlay = true
            session.qualifiedAtWallMs = System.currentTimeMillis()
        }

        val slices = EchoTimeCalculator.splitSegmentByMidnight(
            startedAtMs = startWall,
            activeListeningMs = deltaElapsed,
            zoneId = ZoneId.systemDefault()
        )
        for (slice in slices) {
            session.segments.add(
                ListeningSegmentEntity(
                    sessionId = session.sessionId,
                    trackId = session.trackId,
                    startedAt = slice.startedAt,
                    endedAt = slice.endedAt,
                    activeListeningMs = slice.activeListeningMs,
                    timeZoneId = slice.timeZoneId
                )
            )
        }
    }

    private fun persistSnapshot(session: MutableSession) {
        if (session.activeListeningMs < 500L) return
        val entity = ListeningSessionEntity(
            sessionId = session.sessionId,
            trackId = session.trackId,
            collectionId = session.collectionId,
            trackTitleSnapshot = session.title,
            artistSnapshot = session.artist,
            albumSnapshot = session.album,
            collectionNameSnapshot = session.collectionName,
            startedAt = session.startedAtWallMs,
            endedAt = session.lastEndedAtWallMs,
            activeListeningMs = session.activeListeningMs,
            consumedMediaMs = session.consumedMediaMs,
            trackDurationMs = session.trackDurationMs,
            qualifiedPlay = session.qualifiedPlay,
            qualifiedAt = session.qualifiedAtWallMs,
            terminationReason = session.terminationReason,
            providerId = session.providerId,
            sourceType = session.sourceType
        )
        val segmentCopy = session.segments.toList()
        ioScope.launch {
            dbWriteMutex.withLock {
                try {
                    echoDao.saveSessionSnapshot(entity, segmentCopy)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed saving Echo listening snapshot", e)
                }
            }
        }
    }

    private fun ensureCheckpointLoop() {
        if (isReleased || checkpointJob?.isActive == true) return
        checkpointJob = mainScope.launch {
            while (!isReleased) {
                delay(CHECKPOINT_INTERVAL_MS)
                val session = activeSession ?: break
                if (isReleased || session.sliceStartElapsedMs == null || !trackingEnabled) break
                commitSliceDelta(session)
                session.sliceStartElapsedMs = SystemClock.elapsedRealtime()
                session.sliceStartWallMs = System.currentTimeMillis()
                persistSnapshot(session)
            }
        }
    }

    private fun stopCheckpointLoop() {
        checkpointJob?.cancel()
        checkpointJob = null
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        player.removeListener(listener)
        stopCheckpointLoop()
        val session = activeSession
        activeSession = null
        mainScope.cancel()
        if (session != null) {
            if (session.sliceStartElapsedMs != null) {
                commitSliceDelta(session)
                session.sliceStartElapsedMs = null
                session.sliceStartWallMs = null
            }
            session.terminationReason = "SERVICE_DESTROYED"
            if (session.activeListeningMs >= 500L) {
                val entity = ListeningSessionEntity(
                    sessionId = session.sessionId,
                    trackId = session.trackId,
                    collectionId = session.collectionId,
                    trackTitleSnapshot = session.title,
                    artistSnapshot = session.artist,
                    albumSnapshot = session.album,
                    collectionNameSnapshot = session.collectionName,
                    startedAt = session.startedAtWallMs,
                    endedAt = session.lastEndedAtWallMs,
                    activeListeningMs = session.activeListeningMs,
                    consumedMediaMs = session.consumedMediaMs,
                    trackDurationMs = session.trackDurationMs,
                    qualifiedPlay = session.qualifiedPlay,
                    qualifiedAt = session.qualifiedAtWallMs,
                    terminationReason = session.terminationReason,
                    providerId = session.providerId,
                    sourceType = session.sourceType
                )
                val segmentCopy = session.segments.toList()
                // Fire best-effort transactional snapshot before shutting down IO scope
                val job = ioScope.launch {
                    dbWriteMutex.withLock {
                        try {
                            echoDao.saveSessionSnapshot(entity, segmentCopy)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed saving final Echo snapshot on release", e)
                        }
                    }
                }
                job.invokeOnCompletion { ioScope.cancel() }
                return
            }
        }
        ioScope.cancel()
    }

    private class MutableSession(
        val sessionId: String,
        val trackId: String,
        val collectionId: String?,
        val title: String,
        val artist: String,
        val album: String,
        val collectionName: String?,
        val providerId: String,
        val sourceType: String,
        var trackDurationMs: Long,
        val startedAtWallMs: Long,
        var lastEndedAtWallMs: Long,
        var activeListeningMs: Long = 0L,
        var consumedMediaMs: Long = 0L,
        var qualifiedPlay: Boolean = false,
        var qualifiedAtWallMs: Long? = null,
        var terminationReason: String = "PLAYING",
        var sliceStartElapsedMs: Long? = null,
        var sliceStartWallMs: Long? = null,
        val segments: MutableList<ListeningSegmentEntity> = mutableListOf()
    )
}
