package com.lonnnnnng.musicplayer.resolver

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.SavedUserApi
import com.lonnnnnng.musicplayer.source.AlternateMusicCandidateProvider
import com.lonnnnnng.musicplayer.userapi.UserApiCapability
import com.lonnnnnng.musicplayer.userapi.UserApiLoadResult
import com.lonnnnnng.musicplayer.userapi.UserApiRequestPayload
import com.lonnnnnng.musicplayer.userapi.UserApiRuntime
import com.lonnnnnng.musicplayer.userapi.UserApiScript
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserApiMusicResolverTest {
    @Test
    fun buildsLxMusicUrlPayloadAndFallsBackToSupportedQuality() = runTest {
        val runtime = RecordingRuntime("https://example.test/song.mp3")
        val resolver = UserApiMusicResolver(
            runtime = runtime,
            capabilitiesProvider = {
                listOf(
                    UserApiCapability(
                        apiId = "test-api",
                        source = SourceId("kw"),
                        actions = setOf("musicUrl"),
                        qualities = setOf(Quality.K128, Quality.K320),
                    ),
                )
            },
        )

        val result = resolver.resolve(
            music = MusicItem(
                id = "12345",
                source = SourceId("kw"),
                name = "Song",
                singers = listOf("Singer"),
                albumName = "Album",
                qualities = setOf(Quality.K128, Quality.K320),
                sourceExtra = mapOf("hash" to "HASH123"),
            ),
            preferredQuality = Quality.FLAC,
        )

        assertEquals("https://example.test/song.mp3", result.url)
        assertEquals(Quality.K320, result.quality)
        assertEquals("kw", runtime.lastPayload?.source)
        assertEquals("musicUrl", runtime.lastPayload?.action)
        assertEquals("320k", runtime.lastPayload?.info?.type)
        assertEquals("HASH123", runtime.lastPayload?.info?.musicInfo?.hash)
        assertEquals("12345", runtime.lastPayload?.info?.musicInfo?.songmid)
    }

    @Test
    fun returnsCachedUrlUntilRefreshIsRequested() = runTest {
        val runtime = RecordingRuntime("https://example.test/first.mp3", "https://example.test/second.mp3")
        val resolver = buildResolver(runtime)
        val music = testMusic()

        val first = resolver.resolve(music, Quality.K320)
        val second = resolver.resolve(music, Quality.K320)
        val refreshed = resolver.resolve(music, Quality.K320, refresh = true)

        assertEquals("https://example.test/first.mp3", first.url)
        assertFalse(first.fromCache)
        assertEquals("https://example.test/first.mp3", second.url)
        assertTrue(second.fromCache)
        assertEquals("https://example.test/second.mp3", refreshed.url)
        assertFalse(refreshed.fromCache)
        assertEquals(2, runtime.requestCount)
    }

    @Test
    fun readsPersistedUrlCacheBeforeRequestingUserApi() = runTest {
        val runtime = RecordingRuntime("https://example.test/should-not-be-used.mp3")
        val cacheStore = RecordingCacheStore(
            cachedUrl = CachedMusicUrl(
                url = "https://cache.example.test/song.mp3",
                expireAt = 10_000L,
                resolverSourceId = "test-api",
            ),
        )
        val resolver = buildResolver(
            runtime = runtime,
            cacheStore = cacheStore,
            nowProvider = { 1_000L },
        )

        val result = resolver.resolve(testMusic(), Quality.K320)

        assertEquals("https://cache.example.test/song.mp3", result.url)
        assertTrue(result.fromCache)
        assertEquals(0, runtime.requestCount)
        assertEquals(testMusic(), cacheStore.lastGetMusic)
        assertEquals(Quality.K320, cacheStore.lastGetQuality)
        assertEquals("test-api", cacheStore.lastGetResolverSourceId)
        assertNull(cacheStore.lastPutUrl)
    }

    @Test
    fun storesResolvedUrlInPersistedCache() = runTest {
        val runtime = RecordingRuntime("https://example.test/network.mp3")
        val cacheStore = RecordingCacheStore()
        val resolver = buildResolver(
            runtime = runtime,
            cacheStore = cacheStore,
            cacheTtlMs = 1234L,
        )

        val result = resolver.resolve(testMusic(), Quality.K320)

        assertEquals("https://example.test/network.mp3", result.url)
        assertFalse(result.fromCache)
        assertEquals("https://example.test/network.mp3", cacheStore.lastPutUrl)
        assertEquals(Quality.K320, cacheStore.lastPutQuality)
        assertEquals("test-api", cacheStore.lastPutResolverSourceId)
        assertEquals(1234L, cacheStore.lastPutTtlMs)
    }

    @Test
    fun refreshSkipsPersistedCache() = runTest {
        val runtime = RecordingRuntime("https://example.test/refreshed.mp3")
        val cacheStore = RecordingCacheStore(
            cachedUrl = CachedMusicUrl(
                url = "https://cache.example.test/song.mp3",
                expireAt = 10_000L,
                resolverSourceId = "test-api",
            ),
        )
        val resolver = buildResolver(
            runtime = runtime,
            cacheStore = cacheStore,
            nowProvider = { 1_000L },
        )

        val result = resolver.resolve(testMusic(), Quality.K320, refresh = true)

        assertEquals("https://example.test/refreshed.mp3", result.url)
        assertFalse(result.fromCache)
        assertEquals(1, runtime.requestCount)
        assertNull(cacheStore.lastGetMusic)
        assertEquals("https://example.test/refreshed.mp3", cacheStore.lastPutUrl)
    }

    @Test
    fun invalidateRemovesMemoryAndPersistedUrlCache() = runTest {
        val runtime = RecordingRuntime(
            "https://example.test/first.mp3",
            "https://example.test/second.mp3",
        )
        val cacheStore = RecordingCacheStore()
        val resolver = buildResolver(
            runtime = runtime,
            cacheStore = cacheStore,
        )
        val music = testMusic()

        val first = resolver.resolve(music, Quality.K320)
        val cached = resolver.resolve(music, Quality.K320)
        resolver.invalidate(music, Quality.K320, first.url, first.resolverSourceId)
        val second = resolver.resolve(music, Quality.K320)

        assertEquals("https://example.test/first.mp3", first.url)
        assertTrue(cached.fromCache)
        assertEquals("https://example.test/second.mp3", second.url)
        assertFalse(second.fromCache)
        assertEquals(2, runtime.requestCount)
        assertEquals(music, cacheStore.lastDeleteMusic)
        assertEquals(Quality.K320, cacheStore.lastDeleteQuality)
        assertEquals("test-api", cacheStore.lastDeleteResolverSourceId)
        assertEquals("https://example.test/first.mp3", cacheStore.lastDeleteUrl)
    }

    @Test
    fun enabledResolverDoesNotReusePersistedCacheFromSkippedUserApi() = runTest {
        val fallbackRuntime = LoadingRecordingRuntime(
            loadResult = loadResult("api-two"),
            responses = arrayOf("https://example.test/from-api-two.mp3"),
        )
        val cacheStore = RecordingCacheStore(
            cachedUrl = CachedMusicUrl(
                url = "https://cache.example.test/from-api-one.mp3",
                expireAt = 10_000L,
                resolverSourceId = "api-one",
            ),
        )
        val resolver = EnabledUserApiMusicResolver(
            currentRuntime = LoadingRecordingRuntime(loadResult("api-one")),
            currentApiIdProvider = { "api-one" },
            currentCapabilitiesProvider = { loadResult("api-one").capabilities },
            enabledUserApisProvider = {
                listOf(
                    savedUserApi("api-one"),
                    savedUserApi("api-two"),
                )
            },
            runtimeFactory = { fallbackRuntime },
            urlCacheStore = cacheStore,
            skippedUserApiIdsProvider = { _, _ -> setOf("api-one") },
            maxRetries = 0,
            retryDelayMs = 0,
        )

        val result = resolver.resolve(testMusic(), Quality.K320)

        assertEquals("https://example.test/from-api-two.mp3", result.url)
        assertEquals("api-two", result.resolverSourceId)
        assertEquals("api-two", cacheStore.lastGetResolverSourceId)
        assertEquals("api-two", cacheStore.lastPutResolverSourceId)
    }

    @Test
    fun rejectsResolvedUrlsWithUnsupportedScheme() = runTest {
        val runtime = RecordingRuntime("file:///sdcard/song.mp3")
        val resolver = buildResolver(runtime)

        val error = runCatching {
            resolver.resolve(testMusic(), Quality.K320)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("Resolved URL must use http or https", error?.message)
    }

    @Test
    fun retriesFailedMusicUrlRequestOnce() = runTest {
        val runtime = RecordingRuntime(
            RuntimeException("temporary failure"),
            "https://example.test/retried.mp3",
        )
        val resolver = buildResolver(runtime, retryDelayMs = 0)

        val result = resolver.resolve(testMusic(), Quality.K320)

        assertEquals("https://example.test/retried.mp3", result.url)
        assertEquals(2, runtime.requestCount)
    }

    @Test
    fun cancellationStopsWithoutRetryingOrSwitchingSources() = runTest {
        val canceled = CancellationException("user switched track")
        val runtime = RecordingRuntime(canceled, "https://example.test/must-not-run.mp3")
        val error = runCatching {
            buildResolver(runtime, retryDelayMs = 0).resolve(testMusic(), Quality.K320, allowToggleSource = true)
        }.exceptionOrNull()
        assertTrue(error is CancellationException)
        assertEquals(canceled.message, error?.message)
        assertEquals(1, runtime.requestCount)
    }

    @Test
    fun retriesTimedOutMusicUrlRequestOnce() = runTest {
        val runtime = RecordingRuntime(
            DelayedResponse(
                delayMs = 10_000L,
                url = "https://example.test/too-slow.mp3",
            ),
            "https://example.test/retried-after-timeout.mp3",
        )
        val resolver = buildResolver(
            runtime = runtime,
            retryDelayMs = 0,
            requestTimeoutMs = 100L,
        )

        val result = resolver.resolve(testMusic(), Quality.K320)

        assertEquals("https://example.test/retried-after-timeout.mp3", result.url)
        assertEquals(2, runtime.requestCount)
    }

    @Test
    fun reportsTimedOutMusicUrlRequestWhenRetryBudgetIsExhausted() = runTest {
        val runtime = RecordingRuntime(
            DelayedResponse(
                delayMs = 10_000L,
                url = "https://example.test/too-slow.mp3",
            ),
        )
        val resolver = buildResolver(
            runtime = runtime,
            maxRetries = 0,
            requestTimeoutMs = 100L,
        )

        val error = runCatching {
            resolver.resolve(testMusic(), Quality.K320)
        }.exceptionOrNull()

        assertEquals("Music URL request timed out after 100ms", error?.message)
        assertEquals(1, runtime.requestCount)
    }

    @Test
    fun togglesToMatchingCandidateWhenPrimarySourceFails() = runTest {
        val original = testMusic()
        val toggledMusic = testMusic(source = "tx", id = "tx-12345")
        val runtime = RecordingRuntime(
            RuntimeException("kw source failed"),
            "https://tx.example.test/song.mp3",
        )
        val resolver = UserApiMusicResolver(
            runtime = runtime,
            capabilitiesProvider = {
                listOf(
                    UserApiCapability(
                        apiId = "test-api",
                        source = SourceId("kw"),
                        actions = setOf("musicUrl"),
                        qualities = setOf(Quality.K128, Quality.K320),
                    ),
                    UserApiCapability(
                        apiId = "test-api",
                        source = SourceId("tx"),
                        actions = setOf("musicUrl"),
                        qualities = setOf(Quality.K128, Quality.K320),
                    ),
                )
            },
            alternateMusicCandidateProvider = AlternateMusicCandidateProvider { _, targetSources ->
                assertEquals(listOf(SourceId("tx")), targetSources)
                listOf(
                    testMusic(source = "tx", id = "wrong-duration", durationMs = 250_000L),
                    toggledMusic,
                )
            },
            retryDelayMs = 0,
            maxRetries = 0,
        )

        val result = resolver.resolve(
            music = original,
            preferredQuality = Quality.K320,
            allowToggleSource = true,
        )

        assertEquals("https://tx.example.test/song.mp3", result.url)
        assertEquals(toggledMusic, result.music)
        assertEquals(Quality.K320, result.quality)
        assertFalse(result.fromCache)
        assertTrue(result.toggled)
        assertEquals(listOf("kw", "tx"), runtime.payloads.map { it.source })
    }

    @Test
    fun toggleSourceOnlyUsesEnabledContentSources() = runTest {
        val runtime = RecordingRuntime(RuntimeException("kw source failed"))
        var requestedTargets = emptyList<SourceId>()
        val resolver = UserApiMusicResolver(
            runtime = runtime,
            capabilitiesProvider = {
                listOf(
                    UserApiCapability(
                        apiId = "test-api",
                        source = SourceId("kw"),
                        actions = setOf("musicUrl"),
                        qualities = setOf(Quality.K128, Quality.K320),
                    ),
                    UserApiCapability(
                        apiId = "test-api",
                        source = SourceId("tx"),
                        actions = setOf("musicUrl"),
                        qualities = setOf(Quality.K128, Quality.K320),
                    ),
                    UserApiCapability(
                        apiId = "test-api",
                        source = SourceId("wy"),
                        actions = setOf("musicUrl"),
                        qualities = setOf(Quality.K128, Quality.K320),
                    ),
                )
            },
            alternateMusicCandidateProvider = AlternateMusicCandidateProvider { _, targetSources ->
                requestedTargets = targetSources
                emptyList()
            },
            toggleTargetSourcesProvider = { listOf(SourceId("wy")) },
            retryDelayMs = 0,
            maxRetries = 0,
        )

        val error = runCatching {
            resolver.resolve(
                music = testMusic(),
                preferredQuality = Quality.K320,
                allowToggleSource = true,
            )
        }.exceptionOrNull()

        assertEquals("kw source failed", error?.message)
        assertEquals(listOf(SourceId("wy")), requestedTargets)
    }

    @Test
    fun keepsPrimaryErrorWhenToggleSourceIsDisabled() = runTest {
        val runtime = RecordingRuntime(RuntimeException("kw source failed"))
        val resolver = buildResolver(runtime, retryDelayMs = 0, maxRetries = 0)

        val error = runCatching {
            resolver.resolve(
                music = testMusic(),
                preferredQuality = Quality.K320,
                allowToggleSource = false,
            )
        }.exceptionOrNull()

        assertEquals("kw source failed", error?.message)
        assertEquals(1, runtime.requestCount)
    }

    @Test
    fun enabledResolverFallsBackToNextEnabledUserApiWhenCurrentFails() = runTest {
        val currentRuntime = LoadingRecordingRuntime(
            loadResult = loadResult("api-one"),
            responses = arrayOf(RuntimeException("api one failed")),
        )
        val fallbackRuntime = LoadingRecordingRuntime(
            loadResult = loadResult("api-two"),
            responses = arrayOf("https://example.test/from-api-two.mp3"),
        )
        val resolver = EnabledUserApiMusicResolver(
            currentRuntime = currentRuntime,
            currentApiIdProvider = { "api-one" },
            currentCapabilitiesProvider = { loadResult("api-one").capabilities },
            enabledUserApisProvider = {
                listOf(
                    savedUserApi("api-one"),
                    savedUserApi("api-two"),
                )
            },
            runtimeFactory = { fallbackRuntime },
            maxRetries = 0,
            retryDelayMs = 0,
        )

        val result = resolver.resolve(testMusic(), Quality.K320)

        assertEquals("https://example.test/from-api-two.mp3", result.url)
        assertEquals("api-two", result.resolverSourceId)
        assertEquals(listOf("kw"), currentRuntime.payloads.map { it.source })
        assertEquals(listOf("api-two"), fallbackRuntime.loadedScriptIds)
        assertEquals(listOf("kw"), fallbackRuntime.payloads.map { it.source })
        assertTrue(fallbackRuntime.destroyed)
    }

    @Test
    fun enabledResolverSkipsTemporarilyFailedUserApi() = runTest {
        val currentRuntime = LoadingRecordingRuntime(
            loadResult = loadResult("api-one"),
            responses = arrayOf("https://example.test/from-api-one.mp3"),
        )
        val fallbackRuntime = LoadingRecordingRuntime(
            loadResult = loadResult("api-two"),
            responses = arrayOf("https://example.test/from-api-two.mp3"),
        )
        val resolver = EnabledUserApiMusicResolver(
            currentRuntime = currentRuntime,
            currentApiIdProvider = { "api-one" },
            currentCapabilitiesProvider = { loadResult("api-one").capabilities },
            enabledUserApisProvider = {
                listOf(
                    savedUserApi("api-one"),
                    savedUserApi("api-two"),
                )
            },
            runtimeFactory = { fallbackRuntime },
            skippedUserApiIdsProvider = { _, _ -> setOf("api-one") },
            maxRetries = 0,
            retryDelayMs = 0,
        )

        val result = resolver.resolve(testMusic(), Quality.K320)

        assertEquals("https://example.test/from-api-two.mp3", result.url)
        assertEquals("api-two", result.resolverSourceId)
        assertTrue(currentRuntime.payloads.isEmpty())
        assertEquals(listOf("api-two"), fallbackRuntime.loadedScriptIds)
        assertEquals(listOf("kw"), fallbackRuntime.payloads.map { it.source })
    }

    @Test
    fun enabledResolverSkipsApisThatDoNotSupportRequestedSource() = runTest {
        val fallbackRuntime = LoadingRecordingRuntime(
            loadResult = loadResult("api-two"),
            responses = arrayOf("https://example.test/supported.mp3"),
        )
        val resolver = EnabledUserApiMusicResolver(
            currentRuntime = LoadingRecordingRuntime(loadResult("api-current")),
            currentApiIdProvider = { null },
            currentCapabilitiesProvider = { emptyList() },
            enabledUserApisProvider = {
                listOf(
                    savedUserApi("unsupported-api", source = "tx"),
                    savedUserApi("api-two"),
                )
            },
            runtimeFactory = { fallbackRuntime },
            maxRetries = 0,
            retryDelayMs = 0,
        )

        val result = resolver.resolve(testMusic(), Quality.K320, allowToggleSource = false)

        assertEquals("https://example.test/supported.mp3", result.url)
        assertEquals(listOf("api-two"), fallbackRuntime.loadedScriptIds)
    }

    private fun buildResolver(
        runtime: RecordingRuntime,
        retryDelayMs: Long = 0,
        cacheStore: MusicUrlCacheStore? = null,
        cacheTtlMs: Long = 30 * 60 * 1000L,
        nowProvider: () -> Long = { System.currentTimeMillis() },
        maxRetries: Int = 1,
        requestTimeoutMs: Long = 15_000L,
    ) = UserApiMusicResolver(
        runtime = runtime,
        capabilitiesProvider = {
            listOf(
                UserApiCapability(
                    apiId = "test-api",
                    source = SourceId("kw"),
                    actions = setOf("musicUrl"),
                    qualities = setOf(Quality.K128, Quality.K320),
                ),
            )
        },
        urlCacheStore = cacheStore,
        nowProvider = nowProvider,
        cacheTtlMs = cacheTtlMs,
        maxRetries = maxRetries,
        retryDelayMs = retryDelayMs,
        requestTimeoutMs = requestTimeoutMs,
    )

    private fun testMusic(
        source: String = "kw",
        id: String = "12345",
        durationMs: Long? = 180_000L,
    ) = MusicItem(
        id = id,
        source = SourceId(source),
        name = "Song",
        singers = listOf("Singer"),
        durationMs = durationMs,
        qualities = setOf(Quality.K128, Quality.K320),
        sourceExtra = mapOf("songmid" to id),
    )

    private fun loadResult(
        apiId: String,
        source: String = "kw",
        qualities: Set<Quality> = setOf(Quality.K128, Quality.K320),
    ): UserApiLoadResult {
        return UserApiLoadResult(
            script = userApiScript(apiId),
            capabilities = listOf(
                UserApiCapability(
                    apiId = apiId,
                    source = SourceId(source),
                    actions = setOf("musicUrl"),
                    qualities = qualities,
                ),
            ),
        )
    }

    private fun savedUserApi(
        apiId: String,
        source: String = "kw",
        qualities: Set<Quality> = setOf(Quality.K128, Quality.K320),
    ): SavedUserApi {
        val result = loadResult(apiId, source, qualities)
        return SavedUserApi(
            script = result.script,
            capabilities = result.capabilities,
        )
    }

    private fun userApiScript(apiId: String): UserApiScript {
        return UserApiScript(
            id = apiId,
            name = "API $apiId",
            description = "Test user api",
            rawScript = "",
        )
    }

    private class RecordingRuntime(vararg responses: Any) : UserApiRuntime {
        private val responses = ArrayDeque(responses.toList())
        var lastPayload: UserApiRequestPayload? = null
        val payloads = mutableListOf<UserApiRequestPayload>()
        var requestCount: Int = 0

        override suspend fun load(script: UserApiScript) = error("Not needed")

        override suspend fun requestMusicUrl(payload: UserApiRequestPayload): String {
            lastPayload = payload
            payloads += payload
            requestCount += 1
            return when (val response = responses.removeFirst()) {
                is String -> response
                is DelayedResponse -> {
                    delay(response.delayMs)
                    response.url
                }
                is Throwable -> throw response
                else -> error("Unsupported response: $response")
            }
        }

        override fun destroy() = Unit
    }

    private class LoadingRecordingRuntime(
        private val loadResult: UserApiLoadResult,
        responses: Array<Any> = emptyArray(),
    ) : UserApiRuntime {
        private val responses = ArrayDeque(responses.toList())
        val loadedScriptIds = mutableListOf<String>()
        val payloads = mutableListOf<UserApiRequestPayload>()
        var destroyed = false

        override suspend fun load(script: UserApiScript): UserApiLoadResult {
            loadedScriptIds += script.id
            return loadResult.copy(script = script)
        }

        override suspend fun requestMusicUrl(payload: UserApiRequestPayload): String {
            payloads += payload
            return when (val response = responses.removeFirst()) {
                is String -> response
                is Throwable -> throw response
                else -> error("Unsupported response: $response")
            }
        }

        override fun destroy() {
            destroyed = true
        }
    }

    private data class DelayedResponse(
        val delayMs: Long,
        val url: String,
    )

    private class RecordingCacheStore(
        private val cachedUrl: CachedMusicUrl? = null,
    ) : MusicUrlCacheStore {
        var lastGetMusic: MusicItem? = null
        var lastGetQuality: Quality? = null
        var lastGetResolverSourceId: String? = null
        var lastPutMusic: MusicItem? = null
        var lastPutQuality: Quality? = null
        var lastPutResolverSourceId: String? = null
        var lastPutUrl: String? = null
        var lastPutTtlMs: Long? = null
        var lastDeleteMusic: MusicItem? = null
        var lastDeleteQuality: Quality? = null
        var lastDeleteResolverSourceId: String? = null
        var lastDeleteUrl: String? = null

        override suspend fun getCachedUrl(
            music: MusicItem,
            quality: Quality,
            resolverSourceId: String,
        ): CachedMusicUrl? {
            lastGetMusic = music
            lastGetQuality = quality
            lastGetResolverSourceId = resolverSourceId
            return cachedUrl?.takeIf { it.resolverSourceId == resolverSourceId }
        }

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

        override suspend fun deleteCachedUrl(
            music: MusicItem,
            quality: Quality,
            resolverSourceId: String?,
            url: String,
        ): Int {
            lastDeleteMusic = music
            lastDeleteQuality = quality
            lastDeleteResolverSourceId = resolverSourceId
            lastDeleteUrl = url
            return 1
        }
    }
}
