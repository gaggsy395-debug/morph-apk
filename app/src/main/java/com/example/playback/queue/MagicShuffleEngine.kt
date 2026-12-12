package com.example.playback.queue

import androidx.core.graphics.ColorUtils
import com.example.domain.models.Song
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/**
 * Offline intelligent queue curator for Magic Shuffle.
 * Sequences tracks to avoid back-to-back artist/album repetition while
 * smoothing genre, artwork color mood, and track pacing transitions.
 */
object MagicShuffleEngine {

    fun curate(
        library: List<Song>,
        anchorSongId: String? = null,
        random: Random = Random.Default
    ): List<Song> {
        if (library.size <= 1) return library

        val pool = library.toMutableList()
        val result = ArrayList<Song>(library.size)

        val anchorIdx = if (anchorSongId != null) {
            pool.indexOfFirst { it.id == anchorSongId }
        } else {
            -1
        }
        val firstSong = if (anchorIdx >= 0) {
            pool.removeAt(anchorIdx)
        } else {
            pool.removeAt(random.nextInt(pool.size))
        }
        result.add(firstSong)

        val recentArtists = ArrayDeque<String>()
        val recentAlbums = ArrayDeque<String>()
        recordHistory(firstSong, recentArtists, recentAlbums)

        while (pool.isNotEmpty()) {
            val previous = result.last()
            // Sample up to 48 candidates for O(N) performance on massive libraries
            val candidateCount = min(pool.size, 48)
            var bestPoolIndex = 0
            var bestScore = Double.NEGATIVE_INFINITY

            for (step in 0 until candidateCount) {
                val poolIdx = if (pool.size <= 48) {
                    step
                } else {
                    random.nextInt(pool.size)
                }
                val candidate = pool[poolIdx]
                val score = scoreCandidate(
                    previous = previous,
                    candidate = candidate,
                    recentArtists = recentArtists,
                    recentAlbums = recentAlbums,
                    random = random
                )
                if (score > bestScore) {
                    bestScore = score
                    bestPoolIndex = poolIdx
                }
            }

            val chosen = pool.removeAt(bestPoolIndex)
            result.add(chosen)
            recordHistory(chosen, recentArtists, recentAlbums)
        }

        return result
    }

    /**
     * Dynamically picks the next random song while playing, avoiding already-played
     * tracks in the current cycle and immediate artist/album repetition without
     * altering the visible list/carousel order.
     */
    fun pickNext(
        library: List<Song>,
        currentSong: Song?,
        playedSongIds: Set<String>,
        recentArtists: ArrayDeque<String> = ArrayDeque(),
        recentAlbums: ArrayDeque<String> = ArrayDeque(),
        random: Random = Random.Default
    ): Song? {
        if (library.isEmpty()) return null
        if (library.size == 1) return library.first()

        val unplayed = library.filter { it.id != currentSong?.id && it.id !in playedSongIds }
        val candidates = if (unplayed.isNotEmpty()) {
            unplayed
        } else {
            library.filter { it.id != currentSong?.id }
        }
        if (candidates.isEmpty()) return library.first()
        if (candidates.size == 1) return candidates.first()
        if (currentSong == null) return candidates[random.nextInt(candidates.size)]

        val sampleCount = min(candidates.size, 48)
        var bestSong = candidates[0]
        var bestScore = Double.NEGATIVE_INFINITY

        for (step in 0 until sampleCount) {
            val candidate = if (candidates.size <= 48) {
                candidates[step]
            } else {
                candidates[random.nextInt(candidates.size)]
            }
            val score = scoreCandidate(
                previous = currentSong,
                candidate = candidate,
                recentArtists = recentArtists,
                recentAlbums = recentAlbums,
                random = random
            )
            if (score > bestScore) {
                bestScore = score
                bestSong = candidate
            }
        }
        return bestSong
    }

    fun recordHistory(
        song: Song,
        recentArtists: ArrayDeque<String>,
        recentAlbums: ArrayDeque<String>
    ) {
        val artistKey = song.artist.trim().lowercase()
        if (artistKey.isNotBlank() && artistKey != "unknown artist") {
            recentArtists.addLast(artistKey)
            if (recentArtists.size > 3) recentArtists.removeFirst()
        }
        val albumKey = song.album.trim().lowercase()
        if (albumKey.isNotBlank()) {
            recentAlbums.addLast(albumKey)
            if (recentAlbums.size > 2) recentAlbums.removeFirst()
        }
    }

    private fun scoreCandidate(
        previous: Song,
        candidate: Song,
        recentArtists: ArrayDeque<String>,
        recentAlbums: ArrayDeque<String>,
        random: Random
    ): Double {
        var score = random.nextDouble(0.0, 2.4)

        val candArtist = candidate.artist.trim().lowercase()
        if (candArtist.isNotBlank() && candArtist != "unknown artist") {
            val artistIndexFromEnd = recentArtists.lastIndexOf(candArtist)
            if (artistIndexFromEnd >= 0) {
                val recency = recentArtists.size - artistIndexFromEnd
                score -= when (recency) {
                    1 -> 12.0 // Strong penalty for immediate repeat artist
                    2 -> 6.5
                    else -> 3.0
                }
            } else {
                score += 1.2 // Fresh artist variety bonus
            }
        }

        val candAlbum = candidate.album.trim().lowercase()
        if (candAlbum.isNotBlank() && candAlbum in recentAlbums) {
            score -= 4.5
        }

        // Genre affinity for cohesive mood flow
        val prevGenre = previous.genre.trim().lowercase()
        val candGenre = candidate.genre.trim().lowercase()
        if (prevGenre.isNotBlank() && candGenre.isNotBlank()) {
            if (prevGenre == candGenre) {
                score += 2.2
            } else if (prevGenre.contains(candGenre) || candGenre.contains(prevGenre)) {
                score += 1.4
            }
        }

        // Artwork color-mood continuity (hue & luminance proximity)
        val prevColor = previous.accentColor ?: previous.dominantColor
        val candColor = candidate.accentColor ?: candidate.dominantColor
        if (prevColor != null && candColor != null) {
            score += colorAffinityScore(prevColor.toInt(), candColor.toInt())
        }

        // Track duration pacing continuity
        if (previous.durationMs > 0L && candidate.durationMs > 0L) {
            val ratio = min(previous.durationMs, candidate.durationMs).toDouble() /
                maxOf(previous.durationMs, candidate.durationMs).toDouble()
            score += ratio * 0.85
        }

        return score
    }

    private fun colorAffinityScore(argbA: Int, argbB: Int): Double {
        val hslA = FloatArray(3)
        val hslB = FloatArray(3)
        ColorUtils.colorToHSL(argbA, hslA)
        ColorUtils.colorToHSL(argbB, hslB)

        val rawHueDiff = abs(hslA[0] - hslB[0])
        val hueDiff = min(rawHueDiff, 360f - rawHueDiff) / 180f // 0..1
        val lumDiff = abs(hslA[2] - hslB[2]) // 0..1
        return ((1f - hueDiff) * 1.1 + (1f - lumDiff) * 0.5)
    }
}
