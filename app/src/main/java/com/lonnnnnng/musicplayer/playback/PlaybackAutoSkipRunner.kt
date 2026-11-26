package com.lonnnnnng.musicplayer.playback

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.playbackIdentityKey
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import com.lonnnnnng.musicplayer.resolver.MusicResolveTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

internal class PlaybackAutoSkipRunner(
    private val nowMs: () -> Long,
) {
    suspend fun run(
        queue: PlaybackQueue,
        firstMusic: MusicItem,
        settings: MusicResolveSettings,
        firstAttempts: Int,
        refreshFirst: Boolean = false,
        skipFirst: Boolean = false,
        firstError: Throwable? = null,
        playTrack: suspend (MusicItem, Boolean) -> String,
    ): String {
        val effective = settings.sanitized()
        // long: 成功必须由调用方确认媒体真正开始播放；本调度器因此能统一约束坏地址和解析失败。
        val roundDeadline = nowMs() + effective.autoSkipRoundBudgetMs
        val visited = linkedSetOf(firstMusic.playbackIdentityKey())
        var attemptedTracks = 1
        var lastError = firstError

        suspend fun tryTrack(music: MusicItem, attempts: Int, refresh: Boolean, budgetMs: Long): String {
            val result = withTimeoutOrNull(budgetMs.coerceAtLeast(1L)) {
                var trackError: Throwable? = null
                repeat(attempts.coerceAtLeast(1)) { attempt ->
                    currentCoroutineContext().ensureActive()
                    if (attempt > 0) delay(AutoNextRetryPolicy.delayMs(attempt, effective.trackRetryDelayMs))
                    try {
                        return@withTimeoutOrNull playTrack(music, refresh)
                    } catch (error: Throwable) {
                        if (error is CancellationException) throw error
                        trackError = error
                        PlaybackDiagnostics.event(
                            "queue_retry",
                            "attempt" to attempt,
                            "cause_types" to PlaybackDiagnostics.causeTypes(error),
                        )
                    }
                }
                throw requireNotNull(trackError)
            }
            return result ?: throw MusicResolveTimeoutException(budgetMs)
        }

        if (!skipFirst) {
            val firstBudget = if (effective.autoSkipFailedTracks) {
                effective.totalBudgetMs.coerceAtMost(effective.autoSkipRoundBudgetMs)
            } else effective.totalBudgetMs
            try {
                return tryTrack(firstMusic, firstAttempts, refreshFirst, firstBudget)
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                lastError = error
            }
        }
        if (!effective.autoSkipFailedTracks) throw requireNotNull(lastError)

        while (attemptedTracks < effective.maxAutoSkipTracks) {
            currentCoroutineContext().ensureActive()
            val remainingRoundMs = roundDeadline - nowMs()
            if (remainingRoundMs <= 0L) {
                lastError = MusicResolveTimeoutException(effective.autoSkipRoundBudgetMs)
                break
            }
            val nextMusic = queue.nextAfterFailure(visited) ?: break
            if (!visited.add(nextMusic.playbackIdentityKey())) break
            attemptedTracks++
            PlaybackDiagnostics.event("failed_track_auto_skip", "visited_tracks" to attemptedTracks)
            try {
                return tryTrack(
                    nextMusic,
                    effective.trackAttempts,
                    refresh = false,
                    budgetMs = effective.totalBudgetMs.coerceAtMost(remainingRoundMs),
                )
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                lastError = error
            }
        }
        PlaybackDiagnostics.event("failed_track_auto_skip_exhausted", "visited_tracks" to attemptedTracks)
        throw requireNotNull(lastError)
    }
}
