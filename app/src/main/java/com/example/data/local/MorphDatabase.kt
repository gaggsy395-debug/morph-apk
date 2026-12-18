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
        ListeningSegmentEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class MorphDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun collectionDao(): CollectionDao
    abstract fun echoDao(): EchoDao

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

        fun getInstance(context: Context): MorphDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MorphDatabase::class.java,
                    "morph_music.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
