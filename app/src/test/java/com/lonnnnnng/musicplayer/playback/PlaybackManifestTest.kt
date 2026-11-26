package com.lonnnnnng.musicplayer.playback

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackManifestTest {
    private val manifest = File("src/main/AndroidManifest.xml")
    private val document = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder()
        .parse(manifest)

    @Test
    fun declaresMediaPlaybackForegroundServicePermissions() {
        val permissions = document
            .getElementsByTagName("uses-permission")
            .asSequence()
            .mapNotNull { it.androidAttribute("name") }
            .toSet()

        assertTrue("missing FOREGROUND_SERVICE", "android.permission.FOREGROUND_SERVICE" in permissions)
        assertTrue(
            "missing FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" in permissions,
        )
        assertTrue("missing WAKE_LOCK", "android.permission.WAKE_LOCK" in permissions)
        assertTrue("missing ACCESS_WIFI_STATE", "android.permission.ACCESS_WIFI_STATE" in permissions)
        assertTrue(
            "missing REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
            "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" in permissions,
        )
    }

    @Test
    fun playbackServiceIsMediaSessionForegroundService() {
        val service = document
            .getElementsByTagName("service")
            .asSequence()
            .firstOrNull { it.androidAttribute("name") == ".playback.MusicPlaybackService" }

        assertNotNull(service)
        assertEquals("true", service?.androidAttribute("exported"))
        assertEquals("mediaPlayback", service?.androidAttribute("foregroundServiceType"))
        assertTrue(
            service?.getElementsByTagName("action")
                ?.asSequence()
                ?.any { it.androidAttribute("name") == "androidx.media3.session.MediaSessionService" }
                == true,
        )
    }

    @Test
    fun mainActivityIsPortraitOnly() {
        val activity = document
            .getElementsByTagName("activity")
            .asSequence()
            .firstOrNull { it.androidAttribute("name") == ".MainActivity" }

        assertNotNull(activity)
        assertEquals("portrait", activity?.androidAttribute("screenOrientation"))
    }

    @Test
    fun declaresMediaButtonReceiverForLockscreenAndBluetoothControls() {
        val receiver = document
            .getElementsByTagName("receiver")
            .asSequence()
            .firstOrNull { it.androidAttribute("name") == "androidx.media3.session.MediaButtonReceiver" }

        assertNotNull(receiver)
        assertEquals("true", receiver?.androidAttribute("exported"))
        assertTrue(
            receiver?.getElementsByTagName("action")
                ?.asSequence()
                ?.any { it.androidAttribute("name") == "android.intent.action.MEDIA_BUTTON" }
                == true,
        )
    }
}

private fun org.w3c.dom.Node.androidAttribute(name: String): String? {
    return attributes?.getNamedItemNS("http://schemas.android.com/apk/res/android", name)?.nodeValue
        ?: attributes?.getNamedItem("android:$name")?.nodeValue
}

private fun org.w3c.dom.NodeList.asSequence(): Sequence<org.w3c.dom.Element> {
    return sequence {
        for (index in 0 until length) {
            val item = item(index)
            if (item is org.w3c.dom.Element) {
                yield(item)
            }
        }
    }
}
