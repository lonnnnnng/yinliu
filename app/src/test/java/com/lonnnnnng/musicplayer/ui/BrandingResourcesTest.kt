package com.lonnnnnng.musicplayer.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BrandingResourcesTest {
    @Test
    fun appNameIsYinliu() {
        val strings = parseXml("src/main/res/values/strings.xml")
        val appName = strings
            .getElementsByTagName("string")
            .asElementSequence()
            .first { it.getAttribute("name") == "app_name" }
            .textContent

        assertEquals("音流", appName)
    }

    @Test
    fun launcherIconsUseYinliuForegroundAndBrandBackground() {
        listOf(
            "src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
            "src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
            "src/main/res/mipmap-anydpi-v33/ic_launcher.xml",
            "src/main/res/mipmap-anydpi-v33/ic_launcher_round.xml",
        ).forEach { path ->
            val icon = parseXml(path)
            val background = icon.getElementsByTagName("background").item(0)
            val foreground = icon.getElementsByTagName("foreground").item(0)

            assertEquals("@color/launcher_background", background.androidAttribute("drawable"))
            assertEquals("@drawable/ic_launcher_foreground", foreground.androidAttribute("drawable"))
        }
        val colors = parseXml("src/main/res/values/colors.xml")
        val launcherBackground = colors.getElementsByTagName("color").asElementSequence()
            .first { it.getAttribute("name") == "launcher_background" }
        assertEquals("#111113", launcherBackground.textContent.trim())
        val foreground = parseXml("src/main/res/drawable/ic_launcher_foreground.xml")
            .getElementsByTagName("path").asElementSequence().first()
        assertEquals("#FFFF728A", foreground.androidAttribute("fillColor"))
        assertEquals("evenOdd", foreground.androidAttribute("fillType"))
    }

    @Test
    fun splashThemeOpensAppDirectlyWithoutIcon() {
        val styles = parseXml("src/main/res/values-v31/styles.xml")
        val items = styles
            .getElementsByTagName("item")
            .asElementSequence()
            .associate { it.getAttribute("name") to it.textContent.trim() }

        assertEquals("@color/app_background", items["android:windowSplashScreenBackground"])
        assertEquals("@android:color/transparent", items["android:windowSplashScreenAnimatedIcon"])
        assertEquals("@color/app_background", items["android:windowBackground"])
        assertEquals("true", items["android:windowLightStatusBar"])
        assertEquals("true", items["android:windowLightNavigationBar"])
        assertNull(items["android:windowSplashScreenIconBackgroundColor"])
    }

    @Test
    fun android13LauncherIconsExposeThemedMonochromeMark() {
        listOf(
            "src/main/res/mipmap-anydpi-v33/ic_launcher.xml",
            "src/main/res/mipmap-anydpi-v33/ic_launcher_round.xml",
        ).forEach { path ->
            val icon = parseXml(path)
            val monochrome = icon.getElementsByTagName("monochrome").item(0)
            assertEquals("@drawable/ic_launcher_monochrome", monochrome.androidAttribute("drawable"))
            // long: 主题图标由系统统一着色，资源必须只含白色与透明度，避免旧品牌底色形成实心方块。
            val mark = parseXml("src/main/res/drawable/ic_launcher_monochrome.xml")
            mark.getElementsByTagName("path").asElementSequence().forEach { element ->
                assertEquals("#FFFFFFFF", element.androidAttribute("fillColor"))
            }
        }
    }

    @Test
    fun legacySplashDrawablesAreRemoved() {
        assertFalse(File("src/main/res/drawable/splash_background.xml").exists())
        assertFalse(File("src/main/res/drawable/ic_splash_foreground_dark.xml").exists())
    }
}

private fun parseXml(path: String) = DocumentBuilderFactory.newInstance()
    .apply { isNamespaceAware = true }
    .newDocumentBuilder()
    .parse(File(path))

private fun org.w3c.dom.Node.androidAttribute(name: String): String? {
    return attributes?.getNamedItemNS("http://schemas.android.com/apk/res/android", name)?.nodeValue
        ?: attributes?.getNamedItem("android:$name")?.nodeValue
}

private fun org.w3c.dom.NodeList.asElementSequence(): Sequence<org.w3c.dom.Element> {
    return sequence {
        for (index in 0 until length) {
            val item = item(index)
            if (item is org.w3c.dom.Element) {
                yield(item)
            }
        }
    }
}
