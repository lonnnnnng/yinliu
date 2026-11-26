package com.lonnnnnng.musicplayer.source

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceHttpClientTest {
    @Test
    fun defaultSourceClientBoundsRequestLifetime() {
        val client = defaultSourceHttpClient()

        assertEquals(20_000, client.connectTimeoutMillis)
        assertEquals(20_000, client.readTimeoutMillis)
        assertEquals(30_000, client.callTimeoutMillis)
    }
}
