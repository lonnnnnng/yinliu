package com.lonnnnnng.musicplayer.userapi

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class UserApiHttpBridgeTest {
    private val server = MockWebServer()
    private val bridge = UserApiHttpBridge(OkHttpClient())
    @Before fun start() { server.start() }
    @After fun stop() { server.shutdown() }
    private fun call(options: UserApiHttpOptions = UserApiHttpOptions()) =
        bridge.newCall(UserApiHttpRequest(1, server.url("/").toString(), options))

    @Test fun appliesDefaultAndCappedTotalTimeout() {
        assertEquals(20_000L, TimeUnit.NANOSECONDS.toMillis(call().timeout().timeoutNanos()))
        assertEquals(60_000L, TimeUnit.NANOSECONDS.toMillis(call(UserApiHttpOptions(timeout = 90_000)).timeout().timeoutNanos()))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val start = System.nanoTime()
        assertThrows(IOException::class.java) { call(UserApiHttpOptions(timeout = 150)).execute() }
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 3_000)
    }

    @Test fun timeoutAlsoStopsStreamingResponseBody() {
        server.enqueue(MockResponse().setBody("0123456789").throttleBody(1, 1, TimeUnit.SECONDS))
        assertThrows(IOException::class.java) {
            bridge.readResponse(call(UserApiHttpOptions(timeout = 150)).execute(), false)
        }
    }

    @Test fun supportsJsonFormAndBinaryBodies() {
        server.enqueue(MockResponse().setBody("{}"))
        call(UserApiHttpOptions(method = "POST", body = buildJsonObject { put("name", "中文") })).execute().close()
        val json = server.takeRequest()
        assertEquals("{\"name\":\"中文\"}", json.body.readUtf8())
        assertTrue(json.getHeader("Content-Type")!!.startsWith("application/json"))
        server.enqueue(MockResponse())
        call(UserApiHttpOptions(method = "POST", form = buildJsonObject { put("q", "a+b c") })).execute().close()
        assertEquals("q=a%2Bb%20c", server.takeRequest().body.readUtf8())
        server.enqueue(MockResponse())
        call(UserApiHttpOptions(method = "POST", bodyBase64 = "AH+A/w==")).execute().close()
        assertArrayEquals(byteArrayOf(0, 127, -128, -1), server.takeRequest().body.readByteArray())
    }

    @Test fun keepsResponseStatusHeadersCharsetAndBinary() {
        server.enqueue(MockResponse().setResponseCode(418).setHeader("X-Test", "value")
            .setHeader("Content-Type", "text/plain; charset=ISO-8859-1").setBody(Buffer().writeByte(0xe9)))
        val text = bridge.readResponse(call().execute(), false)
        assertEquals(418, text.statusCode)
        assertEquals("é", text.bodyText)
        assertEquals("value", text.headers.entries.first { it.key.equals("X-Test", true) }.value)
        server.enqueue(MockResponse().setBody(Buffer().write(byteArrayOf(0, 127, -128, -1))))
        assertEquals("AH+A/w==", bridge.readResponse(call().execute(), true).bodyBase64)
    }

    @Test fun rejectsResponseAboveMemoryLimit() {
        server.enqueue(MockResponse().setHeader("Content-Length", 16 * 1024 * 1024 + 1))
        assertThrows(IOException::class.java) { bridge.readResponse(call().execute(), false) }
    }
}
