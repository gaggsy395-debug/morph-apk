package com.example.ui.player

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MorphApplication
import com.example.data.ai.AiPlaylistPlanner
import com.example.data.ai.AiPlaylistState
import com.example.data.ai.AiRetryAction
import com.example.data.settings.StoredEchoPrefs
import com.example.domain.models.BrowsingSource
import com.example.domain.models.EchoPeriod
import com.example.domain.models.EchoSummary
import com.example.domain.models.MusicCollection
import com.example.domain.models.MusicSourceState
import com.example.domain.models.PlaybackState
import com.example.domain.models.RepeatMode
import com.example.domain.models.ShuffleMode
import com.example.domain.models.SmartCollection
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.ui.overlays.EditableLayoutElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CollectionEditorState {
    data class Create(
        val defaultName: String = "",
        val initialSongIds: List<String> = emptyList()
    ) : CollectionEditorState

    data class Rename(val collection: MusicCollection) : CollectionEditorState

    data class AddSongs(val collection: MusicCollection) : CollectionEditorState
}

class MorphViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MorphApplication
    private val musicRepository = app.musicRepository
    private val themeRepository = app.themeRepository
    private val settingsDataStore = app.settingsDataStore
    private val collectionRepository = app.collectionRepository
    private val echoRepository = app.echoRepository
    private val aiPlaylistRepository = app.aiPlaylistRepository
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
    val echoPrefs: StateFlow<StoredEchoPrefs> = settingsDataStore.echoPrefs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StoredEchoPrefs())

    val queueSongs: StateFlow<List<Song>> = playbackController.queue
    val playbackState: StateFlow<PlaybackState> = playbackController.playbackState

    // Collections & Browsing Context (strictly decoupled from playback queue)
    val collections: StateFlow<List<MusicCollection>> = collectionRepository.collections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _smartCollections = MutableStateFlow<List<SmartCollection>>(emptyList())
    val smartCollections: StateFlow<List<SmartCollection>> = _smartCollections.asStateFlow()

    private val _browsingSource = MutableStateFlow<BrowsingSource>(BrowsingSource.AllMusic)
    val browsingSource: StateFlow<BrowsingSource> = _browsingSource.asStateFlow()

    val displayedCarouselSongs: StateFlow<List<Song>> = combine(
        browsingSource,
        queueSongs,
        allLibrarySongs,
        collections,
        smartCollections
    ) { source, queue, allSongs, cols, smarts ->
        when (source) {
            is BrowsingSource.AllMusic -> {
                // Keep live Favorites Only & normal queue order when browsing All Music and playing All Music
                if (playbackState.value.activePlaybackCollectionId == null) {
                    queue.ifEmpty { allSongs }
                } else {
                    if (playbackState.value.favoritesOnlyMode) {
                        val favs = favoriteSongIds.value
                        allSongs.filter { it.id in favs }
                    } else {
                        allSongs
                    }
                }
            }

            is BrowsingSource.CustomCollection -> {
                cols.firstOrNull { it.id == source.collectionId }?.availableSongs.orEmpty()
            }

            is BrowsingSource.Smart -> {
                smarts.firstOrNull { it.type == source.type }?.songs.orEmpty()
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _focusedIndex = MutableStateFlow(0)
    val focusedIndex: StateFlow<Int> = _focusedIndex.asStateFlow()

    private val _isCarouselDragging = MutableStateFlow(false)

    private val _isSettingsOpen = MutableStateFlow(false)
    val isSettingsOpen: StateFlow<Boolean> = _isSettingsOpen.asStateFlow()

    private val _isLayoutEditorOpen = MutableStateFlow(false)
    val isLayoutEditorOpen: StateFlow<Boolean> = _isLayoutEditorOpen.asStateFlow()

    private val _selectedLayoutElement = MutableStateFlow(EditableLayoutElement.CAROUSEL)
    val selectedLayoutElement: StateFlow<EditableLayoutElement> = _selectedLayoutElement.asStateFlow()

    private val _isCollectionsOpen = MutableStateFlow(false)
    val isCollectionsOpen: StateFlow<Boolean> = _isCollectionsOpen.asStateFlow()

    private val _editingCollectionId = MutableStateFlow<String?>(null)
    val editingCollectionId: StateFlow<String?> = _editingCollectionId.asStateFlow()

    private val _isEchoOpen = MutableStateFlow(false)
    val isEchoOpen: StateFlow<Boolean> = _isEchoOpen.asStateFlow()

    private val _echoPeriod = MutableStateFlow(EchoPeriod.LAST_7_DAYS)
    val echoPeriod: StateFlow<EchoPeriod> = _echoPeriod.asStateFlow()

    private val _echoSummary = MutableStateFlow(EchoSummary(period = EchoPeriod.LAST_7_DAYS))
    val echoSummary: StateFlow<EchoSummary> = _echoSummary.asStateFlow()

    private val _contextMenuSong = MutableStateFlow<Song?>(null)
    val contextMenuSong: StateFlow<Song?> = _contextMenuSong.asStateFlow()

    private val _addToCollectionSong = MutableStateFlow<Song?>(null)
    val addToCollectionSong: StateFlow<Song?> = _addToCollectionSong.asStateFlow()

    private val _songDetailsTarget = MutableStateFlow<Song?>(null)
    val songDetailsTarget: StateFlow<Song?> = _songDetailsTarget.asStateFlow()

    private val _collectionEditorState = MutableStateFlow<CollectionEditorState?>(null)
    val collectionEditorState: StateFlow<CollectionEditorState?> = _collectionEditorState.asStateFlow()

    private val _pickedCollectionCoverUri = MutableStateFlow<String?>(null)
    val pickedCollectionCoverUri: StateFlow<String?> = _pickedCollectionCoverUri.asStateFlow()

    private val _confirmDeleteCollection = MutableStateFlow<MusicCollection?>(null)
    val confirmDeleteCollection: StateFlow<MusicCollection?> = _confirmDeleteCollection.asStateFlow()

    private val _confirmClearEcho = MutableStateFlow(false)
    val confirmClearEcho: StateFlow<Boolean> = _confirmClearEcho.asStateFlow()

    private val _importExportStatus = MutableStateFlow<String?>(null)
    val importExportStatus: StateFlow<String?> = _importExportStatus.asStateFlow()

    private val _playbackModeCue = MutableStateFlow<String?>(null)
    val playbackModeCue: StateFlow<String?> = _playbackModeCue.asStateFlow()

    // AI Playlist Organization (Firebase AI Logic — metadata only, on demand)
    private val _aiPlaylistState = MutableStateFlow<AiPlaylistState>(AiPlaylistState.Idle)
    val aiPlaylistState: StateFlow<AiPlaylistState> = _aiPlaylistState.asStateFlow()

    private val _isMoodDialogOpen = MutableStateFlow(false)
    val isMoodDialogOpen: StateFlow<Boolean> = _isMoodDialogOpen.asStateFlow()

    private val _moodDialogError = MutableStateFlow<String?>(null)
    val moodDialogError: StateFlow<String?> = _moodDialogError.asStateFlow()

    private var activeAiJob: Job? = null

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

    val focusedSong: StateFlow<Song?> = combine(displayedCarouselSongs, focusedIndex) { songs, index ->
        songs.getOrNull(index)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private var lastSyncedPlayingSongId: String? = null
    private var hasSyncedInitialFocus = false
    private var pendingUserSkipSync = false
    private var hasRestoredBrowseSource = false
    private var cueJob: Job? = null

    init {
        playbackController.connect()

        viewModelScope.launch {
            musicRepository.songs.collect { songs ->
                playbackController.updateLibrary(songs)
                val size = displayedCarouselSongs.value.size
                if (size > 0 && _focusedIndex.value >= size) {
                    _focusedIndex.value = 0
                }
            }
        }

        viewModelScope.launch {
            settingsDataStore.favoriteSongIds.collect { ids ->
                playbackController.updateFavoriteIds(ids)
                val size = displayedCarouselSongs.value.size
                if (size > 0 && _focusedIndex.value >= size) {
                    _focusedIndex.value = size - 1
                } else if (size == 0) {
                    _focusedIndex.value = 0
                }
            }
        }

        // Sync collections to active browsing source & isolated playback context
        viewModelScope.launch {
            collections.collect { cols ->
                if (!hasRestoredBrowseSource) {
                    val prefs = settingsDataStore.playbackPrefs.first()
                    val browseId = prefs.activeBrowseCollectionId
                    if (browseId != null) {
                        val match = cols.firstOrNull { it.id == browseId }
                        if (match != null) {
                            _browsingSource.value = BrowsingSource.CustomCollection(match.id, match.name)
                            hasRestoredBrowseSource = true
                        }
                    } else {
                        hasRestoredBrowseSource = true
                    }
                    val activeId = prefs.activePlaybackCollectionId
                    if (activeId != null) {
                        cols.firstOrNull { it.id == activeId }?.let { col ->
                            playbackController.restorePlaybackCollectionIfNeeded(
                                collectionId = col.id,
                                collectionName = col.name,
                                songs = col.availableSongs
                            )
                        }
                    }
                }

                // Keep browse label in sync with renames or fall back to All Music on deletion
                val currentBrowse = _browsingSource.value
                if (currentBrowse is BrowsingSource.CustomCollection) {
                    val matched = cols.firstOrNull { it.id == currentBrowse.collectionId }
                    if (matched == null) {
                        _browsingSource.value = BrowsingSource.AllMusic
                        _focusedIndex.value = 0
                        settingsDataStore.saveBrowseCollectionId(null)
                    } else if (matched.name != currentBrowse.name) {
                        _browsingSource.value = BrowsingSource.CustomCollection(matched.id, matched.name)
                    }
                }

                // Keep active playback collection synced cleanly
                val playingColId = playbackState.value.activePlaybackCollectionId
                if (playingColId != null) {
                    val activeCol = cols.firstOrNull { it.id == playingColId }
                    if (activeCol != null) {
                        playbackController.syncActiveCollection(
                            collectionId = activeCol.id,
                            name = activeCol.name,
                            updatedSongs = activeCol.availableSongs
                        )
                    }
                }
            }
        }

        // Refresh Echo summary live only when Echo overlay is open or smart collections are enabled
        viewModelScope.launch {
            combine(
                echoRepository.hasHistoryChanges,
                echoPrefs,
                isEchoOpen,
                echoPeriod
            ) { _, prefs, echoOpen, period ->
                Triple(prefs.showSmartCollections, echoOpen, period)
            }.collect { (smartEnabled, echoOpen, period) ->
                if (echoOpen) {
                    _echoSummary.value = echoRepository.loadSummary(period)
                }
                if (smartEnabled) {
                    _smartCollections.value = echoRepository.computeSmartCollections()
                } else if (_smartCollections.value.isNotEmpty()) {
                    _smartCollections.value = emptyList()
                    if (_browsingSource.value is BrowsingSource.Smart) {
                        _browsingSource.value = BrowsingSource.AllMusic
                        _focusedIndex.value = 0
                    }
                }
            }
        }

        // Auto-sync carousel only when browsing context matches active playback context
        viewModelScope.launch {
            combine(playbackState, displayedCarouselSongs, activeTheme) { pState, displayed, theme ->
                Triple(pState, displayed, theme)
            }.collect { (pState, displayed, theme) ->
                val playingId = pState.currentSong?.id
                if (playingId != null) {
                    val sameContext = isBrowseSameAsPlayback(pState.activePlaybackCollectionId)
                    val trackChanged = playingId != lastSyncedPlayingSongId
                    val shouldInitialSync = !hasSyncedInitialFocus
                    if (shouldInitialSync || trackChanged) {
                        val idx = displayed.indexOfFirst { it.id == playingId }
                        if (idx >= 0 && sameContext) {
                            lastSyncedPlayingSongId = playingId
                            if ((shouldInitialSync || pendingUserSkipSync || theme.behavior.autoSyncCarouselOnTrackChange) && !_isCarouselDragging.value) {
                                _focusedIndex.value = idx
                            }
                            if (shouldInitialSync) {
                                hasSyncedInitialFocus = true
                            }
                            pendingUserSkipSync = false
                        } else if (trackChanged) {
                            lastSyncedPlayingSongId = playingId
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

    private fun isBrowseSameAsPlayback(activePlaybackCollectionId: String?): Boolean {
        return when (val browse = _browsingSource.value) {
            is BrowsingSource.AllMusic -> activePlaybackCollectionId == null
            is BrowsingSource.CustomCollection -> activePlaybackCollectionId == browse.collectionId
            is BrowsingSource.Smart -> activePlaybackCollectionId == browse.type.id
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
        val songs = displayedCarouselSongs.value
        if (songs.isEmpty()) return
        val clamped = index.coerceIn(0, songs.lastIndex)
        _focusedIndex.value = clamped
        if (activeTheme.value.behavior.playOnSwipe && isBrowseSameAsPlayback(playbackState.value.activePlaybackCollectionId)) {
            playbackController.playSongAt(clamped)
        }
    }

    fun onFocusedCardTapped(index: Int) {
        val songs = displayedCarouselSongs.value
        val tappedSong = songs.getOrNull(index) ?: return
        val playing = playbackState.value
        val browse = _browsingSource.value
        val sameContext = isBrowseSameAsPlayback(playing.activePlaybackCollectionId)

        if (sameContext && playing.currentSong?.id == tappedSong.id) {
            playbackController.togglePlayPause()
            return
        }

        when (browse) {
            is BrowsingSource.AllMusic -> {
                if (!sameContext) {
                    playbackController.playFromCollection(
                        collectionId = null,
                        collectionName = null,
                        songs = songs,
                        startIndex = index
                    )
                } else {
                    playbackController.playSongAt(index)
                }
            }

            is BrowsingSource.CustomCollection -> {
                playbackController.playFromCollection(
                    collectionId = browse.collectionId,
                    collectionName = browse.name,
                    songs = songs,
                    startIndex = index
                )
            }

            is BrowsingSource.Smart -> {
                playbackController.playFromCollection(
                    collectionId = browse.type.id,
                    collectionName = browse.type.displayName,
                    songs = songs,
                    startIndex = index
                )
            }
        }
    }

    fun onCarouselDragStateChanged(dragging: Boolean) {
        _isCarouselDragging.value = dragging
    }

    fun onPlaybackBarTapped() {
        val playing = playbackState.value
        val playingId = playing.currentSong?.id ?: return
        val activeColId = playing.activePlaybackCollectionId
        if (!isBrowseSameAsPlayback(activeColId)) {
            if (activeColId == null) {
                _browsingSource.value = BrowsingSource.AllMusic
            } else {
                val matchCol = collections.value.firstOrNull { it.id == activeColId }
                val matchSmart = smartCollections.value.firstOrNull { it.type.id == activeColId }
                _browsingSource.value = when {
                    matchCol != null -> BrowsingSource.CustomCollection(matchCol.id, matchCol.name)
                    matchSmart != null -> BrowsingSource.Smart(matchSmart.type)
                    else -> BrowsingSource.AllMusic
                }
            }
        }
        val list = if (activeColId == null) queueSongs.value else displayedCarouselSongs.value
        val idx = list.indexOfFirst { it.id == playingId }
        if (idx >= 0) {
            _focusedIndex.value = idx
        }
    }

    fun togglePlayPause() = playbackController.togglePlayPause()

    fun skipNext() {
        pendingUserSkipSync = isBrowseSameAsPlayback(playbackState.value.activePlaybackCollectionId)
        playbackController.skipNext()
        if (pendingUserSkipSync) {
            val idx = playbackState.value.currentQueueIndex
            if (idx >= 0) _focusedIndex.value = idx
        }
    }

    fun skipPrevious() {
        pendingUserSkipSync = isBrowseSameAsPlayback(playbackState.value.activePlaybackCollectionId)
        playbackController.skipPrevious()
        if (pendingUserSkipSync) {
            val idx = playbackState.value.currentQueueIndex
            if (idx >= 0) _focusedIndex.value = idx
        }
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
        if (isBrowseSameAsPlayback(playbackState.value.activePlaybackCollectionId)) {
            syncCarouselToPlayingOrAnchor(prevFocusedId)
        }
        showPlaybackCue(playbackState.value.shuffleMode.label)
    }

    fun setShuffleMode(mode: ShuffleMode) {
        val prevFocusedId = focusedSong.value?.id
        playbackController.setShuffleMode(
            mode = mode,
            fallbackAnchorSongId = prevFocusedId
        )
        if (isBrowseSameAsPlayback(playbackState.value.activePlaybackCollectionId)) {
            syncCarouselToPlayingOrAnchor(prevFocusedId)
        }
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
            delay(1800L)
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
        if (enabled) {
            _browsingSource.value = BrowsingSource.AllMusic
            viewModelScope.launch { settingsDataStore.saveBrowseCollectionId(null) }
        }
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

    // ---- Collections Actions ----

    fun openCollections() {
        _isSettingsOpen.value = false
        _isSearchOpen.value = false
        _isEchoOpen.value = false
        _isLayoutEditorOpen.value = false
        _editingCollectionId.value = null
        _isCollectionsOpen.value = true
        if (!echoPrefs.value.collectionsHintDismissed) {
            viewModelScope.launch { settingsDataStore.dismissCollectionsHint() }
        }
    }

    fun closeCollections() {
        _isCollectionsOpen.value = false
        _editingCollectionId.value = null
    }

    fun setEditingCollectionId(id: String?) {
        _editingCollectionId.value = id
    }

    fun selectBrowseSource(source: BrowsingSource) {
        _browsingSource.value = source
        _focusedIndex.value = 0
        viewModelScope.launch {
            val id = (source as? BrowsingSource.CustomCollection)?.collectionId
            settingsDataStore.saveBrowseCollectionId(id)
        }
        // Only updates carousel browsing — never interrupts current playback!
        val playingColId = playbackState.value.activePlaybackCollectionId
        if (!isBrowseSameAsPlayback(playingColId) && playbackState.value.isPlaying) {
            showPlaybackCue("Browsing ${source.label}")
        }
    }

    fun playAllMusic() {
        val all = allLibrarySongs.value
        if (all.isEmpty()) return
        _browsingSource.value = BrowsingSource.AllMusic
        _focusedIndex.value = 0
        viewModelScope.launch { settingsDataStore.saveBrowseCollectionId(null) }
        playbackController.playFromCollection(
            collectionId = null,
            collectionName = null,
            songs = all,
            startIndex = 0
        )
        showPlaybackCue("Playing All music")
    }

    fun playCollection(collection: MusicCollection, shuffle: Boolean) {
        if (collection.availableSongs.isEmpty()) {
            showPlaybackCue("This collection is empty.")
            return
        }
        _browsingSource.value = BrowsingSource.CustomCollection(collection.id, collection.name)
        viewModelScope.launch { settingsDataStore.saveBrowseCollectionId(collection.id) }
        val startIdx = if (shuffle) (0 until collection.availableSongs.size).random() else 0
        _focusedIndex.value = startIdx
        playbackController.playFromCollection(
            collectionId = collection.id,
            collectionName = collection.name,
            songs = collection.availableSongs,
            startIndex = startIdx,
            shuffleOverride = if (shuffle) ShuffleMode.SHUFFLE else ShuffleMode.OFF
        )
        closeCollections()
        showPlaybackCue(if (shuffle) "Shuffling ${collection.name}" else "Playing ${collection.name}")
    }

    fun playCollectionTrack(collection: MusicCollection, index: Int) {
        if (index !in collection.availableSongs.indices) return
        _browsingSource.value = BrowsingSource.CustomCollection(collection.id, collection.name)
        viewModelScope.launch { settingsDataStore.saveBrowseCollectionId(collection.id) }
        _focusedIndex.value = index
        playbackController.playFromCollection(
            collectionId = collection.id,
            collectionName = collection.name,
            songs = collection.availableSongs,
            startIndex = index
        )
        closeCollections()
    }

    fun playSmartCollection(smart: SmartCollection, shuffle: Boolean) {
        if (smart.songs.isEmpty()) return
        _browsingSource.value = BrowsingSource.Smart(smart.type)
        val startIdx = if (shuffle) (0 until smart.songs.size).random() else 0
        _focusedIndex.value = startIdx
        playbackController.playFromCollection(
            collectionId = smart.type.id,
            collectionName = smart.type.displayName,
            songs = smart.songs,
            startIndex = startIdx,
            shuffleOverride = if (shuffle) ShuffleMode.SHUFFLE else ShuffleMode.OFF
        )
        closeCollections()
        showPlaybackCue("Playing ${smart.type.displayName}")
    }

    fun openCreateCollectionDialog(defaultName: String = "", initialSongIds: List<String> = emptyList()) {
        _pickedCollectionCoverUri.value = null
        _collectionEditorState.value = CollectionEditorState.Create(
            defaultName = defaultName,
            initialSongIds = initialSongIds
        )
    }

    fun openRenameCollectionDialog(collection: MusicCollection) {
        _pickedCollectionCoverUri.value = null
        _collectionEditorState.value = CollectionEditorState.Rename(collection)
    }

    fun openAddSongsDialog(collection: MusicCollection) {
        _pickedCollectionCoverUri.value = null
        _collectionEditorState.value = CollectionEditorState.AddSongs(collection)
    }

    fun openAddSongsForCurrentEmptyBrowseCollection() {
        val current = _browsingSource.value as? BrowsingSource.CustomCollection ?: return
        val col = collections.value.firstOrNull { it.id == current.collectionId } ?: return
        openAddSongsDialog(col)
    }

    fun dismissCollectionEditor() {
        _collectionEditorState.value = null
        _pickedCollectionCoverUri.value = null
    }

    fun onCollectionCoverPicked(uriString: String) {
        _pickedCollectionCoverUri.value = uriString
    }

    fun confirmCollectionEditor(name: String, coverUri: String?, selectedSongIds: List<String>) {
        val state = _collectionEditorState.value ?: return
        dismissCollectionEditor()
        viewModelScope.launch {
            when (state) {
                is CollectionEditorState.Create -> {
                    val result = collectionRepository.createCollection(
                        name = name,
                        coverReference = coverUri,
                        initialTrackIds = selectedSongIds
                    )
                    result.onSuccess {
                        showPlaybackCue("Created \"$name\"")
                    }.onFailure {
                        showPlaybackCue(it.message ?: "Could not create collection.")
                    }
                }

                is CollectionEditorState.Rename -> {
                    collectionRepository.renameCollection(
                        collectionId = state.collection.id,
                        newName = name,
                        coverReference = coverUri,
                        updateCover = coverUri != state.collection.coverReference
                    ).onSuccess {
                        showPlaybackCue("Renamed to \"$name\"")
                    }
                }

                is CollectionEditorState.AddSongs -> {
                    val currentIds = state.collection.orderedTrackIds.toSet()
                    val toAdd = selectedSongIds.filterNot { it in currentIds }
                    val toRemove = currentIds.filterNot { it in selectedSongIds }
                    if (toAdd.isNotEmpty()) {
                        collectionRepository.addTracksToCollection(state.collection.id, toAdd)
                    }
                    toRemove.forEach { trackId ->
                        collectionRepository.removeTrackFromCollection(state.collection.id, trackId)
                    }
                    if (name != state.collection.name || coverUri != state.collection.coverReference) {
                        collectionRepository.renameCollection(
                            collectionId = state.collection.id,
                            newName = name,
                            coverReference = coverUri,
                            updateCover = coverUri != state.collection.coverReference
                        )
                    }
                    showPlaybackCue("Updated ${state.collection.name}")
                }
            }
        }
    }

    fun requestDeleteCollection(collection: MusicCollection) {
        _confirmDeleteCollection.value = collection
    }

    fun dismissDeleteCollection() {
        _confirmDeleteCollection.value = null
    }

    fun confirmDeleteCollection() {
        val target = _confirmDeleteCollection.value ?: return
        _confirmDeleteCollection.value = null
        if (_editingCollectionId.value == target.id) {
            _editingCollectionId.value = null
        }
        playbackController.onActiveCollectionDeleted(target.id)
        viewModelScope.launch {
            collectionRepository.deleteCollection(target.id)
            showPlaybackCue("Deleted \"${target.name}\"")
        }
    }

    fun removeSongFromCollection(collectionId: String, trackId: String) {
        viewModelScope.launch {
            collectionRepository.removeTrackFromCollection(collectionId, trackId)
            showPlaybackCue("Removed from collection")
        }
    }

    fun reorderCollectionTracks(collectionId: String, orderedTrackIds: List<String>) {
        viewModelScope.launch {
            collectionRepository.reorderTracks(collectionId, orderedTrackIds)
        }
    }

    fun toggleTrackMembership(songId: String, collectionId: String, shouldBeMember: Boolean) {
        viewModelScope.launch {
            collectionRepository.setTrackMembership(songId, collectionId, shouldBeMember)
            val colName = collections.value.firstOrNull { it.id == collectionId }?.name ?: "collection"
            showPlaybackCue(if (shouldBeMember) "Added to $colName" else "Removed from $colName")
        }
    }

    // ---- AI Genre Sorting & Mood Playlist Actions ----

    fun startAiGenreSort() {
        val songs = allLibrarySongs.value
        if (songs.isEmpty()) {
            _aiPlaylistState.value = AiPlaylistState.Error(
                message = "Add a music folder first to sort songs by genre.",
                retryAction = AiRetryAction.SortByGenre
            )
            return
        }
        activeAiJob?.cancel()
        val totalTracks = songs.size
        val totalBatches = ((totalTracks + AiPlaylistPlanner.GENRE_BATCH_SIZE - 1) / AiPlaylistPlanner.GENRE_BATCH_SIZE)
            .coerceAtLeast(1)
        _aiPlaylistState.value = AiPlaylistState.RunningGenreSort(
            completedTracks = 0,
            totalTracks = totalTracks,
            currentBatch = 1,
            totalBatches = totalBatches
        )

        activeAiJob = viewModelScope.launch {
            val createdIds = linkedSetOf<String>()
            val updatedIds = linkedSetOf<String>()
            var totalAdded = 0
            try {
                aiPlaylistRepository.sortLibraryByGenre(
                    songs = songs,
                    onProgress = { progress ->
                        _aiPlaylistState.value = AiPlaylistState.RunningGenreSort(
                            completedTracks = progress.completedTracks,
                            totalTracks = progress.totalTracks,
                            currentBatch = progress.currentBatch,
                            totalBatches = progress.totalBatches
                        )
                    },
                    onBatchCompleted = { validatedBuckets ->
                        val summary = collectionRepository.mergeGenreBuckets(validatedBuckets)
                        createdIds.addAll(summary.createdIds)
                        updatedIds.addAll(summary.updatedIds)
                        totalAdded += summary.addedTrackCount
                    }
                )
                val updatedOnlyCount = updatedIds.count { it !in createdIds }
                val message = AiPlaylistPlanner.buildGenreSummaryMessage(
                    createdCount = createdIds.size,
                    updatedCount = updatedOnlyCount,
                    organizedTrackCount = totalAdded
                )
                _aiPlaylistState.value = AiPlaylistState.Success(
                    message = message,
                    affectedCollectionIds = (createdIds + updatedIds).toList()
                )
            } catch (e: CancellationException) {
                _aiPlaylistState.value = if (totalAdded > 0) {
                    val updatedOnlyCount = updatedIds.count { it !in createdIds }
                    AiPlaylistState.Success(
                        message = "Stopped early. Saved $totalAdded sorted ${if (totalAdded == 1) "track" else "tracks"} across ${createdIds.size + updatedOnlyCount} playlists.",
                        affectedCollectionIds = (createdIds + updatedIds).toList()
                    )
                } else {
                    AiPlaylistState.Idle
                }
                throw e
            } catch (e: Exception) {
                android.util.Log.e("MorphViewModel", "AI genre sorting failed", e)
                _aiPlaylistState.value = AiPlaylistState.Error(
                    message = AiPlaylistPlanner.extractErrorMessage(e),
                    retryAction = AiRetryAction.SortByGenre
                )
            }
        }
    }

    fun openMoodPlaylistDialog() {
        _moodDialogError.value = null
        _isMoodDialogOpen.value = true
    }

    fun dismissMoodPlaylistDialog() {
        if (_aiPlaylistState.value is AiPlaylistState.RunningMoodPlaylist) return
        _isMoodDialogOpen.value = false
        _moodDialogError.value = null
    }

    fun createMoodPlaylist(moodPrompt: String) {
        val trimmed = moodPrompt.trim()
        if (trimmed.isEmpty()) {
            _moodDialogError.value = "Describe a mood or pick a quick idea."
            return
        }
        val songs = allLibrarySongs.value
        if (songs.isEmpty()) {
            _moodDialogError.value = "Add a music folder first so AI can pick songs."
            return
        }
        activeAiJob?.cancel()
        _moodDialogError.value = null
        _aiPlaylistState.value = AiPlaylistState.RunningMoodPlaylist(moodPrompt = trimmed)

        activeAiJob = viewModelScope.launch {
            try {
                val draft = aiPlaylistRepository.createMoodPlaylist(
                    moodPrompt = trimmed,
                    songs = songs
                )
                if (draft.trackIds.isEmpty()) {
                    _moodDialogError.value = "No songs clearly matched \"$trimmed\". Try a broader mood."
                    _aiPlaylistState.value = AiPlaylistState.Idle
                    return@launch
                }
                val result = collectionRepository.createCollection(
                    name = draft.name,
                    coverReference = null,
                    initialTrackIds = draft.trackIds
                )
                result.onSuccess { newId ->
                    _isMoodDialogOpen.value = false
                    _moodDialogError.value = null
                    val count = draft.trackIds.size
                    _aiPlaylistState.value = AiPlaylistState.Success(
                        message = "Created \"${draft.name}\" with $count ${if (count == 1) "track" else "tracks"}.",
                        affectedCollectionIds = listOf(newId)
                    )
                    showPlaybackCue("Created \"${draft.name}\"")
                }.onFailure { err ->
                    val msg = err.message ?: "Could not save mood playlist."
                    _moodDialogError.value = msg
                    _aiPlaylistState.value = AiPlaylistState.Error(
                        message = msg,
                        retryAction = AiRetryAction.CreateMood(trimmed)
                    )
                }
            } catch (e: CancellationException) {
                _aiPlaylistState.value = AiPlaylistState.Idle
                throw e
            } catch (e: Exception) {
                android.util.Log.e("MorphViewModel", "AI mood playlist creation failed", e)
                val msg = AiPlaylistPlanner.extractErrorMessage(e)
                _moodDialogError.value = msg
                _aiPlaylistState.value = AiPlaylistState.Error(
                    message = msg,
                    retryAction = AiRetryAction.CreateMood(trimmed)
                )
            }
        }
    }

    fun cancelAiTask() {
        activeAiJob?.cancel()
        activeAiJob = null
        _moodDialogError.value = null
    }

    fun retryLastAiAction() {
        val current = _aiPlaylistState.value as? AiPlaylistState.Error ?: return
        when (val action = current.retryAction) {
            AiRetryAction.SortByGenre -> startAiGenreSort()
            is AiRetryAction.CreateMood -> {
                _isMoodDialogOpen.value = true
                createMoodPlaylist(action.moodPrompt)
            }
        }
    }

    fun dismissAiStatus() {
        _aiPlaylistState.value = AiPlaylistState.Idle
        _moodDialogError.value = null
    }

    // ---- Contextual Song Menu ----

    fun openSongContextMenu(song: Song) {
        _contextMenuSong.value = song
    }

    fun closeSongContextMenu() {
        _contextMenuSong.value = null
    }

    fun openAddToCollectionForSong(song: Song) {
        _addToCollectionSong.value = song
    }

    fun closeAddToCollection() {
        _addToCollectionSong.value = null
    }

    fun openSongDetails(song: Song) {
        _songDetailsTarget.value = song
    }

    fun closeSongDetails() {
        _songDetailsTarget.value = null
    }

    fun playNextSong(song: Song) {
        playbackController.playNext(song)
        showPlaybackCue("Playing next: ${song.title}")
    }

    fun playSongNowFromMenu(song: Song) {
        selectSongFromSearch(song)
    }

    val currentBrowseCollectionName: String?
        get() = (_browsingSource.value as? BrowsingSource.CustomCollection)?.name

    fun removeFromCurrentBrowseCollection(song: Song) {
        val current = _browsingSource.value as? BrowsingSource.CustomCollection ?: return
        removeSongFromCollection(current.collectionId, song.id)
    }

    // ---- Echo Actions ----

    fun openEcho() {
        _isSettingsOpen.value = false
        _isSearchOpen.value = false
        _isCollectionsOpen.value = false
        _isLayoutEditorOpen.value = false
        _isEchoOpen.value = true
        viewModelScope.launch {
            if (!echoPrefs.value.echoHintDismissed) {
                settingsDataStore.dismissEchoHint()
            }
            _echoSummary.value = echoRepository.loadSummary(_echoPeriod.value)
        }
    }

    fun closeEcho() {
        _isEchoOpen.value = false
    }

    fun selectEchoPeriod(period: EchoPeriod) {
        _echoPeriod.value = period
        viewModelScope.launch {
            _echoSummary.value = echoRepository.loadSummary(period)
        }
    }

    fun onEchoSongTapped(trackId: String, isAvailable: Boolean) {
        if (!isAvailable) {
            showPlaybackCue("This song is no longer in your library.")
            return
        }
        val song = allLibrarySongs.value.firstOrNull { it.id == trackId }
        if (song == null) {
            showPlaybackCue("This song is no longer in your library.")
            return
        }
        _isEchoOpen.value = false
        val all = allLibrarySongs.value
        val idx = all.indexOfFirst { it.id == trackId }.coerceAtLeast(0)
        _browsingSource.value = BrowsingSource.AllMusic
        _focusedIndex.value = idx
        playbackController.playFromCollection(
            collectionId = null,
            collectionName = null,
            songs = all,
            startIndex = idx
        )
    }

    fun saveTracksAsCollection(defaultName: String, trackIds: List<String>) {
        openCreateCollectionDialog(defaultName = defaultName, initialSongIds = trackIds)
    }

    fun setEchoTrackingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setEchoTrackingEnabled(enabled)
            showPlaybackCue(if (enabled) "Echo tracking on" else "Echo tracking paused")
        }
    }

    fun setShowSmartCollections(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setShowSmartCollections(enabled)
            showPlaybackCue(if (enabled) "Smart collections enabled" else "Smart collections hidden")
        }
    }

    fun dismissEchoHint() {
        viewModelScope.launch { settingsDataStore.dismissEchoHint() }
    }

    fun dismissCollectionsHint() {
        viewModelScope.launch { settingsDataStore.dismissCollectionsHint() }
    }

    fun requestClearEchoHistory() {
        _confirmClearEcho.value = true
    }

    fun dismissClearEchoHistory() {
        _confirmClearEcho.value = false
    }

    fun confirmClearEchoHistory() {
        _confirmClearEcho.value = false
        viewModelScope.launch {
            echoRepository.clearListeningHistory()
            _echoSummary.value = echoRepository.loadSummary(_echoPeriod.value)
            _smartCollections.value = emptyList()
            showPlaybackCue("Listening history cleared")
        }
    }

    suspend fun exportEchoDataJson(): String = echoRepository.exportListeningDataJson()

    // ---- Search / Settings / Theme ----

    fun openSearch() {
        _isSettingsOpen.value = false
        _isLayoutEditorOpen.value = false
        _isCollectionsOpen.value = false
        _isEchoOpen.value = false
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
        val all = allLibrarySongs.value
        val activeColId = playbackState.value.activePlaybackCollectionId
        var songs = queueSongs.value
        var idx = songs.indexOfFirst { it.id == song.id }

        if (idx < 0 || activeColId != null) {
            if (playbackState.value.favoritesOnlyMode) {
                playbackController.setFavoritesOnlyMode(enabled = false, fallbackAnchorSongId = song.id)
                viewModelScope.launch { settingsDataStore.setFavoritesOnlyMode(false) }
            }
            val fullIdx = all.indexOfFirst { it.id == song.id }
            if (fullIdx >= 0) {
                _browsingSource.value = BrowsingSource.AllMusic
                _focusedIndex.value = fullIdx
                playbackController.playFromCollection(
                    collectionId = null,
                    collectionName = null,
                    songs = all,
                    startIndex = fullIdx
                )
            }
            closeSearch()
            return
        }

        if (idx >= 0) {
            _browsingSource.value = BrowsingSource.AllMusic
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
        _isCollectionsOpen.value = false
        _isEchoOpen.value = false
        _isSettingsOpen.value = true
    }

    fun closeSettings() {
        _isSettingsOpen.value = false
        _importExportStatus.value = null
    }

    fun enterLayoutEditor() {
        _isSearchOpen.value = false
        _isSettingsOpen.value = false
        _isCollectionsOpen.value = false
        _isEchoOpen.value = false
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
