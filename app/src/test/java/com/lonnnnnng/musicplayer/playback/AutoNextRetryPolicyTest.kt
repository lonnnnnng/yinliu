package com.lonnnnnng.musicplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoNextRetryPolicyTest {
    @Test
    fun `自动下一曲重试限制次数并使用短退避`() {
        assertEquals(0L, AutoNextRetryPolicy.delayMs(0))
        assertEquals(500L, AutoNextRetryPolicy.delayMs(1))
        assertEquals(1_500L, AutoNextRetryPolicy.delayMs(2))
        assertEquals(1_500L, AutoNextRetryPolicy.delayMs(8))
        assertEquals(0L, AutoNextRetryPolicy.delayMs(-1))
        assertEquals(250L, AutoNextRetryPolicy.delayMs(1, 250L))
        assertEquals(750L, AutoNextRetryPolicy.delayMs(3, 250L))
        assertEquals(0L, AutoNextRetryPolicy.delayMs(1, -1L))
    }
}
