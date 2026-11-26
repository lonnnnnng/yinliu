package com.lonnnnnng.musicplayer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentSourcePreferencesTest {
    @Test
    fun sanitizesOrderEnabledSourcesAndDefaultSource() {
        val preferences = ContentSourcePreferences(
            orderedSourceIds = listOf("MG", "kw", "unknown", "mg"),
            enabledSourceIds = setOf("unknown"),
            defaultSourceId = "unknown",
        )

        val sanitized = preferences.sanitized(
            availableSources = listOf(SourceId("kw"), SourceId("tx"), SourceId("mg")),
        )

        assertEquals(listOf("mg", "kw", "tx"), sanitized.orderedSourceIds)
        assertEquals(setOf("mg"), sanitized.enabledSourceIds)
        assertEquals("mg", sanitized.defaultSourceId)
    }

    @Test
    fun keepsAtLeastOneSourceEnabledAndDefaultEnabled() {
        val available = listOf(SourceId("kw"), SourceId("tx"))
        val preferences = ContentSourcePreferences(
            orderedSourceIds = listOf("tx", "kw"),
            enabledSourceIds = setOf("tx"),
            defaultSourceId = "tx",
        )

        val disabledTx = preferences.withEnabled(SourceId("tx"), enabled = false, availableSources = available)
        val defaultKw = disabledTx.withDefault(SourceId("kw"), availableSources = available)

        assertEquals(setOf("tx"), disabledTx.enabledSourceIds)
        assertEquals("tx", disabledTx.defaultSourceId)
        assertEquals(setOf("tx", "kw"), defaultKw.enabledSourceIds)
        assertEquals("kw", defaultKw.defaultSourceId)
    }

    @Test
    fun movesSourcesWithinAvailableOrder() {
        val preferences = ContentSourcePreferences()

        val moved = preferences.moved(SourceId("kg"), offset = -1)

        assertEquals(listOf("kw", "tx", "kg", "wy", "mg"), moved.orderedSourceIds)
        assertTrue(moved.isEnabled(SourceId("kg")))
        assertFalse(moved.isEnabled(SourceId("unknown")))
    }
}
