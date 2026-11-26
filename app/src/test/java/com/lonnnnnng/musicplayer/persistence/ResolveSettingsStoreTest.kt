package com.lonnnnnng.musicplayer.persistence

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ResolveSettingsStoreTest {
    @Test fun allResolveOptionsPersistAcrossStoreRecreationAndFullBackupSave() = runTest {
        val data = object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                return transform(data.value).also { data.value = it }
            }
        }
        val options = MusicResolveSettings(requestsPerSource = 4, requestTimeoutSeconds = 6,
            sourceTimeoutSeconds = 20, retryDelayMilliseconds = 200, trackAttempts = 2,
            trackRetryDelayMilliseconds = 300, totalBudgetSeconds = 45, autoSkipRoundBudgetSeconds = 80,
            failureCooldownMinutes = 15, maxAlternateCandidates = 7, alternateSearchTimeoutSeconds = 8,
            alternateSearchResultLimit = 30, allowCrossPlatform = false, maxAutoSkipTracks = 9,
            maxPlaybackRecoveryAttempts = 0, playbackStartTimeoutSeconds = 13, autoSkipFailedTracks = false)
        val store = AppSettingsStore(data)
        store.save(AppSettings(volume = 0.4f))
        store.updateMusicResolveSettings(options)
        val reloaded = AppSettingsStore(data).settings.first()
        assertEquals(options, reloaded.musicResolveSettings)
        assertEquals(0.4f, reloaded.volume)
        store.clear()
        assertEquals(MusicResolveSettings(), store.settings.first().musicResolveSettings)
        store.save(reloaded)
        assertEquals(reloaded, store.settings.first())
    }
}
