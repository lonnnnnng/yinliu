package com.lonnnnnng.musicplayer.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypographyConsistencyTest {
    @Test
    fun appDoesNotDeclareCustomFontFamiliesOrFontResources() {
        val sourceText = File("src/main").walkTopDown()
            .filter { it.isFile }
            .filter { it.extension in setOf("kt", "xml") }
            .joinToString("\n") { it.readText() }

        listOf(
            "FontFamily(",
            "fontFamily",
            "fontResource",
            "@font/",
            "res/font",
        ).forEach { token ->
            assertFalse("custom font token should not appear: $token", sourceText.contains(token))
        }

        val fontResourceFiles = File("src/main/res").walkTopDown()
            .filter { it.isFile }
            .filter { it.extension in setOf("ttf", "otf", "woff", "woff2") }
            .toList()
        assertTrue("custom font resource files should not be bundled", fontResourceFiles.isEmpty())
    }

    @Test
    fun sourceManagementScreensUseSharedCompactTextStyles() {
        listOf(
            File("src/main/java/com/lonnnnnng/musicplayer/ui/SourcesSection.kt"),
            File("src/main/java/com/lonnnnnng/musicplayer/ui/ContentSourcesSection.kt"),
        ).forEach { file ->
            val text = file.readText()

            assertFalse("${file.name} should not own font sizes", text.contains("fontSize ="))
            assertFalse("${file.name} should not own line heights", text.contains("lineHeight ="))
            assertTrue(
                "${file.name} should use shared compact typography",
                text.contains("MusicAppTextStyles."),
            )
        }
    }
}
