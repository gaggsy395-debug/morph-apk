package com.example.data.providers

import com.example.core.security.SecureCredentialStore
import com.example.core.security.UrlValidator
import com.example.core.utilities.SearchQueryNormalizer
import com.example.data.network.MorphHttpClient
import com.example.domain.models.AlbumDetail
import com.example.domain.models.AlbumSummary
import com.example.domain.models.ArtistDetail
import com.example.domain.models.ArtistSummary
import com.example.domain.models.AudioQuality
import com.example.domain.models.LyricsData
import com.example.domain.models.MusicProviderInfo
import com.example.domain.models.NetworkErrorKind
import com.example.domain.models.ProviderCapability
import com.example.domain.models.ProviderConnectionState
import com.example.domain.models.ProviderFailure
import com.example.domain.models.RemoteStreamSpec
import com.example.domain.models.SearchPageResult
import com.example.domain.models.Song
import com.example.domain.models.TrackSourceType
import com.example.domain.models.UserFacingErrorMapper
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Authorized personal remote music server integration supporting Subsonic / OpenSubsonic API v1.16.1
 * (e.g., Navidrome, Airsonic, Gonic, Ampache).
 * Uses salted MD5 token auth so plaintext passwords are never transmitted or persisted.
 */
class SubsonicMusicProvider(
    private val httpClient: MorphHttpClient,
    private val credentialStore: SecureCredentialStore,
    private val isEnabledProvider: () -> Boolean
) : MusicProvider {

    override val providerId: String = PROVIDER_ID
    override val sourceType: TrackSourceType = TrackSourceType.PERSONAL_SUBSONIC
    override val displayName: String
        get() = credentialStore.getSubsonicConfig().displayName.ifBlank { "Personal server" }

    override val capabilities: Set<ProviderCapability> = setOf(
        ProviderCapability.SEARCH_TRACKS,
        ProviderCapability.SEARCH_ARTISTS,
        ProviderCapability.SEARCH_ALBUMS,
        ProviderCapability.ARTIST_DETAILS,
        ProviderCapability.ALBUM_DETAILS,
        ProviderCapability.RELATED_TRACKS,
        ProviderCapability.STREAMING,
        ProviderCapability.LYRICS,
        ProviderCapability.ECHO_ANALYTICS,
        ProviderCapability.PERSONAL_SERVER_AUTH
    )

    override fun info(): MusicProviderInfo {
        val config = credentialStore.getSubsonicConfig()
        val enabled = isEnabledProvider()
        val state = when {
            !config.isConfigured -> ProviderConnectionState.NOT_CONFIGURED
            enabled -> ProviderConnectionState.ACTIVE
            else -> ProviderConnectionState.DISABLED
        }
        val statusText = when (state) {
            ProviderConnectionState.NOT_CONFIGURED -> "Not connected"
            ProviderConnectionState.ACTIVE -> "Connected · ${config.username}"
            ProviderConnectionState.DISABLED -> "Paused"
            else -> null
        }
        return MusicProviderInfo(
            providerId = providerId,
            sourceType = sourceType,
            displayName = config.displayName,
            description = "Connect your own Navidrome or OpenSubsonic music server.",
            isEnabled = enabled && config.isConfigured,
            connectionState = state,
            capabilities = capabilities,
            statusDetail = statusText,
            catalogNote = "Credentials are encrypted with Android Keystore and excluded from backups."
        )
    }

    suspend fun testConnection(
        serverUrl: String,
        username: String,
        password: String
    ): ProviderResult<String> {
        val normalized = UrlValidator.normalizePersonalServerUrl(serverUrl)
            ?: return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.INVALID_URL, "Enter a valid server URL (e.g., https://music.example.com).")
            )
        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isEmpty()) {
            return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.UNAUTHORIZED, "Username and password are required.")
            )
        }
        val url = buildUrl(normalized, "ping", cleanUser, password)
        return when (val res = httpClient.getString(url, providerLabel = "personal server", allowHttp = true, maxRetries = 0)) {
            is MorphHttpClient.HttpResult.Success -> {
                val sub = extractSubsonicResponse(res.body)
                    ?: return ProviderResult.Error(
                        ProviderFailure(NetworkErrorKind.SERVER_ERROR, "Unexpected response from server.")
                    )
                if (sub.optString("status") == "ok") {
                    val version = sub.optString("serverVersion").ifBlank { sub.optString("version") }
                    ProviderResult.Success(if (version.isNotBlank()) "Connected ($version)" else "Connected successfully")
                } else {
                    val errCode = sub.optJSONObject("error")?.optInt("code", 0) ?: 0
                    val msg = if (errCode == 40 || errCode == 41) {
                        "Invalid username or password."
                    } else {
                        "Server rejected connection."
                    }
                    ProviderResult.Error(ProviderFailure(NetworkErrorKind.UNAUTHORIZED, msg))
                }
            }
            is MorphHttpClient.HttpResult.Failure -> ProviderResult.Error(res.failure)
        }
    }

    override suspend fun search(
        query: String,
        offset: Int,
        limit: Int
    ): ProviderResult<SearchPageResult> {
        val cleanQuery = SearchQueryNormalizer.normalizeForApi(query)
        if (cleanQuery.isEmpty()) return ProviderResult.Success(SearchPageResult())
        val creds = activeCredentials() ?: return ProviderResult.Success(SearchPageResult())
        val safeLimit = limit.coerceIn(1, 50)
        val url = buildUrl(
            creds.serverUrl,
            "search3",
            creds.username,
            creds.password,
            mapOf(
                "query" to cleanQuery,
                "songCount" to safeLimit.toString(),
                "songOffset" to offset.coerceAtLeast(0).toString(),
                "artistCount" to "8",
                "albumCount" to "8"
            )
        )
        return when (val res = httpClient.getString(url, displayName, allowHttp = true, maxRetries = 1)) {
            is MorphHttpClient.HttpResult.Success -> {
                val sub = extractSubsonicResponse(res.body)
                    ?: return ProviderResult.Error(
                        ProviderFailure(NetworkErrorKind.SERVER_ERROR, UserFacingErrorMapper.messageFor(NetworkErrorKind.SERVER_ERROR, displayName))
                    )
                if (sub.optString("status") != "ok") {
                    return ProviderResult.Error(
                        ProviderFailure(NetworkErrorKind.UNAUTHORIZED, UserFacingErrorMapper.messageFor(NetworkErrorKind.UNAUTHORIZED, displayName))
                    )
                }
                val sr = sub.optJSONObject("searchResult3") ?: JSONObject()
                val songs = parseSongArray(sr.optJSONArray("song"), creds)
                val artists = parseArtistArray(sr.optJSONArray("artist"), creds)
                val albums = parseAlbumArray(sr.optJSONArray("album"), creds)
                ProviderResult.Success(
                    SearchPageResult(
                        tracks = songs,
                        artists = artists,
                        albums = albums,
                        hasMoreOnline = songs.size >= safeLimit,
                        nextOffset = offset.coerceAtLeast(0) + songs.size
                    )
                )
            }
            is MorphHttpClient.HttpResult.Failure -> ProviderResult.Error(res.failure)
        }
    }

    override suspend fun getArtistDetail(artistId: String): ProviderResult<ArtistDetail> {
        val creds = activeCredentials() ?: return notConfiguredError()
        val url = buildUrl(creds.serverUrl, "getArtist", creds.username, creds.password, mapOf("id" to artistId))
        return when (val res = httpClient.getString(url, displayName, allowHttp = true)) {
            is MorphHttpClient.HttpResult.Success -> {
                val artistObj = extractSubsonicResponse(res.body)?.optJSONObject("artist")
                    ?: return notFoundError()
                val albumArray = artistObj.optJSONArray("album")
                val albums = parseAlbumArray(albumArray, creds)
                val coverArt = artistObj.optString("coverArt").takeIf { it.isNotBlank() }?.let { coverUrl(creds, it) }
                ProviderResult.Success(
                    ArtistDetail(
                        artistId = artistObj.optString("id", artistId),
                        providerId = providerId,
                        sourceType = sourceType,
                        name = artistObj.optString("name", "Unknown artist"),
                        artworkUrl = coverArt,
                        trackCount = artistObj.optInt("albumCount", albums.size),
                        albums = albums
                    )
                )
            }
            is MorphHttpClient.HttpResult.Failure -> ProviderResult.Error(res.failure)
        }
    }

    override suspend fun getAlbumDetail(albumId: String): ProviderResult<AlbumDetail> {
        val creds = activeCredentials() ?: return notConfiguredError()
        val url = buildUrl(creds.serverUrl, "getAlbum", creds.username, creds.password, mapOf("id" to albumId))
        return when (val res = httpClient.getString(url, displayName, allowHttp = true)) {
            is MorphHttpClient.HttpResult.Success -> {
                val albumObj = extractSubsonicResponse(res.body)?.optJSONObject("album")
                    ?: return notFoundError()
                val songs = parseSongArray(albumObj.optJSONArray("song"), creds)
                val coverArt = albumObj.optString("coverArt").takeIf { it.isNotBlank() }?.let { coverUrl(creds, it) }
                ProviderResult.Success(
                    AlbumDetail(
                        albumId = albumObj.optString("id", albumId),
                        providerId = providerId,
                        sourceType = sourceType,
                        title = albumObj.optString("name", "Album"),
                        artist = albumObj.optString("artist", "Unknown artist"),
                        artworkUrl = coverArt,
                        releaseDate = albumObj.optInt("year", 0).takeIf { it > 0 }?.toString(),
                        tracks = songs
                    )
                )
            }
            is MorphHttpClient.HttpResult.Failure -> ProviderResult.Error(res.failure)
        }
    }

    override suspend fun getRelatedTracks(track: Song, limit: Int): ProviderResult<List<Song>> {
        val creds = activeCredentials() ?: return ProviderResult.Success(emptyList())
        val url = buildUrl(
            creds.serverUrl,
            "getSimilarSongs2",
            creds.username,
            creds.password,
            mapOf("id" to track.effectiveProviderTrackId, "count" to limit.coerceIn(5, 25).toString())
        )
        return when (val res = httpClient.getString(url, displayName, allowHttp = true, maxRetries = 0)) {
            is MorphHttpClient.HttpResult.Success -> {
                val list = extractSubsonicResponse(res.body)
                    ?.optJSONObject("similarSongs2")
                    ?.optJSONArray("song")
                ProviderResult.Success(parseSongArray(list, creds))
            }
            is MorphHttpClient.HttpResult.Failure -> ProviderResult.Success(emptyList())
        }
    }

    suspend fun getLyrics(providerTrackId: String, trackTitle: String, artist: String): LyricsData? {
        val creds = activeCredentials() ?: return null
        val url = buildUrl(
            creds.serverUrl,
            "getLyrics",
            creds.username,
            creds.password,
            mapOf("artist" to artist, "title" to trackTitle)
        )
        val res = httpClient.getString(url, displayName, allowHttp = true, maxRetries = 0)
        if (res is MorphHttpClient.HttpResult.Success) {
            val value = extractSubsonicResponse(res.body)?.optJSONObject("lyrics")?.optString("value")?.trim()
            if (!value.isNullOrBlank()) {
                return LyricsData(
                    trackId = "subsonic:$providerTrackId",
                    sourceLabel = displayName,
                    plainLyrics = value
                )
            }
        }
        return null
    }

    override suspend fun resolveStream(
        providerTrackId: String,
        quality: AudioQuality
    ): ProviderResult<RemoteStreamSpec> {
        val creds = activeCredentials() ?: return notConfiguredError()
        val params = LinkedHashMap<String, String>()
        params["id"] = providerTrackId
        if (quality.maxBitrateKbps > 0) {
            params["maxBitRate"] = quality.maxBitrateKbps.toString()
        }
        val streamUrl = buildUrl(creds.serverUrl, "stream", creds.username, creds.password, params)
        return ProviderResult.Success(
            RemoteStreamSpec(
                streamUrl = streamUrl,
                headers = mapOf("User-Agent" to MorphHttpClient.USER_AGENT)
            )
        )
    }

    private fun parseSongArray(array: JSONArray?, creds: Credentials): List<Song> {
        if (array == null) return emptyList()
        val out = ArrayList<Song>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawId = obj.optString("id").trim().takeIf { it.isNotEmpty() } ?: continue
            val title = obj.optString("title").trim().ifBlank { continue }
            val coverArtId = obj.optString("coverArt").trim().takeIf { it.isNotEmpty() }
            val year = obj.optInt("year", 0).takeIf { it > 0 }?.toString()
            out.add(
                Song(
                    id = "subsonic:$rawId",
                    contentUri = "subsonic://track/$rawId",
                    title = title,
                    artist = obj.optString("artist").trim().ifBlank { "Unknown artist" },
                    album = obj.optString("album").trim().ifBlank { "Personal library" },
                    durationMs = obj.optLong("duration", 0L).coerceAtLeast(0L) * 1_000L,
                    trackNumber = obj.optInt("track", 0),
                    discNumber = obj.optInt("discNumber", 0),
                    genre = obj.optString("genre").trim(),
                    artworkPath = coverArtId?.let { coverUrl(creds, it) },
                    providerId = providerId,
                    providerTrackId = rawId,
                    sourceType = sourceType,
                    releaseDate = year,
                    albumId = obj.optString("albumId").trim().takeIf { it.isNotEmpty() },
                    artistId = obj.optString("artistId").trim().takeIf { it.isNotEmpty() },
                    isStreamable = true,
                    supportsCache = false,
                    supportsAnalytics = true,
                    supportsLyrics = true,
                    supportsRadio = true
                )
            )
        }
        return out
    }

    private fun parseArtistArray(array: JSONArray?, creds: Credentials): List<ArtistSummary> {
        if (array == null) return emptyList()
        val out = ArrayList<ArtistSummary>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim().takeIf { it.isNotEmpty() } ?: continue
            val name = obj.optString("name").trim().ifBlank { continue }
            val coverId = obj.optString("coverArt").trim().takeIf { it.isNotEmpty() }
            out.add(
                ArtistSummary(
                    artistId = id,
                    providerId = providerId,
                    sourceType = sourceType,
                    name = name,
                    artworkUrl = coverId?.let { coverUrl(creds, it) },
                    trackCount = obj.optInt("albumCount", 0)
                )
            )
        }
        return out
    }

    private fun parseAlbumArray(array: JSONArray?, creds: Credentials): List<AlbumSummary> {
        if (array == null) return emptyList()
        val out = ArrayList<AlbumSummary>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim().takeIf { it.isNotEmpty() } ?: continue
            val name = obj.optString("name").trim().ifBlank { continue }
            val coverId = obj.optString("coverArt").trim().takeIf { it.isNotEmpty() }
            out.add(
                AlbumSummary(
                    albumId = id,
                    providerId = providerId,
                    sourceType = sourceType,
                    title = name,
                    artist = obj.optString("artist").trim().ifBlank { "Unknown artist" },
                    artworkUrl = coverId?.let { coverUrl(creds, it) },
                    releaseYear = obj.optInt("year", 0).takeIf { it > 0 }?.toString(),
                    trackCount = obj.optInt("songCount", 0)
                )
            )
        }
        return out
    }

    private fun coverUrl(creds: Credentials, coverArtId: String): String {
        return buildUrl(
            creds.serverUrl,
            "getCoverArt",
            creds.username,
            creds.password,
            mapOf("id" to coverArtId, "size" to "512")
        )
    }

    private fun buildUrl(
        baseUrl: String,
        endpoint: String,
        username: String,
        password: String,
        extraParams: Map<String, String> = emptyMap()
    ): String {
        val salt = generateSalt()
        val token = md5Hex(password + salt)
        val params = LinkedHashMap<String, String>()
        params["u"] = username
        params["t"] = token
        params["s"] = salt
        params["v"] = API_VERSION
        params["c"] = CLIENT_NAME
        params["f"] = "json"
        params.putAll(extraParams)
        val query = params.entries.joinToString("&") { (k, v) ->
            "${encode(k)}=${encode(v)}"
        }
        return "$baseUrl/rest/$endpoint?$query"
    }

    private fun extractSubsonicResponse(json: String): JSONObject? {
        return runCatching { JSONObject(json).optJSONObject("subsonic-response") }.getOrNull()
    }

    private fun activeCredentials(): Credentials? {
        if (!isEnabledProvider()) return null
        val config = credentialStore.getSubsonicConfig()
        if (!config.isConfigured) return null
        val password = credentialStore.getSubsonicPassword() ?: return null
        val normalized = UrlValidator.normalizePersonalServerUrl(config.serverUrl) ?: return null
        return Credentials(normalized, config.username, password)
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(8)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun notConfiguredError() = ProviderResult.Error(
        ProviderFailure(NetworkErrorKind.UNAUTHORIZED, "Connect your personal server in Settings first.")
    )

    private fun notFoundError() = ProviderResult.Error(
        ProviderFailure(NetworkErrorKind.NOT_FOUND, UserFacingErrorMapper.messageFor(NetworkErrorKind.NOT_FOUND, displayName))
    )

    private data class Credentials(
        val serverUrl: String,
        val username: String,
        val password: String
    )

    companion object {
        const val PROVIDER_ID = "subsonic"
        private const val API_VERSION = "1.16.1"
        private const val CLIENT_NAME = "MORPH"
    }
}
