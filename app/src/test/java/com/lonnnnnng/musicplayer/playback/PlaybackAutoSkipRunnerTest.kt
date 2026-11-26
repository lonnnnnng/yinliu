package com.lonnnnnng.musicplayer.playback

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackAutoSkipRunnerTest {
    private fun song(id: String) = MusicItem(id, SourceId("kw"), id, listOf("Singer"))
    private fun queue(mode: PlayMode = PlayMode.SEQUENCE) = PlaybackQueue { 0 }.apply {
        replaceAll(listOf(song("a"), song("b"), song("c")))
        setPlayMode(mode)
    }
    private fun settings() = MusicResolveSettings(trackAttempts = 1, trackRetryDelayMilliseconds = 0,
        totalBudgetSeconds = 10, autoSkipRoundBudgetSeconds = 30)

    @Test fun firstTrackTimeoutStillGivesNextTrackFreshBudget() = runTest {
        val queue = queue()
        val calls = mutableListOf<String>()
        val result = PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue, song("a"), settings(), 1) { music, _ ->
            calls += music.id
            if (music.id == "a") awaitCancellation()
            delay(2_000)
            "played"
        }
        assertEquals("played", result)
        assertEquals(listOf("a", "b"), calls)
        assertEquals("b", queue.state.value.current?.id)
        assertEquals(12_000L, testScheduler.currentTime)
    }

    @Test fun retriesShareOneTrackBudget() = runTest {
        var calls = 0
        val policy = settings().copy(autoSkipFailedTracks = false, trackAttempts = 3, trackRetryDelayMilliseconds = 500)
        val result = runCatching {
            PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue(), song("a"), policy, 3) { _, _ ->
                calls++
                delay(6_000)
                error("failed")
            }
        }
        assertTrue(result.isFailure)
        assertEquals(2, calls)
        assertEquals(10_000L, testScheduler.currentTime)
    }

    @Test fun repeatedFastFailuresFollowConfiguredBackoff() = runTest {
        val times = mutableListOf<Long>()
        val policy = settings().copy(autoSkipFailedTracks = false, trackAttempts = 3, trackRetryDelayMilliseconds = 250)
        val result = PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue(), song("a"), policy, 3) { _, _ ->
            times += testScheduler.currentTime
            if (times.size < 3) error("temporary")
            "played"
        }
        assertEquals("played", result)
        assertEquals(listOf(0L, 250L, 1_000L), times)
    }

    @Test fun wholeRoundBudgetStopsBeforeThirdTrack() = runTest {
        val calls = mutableListOf<String>()
        val queue = queue()
        val policy = settings().copy(autoSkipRoundBudgetSeconds = 15)
        assertTrue(runCatching {
            PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue, song("a"), policy, 1) { music, _ ->
                calls += music.id
                awaitCancellation()
            }
        }.isFailure)
        assertEquals(listOf("a", "b"), calls)
        assertEquals(15_000L, testScheduler.currentTime)
    }

    @Test fun allFailuresVisitEveryTrackOnlyOnceInEveryMode() = runTest {
        PlayMode.entries.forEach { mode ->
            val calls = mutableListOf<String>()
            assertTrue(runCatching {
                PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue(mode), song("a"), settings(), 1) { music, _ ->
                    calls += music.id
                    error("unavailable")
                }
            }.isFailure)
            assertEquals(mode.name, listOf("a", "b", "c"), calls)
        }
    }

    @Test fun disabledAutoSkipAndCountLimitAreHonored() = runTest {
        listOf(settings().copy(autoSkipFailedTracks = false) to listOf("a"),
            settings().copy(maxAutoSkipTracks = 2) to listOf("a", "b")).forEach { (policy, expected) ->
            val calls = mutableListOf<String>()
            runCatching {
                PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue(), song("a"), policy, 1) { music, _ ->
                    calls += music.id
                    error("bad")
                }
            }
            assertEquals(expected, calls)
        }
    }

    @Test fun cancellationDuringResolveOrRetryDelayNeverAdvancesQueue() = runTest {
        listOf(false, true).forEach { retryDelay ->
            val queue = queue()
            val calls = mutableListOf<String>()
            val job = launch {
                PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue, song("a"),
                    settings().copy(trackRetryDelayMilliseconds = 500), 3) { music, _ ->
                    calls += music.id
                    if (retryDelay) error("temporary") else awaitCancellation()
                }
            }
            runCurrent()
            job.cancelAndJoin()
            advanceUntilIdle()
            assertEquals(listOf("a"), calls)
            assertEquals("a", queue.state.value.current?.id)
        }
    }

    @Test fun badMediaAddressesAdvanceUntilRealPlayback() = runTest {
        val states = MutableStateFlow(PlayerState())
        val queue = queue()
        val calls = mutableListOf<String>()
        val result = PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue, song("a"), settings(), 1) { music, _ ->
            calls += music.id
            states.value = if (music.id == "a") PlayerState(
                playbackErrorRequestId = music.id, playbackErrorMessage = "404",
            ) else PlayerState(playbackRequestId = music.id, isPlaying = true, message = "Playing", currentPositionMs = 100)
            awaitPlaybackStart(states, music.id, 3_000)
            "played"
        }
        assertEquals("played", result)
        assertEquals(listOf("a", "b"), calls)
    }

    @Test fun exhaustedRecoverySkipsOriginalWithoutRequestingItAgain() = runTest {
        val calls = mutableListOf<String>()
        PlaybackAutoSkipRunner { testScheduler.currentTime }.run(queue(), song("a"), settings(), 1,
            skipFirst = true, firstError = IllegalStateException("404")) { music, _ ->
            calls += music.id
            "played"
        }
        assertEquals(listOf("b"), calls)
    }

    @Test fun preparingOrOldMediaProgressCannotCountAsSuccess() = runTest {
        val states = MutableStateFlow(PlayerState(playbackRequestId = "old", isPlaying = true,
            message = "Playing", currentPositionMs = 1_000))
        val job = async { awaitPlaybackStart(states, "new", 3_000) }
        runCurrent()
        states.value = states.value.copy(playbackRequestId = "new", message = "Preparing")
        runCurrent()
        assertFalse(job.isCompleted)
        states.value = states.value.copy(message = "Playing")
        job.await()
    }

    @Test fun startupWaitHasItsOwnTimeoutAndCallerCancellationPropagates() = runTest {
        val states = MutableStateFlow(PlayerState(playbackRequestId = "new", message = "Preparing"))
        val error = runCatching { awaitPlaybackStart(states, "new", 3_000) }.exceptionOrNull()
        assertTrue(error is PlaybackStartException)
        assertEquals(3_000L, testScheduler.currentTime)
        val job = launch { awaitPlaybackStart(states, "new", 30_000) }
        runCurrent()
        job.cancelAndJoin()
        assertEquals(3_000L, testScheduler.currentTime)
    }
}
