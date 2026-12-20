package com.example.data.providers

import com.example.core.utilities.SearchQueryNormalizer
import com.example.domain.models.AlbumDetail
import com.example.domain.models.AlbumSummary
import com.example.domain.models.ArtistDetail
import com.example.domain.models.ArtistSummary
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
import com.example.domain.repositories.MusicRepository
import kotlinx.coroutines.flow.first

/**
 * Adapts the existing SAF local music library into the unified provider contract.
 */
class LocalMusicProvider(
    private val musicRepository: MusicRepository
) : MusicProvider {

    override val providerId: String = PROVIDER_ID
    override val sourceType: TrackSourceType = TrackSourceType.LOCAL
    override val displayName: String = "On device"

    override val capabilities: Set<ProviderCapability> = setOf(
        ProviderCapability.SEARCH_TRACKS,
        ProviderCapability.SEARCH_ARTISTS,
        ProviderCapability.SEARCH_ALBUMS,
        ProviderCapability.ARTIST_DETAILS,
        ProviderCapability.ALBUM_DETAILS,
        ProviderCapability.RELATED_TRACKS,
        ProviderCapability.STREAMING,
        ProviderCapability.LYRICS,
        ProviderCapability.ECHO_ANALYTICS
    )

    override fun info(): MusicProviderInfo {
        val state = musicRepository.sourceState.value
        val hasFolder = !state.folderUri.isNullOrBlank()
        val connState = when {
            state.permissionRevoked -> ProviderConnectionState.ERROR
            hasFolder -> ProviderConnectionState.ACTIVE
            else -> ProviderConnectionState.NOT_CONFIGURED
        }
        val status = when {
            state.permissionRevoked -> "Folder permission needed"
            hasFolder -> "${state.songCount} ${if (state.songCount == 1) "track" else "tracks"} in ${state.folderDisplayName ?: "folder"}"
            else -> "No folder selected"
        }
        return MusicProviderInfo(
            providerId = providerId,
            sourceType = sourceType,
            displayName = displayName,
            description = "Play audio files stored locally on your device.",
            isEnabled = true,
            connectionState = connState,
            capabilities = capabilities,
            statusDetail = status
        )
    }

    override suspend fun search(
        query: String,
        offset: Int,
        limit: Int
    ): ProviderResult<SearchPageResult> {
        val allSongs = musicRepository.songs.first()
        val matching = if (query.isBlank()) {
            allSongs
        } else {
            allSongs.filter { SearchQueryNormalizer.matchesSong(it, query) }
        }
        val sliced = matching.drop(offset.coerceAtLeast(0)).take(limit.coerceIn(1, 200))

        val artists = if (offset == 0 && query.isNotBlank()) {
            matching
                .groupBy { SearchQueryNormalizer.normalizeForMatching(it.artist) }
                .values
                .mapNotNull { group ->
                    val first = group.firstOrNull() ?: return@mapNotNull null
                    if (first.artist.equals("Unknown artist", ignoreCase = true)) return@mapNotNull null
                    ArtistSummary(
                        artistId = "local_artist:${first.artist}",
                        providerId = providerId,
                        sourceType = sourceType,
                        name = first.artist,
                        artworkUrl = first.artworkPath,
                        trackCount = group.size
                    )
                }
                .take(8)
        } else {
            emptyList()
        }

        val albums = if (offset == 0 && query.isNotBlank()) {
            matching
                .groupBy { SearchQueryNormalizer.normalizeForMatching(it.album) }
                .values
                .mapNotNull { group ->
                    val first = group.firstOrNull() ?: return@mapNotNull null
                    if (first.album.equals("Unknown album", ignoreCase = true)) return@mapNotNull null
                    AlbumSummary(
                        albumId = "local_album:${first.album}",
                        providerId = providerId,
                        sourceType = sourceType,
                        title = first.album,
                        artist = first.artist,
                        artworkUrl = first.artworkPath,
                        trackCount = group.size
                    )
                }
                .take(8)
        } else {
            emptyList()
        }

        return ProviderResult.Success(
            SearchPageResult(
                tracks = sliced,
                artists = artists,
                albums = albums,
                hasMoreOnline = false,
                nextOffset = offset + sliced.size
            )
        )
    }

    override suspend fun getArtistDetail(artistId: String): ProviderResult<ArtistDetail> {
        val targetName = artistId.removePrefix("local_artist:").trim()
        val targetKey = SearchQueryNormalizer.normalizeForMatching(targetName)
        val allSongs = musicRepository.songs.first()
        val tracks = allSongs.filter {
            SearchQueryNormalizer.normalizeForMatching(it.artist) == targetKey
        }
        if (tracks.isEmpty()) {
            return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.NOT_FOUND, "No local tracks found for this artist.")
            )
        }
        val albums = tracks.groupBy { SearchQueryNormalizer.normalizeForMatching(it.album) }
            .values
            .map { group ->
                val sample = group.first()
                AlbumSummary(
                    albumId = "local_album:${sample.album}",
                    providerId = providerId,
                    sourceType = sourceType,
                    title = sample.album,
                    artist = sample.artist,
                    artworkUrl = sample.artworkPath,
                    trackCount = group.size
                )
            }
        return ProviderResult.Success(
            ArtistDetail(
                artistId = artistId,
                providerId = providerId,
                sourceType = sourceType,
                name = tracks.first().artist,
                artworkUrl = tracks.firstOrNull { !it.artworkPath.isNullOrBlank() }?.artworkPath,
                trackCount = tracks.size,
                tracks = tracks,
                albums = albums
            )
        )
    }

    override suspend fun getAlbumDetail(albumId: String): ProviderResult<AlbumDetail> {
        val targetName = albumId.removePrefix("local_album:").trim()
        val targetKey = SearchQueryNormalizer.normalizeForMatching(targetName)
        val allSongs = musicRepository.songs.first()
        val tracks = allSongs
            .filter { SearchQueryNormalizer.normalizeForMatching(it.album) == targetKey }
            .sortedWith(compareBy({ it.discNumber }, { it.trackNumber }, { it.title.lowercase() }))
        if (tracks.isEmpty()) {
            return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.NOT_FOUND, "No local tracks found for this album.")
            )
        }
        val sample = tracks.first()
        return ProviderResult.Success(
            AlbumDetail(
                albumId = albumId,
                providerId = providerId,
                sourceType = sourceType,
                title = sample.album,
                artist = sample.artist,
                artworkUrl = tracks.firstOrNull { !it.artworkPath.isNullOrBlank() }?.artworkPath,
                tracks = tracks
            )
        )
    }

    override suspend fun getRelatedTracks(track: Song, limit: Int): ProviderResult<List<Song>> {
        val allSongs = musicRepository.songs.first().filter { it.id != track.id }
        val sameGenreOrArtist = allSongs.filter {
            (track.genre.isNotBlank() && it.genre.equals(track.genre, ignoreCase = true)) ||
                it.artist.equals(track.artist, ignoreCase = true)
        }
        val result = if (sameGenreOrArtist.size >= limit) {
            sameGenreOrArtist.take(limit)
        } else {
            (sameGenreOrArtist + allSongs.filterNot { it in sameGenreOrArtist }).take(limit)
        }
        return ProviderResult.Success(result)
    }

    override suspend fun resolveStream(
        providerTrackId: String,
        quality: AudioQuality
    ): ProviderResult<RemoteStreamSpec> {
        val song = musicRepository.songs.first().firstOrNull { it.id == providerTrackId }
            ?: return ProviderResult.Error(
                ProviderFailure(NetworkErrorKind.NOT_FOUND, "This local file is no longer available.")
            )
        return ProviderResult.Success(RemoteStreamSpec(streamUrl = song.contentUri))
    }

    companion object {
        const val PROVIDER_ID = "local"
    }
}
