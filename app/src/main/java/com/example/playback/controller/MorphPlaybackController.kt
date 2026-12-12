package com.example.playback.controller

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.settings.SettingsDataStore
import com.example.data.settings.StoredPlaybackPrefs
import com.example.domain.models.PlaybackState
import com.example.domain.models.RepeatMode
import com.example.domain.models.ShuffleMode
import com.example.domain.models.Song
import com.example.playback.queue.MagicShuffleEngine
import com.example.playback.service.MorphPlaybackService
import com.example.playback.visualizer.AudioSpectrumBus
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class MorphPlaybackController(
    private val context: Context,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null

    private var baseLibrary: List<Song> = emptyList()
    private var favoriteIds: Set<String> = emptySet()
    private var favoritesOnlyMode: Boolean = false
    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private var initialPrefsLoaded = false
    private var cachedInitialPrefs: StoredPlaybackPrefs? = null
    private var hasRestoredPlaybackMemory = false
    private var isApplyingQueueToPlayer = false

    private var pendingRestoreSongId: String? = null
    private var pendingRestorePositionMs: Long = 0L

    private var lastPersistedSongId: String? = null
    private var lastPersistedPositionMs: Long = -1L
    private var lastPersistedShuffleMode: ShuffleMode? = null
    private var lastPersistedRepeatMode: RepeatMode? = null
    private var lastPeriodicPersistElapsedMs: Long = 0L

    // Live dynamic Magic Shuffle runtime state (never alters visible carousel queue order)
    private val magicHistory = ArrayDeque<Song>()
    private val magicPlayedInCycle = LinkedHashSet<String>()
    private val magicRecentArtists = ArrayDeque<String>()
    private val magicRecentAlbums = ArrayDeque<String>()
    private var currentMagicActiveId: String? = null
    private var magicUpcomingSong: Song? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                pendingRestoreSongId = null
                pendingRestorePositionMs = 0L
            }
            _playbackState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startProgressLoop()
            } else {
                stopProgressLoop()
                AudioSpectrumBus.clear()
                if (!isApplyingQueueToPlayer) {
                    syncStateFromPlayer()
                    persistCurrentState()
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (isApplyingQueueToPlayer) return
            if (_playbackState.value.shuffleMode == ShuffleMode.MAGIC_SHUFFLE) {
                handleMagicTransitionIfNeeded(mediaItem?.mediaId)
            }
            syncStateFromPlayer()
            persistCurrentState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!isApplyingQueueToPlayer) {
                syncStateFromPlayer()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playbackState.update { it.copy(repeatMode = mapFromMedia3Repeat(repeatMode)) }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, MorphPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val controller = future.get()
                mediaController = controller
                controller.addListener(playerListener)
                _playbackState.update { it.copy(isConnected = true) }
                scope.launch {
                    applyInitialPrefsAndQueue(controller)
                }
            } catch (_: Exception) {
                _playbackState.update { it.copy(isConnected = false) }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private suspend fun ensureInitialPrefsLoaded(): StoredPlaybackPrefs {
        val cached = cachedInitialPrefs
        if (initialPrefsLoaded && cached != null) return cached

        val prefs = settingsDataStore.playbackPrefs.first()
        val favs = settingsDataStore.favoriteSongIds.first()
        cachedInitialPrefs = prefs
        favoriteIds = favs
        favoritesOnlyMode = prefs.favoritesOnlyMode
        initialPrefsLoaded = true

        _playbackState.update {
            it.copy(
                shuffleMode = prefs.shuffleMode,
                repeatMode = prefs.repeatMode,
                favoritesOnlyMode = prefs.favoritesOnlyMode
            )
        }
        mediaController?.repeatMode = mapToMedia3Repeat(prefs.repeatMode)
        return prefs
    }

    private suspend fun applyInitialPrefsAndQueue(controller: MediaController) {
        val prefs = ensureInitialPrefsLoaded()
        controller.repeatMode = mapToMedia3Repeat(prefs.repeatMode)

        val existingMediaId = controller.takeIf { it.mediaItemCount > 0 }?.currentMediaItem?.mediaId
        if (baseLibrary.isNotEmpty()) {
            val pool = activeLibraryPool()
            if (existingMediaId != null) {
                rebuildQueue(
                    library = pool,
                    shuffleMode = _playbackState.value.shuffleMode,
                    anchorSongId = existingMediaId,
                    startPositionMs = controller.currentPosition.coerceAtLeast(0L),
                    autoPlay = controller.isPlaying
                )
                hasRestoredPlaybackMemory = pool.isNotEmpty()
            } else if (!hasRestoredPlaybackMemory) {
                rebuildQueue(
                    library = pool,
                    shuffleMode = prefs.shuffleMode,
                    anchorSongId = prefs.lastPlayedSongId,
                    startPositionMs = prefs.lastPositionMs,
                    autoPlay = false
                )
                hasRestoredPlaybackMemory = pool.isNotEmpty()
            } else {
                syncStateFromPlayer()
            }
        } else {
            syncStateFromPlayer()
        }
    }

    fun updateLibrary(songs: List<Song>) {
        baseLibrary = songs
        scope.launch {
            val prefs = ensureInitialPrefsLoaded()
            val pool = activeLibraryPool()
            val controller = mediaController
            val livePlayingId = controller?.takeIf { it.mediaItemCount > 0 }?.currentMediaItem?.mediaId

            if (!hasRestoredPlaybackMemory) {
                if (livePlayingId != null) {
                    rebuildQueue(
                        library = pool,
                        shuffleMode = _playbackState.value.shuffleMode,
                        anchorSongId = livePlayingId,
                        startPositionMs = controller.currentPosition.coerceAtLeast(0L),
                        autoPlay = controller.isPlaying
                    )
                } else {
                    rebuildQueue(
                        library = pool,
                        shuffleMode = prefs.shuffleMode,
                        anchorSongId = prefs.lastPlayedSongId,
                        startPositionMs = prefs.lastPositionMs,
                        autoPlay = false
                    )
                }
                if (pool.isNotEmpty()) {
                    hasRestoredPlaybackMemory = true
                }
            } else {
                val currentSongId = _playbackState.value.currentSong?.id ?: livePlayingId
                val resumePos = when {
                    livePlayingId != null && controller != null -> controller.currentPosition.coerceAtLeast(0L)
                    pendingRestoreSongId != null && pendingRestoreSongId == currentSongId -> pendingRestorePositionMs
                    else -> _playbackState.value.positionMs
                }
                rebuildQueue(
                    library = pool,
                    shuffleMode = _playbackState.value.shuffleMode,
                    anchorSongId = currentSongId,
                    startPositionMs = resumePos,
                    autoPlay = controller?.isPlaying == true
                )
            }
        }
    }

    fun updateFavoriteIds(ids: Set<String>) {
        if (favoriteIds == ids) return
        favoriteIds = ids
        if (!favoritesOnlyMode || baseLibrary.isEmpty()) return

        val pool = activeLibraryPool()
        if (!hasRestoredPlaybackMemory) {
            val prefs = cachedInitialPrefs
            if (prefs != null) {
                rebuildQueue(
                    library = pool,
                    shuffleMode = prefs.shuffleMode,
                    anchorSongId = prefs.lastPlayedSongId,
                    startPositionMs = prefs.lastPositionMs,
                    autoPlay = false
                )
                if (pool.isNotEmpty()) hasRestoredPlaybackMemory = true
                return
            }
        }

        val currentSongId = _playbackState.value.currentSong?.id
        val stillInPool = currentSongId != null && currentSongId in ids
        val currentPos = if (stillInPool) mediaController?.currentPosition ?: _playbackState.value.positionMs else 0L
        val wasPlaying = stillInPool && mediaController?.isPlaying == true
        rebuildQueue(
            library = pool,
            shuffleMode = _playbackState.value.shuffleMode,
            anchorSongId = if (stillInPool) currentSongId else null,
            startPositionMs = currentPos,
            autoPlay = wasPlaying
        )
    }

    fun setFavoritesOnlyMode(enabled: Boolean, fallbackAnchorSongId: String? = null) {
        favoritesOnlyMode = enabled
        _playbackState.update { it.copy(favoritesOnlyMode = enabled) }
        val pool = activeLibraryPool()
        val currentSongId = _playbackState.value.currentSong?.id ?: fallbackAnchorSongId
        val keepPlayingPosition = currentSongId != null && pool.any { it.id == currentSongId }
        val currentPos = if (keepPlayingPosition) mediaController?.currentPosition ?: _playbackState.value.positionMs else 0L
        val wasPlaying = mediaController?.isPlaying == true && pool.isNotEmpty()
        rebuildQueue(
            library = pool,
            shuffleMode = _playbackState.value.shuffleMode,
            anchorSongId = if (keepPlayingPosition) currentSongId else pool.firstOrNull()?.id,
            startPositionMs = currentPos,
            autoPlay = wasPlaying
        )
    }

    private fun activeLibraryPool(): List<Song> {
        return if (favoritesOnlyMode) {
            baseLibrary.filter { it.id in favoriteIds }
        } else {
            baseLibrary
        }
    }

    private fun rebuildQueue(
        library: List<Song>,
        shuffleMode: ShuffleMode,
        anchorSongId: String?,
        startPositionMs: Long,
        autoPlay: Boolean
    ) {
        if (library.isEmpty()) {
            _queue.value = emptyList()
            resetMagicTracking()
            pendingRestoreSongId = null
            pendingRestorePositionMs = 0L
            isApplyingQueueToPlayer = true
            try {
                mediaController?.clearMediaItems()
            } finally {
                isApplyingQueueToPlayer = false
            }
            _playbackState.update {
                it.copy(currentSong = null, currentQueueIndex = -1, positionMs = 0L, durationMs = 0L, isPlaying = false)
            }
            return
        }

        val orderedQueue = when (shuffleMode) {
            ShuffleMode.OFF -> library
            ShuffleMode.SHUFFLE -> {
                val anchor = library.firstOrNull { it.id == anchorSongId }
                val remaining = library.filter { it.id != anchor?.id }.shuffled()
                if (anchor != null) listOf(anchor) + remaining else remaining
            }
            // Magic Shuffle keeps the natural carousel/list order untouched and picks tracks dynamically while playing
            ShuffleMode.MAGIC_SHUFFLE -> library
        }

        _queue.value = orderedQueue
        val controller = mediaController
        val playingId = controller?.takeIf { it.mediaItemCount > 0 }?.currentMediaItem?.mediaId
        val wasPlaying = controller?.isPlaying == true

        val resolvedId = playingId ?: anchorSongId
        val targetIndex = orderedQueue.indexOfFirst { it.id == resolvedId }.coerceAtLeast(0)
        val targetSong = orderedQueue.getOrNull(targetIndex)

        val effectiveStartPos = if (playingId != null && targetSong?.id == playingId && controller != null) {
            controller.currentPosition.coerceAtLeast(0L)
        } else {
            val dur = targetSong?.durationMs ?: 0L
            if (dur > 0L && startPositionMs >= dur - 1500L) 0L else startPositionMs.coerceAtLeast(0L)
        }

        if (!autoPlay && !wasPlaying && targetSong != null) {
            pendingRestoreSongId = targetSong.id
            pendingRestorePositionMs = effectiveStartPos
        } else {
            pendingRestoreSongId = null
            pendingRestorePositionMs = 0L
        }

        if (controller == null) {
            _playbackState.update {
                it.copy(
                    currentSong = targetSong,
                    currentQueueIndex = targetIndex,
                    positionMs = effectiveStartPos,
                    durationMs = targetSong?.durationMs ?: 0L
                )
            }
            return
        }

        isApplyingQueueToPlayer = true
        try {
            if (shuffleMode == ShuffleMode.MAGIC_SHUFFLE) {
                val poolIds = orderedQueue.mapTo(HashSet(orderedQueue.size)) { it.id }
                val retainedHistory = magicHistory.filter { it.id in poolIds }
                magicHistory.clear()
                magicHistory.addAll(retainedHistory)
                magicPlayedInCycle.retainAll(poolIds)

                if (targetSong != null) {
                    markMagicSongPlayed(targetSong, orderedQueue)
                }
                val upcoming = pickNextMagicSong(orderedQueue, targetSong)
                magicUpcomingSong = upcoming

                if (playingId != null && targetSong?.id == playingId && controller.mediaItemCount > 0) {
                    val currentIdx = controller.currentMediaItemIndex
                    if (currentIdx + 1 < controller.mediaItemCount) {
                        controller.removeMediaItems(currentIdx + 1, controller.mediaItemCount)
                    }
                    if (currentIdx > 0) {
                        controller.removeMediaItems(0, currentIdx)
                    }
                    upcoming?.let { controller.addMediaItem(songToMediaItem(it)) }
                    if (wasPlaying || autoPlay) controller.play()
                } else {
                    val items = listOfNotNull(targetSong, upcoming).map { songToMediaItem(it) }
                    controller.setMediaItems(items, 0, effectiveStartPos)
                    controller.prepare()
                    if (autoPlay) controller.play()
                }
            } else {
                resetMagicTracking()
                val mediaItems = orderedQueue.map { songToMediaItem(it) }
                if (playingId != null && targetSong?.id == playingId && controller.mediaItemCount > 0) {
                    val currentIdx = controller.currentMediaItemIndex
                    if (currentIdx + 1 < controller.mediaItemCount) {
                        controller.removeMediaItems(currentIdx + 1, controller.mediaItemCount)
                    }
                    if (currentIdx > 0) {
                        controller.removeMediaItems(0, currentIdx)
                    }
                    if (targetIndex > 0) {
                        controller.addMediaItems(0, mediaItems.subList(0, targetIndex))
                    }
                    if (targetIndex + 1 < mediaItems.size) {
                        controller.addMediaItems(mediaItems.subList(targetIndex + 1, mediaItems.size))
                    }
                    if (wasPlaying || autoPlay) controller.play()
                } else {
                    controller.setMediaItems(mediaItems, targetIndex, effectiveStartPos)
                    controller.prepare()
                    if (autoPlay) controller.play()
                }
            }
        } finally {
            isApplyingQueueToPlayer = false
        }
        syncStateFromPlayer()
    }

    fun playSongAt(index: Int) {
        val currentQueue = _queue.value
        if (index !in currentQueue.indices) return
        val controller = mediaController ?: return
        val tappedSong = currentQueue[index]

        pendingRestoreSongId = null
        pendingRestorePositionMs = 0L

        if (_playbackState.value.shuffleMode == ShuffleMode.MAGIC_SHUFFLE) {
            val prevSong = _playbackState.value.currentSong
            if (prevSong != null && prevSong.id != tappedSong.id) {
                pushMagicHistory(prevSong)
            }
            markMagicSongPlayed(tappedSong, currentQueue)
            val upcoming = pickNextMagicSong(currentQueue, tappedSong)
            magicUpcomingSong = upcoming

            isApplyingQueueToPlayer = true
            try {
                val items = listOfNotNull(tappedSong, upcoming).map { songToMediaItem(it) }
                controller.setMediaItems(items, 0, 0L)
                controller.prepare()
                controller.play()
            } finally {
                isApplyingQueueToPlayer = false
            }
            syncStateFromPlayer()
            persistCurrentState()
            return
        }

        if (controller.mediaItemCount != currentQueue.size) {
            isApplyingQueueToPlayer = true
            try {
                controller.setMediaItems(currentQueue.map { songToMediaItem(it) }, index, 0L)
                controller.prepare()
                controller.play()
            } finally {
                isApplyingQueueToPlayer = false
            }
        } else {
            controller.seekTo(index, 0L)
            controller.play()
        }
        syncStateFromPlayer()
        persistCurrentState()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (_queue.value.isEmpty()) return
        if (controller.mediaItemCount == 0) {
            playSongAt(0)
            return
        }
        if (controller.isPlaying) {
            controller.pause()
        } else {
            val currentMediaId = controller.currentMediaItem?.mediaId
            if (pendingRestoreSongId == currentMediaId && pendingRestorePositionMs > 0L && controller.currentPosition < 500L) {
                controller.seekTo(pendingRestorePositionMs)
            }
            pendingRestoreSongId = null
            pendingRestorePositionMs = 0L
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0, 0L)
            }
            controller.play()
        }
        syncStateFromPlayer()
    }

    fun skipNext() {
        val controller = mediaController ?: return
        val currentQueue = _queue.value
        if (currentQueue.isEmpty()) return

        pendingRestoreSongId = null
        pendingRestorePositionMs = 0L

        if (_playbackState.value.shuffleMode == ShuffleMode.MAGIC_SHUFFLE) {
            if (controller.hasNextMediaItem()) {
                val nextMediaId = controller.getMediaItemAt(controller.currentMediaItemIndex + 1).mediaId
                controller.seekToNextMediaItem()
                controller.play()
                handleMagicTransitionIfNeeded(nextMediaId)
            } else {
                val currentSong = _playbackState.value.currentSong
                val nextRandom = pickNextMagicSong(currentQueue, currentSong) ?: currentQueue.first()
                if (currentSong != null && currentSong.id != nextRandom.id) {
                    pushMagicHistory(currentSong)
                }
                markMagicSongPlayed(nextRandom, currentQueue)
                val afterNext = pickNextMagicSong(currentQueue, nextRandom)
                magicUpcomingSong = afterNext

                isApplyingQueueToPlayer = true
                try {
                    val items = listOfNotNull(nextRandom, afterNext).map { songToMediaItem(it) }
                    controller.setMediaItems(items, 0, 0L)
                    controller.prepare()
                    controller.play()
                } finally {
                    isApplyingQueueToPlayer = false
                }
            }
            syncStateFromPlayer()
            persistCurrentState()
            return
        }

        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else {
            controller.seekTo(0, 0L)
        }
        controller.play()
        syncStateFromPlayer()
        persistCurrentState()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        val currentQueue = _queue.value
        if (currentQueue.isEmpty()) return

        pendingRestoreSongId = null
        pendingRestorePositionMs = 0L

        if (controller.currentPosition > 3500L) {
            controller.seekTo(0L)
            controller.play()
            syncStateFromPlayer()
            persistCurrentState()
            return
        }

        if (_playbackState.value.shuffleMode == ShuffleMode.MAGIC_SHUFFLE) {
            val prevSong = if (magicHistory.isNotEmpty()) magicHistory.removeLast() else null
            if (prevSong != null) {
                val currSong = _playbackState.value.currentSong
                val upcoming = if (currSong != null && currSong.id != prevSong.id) {
                    currSong
                } else {
                    pickNextMagicSong(currentQueue, prevSong)
                }
                currentMagicActiveId = prevSong.id
                magicUpcomingSong = upcoming
                magicPlayedInCycle.add(prevSong.id)

                isApplyingQueueToPlayer = true
                try {
                    val items = listOfNotNull(prevSong, upcoming).map { songToMediaItem(it) }
                    controller.setMediaItems(items, 0, 0L)
                    controller.prepare()
                    controller.play()
                } finally {
                    isApplyingQueueToPlayer = false
                }
            } else {
                controller.seekTo(0L)
                controller.play()
            }
            syncStateFromPlayer()
            persistCurrentState()
            return
        }

        if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(currentQueue.lastIndex, 0L)
        }
        controller.play()
        syncStateFromPlayer()
        persistCurrentState()
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        pendingRestoreSongId = null
        pendingRestorePositionMs = 0L
        val clamped = positionMs.coerceIn(0L, _playbackState.value.durationMs.coerceAtLeast(1L))
        controller.seekTo(clamped)
        _playbackState.update { it.copy(positionMs = clamped) }
        persistCurrentState()
    }

    fun toggleShuffle(includeMagicShuffle: Boolean = true, fallbackAnchorSongId: String? = null) {
        val nextMode = when (_playbackState.value.shuffleMode) {
            ShuffleMode.OFF -> ShuffleMode.SHUFFLE
            ShuffleMode.SHUFFLE -> if (includeMagicShuffle) ShuffleMode.MAGIC_SHUFFLE else ShuffleMode.OFF
            ShuffleMode.MAGIC_SHUFFLE -> ShuffleMode.OFF
        }
        setShuffleMode(nextMode, fallbackAnchorSongId)
    }

    fun setShuffleMode(mode: ShuffleMode, fallbackAnchorSongId: String? = null) {
        _playbackState.update { it.copy(shuffleMode = mode) }
        val currentSongId = _playbackState.value.currentSong?.id ?: fallbackAnchorSongId
        val currentPos = if (_playbackState.value.currentSong != null) {
            mediaController?.currentPosition ?: _playbackState.value.positionMs
        } else {
            0L
        }
        val wasPlaying = mediaController?.isPlaying == true
        rebuildQueue(
            library = activeLibraryPool(),
            shuffleMode = mode,
            anchorSongId = currentSongId,
            startPositionMs = currentPos,
            autoPlay = wasPlaying
        )
        persistCurrentState()
    }

    fun cycleRepeatMode() {
        val next = when (_playbackState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _playbackState.update { it.copy(repeatMode = next) }
        mediaController?.repeatMode = mapToMedia3Repeat(next)
        persistCurrentState()
    }

    private fun handleMagicTransitionIfNeeded(newMediaId: String?) {
        if (newMediaId == null || newMediaId == currentMagicActiveId) return
        val pool = _queue.value
        val newSong = pool.firstOrNull { it.id == newMediaId } ?: return
        val prevSong = currentMagicActiveId?.let { prevId -> pool.firstOrNull { it.id == prevId } }
        if (prevSong != null && prevSong.id != newSong.id) {
            pushMagicHistory(prevSong)
        }
        markMagicSongPlayed(newSong, pool)
        val afterNext = pickNextMagicSong(pool, newSong)
        magicUpcomingSong = afterNext

        val controller = mediaController ?: return
        isApplyingQueueToPlayer = true
        try {
            val currentIdx = controller.currentMediaItemIndex
            if (currentIdx + 1 < controller.mediaItemCount) {
                controller.removeMediaItems(currentIdx + 1, controller.mediaItemCount)
            }
            if (currentIdx > 0) {
                controller.removeMediaItems(0, currentIdx)
            }
            afterNext?.let { controller.addMediaItem(songToMediaItem(it)) }
        } finally {
            isApplyingQueueToPlayer = false
        }
    }

    private fun markMagicSongPlayed(song: Song, pool: List<Song>) {
        currentMagicActiveId = song.id
        magicPlayedInCycle.add(song.id)
        if (pool.size > 1 && magicPlayedInCycle.size >= pool.size) {
            magicPlayedInCycle.clear()
            magicPlayedInCycle.add(song.id)
        }
        MagicShuffleEngine.recordHistory(song, magicRecentArtists, magicRecentAlbums)
    }

    private fun pickNextMagicSong(pool: List<Song>, currentSong: Song?): Song? {
        return MagicShuffleEngine.pickNext(
            library = pool,
            currentSong = currentSong,
            playedSongIds = magicPlayedInCycle,
            recentArtists = magicRecentArtists,
            recentAlbums = magicRecentAlbums
        )
    }

    private fun pushMagicHistory(song: Song) {
        if (magicHistory.lastOrNull()?.id == song.id) return
        magicHistory.addLast(song)
        while (magicHistory.size > 50) {
            magicHistory.removeFirst()
        }
    }

    private fun resetMagicTracking() {
        magicHistory.clear()
        magicPlayedInCycle.clear()
        magicRecentArtists.clear()
        magicRecentAlbums.clear()
        currentMagicActiveId = null
        magicUpcomingSong = null
    }

    private fun syncStateFromPlayer() {
        val controller = mediaController ?: return
        val currentQueue = _queue.value
        val playingMediaId = controller.currentMediaItem?.mediaId
        val idx = if (playingMediaId != null) {
            currentQueue.indexOfFirst { it.id == playingMediaId }
        } else {
            controller.currentMediaItemIndex.takeIf { it in currentQueue.indices } ?: -1
        }
        val song = currentQueue.getOrNull(idx)
        val rawDuration = controller.duration
        val duration = if (rawDuration > 0L) rawDuration else (song?.durationMs ?: 0L)
        val rawPosition = controller.currentPosition.coerceAtLeast(0L)
        val effectivePosition = if (
            pendingRestoreSongId != null &&
            pendingRestoreSongId == song?.id &&
            pendingRestorePositionMs > 0L &&
            !controller.isPlaying &&
            rawPosition == 0L
        ) {
            pendingRestorePositionMs
        } else {
            rawPosition
        }
        _playbackState.update {
            it.copy(
                currentSong = song,
                currentQueueIndex = idx,
                isPlaying = controller.isPlaying,
                positionMs = effectivePosition,
                durationMs = duration.coerceAtLeast(0L)
            )
        }
        if (controller.isPlaying) startProgressLoop()
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        lastPeriodicPersistElapsedMs = SystemClock.elapsedRealtime()
        progressJob = scope.launch {
            while (true) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val rawDuration = controller.duration
                    val songDur = _playbackState.value.currentSong?.durationMs ?: 0L
                    val dur = if (rawDuration > 0L) rawDuration else songDur
                    _playbackState.update {
                        it.copy(
                            positionMs = controller.currentPosition.coerceAtLeast(0L),
                            durationMs = dur.coerceAtLeast(0L)
                        )
                    }
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastPeriodicPersistElapsedMs >= 2000L) {
                        lastPeriodicPersistElapsedMs = now
                        persistCurrentState()
                    }
                }
                delay(120L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    fun persistMemoryNow() {
        val controller = mediaController
        val state = _playbackState.value
        val currentSongId = state.currentSong?.id
        if (controller != null && currentSongId != null) {
            val rawPos = controller.currentPosition.coerceAtLeast(0L)
            val posToSave = if (
                pendingRestoreSongId == currentSongId &&
                pendingRestorePositionMs > 0L &&
                !controller.isPlaying &&
                rawPos == 0L
            ) {
                pendingRestorePositionMs
            } else {
                rawPos
            }
            _playbackState.update { it.copy(positionMs = posToSave) }
        }
        persistCurrentState()
    }

    private fun persistCurrentState() {
        val state = _playbackState.value
        val songId = state.currentSong?.id
        val posMs = state.positionMs.coerceAtLeast(0L)
        if (
            songId == lastPersistedSongId &&
            posMs == lastPersistedPositionMs &&
            state.shuffleMode == lastPersistedShuffleMode &&
            state.repeatMode == lastPersistedRepeatMode
        ) {
            return
        }
        lastPersistedSongId = songId
        lastPersistedPositionMs = posMs
        lastPersistedShuffleMode = state.shuffleMode
        lastPersistedRepeatMode = state.repeatMode

        scope.launch(Dispatchers.IO) {
            settingsDataStore.savePlaybackState(
                songId = songId,
                positionMs = posMs,
                shuffleMode = state.shuffleMode,
                repeatMode = state.repeatMode
            )
        }
    }

    fun release() {
        stopProgressLoop()
        persistMemoryNow()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    private fun songToMediaItem(song: Song): MediaItem {
        val artworkUri = song.artworkPath?.let { Uri.fromFile(File(it)) }
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setArtworkUri(artworkUri)
            .build()
        return MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(Uri.parse(song.contentUri))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun mapToMedia3Repeat(mode: RepeatMode): Int = when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun mapFromMedia3Repeat(mode: Int): RepeatMode = when (mode) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }
}
