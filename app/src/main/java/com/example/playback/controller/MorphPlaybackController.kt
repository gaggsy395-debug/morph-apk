package com.example.playback.controller

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.settings.SettingsDataStore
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

    private var restoredInitialPrefs = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playbackState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startProgressLoop()
            } else {
                stopProgressLoop()
                AudioSpectrumBus.clear()
                persistCurrentState()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncStateFromPlayer()
            persistCurrentState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncStateFromPlayer()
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

    private suspend fun applyInitialPrefsAndQueue(controller: MediaController) {
        if (!restoredInitialPrefs) {
            restoredInitialPrefs = true
            val prefs = settingsDataStore.playbackPrefs.first()
            favoriteIds = settingsDataStore.favoriteSongIds.first()
            favoritesOnlyMode = prefs.favoritesOnlyMode
            _playbackState.update {
                it.copy(
                    shuffleMode = prefs.shuffleMode,
                    repeatMode = prefs.repeatMode,
                    favoritesOnlyMode = prefs.favoritesOnlyMode
                )
            }
            controller.repeatMode = mapToMedia3Repeat(prefs.repeatMode)
            if (baseLibrary.isNotEmpty()) {
                rebuildQueue(
                    library = activeLibraryPool(),
                    shuffleMode = prefs.shuffleMode,
                    anchorSongId = prefs.lastPlayedSongId,
                    startPositionMs = prefs.lastPositionMs,
                    autoPlay = false
                )
            }
        } else {
            syncStateFromPlayer()
        }
    }

    fun updateLibrary(songs: List<Song>) {
        baseLibrary = songs
        val currentSongId = _playbackState.value.currentSong?.id
        val currentShuffleMode = _playbackState.value.shuffleMode
        scope.launch {
            val prefs = if (!restoredInitialPrefs) settingsDataStore.playbackPrefs.first() else null
            if (prefs != null) {
                favoriteIds = settingsDataStore.favoriteSongIds.first()
                favoritesOnlyMode = prefs.favoritesOnlyMode
                _playbackState.update { it.copy(favoritesOnlyMode = prefs.favoritesOnlyMode) }
            }
            val effectiveShuffle = prefs?.shuffleMode ?: currentShuffleMode
            val anchorId = currentSongId ?: prefs?.lastPlayedSongId
            val resumePos = if (currentSongId == null) prefs?.lastPositionMs ?: 0L else mediaController?.currentPosition ?: 0L
            rebuildQueue(
                library = activeLibraryPool(),
                shuffleMode = effectiveShuffle,
                anchorSongId = anchorId,
                startPositionMs = resumePos,
                autoPlay = false
            )
        }
    }

    fun updateFavoriteIds(ids: Set<String>) {
        if (favoriteIds == ids) return
        favoriteIds = ids
        if (!favoritesOnlyMode || baseLibrary.isEmpty()) return

        val currentSongId = _playbackState.value.currentSong?.id
        val stillInPool = currentSongId != null && currentSongId in ids
        val currentPos = if (stillInPool) mediaController?.currentPosition ?: 0L else 0L
        val wasPlaying = stillInPool && mediaController?.isPlaying == true
        rebuildQueue(
            library = activeLibraryPool(),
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
        val currentPos = if (keepPlayingPosition) mediaController?.currentPosition ?: 0L else 0L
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
            mediaController?.clearMediaItems()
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
            ShuffleMode.MAGIC_SHUFFLE -> {
                MagicShuffleEngine.curate(library = library, anchorSongId = anchorSongId)
            }
        }

        _queue.value = orderedQueue
        val controller = mediaController ?: return

        val playingId = controller.currentMediaItem?.mediaId
        val wasPlaying = controller.isPlaying

        // Avoid interrupting currently playing song if queue still contains it and anchor matches
        val targetIndex = orderedQueue.indexOfFirst { it.id == (playingId ?: anchorSongId) }.coerceAtLeast(0)
        val mediaItems = orderedQueue.map { songToMediaItem(it) }

        if (playingId != null && orderedQueue.getOrNull(targetIndex)?.id == playingId && controller.mediaItemCount > 0) {
            // Update surrounding items without resetting current playback
            val currentPos = controller.currentPosition
            controller.setMediaItems(mediaItems, targetIndex, currentPos)
            controller.prepare()
            if (wasPlaying || autoPlay) controller.play()
        } else {
            controller.setMediaItems(mediaItems, targetIndex, startPositionMs.coerceAtLeast(0L))
            controller.prepare()
            if (autoPlay) controller.play()
        }
        syncStateFromPlayer()
    }

    fun playSongAt(index: Int) {
        val currentQueue = _queue.value
        if (index !in currentQueue.indices) return
        val controller = mediaController ?: return

        if (controller.mediaItemCount != currentQueue.size) {
            controller.setMediaItems(currentQueue.map { songToMediaItem(it) }, index, 0L)
            controller.prepare()
        } else {
            controller.seekTo(index, 0L)
        }
        controller.play()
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
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0, 0L)
            }
            controller.play()
        }
        syncStateFromPlayer()
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (_queue.value.isEmpty()) return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else {
            controller.seekTo(0, 0L)
        }
        controller.play()
        syncStateFromPlayer()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (_queue.value.isEmpty()) return
        if (controller.currentPosition > 3500L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(_queue.value.lastIndex, 0L)
        }
        controller.play()
        syncStateFromPlayer()
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceIn(0L, _playbackState.value.durationMs.coerceAtLeast(1L))
        controller.seekTo(clamped)
        _playbackState.update { it.copy(positionMs = clamped) }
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
        val currentPos = if (_playbackState.value.currentSong != null) mediaController?.currentPosition ?: 0L else 0L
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

    private fun syncStateFromPlayer() {
        val controller = mediaController ?: return
        val currentQueue = _queue.value
        val idx = controller.currentMediaItemIndex.takeIf { it in currentQueue.indices } ?: -1
        val song = currentQueue.getOrNull(idx)
        val rawDuration = controller.duration
        val duration = if (rawDuration > 0L) rawDuration else (song?.durationMs ?: 0L)
        _playbackState.update {
            it.copy(
                currentSong = song,
                currentQueueIndex = idx,
                isPlaying = controller.isPlaying,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = duration.coerceAtLeast(0L)
            )
        }
        if (controller.isPlaying) startProgressLoop()
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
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
                }
                delay(120L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun persistCurrentState() {
        val state = _playbackState.value
        scope.launch(Dispatchers.IO) {
            settingsDataStore.savePlaybackState(
                songId = state.currentSong?.id,
                positionMs = state.positionMs,
                shuffleMode = state.shuffleMode,
                repeatMode = state.repeatMode
            )
        }
    }

    fun release() {
        stopProgressLoop()
        persistCurrentState()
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
