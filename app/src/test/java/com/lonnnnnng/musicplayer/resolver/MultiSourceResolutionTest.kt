package com.lonnnnnng.musicplayer.resolver

import com.lonnnnnng.musicplayer.model.*
import com.lonnnnnng.musicplayer.persistence.SavedUserApi
import com.lonnnnnng.musicplayer.playback.*
import com.lonnnnnng.musicplayer.source.AlternateMusicCandidateProvider
import com.lonnnnnng.musicplayer.userapi.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MultiSourceResolutionTest {
    private fun music(source: String = "kw") = MusicItem("song-$source", SourceId(source), "Song", listOf("Singer"),
        durationMs = 180_000, qualities = setOf(Quality.K320, Quality.K128))
    private fun api(id: String, sources: List<String> = listOf("kw", "tx"), quality: Quality = Quality.K320) =
        SavedUserApi(UserApiScript(id, id, "", rawScript = ""), sources.map { UserApiCapability(id, SourceId(it), setOf("musicUrl"), setOf(quality)) })
    private class Runtime(val api: SavedUserApi, val action: suspend (UserApiRequestPayload) -> String,
        val onLoad: suspend () -> Unit = {}) : UserApiRuntime {
        var destroyed = false
        var ready = true
        override val isReadyForRequests get() = ready
        override suspend fun load(script: UserApiScript): UserApiLoadResult {
            onLoad(); ready = true; return UserApiLoadResult(script, api.capabilities)
        }
        override suspend fun requestMusicUrl(payload: UserApiRequestPayload) = action(payload)
        override fun destroy() { destroyed = true; ready = false }
    }
    private fun resolver(apis: List<SavedUserApi>, current: Runtime, factory: () -> UserApiRuntime,
        provider: AlternateMusicCandidateProvider? = null, totalMs: Long = 60_000, attemptMs: Long = 15_000,
        skipped: (MusicItem, Quality) -> Set<String> = { _, _ -> emptySet() }) = EnabledUserApiMusicResolver(
        currentRuntime = current, currentApiIdProvider = { current.api.script.id },
        currentCapabilitiesProvider = { current.api.capabilities }, enabledUserApisProvider = { apis },
        runtimeFactory = factory, alternateMusicCandidateProvider = provider, maxRetries = 0,
        skippedUserApiIdsProvider = skipped, totalTimeoutMs = totalMs, sourceAttemptTimeoutMs = attemptMs)

    @Test fun originalVisitsCurrentFirstThenOtherApisBeforeAnyCandidateSearch() = runTest {
        val events = mutableListOf<String>()
        val a = api("a"); val b = api("b")
        val current = Runtime(a, { events += "a/${it.source}"; error("failed") })
        val backup = Runtime(b, { events += "b/${it.source}"; "https://test/b" })
        val result = resolver(listOf(b, a), current, { backup }, AlternateMusicCandidateProvider { _, _ ->
            events += "search"; listOf(music("tx"))
        }).resolve(music(), Quality.K320, allowToggleSource = true)
        assertEquals(listOf("a/kw", "b/kw"), events)
        assertEquals("b", result.resolverSourceId)
        assertFalse(result.toggled)
        assertTrue(backup.destroyed)
    }

    @Test fun configuredRequestsPerSourceIncludesTheFirstRequest() = runTest {
        val a = api("a")
        var requests = 0
        val current = Runtime(a, {
            requests++
            if (requests < 3) error("temporary failure") else "https://test/configured-retry"
        })
        val resolver = EnabledUserApiMusicResolver(
            currentRuntime = current,
            currentApiIdProvider = { "a" },
            currentCapabilitiesProvider = { a.capabilities },
            enabledUserApisProvider = { listOf(a) },
            settingsProvider = {
                MusicResolveSettings(requestsPerSource = 3, retryDelayMilliseconds = 0)
            },
        )

        val result = resolver.resolve(music(), Quality.K320)

        assertEquals("https://test/configured-retry", result.url)
        assertEquals(3, requests)
    }

    @Test fun configuredSourceTimeoutStopsAStalledSource() = runTest {
        val a = api("a")
        val resolver = EnabledUserApiMusicResolver(
            currentRuntime = Runtime(a, { delay(6_000); "https://test/too-late" }),
            currentApiIdProvider = { "a" },
            currentCapabilitiesProvider = { a.capabilities },
            enabledUserApisProvider = { listOf(a) },
            settingsProvider = {
                MusicResolveSettings(sourceTimeoutSeconds = 3, totalBudgetSeconds = 10)
            },
        )

        val error = runCatching { resolver.resolve(music(), Quality.K320) }.exceptionOrNull()

        assertTrue(error != null)
        assertEquals(3_000L, testScheduler.currentTime)
    }

    @Test fun requestTimeoutCanRetryWithinLongerSourceBudget() = runTest {
        val a = api("a")
        var calls = 0
        val current = Runtime(a, {
            calls++
            if (calls == 1) awaitCancellation()
            "https://test/request-retry"
        })
        val resolver = EnabledUserApiMusicResolver(current, { "a" }, { a.capabilities }, { listOf(a) },
            settingsProvider = { MusicResolveSettings(requestTimeoutSeconds = 1, sourceTimeoutSeconds = 5,
                requestsPerSource = 2, retryDelayMilliseconds = 250) })
        assertEquals("https://test/request-retry", resolver.resolve(music(), Quality.K320).url)
        assertEquals(2, calls)
        assertEquals(1_250L, testScheduler.currentTime)
    }

    @Test fun disablingCrossPlatformPreventsCandidateSearch() = runTest {
        val a = api("a")
        var searched = false
        val resolver = EnabledUserApiMusicResolver(Runtime(a, { error("no original") }),
            { "a" }, { a.capabilities }, { listOf(a) },
            alternateMusicCandidateProvider = AlternateMusicCandidateProvider { _, _ ->
                searched = true
                listOf(music("tx"))
            }, settingsProvider = { MusicResolveSettings(allowCrossPlatform = false, requestsPerSource = 1) })
        assertTrue(runCatching { resolver.resolve(music(), Quality.K320, allowToggleSource = true) }.isFailure)
        assertFalse(searched)
    }

    @Test fun configuredAlternateCandidateLimitCapsCrossPlatformRotation() = runTest {
        val a = api("a")
        val attemptedSources = mutableListOf<String>()
        val resolver = EnabledUserApiMusicResolver(
            currentRuntime = Runtime(a, { attemptedSources += it.source; error("failed") }),
            currentApiIdProvider = { "a" },
            currentCapabilitiesProvider = { a.capabilities },
            enabledUserApisProvider = { listOf(a) },
            alternateMusicCandidateProvider = AlternateMusicCandidateProvider { _, _ ->
                (1..4).map { index -> music("tx").copy(id = "candidate-$index") }
            },
            toggleTargetSourcesProvider = { listOf(SourceId("tx")) },
            settingsProvider = {
                MusicResolveSettings(requestsPerSource = 1, maxAlternateCandidates = 2, retryDelayMilliseconds = 0)
            },
        )

        runCatching { resolver.resolve(music(), Quality.K320, allowToggleSource = true) }

        assertEquals(listOf("kw", "tx", "tx"), attemptedSources)
    }

    @Test fun candidatesOnlyAfterAllOriginalApisAndVisitEverySupportingApi() = runTest {
        val events = mutableListOf<String>()
        val a = api("a"); val b = api("b")
        val current = Runtime(a, { events += "a/${it.source}"; error("failed") })
        val result = resolver(listOf(a,b), current, { Runtime(b, {
            events += "b/${it.source}"; if (it.source == "kw") error("failed") else "https://test/candidate"
        }) }, AlternateMusicCandidateProvider { _, _ -> events += "search"; listOf(music("tx"),music("tx")) })
            .resolve(music(), Quality.K320, allowToggleSource = true)
        assertEquals(listOf("a/kw","b/kw","search","a/tx","b/tx"), events)
        assertTrue(result.toggled)
        assertEquals("tx", result.music.source.value)
    }

    @Test fun loadTimeoutContinuesToNextApiAndCleansRuntime() = runTest {
        val a = api("a",listOf("tx")); val b = api("b"); val c = api("c")
        val stalled = Runtime(b, { error("not reached") }, { awaitCancellation() })
        val good = Runtime(c, { "https://test/c" })
        val runtimes = ArrayDeque(listOf(stalled,good))
        val result = resolver(listOf(a,b,c), Runtime(a,{error("unsupported")}), { runtimes.removeFirst() }, attemptMs = 100)
            .resolve(music(),Quality.K320)
        assertEquals("c",result.resolverSourceId)
        assertEquals(100L,testScheduler.currentTime)
        assertTrue(stalled.destroyed)
        assertTrue(good.destroyed)
    }

    @Test fun totalDeadlineIncludesCandidateSearchAndDoesNotResetForEachPhase() = runTest {
        var searchCancelled = false
        val a = api("a")
        val r = resolver(listOf(a), Runtime(a,{ delay(70); error("failure") }), { error("no backup") },
            AlternateMusicCandidateProvider { _, _ -> try { awaitCancellation() } finally { searchCancelled = true } },
            totalMs = 100)
        assertTrue(runCatching { r.resolve(music(), Quality.K320, allowToggleSource = true) }.exceptionOrNull() is MusicResolveTimeoutException)
        assertEquals(100L,testScheduler.currentTime)
        assertTrue(searchCancelled)
    }

    @Test fun configuredTotalBudgetBoundsEverySourceAndSearchPhase() = runTest {
        val a = api("a")
        val resolver = EnabledUserApiMusicResolver(
            currentRuntime = Runtime(a, { awaitCancellation() }),
            currentApiIdProvider = { "a" },
            currentCapabilitiesProvider = { a.capabilities },
            enabledUserApisProvider = { listOf(a) },
            settingsProvider = { MusicResolveSettings(totalBudgetSeconds = 10) },
        )

        val error = runCatching { resolver.resolve(music(), Quality.K320) }.exceptionOrNull()

        assertTrue(error is MusicResolveTimeoutException)
        assertEquals(10_000L, testScheduler.currentTime)
    }

    @Test fun totalDeadlineStopsBeforeLaterApisAndCallerCancellationIsNotFallback() = runTest {
        val a=api("a"); val b=api("b"); val c=api("c")
        val loaded=mutableListOf<String>()
        val r=resolver(listOf(a,b,c), Runtime(a,{awaitCancellation()}), {
            Runtime(b,{awaitCancellation()},{loaded += "b"})
        },totalMs=150,attemptMs=100)
        assertTrue(runCatching { r.resolve(music(),Quality.K320) }.exceptionOrNull() is MusicResolveTimeoutException)
        assertEquals(listOf("b"),loaded)
        assertEquals(150L,testScheduler.currentTime)
        val cancelled=resolver(listOf(a,b),Runtime(a,{throw CancellationException("user stop")}), {error("must not fallback")})
        assertTrue(runCatching {cancelled.resolve(music(),Quality.K320)}.exceptionOrNull() is CancellationException)
    }

    @Test fun interruptedCurrentRuntimeIsRebuiltForCandidateStage() = runTest {
        val a=api("a")
        lateinit var current: Runtime
        current=Runtime(a,{current.ready=false;error("interrupted")})
        val replacement=Runtime(a,{"https://test/rebuilt"})
        val result=resolver(listOf(a),current,{replacement},AlternateMusicCandidateProvider {_,_->listOf(music("tx"))})
            .resolve(music(),Quality.K320,allowToggleSource=true)
        assertEquals("tx",result.music.source.value)
        assertTrue(replacement.destroyed)
    }

    @Test fun downgradedCandidateFailureUsesOriginalRequestKeyAndCooldownExpires() = runTest {
        var now=0L
        val tracker=PlaybackResolverFailureTracker(cooldownMs=100,nowProvider={now})
        val original=music()
        val candidate=music("tx")
        val player=object: PlayerEngine {
            override val state=MutableStateFlow(PlayerState())
            override fun playUrl(url:String,metadata:PlaybackMetadata,startPositionMs:Long) {}
            override fun play() {};override fun pause() {};override fun stop() {};override fun seekTo(positionMs:Long) {};override fun release() {}
        }
        val controller=PlaybackController(object:MusicResolver {
            override suspend fun resolve(music:MusicItem,preferredQuality:Quality,refresh:Boolean,allowToggleSource:Boolean)=
                ResolvedMusicUrl(candidate,"https://test/bad",Quality.K128,false,true,"a")
        },player)
        controller.resolveAndPlay(original,Quality.K320)
        val failed=controller.state.value as PlaybackUiState.Playing
        assertEquals(Quality.K320,failed.requestedQuality)
        assertEquals(Quality.K128,failed.quality)
        tracker.markFailed(failed.displayMusic,failed.requestedQuality,requireNotNull(failed.resolverSourceId))
        val a=api("a");val b=api("b")
        val r=resolver(listOf(a,b),Runtime(a,{"https://test/a"}),{Runtime(b,{"https://test/b"})},skipped=tracker::skippedResolverSourceIds)
        assertEquals("b",r.resolve(original,Quality.K320).resolverSourceId)
        now=100
        assertEquals("a",r.resolve(original,Quality.K320).resolverSourceId)
    }
}
