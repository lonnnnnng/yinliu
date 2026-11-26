package com.lonnnnnng.musicplayer.userapi

import com.lonnnnnng.musicplayer.model.MusicItem
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement

class UserApiMetadataClient(
    private val runtime: UserApiRuntime,
    private val capabilitiesProvider: () -> List<UserApiCapability>,
    private val requestTimeoutMs: Long = 15_000L,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    },
) {
    fun supportsLyric(music: MusicItem): Boolean {
        return supportsAction(music, LyricAction)
    }

    fun supportsPicture(music: MusicItem): Boolean {
        return supportsAction(music, PictureAction)
    }

    suspend fun getLyric(music: MusicItem): UserApiLyricResponse {
        requireCapability(music, LyricAction)
        val response = json.decodeFromJsonElement<UserApiLyricResponse>(
            requestWithTimeout(buildPayload(music, LyricAction)),
        )
        validateLyric(response)
        return response
    }

    suspend fun getPictureUrl(music: MusicItem): String {
        requireCapability(music, PictureAction)
        val value = requestWithTimeout(buildPayload(music, PictureAction))
        val url = (value as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.contentOrNull
            ?: error("User api returned invalid picture URL")
        validatePictureUrl(url)
        return url
    }

    private fun supportsAction(
        music: MusicItem,
        action: String,
    ): Boolean {
        return capabilitiesProvider().any { capability ->
            capability.source == music.source && action in capability.actions
        }
    }

    private fun requireCapability(
        music: MusicItem,
        action: String,
    ) {
        require(supportsAction(music, action)) {
            "Current source does not support $action: ${music.source.value}"
        }
    }

    private fun buildPayload(
        music: MusicItem,
        action: String,
    ): UserApiRequestPayload {
        return UserApiRequestPayload(
            source = music.source.value,
            action = action,
            info = UserApiRequestInfo(
                type = "",
                musicInfo = music.toUserApiMusicInfo(),
            ),
        )
    }

    private suspend fun requestWithTimeout(payload: UserApiRequestPayload): JsonElement {
        if (requestTimeoutMs <= 0L) return runtime.request(payload)
        return withTimeoutOrNull(requestTimeoutMs) {
            runtime.request(payload)
        } ?: error("User api ${payload.action} request timed out after ${requestTimeoutMs}ms")
    }

    private fun validateLyric(response: UserApiLyricResponse) {
        require(response.lyric.length <= MaxLyricLength) { "Lyric is too long" }
        require(response.tlyric == null || response.tlyric.length <= MaxTranslatedLyricLength) {
            "Translated lyric is too long"
        }
        require(response.rlyric == null || response.rlyric.length <= MaxRomanizedLyricLength) {
            "Romanized lyric is too long"
        }
        require(response.lxlyric == null || response.lxlyric.length <= MaxLxLyricLength) {
            "LX lyric metadata is too long"
        }
    }

    private fun validatePictureUrl(url: String) {
        require(url.length <= MaxPictureUrlLength) { "Picture URL is too long" }
        require(url.startsWith("http://") || url.startsWith("https://")) {
            "Picture URL must use http or https"
        }
    }

    companion object {
        private const val LyricAction = "lyric"
        private const val PictureAction = "pic"
        private const val MaxLyricLength = 51_200
        private const val MaxTranslatedLyricLength = 5_120
        private const val MaxRomanizedLyricLength = 5_120
        private const val MaxLxLyricLength = 8_192
        private const val MaxPictureUrlLength = 2_048
    }
}
