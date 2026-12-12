package com.example.ui.player

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MorphApplication
import com.example.domain.models.MusicSourceState
import com.example.domain.models.PlaybackState
import com.example.domain.models.RepeatMode
import com.example.domain.models.ShuffleMode
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.ui.overlays.EditableLayoutElement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MorphViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MorphApplication
    private val musicRepository = app.musicRepository
    private val themeRepository = app.themeRepository
    private val settingsDataStore = app.settingsDataStore
    private val playbackController = app.playbackController

    val activeTheme: StateFlow<ThemeConfig> = themeRepository.activeTheme
    val savedThemes: StateFlow<List<ThemeConfig>> = themeRepository.savedThemes
    val canUndoTheme: StateFlow<Boolean> = themeRepository.canUndo
    val hasUnsavedThemeChanges: StateFlow<Boolean> = themeRepository.hasUnsavedChanges

    val sourceState: StateFlow<MusicSourceState> = musicRepository.sourceState
    val allLibrarySongs: StateFlow<List<Song>> = musicRepository.songs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val favoriteSongIds: StateFlow<Set<String>> = settingsDataStore.favoriteSongIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    val queueSongs: StateFlow<List<Song>> = playbackController.queue
    val playbackState: StateFlow<PlaybackState> = playbackController.playbackState

    private val _focusedIndex = MutableStateFlow(0)
    val focusedIndex: StateFlow<Int> = _focusedIndex.asStateFlow()

    private val _isCarouselDragging = MutableStateFlow(false)

    private val _isSettingsOpen = MutableStateFlow(false)
    val isSettingsOpen: StateFlow<Boolean> = _isSettingsOpen.asStateFlow()

    private val _isLayoutEditorOpen = MutableStateFlow(false)
    val isLayoutEditorOpen: StateFlow<Boolean> = _isLayoutEditorOpen.asStateFlow()

    private val _selectedLayoutElement = MutableStateFlow(EditableLayoutElement.CAROUSEL)
    val selectedLayoutElement: StateFlow<EditableLayoutElement> = _selectedLayoutElement.asStateFlow()

    private val _importExportStatus = MutableStateFlow<String?>(null)
    val importExportStatus: StateFlow<String?> = _importExportStatus.asStateFlow()

    private val _playbackModeCue = MutableStateFlow<String?>(null)
    val playbackModeCue: StateFlow<String?> = _playbackModeCue.asStateFlow()

    private val _isSearchOpen = MutableStateFlow(false)
    val isSearchOpen: StateFlow<Boolean> = _isSearchOpen.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFavoritesOnly = MutableStateFlow(false)
    val searchFavoritesOnly: StateFlow<Boolean> = _searchFavoritesOnly.asStateFlow()

    val searchResults: StateFlow<List<Song>> = combine(
        allLibrarySongs,
        searchQuery,
        favoriteSongIds,
        searchFavoritesOnly
    ) { songs, rawQuery, favIds, favOnly ->
        val pool = if (favOnly) songs.filter { it.id in favIds } else songs
        val query = rawQuery.trim()
        if (query.isEmpty()) {
            pool
        } else {
            val lower = query.lowercase()
            pool.mapNotNull { song ->
                val titleLower = song.title.lowercase()
                val artistLower = song.artist.lowercase()
                val albumLower = song.album.lowercase()
                val genreLower = song.genre.lowercase()
                val rank = when {
                    titleLower.startsWith(lower) -> 0
                    titleLower.contains(lower) -> 1
                    artistLower.startsWith(lower) -> 2
                    artistLower.contains(lower) -> 3
                    albumLower.contains(lower) || genreLower.contains(lower) -> 4
                    else -> -1
                }
                if (rank >= 0) rank to song else null
            }.sortedBy { it.first }.map { it.second }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val focusedSong: StateFlow<Song?> = combine(queueSongs, focusedIndex) { songs, index ->
        songs.getOrNull(index)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private var lastSyncedPlayingSongId: String? = null
    private var hasSyncedInitialFocus = false
    private var pendingUserSkipSync = false
    private var cueJob: kotlinx.coroutines.Job? = null

    init {
        playbackController.connect()

        viewModelScope.launch {
            musicRepository.songs.collect { songs ->
                playbackController.updateLibrary(songs)
                val queueSize = playbackController.queue.value.size
                if (queueSize > 0 && _focusedIndex.value >= queueSize) {
                    _focusedIndex.value = 0
                }
            }
        }

        viewModelScope.launch {
            settingsDataStore.favoriteSongIds.collect { ids ->
                playbackController.updateFavoriteIds(ids)
                val queueSize = playbackController.queue.value.size
                if (queueSize > 0 && _focusedIndex.value >= queueSize) {
                    _focusedIndex.value = queueSize - 1
                } else if (queueSize == 0) {
                    _focusedIndex.value = 0
                }
            }
        }

        // Auto-sync carousel on initial memory restore, explicit skips, or track auto-advance
        viewModelScope.launch {
            combine(playbackState, queueSongs, activeTheme) { pState, queue, theme ->
                Triple(pState, queue, theme)
            }.collect { (pState, queue, theme) ->
                val playingId = pState.currentSong?.id
                if (playingId != null) {
                    val trackChanged = playingId != lastSyncedPlayingSongId
                    val shouldInitialSync = !hasSyncedInitialFocus
                    if (shouldInitialSync || trackChanged) {
                        val idx = queue.indexOfFirst { it.id == playingId }
                        if (idx >= 0) {
                            lastSyncedPlayingSongId = playingId
                            if ((shouldInitialSync || pendingUserSkipSync || theme.behavior.autoSyncCarouselOnTrackChange) && !_isCarouselDragging.value) {
                                _focusedIndex.value = idx
                            }
                            if (shouldInitialSync) {
                                hasSyncedInitialFocus = true
                            }
                            pendingUserSkipSync = false
                        }
                    }
                }
            }
        }

        // Reconcile persisted music folder on app launch
        viewModelScope.launch {
            musicRepository.reconcileOnLaunch()
        }
    }

    fun onFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            musicRepository.selectFolder(treeUri)
        }
    }

    fun rescanFolder() {
        viewModelScope.launch {
            musicRepository.rescanFolder(forceFullRescan = false)
        }
    }

    fun setIncludeSubfolders(include: Boolean) {
        viewModelScope.launch {
            musicRepository.setIncludeSubfolders(include)
        }
    }

    fun onFocusedIndexChanged(index: Int) {
        val songs = queueSongs.value
        if (songs.isEmpty()) return
        val clamped = index.coerceIn(0, songs.lastIndex)
        _focusedIndex.value = clamped
        if (activeTheme.value.behavior.playOnSwipe) {
            playbackController.playSongAt(clamped)
        }
    }

    fun onFocusedCardTapped(index: Int) {
        val songs = queueSongs.value
        val tappedSong = songs.getOrNull(index) ?: return
        val playing = playbackState.value
        if (playing.currentSong?.id == tappedSong.id) {
            playbackController.togglePlayPause()
        } else {
            playbackController.playSongAt(index)
        }
    }

    fun onCarouselDragStateChanged(dragging: Boolean) {
        _isCarouselDragging.value = dragging
    }

    fun onPlaybackBarTapped() {
        val playingId = playbackState.value.currentSong?.id ?: return
        val idx = queueSongs.value.indexOfFirst { it.id == playingId }
        if (idx >= 0) {
            _focusedIndex.value = idx
        }
    }

    fun togglePlayPause() = playbackController.togglePlayPause()

    fun skipNext() {
        pendingUserSkipSync = true
        playbackController.skipNext()
        val idx = playbackState.value.currentQueueIndex
        if (idx >= 0) _focusedIndex.value = idx
    }

    fun skipPrevious() {
        pendingUserSkipSync = true
        playbackController.skipPrevious()
        val idx = playbackState.value.currentQueueIndex
        if (idx >= 0) _focusedIndex.value = idx
    }

    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)

    fun persistPlaybackMemory() = playbackController.persistMemoryNow()

    fun toggleShuffle() {
        val prevFocusedId = focusedSong.value?.id
        val includeMagic = activeTheme.value.behavior.enableMagicShuffle
        playbackController.toggleShuffle(
            includeMagicShuffle = includeMagic,
            fallbackAnchorSongId = prevFocusedId
        )
        syncCarouselToPlayingOrAnchor(prevFocusedId)
        showPlaybackCue(playbackState.value.shuffleMode.label)
    }

    fun setShuffleMode(mode: ShuffleMode) {
        val prevFocusedId = focusedSong.value?.id
        playbackController.setShuffleMode(
            mode = mode,
            fallbackAnchorSongId = prevFocusedId
        )
        syncCarouselToPlayingOrAnchor(prevFocusedId)
        showPlaybackCue(mode.label)
    }

    fun cycleRepeatMode() {
        playbackController.cycleRepeatMode()
        val label = when (playbackState.value.repeatMode) {
            RepeatMode.OFF -> "Repeat Off"
            RepeatMode.ALL -> "Repeat All"
            RepeatMode.ONE -> "Repeat One"
        }
        showPlaybackCue(label)
    }

    private fun syncCarouselToPlayingOrAnchor(prevFocusedId: String?) {
        val newQueue = queueSongs.value
        val playingId = playbackState.value.currentSong?.id ?: prevFocusedId
        val idx = newQueue.indexOfFirst { it.id == playingId }
        if (idx >= 0) _focusedIndex.value = idx
    }

    private fun showPlaybackCue(label: String) {
        cueJob?.cancel()
        _playbackModeCue.value = label
        cueJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1800L)
            _playbackModeCue.value = null
        }
    }

    fun toggleFavorite(songId: String) {
        viewModelScope.launch {
            val isNowFavorite = settingsDataStore.toggleFavoriteSong(songId)
            showPlaybackCue(if (isNowFavorite) "Added to Favorites" else "Removed from Favorites")
        }
    }

    fun toggleFavoritesOnlyMode() {
        setFavoritesOnlyMode(!playbackState.value.favoritesOnlyMode)
    }

    fun setFavoritesOnlyMode(enabled: Boolean) {
        val prevFocusedId = focusedSong.value?.id
        playbackController.setFavoritesOnlyMode(
            enabled = enabled,
            fallbackAnchorSongId = prevFocusedId
        )
        viewModelScope.launch {
            settingsDataStore.setFavoritesOnlyMode(enabled)
        }
        val newQueue = queueSongs.value
        val playingId = playbackState.value.currentSong?.id ?: prevFocusedId
        val idx = newQueue.indexOfFirst { it.id == playingId }
        _focusedIndex.value = if (idx >= 0) idx else 0

        val cue = if (enabled) {
            val count = newQueue.size
            if (count == 0) "Favorites Only · Empty"
            else "Favorites Only · $count track${if (count == 1) "" else "s"}"
        } else {
            "All Tracks"
        }
        showPlaybackCue(cue)
    }

    fun openSearch() {
        _isSettingsOpen.value = false
        _isLayoutEditorOpen.value = false
        _searchFavoritesOnly.value = playbackState.value.favoritesOnlyMode
        _isSearchOpen.value = true
    }

    fun closeSearch() {
        _isSearchOpen.value = false
        _searchQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSearchFavoritesOnly(favoritesOnly: Boolean) {
        _searchFavoritesOnly.value = favoritesOnly
    }

    fun selectSongFromSearch(song: Song) {
        var songs = queueSongs.value
        var idx = songs.indexOfFirst { it.id == song.id }
        if (idx < 0 && playbackState.value.favoritesOnlyMode) {
            playbackController.setFavoritesOnlyMode(enabled = false, fallbackAnchorSongId = song.id)
            viewModelScope.launch {
                settingsDataStore.setFavoritesOnlyMode(false)
            }
            songs = queueSongs.value
            idx = songs.indexOfFirst { it.id == song.id }
        }
        if (idx >= 0) {
            _focusedIndex.value = idx
            val playing = playbackState.value
            if (playing.currentSong?.id == song.id) {
                if (!playing.isPlaying) {
                    playbackController.togglePlayPause()
                }
            } else {
                playbackController.playSongAt(idx)
            }
        }
        closeSearch()
    }

    fun openSettings() {
        _isSearchOpen.value = false
        _isLayoutEditorOpen.value = false
        _isSettingsOpen.value = true
    }

    fun closeSettings() {
        _isSettingsOpen.value = false
        _importExportStatus.value = null
    }

    fun enterLayoutEditor() {
        _isSearchOpen.value = false
        _isSettingsOpen.value = false
        _isLayoutEditorOpen.value = true
    }

    fun exitLayoutEditor() {
        _isLayoutEditorOpen.value = false
        viewModelScope.launch {
            themeRepository.saveChanges()
        }
    }

    fun selectLayoutElement(element: EditableLayoutElement) {
        _selectedLayoutElement.value = element
    }

    fun previewThemeUpdate(transform: (ThemeConfig) -> ThemeConfig) {
        themeRepository.previewThemeChange(transform)
    }

    fun selectTheme(themeId: String) {
        themeRepository.selectTheme(themeId)
    }

    fun saveThemeChanges() {
        viewModelScope.launch {
            themeRepository.saveChanges()
        }
    }

    fun cancelThemeChanges() {
        themeRepository.cancelChanges()
    }

    fun undoThemeChange() {
        themeRepository.undoLastChange()
    }

    fun resetEntireTheme() {
        viewModelScope.launch {
            themeRepository.resetEntireTheme()
        }
    }

    fun saveAsCustomTheme(name: String) {
        viewModelScope.launch {
            themeRepository.saveAsCustomTheme(name)
        }
    }

    fun renameCustomTheme(id: String, name: String) {
        viewModelScope.launch {
            themeRepository.renameCustomTheme(id, name)
        }
    }

    fun duplicateTheme(id: String) {
        viewModelScope.launch {
            themeRepository.duplicateTheme(id)
        }
    }

    fun deleteCustomTheme(id: String) {
        viewModelScope.launch {
            themeRepository.deleteCustomTheme(id)
        }
    }

    fun restoreFactoryPresets() {
        viewModelScope.launch {
            themeRepository.restoreFactoryPresets()
        }
    }

    fun exportActiveThemeJson(): String = themeRepository.exportThemeJson(activeTheme.value)

    fun importThemeJson(json: String) {
        viewModelScope.launch {
            val result = themeRepository.importThemeJson(json)
            _importExportStatus.value = result.fold(
                onSuccess = { "Imported theme '${it.name}'" },
                onFailure = { it.message ?: "Invalid theme file." }
            )
        }
    }

    fun setExportStatus(message: String) {
        _importExportStatus.value = message
    }

    override fun onCleared() {
        playbackController.release()
        super.onCleared()
    }
}
