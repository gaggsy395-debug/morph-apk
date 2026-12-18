package com.example

import android.app.Application
import com.example.data.ai.AiPlaylistRepository
import com.example.data.artwork.ArtworkManager
import com.example.data.collections.CollectionRepository
import com.example.data.echo.EchoRepository
import com.example.data.local.MorphDatabase
import com.example.data.music.MetadataExtractor
import com.example.data.music.MusicRepositoryImpl
import com.example.data.music.SafMusicScanner
import com.example.data.settings.SettingsDataStore
import com.example.data.themes.ThemeRepositoryImpl
import com.example.domain.repositories.MusicRepository
import com.example.domain.repositories.ThemeRepository
import com.example.playback.controller.MorphPlaybackController

class MorphApplication : Application() {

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

    lateinit var aiPlaylistRepository: AiPlaylistRepository
        private set

    lateinit var playbackController: MorphPlaybackController
        private set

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
            songDao = database.songDao()
        )
        echoRepository = EchoRepository(
            echoDao = database.echoDao(),
            songDao = database.songDao()
        )
        aiPlaylistRepository = AiPlaylistRepository(applicationContext)
        playbackController = MorphPlaybackController(this, settingsDataStore)
    }
}
