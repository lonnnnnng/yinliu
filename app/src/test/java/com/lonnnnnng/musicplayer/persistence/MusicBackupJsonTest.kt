package com.lonnnnnng.musicplayer.persistence

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.playback.PlayMode
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicBackupJsonTest {
    @Test
    fun roundTripsBackupPayloadWithSettingsAndPlaylistItems() {
        val music = MusicItem(
            id = "song-one",
            source = SourceId("kw"),
            name = "Song One",
            singers = listOf("Singer One", "Singer Two"),
            albumName = "Album One",
            durationMs = 188_000L,
            artworkUrl = "https://example.test/cover.jpg",
            qualities = setOf(Quality.K320, Quality.FLAC),
            sourceExtra = mapOf("songmid" to "song-one", "hash" to "HASH-ONE"),
        )
        val payload = MusicPlayerBackup(
            exportedAt = 12_345L,
            settings = AppSettings(
                currentApiSource = "api-one",
                preferredQuality = Quality.FLAC,
                playMode = PlayMode.SHUFFLE,
                volume = 0.6f,
                playbackRate = 1.25f,
                theme = "dark",
                contentSourcePreferences = ContentSourcePreferences(
                    orderedSourceIds = listOf("mg", "kw", "tx"),
                    enabledSourceIds = setOf("mg", "kw"),
                    defaultSourceId = "mg",
                ),
                musicResolveSettings = MusicResolveSettings(
                    requestsPerSource = 4,
                    sourceTimeoutSeconds = 12,
                    retryDelayMilliseconds = 250,
                    trackAttempts = 4,
                    totalBudgetSeconds = 90,
                    autoSkipRoundBudgetSeconds = 600,
                    failureCooldownMinutes = 15,
                    maxAlternateCandidates = 8,
                    autoSkipFailedTracks = false,
                ),
            ),
            playlists = listOf(
                PlaylistBackup(
                    id = "favorites",
                    name = "Favorites",
                    type = "favorite",
                    createdAt = 1_000L,
                    updatedAt = 2_000L,
                    items = listOf(
                        PlaylistMusicBackupItem(
                            music = music,
                            sort = 3,
                            addedAt = 1_500L,
                        ),
                    ),
                ),
            ),
        )

        val decoded = MusicBackupJson.decode(MusicBackupJson.encode(payload))

        assertEquals(payload, decoded)
    }
}
