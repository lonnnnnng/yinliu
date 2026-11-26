package com.lonnnnnng.musicplayer.update

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class AppUpdateTest {
    @get:Rule val folder = TemporaryFolder()
    private fun json(version: String = "1.0.1", name: String = "yinliu-v$version-release.apk", prerelease: Boolean = false, digest: String = "sha256:" + "a".repeat(64)) = buildJsonObject {
        put("tag_name", "v$version"); put("body", "更新说明"); put("prerelease", prerelease)
        putJsonArray("assets") { add(buildJsonObject {
            put("name", name); put("size", 20); put("digest", digest)
            put("browser_download_url", "$UpdateRepository/releases/download/v$version/$name")
        }) }
    }.toString()

    @Test fun versionsCompareNumericallyAndRejectPreviewGarbage() {
        assertTrue(compareVersions("v1.10.0", "1.9.99") > 0)
        assertEquals(0, compareVersions("1.0", "1.0.0"))
        assertTrue(compareVersions("1.0.0", "1.0.1") < 0)
        listOf("", "1.0.1-beta", "latest", "1.0/../bad", "1.999999999999999999999999").forEach {
            assertTrue(runCatching { versionParts(it) }.isFailure)
        }
    }
    @Test fun onlyOfficialNamedAssetWithDigestCanBeInstalled() {
        val valid = parseAppRelease(json())
        assertNotNull(valid.apkUrl)
        assertEquals("1.0.1", valid.version)
        assertNull(parseAppRelease(json(name = "other.apk")).apkUrl)
        assertNull(parseAppRelease(json(digest = "")).apkUrl)
        assertNull(parseAppRelease(json().replace("https://github.com", "https://evil.example")).apkUrl)
        assertTrue(runCatching { parseAppRelease(json(prerelease = true)) }.isFailure)
    }
    @Test fun routesPreserveOriginalAndDeduplicateFallbacks() {
        val raw = "$UpdateRepository/releases/download/v1.0.1/yinliu-v1.0.1-release.apk"
        assertEquals(listOf(raw), updateCandidates(raw, UpdateRoute.DIRECT))
        assertEquals(UpdateRoute.PROXY.prefix + raw, updateCandidates(raw, UpdateRoute.PROXY).first())
        assertEquals(3, updateCandidates(raw, UpdateRoute.AUTO).distinct().size)
    }
    @Test fun checkFallsBackToManifestAndDoesNotMislabelFailureAsLatest() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(500))
            server.enqueue(MockResponse().setBody(Json.encodeToString(AppRelease.serializer(), AppRelease("1.0.1", "说明", ""))))
            val client = AppUpdateClient(apiUrl = server.url("/latest").toString(), manifestUrl = server.url("/update.json").toString())
            assertEquals("1.0.1", client.latest(UpdateRoute.DIRECT).version)
            assertEquals(2, server.requestCount)
            server.enqueue(MockResponse().setResponseCode(404)); server.enqueue(MockResponse().setBody("html error"))
            assertTrue(runCatching { client.latest(UpdateRoute.DIRECT) }.isFailure)
        }
    }
    @Test fun streamedDownloadChecksSizeAndHashEvenWithUnknownContentLength() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val bytes = ByteArray(128_000) { (it % 250).toByte() }
            val release = release(server.url("/app.apk").toString(), bytes)
            server.enqueue(MockResponse().setChunkedBody(Buffer().write(bytes), 4096))
            var progress = 0L
            val result = AppUpdateClient().download(release, folder.root, UpdateRoute.DIRECT) { read, total ->
                progress = read; assertEquals(bytes.size.toLong(), total)
            }
            assertArrayEquals(bytes, result.readBytes()); assertEquals(bytes.size.toLong(), progress)
            assertFalse(folder.root.listFiles()!!.any { it.extension == "part" })
            server.enqueue(MockResponse().setBody(Buffer().write(bytes)))
            assertTrue(runCatching { AppUpdateClient().download(release.copy(sha256 = "0".repeat(64)), folder.root, UpdateRoute.DIRECT) { _, _ -> } }.isFailure)
            server.enqueue(MockResponse().setBody("truncated"))
            assertTrue(runCatching { AppUpdateClient().download(release, folder.root, UpdateRoute.DIRECT) { _, _ -> } }.isFailure)
            assertFalse(folder.root.listFiles()!!.any { it.extension == "part" })
        }
    }
    @Test fun cancellationStopsBodyAndRemovesPartialFile() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val bytes = ByteArray(128_000) { 1 }
            server.enqueue(MockResponse().setBody(Buffer().write(bytes)).throttleBody(1024, 1, TimeUnit.SECONDS))
            val client = OkHttpClient()
            val job = launch(Dispatchers.IO) { AppUpdateClient(client).download(release(server.url("/slow").toString(), bytes), folder.root, UpdateRoute.DIRECT) { _, _ -> } }
            withTimeout(5_000) { while (server.requestCount == 0) delay(10) }
            job.cancelAndJoin()
            withTimeout(5_000) { while (client.dispatcher.runningCallsCount() > 0) delay(10) }
            assertTrue(folder.root.listFiles().orEmpty().isEmpty())
        }
    }
    private fun release(url: String, bytes: ByteArray) = AppRelease("1.0.1", "", "", url, bytes.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
}
