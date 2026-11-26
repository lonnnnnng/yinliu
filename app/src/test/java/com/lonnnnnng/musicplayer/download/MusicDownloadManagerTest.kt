package com.lonnnnnng.musicplayer.download

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.ResolvedMusicUrl
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.resolver.MusicResolver
import java.io.File
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MusicDownloadManagerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun downloadsResolvedMusicIntoDownloadDirectory() = runTest {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val requestedUrls = mutableListOf<String>()
        val resolver = RecordingResolver(
            result = ResolvedMusicUrl(
                music = song(),
                url = "https://audio.example.test/song",
                quality = Quality.K320,
                fromCache = true,
                toggled = false,
            ),
        )
        val manager = manager(
            resolver = resolver,
            requestedUrls = requestedUrls,
            bytes = bytes,
            mimeType = "audio/mpeg",
        )

        val downloaded = manager.downloadResolvedMusic(
            music = song(),
            preferredQuality = Quality.FLAC,
            refresh = true,
            allowToggleSource = false,
        )

        assertEquals(listOf("https://audio.example.test/song"), requestedUrls)
        assertEquals(song(), resolver.lastMusic)
        assertEquals(Quality.FLAC, resolver.lastPreferredQuality)
        assertTrue(resolver.lastRefresh)
        assertFalse(resolver.lastAllowToggleSource)
        assertEquals("music/Song - Singer [kw-320k].mp3", downloaded.relativePath)
        assertEquals("https://audio.example.test/song", downloaded.sourceUrl)
        assertEquals("audio/mpeg", downloaded.mimeType)
        assertEquals(Quality.K320, downloaded.quality)
        assertTrue(downloaded.fromCache)
        assertFalse(downloaded.toggled)
        assertEquals(bytes.size.toLong(), downloaded.byteSize)
        assertTrue(File(downloaded.absolutePath).isFile)
        assertArrayEquals(bytes, File(downloaded.absolutePath).readBytes())
    }

    @Test
    fun downloadsDirectHttpMusicWithoutResolving() = runTest {
        val bytes = byteArrayOf(5, 6, 7)
        val requestedUrls = mutableListOf<String>()
        val resolver = RecordingResolver()
        val manager = manager(
            resolver = resolver,
            requestedUrls = requestedUrls,
            bytes = bytes,
            mimeType = "audio/flac",
        )

        val downloaded = manager.downloadDirectMusic(
            music = song(),
            url = "https://audio.example.test/direct.flac?token=abc",
            quality = Quality.FLAC,
        )

        assertEquals(listOf("https://audio.example.test/direct.flac?token=abc"), requestedUrls)
        assertEquals(0, resolver.resolveCount)
        assertEquals("music/Song - Singer [kw-flac].flac", downloaded.relativePath)
        assertEquals(Quality.FLAC, downloaded.quality)
        assertFalse(downloaded.fromCache)
        assertFalse(downloaded.toggled)
        assertArrayEquals(bytes, File(downloaded.absolutePath).readBytes())
    }

    @Test
    fun downloadsDirectMusicIntoAudioCacheDirectoryAndConvertsToLocalMusic() = runTest {
        val bytes = byteArrayOf(8, 9, 10)
        val requestedUrls = mutableListOf<String>()
        val manager = manager(
            resolver = RecordingResolver(),
            requestedUrls = requestedUrls,
            bytes = bytes,
            mimeType = "audio/mpeg",
        )

        val downloaded = manager.downloadDirectMusic(
            music = song(),
            url = "https://audio.example.test/cache.mp3",
            quality = Quality.K320,
            directoryName = MusicDownloadManager.audioCacheDirectoryName,
        )
        val localMusic = downloaded.toLocalMusicItem()

        assertEquals("audio-cache/Song - Singer [kw-320k].mp3", downloaded.relativePath)
        assertEquals(SourceId("local"), localMusic.source)
        assertEquals(downloaded.absolutePath, localMusic.id)
        assertEquals(File(downloaded.absolutePath).toURI().toString(), localMusic.sourceExtra["uri"])
        assertEquals("song-1", localMusic.sourceExtra["downloadMusicId"])
        assertEquals("kw", localMusic.sourceExtra["downloadSource"])
        assertEquals("320k", localMusic.sourceExtra["downloadQuality"])
        assertEquals("audio-cache/Song - Singer [kw-320k].mp3", localMusic.sourceExtra["downloadPath"])
        assertEquals("https://audio.example.test/cache.mp3", localMusic.sourceExtra["sourceUrl"])
        assertEquals("audio/mpeg", localMusic.sourceExtra["downloadMimeType"])
        assertEquals(bytes.size.toString(), localMusic.sourceExtra["downloadByteSize"])
        assertArrayEquals(bytes, File(downloaded.absolutePath).readBytes())
    }

    @Test
    fun keepsExistingDownloadedFileWhenSameSongIsManuallyDownloadedAgain() = runTest {
        val downloadRoot = temporaryFolder.newFolder("downloads")
        val existing = File(downloadRoot, "music/Song - Singer [kw-320k].mp3").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 1, 1))
        }
        val newBytes = byteArrayOf(2, 2, 2)
        val manager = manager(
            downloadRoot = downloadRoot,
            resolver = RecordingResolver(),
            requestedUrls = mutableListOf(),
            bytes = newBytes,
            mimeType = "audio/mpeg",
        )

        val downloaded = manager.downloadDirectMusic(
            music = song(),
            url = "https://audio.example.test/song.mp3",
            quality = Quality.K320,
        )

        assertEquals("music/Song - Singer [kw-320k] (2).mp3", downloaded.relativePath)
        assertArrayEquals(byteArrayOf(1, 1, 1), existing.readBytes())
        assertArrayEquals(newBytes, File(downloaded.absolutePath).readBytes())
    }

    @Test
    fun replacesExistingAudioCacheFileWhenRequested() = runTest {
        val downloadRoot = temporaryFolder.newFolder("downloads")
        val existing = File(downloadRoot, "audio-cache/Song - Singer [kw-320k].mp3").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 1, 1))
        }
        val newBytes = byteArrayOf(2, 2, 2)
        val manager = manager(
            downloadRoot = downloadRoot,
            resolver = RecordingResolver(),
            requestedUrls = mutableListOf(),
            bytes = newBytes,
            mimeType = "audio/mpeg",
        )

        val downloaded = manager.downloadDirectMusic(
            music = song(),
            url = "https://audio.example.test/cache.mp3",
            quality = Quality.K320,
            directoryName = MusicDownloadManager.audioCacheDirectoryName,
            replaceExisting = true,
        )

        assertEquals("audio-cache/Song - Singer [kw-320k].mp3", downloaded.relativePath)
        assertEquals(existing.absolutePath, downloaded.absolutePath)
        assertArrayEquals(newBytes, existing.readBytes())
    }

    @Test
    fun rejectsUnsupportedDirectDownloadUrlScheme() = runTest {
        val manager = manager(
            resolver = RecordingResolver(),
            requestedUrls = mutableListOf(),
            bytes = byteArrayOf(1),
        )

        val error = runCatching {
            manager.downloadDirectMusic(
                music = song(),
                url = "file:///sdcard/Music/song.mp3",
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("Download URL must use http or https", error?.message)
    }

    @Test
    fun rejectsUnsupportedResolvedDownloadUrlScheme() = runTest {
        val manager = manager(
            resolver = RecordingResolver(
                result = ResolvedMusicUrl(
                    music = song(),
                    url = "content://media/external/audio/media/42",
                    quality = Quality.K320,
                    fromCache = false,
                    toggled = false,
                ),
            ),
            requestedUrls = mutableListOf(),
            bytes = byteArrayOf(1),
        )

        val error = runCatching {
            manager.downloadResolvedMusic(song(), Quality.K320)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("Download URL must use http or https", error?.message)
    }

    @Test
    fun rejectsMusicLargerThanLimit() = runTest {
        val manager = manager(
            resolver = RecordingResolver(),
            requestedUrls = mutableListOf(),
            bytes = byteArrayOf(1, 2, 3, 4),
            mimeType = "audio/mpeg",
        )

        val error = runCatching {
            manager.downloadDirectMusic(
                music = song(),
                url = "https://audio.example.test/too-large.mp3",
                maxBytes = 2L,
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("Music file is too large: 4 bytes", error?.message)
    }

    @Test
    fun deletesDownloadedMusicFileInsideDownloadDirectory() = runTest {
        val downloadRoot = temporaryFolder.newFolder("downloads")
        val file = File(downloadRoot, "song.mp3").apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val manager = manager(
            downloadRoot = downloadRoot,
            resolver = RecordingResolver(),
            requestedUrls = mutableListOf(),
            bytes = byteArrayOf(1),
        )

        val deleted = manager.deleteDownloadedMusicFile(
            song().copy(
                id = file.absolutePath,
                source = SourceId("local"),
                sourceExtra = mapOf(
                    "uri" to file.toURI().toString(),
                    "downloadPath" to "music/song.mp3",
                ),
            ),
        )

        assertTrue(deleted)
        assertFalse(file.exists())
    }

    @Test
    fun doesNotDeleteLocalMusicOutsideDownloadDirectory() = runTest {
        val downloadRoot = temporaryFolder.newFolder("downloads")
        val externalFile = temporaryFolder.newFile("external.mp3").apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val manager = manager(
            downloadRoot = downloadRoot,
            resolver = RecordingResolver(),
            requestedUrls = mutableListOf(),
            bytes = byteArrayOf(1),
        )

        val deleted = manager.deleteDownloadedMusicFile(
            song().copy(
                id = externalFile.absolutePath,
                source = SourceId("local"),
                sourceExtra = mapOf(
                    "uri" to externalFile.toURI().toString(),
                    "downloadPath" to "music/external.mp3",
                ),
            ),
        )

        assertFalse(deleted)
        assertTrue(externalFile.exists())
    }

    private fun manager(
        resolver: MusicResolver,
        requestedUrls: MutableList<String>,
        bytes: ByteArray,
        mimeType: String = "audio/mpeg",
    ) = MusicDownloadManager(
        downloadRoot = temporaryFolder.newFolder(),
        resolver = resolver,
        client = client(requestedUrls, bytes, mimeType),
    )

    private fun manager(
        downloadRoot: File,
        resolver: MusicResolver,
        requestedUrls: MutableList<String>,
        bytes: ByteArray,
        mimeType: String = "audio/mpeg",
    ) = MusicDownloadManager(
        downloadRoot = downloadRoot,
        resolver = resolver,
        client = client(requestedUrls, bytes, mimeType),
    )

    private fun client(
        requestedUrls: MutableList<String>,
        bytes: ByteArray,
        mimeType: String,
    ) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            requestedUrls += request.url.toString()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(bytes.toResponseBody(mimeType.toMediaType()))
                .build()
        }
        .build()

    private fun song() = MusicItem(
        id = "song-1",
        source = SourceId("kw"),
        name = "Song",
        singers = listOf("Singer"),
        qualities = setOf(Quality.K320, Quality.FLAC),
        sourceExtra = mapOf("songmid" to "song-1"),
    )

    private class RecordingResolver(
        private val result: ResolvedMusicUrl? = null,
    ) : MusicResolver {
        var resolveCount = 0
        var lastMusic: MusicItem? = null
        var lastPreferredQuality: Quality? = null
        var lastRefresh: Boolean = false
        var lastAllowToggleSource: Boolean = false

        override suspend fun resolve(
            music: MusicItem,
            preferredQuality: Quality,
            refresh: Boolean,
            allowToggleSource: Boolean,
        ): ResolvedMusicUrl {
            resolveCount += 1
            lastMusic = music
            lastPreferredQuality = preferredQuality
            lastRefresh = refresh
            lastAllowToggleSource = allowToggleSource
            return result ?: error("Resolver should not be called")
        }
    }
}
