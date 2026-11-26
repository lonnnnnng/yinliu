package com.lonnnnnng.musicplayer.userapi

import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class QuickJsUserApiRuntimeTest {
    @Test
    fun mainAssetsDoNotBundleUserApiScripts() {
        val workingDirectory = File(checkNotNull(System.getProperty("user.dir"))).canonicalFile
        val candidates = listOf(
            File(workingDirectory, "src/main/assets"),
            File(workingDirectory, "app/src/main/assets"),
        )
        val assetDirectory = candidates.firstOrNull { it.isDirectory }?.canonicalFile
            ?: candidates.last().canonicalFile
        val bundledScripts = assetDirectory
            .walkTopDown()
            .filter { it.isFile && it.extension.equals("js", ignoreCase = true) }
            .toList()

        assertFalse(
            "Main APK must not bundle JS parser sources: ${bundledScripts.joinToString()}",
            bundledScripts.isNotEmpty(),
        )
    }
}
