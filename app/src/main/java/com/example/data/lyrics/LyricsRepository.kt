package com.example.data.lyrics

import com.example.data.network.MorphHttpClient
import com.example.data.providers.SubsonicMusicProvider
import com.example.domain.models.LyricsData
import com.example.domain.models.Song
import com.example.domain.models.TrackSourceType
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

/**
 * Authorized lyrics provider supporting:
 * 1. Personal Subsonic server lyrics (when playing from a connected personal server).
 * 2. Open LRCLIB catalog (`https://lrclib.net/api/get` & `/api/search`) for synchronized LRC + plain lyrics.
 * Gracefully returns empty lyrics when unavailable — never fabricates or scrapes unauthorized sites.
 */
class LyricsRepository(
    private val httpClient: MorphHttpClient,
    private val subsonicProvider: SubsonicMusicProvider
) {
    private val cache = ConcurrentHashMap<String, LyricsData>()

    suspend fun getLyrics(song: Song): LyricsData {
        cache[song.id]?.let { return it }

        if (!song.supportsLyrics) {
            return LyricsData(trackId = song.id, sourceLabel = "Unavailable")
        }

        // 1. Personal server lyrics if applicable
        if (song.sourceType == TrackSourceType.PERSONAL_SUBSONIC) {
            subsonicProvider.getLyrics(song.effectiveProviderTrackId, song.title, song.artist)?.let { data ->
                cache[song.id] = data
                return data
            }
        }

        // 2. Authorized LRCLIB exact match
        val title = song.title.trim()
        val artist = song.artist.trim().takeUnless { it.equals("Unknown artist", ignoreCase = true) }.orEmpty()
        val album = song.album.trim().takeUnless { it.equals("Unknown album", ignoreCase = true) || it.equals("Audius single", ignoreCase = true) }.orEmpty()
        val durationSec = (song.durationMs / 1_000L).coerceAtLeast(0L)

        if (title.isNotEmpty()) {
            val params = buildList {
                add("track_name=${encode(title)}")
                if (artist.isNotEmpty()) add("artist_name=${encode(artist)}")
                if (album.isNotEmpty()) add("album_name=${encode(album)}")
                if (durationSec > 0L) add("duration=$durationSec")
            }.joinToString("&")

            val exactRes = httpClient.getString(
                url = "https://lrclib.net/api/get?$params",
                providerLabel = "lyrics service",
                maxRetries = 1
            )
            if (exactRes is MorphHttpClient.HttpResult.Success) {
                parseLrclibObject(song.id, exactRes.body)?.let { data ->
                    cache[song.id] = data
                    return data
                }
            }

            // 3. Fallback to LRCLIB search
            val q = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
            val searchRes = httpClient.getString(
                url = "https://lrclib.net/api/search?q=${encode(q)}",
                providerLabel = "lyrics service",
                maxRetries = 0
            )
            if (searchRes is MorphHttpClient.HttpResult.Success) {
                parseLrclibSearch(song.id, searchRes.body)?.let { data ->
                    cache[song.id] = data
                    return data
                }
            }
        }

        return LyricsData(trackId = song.id, sourceLabel = "LRCLIB")
    }

    fun clearCache() {
        cache.clear()
    }

    private fun parseLrclibObject(trackId: String, body: String): LyricsData? {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return fromJson(trackId, obj)
    }

    private fun parseLrclibSearch(trackId: String, body: String): LyricsData? {
        val arr = runCatching { JSONArray(body) }.getOrNull() ?: return null
        // Prefer synced lyrics if present
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val synced = obj.optString("syncedLyrics").trim()
            if (synced.isNotEmpty()) {
                fromJson(trackId, obj)?.let { return it }
            }
        }
        val first = arr.optJSONObject(0) ?: return null
        return fromJson(trackId, first)
    }

    private fun fromJson(trackId: String, obj: JSONObject): LyricsData? {
        val instrumental = obj.optBoolean("instrumental", false)
        val syncedRaw = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plainRaw = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        val syncedLines = LrcParser.parse(syncedRaw)
        if (!instrumental && syncedLines.isEmpty() && plainRaw.isNullOrBlank()) return null
        return LyricsData(
            trackId = trackId,
            sourceLabel = "LRCLIB",
            syncedLines = syncedLines,
            plainLyrics = plainRaw,
            isInstrumental = instrumental
        )
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
