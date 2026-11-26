package com.lonnnnnng.musicplayer.persistence

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lonnnnnng.musicplayer.userapi.UserApiConfigStore
import com.lonnnnnng.musicplayer.userapi.UserApiUpdateAlert
import java.security.MessageDigest
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private val Context.userApiPreferences by preferencesDataStore(name = "user_api_preferences")

class UserApiPreferences(context: Context) : UserApiConfigStore {
    private val store = context.applicationContext.userApiPreferences

    override suspend fun read(scriptId: String): JsonObject? = store.data.first()[configKey(scriptId)]?.let {
        Json.parseToJsonElement(it) as? JsonObject
    }

    override suspend fun write(scriptId: String, values: JsonObject) {
        // long: 配置只保存用户已确认且脚本接受的值；独立于当前源选择，后台兜底实例也可恢复。
        require(values.size <= 20 && values.toString().length <= 100_000) { "音源配置过大" }
        store.edit { it[configKey(scriptId)] = values.toString() }
    }

    suspend fun wasUpdateDismissed(alert: UserApiUpdateAlert): Boolean =
        store.data.first()[updateKey(alert.scriptId)] == fingerprint(alert.log + "\n" + alert.updateUrl.orEmpty())

    suspend fun dismissUpdate(alert: UserApiUpdateAlert) {
        // long: 相同更新内容跨重载不重复打扰；作者发布新说明或新地址后可再次提示。
        store.edit { it[updateKey(alert.scriptId)] = fingerprint(alert.log + "\n" + alert.updateUrl.orEmpty()) }
    }

    private fun configKey(id: String) = stringPreferencesKey("config_${fingerprint(id)}")
    private fun updateKey(id: String) = stringPreferencesKey("update_${fingerprint(id)}")
    private fun fingerprint(value: String) = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
}
