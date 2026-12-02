package com.example.domain.repositories

import android.net.Uri
import com.example.domain.models.MusicSourceState
import com.example.domain.models.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface MusicRepository {
    val songs: Flow<List<Song>>
    val sourceState: StateFlow<MusicSourceState>

    suspend fun selectFolder(treeUri: Uri)
    suspend fun rescanFolder(forceFullRescan: Boolean = false)
    suspend fun reconcileOnLaunch()
    suspend fun setIncludeSubfolders(include: Boolean)
}
