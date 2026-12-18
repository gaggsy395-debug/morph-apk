package com.example.data.ai

import com.example.domain.models.MusicCollection
import com.example.domain.models.Song

/**
 * Privacy-first outbound track metadata snapshot sent to Gemini only on explicit user action.
 * Audio bytes, lyrics, content URIs, and local file paths are never included.
 */
data class TrackMetadataInput(
    val key: String,
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val existingGenre: String,
    val durationSec: Int
)

data class MoodPlaylistDraft(
    val name: String,
    val description: String,
    val trackIds: List<String>
)

data class GenreSortProgress(
    val completedTracks: Int,
    val totalTracks: Int,
    val currentBatch: Int,
    val totalBatches: Int
)

data class GenreMergeOp(
    val existingCollectionId: String?,
    val collectionName: String,
    val newTrackIdsToAdd: List<String>
)

sealed interface AiRetryAction {
    data object SortByGenre : AiRetryAction
    data class CreateMood(val moodPrompt: String) : AiRetryAction
}

sealed interface AiPlaylistState {
    data object Idle : AiPlaylistState

    data class RunningGenreSort(
        val completedTracks: Int,
        val totalTracks: Int,
        val currentBatch: Int,
        val totalBatches: Int
    ) : AiPlaylistState

    data class RunningMoodPlaylist(
        val moodPrompt: String
    ) : AiPlaylistState

    data class Success(
        val message: String,
        val affectedCollectionIds: List<String> = emptyList()
    ) : AiPlaylistState

    data class Error(
        val message: String,
        val retryAction: AiRetryAction
    ) : AiPlaylistState
}

/**
 * Pure Kotlin planning, normalization, batching, validation, and merge helpers
 * for AI-generated genre and mood playlists.
 */
object AiPlaylistPlanner {

    const val GENRE_BATCH_SIZE = 50
    const val MOOD_SINGLE_CALL_THRESHOLD = 75
    const val MOOD_BATCH_SIZE = 60
    const val MAX_MOOD_TRACKS = 45

    private val CANONICAL_GENRES = mapOf(
        "hip hop" to "Hip-Hop",
        "hip-hop" to "Hip-Hop",
        "hiphop" to "Hip-Hop",
        "rap" to "Hip-Hop",
        "lo fi" to "Lo-Fi",
        "lo-fi" to "Lo-Fi",
        "lofi" to "Lo-Fi",
        "r&b" to "R&B",
        "rnb" to "R&B",
        "r & b" to "R&B",
        "edm" to "Electronic",
        "synthwave" to "Synthwave",
        "k-pop" to "K-Pop",
        "kpop" to "K-Pop",
        "j-pop" to "J-Pop",
        "jpop" to "J-Pop",
        "ost" to "Soundtrack",
        "soundtracks" to "Soundtrack",
        "alt" to "Alternative",
        "alt rock" to "Alternative Rock",
        "indie pop" to "Indie Pop",
        "indie rock" to "Indie Rock"
    )

    fun toMetadataInputs(songs: List<Song>): List<TrackMetadataInput> {
        return songs.mapIndexed { index, song ->
            TrackMetadataInput(
                key = "t${index + 1}",
                songId = song.id,
                title = song.title.trim().ifBlank { "Untitled" }.take(120),
                artist = song.artist.trim().ifBlank { "Unknown Artist" }.take(80),
                album = song.album.trim().take(80),
                existingGenre = song.genre.trim().take(40),
                durationSec = (song.durationMs.coerceAtLeast(0L) / 1000L).toInt()
            )
        }
    }

    fun <T> chunkTracks(items: List<T>, chunkSize: Int = GENRE_BATCH_SIZE): List<List<T>> {
        if (items.isEmpty()) return emptyList()
        val safeSize = chunkSize.coerceAtLeast(1)
        return items.chunked(safeSize)
    }

