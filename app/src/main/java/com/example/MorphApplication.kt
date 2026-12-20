package com.example

import android.app.Application
import com.example.core.security.SecureCredentialStore
import com.example.core.utilities.NetworkMonitor
import com.example.data.artwork.ArtworkManager
import com.example.data.collections.CollectionRepository
import com.example.data.downloads.TrackDownloadManager
import com.example.data.echo.EchoRepository
import com.example.data.local.MorphDatabase
import com.example.data.lyrics.LyricsRepository
import com.example.data.music.MetadataExtractor
import com.example.data.music.MusicRepositoryImpl
import com.example.data.music.SafMusicScanner
import com.example.data.network.MorphHttpClient
import com.example.data.providers.AudiusMusicProvider
import com.example.data.providers.LocalMusicProvider
import com.example.data.providers.PlaybackSourceResolver
import com.example.data.providers.SubsonicMusicProvider
import com.example.data.providers.UnifiedMusicRepository
import com.example.data.settings.SettingsDataStore
import com.example.data.themes.ThemeRepositoryImpl
import com.example.domain.models.StreamingPreferences
import com.example.domain.repositories.MusicRepository
import com.example.domain.repositories.ThemeRepository
import com.example.playback.controller.MorphPlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MorphApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: MorphDatabase
        private set

    lateinit var settingsDataStore: SettingsDataStore
        private set

    lateinit var musicRepository: MusicRepository
        private set

    lateinit var themeRepository: ThemeRepository
        private set

    lateinit var collectionRepository: CollectionRepository
        private set

    lateinit var echoRepository: EchoRepository
        private set

    lateinit var playbackController: MorphPlaybackController
        private set

    lateinit var httpClient: MorphHttpClient
        private set

    lateinit var credentialStore: SecureCredentialStore
        private set

    lateinit var networkMonitor: NetworkMonitor
        private set

    lateinit var playbackSourceResolver: PlaybackSourceResolver
        private set

    lateinit var lyricsRepository: LyricsRepository
        private set

    lateinit var unifiedMusicRepository: UnifiedMusicRepository
        private set

    lateinit var trackDownloadManager: TrackDownloadManager
        private set

    @Volatile
    private var latestStreamingPrefs: StreamingPreferences = StreamingPreferences()

    override fun onCreate() {
        super.onCreate()
        database = MorphDatabase.getInstance(this)
        val artworkManager = ArtworkManager(this)
        val metadataExtractor = MetadataExtractor(this, artworkManager)
        val scanner = SafMusicScanner(
            context = this,
            songDao = database.songDao(),
            metadataExtractor = metadataExtractor,
            artworkManager = artworkManager
        )
        settingsDataStore = SettingsDataStore(this)
        musicRepository = MusicRepositoryImpl(
            songDao = database.songDao(),
            scanner = scanner,
            settingsDataStore = settingsDataStore,
            artworkManager = artworkManager
        )
        themeRepository = ThemeRepositoryImpl(settingsDataStore)
        collectionRepository = CollectionRepository(
            collectionDao = database.collectionDao(),
            songDao = database.songDao(),
            streamingDao = database.streamingDao()
        )
        echoRepository = EchoRepository(
            echoDao = database.echoDao(),
            songDao = database.songDao(),
            streamingDao = database.streamingDao()
        )

        httpClient = MorphHttpClient()
        credentialStore = SecureCredentialStore(this)
        networkMonitor = NetworkMonitor(this)

        val localProvider = LocalMusicProvider(musicRepository)
        val audiusProvider = AudiusMusicProvider(
            httpClient = httpClient,
            isEnabledProvider = { latestStreamingPrefs.audiusEnabled }
        )
        val subsonicProvider = SubsonicMusicProvider(
            httpClient = httpClient,
            credentialStore = credentialStore,
            isEnabledProvider = { latestStreamingPrefs.subsonicEnabled }
        )

        playbackSourceResolver = PlaybackSourceResolver(
            audiusProvider = audiusProvider,
            subsonicProvider = subsonicProvider,
            networkMonitor = networkMonitor,
            prefsProvider = { latestStreamingPrefs }
        )

        trackDownloadManager = TrackDownloadManager(
            context = this,
            streamingDao = database.streamingDao(),
            httpClient = httpClient,
            sourceResolver = playbackSourceResolver
        )
        playbackSourceResolver.offlineUriLookup = { rawUri ->
            trackDownloadManager.getOfflineFileUri(rawUri)
        }

        lyricsRepository = LyricsRepository(
            httpClient = httpClient,
            subsonicProvider = subsonicProvider
        )

        unifiedMusicRepository = UnifiedMusicRepository(
            context = this,
            localProvider = localProvider,
            audiusProvider = audiusProvider,
            subsonicProvider = subsonicProvider,
            streamingDao = database.streamingDao(),
            settingsDataStore = settingsDataStore,
            credentialStore = credentialStore,
            networkMonitor = networkMonitor,
            lyricsRepository = lyricsRepository
        )

        playbackController = MorphPlaybackController(
            context = this,
            settingsDataStore = settingsDataStore,
            errorResolver = { playbackSourceResolver.lastError },
            onRadioAppendNeeded = { seed ->
                appScope.launch {
                    val more = unifiedMusicRepository.getRelatedTracks(seed, limit = 10)
                    if (more.isNotEmpty()) {
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            playbackController.appendRadioTracks(more)
                        }
                    }
                }
            }
        )

        appScope.launch {
            settingsDataStore.streamingPrefs.collect { prefs ->
                latestStreamingPrefs = prefs
                unifiedMusicRepository.refreshProviderStatuses()
            }
        }
        unifiedMusicRepository.refreshProviderStatuses()
    }
}
