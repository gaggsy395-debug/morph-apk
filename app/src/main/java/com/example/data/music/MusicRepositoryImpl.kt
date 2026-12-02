package com.example.data.music

import android.net.Uri
import com.example.data.artwork.ArtworkManager
import com.example.data.local.SongDao
import com.example.data.settings.SettingsDataStore
import com.example.domain.models.MusicSourceState
import com.example.domain.models.Song
import com.example.domain.repositories.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MusicRepositoryImpl(
    private val songDao: SongDao,
    private val scanner: SafMusicScanner,
    private val settingsDataStore: SettingsDataStore,
    private val artworkManager: ArtworkManager
) : MusicRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanMutex = Mutex()

    override val songs: Flow<List<Song>> = songDao.observeAllSongs().map { entities ->
        entities.map { it.toDomain() }
    }

    private val _sourceState = MutableStateFlow(MusicSourceState())
    override val sourceState: StateFlow<MusicSourceState> = _sourceState.asStateFlow()

    init {
        scope.launch {
            settingsDataStore.sourcePrefs.collect { prefs ->
                _sourceState.update { current ->
                    current.copy(
                        folderUri = prefs.folderUri,
                        folderDisplayName = prefs.folderDisplayName,
                        includeSubfolders = prefs.includeSubfolders,
                        lastScanTimestamp = prefs.lastScanTimestamp
                    )
                }
            }
        }
        scope.launch {
            songDao.observeAllSongs().collect { entities ->
                _sourceState.update { it.copy(songCount = entities.size) }
            }
        }
    }

    override suspend fun selectFolder(treeUri: Uri) {
        scanner.takePersistablePermission(treeUri)
        val displayName = scanner.resolveFolderDisplayName(treeUri)
        val previousUri = settingsDataStore.sourcePrefs.first().folderUri
        if (previousUri != null && previousUri != treeUri.toString()) {
            songDao.deleteAll()
            artworkManager.clearAll()
        }
        settingsDataStore.saveFolder(treeUri.toString(), displayName)
        performScan(treeUri, forceFullRescan = false)
    }

    override suspend fun rescanFolder(forceFullRescan: Boolean) {
        val prefs = settingsDataStore.sourcePrefs.first()
        val uriString = prefs.folderUri ?: return
        performScan(Uri.parse(uriString), forceFullRescan = forceFullRescan)
    }

    override suspend fun reconcileOnLaunch() {
        val prefs = settingsDataStore.sourcePrefs.first()
        val uriString = prefs.folderUri ?: return
        val treeUri = Uri.parse(uriString)
        if (!scanner.hasPersistedPermission(treeUri)) {
            _sourceState.update {
                it.copy(
                    permissionRevoked = true,
                    errorMessage = "Folder permission was revoked. Please choose the music folder again."
                )
            }
            return
        }
        performScan(treeUri, forceFullRescan = false)
    }

    override suspend fun setIncludeSubfolders(include: Boolean) {
        settingsDataStore.setIncludeSubfolders(include)
        rescanFolder(forceFullRescan = false)
    }

    private suspend fun performScan(treeUri: Uri, forceFullRescan: Boolean) {
        scanMutex.withLock {
            val includeSubfolders = settingsDataStore.sourcePrefs.first().includeSubfolders
            _sourceState.update {
                it.copy(
                    isScanning = true,
                    scanProgressCurrent = 0,
                    scanProgressTotal = 0,
                    permissionRevoked = false,
                    errorMessage = null
                )
            }
            try {
                val result = scanner.scanFolder(
                    treeUri = treeUri,
                    includeSubfolders = includeSubfolders,
                    forceFullRescan = forceFullRescan
                ) { current, total ->
                    _sourceState.update {
                        it.copy(
                            scanProgressCurrent = current,
                            scanProgressTotal = total
                        )
                    }
                }
                if (result.permissionRevoked) {
                    _sourceState.update {
                        it.copy(
                            isScanning = false,
                            permissionRevoked = true,
                            errorMessage = "Read permission is no longer valid for this folder."
                        )
                    }
                } else {
                    val now = System.currentTimeMillis()
                    settingsDataStore.setLastScanTimestamp(now)
                    _sourceState.update {
                        it.copy(
                            isScanning = false,
                            lastScanTimestamp = now,
                            errorMessage = if (result.totalDiscovered == 0) {
                                "No supported audio files found in this folder."
                            } else null
                        )
                    }
                }
            } catch (e: Exception) {
                _sourceState.update {
                    it.copy(
                        isScanning = false,
                        errorMessage = e.localizedMessage ?: "Failed to scan folder."
                    )
                }
            }
        }
    }
}
