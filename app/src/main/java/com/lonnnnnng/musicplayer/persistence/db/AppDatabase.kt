package com.lonnnnnng.musicplayer.persistence.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MusicEntity::class,
        PlaylistEntity::class,
        PlaylistMusicEntity::class,
        PlayHistoryEntity::class,
        PlaybackPositionEntity::class,
        SearchHistoryEntity::class,
        MusicUrlCacheEntity::class,
        LyricCacheEntity::class,
        ArtworkCacheEntity::class,
        AudioCacheEntity::class,
        UserApiEntity::class,
        UserApiCapabilityEntity::class,
    ],
    version = 8,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): HistoryDao
    abstract fun playbackPositionDao(): PlaybackPositionDao
    abstract fun musicUrlCacheDao(): MusicUrlCacheDao
    abstract fun lyricCacheDao(): LyricCacheDao
    abstract fun artworkCacheDao(): ArtworkCacheDao
    abstract fun audioCacheDao(): AudioCacheDao
    abstract fun userApiDao(): UserApiDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_api` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `version` TEXT,
                        `author` TEXT,
                        `homepage` TEXT,
                        `scriptPath` TEXT NOT NULL,
                        `allowShowUpdateAlert` INTEGER NOT NULL,
                        `isCurrent` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_api_isCurrent` ON `user_api` (`isCurrent`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_api_capability` (
                        `apiId` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `actions` TEXT NOT NULL,
                        `qualities` TEXT NOT NULL,
                        PRIMARY KEY(`apiId`, `source`),
                        FOREIGN KEY(`apiId`) REFERENCES `user_api`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_user_api_capability_apiId` ON `user_api_capability` (`apiId`)",
                )
            }
        }

        val migration2To3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lyric_cache` (
                        `musicKey` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `lyric` TEXT NOT NULL,
                        `translatedLyric` TEXT,
                        `romanizedLyric` TEXT,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`musicKey`),
                        FOREIGN KEY(`musicKey`) REFERENCES `music`(`musicKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyric_cache_source` ON `lyric_cache` (`source`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyric_cache_updatedAt` ON `lyric_cache` (`updatedAt`)")
            }
        }

        val migration3To4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `artwork_cache` (
                        `musicKey` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `remoteUrl` TEXT,
                        `localPath` TEXT NOT NULL,
                        `mimeType` TEXT,
                        `byteSize` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`musicKey`),
                        FOREIGN KEY(`musicKey`) REFERENCES `music`(`musicKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_artwork_cache_source` ON `artwork_cache` (`source`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_artwork_cache_updatedAt` ON `artwork_cache` (`updatedAt`)")
            }
        }

        val migration4To5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playback_position` (
                        `musicKey` TEXT NOT NULL,
                        `positionMs` INTEGER NOT NULL,
                        `durationMs` INTEGER,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`musicKey`),
                        FOREIGN KEY(`musicKey`) REFERENCES `music`(`musicKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_position_updatedAt` ON `playback_position` (`updatedAt`)")
            }
        }

        val migration5To6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_api` ADD COLUMN `enabled` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `user_api` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_api_sortOrder` ON `user_api` (`sortOrder`)")
            }
        }

        val migration6To7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audio_cache` (
                        `musicKey` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `quality` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        `mimeType` TEXT,
                        `byteSize` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`musicKey`, `quality`),
                        FOREIGN KEY(`musicKey`) REFERENCES `music`(`musicKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_cache_musicKey` ON `audio_cache` (`musicKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_cache_source` ON `audio_cache` (`source`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_cache_updatedAt` ON `audio_cache` (`updatedAt`)")
            }
        }

        val migration7To8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `music_url_cache_new` (
                        `musicKey` TEXT NOT NULL,
                        `quality` TEXT NOT NULL,
                        `resolverSourceId` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `expireAt` INTEGER NOT NULL,
                        PRIMARY KEY(`musicKey`, `quality`, `resolverSourceId`),
                        FOREIGN KEY(`musicKey`) REFERENCES `music`(`musicKey`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE IF EXISTS `music_url_cache`")
                db.execSQL("ALTER TABLE `music_url_cache_new` RENAME TO `music_url_cache`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_url_cache_musicKey` ON `music_url_cache` (`musicKey`)")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_music_url_cache_resolverSourceId` ON `music_url_cache` (`resolverSourceId`)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_url_cache_expireAt` ON `music_url_cache` (`expireAt`)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "music-player.db",
                ).addMigrations(
                    migration1To2,
                    migration2To3,
                    migration3To4,
                    migration4To5,
                    migration5To6,
                    migration6To7,
                    migration7To8,
                )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
