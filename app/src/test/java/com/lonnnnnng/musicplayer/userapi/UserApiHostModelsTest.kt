package com.lonnnnnng.musicplayer.userapi

import org.junit.Assert.*
import org.junit.Test

class UserApiHostModelsTest {
    @Test fun updateLinksRequireValidHttpWithoutCredentials() {
        assertEquals("https://example.test/source.js", safeUserApiUpdateUrl("https://example.test/source.js"))
        for (url in listOf("javascript:alert(1)", "file:///data/private", "https://user:pass@example.test/", "https://example.test/" + "a".repeat(1024))) {
            assertNull(safeUserApiUpdateUrl(url))
        }
    }
}
