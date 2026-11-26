package com.lonnnnnng.musicplayer.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueAwareMediaSessionPlayerTest {
    @Test
    fun externalMediaControlCommandsIncludeBluetoothBaseTransportActions() {
        val commands = EXTERNAL_MEDIA_CONTROL_COMMANDS.toSet()

        assertTrue(Player.COMMAND_PLAY_PAUSE in commands)
        assertTrue(Player.COMMAND_STOP in commands)
        assertTrue(Player.COMMAND_SEEK_TO_DEFAULT_POSITION in commands)
        assertTrue(Player.COMMAND_SEEK_TO_MEDIA_ITEM in commands)
        assertTrue(Player.COMMAND_SEEK_BACK in commands)
        assertTrue(Player.COMMAND_SEEK_FORWARD in commands)
        assertTrue(Player.COMMAND_SEEK_TO_PREVIOUS in commands)
        assertTrue(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM in commands)
        assertTrue(Player.COMMAND_SEEK_TO_NEXT in commands)
        assertTrue(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM in commands)
    }

    @Test
    fun mediaItemSeekCommandsMapAdjacentExternalControlsToQueueCommands() {
        assertEquals(MediaSessionQueueCommand.PREVIOUS, mediaItemSeekCommand(currentIndex = 4, targetIndex = 3))
        assertEquals(MediaSessionQueueCommand.NEXT, mediaItemSeekCommand(currentIndex = 4, targetIndex = 5))
        assertNull(mediaItemSeekCommand(currentIndex = 4, targetIndex = 4))
        assertNull(mediaItemSeekCommand(currentIndex = 4, targetIndex = 6))
    }
}
