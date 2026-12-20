package com.example.data.providers

import com.example.core.security.UrlValidator
import com.example.domain.models.AlbumDetail
import com.example.domain.models.AlbumSummary
import com.example.domain.models.ArtistDetail
import com.example.domain.models.ArtistSummary
import com.example.domain.models.Song
import com.example.domain.models.TrackAvailability
import com.example.domain.models.TrackSourceType
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

/**
 * Pure-JVM JSON parser for Audius v1 public REST responses backed by Moshi (already a project
 * dependency), so responses can be thoroughly verified in local JVM unit tests without Android
 * org.json stubs.
 */
object AudiusParser {

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun parseTracks(json: String, providerId: String = AudiusMusicProvider.PROVIDER_ID): List<Song> {
        val root = parseRootObject(json) ?: return emptyList()
        val data = root.listOfMaps("data")
        return data.mapNotNull { parseTrackMap(it, providerId) }
    }

    private fun parseTrackMap(obj: Map<String, Any?>, providerId: String): Song? {
        val rawId = obj.string("id") ?: return null

        val isStreamable = obj.boolean("is_streamable", defaultValue = true)
        val isDelete = obj.boolean("is_delete", defaultValue = false)
        if (isDelete) return null

        val title = obj.string("title") ?: return null
        val userObj = obj.map("user")
        val artist = userObj?.string("name") ?: "Unknown artist"
        val artistId = userObj?.string("id")

        val durationSec = obj.long("duration", 0L).coerceAtLeast(0L)
        val genre = obj.string("genre").orEmpty()
        val releaseDate = obj.string("release_date")
        val albumName = obj.string("mood") ?: "Audius single"

        val artworkUrl = extractBestHttpsImage(obj.map("artwork"))

        val permalink = obj.string("permalink").orEmpty()
        val shareUrl = when {
            permalink.startsWith("/") -> "https://audius.co$permalink"
            UrlValidator.isSafeShareUrl(permalink) -> permalink
            else -> null
        }

        return Song(
            id = "audius:$rawId",
            contentUri = "audius://track/$rawId",
            title = title,
            artist = artist,
            album = albumName,
            durationMs = durationSec * 1_000L,
            genre = genre,
            artworkPath = artworkUrl,
            providerId = providerId,
            providerTrackId = rawId,
            sourceType = TrackSourceType.ONLINE_AUDIUS,
            releaseDate = releaseDate,
            availabilityStatus = if (isStreamable) TrackAvailability.AVAILABLE else TrackAvailability.TEMPORARILY_UNAVAILABLE,
            artistId = artistId,
            isStreamable = isStreamable,
            supportsCache = false,
            supportsAnalytics = true,
            supportsLyrics = true,
            supportsRadio = true,
            shareUrl = shareUrl
        )
    }

    fun parseArtistSummaries(json: String, providerId: String = AudiusMusicProvider.PROVIDER_ID): List<ArtistSummary> {
        val root = parseRootObject(json) ?: return emptyList()
        return root.listOfMaps("data").mapNotNull { obj ->
            val id = obj.string("id") ?: return@mapNotNull null
            val name = obj.string("name") ?: return@mapNotNull null
            val picUrl = extractBestHttpsImage(obj.map("profile_picture"))
            ArtistSummary(
                artistId = id,
                providerId = providerId,
                sourceType = TrackSourceType.ONLINE_AUDIUS,
                name = name,
                artworkUrl = picUrl,
                trackCount = obj.int("track_count", 0)
            )
        }
    }

    fun parseArtistDetail(
        artistJson: String,
        tracksJson: String?,
        playlistsJson: String?,
        providerId: String = AudiusMusicProvider.PROVIDER_ID
    ): ArtistDetail? {
        val root = parseRootObject(artistJson) ?: return null
        val obj = root.map("data") ?: return null
        val id = obj.string("id") ?: return null
        val name = obj.string("name") ?: "Unknown artist"
        val picUrl = extractBestHttpsImage(obj.map("profile_picture"))
        val tracks = if (!tracksJson.isNullOrBlank()) parseTracks(tracksJson, providerId) else emptyList()
        val albums = if (!playlistsJson.isNullOrBlank()) parsePlaylistSummaries(playlistsJson, providerId) else emptyList()
        return ArtistDetail(
            artistId = id,
            providerId = providerId,
            sourceType = TrackSourceType.ONLINE_AUDIUS,
            name = name,
            artworkUrl = picUrl,
            bio = obj.string("bio"),
            followerCount = obj.intOrNull("follower_count")?.takeIf { it >= 0 },
            trackCount = obj.int("track_count", tracks.size).takeIf { it >= 0 },
            tracks = tracks,
            albums = albums
        )
    }

