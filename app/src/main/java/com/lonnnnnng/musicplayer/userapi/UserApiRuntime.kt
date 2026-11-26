package com.lonnnnnng.musicplayer.userapi

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

interface UserApiRuntime {
    val isReadyForRequests: Boolean get() = true
    suspend fun load(script: UserApiScript): UserApiLoadResult

    suspend fun requestMusicUrl(payload: UserApiRequestPayload): String

    suspend fun request(payload: UserApiRequestPayload): JsonElement {
        return JsonPrimitive(requestMusicUrl(payload))
    }

    fun destroy()
}
