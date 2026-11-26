package com.lonnnnnng.musicplayer.persistence

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.db.AppDatabase
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MusicLibraryRepositoryInstrumentedTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: MusicLibraryRepository
    private var now: Long = 1_000L

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MusicLibraryRepository(database) { now }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun upsertsMusicAndRoundTripsMetadata() = runTest {
        val music = song("12345").copy(
            albumName = "Album",
            durationMs = 215_000L,
            artworkUrl = "https://example.test/cover.jpg",
            qualities = setOf(Quality.K128, Quality.K320, Quality.FLAC),
            sourceExtra = mapOf("songmid" to "12345", "hash" to "HASH123"),
        )

        repository.upsertMusic(music)

        assertEquals(1, database.musicDao().countMusic())
        assertEquals(listOf(music), repository.observeRecentMusic().first())
    }

    @Test
    fun recordsSearchResultsAndSearchHistoryInOneTransaction() = runTest {
        val results = listOf(song("1"), song("2"))

        repository.recordSearch(
            keyword = "hello",
            source = SourceId("kw"),
            resultCount = 38,
            results = results,
        )

        assertEquals(2, database.musicDao().countMusic())
        assertEquals(1, database.historyDao().countSearchHistory())
    }

    @Test
    fun recordsPlayHistoryAfterEnsuringMusicExists() = runTest {
        val music = song("played")

        repository.recordPlay(music, Quality.K320)

        assertEquals(1, database.musicDao().countMusic())
        assertEquals(1, database.historyDao().countPlayHistory())
    }

    @Test
    fun savesAndDeletesPlaybackPositionAfterEnsuringMusicExists() = runTest {
        val music = song("position").copy(durationMs = 210_000L)

        repository.savePlaybackPosition(
            music = music,
            positionMs = 42_000L,
            durationMs = 210_000L,
        )

        assertEquals(1, database.musicDao().countMusic())
        assertEquals(1, database.playbackPositionDao().countPositions())

        val saved = repository.getPlaybackPosition(music)
        assertNotNull(saved)
        assertEquals("kw:position", saved!!.musicKey)
        assertEquals(42_000L, saved.positionMs)
        assertEquals(210_000L, saved.durationMs)
        assertEquals(1_000L, saved.updatedAt)

        now += 1_000L
        repository.savePlaybackPosition(
            music = music,
            positionMs = -1L,
            durationMs = -1L,
        )

        val updated = repository.getPlaybackPosition(music)
        assertNotNull(updated)
        assertEquals(0L, updated!!.positionMs)
        assertNull(updated.durationMs)
        assertEquals(2_000L, updated.updatedAt)

        assertEquals(1, repository.deletePlaybackPosition(music))
        assertNull(repository.getPlaybackPosition(music))
        assertEquals(0, database.playbackPositionDao().countPositions())
    }

    @Test
    fun observesPlaylistsAndHistorySnapshots() = runTest {
        val firstPlaylistId = repository.ensurePlaylist("favorites", "Favorites", type = "favorite")
        now += 1_000L
        val secondPlaylistId = repository.createPlaylist("Road Trip")
        now += 1_000L

        val played = song("played")
        repository.recordPlay(played, Quality.FLAC)
        now += 1_000L

        val searchedResults = listOf(song("search-1"), song("search-2"))
        repository.recordSearch(
            keyword = "hello",
            source = SourceId("kw"),
            resultCount = 2,
            results = searchedResults,
        )

        val playlists = repository.observePlaylists().first()
        assertEquals(
            listOf(
                PlaylistSummary(
                    id = secondPlaylistId,
                    name = "Road Trip",
                    type = "manual",
                    createdAt = 2_000L,
                    updatedAt = 2_000L,
                ),
                PlaylistSummary(
                    id = firstPlaylistId,
                    name = "Favorites",
                    type = "favorite",
                    createdAt = 1_000L,
                    updatedAt = 1_000L,
                ),
            ),
            playlists,
        )

        val recentPlayed = repository.observeRecentPlayedMusic().first()
        assertEquals(1, recentPlayed.size)
        assertEquals(played, recentPlayed.first().music)
        assertEquals(Quality.FLAC, recentPlayed.first().quality)
        assertEquals(3_000L, recentPlayed.first().playedAt)

        val recentSearches = repository.observeRecentSearchHistory().first()
        assertEquals(1, recentSearches.size)
        assertEquals(
            SearchHistoryItem(
                keyword = "hello",
                source = SourceId("kw"),
                resultCount = 2,
                searchedAt = 4_000L,
            ),
            recentSearches.first(),
        )
    }

    @Test
    fun addsMusicToPlaylistWithStableSortOrder() = runTest {
        val playlistId = repository.createPlaylist("Favorites")
        val first = song("1")
        val second = song("2")

        repository.addToPlaylist(playlistId, first)
        repository.addToPlaylist(playlistId, second)

        val playlistMusic = repository.observePlaylistMusic(playlistId).first()
        assertEquals(listOf(first, second), playlistMusic)
    }

    @Test
    fun movesMusicWithinPlaylist() = runTest {
        val playlistId = repository.createPlaylist("Favorites")
        val first = song("1")
        val second = song("2")
        val third = song("3")

        repository.addToPlaylist(playlistId, first)
        repository.addToPlaylist(playlistId, second)
        repository.addToPlaylist(playlistId, third)

        assertEquals(true, repository.movePlaylistMusic(playlistId, third, offset = -1))
        assertEquals(
            listOf(first, third, second),
            repository.observePlaylistMusic(playlistId).first(),
        )

        assertEquals(true, repository.movePlaylistMusic(playlistId, first, offset = 1))
        assertEquals(
            listOf(third, first, second),
            repository.observePlaylistMusic(playlistId).first(),
        )

        assertEquals(false, repository.movePlaylistMusic(playlistId, third, offset = -1))
        assertEquals(false, repository.movePlaylistMusic(playlistId, second, offset = 1))
    }

    @Test
    fun ensuresStablePlaylistAndRemovesMusicFromPlaylist() = runTest {
        val playlistId = "favorites"
        val music = song("favorite")

        assertEquals(playlistId, repository.ensurePlaylist(playlistId, "Favorites", type = "favorite"))
        repository.addToPlaylist(playlistId, music)

        assertEquals(listOf(music), repository.observePlaylistMusic(playlistId).first())
        assertEquals(1, repository.removeFromPlaylist(playlistId, music))
        assertEquals(emptyList<MusicItem>(), repository.observePlaylistMusic(playlistId).first())

        now += 1_000L

        assertEquals(playlistId, repository.ensurePlaylist(playlistId, "Liked Songs", type = "favorite"))
        repository.addToPlaylist(playlistId, music)
        assertEquals(listOf(music), repository.observePlaylistMusic(playlistId).first())
    }

    @Test
    fun keepsDownloadedMusicInSystemPlaylist() = runTest {
        val playlistId = "downloads"
        val music = song("downloaded").copy(
            source = SourceId("local"),
            sourceExtra = mapOf(
                "uri" to "file:///sdcard/Android/data/com.lonnnnnng.musicplayer/files/Music/song.mp3",
                "downloadSource" to "kw",
                "downloadQuality" to "320k",
                "downloadPath" to "music/song.mp3",
            ),
        )

        assertEquals(playlistId, repository.ensurePlaylist(playlistId, "已下载歌曲", type = "download"))
        repository.addToPlaylist(playlistId, music)

        assertEquals(listOf(music), repository.observePlaylistMusic(playlistId).first())
        val playlist = repository.observePlaylists().first().first { it.id == playlistId }
        assertEquals("已下载歌曲", playlist.name)
        assertEquals("download", playlist.type)
        assertTrue(runCatching { repository.renamePlaylist(playlistId, "Downloads") }.isFailure)
        assertTrue(runCatching { repository.deletePlaylist(playlistId) }.isFailure)
    }

    @Test
    fun renamesAndDeletesOnlyManualPlaylistsByDefault() = runTest {
        val playlistId = repository.createPlaylist("Road Trip")

        now += 1_000L

        assertEquals(true, repository.renamePlaylist(playlistId, "Road Songs"))

        val renamed = repository.observePlaylists().first().first { it.id == playlistId }
        assertEquals("Road Songs", renamed.name)
        assertEquals(2_000L, renamed.updatedAt)

        assertEquals(true, repository.deletePlaylist(playlistId))
        assertEquals(
            emptyList<PlaylistSummary>(),
            repository.observePlaylists().first().filter { it.id == playlistId },
        )

        val favoriteId = repository.ensurePlaylist("favorites", "Favorites", type = "favorite")

        assertTrue(runCatching { repository.renamePlaylist(favoriteId, "Liked Songs") }.isFailure)
        assertTrue(runCatching { repository.deletePlaylist(favoriteId) }.isFailure)
        assertEquals("Favorites", repository.observePlaylists().first().first { it.id == favoriteId }.name)
    }

    @Test
    fun savesValidUrlCacheAndIgnoresExpiredCache() = runTest {
        val music = song("cached")

        repository.cacheResolvedUrl(
            music = music,
            quality = Quality.K320,
            resolverSourceId = "api-one",
            url = "https://media.example.test/cached.mp3",
            ttlMs = 500L,
        )

        assertEquals(1, database.musicUrlCacheDao().countCaches())
        assertNotNull(repository.getCachedUrl(music, Quality.K320, "api-one"))
        assertNull(repository.getCachedUrl(music, Quality.K320, "api-two"))

        now += 501L

        assertNull(repository.getCachedUrl(music, Quality.K320, "api-one"))
        assertEquals(1, repository.deleteExpiredUrlCaches())
        assertEquals(0, database.musicUrlCacheDao().countCaches())
    }

    @Test
    fun separatesAndDeletesOnlyMatchingResolverUrlCache() = runTest {
        val music = song("stale-url")

        repository.cacheResolvedUrl(
            music = music,
            quality = Quality.K320,
            resolverSourceId = "api-one",
            url = "https://media.example.test/stale.mp3",
            ttlMs = 5_000L,
        )
        repository.cacheResolvedUrl(
            music = music,
            quality = Quality.K320,
            resolverSourceId = "api-two",
            url = "https://media.example.test/fallback.mp3",
            ttlMs = 5_000L,
        )

        assertEquals(2, database.musicUrlCacheDao().countCaches())

        assertEquals(
            0,
            repository.deleteCachedUrl(
                music = music,
                quality = Quality.K320,
                resolverSourceId = "api-one",
                url = "https://media.example.test/other.mp3",
            ),
        )
        assertNotNull(repository.getCachedUrl(music, Quality.K320, "api-one"))

        assertEquals(
            1,
            repository.deleteCachedUrl(
                music = music,
                quality = Quality.K320,
                resolverSourceId = "api-one",
                url = "https://media.example.test/stale.mp3",
            ),
        )
        assertNull(repository.getCachedUrl(music, Quality.K320, "api-one"))
        assertNotNull(repository.getCachedUrl(music, Quality.K320, "api-two"))
        assertEquals(1, database.musicUrlCacheDao().countCaches())
    }

    @Test
    fun cachesLyricAfterEnsuringMusicExists() = runTest {
        val music = song("lyric")
        val lyric = "[00:01.00]Hello"
        val translatedLyric = "[00:01.00]你好"
        val romanizedLyric = "[00:01.00]ni hao"

        repository.cacheLyric(
            music = music,
            lyric = lyric,
            translatedLyric = translatedLyric,
            romanizedLyric = romanizedLyric,
        )

        assertEquals(1, database.musicDao().countMusic())
        assertEquals(1, database.lyricCacheDao().countLyrics())

        val cached = repository.getCachedLyric(music)
        assertNotNull(cached)
        assertEquals("kw:lyric", cached!!.musicKey)
        assertEquals(SourceId("kw"), cached.source)
        assertEquals(lyric, cached.lyric)
        assertEquals(translatedLyric, cached.translatedLyric)
        assertEquals(romanizedLyric, cached.romanizedLyric)
        assertEquals(1_000L, cached.updatedAt)

        assertEquals(1, repository.deleteCachedLyric(music))
        assertNull(repository.getCachedLyric(music))
        assertEquals(0, database.lyricCacheDao().countLyrics())
    }

    @Test
    fun cachesArtworkAfterEnsuringMusicExists() = runTest {
        val music = song("artwork").copy(artworkUrl = "https://example.test/cover.jpg")

        repository.cacheArtwork(
            music = music,
            localPath = "cache/artwork/kw-artwork.jpg",
            mimeType = "image/jpeg",
            byteSize = 1_234L,
        )

        assertEquals(1, database.musicDao().countMusic())
        assertEquals(1, database.artworkCacheDao().countArtworks())

        val cached = repository.getCachedArtwork(music)
        assertNotNull(cached)
        assertEquals("kw:artwork", cached!!.musicKey)
        assertEquals(SourceId("kw"), cached.source)
        assertEquals("https://example.test/cover.jpg", cached.remoteUrl)
        assertEquals("cache/artwork/kw-artwork.jpg", cached.localPath)
        assertEquals("image/jpeg", cached.mimeType)
        assertEquals(1_234L, cached.byteSize)
        assertEquals(1_000L, cached.updatedAt)

        assertEquals(1, repository.deleteCachedArtwork(music))
        assertNull(repository.getCachedArtwork(music))
        assertEquals(0, database.artworkCacheDao().countArtworks())
    }

    @Test
    fun trimsAudioCacheByLeastRecentlyUsedFileGroup() = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cacheRoot = File(context.cacheDir, "audio-cache-trim-${System.nanoTime()}").apply {
            mkdirs()
        }
        val olderFile = File(cacheRoot, "older.mp3").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val newerFile = File(cacheRoot, "newer.mp3").apply {
            writeBytes(byteArrayOf(5, 6, 7, 8, 9))
        }
        val olderRequested = song("older-requested")
        val olderResolved = song("older-resolved")
        val newer = song("newer")

        try {
            repository.cacheAudio(
                music = olderRequested,
                quality = Quality.K320,
                localPath = olderFile.absolutePath,
                sourceUrl = "https://media.example.test/older.mp3",
                byteSize = olderFile.length(),
            )
            now += 1_000L
            repository.cacheAudio(
                music = olderResolved,
                quality = Quality.K320,
                localPath = olderFile.absolutePath,
                sourceUrl = "https://media.example.test/older.mp3",
                byteSize = olderFile.length(),
            )
            now += 1_000L
            repository.cacheAudio(
                music = newer,
                quality = Quality.K320,
                localPath = newerFile.absolutePath,
                sourceUrl = "https://media.example.test/newer.mp3",
                byteSize = newerFile.length(),
            )

            val trimResult = repository.trimAudioCache(maxBytes = newerFile.length())

            assertEquals(9L, trimResult.initialBytes)
            assertEquals(5L, trimResult.remainingBytes)
            assertEquals(4L, trimResult.freedBytes)
            assertEquals(1, trimResult.deletedFiles)
            assertEquals(2, trimResult.deletedEntries)
            assertEquals(1, database.audioCacheDao().countAudio())
            assertTrue(!olderFile.exists())
            assertTrue(newerFile.exists())
            assertNull(repository.getCachedAudio(olderRequested, Quality.K320))
            assertNull(repository.getCachedAudio(olderResolved, Quality.K320))
            assertNotNull(repository.getCachedAudio(newer, Quality.K320))
        } finally {
            cacheRoot.deleteRecursively()
        }
    }

    @Test
    fun touchCachedAudioKeepsRecentlyUsedFileGroup() = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cacheRoot = File(context.cacheDir, "audio-cache-touch-${System.nanoTime()}").apply {
            mkdirs()
        }
        val firstFile = File(cacheRoot, "first.mp3").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val secondFile = File(cacheRoot, "second.mp3").apply {
            writeBytes(byteArrayOf(5, 6, 7, 8))
        }
        val first = song("first")
        val second = song("second")

        try {
            repository.cacheAudio(
                music = first,
                quality = Quality.K320,
                localPath = firstFile.absolutePath,
                sourceUrl = "https://media.example.test/first.mp3",
                byteSize = firstFile.length(),
            )
            now += 1_000L
            repository.cacheAudio(
                music = second,
                quality = Quality.K320,
                localPath = secondFile.absolutePath,
                sourceUrl = "https://media.example.test/second.mp3",
                byteSize = secondFile.length(),
            )
            now += 1_000L
            val firstCache = repository.getCachedAudio(first, Quality.K320)
            assertNotNull(firstCache)
            assertEquals(1, repository.touchCachedAudio(firstCache!!))

            val trimResult = repository.trimAudioCache(maxBytes = firstFile.length())

            assertEquals(1, trimResult.deletedFiles)
            assertEquals(1, trimResult.deletedEntries)
            assertTrue(firstFile.exists())
            assertTrue(!secondFile.exists())
            assertNotNull(repository.getCachedAudio(first, Quality.K320))
            assertNull(repository.getCachedAudio(second, Quality.K320))
            assertEquals(3_000L, repository.getCachedAudio(first, Quality.K320)!!.updatedAt)
        } finally {
            cacheRoot.deleteRecursively()
        }
    }

    @Test
    fun exportsAndImportsPlaylistBackupsPreservingOrder() = runTest {
        val playlistId = repository.ensurePlaylist("favorites", "Favorites", type = "favorite")
        val first = song("first")
        val second = song("second")
        val replaced = song("replaced")

        repository.addToPlaylist(playlistId, first)
        now += 1_000L
        repository.addToPlaylist(playlistId, second)

        val backup = repository.exportPlaylistBackups()
        assertEquals(1, backup.size)
        assertEquals("favorites", backup.first().id)
        assertEquals(listOf(first, second), backup.first().items.map { it.music })

        val restoredRepository = MusicLibraryRepository(database) { now }
        restoredRepository.addToPlaylist(playlistId, replaced)
        assertEquals(listOf(first, second, replaced), restoredRepository.observePlaylistMusic(playlistId).first())

        now += 1_000L
        val summary = restoredRepository.importPlaylistBackups(backup)

        assertEquals(1, summary.playlistCount)
        assertEquals(2, summary.musicCount)
        assertEquals(listOf(first, second), restoredRepository.observePlaylistMusic(playlistId).first())
        assertEquals("Favorites", restoredRepository.observePlaylists().first().first().name)
    }

    private fun song(id: String) = MusicItem(
        id = id,
        source = SourceId("kw"),
        name = "Song $id",
        singers = listOf("Singer"),
        qualities = setOf(Quality.K320),
        sourceExtra = mapOf("songmid" to id),
    )
}
