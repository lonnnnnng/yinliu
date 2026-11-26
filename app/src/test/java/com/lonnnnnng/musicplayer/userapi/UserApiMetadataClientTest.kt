package com.lonnnnnng.musicplayer.userapi

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserApiMetadataClientTest {
    @Test
    fun checksLyricAndPictureCapabilitiesByMusicSource() {
        val client = metadataClient(
            actions = setOf("lyric", "pic"),
        )

        assertTrue(client.supportsLyric(testMusic()))
        assertTrue(client.supportsPicture(testMusic()))
        assertFalse(client.supportsLyric(testMusic(source = "tx")))
        assertFalse(client.supportsPicture(testMusic(source = "tx")))
    }

    @Test
    fun getLyricSendsLxUserApiPayloadAndReturnsValidatedResponse() = runTest {
        val runtime = RecordingRuntime(
            JsonObject(
                mapOf(
                    "lyric" to JsonPrimitive("[00:01.00]Hello"),
                    "tlyric" to JsonPrimitive("[00:01.00]Hello translated"),
                    "rlyric" to JsonPrimitive("[00:01.00]Ni hao"),
                    "lxlyric" to JsonPrimitive("[]"),
                ),
            ),
        )
        val client = metadataClient(runtime = runtime, actions = setOf("lyric"))

        val response = client.getLyric(testMusic())

        assertEquals("[00:01.00]Hello", response.lyric)
        assertEquals("[00:01.00]Hello translated", response.tlyric)
        assertEquals("[00:01.00]Ni hao", response.rlyric)
        assertEquals("[]", response.lxlyric)
        assertEquals(1, runtime.requestCount)
        assertEquals("kw", runtime.lastPayload?.source)
        assertEquals("lyric", runtime.lastPayload?.action)
        assertEquals("", runtime.lastPayload?.info?.type)
        assertEquals("Song", runtime.lastPayload?.info?.musicInfo?.name)
        assertEquals("Singer A / Singer B", runtime.lastPayload?.info?.musicInfo?.singer)
        assertEquals("kw", runtime.lastPayload?.info?.musicInfo?.source)
        assertEquals("song-123", runtime.lastPayload?.info?.musicInfo?.songmid)
        assertEquals("HASH123", runtime.lastPayload?.info?.musicInfo?.hash)
        assertEquals("COPYRIGHT123", runtime.lastPayload?.info?.musicInfo?.copyrightId)
        assertEquals("media-mid", runtime.lastPayload?.info?.musicInfo?.strMediaMid)
        assertEquals("album-mid", runtime.lastPayload?.info?.musicInfo?.albumMid)
        assertEquals("album-id", runtime.lastPayload?.info?.musicInfo?.albumId)
        assertEquals("Album", runtime.lastPayload?.info?.musicInfo?.albumName)
        assertEquals("180", runtime.lastPayload?.info?.musicInfo?.interval)
    }

    @Test
    fun getLyricRejectsMissingCapabilityBeforeCallingRuntime() = runTest {
        val runtime = RecordingRuntime(JsonObject(mapOf("lyric" to JsonPrimitive("ignored"))))
        val client = metadataClient(runtime = runtime, actions = setOf("pic"))

        val error = runCatching {
            client.getLyric(testMusic())
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals("Current source does not support lyric: kw", error?.message)
        assertEquals(0, runtime.requestCount)
    }

    @Test
    fun getLyricRejectsResponsesExceedingLxPreloadLimits() = runTest {
        assertLyricRejected(
            response = JsonObject(mapOf("lyric" to JsonPrimitive("x".repeat(51_201)))),
            expectedMessage = "Lyric is too long",
        )
        assertLyricRejected(
            response = JsonObject(
                mapOf(
                    "lyric" to JsonPrimitive("[00:01.00]ok"),
                    "tlyric" to JsonPrimitive("x".repeat(5_121)),
                ),
            ),
            expectedMessage = "Translated lyric is too long",
        )
        assertLyricRejected(
            response = JsonObject(
                mapOf(
                    "lyric" to JsonPrimitive("[00:01.00]ok"),
                    "rlyric" to JsonPrimitive("x".repeat(5_121)),
                ),
            ),
            expectedMessage = "Romanized lyric is too long",
        )
        assertLyricRejected(
            response = JsonObject(
                mapOf(
                    "lyric" to JsonPrimitive("[00:01.00]ok"),
                    "lxlyric" to JsonPrimitive("x".repeat(8_193)),
                ),
            ),
            expectedMessage = "LX lyric metadata is too long",
        )
    }

    @Test
    fun getPictureUrlSendsLxUserApiPayloadAndReturnsValidatedUrl() = runTest {
        val runtime = RecordingRuntime(JsonPrimitive("https://img.example.test/song.jpg"))
        val client = metadataClient(runtime = runtime, actions = setOf("pic"))

        val url = client.getPictureUrl(testMusic())

        assertEquals("https://img.example.test/song.jpg", url)
        assertEquals(1, runtime.requestCount)
        assertEquals("kw", runtime.lastPayload?.source)
        assertEquals("pic", runtime.lastPayload?.action)
        assertEquals("", runtime.lastPayload?.info?.type)
        assertEquals("song-123", runtime.lastPayload?.info?.musicInfo?.songmid)
    }

    @Test
    fun getPictureUrlRejectsUnsafeOrOversizedUrls() = runTest {
        assertPictureRejected(
            response = JsonPrimitive("file:///sdcard/song.jpg"),
            expectedMessage = "Picture URL must use http or https",
        )
        assertPictureRejected(
            response = JsonPrimitive("https://example.test/" + "x".repeat(2_048)),
            expectedMessage = "Picture URL is too long",
        )
    }

    private fun metadataClient(
        runtime: RecordingRuntime = RecordingRuntime(JsonPrimitive("https://example.test/pic.jpg")),
        actions: Set<String>,
    ) = UserApiMetadataClient(
        runtime = runtime,
        capabilitiesProvider = {
            listOf(
                UserApiCapability(
                    apiId = "test-api",
                    source = SourceId("kw"),
                    actions = actions,
                    qualities = setOf(Quality.K128, Quality.K320),
                ),
            )
        },
        requestTimeoutMs = 0L,
    )

    private suspend fun assertLyricRejected(
        response: JsonElement,
        expectedMessage: String,
    ) {
        val client = metadataClient(
            runtime = RecordingRuntime(response),
            actions = setOf("lyric"),
        )

        val error = runCatching {
            client.getLyric(testMusic())
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(expectedMessage, error?.message)
    }

    private suspend fun assertPictureRejected(
        response: JsonElement,
        expectedMessage: String,
    ) {
        val client = metadataClient(
            runtime = RecordingRuntime(response),
            actions = setOf("pic"),
        )

        val error = runCatching {
            client.getPictureUrl(testMusic())
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(expectedMessage, error?.message)
    }

    private fun testMusic(
        source: String = "kw",
        id: String = "song-123",
    ) = MusicItem(
        id = id,
        source = SourceId(source),
        name = "Song",
        singers = listOf("Singer A", "Singer B"),
        albumName = "Album",
        durationMs = 180_000L,
        artworkUrl = "https://img.example.test/old.jpg",
        qualities = setOf(Quality.K128, Quality.K320),
        sourceExtra = mapOf(
            "songmid" to id,
            "hash" to "HASH123",
            "copyrightId" to "COPYRIGHT123",
            "strMediaMid" to "media-mid",
            "albumMid" to "album-mid",
            "albumId" to "album-id",
        ),
    )

    private class RecordingRuntime(vararg responses: JsonElement) : UserApiRuntime {
        private val responses = ArrayDeque(responses.toList())
        var lastPayload: UserApiRequestPayload? = null
        var requestCount: Int = 0

        override suspend fun load(script: UserApiScript) = error("Not needed")

        override suspend fun requestMusicUrl(payload: UserApiRequestPayload): String {
            error("Not needed")
        }

        override suspend fun request(payload: UserApiRequestPayload): JsonElement {
            lastPayload = payload
            requestCount += 1
            return responses.removeFirst()
        }

        override fun destroy() = Unit
    }
}
