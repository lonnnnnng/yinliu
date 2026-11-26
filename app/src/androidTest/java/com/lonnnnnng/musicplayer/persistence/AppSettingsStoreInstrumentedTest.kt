package com.lonnnnnng.musicplayer.persistence

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.playback.PlayMode
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class AppSettingsStoreInstrumentedTest {
    private lateinit var settingsFile: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        settingsFile = File(context.cacheDir, "settings-test.preferences_pb")
        settingsFile.delete()
    }

    @After
    fun tearDown() {
        settingsFile.delete()
    }

    @Test
    fun roundTripsSettingsAndTargetedUpdates() = runTest {
        val store = AppSettingsStore(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { settingsFile },
            ),
        )

        assertEquals(AppSettings(), store.settings.first())

        store.save(
            AppSettings(
                currentApiSource = "api-one",
                preferredQuality = Quality.FLAC,
                playMode = PlayMode.SHUFFLE,
                volume = 2f,
                playbackRate = 0.1f,
                cacheSizeMb = -1,
                savePlayPosition = false,
                handleAudioFocus = false,
                enableAudioOffload = true,
                showNotificationArtwork = false,
                showTranslatedLyric = false,
                showRomanizedLyric = true,
                enableDesktopLyric = true,
                language = "zh-CN",
                theme = "dark",
            ),
        )

        assertEquals(
            AppSettings(
                currentApiSource = "api-one",
                preferredQuality = Quality.FLAC,
                playMode = PlayMode.SHUFFLE,
                volume = 1f,
                playbackRate = 0.25f,
                cacheSizeMb = 0,
                savePlayPosition = false,
                handleAudioFocus = false,
                enableAudioOffload = true,
                showNotificationArtwork = false,
                showTranslatedLyric = false,
                showRomanizedLyric = true,
                enableDesktopLyric = true,
                language = "zh-CN",
                theme = "dark",
            ),
            store.settings.first(),
        )

        store.updatePreferredQuality(Quality.FLAC_24BIT)
        store.updatePlayMode(PlayMode.REPEAT_ONE)
        store.updateCurrentApiSource(null)

        val updated = store.settings.first()
        assertNull(updated.currentApiSource)
        assertEquals(Quality.FLAC_24BIT, updated.preferredQuality)
        assertEquals(PlayMode.REPEAT_ONE, updated.playMode)
    }
}
