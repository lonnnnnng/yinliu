package com.lonnnnnng.musicplayer.playback

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackResolverFailureTrackerTest {
    @Test fun eachSourceExpiresIndependentlyAndReadsDoNotExtendCooldown() {
        var now = 0L
        val tracker = PlaybackResolverFailureTracker(cooldownMs = 300_000, nowProvider = { now })
        val music = song("cooldown")
        tracker.markFailed(music, Quality.K320, "a")
        now = 100_000
        tracker.markFailed(music, Quality.K320, "b")
        now = 299_999
        assertEquals(setOf("a", "b"), tracker.skippedResolverSourceIds(music, Quality.K320))
        now = 300_000
        assertEquals(setOf("b"), tracker.skippedResolverSourceIds(music, Quality.K320))
        now = 400_000
        assertTrue(tracker.skippedResolverSourceIds(music, Quality.K320).isEmpty())
    }

    @Test
    fun recordsFailedResolverSourcesByMusicAndQuality() {
        val tracker = PlaybackResolverFailureTracker()
        val music = song("1")

        tracker.markFailed(music, Quality.K320, "api-one")
        tracker.markFailed(music, Quality.K320, "api-two")

        assertEquals(
            setOf("api-one", "api-two"),
            tracker.skippedResolverSourceIds(music, Quality.K320),
        )
        assertTrue(tracker.skippedResolverSourceIds(music, Quality.K128).isEmpty())
        assertTrue(tracker.skippedResolverSourceIds(song("2"), Quality.K320).isEmpty())
    }

    @Test
    fun cooldownSettingAppliesToFailuresRecordedAfterItChanges() {
        var now = 0L
        var cooldown = 100L
        val tracker = PlaybackResolverFailureTracker(
            nowProvider = { now },
            cooldownMsProvider = { cooldown },
        )
        tracker.markFailed(song("dynamic"), Quality.K320, "api-one")
        cooldown = 300L
        now = 101L
        tracker.markFailed(song("dynamic"), Quality.K320, "api-two")

        now = 201L
        assertEquals(setOf("api-two"), tracker.skippedResolverSourceIds(song("dynamic"), Quality.K320))
        now = 401L
        assertTrue(tracker.skippedResolverSourceIds(song("dynamic"), Quality.K320).isEmpty())
    }

    @Test
    fun evictsOldMusicEntriesWhenCapacityIsReached() {
        val tracker = PlaybackResolverFailureTracker(maxEntries = 1)
        val first = song("1")
        val second = song("2")

        tracker.markFailed(first, Quality.K320, "api-one")
        tracker.markFailed(second, Quality.K320, "api-two")

        assertTrue(tracker.skippedResolverSourceIds(first, Quality.K320).isEmpty())
        assertEquals(setOf("api-two"), tracker.skippedResolverSourceIds(second, Quality.K320))
    }

    private fun song(id: String) = MusicItem(
        id = id,
        source = SourceId("kw"),
        name = "Song $id",
        singers = listOf("Singer"),
        qualities = setOf(Quality.K128, Quality.K320),
        sourceExtra = mapOf("songmid" to id),
    )
}
