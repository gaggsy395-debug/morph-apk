package com.example

import com.example.core.security.UrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    @Test
    fun publicHttpsValidatorRejectsDangerousAndHttpSchemes() {
        assertTrue(UrlValidator.isValidPublicHttpsUrl("https://audius.co/artist/track"))
        assertFalse(UrlValidator.isValidPublicHttpsUrl("http://audius.co/artist/track"))
        assertFalse(UrlValidator.isValidPublicHttpsUrl("javascript:alert(1)"))
        assertFalse(UrlValidator.isValidPublicHttpsUrl("file:///etc/passwd"))
        assertFalse(UrlValidator.isValidPublicHttpsUrl("content://media/external/audio/1"))
        assertFalse(UrlValidator.isValidPublicHttpsUrl("data:text/html,<script>"))
        assertFalse(UrlValidator.isValidPublicHttpsUrl("https://example.com/\nheader"))
        assertFalse(UrlValidator.isValidPublicHttpsUrl(null))
        assertFalse(UrlValidator.isValidPublicHttpsUrl(""))
    }

    @Test
    fun personalServerUrlAllowsHttpAndHttpsButRejectsEmbeddedCreds() {
        assertEquals(
            "https://music.example.org",
            UrlValidator.normalizePersonalServerUrl("https://music.example.org/ ")
        )
        assertEquals(
            "http://192.168.1.20:4533",
            UrlValidator.normalizePersonalServerUrl("http://192.168.1.20:4533/")
        )
        assertNull(UrlValidator.normalizePersonalServerUrl("https://user:pass@music.example.org"))
        assertNull(UrlValidator.normalizePersonalServerUrl("file:///storage/music"))
        assertNull(UrlValidator.normalizePersonalServerUrl("ftp://music.example.org"))
    }

    @Test
    fun redirectValidatorBlocksHttpsDowngradeAndBlockedSchemes() {
        assertTrue(
            UrlValidator.isSafeRedirect(
                "https://discovery.audius.co/v1/tracks/1/stream",
                "https://cdn.audius.co/content/abc"
            )
        )
        assertFalse(
            UrlValidator.isSafeRedirect(
                "https://discovery.audius.co/v1/tracks/1/stream",
                "http://cdn.audius.co/content/abc",
                allowHttp = true
            )
        )
        assertFalse(
            UrlValidator.isSafeRedirect(
                "http://192.168.1.10:4533/rest/stream",
                "file:///data/data/secret",
                allowHttp = true
            )
        )
    }

    @Test
    fun artworkAndShareValidatorsEnforceSafeSchemes() {
        assertTrue(UrlValidator.isValidRemoteArtworkUrl("https://cdn.example.com/art.jpg", allowHttp = false))
        assertFalse(UrlValidator.isValidRemoteArtworkUrl("http://192.168.1.10/art.jpg", allowHttp = false))
        assertTrue(UrlValidator.isValidRemoteArtworkUrl("http://192.168.1.10/art.jpg", allowHttp = true))
        assertFalse(UrlValidator.isValidRemoteArtworkUrl("javascript:void(0)", allowHttp = true))
        assertTrue(UrlValidator.isSafeShareUrl("https://audius.co/demo/song"))
        assertFalse(UrlValidator.isSafeShareUrl("http://audius.co/demo/song"))
    }
}
