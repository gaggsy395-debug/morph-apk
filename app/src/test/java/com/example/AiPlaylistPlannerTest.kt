package com.example

import com.example.data.ai.AiPlaylistPlanner
import com.example.domain.models.MusicCollection
import com.example.domain.models.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPlaylistPlannerTest {

    private fun sampleSong(id: String, title: String, artist: String = "Artist", genre: String = ""): Song =
        Song(
            id = id,
            contentUri = "content://media/external/audio/$id",
            title = title,
            artist = artist,
            album = "Album $id",
            durationMs = 215_000L,
            genre = genre
        )

    @Test
    fun toMetadataInputs_usesCompactShortKeysAndOmitsFilePaths() {
        val songs = listOf(
            sampleSong("uuid-alpha", "Midnight City", "M83", "Synthpop"),
            sampleSong("uuid-beta", "   ", "   ")
        )
        val inputs = AiPlaylistPlanner.toMetadataInputs(songs)

        assertEquals(2, inputs.size)
        assertEquals("t1", inputs[0].key)
        assertEquals("uuid-alpha", inputs[0].songId)
        assertEquals(215, inputs[0].durationSec)
        assertEquals("Synthpop", inputs[0].existingGenre)
        assertEquals("Untitled", inputs[1].title)
        assertEquals("Unknown Artist", inputs[1].artist)

        val formatted = AiPlaylistPlanner.formatCompactTrackLine(inputs[0])
        assertTrue(!formatted.contains("content://"))
    }

    @Test
    fun chunkTracks_handlesEmptyExactAndRemainderBatches() {
        assertTrue(AiPlaylistPlanner.chunkTracks(emptyList<Int>(), 50).isEmpty())

        val items = (1..120).toList()
        val chunks = AiPlaylistPlanner.chunkTracks(items, 50)
        assertEquals(3, chunks.size)
        assertEquals(50, chunks[0].size)
        assertEquals(50, chunks[1].size)
        assertEquals(20, chunks[2].size)
    }

    @Test
    fun normalizeGenreName_cleansAliasesAndTitleCases() {
        assertEquals("Hip-Hop", AiPlaylistPlanner.normalizeGenreName("  hip hop. "))
        assertEquals("Lo-Fi", AiPlaylistPlanner.normalizeGenreName("lofi"))
        assertEquals("R&B", AiPlaylistPlanner.normalizeGenreName("rnb"))
        assertEquals("Dream Pop", AiPlaylistPlanner.normalizeGenreName("dream   pop"))
        assertEquals("", AiPlaylistPlanner.normalizeGenreName("  \"\"  "))
    }

    @Test
    fun validateAndGroupGenreBuckets_rejectsHallucinatedKeysAndDeduplicates() {
        val keyMap = mapOf("t1" to "id-1", "t2" to "id-2", "t3" to "id-3")
        val raw = listOf(
            "indie" to listOf("t1", "fake-key", "t1", "t2"),
            "INDIE" to listOf("t2", "t3"),
            "Empty Genre" to listOf("ghost-1")
        )
        val result = AiPlaylistPlanner.validateAndGroupGenreBuckets(raw, keyMap)

        assertEquals(1, result.size)
        assertEquals(listOf("id-1", "id-2", "id-3"), result["Indie"])
    }

    @Test
    fun planGenreCollectionMerge_mergesCaseInsensitivelyWithoutDuplicatesAndProtectsManualPlaylists() {
        val existing = listOf(
            MusicCollection(
                id = "col-indie",
                name = "indie",
                createdAt = 1L,
                updatedAt = 1L,
                orderedTrackIds = listOf("id-1", "id-2")
            ),
            MusicCollection(
                id = "col-manual",
                name = "Gym Favorites",
                createdAt = 2L,
                updatedAt = 2L,
                orderedTrackIds = listOf("id-9")
            )
        )
        val buckets = linkedMapOf(
            "Indie" to listOf("id-1", "id-2", "id-3", "id-3"),
            "Ambient" to listOf("id-4", "id-5")
        )
        val ops = AiPlaylistPlanner.planGenreCollectionMerge(buckets, existing)

        assertEquals(2, ops.size)
        assertEquals("col-indie", ops[0].existingCollectionId)
        assertEquals(listOf("id-3"), ops[0].newTrackIdsToAdd)
        assertNull(ops[1].existingCollectionId)
        assertEquals("Ambient", ops[1].collectionName)
        assertEquals(listOf("id-4", "id-5"), ops[1].newTrackIdsToAdd)
    }

    @Test
    fun validateAndMergeMoodTracks_interleavesUniqueCandidatesWithinLimit() {
        val keyMap = mapOf("t1" to "a", "t2" to "b")
        assertEquals(
            listOf("b", "a"),
            AiPlaylistPlanner.validateMoodTrackIds(listOf("t2", "unknown", "t1", "t2"), keyMap)
        )

        val merged = AiPlaylistPlanner.mergeMoodTrackBatches(
            batchSelections = listOf(
                listOf("s1", "s2", "s3"),
                listOf("s4", "s2", "s5")
            ),
            maxTracks = 4
        )
        assertEquals(listOf("s1", "s4", "s2", "s3"), merged)
    }

    @Test
    fun extractErrorMessage_surfacesActionablePlainLanguageErrors() {
        assertTrue(
            AiPlaylistPlanner.extractErrorMessage(RuntimeException("HTTP 403 App Check failed"))
                .contains("403")
        )
        assertTrue(
            AiPlaylistPlanner.extractErrorMessage(RuntimeException("RESOURCE_EXHAUSTED 429 quota"))
                .contains("free-tier limit")
        )
        assertTrue(
            AiPlaylistPlanner.extractErrorMessage(RuntimeException("Unable to resolve host"))
                .contains("No internet")
        )
    }
}
