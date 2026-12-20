package com.example.data.providers

import com.example.domain.models.AlbumDetail
import com.example.domain.models.ArtistDetail
import com.example.domain.models.AudioQuality
import com.example.domain.models.MusicProviderInfo
import com.example.domain.models.ProviderCapability
import com.example.domain.models.ProviderFailure
import com.example.domain.models.RemoteStreamSpec
import com.example.domain.models.SearchPageResult
import com.example.domain.models.Song
import com.example.domain.models.TrackSourceType

sealed interface ProviderResult<out T> {
    data class Success<T>(val value: T) : ProviderResult<T>
    data class Error(val failure: ProviderFailure) : ProviderResult<Nothing>
}

/**
 * Capability-aware abstraction for any music source (local device, authorized online catalog,
 * or personal Subsonic/Navidrome server).
 */
interface MusicProvider {
    val providerId: String
    val sourceType: TrackSourceType
    val displayName: String
    val capabilities: Set<ProviderCapability>

    fun info(): MusicProviderInfo

    fun supports(capability: ProviderCapability): Boolean = capability in capabilities

    suspend fun search(query: String, offset: Int = 0, limit: Int = 25): ProviderResult<SearchPageResult>

    suspend fun getTrending(limit: Int = 20): ProviderResult<List<Song>> =
        ProviderResult.Success(emptyList())

    suspend fun getArtistDetail(artistId: String): ProviderResult<ArtistDetail>

    suspend fun getAlbumDetail(albumId: String): ProviderResult<AlbumDetail>

    suspend fun getRelatedTracks(track: Song, limit: Int = 15): ProviderResult<List<Song>> =
        ProviderResult.Success(emptyList())

    suspend fun resolveStream(
        providerTrackId: String,
        quality: AudioQuality
    ): ProviderResult<RemoteStreamSpec>
}