    fun normalizeGenreName(raw: String): String {
        val collapsed = raw
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '\'', '.', ',', ':', ';')
        if (collapsed.isEmpty()) return ""
        val lower = collapsed.lowercase()
        CANONICAL_GENRES[lower]?.let { return it }
        val formatted = collapsed.split(" ").joinToString(" ") { word ->
            word.split("-").joinToString("-") { part ->
                when {
                    part.isEmpty() -> part
                    part.equals("r&b", ignoreCase = true) -> "R&B"
                    part.equals("dj", ignoreCase = true) -> "DJ"
                    part.equals("edm", ignoreCase = true) -> "EDM"
                    part.length == 1 -> part.uppercase()
                    else -> part.lowercase().replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase() else ch.toString()
                    }
                }
            }
        }
        return formatted.take(40).trim()
    }

    fun cleanPlaylistName(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '\'', '.', ',', ':', ';')
        if (cleaned.isNotEmpty()) {
            return cleaned.take(48).trim()
        }
        val cleanFallback = fallback
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(48)
        return if (cleanFallback.isNotEmpty()) {
            cleanFallback.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
        } else {
            "Mood Mix"
        }
    }

    /**
     * Validates Gemini-returned short track keys strictly against the real local batch map,
     * normalizes genre labels, deduplicates track IDs per genre, and drops empty buckets.
     */
    fun validateAndGroupGenreBuckets(
        rawBuckets: List<Pair<String, List<String>>>,
        keyToSongId: Map<String, String>
    ): Map<String, List<String>> {
        val grouped = linkedMapOf<String, LinkedHashSet<String>>()
        for ((rawGenre, rawKeys) in rawBuckets) {
            val genreName = normalizeGenreName(rawGenre)
            if (genreName.isEmpty()) continue
            val validIds = rawKeys.mapNotNull { key ->
                keyToSongId[key.trim()]
            }
            if (validIds.isEmpty()) continue
            val set = grouped.getOrPut(genreName) { linkedSetOf() }
            set.addAll(validIds)
        }
        return grouped.mapValues { it.value.toList() }
    }

    /**
     * Merges genre assignments into existing collections matched case-insensitively by name,
     * adding only tracks not already present and leaving unrelated manual collections untouched.
     */
    fun planGenreCollectionMerge(
        genreBuckets: Map<String, List<String>>,
        existingCollections: List<MusicCollection>
    ): List<GenreMergeOp> {
        val existingByNormalizedName = existingCollections.associateBy {
            normalizeGenreName(it.name).lowercase()
        }
        val ops = mutableListOf<GenreMergeOp>()
        for ((genreName, candidateIds) in genreBuckets) {
            val normalizedName = normalizeGenreName(genreName)
            if (normalizedName.isEmpty()) continue
            val uniqueCandidates = candidateIds.distinct()
            if (uniqueCandidates.isEmpty()) continue

            val existing = existingByNormalizedName[normalizedName.lowercase()]
            if (existing != null) {
                val existingIds = existing.orderedTrackIds.toSet()
                val toAdd = uniqueCandidates.filterNot { it in existingIds }
                if (toAdd.isNotEmpty()) {
                    ops.add(
                        GenreMergeOp(
                            existingCollectionId = existing.id,
                            collectionName = existing.name,
                            newTrackIdsToAdd = toAdd
                        )
                    )
                }
            } else {
                ops.add(
                    GenreMergeOp(
                        existingCollectionId = null,
                        collectionName = normalizedName,
                        newTrackIdsToAdd = uniqueCandidates
                    )
                )
            }
        }
        return ops
    }

    fun validateMoodTrackIds(
        rawKeys: List<String>,
        keyToSongId: Map<String, String>,
        maxTracks: Int = MAX_MOOD_TRACKS
    ): List<String> {
        val seen = linkedSetOf<String>()
        for (rawKey in rawKeys) {
            val realId = keyToSongId[rawKey.trim()] ?: continue
            seen.add(realId)
            if (seen.size >= maxTracks) break
        }
        return seen.toList()
    }

    fun mergeMoodTrackBatches(
        batchSelections: List<List<String>>,
        maxTracks: Int = MAX_MOOD_TRACKS
    ): List<String> {
        val merged = linkedSetOf<String>()
        var round = 0
        while (merged.size < maxTracks) {
            var addedThisRound = false
            for (batch in batchSelections) {
                val candidate = batch.getOrNull(round) ?: continue
                if (merged.add(candidate)) {
                    addedThisRound = true
                    if (merged.size >= maxTracks) break
                }
            }
            if (!addedThisRound) break
            round++
        }
        return merged.toList()
    }

    fun formatCompactTrackLine(track: TrackMetadataInput): String {
        val sb = StringBuilder()
        sb.append(track.key)
            .append(" | ")
            .append(track.title)
            .append(" — ")
            .append(track.artist)
        if (track.album.isNotBlank()) {
            sb.append(" | album: ").append(track.album)
        }
        if (track.existingGenre.isNotBlank()) {
            sb.append(" | tag: ").append(track.existingGenre)
        }
        if (track.durationSec > 0) {
            sb.append(" | ").append(track.durationSec).append("s")
        }
        return sb.toString()
    }

    fun buildGenreSummaryMessage(
        createdCount: Int,
        updatedCount: Int,
        organizedTrackCount: Int
    ): String {
        val playlistTotal = createdCount + updatedCount
        if (playlistTotal == 0 || organizedTrackCount == 0) {
            return "All sorted tracks are already in matching genre playlists."
        }
        val tracksLabel = "$organizedTrackCount ${if (organizedTrackCount == 1) "track" else "tracks"}"
        return when {
            createdCount > 0 && updatedCount > 0 ->
                "Organized $tracksLabel across $createdCount new and $updatedCount updated genre ${if (playlistTotal == 1) "playlist" else "playlists"}."
            createdCount > 0 ->
                "Created $createdCount genre ${if (createdCount == 1) "playlist" else "playlists"} ($tracksLabel)."
            else ->
                "Updated $updatedCount genre ${if (updatedCount == 1) "playlist" else "playlists"} with $tracksLabel."
        }
    }

    fun extractErrorMessage(error: Throwable): String {
        val raw = error.localizedMessage.orEmpty().trim()
        val lower = raw.lowercase()
        return when {
            "app check" in lower || "403" in lower ->
                "AI verification failed (App Check / HTTP 403). Please try again in a moment."
            "429" in lower || "quota" in lower || "resource_exhausted" in lower || "resource exhausted" in lower ->
                "Gemini free-tier limit reached right now. Please wait a minute and try again."
            "unable to resolve host" in lower || "network" in lower || "connectexception" in lower || "unknownhost" in lower ->
                "No internet connection. Connect and try again."
            "timed out" in lower || "timeout" in lower ->
                "The AI request timed out. Please try again."
            raw.isNotBlank() -> raw.take(160)
            else -> "Unable to organize playlists right now. Please try again."
        }
    }
}
