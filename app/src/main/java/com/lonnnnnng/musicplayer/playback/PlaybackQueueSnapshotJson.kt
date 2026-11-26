package com.lonnnnnng.musicplayer.playback

import kotlinx.serialization.json.Json

object PlaybackQueueSnapshotJson {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(snapshot: PlaybackQueueSnapshot): String {
        return json.encodeToString(PlaybackQueueSnapshot.serializer(), snapshot)
    }

    fun decode(value: String): PlaybackQueueSnapshot {
        return json.decodeFromString(PlaybackQueueSnapshot.serializer(), value)
    }
}
