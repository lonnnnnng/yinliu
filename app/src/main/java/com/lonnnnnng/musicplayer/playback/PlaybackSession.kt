package com.lonnnnnng.musicplayer.playback

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import com.lonnnnnng.musicplayer.download.MusicDownloadManager
import com.lonnnnnng.musicplayer.model.*
import com.lonnnnnng.musicplayer.persistence.*
import com.lonnnnnng.musicplayer.persistence.db.AppDatabase
import com.lonnnnnng.musicplayer.resolver.EnabledUserApiMusicResolver
import com.lonnnnnng.musicplayer.resolver.ResolveSettingsContext
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import com.lonnnnnng.musicplayer.resolver.MusicResolveTimeoutException
import com.lonnnnnng.musicplayer.source.SourceRegistry
import com.lonnnnnng.musicplayer.userapi.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** long: 播放资源只持有 Application Context；界面退出不能撤销仍在进行的切歌和解析。 */
class PlaybackSession(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val player = Media3PlayerEngine(appContext)
    val queue = PlaybackQueue()
    val settingsStore = AppSettingsStore(appContext)
    private val queueStore = PlaybackQueueStore(appContext)
    private var musicResolveSettings = MusicResolveSettings()
    val libraryRepository = MusicLibraryRepository(AppDatabase.getInstance(appContext))
    val userApiRepository = UserApiRepository(appContext, AppDatabase.getInstance(appContext))
    val userApiPreferences = UserApiPreferences(appContext)
    val updateEvents = Channel<UserApiUpdateAlert>(Channel.BUFFERED)
    // long: 播放请求的外层配置负责限时，运行时上限覆盖最大可选值，避免隐藏的 15 秒提前截断。
    val runtime = QuickJsUserApiRuntime(requestTimeoutMs = 60_000L, configStore = userApiPreferences, onUpdateAlert = { updateEvents.trySend(it) })
    val capabilities = mutableStateOf<List<UserApiCapability>>(emptyList())
    val loadedRuntimeApiId = mutableStateOf<String?>(null)
    val scriptText = mutableStateOf("")
    val contentSourcePreferences = mutableStateOf(ContentSourcePreferences())
    val defaultPreferredQuality = mutableStateOf(Quality.K320)
    val sleepTimerEndAtMs = MutableStateFlow<Long?>(null)
    val messages = MutableStateFlow("")
    val sourceRegistry = SourceRegistry(
        preferencesProvider = { contentSourcePreferences.value },
        resolveSettingsProvider = { musicResolveSettings },
    )
    val metadataClient = UserApiMetadataClient(runtime, capabilitiesProvider = { capabilities.value })
    // long: Android 的冷却时间包含深度休眠，锁屏五分钟后不应继续沿用休眠前的失败记录。
    private val resolverFailures = PlaybackResolverFailureTracker(
        nowProvider = SystemClock::elapsedRealtime,
        cooldownMsProvider = { musicResolveSettings.failureCooldownMs },
    )
    private val errorRetries = PlaybackErrorRetryTracker(
        nowProvider = SystemClock::elapsedRealtime,
        cooldownMsProvider = { musicResolveSettings.failureCooldownMs },
    )
    val resolver = EnabledUserApiMusicResolver(
        currentRuntime = runtime,
        runtimeFactory = { QuickJsUserApiRuntime(requestTimeoutMs = 60_000L, initializationTimeoutMs = 60_000L, configStore = userApiPreferences, onUpdateAlert = { updateEvents.trySend(it) }) },
        currentApiIdProvider = { loadedRuntimeApiId.value },
        currentCapabilitiesProvider = { capabilities.value },
        enabledUserApisProvider = { userApiRepository.loadEnabledUserApis() },
        urlCacheStore = RepositoryMusicUrlCacheStore(libraryRepository),
        alternateMusicCandidateProvider = sourceRegistry,
        toggleTargetSourcesProvider = { sourceRegistry.registeredSources },
        skippedUserApiIdsProvider = { music, quality -> resolverFailures.skippedResolverSourceIds(music, quality) },
        settingsProvider = { musicResolveSettings },
    )
    val musicDownloadManager = MusicDownloadManager(appContext, resolver)
    val cachedAudioPlayback = CachedAudioPlayback(libraryRepository)
    val controller = PlaybackController(
        resolver = resolver, player = player,
        recordPlay = { music, quality ->
            // long: 历史落库不占解析预算，也不能在地址已提交后拖延暂停或触发超时误跳。
            scope.launch {
                runCatching { libraryRepository.recordPlay(music, quality) }
                    .onFailure { logFailure("record_play_failed", it) }
            }
            Unit
        },
        getPlaybackPosition = { libraryRepository.getPlaybackPosition(it) },
        savePlaybackPosition = { music, position, duration -> libraryRepository.savePlaybackPosition(music, position, duration) },
    )
    private val runtimeMutex = Mutex()
    private var activeRequest: Deferred<String>? = null
    private var requestSequence = 0L
    private var workDeadlineMs: Long? = null
    private var mediaRecoveryAllowed = true
    private val autoSkipRunner = PlaybackAutoSkipRunner(SystemClock::elapsedRealtime)
    internal val transitionTimeoutMs: Long
        get() = ((workDeadlineMs?.minus(SystemClock.elapsedRealtime())
            ?: musicResolveSettings.totalBudgetMs).coerceAtLeast(1L) + 5_000L)
    private var sleepJob: Job? = null
    var hasUi: Boolean = false
        private set
    val isResolving: Boolean get() = activeRequest?.isActive == true
    fun attachUi() { hasUi = true; PlaybackWorkSignals.uiAttached() }
    fun detachUi() { hasUi = false; PlaybackWorkSignals.uiDetached() }
    private val ready = scope.async {
        val settings = settingsStore.settings.first()
        applySettings(settings)
        val beforeRestore = queue.state.value
        val snapshot = queueStore.snapshots.firstOrNull()
        // long: 启动恢复只写一次；首次读取期间用户已经选曲时，不能用旧快照覆盖新队列。
        if (queue.state.value == beforeRestore && beforeRestore.items.isEmpty()) {
            snapshot?.let { queue.restore(it.copy(playMode = settings.playMode)) }
        }
        scope.launch { queue.state.collect { queueStore.save(queue.snapshot()) } }
    }
    private val runtimeReady = scope.async {
        ready.await()
        runCatching { userApiRepository.loadCurrentUserApi()?.let { loadScript(it.script) } }
            .onFailure { logFailure("runtime_restore_failed", it) }
    }

    init {
        PlaybackDiagnostics.initialize(appContext)
        PlaybackDiagnostics.event("session_created")
        scope.launch {
            settingsStore.settings.collect { applySettings(it) }
        }
        scope.launch {
            queue.state.collect {
                MediaSessionQueueCommandBus.updateAvailability(it.hasPrevious, it.hasNext)
            }
        }
        scope.launch {
            MediaSessionQueueCommandBus.commands.collect { command ->
                PlaybackDiagnostics.event("queue_command_received", "command" to command.name, "queue_size" to queue.state.value.items.size)
                // long: 消费者不等待网络请求，后续暂停/下一首可以立即取消旧解析；始终只有这一处消费队列命令。
                if (command == MediaSessionQueueCommand.AUTO_NEXT && isResolving) {
                    // long: 手动选曲仍在解析时，旧媒体的 ENDED 只结束旧曲，不能再推进一次队列。
                    PlaybackDiagnostics.event("old_media_ended_ignored")
                    return@collect
                }
                scope.launch {
                    runCatching {
                        when (command) {
                            MediaSessionQueueCommand.AUTO_NEXT -> next(false)
                            MediaSessionQueueCommand.NEXT -> next(true)
                            MediaSessionQueueCommand.PREVIOUS -> previous()
                        }
                    }.onSuccess { messages.value = it }.onFailure { logFailure("queue_request_failed", it) }
                }
            }
        }
        scope.launch {
            var lastSaved = 0L
            var lastError = 0L
            player.state.collect { state ->
                if (!isResolving && state.isPlaying && state.message == "Playing") mediaRecoveryAllowed = true
                if (state.savePlayPosition && state.isPlaying && state.currentPositionMs > 0 &&
                    kotlin.math.abs(state.currentPositionMs - lastSaved) >= 5_000L) {
                    controller.saveCurrentPlaybackPosition()
                    lastSaved = state.currentPositionMs
                }
                if (state.playbackErrorEventId != 0L && state.playbackErrorEventId != lastError) {
                    lastError = state.playbackErrorEventId
                    // long: 启动阶段由当前请求等待并处理错误；独立恢复只负责已经开始播放的媒体。
                    if (!isResolving && mediaRecoveryAllowed) scope.launch { recoverPlaybackError(state) }
                }
            }
        }
    }

    suspend fun awaitReady() = ready.await()

    fun updateMusicResolveSettings(settings: MusicResolveSettings) {
        // long: 设置保存后先更新进程内解析器，避免用户立刻播放时读到 DataStore 收集前的旧值。
        musicResolveSettings = settings.sanitized()
    }

    private fun applySettings(settings: AppSettings) {
        musicResolveSettings = settings.musicResolveSettings.sanitized()
        contentSourcePreferences.value = settings.contentSourcePreferences.sanitized(sourceRegistry.allSources)
        defaultPreferredQuality.value = settings.preferredQuality
        queue.setPlayMode(settings.playMode)
        player.applySettings(settings.toPlaybackSettings())
    }

    suspend fun loadUserApiScript(script: UserApiScript): UserApiLoadResult {
        runtimeReady.await()
        return scope.async { loadScript(script) }.await()
    }

    private suspend fun loadScript(script: UserApiScript): UserApiLoadResult = runtimeMutex.withLock {
        try {
            val result = runtime.load(script)
            loadedRuntimeApiId.value = result.script.id
            capabilities.value = result.capabilities
            scriptText.value = result.script.rawScript
            userApiRepository.saveLoadedUserApi(result)
            settingsStore.updateCurrentApiSource(result.script.id)
            result
        } catch (error: Throwable) {
            loadedRuntimeApiId.value = null
            capabilities.value = emptyList()
            scriptText.value = ""
            throw error
        }
    }

    suspend fun ensureResolver() {
        require(userApiRepository.loadEnabledUserApis().isNotEmpty()) {
            "请先导入并启用播放解析源"
        }
    }

    private fun select(music: MusicItem) {
        queue.add(music)
        val index = queue.state.value.items.indexOfFirst { it.playbackIdentityKey() == music.playbackIdentityKey() }
        if (index >= 0) queue.select(index)
    }

    private fun qualityFor(music: MusicItem): Quality = defaultPreferredQuality.value
        .takeIf { music.qualities.isEmpty() || it in music.qualities }
        ?: listOf(Quality.FLAC_24BIT, Quality.FLAC, Quality.K320, Quality.K128).firstOrNull { it in music.qualities }
        ?: Quality.K320

    suspend fun playMusic(music: MusicItem, refresh: Boolean = false, restoreSavedPosition: Boolean = true): String =
        submit(trackBudgetManaged = true) {
            playWithAutoSkip(
                music,
                firstAttempts = musicResolveSettings.trackAttempts,
                refresh = refresh,
                restoreSavedPosition = restoreSavedPosition,
            )
        }

    suspend fun playDirectMusic(music: MusicItem, url: String, restoreSavedPosition: Boolean = true,
        selectForQueue: Boolean = true, fromCache: Boolean = false): String = submit(trackBudgetManaged = true) {
        playWithAutoSkip(music, musicResolveSettings.trackAttempts,
            restoreSavedPosition = restoreSavedPosition, firstDirectUrl = url,
            selectFirst = selectForQueue, firstFromCache = fromCache)
    }

    suspend fun next(userInitiated: Boolean = true): String = submit(trackBudgetManaged = true) {
        val target = queue.next(userInitiated) ?: return@submit noNext()
        playWithAutoSkip(target, firstAttempts = musicResolveSettings.trackAttempts, restoreSavedPosition = false)
    }

    suspend fun previous(): String = submit(trackBudgetManaged = true) {
        val target = queue.previous() ?: return@submit noNext()
        playWithAutoSkip(target, firstAttempts = musicResolveSettings.trackAttempts, restoreSavedPosition = false)
    }

    suspend fun playQueueItem(index: Int, restoreSavedPosition: Boolean = true): String = submit(trackBudgetManaged = true) {
        playWithAutoSkip(
            queue.select(index) ?: error("队列歌曲不存在"),
            firstAttempts = musicResolveSettings.trackAttempts,
            restoreSavedPosition = restoreSavedPosition,
        )
    }

    suspend fun playPlaylist(items: List<MusicItem>): String = submit(trackBudgetManaged = true) {
        val first = queue.replaceAll(items) ?: error("播放列表为空")
        playWithAutoSkip(first, firstAttempts = musicResolveSettings.trackAttempts, restoreSavedPosition = false)
    }

    private suspend fun playWithAutoSkip(
        firstMusic: MusicItem,
        firstAttempts: Int,
        refresh: Boolean = false,
        restoreSavedPosition: Boolean,
        skipFirst: Boolean = false,
        firstError: Throwable? = null,
        firstDirectUrl: String? = null,
        selectFirst: Boolean = true,
        firstFromCache: Boolean = false,
    ): String {
        val settings = (currentCoroutineContext()[ResolveSettingsContext]?.settings ?: musicResolveSettings.sanitized()).let {
            if (selectFirst) it else it.copy(autoSkipFailedTracks = false)
        }
        val refreshTracks = mutableSetOf<String>()
        return withContext(ResolveSettingsContext(settings)) {
            autoSkipRunner.run(queue, firstMusic, settings, firstAttempts, refresh, skipFirst, firstError) { music, forceRefresh ->
                val key = music.playbackIdentityKey()
                try {
                    if (firstDirectUrl != null && key == firstMusic.playbackIdentityKey() && key !in refreshTracks) {
                        if (selectFirst) select(music)
                        libraryRepository.upsertMusic(music)
                        val result = controller.playDirectUrl(music, firstDirectUrl,
                            restoreSavedPosition = restoreSavedPosition, fromCache = firstFromCache,
                            preserveCurrentMediaDuringResolve = true)
                        if (result is PlaybackRequestResult.Played) {
                            awaitPlaybackStart(player.state, result.request.requestId, settings.playbackStartTimeoutMs)
                        }
                        return@run resultMessage(result)
                    }
                    play(
                        music,
                        refresh = forceRefresh || key in refreshTracks,
                        restoreSavedPosition = music.playbackIdentityKey() == firstMusic.playbackIdentityKey() && restoreSavedPosition,
                        resolveSettings = settings,
                    )
                } catch (error: PlaybackStartException) {
                    // long: 地址返回成功但不可播放也算当前歌曲失败，下次必须绕过坏地址/文件缓存重新找源。
                    refreshTracks += key
                    (controller.state.value as? PlaybackUiState.Playing)?.let { failed ->
                        invalidateFailedPlayback(failed, player.state.value.currentUrl)
                    }
                    throw error
                }
            }
        }
    }

    private fun noNext(): String {
        PlaybackWorkSignals.finish(false)
        PlaybackDiagnostics.event("queue_exhausted")
        return "没有可播放的相邻歌曲"
    }

    private suspend fun play(music: MusicItem, refresh: Boolean, restoreSavedPosition: Boolean,
        requestedQuality: Quality = qualityFor(music),
        resolveSettings: MusicResolveSettings = musicResolveSettings.sanitized()): String {
        select(music)
        libraryRepository.upsertMusic(music)
        val quality = requestedQuality
        val direct = music.directPlaybackUrl()
        val fallback = if (direct == null && !refresh) cachedAudioPlayback.fallback(music, quality) else null
        val result = when {
            direct != null -> controller.playDirectUrl(music, direct, restoreSavedPosition = restoreSavedPosition,
                preserveCurrentMediaDuringResolve = true)
            fallback != null -> controller.playDirectUrl(fallback.music, fallback.url, quality = fallback.quality,
                restoreSavedPosition = restoreSavedPosition, fromCache = true, preserveCurrentMediaDuringResolve = true)
            else -> {
                runtimeReady.await()
                ensureResolver()
                controller.resolveAndPlay(music, quality, refresh = refresh, restoreSavedPosition = restoreSavedPosition,
                    preserveCurrentMediaDuringResolve = true, fallbackProvider = { cachedAudioPlayback.fallback(music, quality) })
            }
        }
        if (result is PlaybackRequestResult.Played) {
            awaitPlaybackStart(player.state, result.request.requestId, resolveSettings.playbackStartTimeoutMs)
            cachePlayedAudio(music, result.resolved.music, result.resolved.url, result.resolved.quality)
        }
        return resultMessage(result)
    }

    private fun resultMessage(result: PlaybackRequestResult): String = when (result) {
        is PlaybackRequestResult.Played -> {
            result.recordError?.let { logFailure("record_play_failed", it) }
            "正在播放 ${result.resolved.music.name}（${result.resolved.quality.lxName}）"
        }
        is PlaybackRequestResult.Failed -> throw result.error
        is PlaybackRequestResult.Ignored -> "已忽略过期播放请求"
    }

    private suspend fun submit(
        trackBudgetManaged: Boolean = false,
        action: suspend () -> String,
    ): String {
        // long: 任务归进程 scope，UI 的 await 被取消不会取消它；真正的换曲/暂停由此处主动撤销旧任务。
        activeRequest?.cancel()
        val request = ++requestSequence
        mediaRecoveryAllowed = true
        val job = scope.async(start = CoroutineStart.LAZY) {
            ready.await()
            val startedAt = SystemClock.elapsedRealtime()
            val settings = musicResolveSettings.sanitized()
            val totalBudgetMs = settings.totalBudgetMs
            val budgetMs = if (trackBudgetManaged && settings.autoSkipFailedTracks) {
                settings.autoSkipRoundBudgetMs
            } else totalBudgetMs
            workDeadlineMs = startedAt + budgetMs
            PlaybackWorkSignals.begin()
            PlaybackDiagnostics.event("resolve_started", "request" to request)
            try {
                // long: 普通请求共用一次单曲期限；队列自动跳过由每首歌自己的限时器控制。
                val result = withContext(ResolveSettingsContext(settings)) {
                    withTimeoutOrNull(budgetMs) { action() }
                        ?: throw MusicResolveTimeoutException(budgetMs)
                }
                result.also {
                    if (request == requestSequence) PlaybackWorkSignals.finish(true)
                    PlaybackDiagnostics.event("resolve_succeeded", "request" to request, "duration_ms" to SystemClock.elapsedRealtime() - startedAt)
                }
            } catch (error: Throwable) {
                if (request == requestSequence) {
                    PlaybackWorkSignals.finish(false)
                    if (error !is CancellationException) {
                        mediaRecoveryAllowed = false
                        controller.markPlaybackFailed(queue.state.value.current, error.message ?: "播放失败")
                        player.stop()
                    }
                }
                logFailure(if (error is CancellationException) "resolve_cancelled" else "resolve_failed", error)
                throw error
            } finally {
                if (request == requestSequence) workDeadlineMs = null
            }
        }
        activeRequest = job
        job.start()
        return job.await()
    }

    private suspend fun invalidateFailedPlayback(failed: PlaybackUiState.Playing, url: String?) {
        if (url != null) resolver.invalidate(failed.music, failed.quality, url, failed.resolverSourceId)
        currentCoroutineContext().ensureActive()
        // long: 冷却针对原曲和请求音质，下一首不会继承上一首的失败名单。
        failed.resolverSourceId?.let { resolverFailures.markFailed(failed.displayMusic, failed.requestedQuality, it) }
    }

    private suspend fun recoverPlaybackError(state: PlayerState) {
        val failed = controller.state.value as? PlaybackUiState.Playing
        if (!mediaRecoveryAllowed || isResolving || failed == null ||
            state.playbackErrorRequestId != controller.currentPlaybackRequestId) {
            PlaybackDiagnostics.event("stale_media_error_ignored")
            return
        }
        val canRecover = failed.music.directPlaybackUrl() == null && errorRetries.shouldRetry(
            failed.displayMusic, state.currentUrl, failed.resolverSourceId, failed.requestedQuality,
            maxAttempts = musicResolveSettings.maxPlaybackRecoveryAttempts,
        )
        runCatching {
            submit(trackBudgetManaged = true) {
                invalidateFailedPlayback(failed, state.currentUrl)
                // long: 直接地址或恢复次数耗尽时跳过当前曲；后续曲与当前曲共用一轮预算和去重名单。
                playWithAutoSkip(
                    failed.displayMusic,
                    firstAttempts = musicResolveSettings.trackAttempts,
                    refresh = true,
                    restoreSavedPosition = true,
                    skipFirst = !canRecover,
                    firstError = IllegalStateException(state.playbackErrorMessage ?: "播放地址不可用"),
                )
            }
        }.onSuccess { messages.value = it }.onFailure { logFailure("playback_recovery_failed", it) }
    }

    fun cancelPendingPlayback() {
        mediaRecoveryAllowed = false
        val wasResolving = isResolving
        // long: 同一次暂停可能经过包装播放器和状态回调两次；第二次不能使第一次的清理失效。
        if (wasResolving) ++requestSequence
        val cancelledAt = requestSequence
        activeRequest?.cancel()
        activeRequest = null
        PlaybackWorkSignals.finish(false)
        if (wasResolving) scope.launch {
            if (controller.clearCurrentPlayback { requestSequence == cancelledAt } && requestSequence == cancelledAt) {
                player.stop()
            }
        }
    }

    fun pause() {
        cancelPendingPlayback()
        player.pause()
        scope.launch { controller.saveCurrentPlaybackPosition() }
    }

    suspend fun stop() {
        cancelPendingPlayback()
        controller.saveCurrentPlaybackPosition()
        player.stop()
        controller.clearCurrentPlayback()
    }

    suspend fun removeQueueItem(index: Int): String {
        awaitReady()
        if (index == queue.state.value.currentIndex) stop()
        queue.removeAt(index) ?: error("队列歌曲不存在")
        return "已从队列移除歌曲"
    }

    suspend fun clearQueue(): String {
        stop()
        queue.clear()
        return "队列已清空"
    }

    fun toggleSleepTimer(minutes: Int) {
        if (sleepTimerEndAtMs.value != null) {
            sleepJob?.cancel()
            sleepTimerEndAtMs.value = null
        } else scheduleSleepTimer(minutes.coerceAtLeast(1) * 60_000L)
    }

    internal fun scheduleSleepTimer(delayMs: Long) {
        sleepJob?.cancel()
        sleepTimerEndAtMs.value = System.currentTimeMillis() + delayMs
        sleepJob = scope.launch {
            delay(delayMs)
            sleepTimerEndAtMs.value = null
            pause()
            messages.value = "倒计时结束，已暂停播放"
        }
    }

    private fun logFailure(event: String, error: Throwable) {
        PlaybackDiagnostics.event(event, "cause_types" to PlaybackDiagnostics.causeTypes(error))
        if (error !is CancellationException) messages.value = "播放操作失败：${error.message ?: error::class.java.simpleName}"
    }

    private suspend fun trimAudioCache() {
        val limit = settingsStore.settings.first().cacheSizeMb
        if (limit <= 0) return
        libraryRepository.trimAudioCache(limit * 1024L * 1024L)
    }

    fun cachePlayedAudio(
        requestedMusic: MusicItem,
        resolvedMusic: MusicItem,
        url: String,
        quality: Quality,
    ) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        scope.launch {
            runCatching {
                val cacheLimitMb = settingsStore.settings.firstOrNull()?.cacheSizeMb ?: AppSettings().cacheSizeMb
                if (cacheLimitMb <= 0) return@runCatching
                val alreadyCached = libraryRepository.getCachedAudio(requestedMusic, quality)
                    ?: libraryRepository.getCachedAudio(resolvedMusic, quality)
                if (alreadyCached?.localPath?.let { File(it).isFile } == true) {
                    libraryRepository.touchCachedAudio(alreadyCached)
                    trimAudioCache()
                    return@runCatching
                }
                val downloaded = musicDownloadManager.downloadDirectMusic(
                    music = resolvedMusic,
                    url = url,
                    quality = quality,
                    directoryName = MusicDownloadManager.audioCacheDirectoryName,
                    replaceExisting = true,
                )
                listOf(requestedMusic, resolvedMusic)
                    .distinctBy { "${it.source.value}:${it.id}" }
                    .forEach { cacheMusic ->
                        libraryRepository.cacheAudio(
                            music = cacheMusic,
                            quality = downloaded.quality,
                            localPath = downloaded.absolutePath,
                            sourceUrl = downloaded.sourceUrl,
                            mimeType = downloaded.mimeType,
                            byteSize = downloaded.byteSize,
                        )
                    }
                trimAudioCache()
            }.onFailure { error ->
                logFailure("audio_cache_failed", error)
            }
        }
    }

}

internal fun MusicItem.directPlaybackUrl(): String? {
    if (source.value != "local" && source.value != "direct") return null
    return sourceExtra["uri"]?.takeIf { it.isNotBlank() }
        ?: id.takeIf { it.startsWith("content://") || it.startsWith("file://") }
}
