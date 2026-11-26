package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.TypeConverter
import com.lonnnnnng.musicplayer.model.Quality
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter
    fun qualityToString(value: Quality?): String? {
        return value?.name
    }

    @TypeConverter
    fun stringToQuality(value: String?): Quality? {
        return value?.let { rawValue ->
            runCatching { Quality.valueOf(rawValue) }
                .getOrNull()
                ?: Quality.fromLxName(rawValue)
        }
    }

    @TypeConverter
    fun listToJson(value: List<String>): String {
        return json.encodeToString(ListSerializer(String.serializer()), value)
    }

    @TypeConverter
    fun jsonToStringList(value: String): List<String> {
        return json.decodeFromString(ListSerializer(String.serializer()), value)
    }

    @TypeConverter
    fun qualitySetToJson(value: Set<Quality>): String {
        return json.encodeToString(SetSerializer(Quality.serializer()), value)
    }

    @TypeConverter
    fun jsonToQualitySet(value: String): Set<Quality> {
        return json.decodeFromString(SetSerializer(Quality.serializer()), value)
    }

    @TypeConverter
    fun stringMapToJson(value: Map<String, String>): String {
        return json.encodeToString(MapSerializer(String.serializer(), String.serializer()), value)
    }

    @TypeConverter
    fun jsonToStringMap(value: String): Map<String, String> {
        return json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), value)
    }

    private companion object {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
