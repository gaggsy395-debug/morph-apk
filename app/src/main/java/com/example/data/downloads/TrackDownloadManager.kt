package com.example.data.downloads

import android.content.Context
import android.net.Uri
import com.example.core.security.UrlValidator
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.RemoteTrackEntity
import com.example.data.local.StreamingDao
import com.example.data.network.MorphHttpClient
import com.example.data.providers.PlaybackSourceResolver
import com.example.domain.models.DownloadStatus
import com.example.domain.models.Song
import com.example.domain.models.TrackDownloadState
import com.example.domain.models.TrackSourceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages offline downloads for remote tracks (Audius & personal Subsonic servers) inside
 * app-private storage (`filesDir/morph_downloads/`), requiring zero broad storage permissions.
 *
 * Enforces safe redirect validation, HTTPS for public sources, SHA-256 filenames, size limits,
 * atomic file writes, cancellation, and clean deletion.
 */
class TrackDownloadManager(
    context: Context,
    private val streamingDao: StreamingDao,
    private val httpClient: MorphHttpClient,
    private val sourceResolver: PlaybackSourceResolver
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadsDir = File(appContext.filesDir, "morph_downloads").apply { mkdirs() }
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloadStates = MutableStateFlow<Map<String, TrackDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, TrackDownloadState>> = _downloadStates.asStateFlow()

    // Lightweight in-memory lookup for Media3's background loader thread
    private val localFileIndex = ConcurrentHashMap<String, String>()

    val downloadedSongs: Flow<List<Song>> = combine(
        streamingDao.observeAllDownloads(),
        streamingDao.observeAllRemoteTracks()
    ) { downloads, remotes ->
        val remoteById = remotes.associateBy { it.trackId }
        downloads.mapNotNull { entity ->
            val audioFile = File(entity.localAudioPath)
            if (!audioFile.exists() || audioFile.length() <= 0L) return@mapNotNull null
            val base = remoteById[entity.trackId]?.toDomain() ?: return@mapNotNull null
            val validArt = entity.localArtworkPath?.takeIf { File(it).exists() }
            base.copy(
                artworkPath = validArt ?: base.artworkPath
            )
        }
    }

    init {
        scope.launch {
            streamingDao.observeAllDownloads().collect { entities ->
                val activeSnap = _downloadStates.value
                val nextMap = HashMap<String, TrackDownloadState>(entities.size + activeSnap.size)

                // Preserve active/failed transient states
                activeSnap.forEach { (id, state) ->
                    if (state.isActive || state.status == DownloadStatus.FAILED) {
                        nextMap[id] = state
                    }
                }

                localFileIndex.clear()
                for (entity in entities) {
                    val file = File(entity.localAudioPath)
                    if (file.exists() && file.length() > 0L) {
                        localFileIndex[entity.trackId] = file.absolutePath
                        nextMap[entity.trackId] = TrackDownloadState(
                            trackId = entity.trackId,
                            status = DownloadStatus.DOWNLOADED,
                            progress = 1f,
                            localAudioPath = file.absolutePath,
                            localArtworkPath = entity.localArtworkPath?.takeIf { File(it).exists() },
                            fileSizeBytes = file.length()
                        )
                    } else {
                        // Clean up stale DB row if file vanished
                        streamingDao.deleteDownload(entity.trackId)
                    }
                }
                _downloadStates.value = nextMap
            }
        }
    }

    /**
     * Returns a `file://` URI if [trackId] (or its provider URI `audius://track/<id>`) has been
     * downloaded and exists on disk; otherwise returns null.
     */
    fun getOfflineFileUri(trackIdOrUri: String): String? {
        localFileIndex[trackIdOrUri]?.let { path ->
            val f = File(path)
            if (f.exists() && f.length() > 0L) return Uri.fromFile(f).toString()
        }
        val normalizedId = when {
            trackIdOrUri.startsWith("audius://track/") -> "audius:${trackIdOrUri.removePrefix("audius://track/").trim()}"
            trackIdOrUri.startsWith("subsonic://track/") -> "subsonic:${trackIdOrUri.removePrefix("subsonic://track/").trim()}"
            else -> trackIdOrUri
        }
        val path = localFileIndex[normalizedId] ?: return null
        val file = File(path)
        return if (file.exists() && file.length() > 0L) Uri.fromFile(file).toString() else null
    }

    fun getOfflineArtworkPath(trackId: String): String? {
        val state = _downloadStates.value[trackId] ?: return null
        return state.localArtworkPath?.takeIf { File(it).exists() }
    }

    fun isDownloaded(trackId: String): Boolean = getOfflineFileUri(trackId) != null

    suspend fun getTotalDownloadedBytes(): Long = withContext(Dispatchers.IO) {
        streamingDao.getTotalDownloadedBytes()
    }

    fun downloadTrack(song: Song) {
        if (!song.isRemote) return
        if (activeJobs.containsKey(song.id) || isDownloaded(song.id)) return

        updateState(
            TrackDownloadState(
                trackId = song.id,
                status = DownloadStatus.QUEUED,
                progress = 0f
            )
        )

        val job = scope.launch {
            var tempAudioFile: File? = null
            try {
                // Persist track metadata first so Offline view & Collections retain full details offline
                streamingDao.upsertRemoteTrack(RemoteTrackEntity.fromDomain(song))

                val allowHttp = song.sourceType == TrackSourceType.PERSONAL_SUBSONIC
                val resolvedUrl = sourceResolver.resolveOnlineOnlyBlocking(song.contentUri)
                if (!UrlValidator.isValidRemoteArtworkUrl(resolvedUrl, allowHttp = allowHttp)) {
                    throw IOException("This stream address could not be verified safely.")
                }

                updateState(
                    TrackDownloadState(
                        trackId = song.id,
                        status = DownloadStatus.DOWNLOADING,
                        progress = 0.02f
                    )
                )

                val downloadResult = streamToFileWithSafeRedirects(
                    trackId = song.id,
                    startUrl = resolvedUrl,
                    allowHttp = allowHttp,
                    onTempCreated = { tempAudioFile = it }
                )

                val finalAudioFile = downloadResult.file
                val mimeType = downloadResult.mimeType
                val fileSize = finalAudioFile.length()
                if (fileSize <= 0L) {
                    finalAudioFile.delete()
                    throw IOException("Downloaded file was empty.")
                }

                // Cache artwork locally so offline cards look just as crisp without internet
                val localArtPath = song.artworkPath?.let { artUrl ->
                    downloadArtworkCopy(song.id, artUrl, allowHttp)
                }

                streamingDao.upsertDownload(
                    DownloadedTrackEntity(
                        trackId = song.id,
                        providerId = song.providerId,
                        sourceType = song.sourceType.id,
                        localAudioPath = finalAudioFile.absolutePath,
                        localArtworkPath = localArtPath,
                        fileSizeBytes = fileSize,
                        mimeType = mimeType,
                        downloadedAt = System.currentTimeMillis()
                    )
                )
                localFileIndex[song.id] = finalAudioFile.absolutePath
                updateState(
                    TrackDownloadState(
                        trackId = song.id,
                        status = DownloadStatus.DOWNLOADED,
                        progress = 1f,
                        localAudioPath = finalAudioFile.absolutePath,
                        localArtworkPath = localArtPath,
                        fileSizeBytes = fileSize
                    )
                )
            } catch (_: CancellationException) {
                tempAudioFile?.delete()
                removeTransientState(song.id)
            } catch (e: Exception) {
                tempAudioFile?.delete()
                updateState(
                    TrackDownloadState(
                        trackId = song.id,
                        status = DownloadStatus.FAILED,
                        progress = 0f,
                        errorMessage = e.localizedMessage?.take(120) ?: "Download failed. Please retry."
                    )
                )
            } finally {
                activeJobs.remove(song.id)
            }
        }
        activeJobs[song.id] = job
    }

    fun cancelDownload(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        removeTransientState(trackId)
    }

    fun removeDownload(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        scope.launch {
            val existing = streamingDao.getDownloadByTrackId(trackId)
            if (existing != null) {
                runCatching { File(existing.localAudioPath).delete() }
                existing.localArtworkPath?.let { art -> runCatching { File(art).delete() } }
            }
            localFileIndex.remove(trackId)
            streamingDao.deleteDownload(trackId)
            removeTransientState(trackId)
        }
    }

    suspend fun removeAllDownloads() = withContext(Dispatchers.IO) {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        val all = streamingDao.getAllDownloads()
        all.forEach { entity ->
            runCatching { File(entity.localAudioPath).delete() }
            entity.localArtworkPath?.let { art -> runCatching { File(art).delete() } }
        }
        runCatching { downloadsDir.listFiles()?.forEach { it.delete() } }
        localFileIndex.clear()
        streamingDao.deleteAllDownloads()
        _downloadStates.value = emptyMap()
    }

    fun dismissError(trackId: String) {
        val current = _downloadStates.value[trackId] ?: return
        if (current.status == DownloadStatus.FAILED) {
            removeTransientState(trackId)
        }
    }

    private data class StreamDownloadResult(val file: File, val mimeType: String)

    private fun streamToFileWithSafeRedirects(
        trackId: String,
        startUrl: String,
        allowHttp: Boolean,
        onTempCreated: (File) -> Unit
    ): StreamDownloadResult {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", MorphHttpClient.USER_AGENT)
                .build()

            httpClient.okHttpClient.newCall(request).execute().use { response ->
                if (response.isRedirect) {
                    val location = response.header("Location")
                        ?: throw IOException("Download redirect was missing.")
                    val resolved = response.request.url.resolve(location)?.toString()
                        ?: throw IOException("Download redirect could not be resolved.")
                    if (!UrlValidator.isSafeRedirect(currentUrl, resolved, allowHttp = allowHttp)) {
                        throw IOException("Download redirect was blocked for safety.")
                    }
                    currentUrl = resolved
                } else {
                    if (!response.isSuccessful) {
                        throw IOException("Download failed (HTTP ${response.code}).")
                    }
                    val body = response.body ?: throw IOException("No audio stream returned.")
                    val contentType = response.header("Content-Type")
                        ?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                        .ifBlank { "audio/mpeg" }
                    if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) {
                        throw IOException("This track does not provide a downloadable audio file.")
                    }
                    val contentLength = body.contentLength()
                    if (contentLength > MAX_AUDIO_BYTES) {
                        throw IOException("Audio file exceeds the 100 MB offline limit.")
                    }

                    val safeName = DownloadFileNameHelper.safeAudioFileName(trackId, contentType, currentUrl)
                    val targetFile = File(downloadsDir, safeName)
                    val tempFile = File(downloadsDir, "$safeName.tmp")
                    if (!tempFile.canonicalPath.startsWith(downloadsDir.canonicalPath)) {
                        throw IOException("Invalid download target path.")
                    }
                    onTempCreated(tempFile)

                    var written = 0L
                    var lastReportedPct = 0
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                written += read
                                if (written > MAX_AUDIO_BYTES) {
                                    throw IOException("Audio file exceeds the 100 MB offline limit.")
                                }
                                output.write(buffer, 0, read)
                                if (contentLength > 0L) {
                                    val pct = ((written * 100L) / contentLength).toInt().coerceIn(0, 99)
                                    if (pct >= lastReportedPct + 3) {
                                        lastReportedPct = pct
                                        updateState(
                                            TrackDownloadState(
                                                trackId = trackId,
                                                status = DownloadStatus.DOWNLOADING,
                                                progress = pct / 100f
                                            )
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                    return StreamDownloadResult(targetFile, contentType)
                }
            }
        }
        throw IOException("Too many redirects while downloading track.")
    }

    private suspend fun downloadArtworkCopy(trackId: String, artUrl: String, allowHttp: Boolean): String? {
        if (!UrlValidator.isHttpOrHttps(artUrl)) return null
        val bytes = httpClient.getBytes(artUrl, allowHttp = allowHttp, maxBytes = 2 * 1024 * 1024) ?: return null
        return runCatching {
            val file = File(downloadsDir, DownloadFileNameHelper.safeArtworkFileName(trackId))
            if (!file.canonicalPath.startsWith(downloadsDir.canonicalPath)) return null
            file.writeBytes(bytes)
            file.absolutePath
        }.getOrNull()
    }

    private fun updateState(state: TrackDownloadState) {
        _downloadStates.update { it + (state.trackId to state) }
    }

    private fun removeTransientState(trackId: String) {
        _downloadStates.update { it - trackId }
    }

    companion object {
        private const val MAX_REDIRECTS = 5
        private const val MAX_AUDIO_BYTES = 100L * 1024L * 1024L // 100 MB safety cap per track
    }
}
