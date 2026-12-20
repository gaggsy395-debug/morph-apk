package com.example

import com.example.data.providers.AudiusParser
import com.example.domain.models.TrackAvailability
import com.example.domain.models.TrackSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiusParserTest {

    @Test
    fun parsesValidTrackAndFiltersDeletedOnes() {
        val json = """
            {
              "data": [
                {
                  "id": "abc123",
                  "title": "Neon Horizon",
                  "duration": 215,
                  "genre": "Electronic",
                  "mood": "Midnight",
                  "release_date": "2025-04-01",
                  "permalink": "/synthartist/neon-horizon",
                  "is_streamable": true,
                  "is_delete": false,
                  "user": { "id": "u42", "name": "Synth Artist" },
                  "artwork": {
                    "150x150": "https://cdn.audius.co/150.jpg",
                    "480x480": "https://cdn.audius.co/480.jpg"
                  }
                },
                {
                  "id": "del999",
                  "title": "Removed Song",
                  "is_delete": true,
                  "user": { "name": "Ghost" }
                },
                {
                  "id": "nostream",
                  "title": "Locked Track",
                  "duration": 90,
                  "is_streamable": false,
                  "is_delete": false,
                  "user": { "name": "Creator" },
                  "artwork": {
                    "480x480": "http://insecure.example.com/art.jpg"
                  }
                }
              ]
            }
        """.trimIndent()

        val tracks = AudiusParser.parseTracks(json)
        assertEquals(2, tracks.size)

        val first = tracks[0]
        assertEquals("audius:abc123", first.id)
        assertEquals("Neon Horizon", first.title)
        assertEquals("Synth Artist", first.artist)
        assertEquals("u42", first.artistId)
        assertEquals(215_000L, first.durationMs)
        assertEquals("https://cdn.audius.co/480.jpg", first.artworkPath)
        assertEquals("https://audius.co/synthartist/neon-horizon", first.shareUrl)
        assertEquals(TrackSourceType.ONLINE_AUDIUS, first.sourceType)
        assertEquals(TrackAvailability.AVAILABLE, first.availabilityStatus)
        assertTrue(first.isStreamable)

        val second = tracks[1]
        assertEquals("audius:nostream", second.id)
        assertEquals(TrackAvailability.TEMPORARILY_UNAVAILABLE, second.availabilityStatus)
        assertNull(second.artworkPath)
    }

    @Test
    fun parsesMalformedJsonGracefully() {
        assertTrue(AudiusParser.parseTracks("not json").isEmpty())
        assertTrue(AudiusParser.parseArtistSummaries("{}").isEmpty())
        assertNull(AudiusParser.parseAlbumDetail("{}", null))
    }

    @Test
    fun parsesArtistAndAlbumDetails() {
        val artistJson = """
            {
              "data": {
                "id": "u1",
                "name": "Kochi Echo",
                "bio": "Ambient composer",
                "follower_count": 420,
                "track_count": 12,
                "profile_picture": { "480x480": "https://cdn.audius.co/artist.jpg" }
              }
            }
        """.trimIndent()
        val detail = AudiusParser.parseArtistDetail(artistJson, null, null)
        assertNotNull(detail)
        assertEquals("Kochi Echo", detail?.name)
        assertEquals("https://cdn.audius.co/artist.jpg", detail?.artworkUrl)
        assertEquals(420, detail?.followerCount)
    }
}
