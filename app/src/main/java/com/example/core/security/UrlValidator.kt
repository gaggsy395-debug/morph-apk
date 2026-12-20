package com.example.core.security

import java.net.URI

/**
 * Pure-Kotlin URL validation for remote artwork, public music providers, and user-configured servers.
 * Blocks dangerous schemes (javascript, file, content, data, ftp) and enforces HTTPS for public sources.
 */
object UrlValidator {

    private val blockedSchemes = setOf("javascript", "file", "content", "data", "ftp", "about", "blob")

    /**
     * Validates a URL returned from a public online provider (streams, artwork, share links).
     * Requires HTTPS and a valid non-empty host.
     */
    fun isValidPublicHttpsUrl(rawUrl: String?): Boolean {
        val uri = parseSafeUri(rawUrl) ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        val host = uri.host ?: return false
        return host.isNotBlank() && !host.contains(' ')
    }

    /**
     * Validates a user-configured personal music server URL (e.g., Navidrome / Subsonic on LAN or HTTPS).
     * Allows HTTPS anywhere, and HTTP only when explicitly configured by the user for their own server.
     */
    fun normalizePersonalServerUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.trimEnd('/') ?: return null
        if (trimmed.isEmpty()) return null
        val uri = parseSafeUri(trimmed) ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme in blockedSchemes) return null
        if (scheme != "https" && scheme != "http") return null
        val host = uri.host ?: return null
        if (host.isBlank() || host.contains(' ')) return null
        if (uri.userInfo != null) return null // disallow embedded credentials in URL
        return trimmed
    }

    /**
     * Validates remote artwork URLs. Allows HTTPS for public providers, or HTTP/HTTPS when from a
     * user-configured personal server. Never accepts file/content/javascript/data URIs from remote APIs.
     */
    fun isValidRemoteArtworkUrl(rawUrl: String?, allowHttp: Boolean = false): Boolean {
        val uri = parseSafeUri(rawUrl) ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme in blockedSchemes) return false
        if (scheme == "https") return !uri.host.isNullOrBlank()
        if (allowHttp && scheme == "http") return !uri.host.isNullOrBlank()
        return false
    }

    /**
     * True when a URL points to a remote HTTP(S) resource rather than a local filesystem path.
     */
    fun isHttpOrHttps(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val lower = value.trim().lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    /**
     * Prevents HTTPS -> HTTP protocol downgrades during redirects.
     */
    fun isSafeRedirect(originalUrl: String, targetUrl: String, allowHttp: Boolean = false): Boolean {
        val orig = parseSafeUri(originalUrl) ?: return false
        val dest = parseSafeUri(targetUrl) ?: return false
        val origScheme = orig.scheme?.lowercase() ?: return false
        val destScheme = dest.scheme?.lowercase() ?: return false
        if (destScheme in blockedSchemes) return false
        if (dest.host.isNullOrBlank()) return false
        if (origScheme == "https" && destScheme != "https") return false
        return destScheme == "https" || (allowHttp && destScheme == "http")
    }

    /**
     * Returns true when a URL is safe to open externally in a browser share sheet/view intent.
     */
    fun isSafeShareUrl(rawUrl: String?): Boolean = isValidPublicHttpsUrl(rawUrl)

    private fun parseSafeUri(rawUrl: String?): URI? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        if (trimmed.length > 4096) return null
        if (trimmed.any { it == '\n' || it == '\r' || it == '\t' || it.code < 0x20 }) return null
        return runCatching { URI(trimmed) }.getOrNull()
    }
}
