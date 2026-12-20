package com.example.playback.controller

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.core.security.UrlValidator
import com.example.data.settings.SettingsDataStore
import com.example.data.settings.StoredPlaybackPrefs
import com.example.domain.models.AudioQuality
import com.example.domain.models.PlaybackState
import com.example.domain.models.RepeatMode
import com.example.domain.models.ShuffleMode
import com.example.domain.models.Song
import com.example.playback.queue.MagicShuffleEngine
import com.example.playback.service.MorphPlaybackService
import com.example.playback.tracking.EchoListeningTracker
import com.example.playback.visualizer.AudioSpectrumBus
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineExceptionHandler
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
    private val settingsDataStore: SettingsDataStore,
    private val errorResolver: () -> String? = { null },
    private val onRadioAppendNeeded: ((Song) -> Unit)? = null
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("MorphPlaybackController", "Unhandled playback controller error", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null

    private var baseLibrary: List<Song> = emptyList()
    private var favoriteIds: Set<String> = emptySet()
    private var favoritesOnlyMode: Boolean = false

    // Strictly isolated playback collection context (independent from UI carousel browsing)
    private var activePlaybackCollectionId: String? = null
    private var activePlaybackCollectionName: String? = null
    private var isolatedCollectionSongs: List<Song>? = null
    private var deletedActiveCollectionPreserved = false
    private var pendingMagicNextQueue = ArrayDeque<Song>()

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
            _playbackState.update { it.copy(playbackError = null) }
            syncStateFromPlayer()
            persistCurrentState()
            maybeRequestMoreRadioTracks()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!isApplyingQueueToPlayer) {
                val buffering = playbackState == Player.STATE_BUFFERING
                _playbackState.update {
                    it.copy(
                        isBuffering = buffering,
                        playbackError = if (playbackState == Player.STATE_READY) null else it.playbackError
                    )
                }
                syncStateFromPlayer()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w("MorphPlaybackController", "Playback error: ${error.errorCodeName}", error)
            val currentSong = _playbackState.value.currentSong
            val friendly = errorResolver()?.takeIf { it.isNotBlank() }
                ?: if (currentSong?.isRemote == true) {
                    "Could not stream this track right now. Tap retry."
                } else {
                    "Could not play this audio file."
                }
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = friendly
                )
            }
            AudioSpectrumBus.clear()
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
                favoritesOnlyMode = prefs.favoritesOnlyMode,
                activePlaybackCollectionId = activePlaybackCollectionId ?: prefs.activePlaybackCollectionId,
                activePlaybackCollectionName = activePlaybackCollectionName
            )
        }
        if (activePlaybackCollectionId == null && prefs.activePlaybackCollectionId != null) {
            activePlaybackCollectionId = prefs.activePlaybackCollectionId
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
                    livePlayingId != null -> controller.currentPosition.coerceAtLeast(0L)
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
        val currentPos = if (stillInPool) currentEffectivePositionMs(currentSongId) else 0L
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
        if (enabled) {
            activePlaybackCollectionId = null
            activePlaybackCollectionName = null
            isolatedCollectionSongs = null
            deletedActiveCollectionPreserved = false
            scope.launch(Dispatchers.IO) {
                settingsDataStore.savePlaybackCollectionId(null)
            }
        }
        _playbackState.update {
            it.copy(
                favoritesOnlyMode = enabled,
                activePlaybackCollectionId = activePlaybackCollectionId,
                activePlaybackCollectionName = activePlaybackCollectionName
            )
        }
        val pool = activeLibraryPool()
        val currentSongId = _playbackState.value.currentSong?.id ?: fallbackAnchorSongId
        val keepPlayingPosition = currentSongId != null && pool.any { it.id == currentSongId }
        val currentPos = if (keepPlayingPosition) currentEffectivePositionMs(currentSongId) else 0L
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
        val isolated = isolatedCollectionSongs
        if (isolated != null) {
            return isolated
        }
        return if (favoritesOnlyMode) {
            baseLibrary.filter { it.id in favoriteIds }
        } else {
            baseLibrary
        }
    }

    /**
     * Explicitly starts isolated playback from a user collection or smart collection.
     * Only songs in [songs] can enter the playback queue — never falls back to full library.
     */
    fun playFromCollection(
        collectionId: String?,
        collectionName: String?,
        songs: List<Song>,
        startIndex: Int = 0,
        shuffleOverride: ShuffleMode? = null,
        persistCollectionId: Boolean = true
    ) {
        if (songs.isEmpty()) return
        val clampedStart = startIndex.coerceIn(0, songs.lastIndex)
        val anchorSong = songs[clampedStart]

        activePlaybackCollectionId = collectionId
        activePlaybackCollectionName = collectionName
        isolatedCollectionSongs = if (collectionId == null) null else songs
        deletedActiveCollectionPreserved = false
        favoritesOnlyMode = false
        pendingMagicNextQueue.clear()

        val effectiveShuffle = shuffleOverride ?: _playbackState.value.shuffleMode
        _playbackState.update {
            it.copy(
                shuffleMode = effectiveShuffle,
                favoritesOnlyMode = false,
                activePlaybackCollectionId = collectionId,
                activePlaybackCollectionName = collectionName
            )
        }
        if (persistCollectionId) {
            scope.launch(Dispatchers.IO) {
                settingsDataStore.setFavoritesOnlyMode(false)
                settingsDataStore.savePlaybackCollectionId(collectionId)
            }
        }
        hasRestoredPlaybackMemory = true
        rebuildQueue(
            library = songs,
            shuffleMode = effectiveShuffle,
            anchorSongId = anchorSong.id,
            startPositionMs = 0L,
            autoPlay = true,
            forceRestartTrack = true
        )
        persistCurrentState()
    }

    /**
     * Called when the currently active collection is renamed, reordered, or has tracks added/removed.
     * If the currently playing song was removed, lets it finish cleanly before continuing through
     * the remaining valid collection tracks.
     */
    fun syncActiveCollection(collectionId: String, name: String, updatedSongs: List<Song>) {
        if (activePlaybackCollectionId != collectionId || deletedActiveCollectionPreserved) return
        activePlaybackCollectionName = name
        _playbackState.update { it.copy(activePlaybackCollectionName = name) }

        val prevPlayingId = _playbackState.value.currentSong?.id
        val controller = mediaController
        val isPlayingNow = controller?.isPlaying == true
        isolatedCollectionSongs = updatedSongs

        if (updatedSongs.isEmpty()) {
            // Let currently playing song finish if actively playing; otherwise clear queue.
            if (!isPlayingNow) {
                rebuildQueue(
                    library = emptyList(),
                    shuffleMode = _playbackState.value.shuffleMode,
                    anchorSongId = null,
                    startPositionMs = 0L,
                    autoPlay = false
                )
            }
            return
        }

        val currentStillInCollection = prevPlayingId != null && updatedSongs.any { it.id == prevPlayingId }
        if (currentStillInCollection) {
            val pos = currentEffectivePositionMs(prevPlayingId)
            rebuildQueue(
                library = updatedSongs,
                shuffleMode = _playbackState.value.shuffleMode,
                anchorSongId = prevPlayingId,
                startPositionMs = pos,
                autoPlay = isPlayingNow
            )
        } else if (isPlayingNow && controller != null) {
            // Keep current song playing smoothly; replace only upcoming items with remaining collection tracks.
            val currentIdx = controller.currentMediaItemIndex
            val itemCount = controller.mediaItemCount
            if (currentIdx == C.INDEX_UNSET || currentIdx !in 0 until itemCount) {
                rebuildQueue(
                    library = updatedSongs,
                    shuffleMode = _playbackState.value.shuffleMode,
                    anchorSongId = updatedSongs.first().id,
                    startPositionMs = 0L,
                    autoPlay = isPlayingNow
                )
                return
            }
            isApplyingQueueToPlayer = true
            try {
                if (currentIdx + 1 < itemCount) {
                    controller.removeMediaItems(currentIdx + 1, itemCount)
                }
                if (currentIdx > 0) {
                    controller.removeMediaItems(0, currentIdx)
                }
                val upcomingItems = if (_playbackState.value.shuffleMode == ShuffleMode.MAGIC_SHUFFLE) {
                    listOfNotNull(pickNextMagicSong(updatedSongs, null)).map { songToMediaItem(it) }
                } else {
                    updatedSongs.map { songToMediaItem(it) }
                }
                if (upcomingItems.isNotEmpty()) {
                    controller.addMediaItems(upcomingItems)
                }
            } finally {
                isApplyingQueueToPlayer = false
            }
            _queue.value = updatedSongs
        } else {
            rebuildQueue(
                library = updatedSongs,
                shuffleMode = _playbackState.value.shuffleMode,
                anchorSongId = updatedSongs.first().id,
                startPositionMs = 0L,
                autoPlay = false
            )
        }
    }

    /**
     * If the active collection is deleted, keep the current valid playback queue alive temporarily
     * instead of abruptly stopping music or pulling in unrelated songs.
     */
    fun onActiveCollectionDeleted(collectionId: String) {
        if (activePlaybackCollectionId != collectionId) return
        deletedActiveCollectionPreserved = true
        activePlaybackCollectionId = null
        activePlaybackCollectionName = null
        _playbackState.update {
            it.copy(
                activePlaybackCollectionId = null,
                activePlaybackCollectionName = null
            )
        }
        scope.launch(Dispatchers.IO) {
            settingsDataStore.savePlaybackCollectionId(null)
        }
    }

    /**
     * Inserts [song] to play immediately after the current track without destroying the active queue.
     */
    fun playNext(song: Song) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0 || _queue.value.isEmpty()) {
            playFromCollection(
                collectionId = activePlaybackCollectionId,
                collectionName = activePlaybackCollectionName,
                songs = listOf(song),
                startIndex = 0,
                persistCollectionId = false
            )
            return
        }

        if (_playbackState.value.shuffleMode == ShuffleMode.MAGIC_SHUFFLE) {
            pendingMagicNextQueue.addFirst(song)
            isApplyingQueueToPlayer = true
            try {
                val itemCount = controller.mediaItemCount
                val currentIdx = controller.currentMediaItemIndex
                val insertAt = if (currentIdx in 0 until itemCount) (currentIdx + 1).coerceAtMost(itemCount) else itemCount
                if (insertAt < itemCount) {
                    controller.removeMediaItems(insertAt, itemCount)
                }
                controller.addMediaItem(insertAt, songToMediaItem(song))
            } finally {
                isApplyingQueueToPlayer = false
            }
            magicUpcomingSong = song
            return
        }

        val itemCount = controller.mediaItemCount
        val currentIdx = controller.currentMediaItemIndex
        val insertIdx = if (currentIdx in 0 until itemCount) (currentIdx + 1).coerceAtMost(itemCount) else itemCount
        isApplyingQueueToPlayer = true
        try {
            controller.addMediaItem(insertIdx, songToMediaItem(song))
        } finally {
            isApplyingQueueToPlayer = false
        }
        val mutable = _queue.value.toMutableList()
        val listInsertIdx = insertIdx.coerceIn(0, mutable.size)
        mutable.add(listInsertIdx, song)
        _queue.value = mutable
        syncStateFromPlayer()
    }

    /**
     * Restores playback context for a persisted collection after app restart once collections load.
     */
    fun restorePlaybackCollectionIfNeeded(
        collectionId: String,
        collectionName: String,
        songs: List<Song>
    ) {
        if (activePlaybackCollectionId != collectionId) return
        if (isolatedCollectionSongs != null) return
        activePlaybackCollectionName = collectionName
        isolatedCollectionSongs = songs
        _playbackState.update { it.copy(activePlaybackCollectionName = collectionName) }
        val prefs = cachedInitialPrefs
        val anchorId = _playbackState.value.currentSong?.id ?: prefs?.lastPlayedSongId
        val resumePos = if (_playbackState.value.currentSong != null) {
            currentEffectivePositionMs(anchorId)
        } else {
            prefs?.lastPositionMs ?: 0L
        }
        val isPlayingNow = mediaController?.isPlaying == true
        rebuildQueue(
            library = songs,
            shuffleMode = _playbackState.value.shuffleMode,
            anchorSongId = anchorId,
            startPositionMs = resumePos,
            autoPlay = isPlayingNow
        )
        hasRestoredPlaybackMemory = songs.isNotEmpty()
    }

    private fun rebuildQueue(
        library: List<Song>,
        shuffleMode: ShuffleMode,
        anchorSongId: String?,
        startPositionMs: Long,
        autoPlay: Boolean,
        forceRestartTrack: Boolean = false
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

        val effectiveStartPos = if (!forceRestartTrack && playingId != null && targetSong?.id == playingId) {
            controller.currentPosition.coerceAtLeast(0L)
        } else if (forceRestartTrack) {
            startPositionMs.coerceAtLeast(0L)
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

                val currentIdxMagic = controller.currentMediaItemIndex
                val itemCountMagic = controller.mediaItemCount
                if (!forceRestartTrack && playingId != null && targetSong?.id == playingId && currentIdxMagic in 0 until itemCountMagic) {
                    if (currentIdxMagic + 1 < itemCountMagic) {
                        controller.removeMediaItems(currentIdxMagic + 1, itemCountMagic)
                    }
                    if (currentIdxMagic > 0) {
                        controller.removeMediaItems(0, currentIdxMagic)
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
                val currentIdxNormal = controller.currentMediaItemIndex
                val itemCountNormal = controller.mediaItemCount
                if (!forceRestartTrack && playingId != null && targetSong?.id == playingId && currentIdxNormal in 0 until itemCountNormal) {
                    if (currentIdxNormal + 1 < itemCountNormal) {
                        controller.removeMediaItems(currentIdxNormal + 1, itemCountNormal)
                    }
                    if (currentIdxNormal > 0) {
                        controller.removeMediaItems(0, currentIdxNormal)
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
                val nextIndex = controller.currentMediaItemIndex + 1
                val nextMediaId = if (nextIndex in 0 until controller.mediaItemCount) {
                    controller.getMediaItemAt(nextIndex).mediaId
                } else {
                    null
                }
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
            currentEffectivePositionMs(_playbackState.value.currentSong?.id)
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
            val itemCount = controller.mediaItemCount
            if (currentIdx in 0 until itemCount) {
                if (currentIdx + 1 < itemCount) {
                    controller.removeMediaItems(currentIdx + 1, itemCount)
                }
                if (currentIdx > 0) {
                    controller.removeMediaItems(0, currentIdx)
                }
                afterNext?.let { controller.addMediaItem(songToMediaItem(it)) }
            }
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
        if (pendingMagicNextQueue.isNotEmpty()) {
            return pendingMagicNextQueue.removeFirst()
        }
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
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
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
                if (controller != null) {
                    try {
                        if (controller.isPlaying) {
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
                    } catch (e: Exception) {
                        Log.w("MorphPlaybackController", "Progress loop skipped due to controller state", e)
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

    private fun currentEffectivePositionMs(songId: String?): Long {
        val controller = mediaController ?: return _playbackState.value.positionMs.coerceAtLeast(0L)
        val rawPos = controller.currentPosition.coerceAtLeast(0L)
        return if (
            songId != null &&
            pendingRestoreSongId == songId &&
            pendingRestorePositionMs > 0L &&
            !controller.isPlaying &&
            rawPos == 0L
        ) {
            pendingRestorePositionMs
        } else {
            rawPos
        }
    }

    fun persistMemoryNow() {
        val controller = mediaController
        val state = _playbackState.value
        val currentSongId = state.currentSong?.id
        if (controller != null && currentSongId != null) {
            val posToSave = currentEffectivePositionMs(currentSongId)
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
            try {
                settingsDataStore.savePlaybackState(
                    songId = songId,
                    positionMs = posMs,
                    shuffleMode = state.shuffleMode,
                    repeatMode = state.repeatMode
                )
            } catch (e: Exception) {
                Log.w("MorphPlaybackController", "Failed persisting playback state", e)
            }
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

    fun clearPlaybackError() {
        _playbackState.update { it.copy(playbackError = null) }
    }

    fun retryCurrentTrack() {
        val controller = mediaController ?: return
        val song = _playbackState.value.currentSong ?: return
        _playbackState.update { it.copy(playbackError = null, isBuffering = true) }
        val resumePos = _playbackState.value.positionMs.coerceAtLeast(0L)
        val idx = _queue.value.indexOfFirst { it.id == song.id }
        if (idx in _queue.value.indices) {
            controller.seekTo(idx, resumePos)
            controller.prepare()
            controller.play()
        } else {
            playFromCollection(
                collectionId = activePlaybackCollectionId,
                collectionName = activePlaybackCollectionName,
                songs = listOf(song),
                startIndex = 0,
                persistCollectionId = false
            )
        }
    }

    fun addToQueue(song: Song) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0 || _queue.value.isEmpty()) {
            playFromCollection(
                collectionId = null,
                collectionName = null,
                songs = listOf(song),
                startIndex = 0,
                persistCollectionId = false
            )
            return
        }
        isApplyingQueueToPlayer = true
        try {
            controller.addMediaItem(songToMediaItem(song))
        } finally {
            isApplyingQueueToPlayer = false
        }
        _queue.value = _queue.value + song
        syncStateFromPlayer()
    }

    fun setRadioEnabled(enabled: Boolean) {
        _playbackState.update {
            it.copy(
                isRadioEnabled = enabled,
                radioSeedTitle = if (enabled) it.radioSeedTitle ?: it.currentSong?.title else null
            )
        }
    }

    fun setAudioQuality(quality: AudioQuality) {
        _playbackState.update { it.copy(audioQuality = quality) }
    }

    fun startRadio(seed: Song, relatedTracks: List<Song>) {
        val combined = buildList {
            add(seed)
            relatedTracks.filter { it.id != seed.id }.forEach { add(it) }
        }.distinctBy { it.id }
        _playbackState.update {
            it.copy(
                isRadioEnabled = true,
                radioSeedTitle = seed.title,
                playbackError = null
            )
        }
        playFromCollection(
            collectionId = "morph_radio:${seed.id}",
            collectionName = "Radio · ${seed.title}",
            songs = combined,
            startIndex = 0,
            shuffleOverride = ShuffleMode.OFF,
            persistCollectionId = false
        )
    }

    fun appendRadioTracks(tracks: List<Song>) {
        val controller = mediaController ?: return
        val existingIds = _queue.value.mapTo(HashSet()) { it.id }
        val fresh = tracks.filter { it.id !in existingIds }
        if (fresh.isEmpty()) return
        isApplyingQueueToPlayer = true
        try {
            controller.addMediaItems(fresh.map { songToMediaItem(it) })
        } finally {
            isApplyingQueueToPlayer = false
        }
        _queue.value = _queue.value + fresh
        isolatedCollectionSongs = _queue.value
    }

    private fun maybeRequestMoreRadioTracks() {
        val state = _playbackState.value
        if (!state.isRadioEnabled) return
        val queue = _queue.value
        if (queue.isEmpty()) return
        val remaining = queue.lastIndex - state.currentQueueIndex
        if (remaining <= 1) {
            state.currentSong?.let { onRadioAppendNeeded?.invoke(it) }
        }
    }

    private fun songToMediaItem(song: Song): MediaItem {
        val artworkUri = song.artworkPath
            ?.takeIf { it.isNotBlank() }
            ?.let { path ->
                if (UrlValidator.isHttpOrHttps(path)) {
                    if (UrlValidator.isValidRemoteArtworkUrl(path, allowHttp = song.providerId.startsWith("subsonic"))) {
                        Uri.parse(path)
                    } else null
                } else {
                    File(path).takeIf { it.exists() }?.let { Uri.fromFile(it) }
                }
            }
        val extras = Bundle().apply {
            putLong(EchoListeningTracker.EXTRA_TRACK_DURATION_MS, song.durationMs)
            putString(EchoListeningTracker.EXTRA_PROVIDER_ID, song.providerId)
            putString(EchoListeningTracker.EXTRA_SOURCE_TYPE, song.sourceType.id)
            putBoolean(EchoListeningTracker.EXTRA_ANALYTICS_ALLOWED, song.supportsAnalytics)
            activePlaybackCollectionId?.let { putString(EchoListeningTracker.EXTRA_COLLECTION_ID, it) }
            activePlaybackCollectionName?.let { putString(EchoListeningTracker.EXTRA_COLLECTION_NAME, it) }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setArtworkUri(artworkUri)
            .setExtras(extras)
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
