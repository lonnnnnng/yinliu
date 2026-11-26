package com.lonnnnnng.musicplayer.playback

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.playbackIdentityKey
import com.lonnnnnng.musicplayer.resolver.MusicResolvePolicy

class PlaybackResolverFailureTracker(
    private val maxEntries: Int = 50,
    private val cooldownMs: Long = MusicResolvePolicy.FAILURE_COOLDOWN_MS,
    private val nowProvider: () -> Long = { System.nanoTime() / 1_000_000 },
    private val cooldownMsProvider: (() -> Long)? = null,
) {
    private val failures = linkedMapOf<Key, MutableMap<String, Long>>()

    init { require(maxEntries > 0 && cooldownMs > 0) }

    fun markFailed(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String,
    ) {
        if (resolverSourceId.isBlank()) return
        pruneExpired()
        val key = music.failureKey(quality)
        val failedSources = failures.remove(key) ?: linkedMapOf()
        failedSources[resolverSourceId] = nowProvider() + (cooldownMsProvider?.invoke() ?: cooldownMs).coerceAtLeast(1L)
        failures[key] = failedSources
        while (failures.size > maxEntries) {
            failures.remove(failures.keys.first())
        }
    }

    fun skippedResolverSourceIds(
        music: MusicItem,
        quality: Quality,
    ): Set<String> {
        pruneExpired()
        return failures[music.failureKey(quality)]?.keys?.toSet().orEmpty()
    }

    fun clear() {
        failures.clear()
    }

    private fun pruneExpired() {
        // long: 每个源独立到期；查询不延长冷却，系统改时间也不会让失败源永久被跳过。
        val now = nowProvider()
        failures.values.forEach { sources -> sources.entries.removeAll { it.value <= now } }
        failures.entries.removeAll { it.value.isEmpty() }
    }

    private fun MusicItem.failureKey(quality: Quality): Key {
        return Key(playbackIdentityKey(), quality)
    }

    private data class Key(
        val musicKey: String,
        val quality: Quality,
    )
}
