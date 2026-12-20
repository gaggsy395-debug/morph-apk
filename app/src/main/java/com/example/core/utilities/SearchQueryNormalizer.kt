package com.example.core.utilities

import com.example.domain.models.Song
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Multilingual Unicode-safe search normalization and duplicate matching.
 * Preserves Indic/Malayalam/Tamil/Hindi/Arabic/Korean/Japanese scripts while stripping
 * extraneous whitespace and Latin combining diacritics.
 */
object SearchQueryNormalizer {

    private val whitespaceRegex = Regex("\\s+")
    private val latinDiacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val punctuationRegex = Regex("[\\p{Punct}&&[^&']]")

    /**
     * Normalizes query text for API submission (NFC form, trimmed, single spaces).
     * Never strips native Unicode vowel signs needed by Malayalam, Tamil, Hindi, Telugu, etc.
     */
    fun normalizeForApi(raw: String): String {
        val nfc = Normalizer.normalize(raw.trim(), Normalizer.Form.NFC)
        return nfc.replace(whitespaceRegex, " ").take(120)
    }

    /**
     * Normalizes text for case-insensitive local matching while preserving non-Latin scripts.
     */
    fun normalizeForMatching(raw: String): String {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        if (trimmed.isEmpty()) return ""
        val nfc = Normalizer.normalize(trimmed, Normalizer.Form.NFC)
        return if (containsNonLatinScript(nfc)) {
            nfc.replace(punctuationRegex, " ").replace(whitespaceRegex, " ").trim()
        } else {
            val nfd = Normalizer.normalize(nfc, Normalizer.Form.NFD)
            nfd.replace(latinDiacriticsRegex, "")
                .replace(punctuationRegex, " ")
                .replace(whitespaceRegex, " ")
                .trim()
        }
    }

    fun tokenize(raw: String): List<String> {
        val normalized = normalizeForMatching(raw)
        if (normalized.isEmpty()) return emptyList()
        return normalized.split(' ').filter { it.isNotBlank() }
    }

    fun matchesSong(song: Song, query: String): Boolean {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return true
        val haystack = normalizeForMatching(
            "${song.title} ${song.artist} ${song.album} ${song.genre} ${song.language.orEmpty()}"
        )
        return tokens.all { token -> haystack.contains(token) }
    }

    /**
     * Returns true if two tracks likely represent the same recording across sources.
     * Used to prefer local device copies over online duplicates in unified search.
     */
    fun isLikelyDuplicate(a: Song, b: Song): Boolean {
        if (a.id == b.id) return true
        val titleA = normalizeForMatching(a.title)
        val titleB = normalizeForMatching(b.title)
        if (titleA.isEmpty() || titleA != titleB) return false
        val artistA = normalizeForMatching(a.artist)
        val artistB = normalizeForMatching(b.artist)
        if (artistA.isEmpty() || artistB.isEmpty() || artistA != artistB) return false
        if (a.durationMs <= 0L || b.durationMs <= 0L) return true
        return abs(a.durationMs - b.durationMs) <= 4_000L
    }

    fun deduplicatePreferLocal(songs: List<Song>): List<Song> {
        val result = ArrayList<Song>(songs.size)
        val locals = songs.filter { !it.isRemote }
        result.addAll(locals)
        for (candidate in songs) {
            if (!candidate.isRemote) continue
            val alreadyPresent = result.any { existing -> isLikelyDuplicate(existing, candidate) }
            if (!alreadyPresent) {
                result.add(candidate)
            }
        }
        return result
    }

    private fun containsNonLatinScript(text: String): Boolean {
        return text.any { ch ->
            ch.code > 0x024F && !Character.isWhitespace(ch) && !Character.isDigit(ch)
        }
    }
}
