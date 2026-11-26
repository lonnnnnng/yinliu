package com.lonnnnnng.musicplayer.playback

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaButtonCrashGuardTest {
    @Test
    fun identifiesMiuiEmptyPackageControllerCrash() {
        val crash = RuntimeException(
            IllegalArgumentException("packageName should be nonempty"),
        )

        assertTrue(crash.isEmptyControllerPackageNameCrash())
        assertFalse(IllegalArgumentException("other failure").isEmptyControllerPackageNameCrash())
    }

    @Test
    fun mapsMediaButtonsToFallbackCommands() {
        assertEquals(
            MediaButtonFallbackCommand.PLAY,
            mediaButtonFallbackCommand(KeyEvent.ACTION_DOWN, repeatCount = 0, KeyEvent.KEYCODE_MEDIA_PLAY),
        )
        assertEquals(
            MediaButtonFallbackCommand.PAUSE,
            mediaButtonFallbackCommand(KeyEvent.ACTION_DOWN, repeatCount = 0, KeyEvent.KEYCODE_MEDIA_PAUSE),
        )
        assertEquals(
            MediaButtonFallbackCommand.TOGGLE_PLAY_PAUSE,
            mediaButtonFallbackCommand(KeyEvent.ACTION_DOWN, repeatCount = 0, KeyEvent.KEYCODE_HEADSETHOOK),
        )
        assertEquals(
            MediaButtonFallbackCommand.PREVIOUS,
            mediaButtonFallbackCommand(KeyEvent.ACTION_DOWN, repeatCount = 0, KeyEvent.KEYCODE_MEDIA_PREVIOUS),
        )
        assertEquals(
            MediaButtonFallbackCommand.NEXT,
            mediaButtonFallbackCommand(KeyEvent.ACTION_DOWN, repeatCount = 0, KeyEvent.KEYCODE_MEDIA_NEXT),
        )
    }

    @Test
    fun ignoresRepeatedOrKeyUpMediaButtons() {
        assertNull(
            mediaButtonFallbackCommand(KeyEvent.ACTION_UP, repeatCount = 0, KeyEvent.KEYCODE_MEDIA_PLAY),
        )
        assertNull(
            mediaButtonFallbackCommand(KeyEvent.ACTION_DOWN, repeatCount = 1, KeyEvent.KEYCODE_MEDIA_PLAY),
        )
    }
}
