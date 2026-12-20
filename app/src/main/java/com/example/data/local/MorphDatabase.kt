package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SongEntity::class,
        CollectionEntity::class,
        CollectionTrackCrossRef::class,
        ListeningSessionEntity::class,
        ListeningSegmentEntity::class,
        RemoteTrackEntity::class,
        SearchHistoryEntity::class,
        MusicProviderEntity::class,
        PlaybackQueueEntity::class,
        PlaybackQueueItemEntity::class,
        DownloadedTrackEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class MorphDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun collectionDao(): CollectionDao
    abstract fun echoDao(): EchoDao
    abstract fun streamingDao(): StreamingDao

    companion object {
        @Volatile
        private var INSTANCE: MorphDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `collections` (
                        `collectionId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `coverReference` TEXT,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`collectionId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `collection_tracks` (
                        `collectionId` TEXT NOT NULL,
                        `trackId` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`collectionId`, `trackId`),
                        FOREIGN KEY(`collectionId`) REFERENCES `collections`(`collectionId`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_tracks_collectionId` ON `collection_tracks` (`collectionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_tracks_trackId` ON `collection_tracks` (`trackId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_tracks_collectionId_position` ON `collection_tracks` (`collectionId`, `position`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `listening_sessions` (
                        `sessionId` TEXT NOT NULL,
                        `trackId` TEXT NOT NULL,
                        `collectionId` TEXT,
                        `trackTitleSnapshot` TEXT NOT NULL,
                        `artistSnapshot` TEXT NOT NULL,
                        `albumSnapshot` TEXT NOT NULL,
                        `collectionNameSnapshot` TEXT,
                        `startedAt` INTEGER NOT NULL,
                        `endedAt` INTEGER NOT NULL,
                        `activeListeningMs` INTEGER NOT NULL,
                        `consumedMediaMs` INTEGER NOT NULL,
                        `trackDurationMs` INTEGER NOT NULL,
                        `qualifiedPlay` INTEGER NOT NULL,
                        `qualifiedAt` INTEGER,
                        `terminationReason` TEXT NOT NULL,
                        PRIMARY KEY(`sessionId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_trackId` ON `listening_sessions` (`trackId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_collectionId` ON `listening_sessions` (`collectionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_startedAt` ON `listening_sessions` (`startedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_qualifiedAt` ON `listening_sessions` (`qualifiedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `listening_segments` (
                        `segmentId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `trackId` TEXT NOT NULL,
                        `startedAt` INTEGER NOT NULL,
                        `endedAt` INTEGER NOT NULL,
                        `activeListeningMs` INTEGER NOT NULL,
                        `timeZoneId` TEXT NOT NULL,
                        FOREIGN KEY(`sessionId`) REFERENCES `listening_sessions`(`sessionId`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_segments_sessionId` ON `listening_segments` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_segments_startedAt` ON `listening_segments` (`startedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_segments_trackId` ON `listening_segments` (`trackId`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `listening_sessions` ADD COLUMN `providerId` TEXT NOT NULL DEFAULT 'local'"
                )
                db.execSQL(
                    "ALTER TABLE `listening_sessions` ADD COLUMN `sourceType` TEXT NOT NULL DEFAULT 'local'"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `remote_tracks` (
                        `trackId` TEXT NOT NULL,
                        `providerId` TEXT NOT NULL,
                        `providerTrackId` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `stableUri` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `genre` TEXT NOT NULL,
                        `artworkUrl` TEXT,
                        `albumId` TEXT,
                        `artistId` TEXT,
                        `releaseDate` TEXT,
                        `language` TEXT,
                        `explicit` INTEGER NOT NULL,
                        `isStreamable` INTEGER NOT NULL,
                        `supportsAnalytics` INTEGER NOT NULL,
                        `supportsLyrics` INTEGER NOT NULL,
                        `supportsRadio` INTEGER NOT NULL,
                        `shareUrl` TEXT,
                        `availabilityStatus` TEXT NOT NULL,
                        `cachedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_remote_tracks_providerId` ON `remote_tracks` (`providerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_remote_tracks_sourceType` ON `remote_tracks` (`sourceType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_remote_tracks_cachedAt` ON `remote_tracks` (`cachedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `search_history` (
                        `query` TEXT NOT NULL,
                        `searchedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`query`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_searchedAt` ON `search_history` (`searchedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `music_providers` (
                        `providerId` TEXT NOT NULL,
                        `providerType` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `capabilitiesCsv` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`providerId`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playback_queue_state` (
                        `queueId` TEXT NOT NULL,
                        `playbackContext` TEXT NOT NULL,
                        `activeTrackId` TEXT,
                        `playbackPositionMs` INTEGER NOT NULL,
                        `shuffleState` INTEGER NOT NULL,
                        `repeatMode` INTEGER NOT NULL,
                        `radioEnabled` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`queueId`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playback_queue_items` (
                        `queueId` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `trackId` TEXT NOT NULL,
                        PRIMARY KEY(`queueId`, `position`),
                        FOREIGN KEY(`queueId`) REFERENCES `playback_queue_state`(`queueId`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_queue_items_queueId` ON `playback_queue_items` (`queueId`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_tracks` (
                        `trackId` TEXT NOT NULL,
                        `providerId` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `localAudioPath` TEXT NOT NULL,
                        `localArtworkPath` TEXT,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `downloadedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloaded_tracks_providerId` ON `downloaded_tracks` (`providerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloaded_tracks_downloadedAt` ON `downloaded_tracks` (`downloadedAt`)")
            }
        }

        fun getInstance(context: Context): MorphDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MorphDatabase::class.java,
                    "morph_music.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
