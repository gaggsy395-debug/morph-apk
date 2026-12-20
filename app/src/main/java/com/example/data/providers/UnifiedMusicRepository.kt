package com.example.data.providers

import android.content.Context
import com.example.core.security.SecureCredentialStore
import com.example.core.utilities.NetworkMonitor
import com.example.core.utilities.SearchQueryNormalizer
import com.example.data.local.RemoteTrackEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.StreamingDao
import com.example.data.lyrics.LyricsRepository
import com.example.data.settings.SettingsDataStore
import com.example.domain.models.AlbumDetail
import com.example.domain.models.ArtistDetail
import com.example.domain.models.CacheUsageSummary
import com.example.domain.models.MusicProviderInfo
import com.example.domain.models.NetworkErrorKind
import com.example.domain.models.SearchPageResult
import com.example.domain.models.SearchSourceFilter
import com.example.domain.models.Song
import com.example.domain.models.StreamingPreferences
import com.example.domain.models.SubsonicServerConfig
import com.example.domain.models.TrackSourceType
import com.example.domain.models.UserFacingErrorMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Coordinates Local, Audius, and personal Subsonic/OpenSubsonic providers behind a single
 * capability-aware facade for search, discovery, Artist/Album detail, Radio, and cache management.
 */
class UnifiedMusicRepository(
    private val context: Context,
    private val localProvider: LocalMusicProvider,
    val audiusProvider: AudiusMusicProvider,
    val subsonicProvider: SubsonicMusicProvider,
    private val streamingDao: StreamingDao,
    private val settingsDataStore: SettingsDataStore,
    private val credentialStore: SecureCredentialStore,
    private val networkMonitor: NetworkMonitor,
    private val lyricsRepository: LyricsRepository
) {
    private val _providerStatuses = MutableStateFlow<List<MusicProviderInfo>>(emptyList())
    val providerStatuses: StateFlow<List<MusicProviderInfo>> = _providerStatuses.asStateFlow()

    val recentSearches: Flow<List<String>> = streamingDao.observeRecentSearches(12).map { list ->
        list.map { it.query }
    }

    val remoteTracks: Flow<List<Song>> = streamingDao.observeAllRemoteTracks().map { list ->
        list.map { it.toDomain() }
    }

    fun refreshProviderStatuses() {
        _providerStatuses.value = listOf(
            localProvider.info(),
            audiusProvider.info(),
            subsonicProvider.info()
        )
    }

    fun getSubsonicConfig(): SubsonicServerConfig = credentialStore.getSubsonicConfig()

    suspend fun testSubsonicConnection(
        serverUrl: String,
        username: String,
        password: String
    ): ProviderResult<String> {
        return subsonicProvider.testConnection(serverUrl, username, password)
    }

    suspend fun saveAndEnableSubsonic(
        serverUrl: String,
        username: String,
        password: String,
        displayName: String
    ) {
        credentialStore.saveSubsonicCredentials(serverUrl, username, password, displayName)
        settingsDataStore.setSubsonicEnabled(true, displayName)
        refreshProviderStatuses()
    }

    suspend fun disconnectSubsonic() {
        credentialStore.clearSubsonicCredentials()
        settingsDataStore.setSubsonicEnabled(false, "Personal server")
        streamingDao.clearUnreferencedByProvider(SubsonicMusicProvider.PROVIDER_ID)
        refreshProviderStatuses()
    }

    suspend fun setAudiusEnabled(enabled: Boolean) {
        settingsDataStore.setAudiusEnabled(enabled)
        refreshProviderStatuses()
    }

    suspend fun setSubsonicEnabled(enabled: Boolean) {
        settingsDataStore.setSubsonicEnabled(enabled)
        refreshProviderStatuses()
    }

    suspend fun searchLocal(query: String, limit: Int = 60): SearchPageResult {
        val result = localProvider.search(query, offset = 0, limit = limit)
        return if (result is ProviderResult.Success) result.value else SearchPageResult()
    }

    suspend fun searchOnline(
        query: String,
        offset: Int = 0,
        limit: Int = 20,
        prefs: StreamingPreferences
    ): SearchPageResult = coroutineScope {
        val clean = SearchQueryNormalizer.normalizeForApi(query)
        if (clean.isEmpty()) return@coroutineScope SearchPageResult()

        val hasEnabledOnline = prefs.audiusEnabled ||
            (prefs.subsonicEnabled && credentialStore.getSubsonicConfig().isConfigured)
        if (!hasEnabledOnline) {
            return@coroutineScope SearchPageResult(
                errorMessage = "Online music sources are turned off in Settings."
            )
        }

        if (!networkMonitor.currentStatus().isConnected) {
            return@coroutineScope SearchPageResult(
                errorMessage = UserFacingErrorMapper.messageFor(NetworkErrorKind.OFFLINE)
            )
        }

        val audiusDeferred = if (prefs.audiusEnabled) {
            async { audiusProvider.search(clean, offset = offset, limit = limit) }
        } else null

        val subsonicDeferred = if (prefs.subsonicEnabled && credentialStore.getSubsonicConfig().isConfigured) {
            async { subsonicProvider.search(clean, offset = offset, limit = limit) }
        } else null

        val audiusRes = audiusDeferred?.await()
        val subsonicRes = subsonicDeferred?.await()

        val combinedTracks = ArrayList<Song>()
        val combinedArtists = ArrayList<com.example.domain.models.ArtistSummary>()
        val combinedAlbums = ArrayList<com.example.domain.models.AlbumSummary>()
        var hasMore = false
        var nextOffset = offset
        var errorMessage: String? = null

        if (subsonicRes is ProviderResult.Success) {
            combinedTracks.addAll(subsonicRes.value.tracks)
            combinedArtists.addAll(subsonicRes.value.artists)
            combinedAlbums.addAll(subsonicRes.value.albums)
            hasMore = hasMore || subsonicRes.value.hasMoreOnline
            nextOffset = maxOf(nextOffset, subsonicRes.value.nextOffset)
        } else if (subsonicRes is ProviderResult.Error) {
            errorMessage = subsonicRes.failure.userMessage
        }

        if (audiusRes is ProviderResult.Success) {
            combinedTracks.addAll(audiusRes.value.tracks)
            combinedArtists.addAll(audiusRes.value.artists)
            combinedAlbums.addAll(audiusRes.value.albums)
            hasMore = hasMore || audiusRes.value.hasMoreOnline
            nextOffset = maxOf(nextOffset, audiusRes.value.nextOffset)
        } else if (audiusRes is ProviderResult.Error && combinedTracks.isEmpty()) {
            errorMessage = audiusRes.failure.userMessage
        }

        // Persist lightweight metadata snapshots so playing/adding/Echo work smoothly
        if (combinedTracks.isNotEmpty()) {
            persistRemoteTracks(combinedTracks)
        }

        SearchPageResult(
            tracks = combinedTracks,
            artists = combinedArtists,
            albums = combinedAlbums,
            hasMoreOnline = hasMore,
            nextOffset = nextOffset,
            errorMessage = if (combinedTracks.isEmpty()) errorMessage else null
        )
    }

    suspend fun getTrendingOnline(limit: Int = 18): ProviderResult<List<Song>> {
        val prefs = settingsDataStore.streamingPrefs.first()
        if (!prefs.audiusEnabled) return ProviderResult.Success(emptyList())
        if (!networkMonitor.currentStatus().isConnected) {
            return ProviderResult.Error(
                com.example.domain.models.ProviderFailure(
                    NetworkErrorKind.OFFLINE,
                    UserFacingErrorMapper.messageFor(NetworkErrorKind.OFFLINE)
                )
            )
        }
        val res = audiusProvider.getTrending(limit)
        if (res is ProviderResult.Success && res.value.isNotEmpty()) {
            persistRemoteTracks(res.value)
        }
        return res
    }

    suspend fun persistRemoteTrack(song: Song) {
        if (!song.isRemote) return
        streamingDao.upsertRemoteTrack(RemoteTrackEntity.fromDomain(song))
    }

    suspend fun persistRemoteTracks(songs: List<Song>) {
        val remotes = songs.filter { it.isRemote }
        if (remotes.isEmpty()) return
        streamingDao.upsertRemoteTracks(remotes.map { RemoteTrackEntity.fromDomain(it) })
    }

    suspend fun getArtistDetail(providerId: String, artistId: String): ProviderResult<ArtistDetail> {
        val provider = providerById(providerId) ?: localProvider
        val res = provider.getArtistDetail(artistId)
        if (res is ProviderResult.Success) {
            persistRemoteTracks(res.value.tracks)
        }
        return res
    }

    suspend fun getAlbumDetail(providerId: String, albumId: String): ProviderResult<AlbumDetail> {
        val provider = providerById(providerId) ?: localProvider
        val res = provider.getAlbumDetail(albumId)
        if (res is ProviderResult.Success) {
            persistRemoteTracks(res.value.tracks)
        }
        return res
    }

    suspend fun getRelatedTracks(seed: Song, limit: Int = 12): List<Song> {
        val provider = providerById(seed.providerId) ?: localProvider
        val res = provider.getRelatedTracks(seed, limit)
        if (res is ProviderResult.Success) {
            if (res.value.isNotEmpty()) {
                persistRemoteTracks(res.value)
                return res.value
            }
        }
        // Graceful fallback to Audius recommendations if enabled and connected
        if (seed.sourceType != TrackSourceType.ONLINE_AUDIUS &&
            settingsDataStore.streamingPrefs.first().audiusEnabled &&
            networkMonitor.currentStatus().isConnected
        ) {
            val fallback = audiusProvider.getRelatedTracks(seed, limit)
            if (fallback is ProviderResult.Success && fallback.value.isNotEmpty()) {
                persistRemoteTracks(fallback.value)
                return fallback.value
            }
        }
        return emptyList()
    }

    suspend fun recordSearchQuery(query: String) {
        val clean = SearchQueryNormalizer.normalizeForApi(query)
        if (clean.length < 2) return
        streamingDao.upsertSearchQuery(SearchHistoryEntity(query = clean, searchedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSearchQuery(query: String) {
        streamingDao.deleteSearchQuery(query)
    }

    suspend fun clearSearchHistory() {
        streamingDao.clearSearchHistory()
    }

    suspend fun getCacheUsage(): CacheUsageSummary = withContext(Dispatchers.IO) {
        val remoteCount = streamingDao.getRemoteTrackCount()
        val coilCacheDir = File(context.cacheDir, "image_cache")
        val artworkBytes = folderSize(coilCacheDir)
        val estimatedMetaBytes = remoteCount * 1024L
        CacheUsageSummary(
            remoteTrackCount = remoteCount,
            artworkCacheBytes = artworkBytes,
            metadataCacheBytes = estimatedMetaBytes
        )
    }

    suspend fun clearCache(): CacheUsageSummary = withContext(Dispatchers.IO) {
        streamingDao.clearUnreferencedKeepingDownloads()
        lyricsRepository.clearCache()
        runCatching { File(context.cacheDir, "image_cache").deleteRecursively() }
        getCacheUsage()
    }

    fun filterMatches(filter: SearchSourceFilter, song: Song): Boolean = when (filter) {
        SearchSourceFilter.ALL -> true
        SearchSourceFilter.LOCAL -> !song.isRemote
        SearchSourceFilter.ONLINE -> song.isRemote
    }

    private fun providerById(providerId: String): MusicProvider? = when (providerId) {
        LocalMusicProvider.PROVIDER_ID -> localProvider
        AudiusMusicProvider.PROVIDER_ID -> audiusProvider
        SubsonicMusicProvider.PROVIDER_ID -> subsonicProvider
        else -> null
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var size = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) size += file.length()
        }
        return size
    }
}
