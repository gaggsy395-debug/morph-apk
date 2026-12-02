package com.example.data.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.data.artwork.ArtworkManager
import com.example.data.local.SongDao
import com.example.data.local.SongEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.ArrayDeque

data class ScanResult(
    val totalDiscovered: Int,
    val addedOrUpdated: Int,
    val removed: Int,
    val permissionRevoked: Boolean = false
)

class SafMusicScanner(
    private val context: Context,
    private val songDao: SongDao,
    private val metadataExtractor: MetadataExtractor,
    private val artworkManager: ArtworkManager
) {
    private data class DiscoveredFile(
        val id: String,
        val uri: Uri,
        val name: String,
        val lastModified: Long,
        val sizeBytes: Long
    )

    fun takePersistablePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: SecurityException) {
        }
    }

    fun hasPersistedPermission(treeUri: Uri): Boolean {
        val target = treeUri.toString()
        return context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri.toString() == target && perm.isReadPermission
        }
    }

    fun resolveFolderDisplayName(treeUri: Uri): String {
        val docName = try {
            DocumentFile.fromTreeUri(context, treeUri)?.name
        } catch (_: Exception) {
            null
        }
        if (!docName.isNullOrBlank()) return docName
        val docId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            null
        }
        return docId?.substringAfter(':')?.substringAfterLast('/')?.ifBlank { docId } ?: "Music Folder"
    }

    suspend fun scanFolder(
        treeUri: Uri,
        includeSubfolders: Boolean,
        forceFullRescan: Boolean = false,
        onProgress: (current: Int, total: Int) -> Unit
    ): ScanResult = withContext(Dispatchers.IO) {
        if (!hasPersistedPermission(treeUri)) {
            return@withContext ScanResult(
                totalDiscovered = 0,
                addedOrUpdated = 0,
                removed = 0,
                permissionRevoked = true
            )
        }

        val rootDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return@withContext ScanResult(0, 0, 0, permissionRevoked = true)
        }

        val discoveredFiles = mutableListOf<DiscoveredFile>()
        val directoryQueue = ArrayDeque<String>()
        directoryQueue.add(rootDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )

        val resolver = context.contentResolver
        while (directoryQueue.isNotEmpty()) {
            val currentDirId = directoryQueue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDirId)
            try {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                    while (cursor.moveToNext()) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Unknown" else "Unknown"
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                        val lastMod = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                        val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (includeSubfolders && !name.startsWith(".")) {
                                directoryQueue.add(docId)
                            }
                        } else if (!name.startsWith(".") && isSupportedAudio(name, mime)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val stableId = hashString(docUri.toString())
                            discoveredFiles.add(
                                DiscoveredFile(
                                    id = stableId,
                                    uri = docUri,
                                    name = name,
                                    lastModified = lastMod,
                                    sizeBytes = size
                                )
                            )
                        }
                    }
                }
            } catch (_: SecurityException) {
                return@withContext ScanResult(0, 0, 0, permissionRevoked = true)
            } catch (_: Exception) {
                // Skip unreadable directory and continue
            }
        }

        val existingMap = songDao.getAllSongsSnapshot().associateBy { it.id }
        val discoveredIds = discoveredFiles.map { it.id }.toHashSet()
        val removedIds = existingMap.keys.filter { it !in discoveredIds }

        if (removedIds.isNotEmpty()) {
            removedIds.chunked(200).forEach { batch ->
                songDao.deleteByIds(batch)
            }
        }

        val filesToExtract = discoveredFiles.filter { file ->
            if (forceFullRescan) return@filter true
            val cached = existingMap[file.id] ?: return@filter true
            val artValid = cached.artworkPath == null || File(cached.artworkPath).exists()
            cached.lastModified != file.lastModified ||
                cached.sizeBytes != file.sizeBytes ||
                cached.fileName != file.name ||
                !artValid
        }

        val totalToProcess = filesToExtract.size
        var processed = 0
        var upsertedCount = 0
        val pendingBatch = mutableListOf<SongEntity>()

        for (file in filesToExtract) {
            processed++
            onProgress(processed, totalToProcess)
            val song = metadataExtractor.extract(
                songId = file.id,
                contentUri = file.uri,
                fileName = file.name,
                lastModified = file.lastModified,
                sizeBytes = file.sizeBytes
            )
            if (song != null) {
                pendingBatch.add(SongEntity.fromDomain(song))
                upsertedCount++
                if (pendingBatch.size >= 15) {
                    songDao.upsertSongs(pendingBatch.toList())
                    pendingBatch.clear()
                }
            }
        }

        if (pendingBatch.isNotEmpty()) {
            songDao.upsertSongs(pendingBatch)
        }

        artworkManager.removeOrphanedArtwork(discoveredIds)

        ScanResult(
            totalDiscovered = discoveredFiles.size,
            addedOrUpdated = upsertedCount,
            removed = removedIds.size,
            permissionRevoked = false
        )
    }

    private fun isSupportedAudio(fileName: String, mimeType: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext in SUPPORTED_EXTENSIONS) return true
        return mimeType.startsWith("audio/") && ext !in IGNORED_EXTENSIONS
    }

    private fun hashString(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf(
            "mp3", "flac", "wav", "aac", "m4a", "ogg", "opus",
            "wma", "alac", "aiff", "aif", "m4b", "amr", "weba"
        )
        private val IGNORED_EXTENSIONS = setOf("m3u", "m3u8", "pls", "cue", "lrc", "jpg", "png")
    }
}
