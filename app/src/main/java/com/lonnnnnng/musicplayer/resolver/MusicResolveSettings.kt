package com.lonnnnnng.musicplayer.resolver

import kotlinx.serialization.Serializable

@Serializable
data class MusicResolveSettings(
    val requestsPerSource: Int = 2,
    val requestTimeoutSeconds: Int = 15,
    val sourceTimeoutSeconds: Int = MusicResolvePolicy.SOURCE_ATTEMPT_TIMEOUT_MS.toInt() / 1_000,
    val retryDelayMilliseconds: Int = 500,
    val trackAttempts: Int = 3,
    val trackRetryDelayMilliseconds: Int = 500,
    val totalBudgetSeconds: Int = MusicResolvePolicy.TOTAL_TIMEOUT_MS.toInt() / 1_000,
    val autoSkipRoundBudgetSeconds: Int = 300,
    val failureCooldownMinutes: Int = MusicResolvePolicy.FAILURE_COOLDOWN_MS.toInt() / 60_000,
    val maxAlternateCandidates: Int = 5,
    val alternateSearchTimeoutSeconds: Int = 5,
    val alternateSearchResultLimit: Int = 10,
    val allowCrossPlatform: Boolean = true,
    val maxAutoSkipTracks: Int = 20,
    val maxPlaybackRecoveryAttempts: Int = 3,
    val playbackStartTimeoutSeconds: Int = 20,
    val autoSkipFailedTracks: Boolean = true,
) {
    val sourceTimeoutMs: Long get() = sourceTimeoutSeconds * 1_000L
    val requestTimeoutMs: Long get() = requestTimeoutSeconds * 1_000L
    val trackRetryDelayMs: Long get() = trackRetryDelayMilliseconds.toLong()
    val playbackStartTimeoutMs: Long get() = playbackStartTimeoutSeconds * 1_000L
    val alternateSearchTimeoutMs: Long get() = alternateSearchTimeoutSeconds * 1_000L
    val retryDelayMs: Long get() = retryDelayMilliseconds.toLong()
    val totalBudgetMs: Long get() = totalBudgetSeconds * 1_000L
    val autoSkipRoundBudgetMs: Long get() = autoSkipRoundBudgetSeconds * 1_000L
    val failureCooldownMs: Long get() = failureCooldownMinutes * 60_000L

    fun sanitized(): MusicResolveSettings = copy(
        requestsPerSource = requestsPerSource.coerceIn(MIN_REQUESTS_PER_SOURCE, MAX_REQUESTS_PER_SOURCE),
        requestTimeoutSeconds = requestTimeoutSeconds.coerceIn(1, 60),
        sourceTimeoutSeconds = sourceTimeoutSeconds.coerceIn(MIN_SOURCE_TIMEOUT_SECONDS, MAX_SOURCE_TIMEOUT_SECONDS),
        retryDelayMilliseconds = retryDelayMilliseconds.coerceIn(MIN_RETRY_DELAY_MILLISECONDS, MAX_RETRY_DELAY_MILLISECONDS),
        trackAttempts = trackAttempts.coerceIn(MIN_TRACK_ATTEMPTS, MAX_TRACK_ATTEMPTS),
        trackRetryDelayMilliseconds = trackRetryDelayMilliseconds.coerceIn(0, 5_000),
        totalBudgetSeconds = totalBudgetSeconds.coerceIn(MIN_TOTAL_BUDGET_SECONDS, MAX_TOTAL_BUDGET_SECONDS),
        autoSkipRoundBudgetSeconds = autoSkipRoundBudgetSeconds.coerceIn(MIN_SKIP_ROUND_BUDGET_SECONDS, MAX_SKIP_ROUND_BUDGET_SECONDS),
        failureCooldownMinutes = failureCooldownMinutes.coerceIn(MIN_COOLDOWN_MINUTES, MAX_COOLDOWN_MINUTES),
        maxAlternateCandidates = maxAlternateCandidates.coerceIn(MIN_ALTERNATE_CANDIDATES, MAX_ALTERNATE_CANDIDATES),
        alternateSearchTimeoutSeconds = alternateSearchTimeoutSeconds.coerceIn(1, 30),
        alternateSearchResultLimit = alternateSearchResultLimit.coerceIn(1, 50),
        maxAutoSkipTracks = maxAutoSkipTracks.coerceIn(1, 100),
        maxPlaybackRecoveryAttempts = maxPlaybackRecoveryAttempts.coerceIn(0, 10),
        playbackStartTimeoutSeconds = playbackStartTimeoutSeconds.coerceIn(3, 60),
    )

    companion object {
        const val MIN_REQUESTS_PER_SOURCE = 1
        const val MAX_REQUESTS_PER_SOURCE = 5
        const val MIN_SOURCE_TIMEOUT_SECONDS = 3
        const val MAX_SOURCE_TIMEOUT_SECONDS = 60
        const val MIN_RETRY_DELAY_MILLISECONDS = 0
        const val MAX_RETRY_DELAY_MILLISECONDS = 5_000
        const val MIN_TRACK_ATTEMPTS = 1
        const val MAX_TRACK_ATTEMPTS = 5
        const val MIN_TOTAL_BUDGET_SECONDS = 10
        const val MAX_TOTAL_BUDGET_SECONDS = 300
        const val MIN_SKIP_ROUND_BUDGET_SECONDS = 10
        const val MAX_SKIP_ROUND_BUDGET_SECONDS = 1_800
        const val MIN_COOLDOWN_MINUTES = 1
        const val MAX_COOLDOWN_MINUTES = 120
        const val MIN_ALTERNATE_CANDIDATES = 1
        const val MAX_ALTERNATE_CANDIDATES = 20
    }
}
