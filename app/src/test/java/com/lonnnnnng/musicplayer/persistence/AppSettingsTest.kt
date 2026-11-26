package com.lonnnnnng.musicplayer.persistence

import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.playback.PlaybackSettings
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
}
