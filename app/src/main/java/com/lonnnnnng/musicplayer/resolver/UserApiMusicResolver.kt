package com.lonnnnnng.musicplayer.resolver

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.ResolvedMusicUrl
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.source.AlternateMusicCandidateProvider
import com.lonnnnnng.musicplayer.userapi.UserApiCapability
import com.lonnnnnng.musicplayer.userapi.UserApiRequestInfo
import com.lonnnnnng.musicplayer.userapi.UserApiRequestPayload
import com.lonnnnnng.musicplayer.userapi.UserApiRuntime
import com.lonnnnnng.musicplayer.userapi.toUserApiMusicInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

class UserApiMusicResolver(
    private val runtime: UserApiRuntime,
    private val capabilitiesProvider: () -> List<UserApiCapability>,
    private val urlCacheStore: MusicUrlCacheStore? = null,
    private val alternateMusicCandidateProvider: AlternateMusicCandidateProvider? = null,
    private val toggleTargetSourcesProvider: (() -> List<SourceId>)? = null,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val cacheTtlMs: Long = 30 * 60 * 1000L,
    private val maxRetries: Int = 1,
    private val retryDelayMs: Long = 500L,
    private val requestTimeoutMs: Long = 15_000L,
    private val maxToggleCandidates: Int = 5,
) : MusicResolver {
    private val urlCache = LinkedHashMap<CacheKey, CacheEntry>()

    override suspend fun resolve(
        music: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean,
        allowToggleSource: Boolean,
    ): ResolvedMusicUrl {
        val capabilities = capabilitiesProvider()
        return try {
            resolveDirect(
                music = music,
                preferredQuality = preferredQuality,
                refresh = refresh,
                capabilities = capabilities,
                toggled = false,
            )
        } catch (primaryError: Throwable) {
            if (primaryError is CancellationException) throw primaryError
            if (!allowToggleSource) throw primaryError
            resolveToggleSource(
                original = music,
                preferredQuality = preferredQuality,
                refresh = refresh,
                capabilities = capabilities,
                primaryError = primaryError,
            )
        }
    }

    override suspend fun invalidate(
        music: MusicItem,
        quality: Quality,
        url: String,
        resolverSourceId: String?,
    ) {
        val sourceId = resolverSourceId?.takeIf { it.isNotBlank() }
        val iterator = urlCache.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (
                entry.key.musicId == music.id &&
                entry.key.source == music.source.value &&
                entry.key.quality == quality &&
                (sourceId == null || entry.key.resolverSourceId == sourceId) &&
                entry.value.url == url
            ) {
                iterator.remove()
            }
        }
        urlCacheStore?.deleteCachedUrl(music, quality, sourceId, url)
    }

    private suspend fun resolveDirect(
        music: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean,
        capabilities: List<UserApiCapability>,
        toggled: Boolean,
    ): ResolvedMusicUrl {
        val capability = capabilities
            .firstOrNull { capability ->
                capability.source == music.source && "musicUrl" in capability.actions
            }
            ?: error("Current source does not support musicUrl: ${music.source.value}")

        val quality = pickQuality(preferredQuality, music, capability)
            ?: error("Current source does not support requested quality: ${preferredQuality.lxName}")
        val resolverSourceId = capability.apiId

        val cacheKey = CacheKey(music.id, music.source.value, quality, resolverSourceId)
        val cachedUrl = urlCache[cacheKey]
        if (!refresh && cachedUrl != null && cachedUrl.expireAt > nowProvider()) {
            return ResolvedMusicUrl(
                music = music,
                url = cachedUrl.url,
                quality = quality,
                fromCache = true,
                toggled = toggled,
                resolverSourceId = resolverSourceId,
            )
        }
        val persistedUrl = if (!refresh) {
            urlCacheStore?.getCachedUrl(music, quality, resolverSourceId)
        } else {
            null
        }
        if (persistedUrl != null && persistedUrl.expireAt > nowProvider()) {
            urlCache[cacheKey] = CacheEntry(
                url = persistedUrl.url,
                expireAt = persistedUrl.expireAt,
            )
            trimCache()
            return ResolvedMusicUrl(
                music = music,
                url = persistedUrl.url,
                quality = quality,
                fromCache = true,
                toggled = toggled,
                resolverSourceId = resolverSourceId,
            )
        }

        val payload = UserApiRequestPayload(
            source = music.source.value,
            action = "musicUrl",
            info = UserApiRequestInfo(
                type = quality.lxName,
                musicInfo = music.toUserApiMusicInfo(),
            ),
        )
        val url = requestWithRetry(payload)
        validateResolvedUrl(url)
        val expireAt = nowProvider() + cacheTtlMs
        urlCache[cacheKey] = CacheEntry(url = url, expireAt = expireAt)
        urlCacheStore?.putCachedUrl(music, quality, resolverSourceId, url, cacheTtlMs)
        trimCache()
        return ResolvedMusicUrl(
            music = music,
            url = url,
            quality = quality,
            fromCache = false,
            toggled = toggled,
            resolverSourceId = resolverSourceId,
        )
    }

    private suspend fun resolveToggleSource(
        original: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean,
        capabilities: List<UserApiCapability>,
        primaryError: Throwable,
    ): ResolvedMusicUrl {
        val targetSources = capabilities
            .asSequence()
            .filter { "musicUrl" in it.actions }
            .map { it.source }
            .filter { it != original.source }
            .filterEnabledToggleTarget()
            .distinctBy { it.value }
            .toList()
        if (targetSources.isEmpty()) throw primaryError

        val candidates = findToggleCandidates(original, targetSources)
        if (candidates.isEmpty()) throw primaryError

        for (candidate in candidates) {
            try {
                return resolveDirect(
                    music = candidate,
                    preferredQuality = preferredQuality,
                    refresh = refresh,
                    capabilities = capabilities,
                    toggled = true,
                )
            } catch (candidateError: Throwable) {
                if (candidateError is CancellationException) throw candidateError
                primaryError.addSuppressed(candidateError)
            }
        }
        throw primaryError
    }

    private fun Sequence<SourceId>.filterEnabledToggleTarget(): Sequence<SourceId> {
        val enabledTargets = toggleTargetSourcesProvider?.invoke()?.map { it.value }?.toSet()
            ?: return this
        return filter { it.value in enabledTargets }
    }

    private suspend fun findToggleCandidates(
        original: MusicItem,
        targetSources: List<SourceId>,
    ): List<MusicItem> {
        val supportedSourceIds = targetSources.map { it.value }.toSet()
        val candidates = alternateMusicCandidateProvider
            ?.findAlternatives(original, targetSources)
            .orEmpty()
        return ToggleSourceMatcher.rank(original, candidates)
            .filter { it.source.value in supportedSourceIds }
            .take(maxToggleCandidates)
    }

    private fun pickQuality(
        preferredQuality: Quality,
        music: MusicItem,
        capability: UserApiCapability,
    ): Quality? {
        val allowed = if (music.qualities.isEmpty()) {
            capability.qualities
        } else {
            music.qualities.intersect(capability.qualities)
        }
        if (preferredQuality in allowed) return preferredQuality
        return qualityFallbackOrder
            .dropWhile { it != preferredQuality }
            .firstOrNull { it in allowed }
            ?: qualityFallbackOrder.firstOrNull { it in allowed }
    }

    private suspend fun requestWithRetry(payload: UserApiRequestPayload): String {
        var lastError: Throwable? = null
        repeat(maxRetries + 1) { attempt ->
            try {
                return requestMusicUrlWithTimeout(payload)
            } catch (error: Throwable) {
                // long: 用户切歌或运行时销毁后必须立刻结束，不再对已取消的脚本发起重试。
                if (error is CancellationException) throw error
                lastError = error
                // long: 同步执行被抢占会使会话作废，再次请求同一闭包只会失败；交给外层换源或新建会话。
                if (!runtime.isReadyForRequests) throw error
                if (attempt >= maxRetries) return@repeat
                val delayMs = if (error.message?.contains("too many requests", ignoreCase = true) == true) {
                    retryDelayMs * 2
                } else {
                    retryDelayMs
                }
                if (delayMs > 0) delay(delayMs)
            }
        }
        throw lastError ?: error("User api request failed")
    }

    private suspend fun requestMusicUrlWithTimeout(payload: UserApiRequestPayload): String {
        if (requestTimeoutMs <= 0L) return runtime.requestMusicUrl(payload)
        return withTimeoutOrNull(requestTimeoutMs) {
            runtime.requestMusicUrl(payload)
        } ?: error("Music URL request timed out after ${requestTimeoutMs}ms")
    }

    private fun validateResolvedUrl(url: String) {
        require(url.length <= maxUrlLength) { "Resolved URL is too long" }
        require(url.startsWith("http://") || url.startsWith("https://")) {
            "Resolved URL must use http or https"
        }
    }

    private fun trimCache() {
        val iterator = urlCache.entries.iterator()
        while (urlCache.size > maxCacheSize && iterator.hasNext()) {
            iterator.next()
            iterator.remove()
        }
    }

    companion object {
        private const val maxCacheSize = 100
        private const val maxUrlLength = 4096

        private val qualityFallbackOrder = listOf(
            Quality.FLAC_24BIT,
            Quality.FLAC,
            Quality.K320,
            Quality.K128,
        )
    }

    private data class CacheKey(
        val musicId: String,
        val source: String,
        val quality: Quality,
        val resolverSourceId: String,
    )

    private data class CacheEntry(
        val url: String,
        val expireAt: Long,
    )
}
