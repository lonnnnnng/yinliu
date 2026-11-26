package com.lonnnnnng.musicplayer.userapi

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Serializable
data class UserApiConfigField(
    val key: String,
    val type: String = "input",
    val title: String = "",
    val placeholder: String = "",
    val description: String = "",
    val value: String = "",
)

@Serializable
data class UserApiConfigView(
    val id: Long,
    val title: String,
    val config: List<UserApiConfigField>,
    val session: String = "",
)

@Serializable
data class UserApiConfigResult(val result: Boolean, val message: String = "")

data class UserApiUpdateAlert(
    val scriptId: String,
    val scriptName: String,
    val log: String,
    val updateUrl: String?,
)

interface UserApiConfigStore {
    suspend fun read(scriptId: String): JsonObject?
    suspend fun write(scriptId: String, values: JsonObject)
}

internal fun safeUserApiUpdateUrl(value: String?): String? = value
    ?.takeIf { it.length <= 1024 }
    ?.toHttpUrlOrNull()
    ?.takeIf { it.username.isEmpty() && it.password.isEmpty() }
    ?.toString()
