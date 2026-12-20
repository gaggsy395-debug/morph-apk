package com.example.data.providers

import com.example.core.security.UrlValidator
import com.example.core.utilities.SearchQueryNormalizer
import com.example.data.network.MorphHttpClient
import com.example.domain.models.AlbumDetail
import com.example.domain.models.ArtistDetail
import com.example.domain.models.AudioQuality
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
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Authorized public online music provider backed by Audius REST API v1.
 * No OAuth or private API key required for public discovery/search/stream; sends `app_name=MORPH`.
 * Note: Audius serves independent/open-catalog music rather than major-label commercial catalogs.
 */
class AudiusMusicProvider(
    private val httpClient: MorphHttpClient,
    private val isEnabledProvider: () -> Boolean
) : MusicProvider {

    override val providerId: String = PROVIDER_ID
    override val sourceType: TrackSourceType = TrackSourceType.ONLINE_AUDIUS
    override val displayName: String = "Audius"

    override val capabilities: Set<ProviderCapability> = setOf(
        ProviderCapability.SEARCH_TRACKS,
        ProviderCapability.SEARCH_ARTISTS,
        ProviderCapability.TRENDING,
        ProviderCapability.ARTIST_DETAILS,
        ProviderCapability.ALBUM_DETAILS,
        ProviderCapability.RELATED_TRACKS,
        ProviderCapability.STREAMING,
        ProviderCapability.LYRICS,
        ProviderCapability.ECHO_ANALYTICS
    )

    override fun info(): MusicProviderInfo {
        val enabled = isEnabledProvider()
        return MusicProviderInfo(
            providerId = providerId,
            sourceType = sourceType,
            displayName = displayName,
            description = "Public independent & creator music catalog (no sign-in required).",
            isEnabled = enabled,
            connectionState = if (enabled) ProviderConnectionState.ACTIVE else ProviderConnectionState.DISABLED,
            capabilities = capabilities,
            statusDetail = if (enabled) "Ready for search and streaming" else "Turned off",
            catalogNote = "Includes independent and creator uploads. Some major-label tracks may not be available."
        )
    }

    override suspend fun search(
        query: String,
        offset: Int,
        limit: Int
    ): ProviderResult<SearchPageResult> {
        val cleanQuery = SearchQueryNormalizer.normalizeForApi(query)
        if (cleanQuery.isEmpty()) return ProviderResult.Success(SearchPageResult())
        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        val encodedQuery = encode(cleanQuery)
        val tracksUrl = "$BASE_URL/tracks/search?query=$encodedQuery&limit=$safeLimit&offset=$safeOffset&app_name=$APP_NAME"
        val result = httpClient.getString(tracksUrl, providerLabel = displayName)
        return when (result) {
            is MorphHttpClient.HttpResult.Success -> {
                val tracks = AudiusParser.parseTracks(result.body, providerId)
                val artists = if (safeOffset == 0) {
                    val artistsUrl = "$BASE_URL/users/search?query=$encodedQuery&limit=8&app_name=$APP_NAME"
                    val artistsRes = httpClient.getString(artistsUrl, providerLabel = displayName, maxRetries = 0)
                    if (artistsRes is MorphHttpClient.HttpResult.Success) {
                        AudiusParser.parseArtistSummaries(artistsRes.body, providerId)
                    } else {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
                ProviderResult.Success(
                    SearchPageResult(
                        tracks = tracks,
                        artists = artists,
                        hasMoreOnline = tracks.size >= safeLimit,
                        nextOffset = safeOffset + tracks.size
                    )
                )
            }
            is MorphHttpClient.HttpResult.Failure -> ProviderResult.Error(result.failure)
        }
    }

    override suspend fun getTrending(limit: Int): ProviderResult<List<Song>> {
        val safeLimit = limit.coerceIn(1, 30)
        val url = "$BASE_URL/tracks/trending?time=week&limit=$safeLimit&app_name=$APP_NAME"
        return when (val result = httpClient.getString(url, providerLabel = displayName, maxRetries = 1)) {
            is MorphHttpClient.HttpResult.Success -> {
                ProviderResult.Success(AudiusParser.parseTracks(result.body, providerId))
            }
            is MorphHttpClient.HttpResult.Failure -> ProviderResult.Error(result.failure)
        }
    }

    override suspend fun getArtistDetail(artistId: String): ProviderResult<ArtistDetail> {
        val cleanId = encode(artistId.trim())
        if (cleanId.isEmpty()) {
            return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.NOT_FOUND, UserFacingErrorMapper.messageFor(NetworkErrorKind.NOT_FOUND, displayName))
            )
        }
        val artistRes = httpClient.getString("$BASE_URL/users/$cleanId?app_name=$APP_NAME", displayName)
        if (artistRes is MorphHttpClient.HttpResult.Failure) {
            return ProviderResult.Error(artistRes.failure)
        }
        val tracksRes = httpClient.getString("$BASE_URL/users/$cleanId/tracks?limit=30&app_name=$APP_NAME", displayName, maxRetries = 1)
        val playlistsRes = httpClient.getString("$BASE_URL/users/$cleanId/playlists?limit=15&app_name=$APP_NAME", displayName, maxRetries = 0)
        val detail = AudiusParser.parseArtistDetail(
            artistJson = (artistRes as MorphHttpClient.HttpResult.Success).body,
            tracksJson = (tracksRes as? MorphHttpClient.HttpResult.Success)?.body,
            playlistsJson = (playlistsRes as? MorphHttpClient.HttpResult.Success)?.body,
            providerId = providerId
        ) ?: return ProviderResult.Error(
            ProviderFailure(NetworkErrorKind.NOT_FOUND, UserFacingErrorMapper.messageFor(NetworkErrorKind.NOT_FOUND, displayName))
        )
        return ProviderResult.Success(detail)
    }

    override suspend fun getAlbumDetail(albumId: String): ProviderResult<AlbumDetail> {
        val cleanId = encode(albumId.trim())
        if (cleanId.isEmpty()) {
            return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.NOT_FOUND, UserFacingErrorMapper.messageFor(NetworkErrorKind.NOT_FOUND, displayName))
            )
        }
        val playlistRes = httpClient.getString("$BASE_URL/playlists/$cleanId?app_name=$APP_NAME", displayName)
        if (playlistRes is MorphHttpClient.HttpResult.Failure) {
            return ProviderResult.Error(playlistRes.failure)
        }
        val tracksRes = httpClient.getString("$BASE_URL/playlists/$cleanId/tracks?app_name=$APP_NAME", displayName, maxRetries = 1)
        val detail = AudiusParser.parseAlbumDetail(
            playlistJson = (playlistRes as MorphHttpClient.HttpResult.Success).body,
            tracksJson = (tracksRes as? MorphHttpClient.HttpResult.Success)?.body,
            providerId = providerId
        ) ?: return ProviderResult.Error(
            ProviderFailure(NetworkErrorKind.NOT_FOUND, UserFacingErrorMapper.messageFor(NetworkErrorKind.NOT_FOUND, displayName))
        )
        return ProviderResult.Success(detail)
    }

    override suspend fun getRelatedTracks(track: Song, limit: Int): ProviderResult<List<Song>> {
        val safeLimit = limit.coerceIn(5, 25)
        val artistId = track.artistId
        // Prefer genre + mood/artist search as a clean authorized recommendation strategy
        val seedQuery = track.genre.ifBlank { track.artist }.ifBlank { track.title }
        val collected = LinkedHashMap<String, Song>()

        if (!artistId.isNullOrBlank()) {
            val artistTracks = httpClient.getString(
                "$BASE_URL/users/${encode(artistId)}/tracks?limit=10&app_name=$APP_NAME",
                displayName,
                maxRetries = 0
            )
            if (artistTracks is MorphHttpClient.HttpResult.Success) {
                AudiusParser.parseTracks(artistTracks.body, providerId)
                    .filter { it.id != track.id && it.isStreamable }
                    .forEach { collected.putIfAbsent(it.id, it) }
            }
        }

        if (collected.size < safeLimit && seedQuery.isNotBlank()) {
            val queryRes = httpClient.getString(
                "$BASE_URL/tracks/search?query=${encode(seedQuery)}&limit=$safeLimit&app_name=$APP_NAME",
                displayName,
                maxRetries = 0
            )
            if (queryRes is MorphHttpClient.HttpResult.Success) {
                AudiusParser.parseTracks(queryRes.body, providerId)
                    .filter { it.id != track.id && it.isStreamable }
                    .forEach { collected.putIfAbsent(it.id, it) }
            }
        }

        return ProviderResult.Success(collected.values.take(safeLimit))
    }

    override suspend fun resolveStream(
        providerTrackId: String,
        quality: AudioQuality
    ): ProviderResult<RemoteStreamSpec> {
        val cleanId = encode(providerTrackId.trim())
        if (cleanId.isEmpty()) {
            return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.UNAVAILABLE_STREAM, UserFacingErrorMapper.messageFor(NetworkErrorKind.UNAVAILABLE_STREAM, displayName))
            )
        }
        val streamEndpoint = "$BASE_URL/tracks/$cleanId/stream?app_name=$APP_NAME"
        if (!UrlValidator.isValidPublicHttpsUrl(streamEndpoint)) {
            return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.INVALID_URL, UserFacingErrorMapper.messageFor(NetworkErrorKind.INVALID_URL, displayName))
            )
        }
        return ProviderResult.Success(
            RemoteStreamSpec(
                streamUrl = streamEndpoint,
                headers = mapOf("User-Agent" to MorphHttpClient.USER_AGENT)
            )
        )
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    companion object {
        const val PROVIDER_ID = "audius"
        private const val BASE_URL = "https://api.audius.co/v1"
        private const val APP_NAME = "MORPH"
    }
}
