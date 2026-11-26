package com.lonnnnnng.musicplayer.update

import android.app.Instrumentation
import android.content.IntentFilter
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.ui.platform.ComposeView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.lonnnnnng.musicplayer.MainActivity
import com.lonnnnnng.musicplayer.model.AppThemeMode
import com.lonnnnnng.musicplayer.ui.AppUpdateDialog
import com.lonnnnnng.musicplayer.ui.AppUpdateSection
import com.lonnnnnng.musicplayer.ui.MusicAppTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.*
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class AppUpdateDeviceTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private fun prefs() = context.getSharedPreferences("app_updates", 0)

    @Test fun downloadValidateRestoreAndInstallationPermissionRetainReadyPackage(): Unit = runBlocking {
        check(context.packageName.endsWith(".regression"))
        val fixture = File(context.getExternalFilesDir(null), "update-fixture.apk")
        check(fixture.isFile) { "请先推送同 debug 签名、高版本 APK 测试夹具" }
        prefs().edit().clear().putBoolean("auto", false).commit()
        val activity = ActivityScenario.launch(MainActivity::class.java)
        val fixtureVersion = context.packageManager.getPackageArchiveInfo(fixture.absolutePath, 0)?.versionName ?: error("无效 APK 夹具")
        val bytes = fixture.readBytes()
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = if (request.path == "/latest") {
                    MockResponse().setBody(metadata(fixtureVersion, bytes))
                } else MockResponse().setChunkedBody(Buffer().write(bytes), 65536)
            }
            server.start()
            val http = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                chain.proceed(request.newBuilder().url(server.url(if (request.url.encodedPath == "/latest") "/latest" else "/apk")).build())
            }.build()
            val client = AppUpdateClient(http, server.url("/latest").toString(), server.url("/manifest").toString())
            val manager = withContext(Dispatchers.Main) { AppUpdateManager(context, client).also { it.setRoute(UpdateRoute.DIRECT); it.check() } }
            waitUntil { manager.state.value.phase in setOf(UpdatePhase.AVAILABLE, UpdatePhase.ERROR) }
            assertEquals(manager.state.value.message, UpdatePhase.AVAILABLE, manager.state.value.phase)
            android.util.Log.i("YinliuUpdateTest", "metadata-ready")
            assertEquals(fixtureVersion, manager.state.value.release!!.version)
            withContext(Dispatchers.Main) { manager.download(); manager.download(); manager.onForeground(); manager.dismissDialog() }
            waitUntil { manager.state.value.phase in setOf(UpdatePhase.READY, UpdatePhase.ERROR) }
            assertEquals(manager.state.value.message, UpdatePhase.READY, manager.state.value.phase)
            android.util.Log.i("YinliuUpdateTest", "download-ready")
            assertEquals(2, server.requestCount)
            val restored = withContext(Dispatchers.Main) { AppUpdateManager(context, client) }
            assertEquals(UpdatePhase.READY, restored.state.value.phase)
            val apk = File(context.cacheDir, "app-updates/${prefs().getString("readyFile", "")}")
            validateApk(context, apk, restored.state.value.release!!)
            // long: 阻断系统安装跳转，只验证交付的 Intent 与状态，避免回归包真的升级后影响其余测试。
            val action = if (context.packageManager.canRequestPackageInstalls()) android.content.Intent.ACTION_VIEW else Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
            val filter = IntentFilter(action).apply {
                if (action == Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) addDataScheme("package")
                else { addDataScheme("content"); addDataType("application/vnd.android.package-archive") }
            }
            val monitor = Instrumentation.ActivityMonitor(filter, null, true)
            instrumentation.addMonitor(monitor)
            withContext(Dispatchers.Main) { restored.install() }
            android.util.Log.i("YinliuUpdateTest", "install-called: ${restored.state.value.phase} / ${restored.state.value.message}")
            waitUntil { monitor.hits > 0 }
            assertEquals(UpdatePhase.READY, restored.state.value.phase)
            instrumentation.removeMonitor(monitor)
            val afterPermission = withContext(Dispatchers.Main) { AppUpdateManager(context, client) }
            if (!context.packageManager.canRequestPackageInstalls()) {
                withContext(Dispatchers.Main) { afterPermission.onForeground() }
                assertTrue(afterPermission.state.value.dialogVisible)
                assertEquals(UpdatePhase.READY, afterPermission.state.value.phase)
            }
            apk.delete()
        }
        activity.close()
        prefs().edit().clear().putBoolean("auto", false).commit()
    }

    @Test fun currentFailureAndUpdateUiMatchTheme(): Unit = runBlocking {
        check(context.packageName.endsWith(".regression"))
        prefs().edit().clear().putBoolean("auto", false).commit()
        MockWebServer().use { server ->
            server.start()
            val client = AppUpdateClient(apiUrl = server.url("/latest").toString(), manifestUrl = server.url("/manifest").toString())
            val manager = withContext(Dispatchers.Main) { AppUpdateManager(context, client).also { it.setRoute(UpdateRoute.DIRECT) } }
            server.enqueue(MockResponse().setBody(metadata(manager.currentVersion, byteArrayOf(1))))
            withContext(Dispatchers.Main) { manager.check() }
            waitUntil { manager.state.value.phase == UpdatePhase.CURRENT }
            server.enqueue(MockResponse().setResponseCode(503)); server.enqueue(MockResponse().setResponseCode(503))
            withContext(Dispatchers.Main) { manager.check() }
            waitUntil { manager.state.value.phase == UpdatePhase.ERROR }
            assertNotNull(manager.state.value.message)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity -> activity.setContentView(ComposeView(activity).apply {
                    setContent {
                        val state by manager.state.collectAsState()
                        MusicAppTheme(themeMode = AppThemeMode.DARK) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                                AppUpdateSection(state, manager)
                            }
                            if (state.dialogVisible) AppUpdateDialog(state, manager)
                        }
                    }
                }) }
                delay(500)
                val texts = mutableListOf<String>()
                fun collect(node: android.view.accessibility.AccessibilityNodeInfo) {
                    node.text?.let { texts += it.toString() }
                    repeat(node.childCount) { node.getChild(it)?.let(::collect) }
                }
                waitUntil {
                    texts.clear()
                    if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.clearCache()
                    instrumentation.uiAutomation.rootInActiveWindow?.let(::collect)
                    texts.any { "检查更新" in it } && texts.any { "自动检查更新" in it }
                }
            }
        }
        prefs().edit().clear().commit()
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeout(25_000) { while (!condition()) delay(50) }
    }
    private fun metadata(version: String, bytes: ByteArray) = buildJsonObject {
        put("tag_name", "v$version"); put("body", "改善聆听体验\n修复已知问题")
        putJsonArray("assets") { add(buildJsonObject {
            put("name", "yinliu-v$version-release.apk"); put("size", bytes.size)
            put("digest", "sha256:" + MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
            put("browser_download_url", "$UpdateRepository/releases/download/v$version/yinliu-v$version-release.apk")
        }) }
    }.toString()
}
