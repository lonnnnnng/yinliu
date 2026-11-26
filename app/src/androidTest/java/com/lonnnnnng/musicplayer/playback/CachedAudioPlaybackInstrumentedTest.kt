package com.lonnnnnng.musicplayer.playback

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.ResolvedMusicUrl
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.MusicLibraryRepository
import com.lonnnnnng.musicplayer.persistence.db.AppDatabase
import com.lonnnnnng.musicplayer.resolver.MusicResolver
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CachedAudioPlaybackInstrumentedTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: MusicLibraryRepository
    private lateinit var cacheRoot: File
    private var now: Long = 1_000L

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MusicLibraryRepository(database) { now }
        cacheRoot = File(context.cacheDir, "offline-cache-${System.nanoTime()}").apply {
            mkdirs()
        }
    }

    @After
    fun tearDown() {
        database.close()
        cacheRoot.deleteRecursively()
    }

    @Test
    fun playsCachedAudioFileWhenResolverFailsOnDevice() = runTest {
        val music = song("offline")
        val cachedFile = File(cacheRoot, "offline.mp3").apply {
            writeBytes(byteArrayOf(0x49, 0x44, 0x33, 0x04))
        }
        repository.cacheAudio(
            music = music,
            quality = Quality.K320,
            localPath = cachedFile.absolutePath,
            sourceUrl = "https://media.example.test/offline.mp3",
            mimeType = "audio/mpeg",
            byteSize = cachedFile.length(),
        )
        now += 1_000L

        val cachedPlayback = CachedAudioPlayback(repository)
        val player = RecordingPlayerEngine()
        val controller = PlaybackController(
            resolver = FailingResolver,
            player = player,
            recordPlay = { playedMusic, quality ->
                repository.recordPlay(playedMusic, quality)
            },
            requestIdProvider = { "offline-request" },
        )

        val result = controller.resolveAndPlay(
            music = music,
            preferredQuality = Quality.K320,
            fallbackProvider = {
                cachedPlayback.fallback(music, Quality.K320)
            },
        )

        assertTrue(result is PlaybackRequestResult.Played)
        val played = (result as PlaybackRequestResult.Played)
        assertTrue(played.resolved.fromCache)
        assertEquals(SourceId("local"), played.resolved.music.source)
        assertEquals(cachedFile.absolutePath, played.resolved.music.id)
        assertEquals(cachedFile.toURI().toString(), played.resolved.url)
        assertEquals(
            listOf(
                RecordedPlayback(
                    url = cachedFile.toURI().toString(),
                    metadata = PlaybackMetadata(title = "Song offline", artist = "Singer"),
                ),
            ),
            player.played,
        )
        assertEquals(
            PlaybackUiState.Playing(
                music = played.resolved.music,
                quality = Quality.K320,
                fromCache = true,
                displayMusic = music,
            ),
            controller.state.value,
        )
        assertNotNull(repository.getCachedAudio(music, Quality.K320))
    }

    private fun song(id: String) = MusicItem(
        id = id,
        source = SourceId("kw"),
        name = "Song $id",
        singers = listOf("Singer"),
        qualities = setOf(Quality.K320),
        sourceExtra = mapOf("songmid" to id),
    )

    private object FailingResolver : MusicResolver {
        override suspend fun resolve(
            music: MusicItem,
            preferredQuality: Quality,
            refresh: Boolean,
            allowToggleSource: Boolean,
        ): ResolvedMusicUrl {
            error("network unavailable")
        }
    }
}

private data class RecordedPlayback(
    val url: String,
    val metadata: PlaybackMetadata,
    val startPositionMs: Long = 0,
)

private class RecordingPlayerEngine : PlayerEngine {
    override val state = MutableStateFlow(PlayerState())
    val played = mutableListOf<RecordedPlayback>()

    override fun playUrl(
        url: String,
        metadata: PlaybackMetadata,
        startPositionMs: Long,
    ) {
        played += RecordedPlayback(url, metadata, startPositionMs)
        state.value = state.value.copy(
            isPlaying = true,
            isBuffering = false,
            currentUrl = url,
            currentPositionMs = startPositionMs,
            message = "Playing",
        )
    }

    override fun play() {
        state.value = state.value.copy(isPlaying = true, message = "Playing")
    }

    override fun pause() {
        state.value = state.value.copy(isPlaying = false, message = "Paused")
    }

    override fun stop() {
        state.value = state.value.copy(isPlaying = false, message = "Stopped")
    }

    override fun seekTo(positionMs: Long) {
        state.value = state.value.copy(currentPositionMs = positionMs.coerceAtLeast(0))
    }

    override fun release() = Unit
}
