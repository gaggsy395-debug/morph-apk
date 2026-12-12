package com.example

import com.example.core.utilities.TimeFormatter
import com.example.domain.models.CarouselSettings
import com.example.domain.models.Song
import com.example.domain.models.ThemeConfig
import com.example.domain.models.ThemePresets
import com.example.playback.queue.MagicShuffleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MorphThemeAndFormatterTest {

    @Test
    fun `time formatter formats zero, minutes, and hours`() {
        assertEquals("0:00", TimeFormatter.formatDuration(0L))
        assertEquals("0:42", TimeFormatter.formatDuration(42_000L))
        assertEquals("3:05", TimeFormatter.formatDuration(185_000L))
        assertEquals("1:02:09", TimeFormatter.formatDuration(3_729_000L))
    }

    @Test
    fun `theme sanitization clamps out of range carousel values`() {
        val extreme = ThemeConfig(
            name = "   ",
            carousel = CarouselSettings(
                cardWidthFraction = 5.0f,
                rotationAngleDeg = 999f,
                visibleCardCount = 99
            )
        ).sanitized()

        assertEquals("Custom Theme", extreme.name)
        assertTrue(extreme.carousel.cardWidthFraction <= 0.58f)
        assertTrue(extreme.carousel.rotationAngleDeg <= 52f)
        assertEquals(7, extreme.carousel.visibleCardCount)
    }

    @Test
    fun `all six built-in theme presets have unique ids`() {
        val ids = ThemePresets.all.map { it.id }.toSet()
        assertEquals(6, ThemePresets.all.size)
        assertEquals(6, ids.size)
    }

    @Test
    fun `magic shuffle keeps anchor first, preserves all tracks, and separates artists`() {
        val songs = listOf(
            Song("1", "uri://1", "Song 1", "Artist A", "Album 1", 200_000L, genre = "Electronic"),
            Song("2", "uri://2", "Song 2", "Artist A", "Album 1", 205_000L, genre = "Electronic"),
            Song("3", "uri://3", "Song 3", "Artist A", "Album 1", 210_000L, genre = "Electronic"),
            Song("4", "uri://4", "Song 4", "Artist B", "Album 2", 195_000L, genre = "Ambient"),
            Song("5", "uri://5", "Song 5", "Artist B", "Album 2", 200_000L, genre = "Ambient"),
            Song("6", "uri://6", "Song 6", "Artist C", "Album 3", 215_000L, genre = "Electronic"),
            Song("7", "uri://7", "Song 7", "Artist D", "Album 4", 190_000L, genre = "Indie")
        )

        val curated = MagicShuffleEngine.curate(
            library = songs,
            anchorSongId = "1",
            random = Random(1234)
        )

        assertEquals("1", curated.first().id)
        assertEquals(songs.map { it.id }.toSet(), curated.map { it.id }.toSet())
        assertEquals(songs.size, curated.size)
        // With 4 distinct artists, consecutive tracks should not clump on the same artist
        for (i in 0 until curated.lastIndex) {
            assertNotEquals(curated[i].artist, curated[i + 1].artist)
        }
    }

    @Test
    fun `dynamic theme resolver adapts colors when dynamic artwork mode is enabled`() {
        val base = ThemePresets.MidnightGlass
        val song = Song(
            id = "s1",
            contentUri = "uri://s1",
            title = "Blinding Lights",
            artist = "The Weeknd",
            album = "After Hours",
            durationMs = 200_000L,
            dominantColor = 0xFF3A1A04L,
            accentColor = 0xFFFFB03BL,
            mutedColor = 0xFF7D4512L
        )

        val morphed = com.example.core.design.DynamicThemeResolver.resolveColors(base, song)
        assertNotEquals(base.colors.activeAccent, morphed.activeAccent)
        assertNotEquals(base.colors.glassSurface, morphed.glassSurface)

        val fixedTheme = ThemePresets.Crimson
        val unchanged = com.example.core.design.DynamicThemeResolver.resolveColors(fixedTheme, song)
        assertEquals(fixedTheme.colors, unchanged)

        val disabledAdaptive = base.copy(
            background = base.background.copy(adaptiveSongTheme = false)
        )
        assertEquals(
            disabledAdaptive.colors,
            com.example.core.design.DynamicThemeResolver.resolveColors(disabledAdaptive, song)
        )
    }

    @Test
    fun `refined defaults keep 3d carousel balanced and dynamic background deep`() {
        val defaults = ThemePresets.MidnightGlass
        assertTrue(defaults.carousel.rotationAngleDeg in 30f..38f)
        assertTrue(defaults.carousel.sideCardScale in 0.84f..0.90f)
        assertTrue(defaults.carousel.glassTransparency >= 0.74f)
        assertTrue(defaults.carousel.shadowIntensity <= 0.60f)

        val brightSong = Song(
            id = "bright",
            contentUri = "uri://bright",
            title = "Daylight",
            artist = "Neon Echo",
            album = "Prism",
            durationMs = 190_000L,
            dominantColor = 0xFFFFF4D6L,
            accentColor = 0xFFFFFFFFL,
            mutedColor = 0xFFE6C88AL
        )
        val resolved = com.example.core.design.DynamicThemeResolver.resolveColors(defaults, brightSong)
        val deepR = ((resolved.deepBackground ushr 16) and 0xFF) / 255f
        val deepG = ((resolved.deepBackground ushr 8) and 0xFF) / 255f
        val deepB = (resolved.deepBackground and 0xFF) / 255f
        val maxChannel = maxOf(deepR, deepG, deepB)
        assertTrue("Deep background must remain dark even for bright covers", maxChannel < 0.25f)
    }

    @Test
    fun `magic shuffle pickNext dynamically steps through all tracks without repeats until cycle resets`() {
        val songs = listOf(
            Song("1", "uri://1", "Track 1", "Artist A", "Album 1", 200_000L, genre = "Electronic"),
            Song("2", "uri://2", "Track 2", "Artist B", "Album 2", 205_000L, genre = "Ambient"),
            Song("3", "uri://3", "Track 3", "Artist C", "Album 3", 210_000L, genre = "Indie"),
            Song("4", "uri://4", "Track 4", "Artist D", "Album 4", 195_000L, genre = "Synth")
        )
        val rng = Random(42)
        val played = linkedSetOf(songs.first().id)
        val recentArtists = ArrayDeque<String>()
        val recentAlbums = ArrayDeque<String>()
        var current: Song = songs.first()
        MagicShuffleEngine.recordHistory(current, recentArtists, recentAlbums)

        val visitedOrder = mutableListOf(current.id)
        repeat(songs.size - 1) {
            val next = MagicShuffleEngine.pickNext(
                library = songs,
                currentSong = current,
                playedSongIds = played,
                recentArtists = recentArtists,
                recentAlbums = recentAlbums,
                random = rng
            )
            assertTrue("Expected non-null next song", next != null)
            assertNotEquals(current.id, next!!.id)
            assertTrue("Expected unplayed song before cycle ends", next.id !in played)
            played.add(next.id)
            MagicShuffleEngine.recordHistory(next, recentArtists, recentAlbums)
            visitedOrder.add(next.id)
            current = next
        }

        assertEquals(songs.map { it.id }.toSet(), visitedOrder.toSet())
        assertEquals(songs.size, visitedOrder.size)

        // Once all tracks are played, fallback still picks a different random track
        val afterCycle = MagicShuffleEngine.pickNext(
            library = songs,
            currentSong = current,
            playedSongIds = played,
            recentArtists = recentArtists,
            recentAlbums = recentAlbums,
            random = rng
        )
        assertTrue(afterCycle != null)
        assertNotEquals(current.id, afterCycle!!.id)
    }

    @Test
    fun `magic shuffle pickNext handles empty and single-song libraries safely`() {
        assertEquals(
            null,
            MagicShuffleEngine.pickNext(emptyList(), null, emptySet())
        )
        val solo = Song("solo", "uri://solo", "Solo", "Artist", "Album", 180_000L)
        assertEquals(
            solo,
            MagicShuffleEngine.pickNext(listOf(solo), solo, setOf(solo.id))
        )
    }
}
