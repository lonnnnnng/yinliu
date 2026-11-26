package com.lonnnnnng.musicplayer.model

import kotlinx.serialization.Serializable

@Serializable
data class ContentSourcePreferences(
    val orderedSourceIds: List<String> = DefaultSourceIds,
    val enabledSourceIds: Set<String> = DefaultSourceIds.toSet(),
    val defaultSourceId: String = DefaultSourceId,
) {
    fun sanitized(availableSources: List<SourceId> = defaultAvailableSources): ContentSourcePreferences {
        val availableIds = availableSources
            .map { it.value.normalizedSourceId() }
            .distinct()
            .ifEmpty { DefaultSourceIds }
        val availableSet = availableIds.toSet()
        val ordered = orderedSourceIds
            .map { it.normalizedSourceId() }
            .filter { it in availableSet }
            .distinct()
            .let { configured -> configured + availableIds.filterNot { it in configured } }
        val enabled = enabledSourceIds
            .map { it.normalizedSourceId() }
            .filter { it in availableSet }
            .toSet()
            .ifEmpty { setOf(defaultSourceId.normalizedSourceId().takeIf { it in availableSet } ?: ordered.first()) }
        val default = defaultSourceId.normalizedSourceId()
            .takeIf { it in enabled }
            ?: ordered.firstOrNull { it in enabled }
            ?: enabled.first()
        return copy(
            orderedSourceIds = ordered,
            enabledSourceIds = enabled,
            defaultSourceId = default,
        )
    }

    fun enabledOrderedSources(availableSources: List<SourceId> = defaultAvailableSources): List<SourceId> {
        val sanitized = sanitized(availableSources)
        return sanitized.orderedSourceIds
            .filter { it in sanitized.enabledSourceIds }
            .map(::SourceId)
    }

    fun orderedSources(availableSources: List<SourceId> = defaultAvailableSources): List<SourceId> {
        return sanitized(availableSources).orderedSourceIds.map(::SourceId)
    }

    fun isEnabled(source: SourceId, availableSources: List<SourceId> = defaultAvailableSources): Boolean {
        return source.value.normalizedSourceId() in sanitized(availableSources).enabledSourceIds
    }

    fun withEnabled(
        source: SourceId,
        enabled: Boolean,
        availableSources: List<SourceId> = defaultAvailableSources,
    ): ContentSourcePreferences {
        val sanitized = sanitized(availableSources)
        val sourceId = source.value.normalizedSourceId()
        val nextEnabled = if (enabled) {
            sanitized.enabledSourceIds + sourceId
        } else {
            sanitized.enabledSourceIds - sourceId
        }
        return sanitized.copy(enabledSourceIds = nextEnabled).sanitized(availableSources)
    }

    fun withDefault(
        source: SourceId,
        availableSources: List<SourceId> = defaultAvailableSources,
    ): ContentSourcePreferences {
        val sanitized = sanitized(availableSources)
        val sourceId = source.value.normalizedSourceId()
        return sanitized.copy(
            enabledSourceIds = sanitized.enabledSourceIds + sourceId,
            defaultSourceId = sourceId,
        )
            .sanitized(availableSources)
    }

    fun moved(
        source: SourceId,
        offset: Int,
        availableSources: List<SourceId> = defaultAvailableSources,
    ): ContentSourcePreferences {
        require(offset == -1 || offset == 1) { "Source move offset must be -1 or 1" }
        val sanitized = sanitized(availableSources)
        val mutableOrder = sanitized.orderedSourceIds.toMutableList()
        val currentIndex = mutableOrder.indexOf(source.value.normalizedSourceId())
        if (currentIndex == -1) return sanitized
        val targetIndex = currentIndex + offset
        if (targetIndex !in mutableOrder.indices) return sanitized
        val target = mutableOrder[targetIndex]
        mutableOrder[targetIndex] = mutableOrder[currentIndex]
        mutableOrder[currentIndex] = target
        return sanitized.copy(orderedSourceIds = mutableOrder).sanitized(availableSources)
    }

    companion object {
        val DefaultSourceIds = listOf("kw", "tx", "wy", "kg", "mg")
        const val DefaultSourceId = "kw"
        val defaultAvailableSources = DefaultSourceIds.map(::SourceId)
    }
}

private fun String.normalizedSourceId(): String = trim().lowercase()