    fun parsePlaylistSummaries(json: String, providerId: String = AudiusMusicProvider.PROVIDER_ID): List<AlbumSummary> {
        val root = parseRootObject(json) ?: return emptyList()
        return root.listOfMaps("data").mapNotNull { obj ->
            val id = obj.string("id") ?: return@mapNotNull null
            val title = obj.string("playlist_name") ?: return@mapNotNull null
            val artist = obj.map("user")?.string("name") ?: "Audius"
            val artUrl = extractBestHttpsImage(obj.map("artwork"))
            val year = obj.string("release_date")?.take(4)?.takeIf { it.length == 4 }
            val fallbackCount = (obj["playlist_contents"] as? List<*>)?.size ?: 0
            val count = obj.int("track_count", fallbackCount)
            AlbumSummary(
                albumId = id,
                providerId = providerId,
                sourceType = TrackSourceType.ONLINE_AUDIUS,
                title = title,
                artist = artist,
                artworkUrl = artUrl,
                releaseYear = year,
                trackCount = count
            )
        }
    }

    fun parseAlbumDetail(
        playlistJson: String,
        tracksJson: String?,
        providerId: String = AudiusMusicProvider.PROVIDER_ID
    ): AlbumDetail? {
        val root = parseRootObject(playlistJson) ?: return null
        val obj = root.listOfMaps("data").firstOrNull() ?: root.map("data") ?: return null
        val id = obj.string("id") ?: return null
        val title = obj.string("playlist_name") ?: "Playlist"
        val artist = obj.map("user")?.string("name") ?: "Audius"
        val artUrl = extractBestHttpsImage(obj.map("artwork"))
        val tracks = if (!tracksJson.isNullOrBlank()) parseTracks(tracksJson, providerId) else emptyList()
        return AlbumDetail(
            albumId = id,
            providerId = providerId,
            sourceType = TrackSourceType.ONLINE_AUDIUS,
            title = title,
            artist = artist,
            artworkUrl = artUrl,
            releaseDate = obj.string("release_date"),
            description = obj.string("description"),
            tracks = tracks
        )
    }

    private fun extractBestHttpsImage(imgMap: Map<String, Any?>?): String? {
        if (imgMap == null) return null
        return listOf("480x480", "1000x1000", "150x150").firstNotNullOfOrNull { key ->
            imgMap.string(key)?.takeIf { UrlValidator.isValidPublicHttpsUrl(it) }
        }
    }

    private fun parseRootObject(json: String): Map<String, Any?>? {
        if (json.isBlank()) return null
        return runCatching { mapAdapter.fromJson(json) }.getOrNull()
    }

    private fun Map<String, Any?>.string(key: String): String? {
        val value = this[key] as? String ?: return null
        return value.trim().takeIf { it.isNotEmpty() }
    }

    private fun Map<String, Any?>.boolean(key: String, defaultValue: Boolean): Boolean {
        return when (val value = this[key]) {
            is Boolean -> value
            is String -> value.toBooleanStrictOrNull() ?: defaultValue
            else -> defaultValue
        }
    }

    private fun Map<String, Any?>.long(key: String, defaultValue: Long): Long {
        return when (val value = this[key]) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull() ?: defaultValue
            else -> defaultValue
        }
    }

    private fun Map<String, Any?>.int(key: String, defaultValue: Int): Int {
        return intOrNull(key) ?: defaultValue
    }

    private fun Map<String, Any?>.intOrNull(key: String): Int? {
        return when (val value = this[key]) {
            is Number -> value.toInt()
            is String -> value.toIntOrNull()
            else -> null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.map(key: String): Map<String, Any?>? {
        return this[key] as? Map<String, Any?>
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.listOfMaps(key: String): List<Map<String, Any?>> {
        val rawList = this[key] as? List<*> ?: return emptyList()
        return rawList.mapNotNull { it as? Map<String, Any?> }
    }
}
