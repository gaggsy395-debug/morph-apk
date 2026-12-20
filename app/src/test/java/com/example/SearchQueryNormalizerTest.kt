package com.example

import com.example.core.utilities.SearchQueryNormalizer
import com.example.domain.models.Song
import com.example.domain.models.TrackSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryNormalizerTest {

    @Test
    fun preservesIndicArabicCjkScriptsAndNormalizesLatinDiacritics() {
        assertEquals("മഴത്തുള്ളി", SearchQueryNormalizer.normalizeForMatching("  മഴത്തുള്ളി  "))
        assertEquals("இளையராஜா", SearchQueryNormalizer.normalizeForMatching("இளையராஜா"))
        assertEquals("तुम ही हो", SearchQueryNormalizer.normalizeForMatching("तुम   ही हो"))
        assertEquals("فيروز", SearchQueryNormalizer.normalizeForMatching("فيروز"))
        assertEquals("아이유", SearchQueryNormalizer.normalizeForMatching("아이유"))
        assertEquals("cafe deja vu", SearchQueryNormalizer.normalizeForMatching("Café Déjà Vu!"))
    }

    @Test
    fun matchesSongAcrossFieldsAndScripts() {
        val song = Song(
            id = "1",
            contentUri = "content://1",
            title = "മഴവില്ല്",
            artist = "K. S. Chithra",
            album = "Malayalam Classics",
            durationMs = 240_000L,
            language = "Malayalam"
        )
        assertTrue(SearchQueryNormalizer.matchesSong(song, "മഴവില്ല്"))
        assertTrue(SearchQueryNormalizer.matchesSong(song, "chithra malayalam"))
        assertFalse(SearchQueryNormalizer.matchesSong(song, "synthwave"))
    }

    @Test
    fun deduplicatesPreferringLocalCopy() {
        val local = Song(
            id = "local_1",
            contentUri = "content://local_1",
            title = "Starlight",
            artist = "Café Horizon",
            album = "Local Album",
            durationMs = 180_000L,
            sourceType = TrackSourceType.LOCAL
        )
        val duplicateOnline = Song(
            id = "audius:99",
            contentUri = "audius://track/99",
            title = "Starlight",
            artist = "Cafe Horizon",
            album = "Audius single",
            durationMs = 182_000L,
            providerId = "audius",
            sourceType = TrackSourceType.ONLINE_AUDIUS
        )
        val uniqueOnline = Song(
            id = "audius:100",
            contentUri = "audius://track/100",
            title = "Dawn Drift",
            artist = "Another Artist",
            album = "Audius single",
            durationMs = 210_000L,
            providerId = "audius",
            sourceType = TrackSourceType.ONLINE_AUDIUS
        )

        val merged = SearchQueryNormalizer.deduplicatePreferLocal(listOf(duplicateOnline, local, uniqueOnline))
        assertEquals(2, merged.size)
        assertEquals("local_1", merged[0].id)
        assertEquals("audius:100", merged[1].id)
    }
}
