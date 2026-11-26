package com.lonnnnnng.musicplayer.persistence

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lonnnnnng.musicplayer.playback.PlaybackQueueSnapshot
import com.lonnnnnng.musicplayer.playback.PlaybackQueueSnapshotJson
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.playbackQueueDataStore by preferencesDataStore(name = "playback_queue")

class PlaybackQueueStore(context: Context) {
    private val dataStore = context.applicationContext.playbackQueueDataStore

    val snapshots: Flow<PlaybackQueueSnapshot?> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences ->
            preferences[queueSnapshotKey]?.let { raw ->
                runCatching { PlaybackQueueSnapshotJson.decode(raw) }.getOrNull()
            }
        }

    suspend fun save(snapshot: PlaybackQueueSnapshot) {
        dataStore.edit { preferences ->
            preferences[queueSnapshotKey] = PlaybackQueueSnapshotJson.encode(snapshot)
        }
    }

    suspend fun clear() {
        dataStore.edit { preferences ->
            preferences.remove(queueSnapshotKey)
        }
    }

    private companion object {
        val queueSnapshotKey = stringPreferencesKey("queue_snapshot")
    }
}
