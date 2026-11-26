package com.lonnnnnng.musicplayer.persistence

import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.playback.PlaybackSettings
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class AppSettingsTest {
    @Test
    fun mapsToSanitizedPlaybackSettings() {
        val settings = AppSettings(
            volume = 2f,
            playbackRate = 0.1f,
            handleAudioFocus = false,
            showNotificationArtwork = false,
        )

        assertEquals(
            PlaybackSettings(
                volume = 1f,
                playbackRate = 0.25f,
                handleAudioFocus = false,
                showNotificationArtwork = false,
            ),
            settings.toPlaybackSettings(),
        )
    }

    @Test
    fun keepsContentSourcePreferencesInSettingsModel() {
        val preferences = ContentSourcePreferences(
            orderedSourceIds = listOf("mg", "kw"),
            enabledSourceIds = setOf("mg"),
            defaultSourceId = "mg",
        )
        val settings = AppSettings(contentSourcePreferences = preferences)

        assertEquals(preferences, settings.contentSourcePreferences)
    }

    @Test
    fun sanitizesMusicResolveSettingsWithoutChangingOtherPreferences() {
        val settings = AppSettings(
            volume = 0.75f,
            musicResolveSettings = MusicResolveSettings(
                requestsPerSource = 99,
                sourceTimeoutSeconds = 1,
                retryDelayMilliseconds = -10,
                trackAttempts = 0,
                totalBudgetSeconds = 999,
                autoSkipRoundBudgetSeconds = 99_999,
                failureCooldownMinutes = 0,
                maxAlternateCandidates = 99,
                autoSkipFailedTracks = false,
            ),
        )

        assertEquals(
            MusicResolveSettings(
                requestsPerSource = MusicResolveSettings.MAX_REQUESTS_PER_SOURCE,
                sourceTimeoutSeconds = MusicResolveSettings.MIN_SOURCE_TIMEOUT_SECONDS,
                retryDelayMilliseconds = MusicResolveSettings.MIN_RETRY_DELAY_MILLISECONDS,
                trackAttempts = MusicResolveSettings.MIN_TRACK_ATTEMPTS,
                totalBudgetSeconds = MusicResolveSettings.MAX_TOTAL_BUDGET_SECONDS,
                autoSkipRoundBudgetSeconds = MusicResolveSettings.MAX_SKIP_ROUND_BUDGET_SECONDS,
                failureCooldownMinutes = MusicResolveSettings.MIN_COOLDOWN_MINUTES,
                maxAlternateCandidates = MusicResolveSettings.MAX_ALTERNATE_CANDIDATES,
                autoSkipFailedTracks = false,
            ),
            settings.musicResolveSettings.sanitized(),
        )
        assertEquals(0.75f, settings.volume)
    }
}
