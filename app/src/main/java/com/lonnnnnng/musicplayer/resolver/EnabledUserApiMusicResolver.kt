package com.lonnnnnng.musicplayer.resolver

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.ResolvedMusicUrl
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.model.playbackIdentityKey
import com.lonnnnnng.musicplayer.persistence.SavedUserApi
import com.lonnnnnng.musicplayer.source.AlternateMusicCandidateProvider
import com.lonnnnnng.musicplayer.userapi.QuickJsUserApiRuntime
import com.lonnnnnng.musicplayer.userapi.UserApiCapability
import com.lonnnnnng.musicplayer.userapi.UserApiRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

class EnabledUserApiMusicResolver(
    private val currentRuntime: UserApiRuntime,
    private val currentApiIdProvider: () -> String?,
    private val currentCapabilitiesProvider: () -> List<UserApiCapability>,
    private val enabledUserApisProvider: suspend () -> List<SavedUserApi>,
    private val runtimeFactory: () -> UserApiRuntime = { QuickJsUserApiRuntime() },
    private val urlCacheStore: MusicUrlCacheStore? = null,
    private val alternateMusicCandidateProvider: AlternateMusicCandidateProvider? = null,
    private val toggleTargetSourcesProvider: (() -> List<SourceId>)? = null,
    private val skippedUserApiIdsProvider: (MusicItem, Quality) -> Set<String> = { _, _ -> emptySet() },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val cacheTtlMs: Long = 30 * 60 * 1000L,
    private val maxRetries: Int = 1,
    private val retryDelayMs: Long = 500L,
    private val requestTimeoutMs: Long = 15_000L,
    private val totalTimeoutMs: Long = MusicResolvePolicy.TOTAL_TIMEOUT_MS,
    private val sourceAttemptTimeoutMs: Long = MusicResolvePolicy.SOURCE_ATTEMPT_TIMEOUT_MS,
    private val maxToggleCandidates: Int = 5,
    private val settingsProvider: (() -> MusicResolveSettings)? = null,
) : MusicResolver {
    init { require(totalTimeoutMs > 0 && sourceAttemptTimeoutMs > 0 && maxToggleCandidates > 0) }

    override suspend fun resolve(
        music: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean,
        allowToggleSource: Boolean,
    ): ResolvedMusicUrl {
        val settings = currentCoroutineContext()[ResolveSettingsContext]?.settings ?: settingsProvider?.invoke()?.sanitized()
        // long: 总期限包含读取源、初始化、源内重试、跨平台搜索及候选解析，不能每换一个源重新计时。
        val timeoutMs = settings?.totalBudgetMs ?: totalTimeoutMs
        return withTimeoutOrNull(timeoutMs) {
            resolveWithinBudget(music, preferredQuality, refresh, allowToggleSource, settings)
        } ?: throw MusicResolveTimeoutException(timeoutMs)
    }

    private suspend fun resolveWithinBudget(
        music: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean,
        allowToggleSource: Boolean,
        settings: MusicResolveSettings?,
    ): ResolvedMusicUrl {
        val orderedApis = orderedEnabledApis()
        val skippedIds = skippedUserApiIdsProvider(music, preferredQuality)
        val apis = orderedApis.filterNot { it.script.id in skippedIds }
        if (apis.isEmpty()) {
            if (orderedApis.isEmpty()) error("没有启用的播放解析源，请先在播放解析源页面启用或导入解析源")
            error("这首歌的启用解析源都在失败冷却期内，请冷却结束后重试")
        }
        var firstError: Throwable? = null
        val sourceTimeoutMs = settings?.sourceTimeoutMs ?: sourceAttemptTimeoutMs
        val requestsPerApi = settings?.requestsPerSource?.minus(1) ?: maxRetries
        val requestRetryDelayMs = settings?.retryDelayMs ?: retryDelayMs
        val requestDeadlineMs = settings?.requestTimeoutMs ?: requestTimeoutMs
        val alternateCandidateLimit = settings?.maxAlternateCandidates ?: maxToggleCandidates
        suspend fun attempt(api: SavedUserApi, target: MusicItem, toggled: Boolean): ResolvedMusicUrl? {
            currentCoroutineContext().ensureActive()
            if (!supports(api.capabilities, target.source)) return null
            return try {
                withTimeoutOrNull(sourceTimeoutMs) {
                    resolveWithApi(api, target, preferredQuality, refresh, requestsPerApi, requestRetryDelayMs, requestDeadlineMs)
                }?.copy(toggled = toggled)
                    ?: throw IllegalStateException("单个音源尝试超过 ${sourceTimeoutMs}ms")
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (firstError == null) firstError = error
                else if (firstError !== error) firstError.addSuppressed(error)
                null
            }
        }

        // long: 先保留原曲身份遍历所有 JS 源，避免默认源先找到翻唱或不同版本，遮蔽其他源可用的原曲。
        for (api in apis) attempt(api, music, false)?.let { return it }
        if (allowToggleSource && settings?.allowCrossPlatform != false) {
            val enabledTargets = toggleTargetSourcesProvider?.invoke()?.toSet()
            val targets = apis.flatMap { it.capabilities }
                .filter { "musicUrl" in it.actions }
                .map { it.source }
                .filter { it != music.source && (enabledTargets == null || it in enabledTargets) }
                .distinct()
            if (targets.isNotEmpty() && alternateMusicCandidateProvider != null) {
                // long: 搜索只执行一次；每个候选依次尝试所有支持的 JS 源，且共享原曲的冷却名单。
                val candidates = alternateMusicCandidateProvider.findAlternatives(music, targets)
                currentCoroutineContext().ensureActive()
                for (candidate in ToggleSourceMatcher.rank(music, candidates)
                    .filter { it.source in targets }
                    .distinctBy { it.playbackIdentityKey() }
                    .take(alternateCandidateLimit)) {
                    for (api in apis) attempt(api, candidate, true)?.let { return it }
                }
            }
        }
        throw firstError ?: IllegalStateException("没有启用的播放解析源支持 ${music.source.value}")
    }

    override suspend fun invalidate(music: MusicItem, quality: Quality, url: String, resolverSourceId: String?) {
        urlCacheStore?.deleteCachedUrl(music, quality, resolverSourceId, url)
    }

    private suspend fun resolveWithApi(
        savedApi: SavedUserApi,
        music: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean,
        maxRetries: Int,
        retryDelayMs: Long,
        requestTimeoutMs: Long,
    ): ResolvedMusicUrl {
        val capabilities = currentCapabilitiesProvider()
        val useCurrent = savedApi.script.id == currentApiIdProvider() && capabilities.isNotEmpty() &&
            currentRuntime.isReadyForRequests
        if (useCurrent) {
            return singleResolver(currentRuntime, capabilities, maxRetries, retryDelayMs, requestTimeoutMs)
                .resolve(music, preferredQuality, refresh, false)
                .copy(resolverSourceId = savedApi.script.id)
        }
        val runtime = runtimeFactory()
        return try {
            val loaded = runtime.load(savedApi.script)
            singleResolver(runtime, loaded.capabilities, maxRetries, retryDelayMs, requestTimeoutMs)
                .resolve(music, preferredQuality, refresh, false)
                .copy(resolverSourceId = savedApi.script.id)
        } finally {
            runtime.destroy()
        }
    }

    private fun singleResolver(
        runtime: UserApiRuntime,
        capabilities: List<UserApiCapability>,
        maxRetries: Int,
        retryDelayMs: Long,
        requestTimeoutMs: Long,
    ) = UserApiMusicResolver(
        runtime = runtime,
        capabilitiesProvider = { capabilities },
        urlCacheStore = urlCacheStore,
        nowProvider = nowProvider,
        cacheTtlMs = cacheTtlMs,
        maxRetries = maxRetries,
        retryDelayMs = retryDelayMs,
        requestTimeoutMs = requestTimeoutMs,
    )

    private suspend fun orderedEnabledApis(): List<SavedUserApi> {
        val currentApiId = currentApiIdProvider()
        val apis = enabledUserApisProvider().distinctBy { it.script.id }
        return apis.filter { it.script.id == currentApiId } + apis.filterNot { it.script.id == currentApiId }
    }

    private fun supports(capabilities: List<UserApiCapability>, source: SourceId) =
        capabilities.any { it.source == source && "musicUrl" in it.actions }
}
