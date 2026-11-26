package com.lonnnnnng.musicplayer.playback

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorRetryTrackerTest {
    @Test fun recoveryCapCountsDifferentUrlsTogetherAndZeroDisablesRecovery() {
        val tracker = PlaybackErrorRetryTracker()
        assertTrue(tracker.shouldRetry(song("1"), "url-1", maxAttempts = 2))
        assertTrue(tracker.shouldRetry(song("1"), "url-2", maxAttempts = 2))
        assertFalse(tracker.shouldRetry(song("1"), "url-3", maxAttempts = 2))
        assertFalse(tracker.shouldRetry(song("2"), "url-1", maxAttempts = 0))
        assertTrue(tracker.shouldRetry(song("2"), "url-1", maxAttempts = 2))
    }
    @Test fun sameBadUrlFromDifferentApisCanContinueAndExpiresAtCooldownBoundary() {
        var now = 0L
        val tracker = PlaybackErrorRetryTracker(cooldownMs = 300_000, nowProvider = { now })
        val music = song("shared")
        assertTrue(tracker.shouldRetry(music, "same-url", "a"))
        assertTrue(tracker.shouldRetry(music, "same-url", "b"))
        now = 299_999
        assertFalse(tracker.shouldRetry(music, "same-url", "a"))
        now = 300_000
        assertTrue(tracker.shouldRetry(music, "same-url", "a"))
        assertTrue(tracker.shouldRetry(music, "same-url", "b"))
    }

    @Test
    fun retriesSameMusicAndUrlOnlyOnce() {
        val tracker = PlaybackErrorRetryTracker()
        val music = song("1")

        assertTrue(tracker.shouldRetry(music, "https://example.test/expired.mp3"))
        assertFalse(tracker.shouldRetry(music, "https://example.test/expired.mp3"))
    }

    @Test
    fun treatsDifferentUrlsAndSongsAsDifferentFailures() {
        val tracker = PlaybackErrorRetryTracker()

        assertTrue(tracker.shouldRetry(song("1"), "https://example.test/first.mp3"))
        assertTrue(tracker.shouldRetry(song("1"), "https://example.test/second.mp3"))
        assertTrue(tracker.shouldRetry(song("2"), "https://example.test/first.mp3"))
    }

    @Test
    fun evictsOldRetryKeysWhenCapacityIsReached() {
        val tracker = PlaybackErrorRetryTracker(maxEntries = 2)

        assertTrue(tracker.shouldRetry(song("1"), "https://example.test/1.mp3"))
        assertTrue(tracker.shouldRetry(song("2"), "https://example.test/2.mp3"))
        assertTrue(tracker.shouldRetry(song("3"), "https://example.test/3.mp3"))
        assertTrue(tracker.shouldRetry(song("1"), "https://example.test/1.mp3"))
        assertFalse(tracker.shouldRetry(song("3"), "https://example.test/3.mp3"))
    }

    @Test
    fun clearAllowsRetryingPreviousFailures() {
        val tracker = PlaybackErrorRetryTracker()
        val music = song("1")
        val url = "https://example.test/expired.mp3"

        assertTrue(tracker.shouldRetry(music, url))
        assertFalse(tracker.shouldRetry(music, url))

        tracker.clear()

        assertTrue(tracker.shouldRetry(music, url))
    }

    private fun song(id: String) = MusicItem(
        id = id,
        source = SourceId("kw"),
        name = "Song $id",
        singers = listOf("Singer"),
    )
}
