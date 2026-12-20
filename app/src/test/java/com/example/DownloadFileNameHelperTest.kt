package com.example

import com.example.data.downloads.DownloadFileNameHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFileNameHelperTest {

    @Test
    fun safeBaseName_isDeterministicAndPathTraversalSafe() {
        val evilId = "../../evil/track:name?query=1"
        val first = DownloadFileNameHelper.safeBaseName(evilId)
        val second = DownloadFileNameHelper.safeBaseName(evilId)

        assertEquals(first, second)
        assertEquals(32, first.length)
        assertFalse(first.contains("/"))
        assertFalse(first.contains("\\"))
        assertFalse(first.contains(".."))
        assertTrue(first.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun safeBaseName_differsForDistinctTrackIds() {
        assertNotEquals(
            DownloadFileNameHelper.safeBaseName("audius:123"),
            DownloadFileNameHelper.safeBaseName("audius:124")
        )
    }

    @Test
    fun extensionFromContentType_detectsMimeTypesWithCharsetParameters() {
        assertEquals("mp3", DownloadFileNameHelper.extensionFromContentType("audio/mpeg; charset=utf-8"))
        assertEquals("m4a", DownloadFileNameHelper.extensionFromContentType("audio/mp4"))
        assertEquals("flac", DownloadFileNameHelper.extensionFromContentType("AUDIO/FLAC"))
        assertEquals("ogg", DownloadFileNameHelper.extensionFromContentType("application/ogg"))
        assertEquals("opus", DownloadFileNameHelper.extensionFromContentType("audio/opus"))
        assertEquals("wav", DownloadFileNameHelper.extensionFromContentType("audio/x-wav"))
    }

    @Test
    fun extensionFromContentType_fallsBackToSafeUrlExtensionOrMp3() {
        assertEquals(
            "m4a",
            DownloadFileNameHelper.extensionFromContentType(
                contentType = "application/octet-stream",
                fallbackUrl = "https://example.com/tracks/song.m4a?token=abc#frag"
            )
        )
        assertEquals(
            "mp3",
            DownloadFileNameHelper.extensionFromContentType(
                contentType = null,
                fallbackUrl = "https://example.com/tracks/song.exe"
            )
        )
        assertEquals(
            "mp3",
            DownloadFileNameHelper.extensionFromContentType(contentType = null, fallbackUrl = null)
        )
    }

    @Test
    fun safeAudioAndArtworkFileNames_includeExpectedSuffixes() {
        val id = "subsonic:srv:abc"
        val audio = DownloadFileNameHelper.safeAudioFileName(id, "audio/mp4")
        val art = DownloadFileNameHelper.safeArtworkFileName(id)

        assertTrue(audio.endsWith(".m4a"))
        assertTrue(art.endsWith("_art.jpg"))
        assertFalse(audio.contains(":"))
        assertFalse(art.contains(":"))
    }
}
