package com.lonnnnnng.musicplayer.persistence.db

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationInstrumentedTest {
    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .deleteDatabase(testDatabaseName)
    }

    @Test
    @Throws(IOException::class)
    fun migration1To2AddsUserApiTables() {
        createVersion1Database().close()

        val migratedHelper = openDatabase(
            version = 2,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(1, oldVersion)
                assertEquals(2, newVersion)
                AppDatabase.migration1To2.migrate(db)
            },
        )

        migratedHelper.writableDatabase.use { db ->
            assertTableExists(db, "user_api")
            assertTableExists(db, "user_api_capability")
            assertIndexExists(db, "index_user_api_isCurrent")
            assertIndexExists(db, "index_user_api_capability_apiId")

            assertColumns(
                db = db,
                tableName = "user_api",
                expectedColumns = setOf(
                    "id",
                    "name",
                    "description",
                    "version",
                    "author",
                    "homepage",
                    "scriptPath",
                    "allowShowUpdateAlert",
                    "isCurrent",
                    "createdAt",
                    "updatedAt",
                ),
            )
            assertColumns(
                db = db,
                tableName = "user_api_capability",
                expectedColumns = setOf("apiId", "source", "actions", "qualities"),
            )

            db.execSQL(
                """
                INSERT INTO `user_api` (
                    `id`, `name`, `description`, `version`, `author`, `homepage`,
                    `scriptPath`, `allowShowUpdateAlert`, `isCurrent`, `createdAt`, `updatedAt`
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "api-1",
                    "Demo API",
                    "demo",
                    "1.0.0",
                    "tester",
                    "https://example.test",
                    "scripts/api-1.js",
                    1,
                    1,
                    100L,
                    200L,
                ),
            )
            db.execSQL(
                """
                INSERT INTO `user_api_capability` (`apiId`, `source`, `actions`, `qualities`)
                VALUES (?, ?, ?, ?)
                """.trimIndent(),
                arrayOf("api-1", "kw", """["musicUrl"]""", """["standard","high"]"""),
            )

            db.query("SELECT COUNT(*) FROM `user_api`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM `user_api_capability`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }

        migratedHelper.close()
    }

    @Test
    @Throws(IOException::class)
    fun migration2To3AddsLyricCacheTable() {
        createVersion2Database().close()

        val migratedHelper = openDatabase(
            version = 3,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(2, oldVersion)
                assertEquals(3, newVersion)
                AppDatabase.migration2To3.migrate(db)
            },
        )

        migratedHelper.writableDatabase.use { db ->
            assertTableExists(db, "lyric_cache")
            assertIndexExists(db, "index_lyric_cache_source")
            assertIndexExists(db, "index_lyric_cache_updatedAt")
            assertColumns(
                db = db,
                tableName = "lyric_cache",
                expectedColumns = setOf(
                    "musicKey",
                    "source",
                    "lyric",
                    "translatedLyric",
                    "romanizedLyric",
                    "updatedAt",
                ),
            )

            db.execSQL(
                """
                INSERT INTO `music` (
                    `musicKey`, `id`, `source`, `name`, `singers`, `albumName`,
                    `durationMs`, `artworkUrl`, `qualities`, `sourceExtra`, `updatedAt`
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "kw:song-1",
                    "song-1",
                    "kw",
                    "Song 1",
                    """["Singer"]""",
                    null,
                    180_000L,
                    null,
                    """["K320"]""",
                    """{"songmid":"song-1"}""",
                    100L,
                ),
            )
            db.execSQL(
                """
                INSERT INTO `lyric_cache` (
                    `musicKey`, `source`, `lyric`, `translatedLyric`, `romanizedLyric`, `updatedAt`
                ) VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "kw:song-1",
                    "kw",
                    "[00:01.00]Hello",
                    "[00:01.00]你好",
                    "[00:01.00]ni hao",
                    200L,
                ),
            )

            db.query("SELECT COUNT(*) FROM `lyric_cache`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }

        migratedHelper.close()
    }

    @Test
    @Throws(IOException::class)
    fun migration3To4AddsArtworkCacheTable() {
        createVersion3Database().close()

        val migratedHelper = openDatabase(
            version = 4,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(3, oldVersion)
                assertEquals(4, newVersion)
                AppDatabase.migration3To4.migrate(db)
            },
        )

        migratedHelper.writableDatabase.use { db ->
            assertTableExists(db, "artwork_cache")
            assertIndexExists(db, "index_artwork_cache_source")
            assertIndexExists(db, "index_artwork_cache_updatedAt")
            assertColumns(
                db = db,
                tableName = "artwork_cache",
                expectedColumns = setOf(
                    "musicKey",
                    "source",
                    "remoteUrl",
                    "localPath",
                    "mimeType",
                    "byteSize",
                    "updatedAt",
                ),
            )

            db.execSQL(
                """
                INSERT INTO `music` (
                    `musicKey`, `id`, `source`, `name`, `singers`, `albumName`,
                    `durationMs`, `artworkUrl`, `qualities`, `sourceExtra`, `updatedAt`
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "kw:song-1",
                    "song-1",
                    "kw",
                    "Song 1",
                    """["Singer"]""",
                    null,
                    180_000L,
                    "https://example.test/cover.jpg",
                    """["K320"]""",
                    """{"songmid":"song-1"}""",
                    100L,
                ),
            )
            db.execSQL(
                """
                INSERT INTO `artwork_cache` (
                    `musicKey`, `source`, `remoteUrl`, `localPath`, `mimeType`, `byteSize`, `updatedAt`
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "kw:song-1",
                    "kw",
                    "https://example.test/cover.jpg",
                    "cache/artwork/kw-song-1.jpg",
                    "image/jpeg",
                    1_234L,
                    200L,
                ),
            )

            db.query("SELECT COUNT(*) FROM `artwork_cache`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }

        migratedHelper.close()
    }

    @Test
    @Throws(IOException::class)
    fun migration4To5AddsPlaybackPositionTable() {
        createVersion4Database().close()

        val migratedHelper = openDatabase(
            version = 5,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(4, oldVersion)
                assertEquals(5, newVersion)
                AppDatabase.migration4To5.migrate(db)
            },
        )

        migratedHelper.writableDatabase.use { db ->
            assertTableExists(db, "playback_position")
            assertIndexExists(db, "index_playback_position_updatedAt")
            assertColumns(
                db = db,
                tableName = "playback_position",
                expectedColumns = setOf(
                    "musicKey",
                    "positionMs",
                    "durationMs",
                    "updatedAt",
                ),
            )

            db.execSQL(
                """
                INSERT INTO `music` (
                    `musicKey`, `id`, `source`, `name`, `singers`, `albumName`,
                    `durationMs`, `artworkUrl`, `qualities`, `sourceExtra`, `updatedAt`
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "kw:song-1",
                    "song-1",
                    "kw",
                    "Song 1",
                    """["Singer"]""",
                    null,
                    180_000L,
                    "https://example.test/cover.jpg",
                    """["K320"]""",
                    """{"songmid":"song-1"}""",
                    100L,
                ),
            )
            db.execSQL(
                """
                INSERT INTO `playback_position` (
                    `musicKey`, `positionMs`, `durationMs`, `updatedAt`
                ) VALUES (?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "kw:song-1",
                    42_000L,
                    180_000L,
                    200L,
                ),
            )

            db.query("SELECT COUNT(*) FROM `playback_position`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }

        migratedHelper.close()
    }

    @Test
    @Throws(IOException::class)
    fun migration7To8RebuildsUrlCacheWithResolverSource() {
        createVersion7Database().use { helper ->
            helper.writableDatabase.use { db ->
                db.execSQL(
                    """
                    INSERT INTO `music` (
                        `musicKey`, `id`, `source`, `name`, `singers`, `albumName`,
                        `durationMs`, `artworkUrl`, `qualities`, `sourceExtra`, `updatedAt`
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(
                        "kw:song-1",
                        "song-1",
                        "kw",
                        "Song 1",
                        """["Singer"]""",
                        null,
                        180_000L,
                        null,
                        """["K320"]""",
                        """{"songmid":"song-1"}""",
                        100L,
                    ),
                )
                db.execSQL(
                    """
                    INSERT INTO `music_url_cache` (`musicKey`, `quality`, `url`, `createdAt`, `expireAt`)
                    VALUES (?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(
                        "kw:song-1",
                        "K320",
                        "https://media.example.test/legacy.mp3",
                        100L,
                        10_000L,
                    ),
                )
            }
        }

        val migratedHelper = openDatabase(
            version = 8,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(7, oldVersion)
                assertEquals(8, newVersion)
                AppDatabase.migration7To8.migrate(db)
            },
        )

        migratedHelper.writableDatabase.use { db ->
            assertColumns(
                db = db,
                tableName = "music_url_cache",
                expectedColumns = setOf(
                    "musicKey",
                    "quality",
                    "resolverSourceId",
                    "url",
                    "createdAt",
                    "expireAt",
                ),
            )
            assertIndexExists(db, "index_music_url_cache_resolverSourceId")
            db.query("SELECT COUNT(*) FROM `music_url_cache`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }

            db.execSQL(
                """
                INSERT INTO `music_url_cache` (
                    `musicKey`, `quality`, `resolverSourceId`, `url`, `createdAt`, `expireAt`
                ) VALUES (?, ?, ?, ?, ?, ?), (?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "kw:song-1",
                    "K320",
                    "api-one",
                    "https://media.example.test/api-one.mp3",
                    100L,
                    10_000L,
                    "kw:song-1",
                    "K320",
                    "api-two",
                    "https://media.example.test/api-two.mp3",
                    100L,
                    10_000L,
                ),
            )
            db.query("SELECT COUNT(*) FROM `music_url_cache`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
            }
        }

        migratedHelper.close()
    }

    private fun createVersion1Database(): SupportSQLiteOpenHelper {
        val helper = openDatabase(
            version = 1,
            onCreate = { db -> createVersion1Schema(db) },
            onUpgrade = { _, _, _ -> error("Version 1 database should not upgrade during creation") },
        )
        helper.writableDatabase
        return helper
    }

    private fun createVersion2Database(): SupportSQLiteOpenHelper {
        createVersion1Database().close()
        return openDatabase(
            version = 2,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(1, oldVersion)
                assertEquals(2, newVersion)
                AppDatabase.migration1To2.migrate(db)
            },
        ).also { helper ->
            helper.writableDatabase
        }
    }

    private fun createVersion3Database(): SupportSQLiteOpenHelper {
        createVersion2Database().close()
        return openDatabase(
            version = 3,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(2, oldVersion)
                assertEquals(3, newVersion)
                AppDatabase.migration2To3.migrate(db)
            },
        ).also { helper ->
            helper.writableDatabase
        }
    }

    private fun createVersion4Database(): SupportSQLiteOpenHelper {
        createVersion3Database().close()
        return openDatabase(
            version = 4,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(3, oldVersion)
                assertEquals(4, newVersion)
                AppDatabase.migration3To4.migrate(db)
            },
        ).also { helper ->
            helper.writableDatabase
        }
    }

    private fun createVersion5Database(): SupportSQLiteOpenHelper {
        createVersion4Database().close()
        return openDatabase(
            version = 5,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(4, oldVersion)
                assertEquals(5, newVersion)
                AppDatabase.migration4To5.migrate(db)
            },
        ).also { helper ->
            helper.writableDatabase
        }
    }

    private fun createVersion6Database(): SupportSQLiteOpenHelper {
        createVersion5Database().close()
        return openDatabase(
            version = 6,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(5, oldVersion)
                assertEquals(6, newVersion)
                AppDatabase.migration5To6.migrate(db)
            },
        ).also { helper ->
            helper.writableDatabase
        }
    }

    private fun createVersion7Database(): SupportSQLiteOpenHelper {
        createVersion6Database().close()
        return openDatabase(
            version = 7,
            onCreate = {},
            onUpgrade = { db, oldVersion, newVersion ->
                assertEquals(6, oldVersion)
                assertEquals(7, newVersion)
                AppDatabase.migration6To7.migrate(db)
            },
        ).also { helper ->
            helper.writableDatabase
        }
    }

    private fun openDatabase(
        version: Int,
        onCreate: (SupportSQLiteDatabase) -> Unit,
        onUpgrade: (SupportSQLiteDatabase, Int, Int) -> Unit,
    ): SupportSQLiteOpenHelper {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(testDatabaseName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(version) {
                        override fun onCreate(db: SupportSQLiteDatabase) = onCreate(db)

                        override fun onUpgrade(
                            db: SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int,
                        ) = onUpgrade(db, oldVersion, newVersion)
                    },
                )
                .build(),
        )
    }

    private fun createVersion1Schema(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `music` (
                `musicKey` TEXT NOT NULL,
                `id` TEXT NOT NULL,
                `source` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `singers` TEXT NOT NULL,
                `albumName` TEXT,
                `durationMs` INTEGER,
                `artworkUrl` TEXT,
                `qualities` TEXT NOT NULL,
                `sourceExtra` TEXT NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`musicKey`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `playlist` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `playlist_music` (
                `playlistId` TEXT NOT NULL,
                `musicKey` TEXT NOT NULL,
                `sort` INTEGER NOT NULL,
                `addedAt` INTEGER NOT NULL,
                PRIMARY KEY(`playlistId`, `musicKey`),
                FOREIGN KEY(`playlistId`) REFERENCES `playlist`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`musicKey`) REFERENCES `music`(`musicKey`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_music_playlistId` ON `playlist_music` (`playlistId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_music_musicKey` ON `playlist_music` (`musicKey`)")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playlist_music_playlistId_sort` ON `playlist_music` (`playlistId`, `sort`)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `play_history` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `musicKey` TEXT NOT NULL,
                `quality` TEXT,
                `playedAt` INTEGER NOT NULL,
                FOREIGN KEY(`musicKey`) REFERENCES `music`(`musicKey`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_history_musicKey` ON `play_history` (`musicKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_history_playedAt` ON `play_history` (`playedAt`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `search_history` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `keyword` TEXT NOT NULL,
                `source` TEXT,
                `resultCount` INTEGER NOT NULL,
                `searchedAt` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_source` ON `search_history` (`source`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_searchedAt` ON `search_history` (`searchedAt`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `music_url_cache` (
                `musicKey` TEXT NOT NULL,
                `quality` TEXT NOT NULL,
                `url` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `expireAt` INTEGER NOT NULL,
                PRIMARY KEY(`musicKey`, `quality`),
                FOREIGN KEY(`musicKey`) REFERENCES `music`(`musicKey`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_url_cache_musicKey` ON `music_url_cache` (`musicKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_url_cache_expireAt` ON `music_url_cache` (`expireAt`)")
    }

    private fun assertTableExists(db: SupportSQLiteDatabase, tableName: String) {
        db.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(tableName),
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
    }

    private fun assertIndexExists(db: SupportSQLiteDatabase, indexName: String) {
        db.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = ?",
            arrayOf(indexName),
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
    }

    private fun assertColumns(
        db: SupportSQLiteDatabase,
        tableName: String,
        expectedColumns: Set<String>,
    ) {
        val actualColumns = mutableSetOf<String>()
        db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                actualColumns += cursor.getString(nameIndex)
            }
        }
        assertTrue(
            "Missing columns for $tableName: ${expectedColumns - actualColumns}",
            actualColumns.containsAll(expectedColumns),
        )
    }

    private companion object {
        const val testDatabaseName = "migration-test.db"
    }
}
