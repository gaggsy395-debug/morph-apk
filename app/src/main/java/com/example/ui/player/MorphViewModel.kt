package com.example.ui.player

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MorphApplication
import com.example.core.utilities.SearchQueryNormalizer
import com.example.data.providers.ProviderResult
import com.example.data.settings.StoredEchoPrefs
import com.example.domain.models.AlbumDetail
import com.example.domain.models.AlbumSummary
import com.example.domain.models.AppLibraryMode
import com.example.domain.models.ArtistDetail
import com.example.domain.models.ArtistSummary
import com.example.domain.models.AudioQuality
import com.example.domain.models.BrowsingSource
import com.example.domain.models.CacheUsageSummary
import com.example.domain.models.EchoPeriod
import com.example.domain.models.EchoSummary
import com.example.domain.models.LyricsData
import com.example.domain.models.MusicCollection
import com.example.domain.models.MusicProviderInfo
import com.example.domain.models.MusicSourceState
import com.example.domain.models.OnlineBrowseTab
import com.example.domain.models.PlaybackState
import com.example.domain.models.RepeatMode
import com.example.domain.models.SearchSourceFilter
import com.example.domain.models.ShuffleMode
import com.example.domain.models.SmartCollection
import com.example.domain.models.Song
import com.example.domain.models.StreamingPreferences
import com.example.domain.models.SubsonicServerConfig
import com.example.domain.models.ThemeConfig
import com.example.domain.models.TrackDownloadState
import com.example.ui.overlays.EditableLayoutElement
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
    private val playbackController = app.playbackController
    private val unifiedMusicRepository = app.unifiedMusicRepository
    private val lyricsRepository = app.lyricsRepository
    private val trackDownloadManager = app.trackDownloadManager

    val activeTheme: StateFlow<ThemeConfig> = themeRepository.activeTheme
    val savedThemes: StateFlow<List<ThemeConfig>> = themeRepository.savedThemes
    val canUndoTheme: StateFlow<Boolean> = themeRepository.canUndo
    val hasUnsavedThemeChanges: StateFlow<Boolean> = themeRepository.hasUnsavedChanges

    val sourceState: StateFlow<MusicSourceState> = musicRepository.sourceState
    val allLibrarySongs: StateFlow<List<Song>> = musicRepository.songs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val remoteTracks: StateFlow<List<Song>> = unifiedMusicRepository.remoteTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloadStates: StateFlow<Map<String, TrackDownloadState>> = trackDownloadManager.downloadStates
    val downloadedSongs: StateFlow<List<Song>> = trackDownloadManager.downloadedSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _downloadedTotalBytes = MutableStateFlow(0L)
    val downloadedTotalBytes: StateFlow<Long> = _downloadedTotalBytes.asStateFlow()
    val favoriteSongIds: StateFlow<Set<String>> = settingsDataStore.favoriteSongIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    val echoPrefs: StateFlow<StoredEchoPrefs> = settingsDataStore.echoPrefs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StoredEchoPrefs())
    val streamingPrefs: StateFlow<StreamingPreferences> = settingsDataStore.streamingPrefs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StreamingPreferences())
    val providerStatuses: StateFlow<List<MusicProviderInfo>> = unifiedMusicRepository.providerStatuses
    val recentSearches: StateFlow<List<String>> = unifiedMusicRepository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    private val _isSearchOpen = MutableStateFlow(false)
    val isSearchOpen: StateFlow<Boolean> = _isSearchOpen.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFavoritesOnly = MutableStateFlow(false)
    val searchFavoritesOnly: StateFlow<Boolean> = _searchFavoritesOnly.asStateFlow()

    private val _searchSourceFilter = MutableStateFlow(SearchSourceFilter.ALL)
    val searchSourceFilter: StateFlow<SearchSourceFilter> = _searchSourceFilter.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    private val _onlineErrorMessage = MutableStateFlow<String?>(null)
    val onlineErrorMessage: StateFlow<String?> = _onlineErrorMessage.asStateFlow()

    private val _hasMoreOnline = MutableStateFlow(false)
    val hasMoreOnline: StateFlow<Boolean> = _hasMoreOnline.asStateFlow()

    private val _onlineSearchTracks = MutableStateFlow<List<Song>>(emptyList())
    private val _trendingTracks = MutableStateFlow<List<Song>>(emptyList())
    val trendingTracks: StateFlow<List<Song>> = _trendingTracks.asStateFlow()

    private val _artistResults = MutableStateFlow<List<ArtistSummary>>(emptyList())
    val artistResults: StateFlow<List<ArtistSummary>> = _artistResults.asStateFlow()

    private val _albumResults = MutableStateFlow<List<AlbumSummary>>(emptyList())
    val albumResults: StateFlow<List<AlbumSummary>> = _albumResults.asStateFlow()

    // Artist & Album detail overlays
    private val _artistDetailOpen = MutableStateFlow(false)
    val artistDetailOpen: StateFlow<Boolean> = _artistDetailOpen.asStateFlow()
    private val _artistDetailLoading = MutableStateFlow(false)
    val artistDetailLoading: StateFlow<Boolean> = _artistDetailLoading.asStateFlow()
    private val _artistDetailError = MutableStateFlow<String?>(null)
    val artistDetailError: StateFlow<String?> = _artistDetailError.asStateFlow()
    private val _artistDetail = MutableStateFlow<ArtistDetail?>(null)
    val artistDetail: StateFlow<ArtistDetail?> = _artistDetail.asStateFlow()

    private val _albumDetailOpen = MutableStateFlow(false)
    val albumDetailOpen: StateFlow<Boolean> = _albumDetailOpen.asStateFlow()
    private val _albumDetailLoading = MutableStateFlow(false)
    val albumDetailLoading: StateFlow<Boolean> = _albumDetailLoading.asStateFlow()
    private val _albumDetailError = MutableStateFlow<String?>(null)
    val albumDetailError: StateFlow<String?> = _albumDetailError.asStateFlow()
    private val _albumDetail = MutableStateFlow<AlbumDetail?>(null)
    val albumDetail: StateFlow<AlbumDetail?> = _albumDetail.asStateFlow()

    // Lyrics overlay
    private val _lyricsOpen = MutableStateFlow(false)
    val lyricsOpen: StateFlow<Boolean> = _lyricsOpen.asStateFlow()
    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading: StateFlow<Boolean> = _lyricsLoading.asStateFlow()
    private val _lyricsData = MutableStateFlow<LyricsData?>(null)
    val lyricsData: StateFlow<LyricsData?> = _lyricsData.asStateFlow()
    private val _lyricsTargetSong = MutableStateFlow<Song?>(null)
    val lyricsTargetSong: StateFlow<Song?> = _lyricsTargetSong.asStateFlow()

    // Separate Local vs Online screens
    private val _libraryMode = MutableStateFlow(AppLibraryMode.LOCAL)
    val libraryMode: StateFlow<AppLibraryMode> = _libraryMode.asStateFlow()

    private val _onlineBrowseTab = MutableStateFlow(OnlineBrowseTab.DISCOVER)
    val onlineBrowseTab: StateFlow<OnlineBrowseTab> = _onlineBrowseTab.asStateFlow()

    private val _onlineCarouselQuery = MutableStateFlow("")
    val onlineCarouselQuery: StateFlow<String> = _onlineCarouselQuery.asStateFlow()

    private val _onlineFocusedIndex = MutableStateFlow(0)
    val onlineFocusedIndex: StateFlow<Int> = _onlineFocusedIndex.asStateFlow()

    private val _isLoadingTrending = MutableStateFlow(false)
    val isLoadingTrending: StateFlow<Boolean> = _isLoadingTrending.asStateFlow()

    private val _trendingErrorMessage = MutableStateFlow<String?>(null)
    val trendingErrorMessage: StateFlow<String?> = _trendingErrorMessage.asStateFlow()

    private val _onlineCarouselSearchTracks = MutableStateFlow<List<Song>>(emptyList())
    private val _isSearchingOnlineCarousel = MutableStateFlow(false)
    private val _onlineCarouselSearchError = MutableStateFlow<String?>(null)
    private val _onlineCarouselHasMore = MutableStateFlow(false)
    val onlineCarouselHasMore: StateFlow<Boolean> = _onlineCarouselHasMore.asStateFlow()

    val isOnlineCarouselLoading: StateFlow<Boolean> = combine(
        _isLoadingTrending,
        _isSearchingOnlineCarousel,
        _onlineCarouselQuery,
        _onlineBrowseTab
    ) { trendingLoad, searchLoad, query, tab ->
        if (tab == OnlineBrowseTab.OFFLINE) false
        else if (query.isBlank()) trendingLoad
        else searchLoad
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val onlineCarouselError: StateFlow<String?> = combine(
        _trendingErrorMessage,
        _onlineCarouselSearchError,
        _onlineCarouselQuery,
        _onlineBrowseTab
    ) { trendingErr, searchErr, query, tab ->
        if (tab == OnlineBrowseTab.OFFLINE) null
        else if (query.isBlank()) trendingErr
        else searchErr
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Settings — Music sources & cache
    private val _subsonicConfig = MutableStateFlow(unifiedMusicRepository.getSubsonicConfig())
    val subsonicConfig: StateFlow<SubsonicServerConfig> = _subsonicConfig.asStateFlow()
    private val _subsonicStatusMessage = MutableStateFlow<String?>(null)
    val subsonicStatusMessage: StateFlow<String?> = _subsonicStatusMessage.asStateFlow()
    private val _subsonicTesting = MutableStateFlow(false)
    val subsonicTesting: StateFlow<Boolean> = _subsonicTesting.asStateFlow()
    private val _cacheUsage = MutableStateFlow(CacheUsageSummary())
    val cacheUsage: StateFlow<CacheUsageSummary> = _cacheUsage.asStateFlow()

    private val localSearchResults: StateFlow<List<Song>> = combine(
        allLibrarySongs,
        searchQuery,
        favoriteSongIds,
        searchFavoritesOnly
    ) { songs, rawQuery, favIds, favOnly ->
        val pool = if (favOnly) songs.filter { it.id in favIds } else songs
        val query = SearchQueryNormalizer.normalizeForMatching(rawQuery)
        if (query.isEmpty()) {
            pool
        } else {
            pool.mapNotNull { song ->
                val titleNorm = SearchQueryNormalizer.normalizeForMatching(song.title)
                val artistNorm = SearchQueryNormalizer.normalizeForMatching(song.artist)
                val albumNorm = SearchQueryNormalizer.normalizeForMatching(song.album)
                val genreNorm = SearchQueryNormalizer.normalizeForMatching(song.genre)
                val rank = when {
                    titleNorm.startsWith(query) -> 0
                    titleNorm.contains(query) -> 1
                    artistNorm.startsWith(query) -> 2
                    artistNorm.contains(query) -> 3
                    albumNorm.contains(query) || genreNorm.contains(query) -> 4
                    SearchQueryNormalizer.matchesSong(song, rawQuery) -> 5
                    else -> -1
                }
                if (rank >= 0) rank to song else null
            }.sortedBy { it.first }.map { it.second }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchResults: StateFlow<List<Song>> = combine(
        localSearchResults,
        _onlineSearchTracks,
        searchSourceFilter,
        searchFavoritesOnly,
        favoriteSongIds
    ) { local, online, sourceFilter, favOnly, favIds ->
        val merged = SearchQueryNormalizer.deduplicatePreferLocal(local + online)
        merged.filter { song ->
            unifiedMusicRepository.filterMatches(sourceFilter, song) &&
                (!favOnly || song.id in favIds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val onlineCarouselTracks: StateFlow<List<Song>> = combine(
        onlineBrowseTab,
        onlineCarouselQuery,
        _trendingTracks,
        _onlineCarouselSearchTracks,
        downloadedSongs,
        playbackState
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val tab = args[0] as OnlineBrowseTab
        val rawQuery = args[1] as String
        @Suppress("UNCHECKED_CAST")
        val trending = args[2] as List<Song>
        @Suppress("UNCHECKED_CAST")
        val searched = args[3] as List<Song>
        @Suppress("UNCHECKED_CAST")
        val downloads = args[4] as List<Song>
        val pState = args[5] as PlaybackState

        val normalizedQuery = SearchQueryNormalizer.normalizeForMatching(rawQuery)
        when (tab) {
            OnlineBrowseTab.OFFLINE -> {
                if (normalizedQuery.isEmpty()) downloads
                else downloads.filter { SearchQueryNormalizer.matchesSong(it, rawQuery) }
            }
            OnlineBrowseTab.DISCOVER -> {
                val base = if (normalizedQuery.isEmpty()) trending else searched
                val playing = pState.currentSong
                if (playing != null && playing.isRemote && normalizedQuery.isEmpty() && base.none { it.id == playing.id }) {
                    listOf(playing) + base
                } else {
                    base
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val focusedSong: StateFlow<Song?> = combine(
        displayedCarouselSongs,
        focusedIndex,
        onlineCarouselTracks,
        onlineFocusedIndex,
        libraryMode
    ) { localSongs, localIdx, onlineSongs, onlineIdx, mode ->
        if (mode == AppLibraryMode.ONLINE) onlineSongs.getOrNull(onlineIdx)
        else localSongs.getOrNull(localIdx)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private var lastSyncedPlayingSongId: String? = null
    private var hasSyncedInitialFocus = false
    private var pendingUserSkipSync = false
    private var hasRestoredBrowseSource = false
    private var cueJob: Job? = null
    private var onlineSearchJob: Job? = null
    private var onlineCarouselSearchJob: Job? = null
    private var onlineCarouselSearchOffset: Int = 0
    private var lastOnlineCarouselQuery: String = ""
    private var onlineSearchOffset: Int = 0
    private var lastOnlineQuery: String = ""
    private var lyricsJob: Job? = null
    private var artistJob: Job? = null
    private var albumJob: Job? = null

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

        // Sync streaming preferences to playback controller
        viewModelScope.launch {
            settingsDataStore.streamingPrefs.collect { prefs ->
                playbackController.setAudioQuality(prefs.audioQuality)
                playbackController.setRadioEnabled(prefs.radioEnabled)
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

        // Sync online carousel focus smoothly when playing online songs skip next/previous
        viewModelScope.launch {
            combine(playbackState, onlineCarouselTracks) { pState, onlineList ->
                pState.currentSong?.id to onlineList
            }.collect { (playingId, onlineList) ->
                if (playingId != null && _libraryMode.value == AppLibraryMode.ONLINE && !_isCarouselDragging.value) {
                    val idx = onlineList.indexOfFirst { it.id == playingId }
                    if (idx >= 0 && idx != _onlineFocusedIndex.value && playbackState.value.activePlaybackCollectionId?.startsWith("online_") == true) {
                        _onlineFocusedIndex.value = idx
                    }
                }
            }
        }

        // Reconcile persisted music folder on app launch
        viewModelScope.launch {
            musicRepository.reconcileOnLaunch()
        }
    }

    // ---- Local / Online Screen Switching & Online Card Carousel ----

    fun selectLibraryMode(mode: AppLibraryMode) {
        if (_libraryMode.value == mode) return
        _libraryMode.value = mode
        if (mode == AppLibraryMode.ONLINE) {
            loadTrendingIfNeeded()
        }
    }

    fun handleOnlineBackPress(): Boolean {
        if (_libraryMode.value != AppLibraryMode.ONLINE) return false
        if (_onlineCarouselQuery.value.isNotEmpty()) {
            clearOnlineCarouselSearch()
            return true
        }
        _libraryMode.value = AppLibraryMode.LOCAL
        return true
    }

    fun selectOnlineTab(tab: OnlineBrowseTab) {
        if (_onlineBrowseTab.value == tab) return
        _onlineBrowseTab.value = tab
        _onlineFocusedIndex.value = 0
        if (tab == OnlineBrowseTab.DISCOVER && _onlineCarouselQuery.value.isBlank()) {
            loadTrendingIfNeeded()
        }
    }

    fun updateOnlineCarouselQuery(query: String) {
        _onlineCarouselQuery.value = query
        onlineCarouselSearchJob?.cancel()
        if (_onlineBrowseTab.value == OnlineBrowseTab.OFFLINE) {
            _onlineFocusedIndex.value = 0
            return
        }
        val trimmed = SearchQueryNormalizer.normalizeForApi(query)
        if (trimmed.length < 2) {
            _onlineCarouselSearchTracks.value = emptyList()
            _onlineCarouselSearchError.value = null
            _onlineCarouselHasMore.value = false
            _isSearchingOnlineCarousel.value = false
            onlineCarouselSearchOffset = 0
            lastOnlineCarouselQuery = ""
            _onlineFocusedIndex.value = 0
            return
        }
        onlineCarouselSearchJob = viewModelScope.launch {
            delay(350L)
            executeOnlineCarouselSearch(trimmed, offset = 0, append = false)
        }
    }

    fun submitOnlineCarouselSearch(query: String) {
        val trimmed = SearchQueryNormalizer.normalizeForApi(query)
        if (trimmed.isEmpty()) return
        if (_onlineBrowseTab.value == OnlineBrowseTab.OFFLINE) return
        viewModelScope.launch {
            unifiedMusicRepository.recordSearchQuery(trimmed)
        }
        if (trimmed.length >= 2) {
            onlineCarouselSearchJob?.cancel()
            onlineCarouselSearchJob = viewModelScope.launch {
                executeOnlineCarouselSearch(trimmed, offset = 0, append = false)
            }
        }
    }

    fun clearOnlineCarouselSearch() {
        onlineCarouselSearchJob?.cancel()
        _onlineCarouselQuery.value = ""
        _onlineCarouselSearchTracks.value = emptyList()
        _onlineCarouselSearchError.value = null
        _onlineCarouselHasMore.value = false
        _isSearchingOnlineCarousel.value = false
        onlineCarouselSearchOffset = 0
        lastOnlineCarouselQuery = ""
        _onlineFocusedIndex.value = 0
    }

    fun retryOnlineCarousel() {
        val trimmed = SearchQueryNormalizer.normalizeForApi(_onlineCarouselQuery.value)
        if (trimmed.length < 2) {
            loadTrendingIfNeeded(force = true)
            return
        }
        onlineCarouselSearchJob?.cancel()
        onlineCarouselSearchJob = viewModelScope.launch {
            executeOnlineCarouselSearch(trimmed, offset = 0, append = false)
        }
    }

    fun loadMoreOnlineCarousel() {
        if (_isSearchingOnlineCarousel.value || !_onlineCarouselHasMore.value || lastOnlineCarouselQuery.isBlank()) return
        onlineCarouselSearchJob?.cancel()
        onlineCarouselSearchJob = viewModelScope.launch {
            executeOnlineCarouselSearch(lastOnlineCarouselQuery, offset = onlineCarouselSearchOffset, append = true)
        }
    }

    private suspend fun executeOnlineCarouselSearch(query: String, offset: Int, append: Boolean) {
        _isSearchingOnlineCarousel.value = true
        if (!append) _onlineCarouselSearchError.value = null
        val res = unifiedMusicRepository.searchOnline(
            query = query,
            offset = offset,
            limit = 20,
            prefs = streamingPrefs.value
        )
        _isSearchingOnlineCarousel.value = false
        lastOnlineCarouselQuery = query
        onlineCarouselSearchOffset = res.nextOffset
        _onlineCarouselHasMore.value = res.hasMoreOnline
        _onlineCarouselSearchError.value = res.errorMessage
        if (append) {
            _onlineCarouselSearchTracks.value = (_onlineCarouselSearchTracks.value + res.tracks).distinctBy { it.id }
        } else {
            _onlineCarouselSearchTracks.value = res.tracks
            _onlineFocusedIndex.value = 0
        }
    }

    fun onOnlineFocusedIndexChanged(index: Int) {
        val list = onlineCarouselTracks.value
        if (list.isEmpty()) return
        _onlineFocusedIndex.value = index.coerceIn(0, list.lastIndex)
    }

    fun onOnlineCardTapped(index: Int) {
        val list = onlineCarouselTracks.value
        val tapped = list.getOrNull(index) ?: return
        val playing = playbackState.value
        if (playing.currentSong?.id == tapped.id && playing.activePlaybackCollectionId?.startsWith("online_") == true) {
            playbackController.togglePlayPause()
            return
        }
        val tab = _onlineBrowseTab.value
        val contextId = when {
            tab == OnlineBrowseTab.OFFLINE -> "online_offline"
            _onlineCarouselQuery.value.isNotBlank() -> "online_search"
            else -> "online_discover"
        }
        val contextLabel = when {
            tab == OnlineBrowseTab.OFFLINE -> "Offline"
            _onlineCarouselQuery.value.isNotBlank() -> "Online search"
            else -> tapped.sourceBadgeLabel
        }
        viewModelScope.launch {
            if (tapped.isRemote) unifiedMusicRepository.persistRemoteTracks(list)
            playbackController.playFromCollection(
                collectionId = contextId,
                collectionName = contextLabel,
                songs = list,
                startIndex = index,
                persistCollectionId = false
            )
        }
        val q = _onlineCarouselQuery.value.trim()
        if (q.length >= 2) {
            viewModelScope.launch { unifiedMusicRepository.recordSearchQuery(q) }
        }
    }

    // ---- Offline Download Actions ----

    fun downloadTrack(song: Song) {
        if (!song.isRemote) return
        trackDownloadManager.downloadTrack(song)
        showPlaybackCue("Downloading ${song.title}…")
    }

    fun cancelDownload(trackId: String) {
        trackDownloadManager.cancelDownload(trackId)
        showPlaybackCue("Download canceled")
    }

    fun removeDownload(trackId: String) {
        trackDownloadManager.removeDownload(trackId)
        showPlaybackCue("Removed offline download")
    }

    fun removeAllDownloads() {
        viewModelScope.launch {
            trackDownloadManager.removeAllDownloads()
            _downloadedTotalBytes.value = 0L
            showPlaybackCue("Removed all offline downloads")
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
        val current = playing.currentSong ?: return
        val playingId = current.id
        if (current.isRemote) {
            _libraryMode.value = AppLibraryMode.ONLINE
            val onlineList = onlineCarouselTracks.value
            val idx = onlineList.indexOfFirst { it.id == playingId }
            if (idx >= 0) {
                _onlineFocusedIndex.value = idx
            } else {
                _onlineBrowseTab.value = OnlineBrowseTab.DISCOVER
                _onlineCarouselQuery.value = ""
                _onlineFocusedIndex.value = 0
            }
            return
        }
        _libraryMode.value = AppLibraryMode.LOCAL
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
            // Ensure any selected remote tracks are persisted before referencing them in a collection
            persistSelectedIfRemote(selectedSongIds)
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
            if (shouldBeMember) {
                persistSelectedIfRemote(listOf(songId))
            }
            collectionRepository.setTrackMembership(songId, collectionId, shouldBeMember)
            val colName = collections.value.firstOrNull { it.id == collectionId }?.name ?: "collection"
            showPlaybackCue(if (shouldBeMember) "Added to $colName" else "Removed from $colName")
        }
    }

    private suspend fun persistSelectedIfRemote(ids: List<String>) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        val candidates = (
            _onlineSearchTracks.value +
                _trendingTracks.value +
                _artistDetail.value?.tracks.orEmpty() +
                _albumDetail.value?.tracks.orEmpty() +
                listOfNotNull(_contextMenuSong.value, _addToCollectionSong.value, playbackState.value.currentSong)
            ).filter { it.isRemote && it.id in idSet }.distinctBy { it.id }
        if (candidates.isNotEmpty()) {
            unifiedMusicRepository.persistRemoteTracks(candidates)
        }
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
        viewModelScope.launch {
            if (song.isRemote) unifiedMusicRepository.persistRemoteTrack(song)
            playbackController.playNext(song)
            showPlaybackCue("Playing next: ${song.title}")
        }
    }

    fun addToQueue(song: Song) {
        viewModelScope.launch {
            if (song.isRemote) unifiedMusicRepository.persistRemoteTrack(song)
            playbackController.addToQueue(song)
            showPlaybackCue("Added to queue: ${song.title}")
        }
    }

    fun startRadio(seed: Song) {
        showPlaybackCue("Starting radio…")
        viewModelScope.launch {
            if (seed.isRemote) unifiedMusicRepository.persistRemoteTrack(seed)
            val related = unifiedMusicRepository.getRelatedTracks(seed, limit = 12)
            playbackController.startRadio(seed, related)
            showPlaybackCue("Radio · ${seed.title}")
        }
    }

    fun retryPlayback() {
        playbackController.retryCurrentTrack()
    }

    fun clearPlaybackError() {
        playbackController.clearPlaybackError()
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
            showPlaybackCue("This song is no longer available.")
            return
        }
        val localMatch = allLibrarySongs.value.firstOrNull { it.id == trackId }
        if (localMatch != null) {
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
            return
        }
        val remoteMatch = remoteTracks.value.firstOrNull { it.id == trackId }
        if (remoteMatch != null) {
            _isEchoOpen.value = false
            playbackController.playFromCollection(
                collectionId = "online_stream:${remoteMatch.id}",
                collectionName = remoteMatch.sourceBadgeLabel,
                songs = listOf(remoteMatch),
                startIndex = 0,
                persistCollectionId = false
            )
            showPlaybackCue("Streaming from ${remoteMatch.sourceBadgeLabel}")
            return
        }
        showPlaybackCue("This song is no longer in your library.")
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

    // ---- Search / Discovery / Artist / Album / Lyrics / Settings / Theme ----

    fun openSearch() {
        _isSettingsOpen.value = false
        _isLayoutEditorOpen.value = false
        _isCollectionsOpen.value = false
        _isEchoOpen.value = false
        _artistDetailOpen.value = false
        _albumDetailOpen.value = false
        _lyricsOpen.value = false
        _searchFavoritesOnly.value = playbackState.value.favoritesOnlyMode
        _isSearchOpen.value = true
        loadTrendingIfNeeded()
    }

    fun closeSearch() {
        onlineSearchJob?.cancel()
        _isSearchOpen.value = false
        _searchQuery.value = ""
        _onlineSearchTracks.value = emptyList()
        _artistResults.value = emptyList()
        _albumResults.value = emptyList()
        _onlineErrorMessage.value = null
        _hasMoreOnline.value = false
        _isSearchingOnline.value = false
        onlineSearchOffset = 0
        lastOnlineQuery = ""
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        onlineSearchJob?.cancel()
        val trimmed = SearchQueryNormalizer.normalizeForApi(query)
        if (trimmed.length < 2) {
            _onlineSearchTracks.value = emptyList()
            _artistResults.value = emptyList()
            _albumResults.value = emptyList()
            _onlineErrorMessage.value = null
            _hasMoreOnline.value = false
            _isSearchingOnline.value = false
            onlineSearchOffset = 0
            lastOnlineQuery = ""
            return
        }
        if (_searchSourceFilter.value == SearchSourceFilter.LOCAL) return
        onlineSearchJob = viewModelScope.launch {
            delay(350L)
            executeOnlineSearch(trimmed, offset = 0, append = false)
        }
    }

    fun submitSearchQuery(query: String) {
        val trimmed = SearchQueryNormalizer.normalizeForApi(query)
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            unifiedMusicRepository.recordSearchQuery(trimmed)
        }
        if (_searchSourceFilter.value != SearchSourceFilter.LOCAL && trimmed.length >= 2) {
            onlineSearchJob?.cancel()
            onlineSearchJob = viewModelScope.launch {
                executeOnlineSearch(trimmed, offset = 0, append = false)
            }
        }
    }

    fun setSearchSourceFilter(filter: SearchSourceFilter) {
        _searchSourceFilter.value = filter
        val trimmed = SearchQueryNormalizer.normalizeForApi(_searchQuery.value)
        if (filter != SearchSourceFilter.LOCAL && trimmed.length >= 2 && _onlineSearchTracks.value.isEmpty()) {
            onlineSearchJob?.cancel()
            onlineSearchJob = viewModelScope.launch {
                executeOnlineSearch(trimmed, offset = 0, append = false)
            }
        } else if (filter != SearchSourceFilter.LOCAL && trimmed.isEmpty()) {
            loadTrendingIfNeeded()
        }
    }

    fun retryOnlineSearch() {
        val trimmed = SearchQueryNormalizer.normalizeForApi(_searchQuery.value)
        if (trimmed.length < 2) {
            loadTrendingIfNeeded(force = true)
            return
        }
        onlineSearchJob?.cancel()
        onlineSearchJob = viewModelScope.launch {
            executeOnlineSearch(trimmed, offset = 0, append = false)
        }
    }

    fun loadMoreOnlineResults() {
        if (_isSearchingOnline.value || !_hasMoreOnline.value || lastOnlineQuery.isBlank()) return
        onlineSearchJob?.cancel()
        onlineSearchJob = viewModelScope.launch {
            executeOnlineSearch(lastOnlineQuery, offset = onlineSearchOffset, append = true)
        }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch {
            unifiedMusicRepository.deleteSearchQuery(query)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            unifiedMusicRepository.clearSearchHistory()
            showPlaybackCue("Search history cleared")
        }
    }

    private fun loadTrendingIfNeeded(force: Boolean = false) {
        val prefs = streamingPrefs.value
        if (!prefs.audiusEnabled) {
            _trendingTracks.value = emptyList()
            _trendingErrorMessage.value = "Online catalog is turned off in Settings."
            _isLoadingTrending.value = false
            return
        }
        if (!force && _trendingTracks.value.isNotEmpty()) return
        _isLoadingTrending.value = true
        _trendingErrorMessage.value = null
        viewModelScope.launch {
            when (val res = unifiedMusicRepository.getTrendingOnline(limit = 18)) {
                is ProviderResult.Success -> {
                    _trendingTracks.value = res.value
                    _trendingErrorMessage.value = if (res.value.isEmpty()) "No online suggestions available right now." else null
                }
                is ProviderResult.Error -> {
                    _trendingErrorMessage.value = res.failure.userMessage
                    if (_searchQuery.value.isBlank() && _searchSourceFilter.value == SearchSourceFilter.ONLINE) {
                        _onlineErrorMessage.value = res.failure.userMessage
                    }
                }
            }
            _isLoadingTrending.value = false
        }
    }

    private suspend fun executeOnlineSearch(query: String, offset: Int, append: Boolean) {
        val prefs = streamingPrefs.value
        _isSearchingOnline.value = true
        if (!append) _onlineErrorMessage.value = null
        val res = unifiedMusicRepository.searchOnline(
            query = query,
            offset = offset,
            limit = 20,
            prefs = prefs
        )
        _isSearchingOnline.value = false
        lastOnlineQuery = query
        onlineSearchOffset = res.nextOffset
        _hasMoreOnline.value = res.hasMoreOnline
        _onlineErrorMessage.value = res.errorMessage
        if (append) {
            _onlineSearchTracks.value = (_onlineSearchTracks.value + res.tracks).distinctBy { it.id }
            _artistResults.value = (_artistResults.value + res.artists).distinctBy { "${it.providerId}:${it.artistId}" }
            _albumResults.value = (_albumResults.value + res.albums).distinctBy { "${it.providerId}:${it.albumId}" }
        } else {
            _onlineSearchTracks.value = res.tracks
            _artistResults.value = res.artists
            _albumResults.value = res.albums
        }
    }

    fun setSearchFavoritesOnly(favoritesOnly: Boolean) {
        _searchFavoritesOnly.value = favoritesOnly
    }

    fun selectSongFromSearch(song: Song) {
        if (song.isRemote) {
            val contextTracks = buildList {
                addAll(searchResults.value.filter { it.isRemote })
                if (none { it.id == song.id }) {
                    addAll(_trendingTracks.value.filter { it.isRemote })
                }
                if (none { it.id == song.id }) add(song)
            }.distinctBy { it.id }
            val startIndex = contextTracks.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
            _libraryMode.value = AppLibraryMode.ONLINE
            _onlineBrowseTab.value = OnlineBrowseTab.DISCOVER
            _onlineCarouselSearchTracks.value = contextTracks
            _onlineCarouselQuery.value = _searchQuery.value
            _onlineFocusedIndex.value = startIndex
            viewModelScope.launch {
                unifiedMusicRepository.persistRemoteTrack(song)
                playbackController.playFromCollection(
                    collectionId = "online_stream:${song.providerId}",
                    collectionName = song.sourceBadgeLabel,
                    songs = contextTracks,
                    startIndex = startIndex,
                    persistCollectionId = false
                )
            }
            val q = _searchQuery.value.trim()
            if (q.length >= 2) {
                viewModelScope.launch { unifiedMusicRepository.recordSearchQuery(q) }
            }
            closeSearch()
            showPlaybackCue(
                if (trackDownloadManager.isDownloaded(song.id)) "Playing offline copy"
                else "Streaming from ${song.sourceBadgeLabel}"
            )
            return
        }

        val all = allLibrarySongs.value
        val activeColId = playbackState.value.activePlaybackCollectionId
        val songs = queueSongs.value
        val idx = songs.indexOfFirst { it.id == song.id }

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

    fun playTrackListFromDetail(title: String, tracks: List<Song>, startIndex: Int, shuffle: Boolean) {
        if (tracks.isEmpty()) return
        val clamped = startIndex.coerceIn(0, tracks.lastIndex)
        val finalIdx = if (shuffle) (0 until tracks.size).random() else clamped
        viewModelScope.launch {
            unifiedMusicRepository.persistRemoteTracks(tracks)
            playbackController.playFromCollection(
                collectionId = "detail:${title.lowercase().replace(" ", "_")}",
                collectionName = title,
                songs = tracks,
                startIndex = finalIdx,
                shuffleOverride = if (shuffle) ShuffleMode.SHUFFLE else ShuffleMode.OFF,
                persistCollectionId = false
            )
        }
        closeArtistDetail()
        closeAlbumDetail()
        showPlaybackCue(if (shuffle) "Shuffling $title" else "Playing $title")
    }

    fun saveRemoteListAsCollection(defaultName: String, tracks: List<Song>) {
        viewModelScope.launch {
            unifiedMusicRepository.persistRemoteTracks(tracks)
            openCreateCollectionDialog(defaultName = defaultName, initialSongIds = tracks.map { it.id })
        }
    }

    // ---- Artist & Album Detail Overlays ----

    fun openArtistForSong(song: Song) {
        val artistId = song.artistId?.takeIf { it.isNotBlank() } ?: song.artist
        openArtistById(song.providerId, artistId)
    }

    fun openArtistSummary(summary: ArtistSummary) {
        openArtistById(summary.providerId, summary.artistId)
    }

    private fun openArtistById(providerId: String, artistId: String) {
        artistJob?.cancel()
        _artistDetailOpen.value = true
        _artistDetailLoading.value = true
        _artistDetailError.value = null
        _artistDetail.value = null
        artistJob = viewModelScope.launch {
            when (val res = unifiedMusicRepository.getArtistDetail(providerId, artistId)) {
                is ProviderResult.Success -> _artistDetail.value = res.value
                is ProviderResult.Error -> _artistDetailError.value = res.failure.userMessage
            }
            _artistDetailLoading.value = false
        }
    }

    fun closeArtistDetail() {
        artistJob?.cancel()
        _artistDetailOpen.value = false
    }

    fun openAlbumForSong(song: Song) {
        val albumId = song.albumId?.takeIf { it.isNotBlank() } ?: song.album
        openAlbumById(song.providerId, albumId)
    }

    fun openAlbumSummary(summary: AlbumSummary) {
        openAlbumById(summary.providerId, summary.albumId)
    }

    fun openAlbumById(providerId: String, albumId: String) {
        albumJob?.cancel()
        _albumDetailOpen.value = true
        _albumDetailLoading.value = true
        _albumDetailError.value = null
        _albumDetail.value = null
        albumJob = viewModelScope.launch {
            when (val res = unifiedMusicRepository.getAlbumDetail(providerId, albumId)) {
                is ProviderResult.Success -> _albumDetail.value = res.value
                is ProviderResult.Error -> _albumDetailError.value = res.failure.userMessage
            }
            _albumDetailLoading.value = false
        }
    }

    fun closeAlbumDetail() {
        albumJob?.cancel()
        _albumDetailOpen.value = false
    }

    // ---- Lyrics Overlay ----

    fun openLyrics(song: Song) {
        lyricsJob?.cancel()
        _lyricsTargetSong.value = song
        _lyricsOpen.value = true
        _lyricsLoading.value = true
        _lyricsData.value = null
        lyricsJob = viewModelScope.launch {
            _lyricsData.value = lyricsRepository.getLyrics(song)
            _lyricsLoading.value = false
        }
    }

    fun closeLyrics() {
        lyricsJob?.cancel()
        _lyricsOpen.value = false
    }

    // ---- Music Sources, Personal Server, Streaming & Cache Settings ----

    fun toggleAudius(enabled: Boolean) {
        viewModelScope.launch {
            unifiedMusicRepository.setAudiusEnabled(enabled)
            if (!enabled) {
                _trendingTracks.value = emptyList()
            }
            showPlaybackCue(if (enabled) "Online catalog enabled" else "Online catalog off")
        }
    }

    fun toggleSubsonic(enabled: Boolean) {
        viewModelScope.launch {
            unifiedMusicRepository.setSubsonicEnabled(enabled)
            showPlaybackCue(if (enabled) "Personal server enabled" else "Personal server paused")
        }
    }

    fun testAndSaveSubsonic(serverUrl: String, username: String, password: String, displayName: String) {
        if (_subsonicTesting.value) return
        val existingConfig = unifiedMusicRepository.getSubsonicConfig()
        val effectivePassword = password.ifBlank { "" }
        _subsonicTesting.value = true
        _subsonicStatusMessage.value = "Testing connection…"
        viewModelScope.launch {
            if (effectivePassword.isBlank()) {
                _subsonicTesting.value = false
                _subsonicStatusMessage.value = "Enter your server password to test and save."
                return@launch
            }
            val result = unifiedMusicRepository.testSubsonicConnection(serverUrl, username, effectivePassword)
            when (result) {
                is ProviderResult.Success -> {
                    val label = displayName.ifBlank { existingConfig.displayName.ifBlank { "Personal server" } }
                    unifiedMusicRepository.saveAndEnableSubsonic(serverUrl, username, effectivePassword, label)
                    _subsonicConfig.value = unifiedMusicRepository.getSubsonicConfig()
                    _subsonicStatusMessage.value = result.value
                    showPlaybackCue("Connected to $label")
                }
                is ProviderResult.Error -> {
                    _subsonicStatusMessage.value = result.failure.userMessage
                }
            }
            _subsonicTesting.value = false
        }
    }

    fun disconnectSubsonic() {
        viewModelScope.launch {
            unifiedMusicRepository.disconnectSubsonic()
            _subsonicConfig.value = unifiedMusicRepository.getSubsonicConfig()
            _subsonicStatusMessage.value = "Personal server disconnected."
            refreshCacheUsage()
            showPlaybackCue("Personal server disconnected")
        }
    }

    fun selectAudioQuality(quality: AudioQuality) {
        viewModelScope.launch {
            settingsDataStore.setAudioQuality(quality)
            playbackController.setAudioQuality(quality)
            showPlaybackCue("Quality: ${quality.label}")
        }
    }

    fun toggleWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setWifiOnlyStreaming(enabled)
            showPlaybackCue(if (enabled) "Wi-Fi only streaming on" else "Mobile streaming allowed")
        }
    }

    fun toggleDiscoverySuggestions(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setShowDiscoverySuggestions(enabled)
            if (!enabled) _trendingTracks.value = emptyList()
        }
    }

    fun toggleRadioEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setRadioEnabled(enabled)
            playbackController.setRadioEnabled(enabled)
            showPlaybackCue(if (enabled) "MORPH Radio enabled" else "MORPH Radio off")
        }
    }

    fun refreshCacheUsage() {
        viewModelScope.launch {
            _cacheUsage.value = unifiedMusicRepository.getCacheUsage()
            _downloadedTotalBytes.value = trackDownloadManager.getTotalDownloadedBytes()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            _cacheUsage.value = unifiedMusicRepository.clearCache()
            showPlaybackCue("Cache cleared")
        }
    }

    fun openSettings() {
        _isSearchOpen.value = false
        _isLayoutEditorOpen.value = false
        _isCollectionsOpen.value = false
        _isEchoOpen.value = false
        _artistDetailOpen.value = false
        _albumDetailOpen.value = false
        _lyricsOpen.value = false
        _subsonicConfig.value = unifiedMusicRepository.getSubsonicConfig()
        _subsonicStatusMessage.value = null
        refreshCacheUsage()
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
