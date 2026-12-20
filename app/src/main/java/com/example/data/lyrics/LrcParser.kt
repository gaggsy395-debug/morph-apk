package com.example.data.lyrics

import com.example.domain.models.LyricLine

/**
 * Pure-Kotlin parser for synchronized LRC lyrics (`[mm:ss.xx]`, `[mm:ss.xxx]`, or `[mm:ss]`).
 * Supports multi-timestamp lines and multi-script Unicode lyrics (Malayalam, Tamil, Hindi, Arabic, CJK, Latin).
 */
object LrcParser {

    private val timestampRegex = Regex("\\[(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?]")
    private val metadataTagRegex = Regex("^\\[(ti|ar|al|au|by|offset|length|re|ve):.*]$", RegexOption.IGNORE_CASE)

    fun parse(rawLrc: String?): List<LyricLine> {
        if (rawLrc.isNullOrBlank()) return emptyList()
        val parsed = ArrayList<LyricLine>()

        for (rawLine in rawLrc.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || metadataTagRegex.matches(trimmed)) continue

            val matches = timestampRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) continue

            val text = timestampRegex.replace(trimmed, "").trim()
            if (text.isEmpty()) continue

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                if (seconds >= 60L) continue
                val fractionStr = match.groupValues.getOrNull(3).orEmpty()
                val millis = when (fractionStr.length) {
                    0 -> 0L
                    1 -> (fractionStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fractionStr.toLongOrNull() ?: 0L) * 10L
                    else -> fractionStr.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = (minutes * 60_000L) + (seconds * 1_000L) + millis
                parsed.add(LyricLine(timestampMs = totalMs, text = text))
            }
        }

        return parsed.sortedBy { it.timestampMs }
    }

    /**
     * Returns the index of the currently active lyric line for [positionMs], or -1 if before the first line.
     */
    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty() || positionMs < lines.first().timestampMs) return -1
        var low = 0
        var high = lines.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
