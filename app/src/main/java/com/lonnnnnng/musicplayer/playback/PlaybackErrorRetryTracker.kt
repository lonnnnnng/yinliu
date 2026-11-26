package com.lonnnnnng.musicplayer.playback

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.playbackIdentityKey
import com.lonnnnnng.musicplayer.resolver.MusicResolvePolicy

class PlaybackErrorRetryTracker(
    private val maxEntries: Int = 50,
    private val cooldownMs: Long = MusicResolvePolicy.FAILURE_COOLDOWN_MS,
    private val nowProvider: () -> Long = { System.nanoTime() / 1_000_000 },
    private val cooldownMsProvider: (() -> Long)? = null,
) {
    private val retries = linkedMapOf<Key, Long>()
    private val trackRetries = linkedMapOf<Pair<String, Quality>, Pair<Int, Long>>()
    init { require(maxEntries > 0 && cooldownMs > 0) }

    fun shouldRetry(
        music: MusicItem,
        failedUrl: String?,
        resolverSourceId: String? = null,
        requestedQuality: Quality = Quality.K320,
        maxAttempts: Int = Int.MAX_VALUE,
    ): Boolean {
        val now = nowProvider()
        retries.entries.removeAll { it.value <= now }
        trackRetries.entries.removeAll { it.value.second <= now }
        // long: 多个 JS 源可能返回同一 CDN 地址，各源仍须有一次失败收尾机会，才能继续尝试后续源。
        val key = Key(music.playbackIdentityKey(), requestedQuality, resolverSourceId, failedUrl)
        if (key in retries) return false
        // long: 地址不断变化也不能无限恢复同一首；次数按原曲累计，重复地址仍只允许恢复一次。
        val trackKey = music.playbackIdentityKey() to requestedQuality
        val attempts = trackRetries[trackKey]?.first ?: 0
        if (attempts >= maxAttempts) return false
        val expires = now + (cooldownMsProvider?.invoke() ?: cooldownMs).coerceAtLeast(1L)
        retries[key] = expires
        trackRetries[trackKey] = attempts + 1 to expires
        while (retries.size > maxEntries) retries.remove(retries.keys.first())
        while (trackRetries.size > maxEntries) trackRetries.remove(trackRetries.keys.first())
        return true
    }

    fun clear() {
        retries.clear()
        trackRetries.clear()
    }

    private data class Key(val music: String, val quality: Quality, val apiId: String?, val url: String?)
}
