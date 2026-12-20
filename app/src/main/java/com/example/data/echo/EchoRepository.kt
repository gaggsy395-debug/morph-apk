package com.example.data.echo

import com.example.data.local.EchoDao
import com.example.data.local.ListeningSegmentEntity
import com.example.data.local.ListeningSessionEntity
import com.example.data.local.SongDao
import com.example.data.local.StreamingDao
import com.example.domain.models.EchoActivityBucket
import com.example.domain.models.EchoAlbumStat
import com.example.domain.models.EchoArtistStat
import com.example.domain.models.EchoHistoryDayGroup
import com.example.domain.models.EchoHistoryItem
import com.example.domain.models.EchoInsight
import com.example.domain.models.EchoPeriod
import com.example.domain.models.EchoSongStat
import com.example.domain.models.EchoSummary
import com.example.domain.models.SmartCollection
import com.example.domain.models.SmartCollectionType
import com.example.domain.models.Song
import com.example.domain.models.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class EchoRepository(
    private val echoDao: EchoDao,
    private val songDao: SongDao,
    private val streamingDao: StreamingDao? = null
) {
    val hasHistoryChanges: Flow<Pair<Int, Long>> = combine(
        echoDao.observeSessionCount(),
        echoDao.observeLastActivityTimestamp()
    ) { count, lastTs -> count to (lastTs ?: 0L) }

    suspend fun loadSummary(period: EchoPeriod): EchoSummary = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val nowMs = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val (startMs, endMs) = EchoTimeCalculator.periodBounds(period, nowMs, zone)

        val localSongs = songDao.getAllSongsSnapshot().map { it.toDomain() }
        val remoteSongs = streamingDao?.getAllRemoteTracks()?.map { it.toDomain() }.orEmpty()
        val songsById = LinkedHashMap<String, Song>(localSongs.size + remoteSongs.size)
        localSongs.forEach { songsById[it.id] = it }
        remoteSongs.forEach { songsById.putIfAbsent(it.id, it) }
        val rawSegments = if (period == EchoPeriod.ALL_TIME) {
            echoDao.getAllSegmentsSnapshot()
        } else {
            echoDao.getSegmentsSince(startMs)
        }
        val rawSessions = if (period == EchoPeriod.ALL_TIME) {
            echoDao.getAllSessionsSnapshot()
        } else {
            echoDao.getSessionsSince(startMs)
        }

        // Clip segments strictly to [startMs, endMs)
        val clippedSegments = rawSegments.mapNotNull { seg ->
            val segZone = parseZoneOrDefault(seg.timeZoneId, zone)
            val overlapStart = maxOf(seg.startedAt, startMs)
            val overlapEnd = minOf(seg.endedAt, endMs)
            if (overlapEnd <= overlapStart || seg.activeListeningMs <= 0L) {
                null
            } else {
                val span = (seg.endedAt - seg.startedAt).coerceAtLeast(1L)
                val fraction = (overlapEnd - overlapStart).toDouble() / span.toDouble()
                val ms = if (overlapStart == seg.startedAt && overlapEnd == seg.endedAt) {
                    seg.activeListeningMs
                } else {
                    (seg.activeListeningMs * fraction).toLong().coerceAtLeast(0L)
                }
                if (ms <= 0L) null else ClippedSegment(seg.sessionId, seg.trackId, overlapStart, ms, segZone)
            }
        }

        val sessionsById = rawSessions.associateBy { it.sessionId }
        val qualifiedInPeriod = rawSessions.filter {
            it.qualifiedPlay && (it.qualifiedAt ?: it.endedAt) in startMs until endMs
        }

        val totalListeningMs = clippedSegments.sumOf { it.activeMs }
        if (totalListeningMs <= 0L && qualifiedInPeriod.isEmpty()) {
            return@withContext EchoSummary(period = period, hasSufficientData = false)
        }

        val listeningByTrack = mutableMapOf<String, Long>()
        val playsByTrack = mutableMapOf<String, Int>()
        val trackMeta = mutableMapOf<String, TrackMeta>()
        val dailyMs = mutableMapOf<LocalDate, Long>()
        val hourlyMs = LongArray(24)
        val dayOfWeekMs = mutableMapOf<Int, Long>()
        val collectionMs = mutableMapOf<String, Long>()

        var localListeningMs = 0L
        var onlineListeningMs = 0L
        for (seg in clippedSegments) {
            listeningByTrack[seg.trackId] = (listeningByTrack[seg.trackId] ?: 0L) + seg.activeMs
            val session = sessionsById[seg.sessionId]
            val srcType = TrackSourceType.fromId(session?.sourceType ?: songsById[seg.trackId]?.sourceType?.id)
            if (srcType.isRemote) {
                onlineListeningMs += seg.activeMs
            } else {
                localListeningMs += seg.activeMs
            }
            if (session != null) {
                trackMeta.putIfAbsent(
                    seg.trackId,
                    TrackMeta(session.trackTitleSnapshot, session.artistSnapshot, session.albumSnapshot, srcType)
                )
                val colName = session.collectionNameSnapshot?.takeIf { it.isNotBlank() }
                if (colName != null) {
                    collectionMs[colName] = (collectionMs[colName] ?: 0L) + seg.activeMs
                }
            }
            val zdt = Instant.ofEpochMilli(seg.startedAt).atZone(seg.zone)
            val date = zdt.toLocalDate()
            dailyMs[date] = (dailyMs[date] ?: 0L) + seg.activeMs
            hourlyMs[zdt.hour] += seg.activeMs
            val dow = zdt.dayOfWeek.value
            dayOfWeekMs[dow] = (dayOfWeekMs[dow] ?: 0L) + seg.activeMs
        }

        for (s in qualifiedInPeriod) {
            playsByTrack[s.trackId] = (playsByTrack[s.trackId] ?: 0) + 1
            trackMeta.putIfAbsent(
                s.trackId,
                TrackMeta(
                    s.trackTitleSnapshot,
                    s.artistSnapshot,
                    s.albumSnapshot,
                    TrackSourceType.fromId(s.sourceType)
                )
            )
        }

        val allTrackIds = (listeningByTrack.keys + playsByTrack.keys)
        val songStatsUnsorted = allTrackIds.mapNotNull { trackId ->
            val currentSong = songsById[trackId]
            val snap = trackMeta[trackId]
            val title = currentSong?.title ?: snap?.title ?: return@mapNotNull null
            val artist = currentSong?.artist ?: snap?.artist ?: "Unknown Artist"
            val album = currentSong?.album ?: snap?.album ?: ""
            val srcType = currentSong?.sourceType ?: snap?.sourceType ?: TrackSourceType.LOCAL
            EchoSongStat(
                trackId = trackId,
                title = title,
                artist = artist,
                album = album,
                artworkPath = currentSong?.artworkPath,
                listeningMs = listeningByTrack[trackId] ?: 0L,
                qualifiedPlays = playsByTrack[trackId] ?: 0,
                isAvailable = currentSong != null,
                rank = 0,
                sourceType = srcType
            )
        }

        val topSongsByTime = songStatsUnsorted
            .filter { it.listeningMs > 0L }
            .sortedWith(compareByDescending<EchoSongStat> { it.listeningMs }.thenByDescending { it.qualifiedPlays })
            .take(25)
            .mapIndexed { idx, stat -> stat.copy(rank = idx + 1) }

        val topSongsByPlays = songStatsUnsorted
            .filter { it.qualifiedPlays > 0 }
            .sortedWith(compareByDescending<EchoSongStat> { it.qualifiedPlays }.thenByDescending { it.listeningMs })
            .take(25)
            .mapIndexed { idx, stat -> stat.copy(rank = idx + 1) }

        // Artist aggregation using safe normalization (single credit per track artist string)
        val artistAgg = mutableMapOf<String, MutableArtistAgg>()
        for (stat in songStatsUnsorted) {
            val key = EchoTimeCalculator.normalizeArtistKey(stat.artist)
            if (key == "unknown") continue
            val display = EchoTimeCalculator.displayArtistName(stat.artist)
            val entry = artistAgg.getOrPut(key) { MutableArtistAgg(key, display) }
            entry.listeningMs += stat.listeningMs
            entry.qualifiedPlays += stat.qualifiedPlays
            entry.trackIds.add(stat.trackId)
            if (entry.artworkPath == null && stat.artworkPath != null) {
                entry.artworkPath = stat.artworkPath
            }
        }
        val topArtists = artistAgg.values
            .sortedByDescending { it.listeningMs }
            .take(12)
            .map {
                EchoArtistStat(
                    normalizedKey = it.key,
                    artistName = it.displayName,
                    listeningMs = it.listeningMs,
                    distinctTracks = it.trackIds.size,
                    qualifiedPlays = it.qualifiedPlays,
                    artworkPath = it.artworkPath
                )
            }

        // Album aggregation (only real albums with metadata)
        val albumAgg = mutableMapOf<String, MutableAlbumAgg>()
        for (stat in songStatsUnsorted) {
            val trimmedAlbum = stat.album.trim()
            if (trimmedAlbum.isBlank() || trimmedAlbum.equals("Unknown Album", ignoreCase = true)) continue
            val normKey = "${trimmedAlbum.lowercase()}::${EchoTimeCalculator.normalizeArtistKey(stat.artist)}"
            val entry = albumAgg.getOrPut(normKey) {
                MutableAlbumAgg(trimmedAlbum, EchoTimeCalculator.displayArtistName(stat.artist))
            }
            entry.listeningMs += stat.listeningMs
            entry.qualifiedPlays += stat.qualifiedPlays
            entry.trackIds.add(stat.trackId)
            if (entry.artworkPath == null && stat.artworkPath != null) {
                entry.artworkPath = stat.artworkPath
            }
        }
        val topAlbums = albumAgg.values
            .sortedByDescending { it.listeningMs }
            .take(10)
            .map {
                EchoAlbumStat(
                    albumName = it.albumName,
                    artistName = it.artistName,
                    listeningMs = it.listeningMs,
                    distinctTracks = it.trackIds.size,
                    qualifiedPlays = it.qualifiedPlays,
                    artworkPath = it.artworkPath
                )
            }

        val activityBuckets = buildActivityBuckets(period, today, zone, clippedSegments)

        val activeDayCount = dailyMs.size.coerceAtLeast(1)
        val avgDailyMs = totalListeningMs / activeDayCount
        val mostActiveDate = dailyMs.maxByOrNull { it.value }?.key
        val dateFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
        val mostActiveDayLabel = mostActiveDate?.format(dateFmt)

        val peakHour = hourlyMs.indices.maxByOrNull { hourlyMs[it] }?.takeIf { hourlyMs[it] > 0L }
        val mostActiveHourRange = peakHour?.let { EchoTimeCalculator.formatHourRange(it) }
        val mostListenedCollection = collectionMs.maxByOrNull { it.value }?.key

        // Streaks across all listening history (meaningful across periods)
        val allTimeDates = echoDao.getAllSegmentsSnapshot()
            .filter { it.activeListeningMs >= 10_000L }
            .map { seg ->
                Instant.ofEpochMilli(seg.startedAt).atZone(parseZoneOrDefault(seg.timeZoneId, zone)).toLocalDate()
            }
            .toSet()
        val (currentStreak, longestStreak) = EchoTimeCalculator.computeStreaks(allTimeDates, today)

        val insights = buildInsights(
            totalListeningMs = totalListeningMs,
            peakHour = peakHour,
            dayOfWeekMs = dayOfWeekMs,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            topSong = topSongsByPlays.firstOrNull(),
            mostListenedCollection = mostListenedCollection
        )

        val historyGroups = buildHistoryGroups(
            sessions = rawSessions.filter { it.activeListeningMs > 0L && it.startedAt in startMs until endMs }.take(80),
            songsById = songsById,
            today = today,
            zone = zone
        )

        EchoSummary(
            period = period,
            totalListeningMs = totalListeningMs,
            localListeningMs = localListeningMs,
            onlineListeningMs = onlineListeningMs,
            uniqueTracks = allTrackIds.size,
            qualifiedPlays = qualifiedInPeriod.size,
            uniqueArtists = artistAgg.size,
            averageDailyMs = avgDailyMs,
            mostActiveDayLabel = mostActiveDayLabel,
            mostActiveHourRange = mostActiveHourRange,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            mostListenedCollectionName = mostListenedCollection,
            activityBuckets = activityBuckets,
            topSongsByTime = topSongsByTime,
            topSongsByPlays = topSongsByPlays,
            topArtists = topArtists,
            topAlbums = topAlbums,
            insights = insights,
            historyGroups = historyGroups,
            hasSufficientData = totalListeningMs >= 1000L
        )
    }

    suspend fun loadHistoryPage(limit: Int, offset: Int): List<EchoHistoryDayGroup> = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val songsById = songDao.getAllSongsSnapshot().associate { it.id to it.toDomain() }
        val page = echoDao.getHistoryPage(limit, offset)
        buildHistoryGroups(page, songsById, today, zone)
    }

    suspend fun computeSmartCollections(): List<SmartCollection> = withContext(Dispatchers.IO) {
        val songsById = songDao.getAllSongsSnapshot().associate { it.id to it.toDomain() }
        if (songsById.isEmpty()) return@withContext emptyList()

        val now = System.currentTimeMillis()
        val thirtyDaysAgo = now - 30L * 24L * 60L * 60L * 1000L
        val fourteenDaysAgo = now - 14L * 24L * 60L * 60L * 1000L
        val allSessions = echoDao.getAllSessionsSnapshot()
        if (allSessions.isEmpty()) return@withContext emptyList()

        val onRepeatIds = allSessions
            .filter { it.qualifiedPlay && (it.qualifiedAt ?: it.endedAt) >= thirtyDaysAgo }
            .groupingBy { it.trackId }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .mapNotNull { songsById[it.key] }
            .take(25)

        val mostLovedIds = allSessions
            .groupBy { it.trackId }
            .mapValues { (_, list) -> list.sumOf { it.activeListeningMs } }
            .entries
            .sortedByDescending { it.value }
            .mapNotNull { songsById[it.key] }
            .take(25)

        val recentlyPlayed = allSessions
            .sortedByDescending { it.endedAt }
            .map { it.trackId }
            .distinct()
            .mapNotNull { songsById[it] }
            .take(25)

        val lastPlayedByTrack = allSessions
            .groupBy { it.trackId }
            .mapValues { (_, list) -> list.maxOf { it.endedAt } }
        val rediscover = lastPlayedByTrack.entries
            .filter { it.value < fourteenDaysAgo }
            .sortedBy { it.value }
            .mapNotNull { songsById[it.key] }
            .take(20)

        buildList {
            if (onRepeatIds.isNotEmpty()) {
                add(buildSmart(SmartCollectionType.ON_REPEAT, onRepeatIds))
            }
            if (mostLovedIds.isNotEmpty()) {
                add(buildSmart(SmartCollectionType.MOST_LOVED, mostLovedIds))
            }
            if (recentlyPlayed.isNotEmpty()) {
                add(buildSmart(SmartCollectionType.RECENTLY_PLAYED, recentlyPlayed))
            }
            if (rediscover.isNotEmpty()) {
                add(buildSmart(SmartCollectionType.REDISCOVER, rediscover))
            }
        }
    }

    suspend fun clearListeningHistory() = withContext(Dispatchers.IO) {
        echoDao.clearListeningHistory()
    }

    suspend fun exportListeningDataJson(): String = withContext(Dispatchers.IO) {
        val sessions = echoDao.getAllSessionsSnapshot()
        val segments = echoDao.getAllSegmentsSnapshot()
        val root = JSONObject().apply {
            put("app", "MORPH Echo")
            put("exportedAt", System.currentTimeMillis())
            put("sessionCount", sessions.size)
            val sessionsArr = JSONArray()
            for (s in sessions) {
                sessionsArr.put(
                    JSONObject().apply {
                        put("sessionId", s.sessionId)
                        put("trackId", s.trackId)
                        put("title", s.trackTitleSnapshot)
                        put("artist", s.artistSnapshot)
                        put("album", s.albumSnapshot)
                        put("collection", s.collectionNameSnapshot ?: JSONObject.NULL)
                        put("startedAt", s.startedAt)
                        put("endedAt", s.endedAt)
                        put("activeListeningMs", s.activeListeningMs)
                        put("consumedMediaMs", s.consumedMediaMs)
                        put("qualifiedPlay", s.qualifiedPlay)
                        put("qualifiedAt", s.qualifiedAt ?: JSONObject.NULL)
                        put("terminationReason", s.terminationReason)
                    }
                )
            }
            put("sessions", sessionsArr)
            put("segmentCount", segments.size)
        }
        root.toString(2)
    }

    private fun buildSmart(type: SmartCollectionType, songs: List<Song>): SmartCollection {
        return SmartCollection(
            type = type,
            songs = songs,
            totalDurationMs = songs.sumOf { it.durationMs.coerceAtLeast(0L) },
            previewArtworkPaths = songs.mapNotNull { it.artworkPath }.distinct().take(4)
        )
    }

    private fun buildActivityBuckets(
        period: EchoPeriod,
        today: LocalDate,
        zone: ZoneId,
        segments: List<ClippedSegment>
    ): List<EchoActivityBucket> {
        return when (period) {
            EchoPeriod.TODAY -> {
                val buckets = LongArray(24)
                for (seg in segments) {
                    val h = Instant.ofEpochMilli(seg.startedAt).atZone(zone).hour
                    buckets[h] += seg.activeMs
                }
                (0..23).map { hour ->
                    val start = today.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
                    val end = start + 3_600_000L
                    val shortLabel = when {
                        hour == 0 -> "12a"
                        hour == 6 -> "6a"
                        hour == 12 -> "12p"
                        hour == 18 -> "6p"
                        else -> ""
                    }
                    EchoActivityBucket(
                        label = shortLabel,
                        fullLabel = EchoTimeCalculator.formatHourRange(hour).substringBefore(" –"),
                        startMs = start,
                        endMs = end,
                        listeningMs = buckets[hour]
                    )
                }
            }

            EchoPeriod.LAST_7_DAYS -> {
                val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
                val map = mutableMapOf<LocalDate, Long>()
                for (seg in segments) {
                    val d = Instant.ofEpochMilli(seg.startedAt).atZone(seg.zone).toLocalDate()
                    map[d] = (map[d] ?: 0L) + seg.activeMs
                }
                val fullFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
                days.map { day ->
                    val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
                    val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    EchoActivityBucket(
                        label = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                        fullLabel = day.format(fullFmt),
                        startMs = start,
                        endMs = end,
                        listeningMs = map[day] ?: 0L
                    )
                }
            }

            EchoPeriod.LAST_30_DAYS -> {
                val days = (29 downTo 0).map { today.minusDays(it.toLong()) }
                val map = mutableMapOf<LocalDate, Long>()
                for (seg in segments) {
                    val d = Instant.ofEpochMilli(seg.startedAt).atZone(seg.zone).toLocalDate()
                    map[d] = (map[d] ?: 0L) + seg.activeMs
                }
                val fullFmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
                days.mapIndexed { idx, day ->
                    val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
                    val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    val shortLabel = if (idx == 0 || idx == 14 || idx == 29) day.format(fullFmt) else ""
                    EchoActivityBucket(
                        label = shortLabel,
                        fullLabel = day.format(fullFmt),
                        startMs = start,
                        endMs = end,
                        listeningMs = map[day] ?: 0L
                    )
                }
            }

            EchoPeriod.THIS_YEAR -> {
                val months = (1..today.monthValue).toList()
                val map = mutableMapOf<Int, Long>()
                for (seg in segments) {
                    val d = Instant.ofEpochMilli(seg.startedAt).atZone(seg.zone).toLocalDate()
                    if (d.year == today.year) {
                        map[d.monthValue] = (map[d.monthValue] ?: 0L) + seg.activeMs
                    }
                }
                months.map { m ->
                    val startDate = LocalDate.of(today.year, m, 1)
                    val endDate = startDate.plusMonths(1)
                    val label = startDate.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3)
                    EchoActivityBucket(
                        label = label,
                        fullLabel = startDate.month.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                        startMs = startDate.atStartOfDay(zone).toInstant().toEpochMilli(),
                        endMs = endDate.atStartOfDay(zone).toInstant().toEpochMilli(),
                        listeningMs = map[m] ?: 0L
                    )
                }
            }

            EchoPeriod.ALL_TIME -> {
                val ymFmt = DateTimeFormatter.ofPattern("MMM yy", Locale.getDefault())
                val map = linkedMapOf<LocalDate, Long>()
                for (seg in segments) {
                    val d = Instant.ofEpochMilli(seg.startedAt).atZone(seg.zone).toLocalDate().withDayOfMonth(1)
                    map[d] = (map[d] ?: 0L) + seg.activeMs
                }
                val sortedMonths = map.keys.sorted()
                if (sortedMonths.isEmpty()) return emptyList()
                sortedMonths.map { firstDay ->
                    val nextMonth = firstDay.plusMonths(1)
                    EchoActivityBucket(
                        label = firstDay.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                        fullLabel = firstDay.format(ymFmt),
                        startMs = firstDay.atStartOfDay(zone).toInstant().toEpochMilli(),
                        endMs = nextMonth.atStartOfDay(zone).toInstant().toEpochMilli(),
                        listeningMs = map[firstDay] ?: 0L
                    )
                }
            }
        }
    }

    private fun buildInsights(
        totalListeningMs: Long,
        peakHour: Int?,
        dayOfWeekMs: Map<Int, Long>,
        currentStreak: Int,
        longestStreak: Int,
        topSong: EchoSongStat?,
        mostListenedCollection: String?
    ): List<EchoInsight> {
        // Only emit factual statements when enough listening history exists
        if (totalListeningMs < 60_000L) return emptyList()
        val list = mutableListOf<EchoInsight>()

        if (peakHour != null) {
            val range = EchoTimeCalculator.formatHourRange(peakHour)
            val headline = when (peakHour) {
                in 22..23, in 0..3 -> "Your music comes alive late at night."
                in 4..8 -> "Early hours carry most of your plays."
                in 9..16 -> "Midday is your quiet soundtrack window."
                else -> "Evenings hold most of your listening."
            }
            list.add(
                EchoInsight(
                    headline = headline,
                    detail = "Most active listening between $range.",
                    tag = "PEAK WINDOW"
                )
            )
        }

        val topDowEntry = dayOfWeekMs.maxByOrNull { it.value }
        if (topDowEntry != null && dayOfWeekMs.size >= 2) {
            val dayName = java.time.DayOfWeek.of(topDowEntry.key)
                .getDisplayName(TextStyle.FULL, Locale.getDefault())
            list.add(
                EchoInsight(
                    headline = "$dayName leads your week.",
                    detail = "${EchoTimeCalculator.formatDurationHuman(topDowEntry.value)} listened on ${dayName}s.",
                    tag = "RHYTHM"
                )
            )
        }

        if (longestStreak >= 2) {
            val streakDetail = if (currentStreak > 0) {
                "Current streak: $currentStreak day${if (currentStreak == 1) "" else "s"} · Longest: $longestStreak days."
            } else {
                "Longest streak: $longestStreak consecutive days."
            }
            list.add(
                EchoInsight(
                    headline = "$longestStreak-day listening streak.",
                    detail = streakDetail,
                    tag = "CONSISTENCY"
                )
            )
        }

        if (topSong != null && topSong.qualifiedPlays >= 2) {
            list.add(
                EchoInsight(
                    headline = "${topSong.title} stayed on repeat.",
                    detail = "${topSong.qualifiedPlays} qualified plays · ${EchoTimeCalculator.formatDurationHuman(topSong.listeningMs)}.",
                    tag = "ON REPEAT"
                )
            )
        }

        if (!mostListenedCollection.isNullOrBlank()) {
            list.add(
                EchoInsight(
                    headline = "$mostListenedCollection led your collections.",
                    detail = "Your most listened collection in this period.",
                    tag = "COLLECTION"
                )
            )
        }

        return list
    }

    private fun buildHistoryGroups(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<String, Song>,
        today: LocalDate,
        zone: ZoneId
    ): List<EchoHistoryDayGroup> {
        if (sessions.isEmpty()) return emptyList()
        val dateFmt = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
        val grouped = linkedMapOf<LocalDate, MutableList<EchoHistoryItem>>()
        val dayTotals = mutableMapOf<LocalDate, Long>()

        for (session in sessions) {
            val date = Instant.ofEpochMilli(session.startedAt).atZone(zone).toLocalDate()
            val song = songsById[session.trackId]
            val item = EchoHistoryItem(
                sessionId = session.sessionId,
                trackId = session.trackId,
                title = song?.title ?: session.trackTitleSnapshot,
                artist = song?.artist ?: session.artistSnapshot,
                album = song?.album ?: session.albumSnapshot,
                collectionName = session.collectionNameSnapshot,
                artworkPath = song?.artworkPath,
                startedAt = session.startedAt,
                activeListeningMs = session.activeListeningMs,
                qualifiedPlay = session.qualifiedPlay,
                isAvailable = song != null,
                sourceType = TrackSourceType.fromId(session.sourceType)
            )
            grouped.getOrPut(date) { mutableListOf() }.add(item)
            dayTotals[date] = (dayTotals[date] ?: 0L) + session.activeListeningMs
        }

        return grouped.entries.map { (date, items) ->
            val label = when (date) {
                today -> "Today"
                today.minusDays(1) -> "Yesterday"
                else -> date.format(dateFmt)
            }
            EchoHistoryDayGroup(
                dateKey = date.toString(),
                dateLabel = label,
                totalListeningMs = dayTotals[date] ?: 0L,
                items = items
            )
        }
    }

    private fun parseZoneOrDefault(id: String, fallback: ZoneId): ZoneId {
        return try {
            ZoneId.of(id)
        } catch (_: Exception) {
            fallback
        }
    }

    private data class ClippedSegment(
        val sessionId: String,
        val trackId: String,
        val startedAt: Long,
        val activeMs: Long,
        val zone: ZoneId
    )

    private data class TrackMeta(
        val title: String,
        val artist: String,
        val album: String,
        val sourceType: TrackSourceType = TrackSourceType.LOCAL
    )

    private class MutableArtistAgg(
        val key: String,
        val displayName: String,
        var listeningMs: Long = 0L,
        var qualifiedPlays: Int = 0,
        val trackIds: HashSet<String> = HashSet(),
        var artworkPath: String? = null
    )

    private class MutableAlbumAgg(
        val albumName: String,
        val artistName: String,
        var listeningMs: Long = 0L,
        var qualifiedPlays: Int = 0,
        val trackIds: HashSet<String> = HashSet(),
        var artworkPath: String? = null
    )
}
