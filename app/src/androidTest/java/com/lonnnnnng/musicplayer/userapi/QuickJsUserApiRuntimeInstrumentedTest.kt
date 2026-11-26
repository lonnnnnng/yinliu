package com.lonnnnnng.musicplayer.userapi

import android.content.res.AssetManager
import androidx.test.platform.app.InstrumentationRegistry
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.playback.PlaybackController
import com.lonnnnnng.musicplayer.playback.PlaybackMetadata
import com.lonnnnnng.musicplayer.playback.PlaybackRequestResult
import com.lonnnnnng.musicplayer.playback.PlaybackUiState
import com.lonnnnnng.musicplayer.playback.PlayerEngine
import com.lonnnnnng.musicplayer.playback.PlayerState
import com.lonnnnnng.musicplayer.resolver.CachedMusicUrl
import com.lonnnnnng.musicplayer.resolver.MusicUrlCacheStore
import com.lonnnnnng.musicplayer.resolver.UserApiMusicResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickJsUserApiRuntimeInstrumentedTest {
    @Test
    fun releaseAssetsDoNotBundleUserApiSources() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(
            "Main APK should not contain bundled_sources assets",
            context.assets.list("bundled_sources").orEmpty().isEmpty(),
        )
        assertFalse(
            "Main APK should not contain legacy huibq-latest.js asset",
            context.assets.list("").orEmpty().contains("huibq-latest.js"),
        )
    }

    @Test
    fun loadsRealLxMusicSourceScriptOnAndroidQuickJs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().context
        val scriptText = context.assets.readTextAsset("fixtures/huibq.js")

        val script = UserApiParser.parse(scriptText)
        val runtime = QuickJsUserApiRuntime()
        try {
            val result = runtime.load(script)
            val sources = result.capabilities.map { it.source.value }.toSet()
            assertTrue("Expected kw capability, got $sources", "kw" in sources)
            assertTrue("Expected tx capability, got $sources", "tx" in sources)
            assertTrue(result.capabilities.any { capability ->
                capability.actions.contains("musicUrl") && capability.qualities.isNotEmpty()
            })
        } finally {
            runtime.destroy()
        }
    }

    @Test
    fun resolvesMusicUrlThroughRealLxMusicSourceScriptOnAndroidQuickJs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().context
        val scriptText = context.assets.readTextAsset("fixtures/huibq.js")

        val requestedUrls = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requestedUrls += request.url.toString()
                assertEquals("test-request-key", request.header("X-Request-Key"))
                assertEquals("/url/kw/12345/320k", request.url.encodedPath)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"code":0,"url":"https://media.example.test/song-12345.mp3"}"""
                            .toResponseBody("application/json".toMediaType()),
                    )
                    .build()
            }
            .build()

        val runtime = QuickJsUserApiRuntime(client)
        try {
            runtime.load(UserApiParser.parse(scriptText))
            val url = runtime.requestMusicUrl(
                UserApiRequestPayload(
                    source = "kw",
                    action = "musicUrl",
                    info = UserApiRequestInfo(
                        type = "320k",
                        musicInfo = UserApiMusicInfo(
                            name = "Test Song",
                            singer = "Test Singer",
                            source = "kw",
                            songmid = "12345",
                        ),
                    ),
                ),
            )

            assertEquals("https://media.example.test/song-12345.mp3", url)
            assertTrue(requestedUrls.single().contains("lxmusicapi.onrender.com/url/kw/12345/320k"))
        } finally {
            runtime.destroy()
        }
    }

    @Test
    fun resolvesMusicUrlThroughRealJuheCandidateScriptOnAndroidQuickJs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().context
        val scriptText = context.assets.readTextAsset("fixtures/juhe.js")

        val requestedPaths = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requestedPaths += "${request.method} ${request.url.encodedPath}"
                assertEquals("api.music.lerd.dpdns.org", request.url.host)
                val body = when (request.url.encodedPath) {
                    "/init.conf" -> {
                        assertEquals("GET", request.method)
                        """
                            {
                              "code": 200,
                              "data": {
                                "update": { "version": "0" },
                                "init": {
                                  "status": true,
                                  "sources": {
                                    "kw": {
                                      "type": "music",
                                      "actions": ["musicUrl"],
                                      "qualitys": ["128k", "320k", "flac", "flac24bit"]
                                    }
                                  }
                                }
                              }
                            }
                        """.trimIndent()
                    }
                    "/kw" -> {
                        assertEquals("POST", request.method)
                        assertEquals("application/json", request.header("Content-Type"))
                        """{"code":200,"data":{"url":"https://media.example.test/juhe-123.flac"}}"""
                    }
                    else -> error("Unexpected juhe request: ${request.method} ${request.url}")
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val runtime = QuickJsUserApiRuntime(client)
        try {
            val loadResult = runtime.load(UserApiParser.parse(scriptText).copy(id = "candidate_juhe"))
            assertTrue(loadResult.capabilities.any { capability ->
                capability.source.value == "kw" &&
                    "musicUrl" in capability.actions &&
                    Quality.K320 in capability.qualities
            })

            val url = runtime.requestMusicUrl(
                UserApiRequestPayload(
                    source = "kw",
                    action = "musicUrl",
                    info = UserApiRequestInfo(
                        type = "320k",
                        musicInfo = UserApiMusicInfo(
                            name = "Juhe Song",
                            singer = "Juhe Singer",
                            source = "kw",
                            songmid = "juhe-123",
                        ),
                    ),
                ),
            )

            assertEquals("https://media.example.test/juhe-123.flac", url)
            assertEquals(listOf("GET /init.conf", "POST /kw"), requestedPaths)
        } finally {
            runtime.destroy()
        }
    }

    @Test
    fun resolvesMusicUrlThroughResolverWithRealLxMusicSourceScriptOnAndroidQuickJs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().context
        val scriptText = context.assets.readTextAsset("fixtures/huibq.js")

        val requestedUrls = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requestedUrls += request.url.toString()
                assertEquals("GET", request.method)
                assertEquals("test-request-key", request.header("X-Request-Key"))
                assertEquals("/url/kw/resolver-123/320k", request.url.encodedPath)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"code":0,"url":"https://media.example.test/resolver-123.mp3"}"""
                            .toResponseBody("application/json".toMediaType()),
                    )
                    .build()
            }
            .build()

        val runtime = QuickJsUserApiRuntime(client)
        val cacheStore = RecordingMusicUrlCacheStore()
        try {
            val loadResult = runtime.load(UserApiParser.parse(scriptText))
            val resolver = UserApiMusicResolver(
                runtime = runtime,
                capabilitiesProvider = { loadResult.capabilities },
                urlCacheStore = cacheStore,
                cacheTtlMs = 60_000L,
                maxRetries = 0,
            )
            val music = MusicItem(
                id = "resolver-123",
                source = SourceId("kw"),
                name = "Resolver Song",
                singers = listOf("Resolver Singer"),
                qualities = setOf(Quality.K128, Quality.K320),
                sourceExtra = mapOf("songmid" to "resolver-123"),
            )

            val resolved = resolver.resolve(music, Quality.K320)

            assertEquals("https://media.example.test/resolver-123.mp3", resolved.url)
            assertEquals(music, resolved.music)
            assertEquals(Quality.K320, resolved.quality)
            assertEquals(false, resolved.fromCache)
            assertEquals(false, resolved.toggled)
            assertEquals(1, requestedUrls.size)
            assertTrue(requestedUrls.single().contains("lxmusicapi.onrender.com/url/kw/resolver-123/320k"))
            assertEquals(music, cacheStore.lastPutMusic)
            assertEquals(Quality.K320, cacheStore.lastPutQuality)
            assertEquals("https://media.example.test/resolver-123.mp3", cacheStore.lastPutUrl)
            assertEquals(60_000L, cacheStore.lastPutTtlMs)
        } finally {
            runtime.destroy()
        }
    }

    @Test
    fun resolvesAndPlaysThroughControllerWithRealLxMusicSourceScriptOnAndroidQuickJs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().context
        val scriptText = context.assets.readTextAsset("fixtures/huibq.js")

        val requestedUrls = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requestedUrls += request.url.toString()
                assertEquals("test-request-key", request.header("X-Request-Key"))
                assertEquals("/url/kw/playback-123/320k", request.url.encodedPath)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"code":0,"url":"https://media.example.test/playback-123.mp3"}"""
                            .toResponseBody("application/json".toMediaType()),
                    )
                    .build()
            }
            .build()

        val runtime = QuickJsUserApiRuntime(client)
        val player = RecordingPlayerEngine()
        val recordedPlays = mutableListOf<Pair<MusicItem, Quality>>()
        try {
            val loadResult = runtime.load(UserApiParser.parse(scriptText))
            val resolver = UserApiMusicResolver(
                runtime = runtime,
                capabilitiesProvider = { loadResult.capabilities },
                maxRetries = 0,
            )
            val controller = PlaybackController(
                resolver = resolver,
                player = player,
                recordPlay = { music, quality -> recordedPlays += music to quality },
                requestIdProvider = { "playback-request" },
            )
            val music = MusicItem(
                id = "playback-123",
                source = SourceId("kw"),
                name = "Playback Song",
                singers = listOf("Playback Singer"),
                albumName = "Playback Album",
                artworkUrl = "https://image.example.test/playback.jpg",
                qualities = setOf(Quality.K128, Quality.K320),
                sourceExtra = mapOf("songmid" to "playback-123"),
            )

            val result = controller.resolveAndPlay(music, Quality.K320)

            assertTrue(result is PlaybackRequestResult.Played)
            val played = result as PlaybackRequestResult.Played
            assertEquals("https://media.example.test/playback-123.mp3", played.resolved.url)
            assertEquals(1, requestedUrls.size)
            assertTrue(requestedUrls.single().contains("lxmusicapi.onrender.com/url/kw/playback-123/320k"))
            assertEquals(listOf(music to Quality.K320), recordedPlays)
            assertEquals(
                listOf(
                    RecordedPlayback(
                        url = "https://media.example.test/playback-123.mp3",
                        metadata = PlaybackMetadata(
                            title = "Playback Song",
                            artist = "Playback Singer",
                            albumTitle = "Playback Album",
                            artworkUri = "https://image.example.test/playback.jpg",
                        ),
                    ),
                ),
                player.played,
            )
            assertEquals(
                PlaybackUiState.Playing(
                    music = music,
                    quality = Quality.K320,
                    fromCache = false,
                    resolverSourceId = loadResult.script.id,
                ),
                controller.state.value,
            )
        } finally {
            runtime.destroy()
        }
    }

    private fun AssetManager.readTextAsset(path: String): String {
        return open(path).bufferedReader().use { it.readText() }
    }

    private class RecordingMusicUrlCacheStore : MusicUrlCacheStore {
        var lastPutMusic: MusicItem? = null
        var lastPutQuality: Quality? = null
        var lastPutResolverSourceId: String? = null
        var lastPutUrl: String? = null
        var lastPutTtlMs: Long? = null

        override suspend fun getCachedUrl(
            music: MusicItem,
            quality: Quality,
            resolverSourceId: String,
        ): CachedMusicUrl? = null

        override suspend fun putCachedUrl(
            music: MusicItem,
            quality: Quality,
            resolverSourceId: String,
            url: String,
            ttlMs: Long,
        ) {
            lastPutMusic = music
            lastPutQuality = quality
            lastPutResolverSourceId = resolverSourceId
            lastPutUrl = url
            lastPutTtlMs = ttlMs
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
            state.value = PlayerState(
                isPlaying = true,
                currentUrl = url,
                currentPositionMs = startPositionMs,
                message = "Playing",
            )
        }

        override fun play() = Unit

        override fun pause() = Unit

        override fun stop() = Unit

        override fun seekTo(positionMs: Long) = Unit

        override fun release() = Unit
    }

}
