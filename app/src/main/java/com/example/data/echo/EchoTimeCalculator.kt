package com.example.data.echo

import com.example.domain.models.EchoPeriod
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.min

/**
 * Pure deterministic timing & calendar boundary helpers for MORPH Echo.
 *
 * Calendar policy:
 * - Active listening segments are split at local midnight using the recorded IANA [ZoneId].
 * - Elapsed duration comes exclusively from monotonic playback time (never wall-clock diffs),
 *   protecting totals against device clock changes and DST transitions.
 * - Multi-artist attribution policy: artist names are normalized by trimming and collapsing
 *   whitespace + case-folding, without blindly splitting punctuation (preserving names like
 *   "AC/DC" or "Simon & Garfunkel"). Listening duration is credited once per track's normalized
 *   artist string so aggregate totals are never inflated.
 */
object EchoTimeCalculator {

    const val DEFAULT_QUALIFY_MS = 30_000L

    data class SplitSlice(
        val startedAt: Long,
        val endedAt: Long,
        val activeListeningMs: Long,
        val timeZoneId: String
    )

    fun qualifiedThresholdMs(trackDurationMs: Long): Long {
        if (trackDurationMs <= 0L) return DEFAULT_QUALIFY_MS
        val half = trackDurationMs / 2L
        return min(DEFAULT_QUALIFY_MS, half).coerceAtLeast(1_000L)
    }

    fun isQualifiedPlay(activeListeningMs: Long, trackDurationMs: Long): Boolean {
        return activeListeningMs >= qualifiedThresholdMs(trackDurationMs)
    }

    /**
     * Splits a single contiguous active playback slice across local midnight boundaries
     * while preserving the exact monotonic [activeListeningMs] sum across resulting slices.
     */
    fun splitSegmentByMidnight(
        startedAtMs: Long,
        activeListeningMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<SplitSlice> {
        if (activeListeningMs <= 0L) return emptyList()

        val safeEndMs = startedAtMs + activeListeningMs
        val slices = mutableListOf<SplitSlice>()
        var cursorWallMs = startedAtMs
        var remainingActiveMs = activeListeningMs

        // Guard against pathological clock drift while ensuring clean daily splitting
        var safetyIterations = 0
        while (remainingActiveMs > 0L && safetyIterations < 366) {
            safetyIterations++
            val zonedStart = Instant.ofEpochMilli(cursorWallMs).atZone(zoneId)
            val nextMidnightMs = zonedStart.toLocalDate()
                .plusDays(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()

            val sliceDuration = when {
                nextMidnightMs <= cursorWallMs -> remainingActiveMs
                cursorWallMs + remainingActiveMs <= nextMidnightMs -> remainingActiveMs
                else -> (nextMidnightMs - cursorWallMs).coerceAtLeast(1L)
            }

            val sliceEnd = (cursorWallMs + sliceDuration).coerceAtMost(safeEndMs)
            slices.add(
                SplitSlice(
                    startedAt = cursorWallMs,
                    endedAt = sliceEnd,
                    activeListeningMs = sliceDuration,
                    timeZoneId = zoneId.id
                )
            )
            cursorWallMs += sliceDuration
            remainingActiveMs -= sliceDuration
        }

        if (remainingActiveMs > 0L && slices.isNotEmpty()) {
            val last = slices.removeAt(slices.lastIndex)
            slices.add(
                last.copy(
                    endedAt = last.endedAt + remainingActiveMs,
                    activeListeningMs = last.activeListeningMs + remainingActiveMs
                )
            )
        }
        return slices
    }

    /**
     * Returns `[startMs, endMs)` period boundaries in the user's local timezone.
     */
    fun periodBounds(
        period: EchoPeriod,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val endMs = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val startMs = when (period) {
            EchoPeriod.TODAY -> today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            EchoPeriod.LAST_7_DAYS -> today.minusDays(6).atStartOfDay(zoneId).toInstant().toEpochMilli()
            EchoPeriod.LAST_30_DAYS -> today.minusDays(29).atStartOfDay(zoneId).toInstant().toEpochMilli()
            EchoPeriod.THIS_YEAR -> LocalDate.of(today.year, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            EchoPeriod.ALL_TIME -> 0L
        }
        return startMs to endMs
    }

    fun normalizeArtistKey(rawArtist: String): String {
        val collapsed = rawArtist.trim().replace(Regex("\\s+"), " ").lowercase()
        return if (collapsed.isBlank() || collapsed == "unknown artist") "unknown" else collapsed
    }

    fun displayArtistName(rawArtist: String): String {
        val collapsed = rawArtist.trim().replace(Regex("\\s+"), " ")
        return if (collapsed.isBlank()) "Unknown Artist" else collapsed
    }

    fun formatDurationHuman(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m"
            hours > 0L -> "${hours}h"
            mins > 0L -> "${mins}m"
            else -> "${secs}s"
        }
    }

    fun formatHourRange(hour24: Int): String {
        val start = formatSingleHour(hour24)
        val end = formatSingleHour((hour24 + 2) % 24)
        return "$start – $end"
    }

    private fun formatSingleHour(hour24: Int): String {
        val h = ((hour24 % 24) + 24) % 24
        val period = if (h < 12) "AM" else "PM"
        val display = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return "$display $period"
    }

    fun computeStreaks(
        activeDates: Set<LocalDate>,
        today: LocalDate
    ): Pair<Int, Int> {
        if (activeDates.isEmpty()) return 0 to 0
        val sorted = activeDates.sorted()

        var longest = 1
        var currentRun = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1].plusDays(1)) {
                currentRun++
                if (currentRun > longest) longest = currentRun
            } else if (sorted[i] != sorted[i - 1]) {
                currentRun = 1
            }
        }

        // Current streak counts backwards from today, or yesterday if user hasn't listened yet today
        val anchor = when {
            today in activeDates -> today
            today.minusDays(1) in activeDates -> today.minusDays(1)
            else -> return 0 to longest
        }
        var current = 0
        var day = anchor
        while (day in activeDates) {
            current++
            day = day.minusDays(1)
        }
        return current to longest
    }
}
