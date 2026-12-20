package com.example.data.providers

import com.example.core.utilities.NetworkMonitor
import com.example.domain.models.AudioQuality
import com.example.domain.models.NetworkErrorKind
import com.example.domain.models.ProviderFailure
import com.example.domain.models.RemoteStreamSpec
import com.example.domain.models.StreamingPreferences
import com.example.domain.models.UserFacingErrorMapper
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Resolves stable provider URIs (`audius://track/<id>`, `subsonic://track/<id>`) into authorized
 * playable stream URLs on demand inside Media3's loader thread.
 * Enforces Wi-Fi-only preferences, offline checks, and safe error reporting without persisting
 * temporary streaming URLs.
 */
class PlaybackSourceResolver(
    private val audiusProvider: AudiusMusicProvider,
    private val subsonicProvider: SubsonicMusicProvider,
    private val networkMonitor: NetworkMonitor,
    private val prefsProvider: () -> StreamingPreferences,
    var offlineUriLookup: ((String) -> String?)? = null
) {

    @Volatile
    var lastError: String? = null
        private set

    fun clearLastError() {
        lastError = null
    }

    fun resolveBlocking(rawUri: String): String {
        // Always play local offline download first if available (works in airplane mode & saves data!)
        if (rawUri.startsWith("audius://track/") || rawUri.startsWith("subsonic://track/")) {
            offlineUriLookup?.invoke(rawUri)?.let { localUri ->
                lastError = null
                return localUri
            }
        }
        return resolveOnlineOnlyBlocking(rawUri)
    }

    fun resolveOnlineOnlyBlocking(rawUri: String): String {
        return when {
            rawUri.startsWith("audius://track/") -> {
                val trackId = rawUri.removePrefix("audius://track/").trim()
                resolveRemote(audiusProvider, trackId)
            }
            rawUri.startsWith("subsonic://track/") -> {
                val trackId = rawUri.removePrefix("subsonic://track/").trim()
                resolveRemote(subsonicProvider, trackId)
            }
            else -> rawUri
        }
    }

    private fun resolveRemote(provider: MusicProvider, trackId: String): String {
        val prefs = prefsProvider()
        when (networkMonitor.canStream(prefs.wifiOnlyStreaming)) {
            NetworkMonitor.StreamNetworkCheck.OFFLINE -> {
                val msg = UserFacingErrorMapper.messageFor(NetworkErrorKind.OFFLINE, provider.displayName)
                lastError = msg
                throw IOException(msg)
            }
            NetworkMonitor.StreamNetworkCheck.WIFI_ONLY_BLOCKED -> {
                val msg = UserFacingErrorMapper.messageFor(NetworkErrorKind.WIFI_ONLY_BLOCKED, provider.displayName)
                lastError = msg
                throw IOException(msg)
            }
            NetworkMonitor.StreamNetworkCheck.ALLOWED -> Unit
        }

        val quality: AudioQuality = prefs.audioQuality
        val resolved = runBlocking { provider.resolveStream(trackId, quality) }
        return when (resolved) {
            is ProviderResult.Success<RemoteStreamSpec> -> {
                lastError = null
                resolved.value.streamUrl
            }
            is ProviderResult.Error -> {
                val failure: ProviderFailure = resolved.failure
                lastError = failure.userMessage
                throw IOException(failure.userMessage)
            }
        }
    }
}
