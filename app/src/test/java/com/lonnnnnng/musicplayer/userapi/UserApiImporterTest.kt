package com.lonnnnnng.musicplayer.userapi

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserApiImporterTest {
    @Test
    fun importsAndParsesScriptFromHttpUrl() = runTest {
        val requestedUrls = mutableListOf<String>()
        val importer = UserApiImporter(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url.toString()
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(testScript.toResponseBody("application/javascript".toMediaType()))
                        .build()
                }
                .build(),
        )

        val script = importer.importFromUrl("https://source.example.test/latest.js")

        assertEquals("Online Test Source", script.name)
        assertEquals(listOf("https://source.example.test/latest.js"), requestedUrls)
    }

    @Test
    fun rejectsUnsupportedUrlScheme() = runTest {
        val importer = UserApiImporter()

        val error = runCatching {
            importer.importFromUrl("file:///sdcard/source.js")
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun rejectsOversizedScript() = runTest {
        val importer = UserApiImporter(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(testScript.toResponseBody("application/javascript".toMediaType()))
                        .build()
                }
                .build(),
            maxScriptChars = 8,
        )

        val error = runCatching {
            importer.importFromUrl("https://source.example.test/latest.js")
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    private val testScript = """
        /*!
         * @name Online Test Source
         * @description Test source
         * @version 1.0.0
         * @author Test
         */
        const { EVENT_NAMES, send } = globalThis.lx
        send(EVENT_NAMES.inited, { sources: {} })
    """.trimIndent()
}
