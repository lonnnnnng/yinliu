package com.lonnnnnng.musicplayer.playback

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.playbackIdentityKey
import com.lonnnnnng.musicplayer.resolver.MusicResolvePolicy

class PlaybackErrorRetryTracker(
    private val maxEntries: Int = 50,
    private val cooldownMs: Long = MusicResolvePolicy.FAILURE_COOLDOWN_MS,
    private val nowProvider: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val retries = linkedMapOf<Key, Long>()
    init { require(maxEntries > 0 && cooldownMs > 0) }

    fun shouldRetry(
        music: MusicItem,
        failedUrl: String?,
        resolverSourceId: String? = null,
        requestedQuality: Quality = Quality.K320,
    ): Boolean {
        val now = nowProvider()
        retries.entries.removeAll { it.value <= now }
        // long: 多个 JS 源可能返回同一 CDN 地址，各源仍须有一次失败收尾机会，才能继续尝试后续源。
        val key = Key(music.playbackIdentityKey(), requestedQuality, resolverSourceId, failedUrl)
        if (key in retries) return false
        retries[key] = now + cooldownMs
        while (retries.size > maxEntries) retries.remove(retries.keys.first())
        return true
    }

    fun clear() {
        retries.clear()
    }

    private data class Key(val music: String, val quality: Quality, val apiId: String?, val url: String?)
}
