package com.lonnnnnng.musicplayer.ui

import com.lonnnnnng.musicplayer.MusicApplication
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lonnnnnng.musicplayer.discovery.DiscoverMusicController
import com.lonnnnnng.musicplayer.discovery.LeaderboardListOutcome
import com.lonnnnnng.musicplayer.discovery.LeaderboardMusicOutcome
import com.lonnnnnng.musicplayer.discovery.PublicPlaylistImportOutcome
import com.lonnnnnng.musicplayer.discovery.RepositoryDiscoveryLibraryStore
import com.lonnnnnng.musicplayer.discovery.SearchOutcome
import com.lonnnnnng.musicplayer.discovery.SongListListOutcome
import com.lonnnnnng.musicplayer.discovery.SongListMusicOutcome
import com.lonnnnnng.musicplayer.discovery.SourceRegistryMusicCatalog
import com.lonnnnnng.musicplayer.lyric.LrcParser
import com.lonnnnnng.musicplayer.model.AppThemeMode
import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.model.playbackIdentityKey
import com.lonnnnnng.musicplayer.persistence.AppSettings
import com.lonnnnnng.musicplayer.persistence.MusicBackupManager
import com.lonnnnnng.musicplayer.playback.PlaybackSettings
import com.lonnnnnng.musicplayer.playback.PlaybackUiState
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import com.lonnnnnng.musicplayer.source.OnlineListInfo
import com.lonnnnnng.musicplayer.source.OnlineListType
import com.lonnnnnng.musicplayer.source.OnlineMusicListResult
import com.lonnnnnng.musicplayer.userapi.UserApiImporter
import com.lonnnnnng.musicplayer.userapi.QuickJsUserApiRuntime
import com.lonnnnnng.musicplayer.userapi.UserApiParser
import com.lonnnnnng.musicplayer.userapi.UserApiLoadResult
import com.lonnnnnng.musicplayer.userapi.UserApiScript
import com.lonnnnnng.musicplayer.userapi.UserApiUpdateAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val AppLogTag = "MusicPlayerApp"
private const val FavoritesPlaylistId = "favorites"
private const val FavoritesPlaylistName = "我的收藏"
private const val DownloadsPlaylistId = "downloads"
private const val DownloadsPlaylistName = "已下载歌曲"

private data class QueuedMusicDownload(
    val id: Long,
    val music: MusicItem,
    val actionLabel: String,
    val keys: Set<String>,
)

@Composable
fun MusicPlayerApp(
    externalSourceUri: Uri? = null,
    onExternalSourceUriConsumed: () -> Unit = {},
    externalAudioUri: Uri? = null,
    onExternalAudioUriConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadTaskChannel = remember { Channel<QueuedMusicDownload>(Channel.UNLIMITED) }
    val session = (context.applicationContext as MusicApplication).playbackSession
    val player = session.player
    val playerState by player.state.collectAsState()
    val queue = session.queue
    val queueState by queue.state.collectAsState()
    val settingsStore = session.settingsStore
    val libraryRepository = session.libraryRepository
    val backupManager = remember { MusicBackupManager(libraryRepository, settingsStore) }
    val userApiRepository = session.userApiRepository
    val savedUserApis by userApiRepository.observeUserApis().collectAsState(initial = emptyList())
    val enabledPlaybackSourceCount = savedUserApis.count { it.enabled }
    val playlists by remember { libraryRepository.observePlaylists() }
        .collectAsState(initial = emptyList())
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    val selectedPlaylistMusic by remember(selectedPlaylistId) {
        selectedPlaylistId
            ?.let(libraryRepository::observePlaylistMusic)
            ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val favoriteMusic by remember { libraryRepository.observePlaylistMusic(FavoritesPlaylistId) }
        .collectAsState(initial = emptyList())
    val downloadedMusic by remember { libraryRepository.observePlaylistMusic(DownloadsPlaylistId) }
        .collectAsState(initial = emptyList())
    val recentMusic by remember { libraryRepository.observeRecentMusic(limit = 10) }
        .collectAsState(initial = emptyList())
    val recentPlayedMusic by remember { libraryRepository.observeRecentPlayedMusic(limit = 10) }
        .collectAsState(initial = emptyList())
    val recentSearchHistory by remember { libraryRepository.observeRecentSearchHistory(limit = 10) }
        .collectAsState(initial = emptyList())
    val userApiPreferences = session.userApiPreferences
    val updateEvents = session.updateEvents
    var updateAlert by remember { mutableStateOf<UserApiUpdateAlert?>(null) }
    var configuringSource by remember { mutableStateOf<String?>(null) }
    val runtime = session.runtime
    LaunchedEffect(session) {
        for (alert in updateEvents) {
            if (!userApiPreferences.wasUpdateDismissed(alert)) updateAlert = alert
        }
    }
    val appUpdates = (context.applicationContext as MusicApplication).appUpdates
    val appUpdateState by appUpdates.state.collectAsState()
    val updateLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(updateLifecycle, appUpdates) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) appUpdates.onForeground()
        }
        updateLifecycle.lifecycle.addObserver(observer)
        appUpdates.onForeground()
        onDispose { updateLifecycle.lifecycle.removeObserver(observer) }
    }
    val importer = remember { UserApiImporter() }
    var contentSourcePreferences by session.contentSourcePreferences
    val sourceRegistry = session.sourceRegistry
    val discoverMusicController = remember {
        DiscoverMusicController(
            catalog = SourceRegistryMusicCatalog(sourceRegistry),
            library = RepositoryDiscoveryLibraryStore(libraryRepository),
            queue = queue,
            contentSourcePreferencesProvider = { contentSourcePreferences },
        )
    }
    val capabilities = session.capabilities
    var loadedRuntimeApiId by session.loadedRuntimeApiId
    val ensurePlaybackResolverLoaded: suspend () -> Unit = { session.ensureResolver() }
    val metadataClient = session.metadataClient
    val musicDownloadManager = session.musicDownloadManager
    val playbackController = session.controller
    val playbackUiState by playbackController.state.collectAsState()
    var selectedSectionName by rememberSaveable { mutableStateOf(AppSection.Default.name) }
    val selectedSection = AppSection.fromName(selectedSectionName)
    var playbackDetailVisible by rememberSaveable { mutableStateOf(false) }
    var playbackQueueDialogVisible by rememberSaveable { mutableStateOf(false) }
    var searchDetailVisible by rememberSaveable { mutableStateOf(false) }
    var settingsRouteName by rememberSaveable { mutableStateOf(SettingsRoute.MENU.name) }
    val settingsRoute = runCatching { SettingsRoute.valueOf(settingsRouteName) }
        .getOrDefault(SettingsRoute.MENU)
    var songListDetailId by rememberSaveable { mutableStateOf<String?>(null) }
    var libraryRouteName by rememberSaveable { mutableStateOf(LibraryRoute.HOME.name) }
    val libraryRoute = runCatching { LibraryRoute.valueOf(libraryRouteName) }
        .getOrDefault(LibraryRoute.HOME)
    var lastExitGestureAt by rememberSaveable { mutableStateOf(0L) }
    var scriptText by session.scriptText
    var sourceUrl by remember { mutableStateOf("") }
    var sourceUrlDialogVisible by rememberSaveable { mutableStateOf(false) }
    var deleteAllSourcesDialogVisible by rememberSaveable { mutableStateOf(false) }
    var logText by remember { mutableStateOf("Ready") }
    var playlistTarget by remember { mutableStateOf<MusicItem?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackNonce by remember { mutableStateOf(0) }
    var sourceImportProgress by remember { mutableStateOf<SourceImportProgress?>(null) }
    var searchKeyword by remember { mutableStateOf("") }
    var searchInput by rememberSaveable { mutableStateOf("") }
    var searchSource by remember { mutableStateOf("all") }
    var searchPage by remember { mutableStateOf("1") }
    var searchLimit by remember { mutableStateOf("20") }
    var searchTotal by remember { mutableStateOf(0) }
    var searchAllPage by remember { mutableStateOf(1) }
    var searchResults by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchContentVersion by remember { mutableStateOf(0) }
    var rankingContentVersion by remember { mutableStateOf(0) }
    var songBrowserContentVersion by remember { mutableStateOf(0) }
    var songDetailContentVersion by remember { mutableStateOf(0) }
    var leaderboardSource by remember { mutableStateOf("kw") }
    var leaderboardLists by remember { mutableStateOf<List<OnlineListInfo>>(emptyList()) }
    var selectedLeaderboard by remember { mutableStateOf<OnlineListInfo?>(null) }
    var leaderboardMusicResult by remember { mutableStateOf<OnlineMusicListResult?>(null) }
    var leaderboardPage by remember { mutableStateOf("1") }
    var leaderboardLimit by remember { mutableStateOf("30") }
    var leaderboardListsLoading by remember { mutableStateOf(false) }
    var leaderboardMusicLoading by remember { mutableStateOf(false) }
    var leaderboardListsError by remember { mutableStateOf<String?>(null) }
    var leaderboardMusicError by remember { mutableStateOf<String?>(null) }
    var songListSource by remember { mutableStateOf("kw") }
    var songLists by remember { mutableStateOf<List<OnlineListInfo>>(emptyList()) }
    var selectedSongList by remember { mutableStateOf<OnlineListInfo?>(null) }
    var songListMusicResult by remember { mutableStateOf<OnlineMusicListResult?>(null) }
    var songListPage by remember { mutableStateOf("1") }
    var songListLimit by remember { mutableStateOf("30") }
    var songListsLoading by remember { mutableStateOf(false) }
    var songListMusicLoading by remember { mutableStateOf(false) }
    var songListMusicError by remember { mutableStateOf<String?>(null) }
    var songListMusicRequestId by remember { mutableStateOf(0L) }
    var publicPlaylistImportInput by remember { mutableStateOf("") }
    var publicPlaylistImporting by remember { mutableStateOf(false) }
    var source by remember { mutableStateOf("kw") }
    var songmid by remember { mutableStateOf("") }
    var hash by remember { mutableStateOf("") }
    var songName by remember { mutableStateOf("示例歌曲") }
    var singer by remember { mutableStateOf("未知歌手") }
    var defaultPreferredQuality by session.defaultPreferredQuality
    var preferredQuality by remember { mutableStateOf(Quality.K320.lxName) }
    var lyricText by remember { mutableStateOf("") }
    var lyricPreview by remember { mutableStateOf("暂无缓存歌词") }
    var artworkUrl by remember { mutableStateOf("") }
    var artworkPath by remember { mutableStateOf("") }
    var queuedDownloadTasks by remember { mutableStateOf<List<QueuedMusicDownload>>(emptyList()) }
    var activeDownloadTask by remember { mutableStateOf<QueuedMusicDownload?>(null) }
    var completedDownloadKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var nextDownloadTaskId by remember { mutableStateOf(0L) }
    var currentPlaybackSettings by remember { mutableStateOf(PlaybackSettings()) }
    var currentMusicResolveSettings by remember { mutableStateOf(MusicResolveSettings()) }
    var currentThemeMode by remember { mutableStateOf(AppThemeMode.SYSTEM) }
    var volumeText by remember { mutableStateOf(PlaybackSettings().volume.toString()) }
    var playbackRateText by remember { mutableStateOf(PlaybackSettings().playbackRate.toString()) }
    var sleepTimerText by remember { mutableStateOf(PlaybackSettings().sleepTimerMinutes.toString()) }
    val sleepTimerEndAtMs by session.sleepTimerEndAtMs.collectAsState()
    var playlistName by remember { mutableStateOf("新建播放列表") }
    var notificationPermissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val downloadedMusicKeys = remember(downloadedMusic) {
        downloadedMusic
            .flatMap { it.downloadStateKeys() }
            .toSet()
    }
    val downloadStates = remember(
        downloadedMusicKeys,
        queuedDownloadTasks,
        activeDownloadTask,
        completedDownloadKeys,
    ) {
        buildMap {
            queuedDownloadTasks
                .flatMap { it.keys }
                .forEach { put(it, TrackDownloadState.QUEUED) }
            activeDownloadTask?.keys?.forEach { put(it, TrackDownloadState.DOWNLOADING) }
            completedDownloadKeys.forEach { put(it, TrackDownloadState.DOWNLOADED) }
            downloadedMusicKeys.forEach { put(it, TrackDownloadState.DOWNLOADED) }
        }
    }

    LaunchedEffect(downloadedMusicKeys) {
        completedDownloadKeys = completedDownloadKeys.filterTo(mutableSetOf()) { it in downloadedMusicKeys }
    }

    fun preferredConfiguredSource(type: OnlineListType): String {
        val supportedSources = sourceRegistry.registeredOnlineListSources(type)
        val defaultSource = contentSourcePreferences.sanitized(sourceRegistry.allSources).defaultSourceId
        return supportedSources.firstOrNull { it.value == defaultSource }?.value
            ?: supportedSources.firstOrNull()?.value
            ?: defaultSource
    }

    fun applyAppSettings(settings: AppSettings) {
        val playbackSettings = settings.toPlaybackSettings()
        contentSourcePreferences = settings.contentSourcePreferences.sanitized(sourceRegistry.allSources)
        leaderboardSource = preferredConfiguredSource(OnlineListType.LEADERBOARD)
        songListSource = preferredConfiguredSource(OnlineListType.SONG_LIST)
        defaultPreferredQuality = settings.preferredQuality
        preferredQuality = settings.preferredQuality.lxName
        currentPlaybackSettings = playbackSettings
        currentMusicResolveSettings = settings.musicResolveSettings.sanitized()
        currentThemeMode = AppThemeMode.fromValue(settings.theme)
        volumeText = playbackSettings.volume.toString()
        playbackRateText = playbackSettings.playbackRate.toString()
        sleepTimerText = playbackSettings.sleepTimerMinutes.toString()
        queue.setPlayMode(settings.playMode)
        player.applySettings(playbackSettings)
    }

    fun applyMusicToForm(music: MusicItem) {
        source = music.source.value
        songmid = music.sourceExtra["songmid"] ?: music.id
        hash = music.sourceExtra["hash"].orEmpty()
        songName = music.name
        singer = music.singers.joinToString(" / ")
        preferredQuality = when {
            music.qualities.isEmpty() -> defaultPreferredQuality
            defaultPreferredQuality in music.qualities -> defaultPreferredQuality
            else -> music.qualities.bestQuality()
        }.lxName
        artworkUrl = music.artworkUrl.orEmpty()
        artworkPath = ""
    }

    fun buildMusicFromForm(): MusicItem {
        val quality = Quality.fromLxName(preferredQuality)
            ?: error("Unsupported quality: $preferredQuality")
        val music = MusicItem(
            id = songmid.ifBlank { hash },
            source = SourceId(source),
            name = songName.ifBlank { "未知歌曲" },
            singers = singer.split("/", ",", ";")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf("未知歌手") },
            artworkUrl = artworkUrl.takeIf { it.isNotBlank() },
            qualities = setOf(quality),
            sourceExtra = buildMap {
                if (songmid.isNotBlank()) put("songmid", songmid)
                if (hash.isNotBlank()) put("hash", hash)
            },
        )
        require(music.id.isNotBlank()) { "songmid or hash is required" }
        return music
    }

    fun buildExternalAudioMusic(uri: Uri): MusicItem {
        val fileName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: "本地音频"
        val title = fileName
            .substringBeforeLast('.', missingDelimiterValue = fileName)
            .takeIf { it.isNotBlank() }
            ?: "本地音频"
        return MusicItem(
            id = uri.toString(),
            source = SourceId("local"),
            name = title,
            singers = listOf("本地文件"),
            sourceExtra = mapOf("uri" to uri.toString()),
        )
    }

    fun MusicItem.directPlaybackUrl(): String? {
        if (this.source.value != "local" && this.source.value != "direct") return null
        return sourceExtra["uri"]?.takeIf { it.isNotBlank() }
            ?: id.takeIf { it.startsWith("content://") || it.startsWith("file://") }
    }

    fun canPlayMusic(music: MusicItem): Boolean {
        if (music.directPlaybackUrl() != null) return true
        // long: 当前脚本初始化失败时，其他启用源仍可接管解析；界面不能提前禁用整个多源播放入口。
        return enabledPlaybackSourceCount > 0 || capabilities.value.any { capability ->
            "musicUrl" in capability.actions
        }
    }

    fun requestedQualityFor(music: MusicItem): Quality {
        return Quality.fromLxName(preferredQuality)
            ?.takeIf { music.qualities.isEmpty() || it in music.qualities }
            ?: music.qualities.bestQuality()
    }

    fun hasNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun persistReadPermission(uri: Uri): String? {
        if (uri.scheme != "content") return null
        return runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            "已保留读取权限"
        }.getOrElse { error ->
            "读取权限未保留：${error.message ?: error::class.java.simpleName}"
        }
    }

    fun loadFailureMessage(prefix: String, error: Throwable): String? {
        if (error is CancellationException) return null
        return "$prefix：${error.message ?: error::class.java.simpleName}"
    }

    fun sourceImportProgressUpdater(title: String): (Int, Int) -> Unit {
        return { completed, total ->
            val safeTotal = total.coerceAtLeast(1)
            sourceImportProgress = SourceImportProgress(
                title = title,
                completed = completed.coerceIn(0, safeTotal),
                total = safeTotal,
            )
        }
    }

    suspend fun settleSourceImportProgress(success: Boolean) {
        if (success) {
            sourceImportProgress = sourceImportProgress?.let { progress ->
                val safeTotal = progress.total.coerceAtLeast(1)
                progress.copy(completed = safeTotal, total = safeTotal)
            }
            delay(650)
        }
        sourceImportProgress = null
    }

    suspend fun playDirectMusic(
        music: MusicItem,
        url: String,
        restoreSavedPosition: Boolean = true,
        selectForQueue: Boolean = true,
        fromCache: Boolean = false,
    ): String {
        applyMusicToForm(music)
        return session.playDirectMusic(music, url, restoreSavedPosition, selectForQueue, fromCache)
    }

    suspend fun playExternalAudioUri(uri: Uri): String {
        val music = buildExternalAudioMusic(uri)
        val permissionText = persistReadPermission(uri)?.let { "; $it" }.orEmpty()
        return playDirectMusic(music, uri.toString()) + permissionText
    }

    suspend fun downloadMusic(music: MusicItem): String {
        val requestedQuality = requestedQualityFor(music)
        val directUrl = music.directPlaybackUrl()
        val downloaded = if (directUrl != null) {
            require(directUrl.startsWith("http://") || directUrl.startsWith("https://")) {
                "这首歌已经是本地文件：$directUrl"
            }
            musicDownloadManager.downloadDirectMusic(
                music = music,
                url = directUrl,
                quality = requestedQuality,
            )
        } else {
            ensurePlaybackResolverLoaded()
            require(savedUserApis.any { it.enabled } || capabilities.value.isNotEmpty()) {
                "请先启用播放解析源再下载歌曲"
            }
            musicDownloadManager.downloadResolvedMusic(
                music = music,
                preferredQuality = requestedQuality,
            )
        }
        val localMusic = downloaded.toLocalMusicItem()
        libraryRepository.upsertMusic(localMusic)
        libraryRepository.ensurePlaylist(
            playlistId = DownloadsPlaylistId,
            name = DownloadsPlaylistName,
            type = "download",
        )
        libraryRepository.addToPlaylist(DownloadsPlaylistId, localMusic)
        queue.add(localMusic)
        val sourceLabel = if (downloaded.fromCache) "缓存" else "网络"
        val toggleLabel = if (downloaded.toggled) "；已自动切换到 ${downloaded.music.source.value}" else ""
        val sizeLabel = downloaded.byteSize.toHumanBytes()

        return "已从${sourceLabel}下载 ${downloaded.music.name}（${downloaded.quality.lxName}）到 ${downloaded.relativePath} · $sizeLabel$toggleLabel"
    }

    fun showFeedback(message: String) {
        feedbackMessage = message
        feedbackNonce += 1
    }

    LaunchedEffect(downloadTaskChannel) {
        for (task in downloadTaskChannel) {
            queuedDownloadTasks = queuedDownloadTasks.filterNot { it.id == task.id }
            activeDownloadTask = task

            logText = "正在下载 ${task.music.name}..."
            val result = runCatching {
                downloadMusic(task.music)
            }
            result
                .onSuccess { message ->
                    completedDownloadKeys += task.keys
                    logText = message
                    showFeedback(message)
                }
                .onFailure { error ->
                    val failureMessage = "${task.actionLabel} 失败：${error.message ?: "未知错误"}"

                    logText = failureMessage
                    showFeedback(failureMessage)
                }
            if (activeDownloadTask?.id == task.id) {
                activeDownloadTask = null
            }
        }
    }

    suspend fun addFavorite(music: MusicItem): String {
        libraryRepository.ensurePlaylist(
            playlistId = FavoritesPlaylistId,
            name = FavoritesPlaylistName,
            type = "favorite",
        )
        libraryRepository.addToPlaylist(FavoritesPlaylistId, music)
        return "已收藏：${music.name}"
    }

    suspend fun removeFavorite(music: MusicItem): String {
        val removed = libraryRepository.removeFromPlaylist(FavoritesPlaylistId, music)
        return if (removed > 0) {
            "已取消收藏：${music.name}"
        } else {
            "收藏列表里没有这首歌：${music.name}"
        }
    }

    suspend fun removeDownloadedMusic(music: MusicItem): String {
        val removed = libraryRepository.removeFromPlaylist(DownloadsPlaylistId, music)
        return if (removed > 0) {
            val fileDeleted = musicDownloadManager.deleteDownloadedMusicFile(music)
            if (fileDeleted) {
                "已移除下载歌曲和文件：${music.name}"
            } else {
                "已移除下载记录：${music.name}"
            }
        } else {
            "已下载列表里没有这首歌：${music.name}"
        }
    }

    suspend fun playMusic(music: MusicItem, restoreSavedPosition: Boolean = true): String {
        applyMusicToForm(music)
        return session.playMusic(music, restoreSavedPosition = restoreSavedPosition)
    }

    suspend fun playQueueItem(index: Int, restoreSavedPosition: Boolean = true): String =
        session.playQueueItem(index, restoreSavedPosition)

    suspend fun playPlaylistMusic(items: List<MusicItem>): String = session.playPlaylist(items)

    suspend fun playPreviousQueuedMusic(): String = session.previous()

    suspend fun playNextQueuedMusic(): String = session.next()

    suspend fun removeQueueItem(index: Int): String = session.removeQueueItem(index)

    suspend fun clearPlaybackQueue(): String = session.clearQueue()

    suspend fun savePlaybackSettings(settings: PlaybackSettings): String {
        val sanitized = settings.sanitized()
        currentPlaybackSettings = sanitized
        volumeText = sanitized.volume.toString()
        playbackRateText = sanitized.playbackRate.toString()
        player.applySettings(sanitized)
        settingsStore.updatePlaybackSettings(sanitized)
        return "播放设置已保存：音量 ${sanitized.volume}，倍速 ${sanitized.playbackRate}x，淡入淡出 ${if (sanitized.fadePlayback) "开" else "关"}，倒计时 ${sanitized.sleepTimerMinutes} 分"
    }

    suspend fun saveMusicResolveSettings(settings: MusicResolveSettings): String {
        val sanitized = settings.sanitized()
        // long: 只有持久化成功才切换显示值；保存失败时保留草稿并允许重试。
        settingsStore.updateMusicResolveSettings(sanitized)
        currentMusicResolveSettings = sanitized
        session.updateMusicResolveSettings(sanitized)
        return "解析设置已保存；单曲预算 ${sanitized.totalBudgetSeconds} 秒，失败后自动跳过${if (sanitized.autoSkipFailedTracks) "已开启" else "已关闭"}"
    }

    fun updateThemeMode(themeMode: AppThemeMode) {
        if (themeMode == currentThemeMode) return
        // long 2026-07-04 00:23:39: 主题切换先更新本地选中态，再写入 DataStore 触发 Activity 外层主题重组，切换按钮才不会有延迟感。
        currentThemeMode = themeMode
        scope.launch {
            logText = runCatching {
                settingsStore.updateThemeMode(themeMode)
                "外观模式：${themeMode.label}"
            }.getOrElse { error ->
                "外观模式切换失败：${error.message}"
            }
        }
    }

    suspend fun saveContentSourcePreferences(
        nextPreferences: ContentSourcePreferences,
        message: String,
    ): String {
        val previousPreferences = contentSourcePreferences.sanitized(sourceRegistry.allSources)
        val sanitized = nextPreferences.sanitized(sourceRegistry.allSources)
        settingsStore.updateContentSourcePreferences(sanitized)
        contentSourcePreferences = sanitized
        val defaultChanged = previousPreferences.defaultSourceId != sanitized.defaultSourceId
        val nextLeaderboardSource = preferredConfiguredSource(OnlineListType.LEADERBOARD)
        val nextSongListSource = preferredConfiguredSource(OnlineListType.SONG_LIST)
        if (defaultChanged || leaderboardSource !in sanitized.enabledSourceIds) {
            leaderboardSource = nextLeaderboardSource
            leaderboardLists = emptyList()
            selectedLeaderboard = null
            leaderboardMusicResult = null
        }
        if (defaultChanged || songListSource !in sanitized.enabledSourceIds) {
            songListSource = nextSongListSource
            songLists = emptyList()
            selectedSongList = null
            songListMusicResult = null
            songListDetailId = null
            songListMusicRequestId++
            songListMusicLoading = false
            songListMusicError = null
        }
        if (searchSource != "all" && searchSource !in sanitized.enabledSourceIds) {
            searchSource = "all"
        }
        return message
    }

    suspend fun loadUserApiScript(script: UserApiScript): String =
        session.loadUserApiScript(script).toLoadedMessage()

    suspend fun loadSavedUserApi(apiId: String): String {
        val updated = userApiRepository.setCurrentUserApi(apiId)
            ?: error("已保存 JS 解析源不存在")
        runtime.destroy()
        loadedRuntimeApiId = apiId
        capabilities.value = emptyList()
        scriptText = userApiRepository.readRawUserApiScript(apiId).orEmpty()
        settingsStore.updateCurrentApiSource(apiId)
        return "已设为默认解析源：${updated.name}；播放时会按启用顺序自动兜底"
    }

    suspend fun deleteSavedUserApi(apiId: String): String {
        val deleted = userApiRepository.deleteUserApi(apiId)
            ?: error("已保存 JS 解析源不存在")
        if (deleted.wasCurrent) {
            runtime.destroy()
            loadedRuntimeApiId = null
            capabilities.value = emptyList()
            scriptText = ""
            settingsStore.updateCurrentApiSource(null)
        }
        val runtimeText = if (deleted.wasCurrent) "；已卸载当前解析源" else ""
        val scriptText = if (deleted.scriptDeleted) "脚本已删除" else "脚本文件已不存在"
        return "已删除解析源 ${deleted.name}；$scriptText$runtimeText"
    }

    suspend fun testSavedUserApi(apiId: String): String {
        val saved = userApiRepository.loadUserApi(apiId)
            ?: error("已保存 JS 解析源不存在")
        val testRuntime = QuickJsUserApiRuntime(configStore = userApiPreferences)
        return try {
            val result = testRuntime.load(saved.script)
            val capabilityText = result.capabilities.joinToString { capability ->
                capability.source.value + ':' + capability.qualities.joinToString { quality -> quality.lxName }
            }.ifBlank { "无可用能力" }
            "测试通过：${result.script.name}；$capabilityText"
        } finally {
            testRuntime.destroy()
        }
    }

    suspend fun toggleSavedUserApi(apiId: String, enabled: Boolean): String {
        val shouldUnloadRuntime = !enabled && (
            loadedRuntimeApiId == apiId || userApiRepository.loadCurrentUserApi()?.script?.id == apiId
        )
        val updated = userApiRepository.setUserApiEnabled(apiId, enabled)
            ?: error("已保存 JS 解析源不存在")
        if (shouldUnloadRuntime) {
            runtime.destroy()
            loadedRuntimeApiId = null
            capabilities.value = emptyList()
            scriptText = ""
            settingsStore.updateCurrentApiSource(null)
        }
        return "${if (enabled) "已启用" else "已停用"}解析源：${updated.name}"
    }

    suspend fun deleteAllSavedUserApis(): String {
        val deleted = userApiRepository.deleteAllUserApis()
        if (deleted.hadCurrent) {
            runtime.destroy()
            loadedRuntimeApiId = null
            capabilities.value = emptyList()
            scriptText = ""
            settingsStore.updateCurrentApiSource(null)
        }
        return "已删除 ${deleted.count} 个解析源；移除 ${deleted.scriptDeletedCount} 个脚本"
    }

    suspend fun readTextFromUri(uri: Uri): String {
        return withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                ?: error("无法打开所选文件")
        }
    }

    suspend fun writeTextToUri(uri: Uri, text: String) {
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)
                ?.bufferedWriter()
                ?.use { it.write(text) }
                ?: error("无法写入所选文件")
        }
    }

    suspend fun importAndLoadSourceUri(
        uri: Uri,
        onProgress: ((completed: Int, total: Int) -> Unit)? = null,
    ): String {
        onProgress?.invoke(0, 1)
        val text = readTextFromUri(uri)
        scriptText = text
        val script = withContext(Dispatchers.Default) {
            UserApiParser.parse(text)
        }
        val message = loadUserApiScript(script)
        onProgress?.invoke(1, 1)
        return message
    }

    suspend fun importAndLoadSourceUrl(
        url: String,
        onProgress: ((completed: Int, total: Int) -> Unit)? = null,
    ): String {
        val trimmedUrl = url.trim()
        require(trimmedUrl.isNotBlank()) { "解析源 URL 不能为空" }
        onProgress?.invoke(0, 1)
        val script = importer.importFromUrl(trimmedUrl)
        scriptText = script.rawScript
        val message = loadUserApiScript(script)
        onProgress?.invoke(1, 1)
        return message
    }

    suspend fun exportBackupToUri(uri: Uri): String {
        val backupText = backupManager.exportBackup()
        writeTextToUri(uri, backupText)
        return "备份已导出：${backupText.length} 个字符"
    }

    suspend fun importBackupFromUri(uri: Uri): String {
        val backupText = readTextFromUri(uri)
        val result = backupManager.importBackup(backupText)
        val settings = settingsStore.settings.firstOrNull() ?: AppSettings()
        applyAppSettings(settings)
        return "备份已导入：${result.playlistCount} 个播放列表，${result.musicCount} 首歌曲"
    }

    suspend fun performSearch(
        keyword: String,
        sourceQuery: String,
        pageText: String = searchPage,
        limitText: String = searchLimit,
        append: Boolean = false,
    ): String {
        val selectedSource = sourceQuery.trim().ifBlank { "all" }
        logText = "正在搜索 ${selectedSource.toSourceDisplayLabel()}..."
        searchLoading = true
        searchError = null
        return try {
            runCatching {
            val currentKeyword = searchKeyword
            val currentSource = searchSource
            val currentPage = searchPage.toIntOrNull() ?: 1
            val currentResults = searchResults
            val outcome = discoverMusicController.search(
                keyword = keyword,
                sourceQuery = sourceQuery,
                pageText = pageText,
                limitText = limitText,
            )
            // long: 平台失败不能伪装成空搜索；保留已加载页码，使手动重试仍请求缺失的一页。
            if (outcome.results.isEmpty() && outcome.failureLabel.isNotBlank()) {
                error("音乐平台暂时无法响应，请检查网络后重试")
            }
            val displayResults = if (
                append &&
                outcome.keyword == currentKeyword &&
                outcome.selectedSource.equals(currentSource, ignoreCase = true) &&
                outcome.page > currentPage
            ) {
                (currentResults + outcome.results)
                    .distinctBy { "${it.source.value}:${it.id}" }
            } else {
                outcome.results
            }
            searchKeyword = outcome.keyword
            searchSource = outcome.selectedSource
            searchPage = outcome.page.toString()
            searchLimit = outcome.limit.toString()
            searchTotal = outcome.total
            searchAllPage = outcome.allPage
            searchResults = displayResults
            val message = outcome.toUserVisibleMessage()
            if (append) {
                "$message；已加载 ${displayResults.size} 首"
            } else {
                message
            }
            }.getOrElse {
                if (it is CancellationException) throw it
                searchError = it.message ?: "网络请求失败，请重试"
                "搜索失败：${it.message}"
            }
        } finally {
            searchLoading = false
        }
    }

    suspend fun saveSearchResultsToPlaylist(): String {
        val outcome = discoverMusicController.saveSearchResultsAsPlaylist(
            keyword = searchKeyword,
            results = searchResults,
        )
        selectedPlaylistId = outcome.playlistId
        playlistName = outcome.playlistName
        val playMessage = runCatching {
            playPlaylistMusic(searchResults)
        }.getOrElse { "自动播放失败：${it.message}" }
        return "已加入播放列表：${outcome.playlistName}（${outcome.savedCount} 首）；$playMessage"
    }

    suspend fun saveOnlineResultToPlaylist(result: OnlineMusicListResult): String {
        val outcome = discoverMusicController.saveOnlineListAsPlaylist(result)
        selectedPlaylistId = outcome.playlistId
        playlistName = outcome.playlistName
        val playMessage = runCatching {
            playPlaylistMusic(result.list)
        }.getOrElse { "自动播放失败：${it.message}" }
        return "已加入播放列表：${outcome.playlistName}（${outcome.savedCount} 首）；$playMessage"
    }

    fun savePlaylistWithFeedback(saveAction: suspend () -> String) {
        scope.launch {
            val result = runCatching { saveAction() }
            logText = result.getOrElse { "加入播放列表失败：${it.message}" }
            result.onSuccess { message ->
                showFeedback(message)
            }
        }
    }

    suspend fun loadLeaderboards(sourceQuery: String): String {
        rankingContentVersion++
        leaderboardListsLoading = true
        leaderboardListsError = null
        return try {
            val outcome = discoverMusicController.loadLeaderboards(sourceQuery)
            leaderboardSource = outcome.selectedSource
            leaderboardLists = outcome.lists
            selectedLeaderboard = outcome.selected
            leaderboardPage = "1"
            leaderboardMusicResult = null
            outcome.toUserVisibleMessage()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            leaderboardListsError = error.message ?: "网络请求失败，请重试"
            throw error
        } finally {
            leaderboardListsLoading = false
        }
    }

    suspend fun loadLeaderboardMusic(
        board: OnlineListInfo,
        pageText: String = leaderboardPage,
        limitText: String = leaderboardLimit,
        append: Boolean = false,
    ): String {
        leaderboardMusicLoading = true
        leaderboardMusicError = null
        return try {
            val outcome = discoverMusicController.loadLeaderboardMusic(
                board = board,
                pageText = pageText,
                limitText = limitText,
            )
            val result = outcome.result
            val currentResult = leaderboardMusicResult
            val displayResult = if (
                append &&
                currentResult?.info?.id == result.info.id &&
                currentResult.source == result.source &&
                result.page > currentResult.page
            ) {
                result.copy(
                    list = (currentResult.list + result.list)
                        .distinctBy { "${it.source.value}:${it.id}" },
                )
            } else {
                result
            }
            selectedLeaderboard = result.info
            leaderboardSource = result.source.value
            leaderboardPage = displayResult.page.toString()
            leaderboardLimit = result.limit.toString()
            leaderboardMusicResult = displayResult
            outcome.toUserVisibleMessage()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            leaderboardMusicError = error.message ?: "网络请求失败，请重试"
            throw error
        } finally {
            leaderboardMusicLoading = false
        }
    }

    suspend fun loadSongLists(sourceQuery: String): String {
        songBrowserContentVersion++
        songListsLoading = true
        return try {
            val outcome = discoverMusicController.loadSongLists(sourceQuery)
            songListSource = outcome.selectedSource
            songLists = outcome.lists
            selectedSongList = null
            songListPage = "1"
            songListMusicResult = null
            songListMusicRequestId++
            songListMusicLoading = false
            songListMusicError = null
            outcome.toUserVisibleMessage()
        } finally {
            songListsLoading = false
        }
    }

    suspend fun loadSongListMusic(
        songList: OnlineListInfo,
        pageText: String = songListPage,
        limitText: String = songListLimit,
        append: Boolean = false,
    ): String {
        val requestId = ++songListMusicRequestId
        songListMusicLoading = true
        songListMusicError = null
        if (!append) {
            songDetailContentVersion++
            songListMusicResult = null
        }
        return try {
            val outcome = discoverMusicController.loadSongListMusic(
                songList = songList,
                pageText = pageText,
                limitText = limitText,
            )
            // long: 快速切换或刷新歌单时，旧响应不能覆盖新歌单的详情与加载状态。
            if (requestId != songListMusicRequestId) return "已忽略过期歌单请求"
            val result = outcome.result
            val currentResult = songListMusicResult
            val displayResult = if (
                append &&
                currentResult?.info?.id == result.info.id &&
                currentResult.source == result.source &&
                result.page > currentResult.page
            ) {
                result.copy(
                    list = (currentResult.list + result.list)
                        .distinctBy { "${it.source.value}:${it.id}" },
                )
            } else {
                result
            }
            selectedSongList = result.info
            songListSource = result.source.value
            songListPage = displayResult.page.toString()
            songListLimit = result.limit.toString()
            songListMusicResult = displayResult
            outcome.toUserVisibleMessage()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (requestId == songListMusicRequestId) {
                songListMusicError = error.message?.takeIf { it.isNotBlank() } ?: "暂时无法获取歌曲，请稍后重试。"
            }
            throw error
        } finally {
            if (requestId == songListMusicRequestId) songListMusicLoading = false
        }
    }

    suspend fun importPublicPlaylist(input: String): String {
        val outcome = discoverMusicController.importPublicPlaylist(input)
        publicPlaylistImportInput = ""
        selectedPlaylistId = outcome.saveOutcome.playlistId
        playlistName = outcome.saveOutcome.playlistName
        selectedSectionName = AppSection.PLAYLISTS.name
        libraryRouteName = LibraryRoute.PLAYLISTS.name
        songListDetailId = null
        return outcome.toUserVisibleMessage()
    }

    fun previewCurrentLyricLine(rawLyric: String, positionMs: Long = playerState.currentPositionMs): String {
        if (rawLyric.isBlank()) return "暂无歌词"
        val parsed = LrcParser.parse(rawLyric)
        return LrcParser.currentLine(parsed, positionMs)
            ?.text
            ?: "暂无当前歌词"
    }

    suspend fun loadLyricFromSourceFor(music: MusicItem): String {
        val response = metadataClient.getLyric(music)
        lyricText = response.lyric
        lyricPreview = previewCurrentLyricLine(response.lyric)
        val status = "已从内容来源加载 ${music.name} 的歌词"
        libraryRepository.cacheLyric(
            music = music,
            lyric = response.lyric,
            translatedLyric = response.tlyric,
            romanizedLyric = response.rlyric,
        )
        return status
    }

    suspend fun loadNativeLyricFor(music: MusicItem): String {
        val lyric = sourceRegistry.getLyric(music)
            ?.takeIf { it.isNotBlank() }
            ?: error("当前数据源暂无歌词")
        lyricText = lyric
        lyricPreview = previewCurrentLyricLine(lyric)
        val status = "已加载 ${music.name} 的歌词"
        libraryRepository.cacheLyric(
            music = music,
            lyric = lyric,
            translatedLyric = null,
            romanizedLyric = null,
        )
        return status
    }

    suspend fun loadArtworkFromSourceFor(music: MusicItem): String {
        val pictureUrl = metadataClient.getPictureUrl(music)
        val updated = music.copy(artworkUrl = pictureUrl)
        artworkUrl = pictureUrl
        artworkPath = ""

        libraryRepository.upsertMusic(updated)
        return "已从内容来源加载 ${music.name} 的封面"
    }

    suspend fun loadPlaybackLyricFor(music: MusicItem): String {
        val lyricMusic = music.toLyricLookupMusic()
        val cached = libraryRepository.getCachedLyric(music)
            ?: libraryRepository.getCachedLyric(lyricMusic)
        if (cached != null) {
            lyricText = cached.lyric
            lyricPreview = previewCurrentLyricLine(cached.lyric)
            val status = "已读取 ${lyricMusic.name} 的缓存歌词"
            return status
        }

        if (metadataClient.supportsLyric(lyricMusic)) {
            return loadLyricFromSourceFor(lyricMusic)
        }

        if (sourceRegistry.supportsLyric(lyricMusic)) {
            return loadNativeLyricFor(lyricMusic)
        }

        lyricText = ""
        lyricPreview = "${lyricMusic.name} 暂无歌词"
        val status = "${lyricMusic.name} 暂无缓存歌词"
        return status
    }

    suspend fun loadPlaybackLyricFor(musicCandidates: List<MusicItem>): String {
        val candidates = musicCandidates
            .flatMap { listOf(it.toLyricLookupMusic(), it) }
            .distinctBy { it.playbackIdentityKey() }
        var lastStatus = candidates.firstOrNull()?.let { "${it.name} 暂无歌词" } ?: "暂无歌词"
        var lastError: Throwable? = null
        for (candidate in candidates) {
            val result = runCatching { loadPlaybackLyricFor(candidate) }
            result.onSuccess { status ->
                if (lyricText.isNotBlank()) return status
                lastStatus = status
            }.onFailure { error ->
                currentCoroutineContext().ensureActive()
                lastError = error
                lastStatus = "歌词加载失败：${error.message ?: error::class.java.simpleName}"
            }
        }
        lyricText = ""
        lyricPreview = lastStatus
        lastError?.let { Log.w(AppLogTag, "Playback lyric lookup failed", it) }
        return lastStatus
    }

    suspend fun loadPlaybackArtworkFor(music: MusicItem): String {
        val artworkMusic = music.toLyricLookupMusic()
        val cached = libraryRepository.getCachedArtwork(music)
            ?: libraryRepository.getCachedArtwork(artworkMusic)
        if (cached != null) {
            artworkPath = cached.localPath
            artworkUrl = cached.remoteUrl?.takeIf { it.isNotBlank() }
                ?: artworkMusic.artworkUrl.orEmpty()

            return "已读取 ${artworkMusic.name} 的缓存封面"
        }

        if (metadataClient.supportsPicture(artworkMusic)) {
            return loadArtworkFromSourceFor(artworkMusic)
        }

        artworkPath = ""
        artworkUrl = artworkMusic.artworkUrl.orEmpty()
        return artworkMusic.artworkUrl
            ?.takeIf { it.isNotBlank() }
            ?.let { "封面地址：$it" }
            ?: "${artworkMusic.name} 暂无封面"
    }

    suspend fun loadPlaybackArtworkFor(musicCandidates: List<MusicItem>): String {
        val candidates = musicCandidates
            .flatMap { listOf(it.toLyricLookupMusic(), it) }
            .distinctBy { it.playbackIdentityKey() }
        var lastPreview = candidates.firstOrNull()?.let { "${it.name} 暂无封面" } ?: "暂无封面"
        for (candidate in candidates) {
            val result = runCatching { loadPlaybackArtworkFor(candidate) }
            result.onSuccess { preview ->
                if (artworkPath.isNotBlank() || artworkUrl.isNotBlank()) return preview
                lastPreview = preview
            }.onFailure { error ->
                currentCoroutineContext().ensureActive()
                lastPreview = "封面加载失败：${error.message ?: error::class.java.simpleName}"
                Log.w(AppLogTag, "Playback artwork lookup failed", error)
            }
        }
        artworkPath = ""
        artworkUrl = candidates.firstOrNull()?.artworkUrl.orEmpty()
        return lastPreview
    }

    val sourcePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            logText = "正在读取解析源文件..."
            val result = runCatching {
                importAndLoadSourceUri(
                    uri = uri,
                    onProgress = sourceImportProgressUpdater("正在导入解析源"),
                )
            }
            logText = result.getOrElse { "读取失败：${it.message}" }
            showFeedback(logText)
            settleSourceImportProgress(result.isSuccess)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationPermissionGranted = granted
        logText = if (granted) {
            "通知权限已授权"
        } else {
            "通知权限被拒绝"
        }
    }

    val backupExportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            logText = "正在导出备份..."
            logText = runCatching {
                exportBackupToUri(uri)
            }.getOrElse { "备份导出失败：${it.message}" }
        }
    }

    val backupImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            logText = "正在导入备份..."
            logText = runCatching {
                importBackupFromUri(uri)
            }.getOrElse { "备份导入失败：${it.message}" }
        }
    }

    LaunchedEffect(Unit) {
        runCatching {
            libraryRepository.ensurePlaylist(
                playlistId = FavoritesPlaylistId,
                name = FavoritesPlaylistName,
                type = "favorite",
            )
            libraryRepository.ensurePlaylist(
                playlistId = DownloadsPlaylistId,
                name = DownloadsPlaylistName,
                type = "download",
            )
        }.onFailure { error ->
            logText = "初始化系统歌单失败：${error.message}"
        }
    }

    LaunchedEffect(externalSourceUri) {
        val uri = externalSourceUri ?: return@LaunchedEffect
        logText = "正在导入外部 JS 解析源..."
        val result = runCatching {
            "外部解析源已导入：${importAndLoadSourceUri(uri, sourceImportProgressUpdater("正在导入解析源"))}"
        }
        logText = result.getOrElse { "外部解析源导入失败：${it.message}" }
        settleSourceImportProgress(result.isSuccess)
        onExternalSourceUriConsumed()
    }

    LaunchedEffect(externalAudioUri) {
        val uri = externalAudioUri ?: return@LaunchedEffect
        logText = "正在打开外部音频..."
        logText = runCatching {
            playExternalAudioUri(uri)
        }.getOrElse { "外部音频打开失败：${it.message}" }
        onExternalAudioUriConsumed()
    }

    LaunchedEffect(session) {
        session.awaitReady()
        settingsStore.settings.firstOrNull()?.let(::applyAppSettings)
        queue.state.value.current?.let(::applyMusicToForm)
    }
    LaunchedEffect(session) {
        session.messages.collect { if (it.isNotBlank()) logText = it }
    }

    LaunchedEffect(selectedSection, leaderboardSource) {
        if (selectedSection != AppSection.RANKINGS) return@LaunchedEffect
        if (leaderboardLists.any { it.source.value == leaderboardSource }) return@LaunchedEffect
        logText = "正在加载排行榜..."
        val message = runCatching {
            loadLeaderboards(leaderboardSource)
        }.getOrElse { error ->
            loadFailureMessage("排行榜加载失败", error) ?: return@LaunchedEffect
        }
        logText = message
    }

    LaunchedEffect(
        selectedSection,
        selectedLeaderboard?.source?.value,
        selectedLeaderboard?.id,
        leaderboardMusicResult?.source?.value,
        leaderboardMusicResult?.info?.id,
    ) {
        val board = selectedLeaderboard ?: return@LaunchedEffect
        if (selectedSection != AppSection.RANKINGS) return@LaunchedEffect
        if (leaderboardMusicResult?.source == board.source && leaderboardMusicResult?.info?.id == board.id) {
            return@LaunchedEffect
        }
        logText = "正在加载排行榜歌曲..."
        val message = runCatching {
            loadLeaderboardMusic(board, pageText = "1")
        }.getOrElse { error ->
            loadFailureMessage("排行榜歌曲加载失败", error) ?: return@LaunchedEffect
        }
        logText = message
    }

    LaunchedEffect(selectedSection, songListSource) {
        if (selectedSection != AppSection.SONG_LISTS) return@LaunchedEffect
        if (songLists.any { it.source.value == songListSource }) return@LaunchedEffect
        logText = "正在加载歌单..."
        val message = runCatching {
            loadSongLists(songListSource)
        }.getOrElse { error ->
            loadFailureMessage("歌单加载失败", error) ?: return@LaunchedEffect
        }
        logText = message
    }

    val playingState = playbackUiState as? PlaybackUiState.Playing
    val nowPlayingMusic = playingState?.displayMusic
    val activePlaybackMusic = playingState?.music
    val resolvingMusic = (playbackUiState as? PlaybackUiState.ResolvingUrl)?.request?.music
    val errorMusic = (playbackUiState as? PlaybackUiState.Error)?.music
    val selectedMusic = queueState.current
    val displayMusic = resolvingMusic ?: nowPlayingMusic ?: errorMusic ?: selectedMusic
    val playingMusicKeys = remember(nowPlayingMusic) {
        nowPlayingMusic
            ?.let { setOf(it.playbackIdentityKey()) + it.downloadStateKeys() }
            ?: emptySet()
    }
    val favoriteMusicKeys = remember(favoriteMusic) {
        favoriteMusic.map { it.playbackIdentityKey() }.toSet()
    }
    // long 2026-07-04 00:08:01: 播放详情只在解析源真正命中后展示源名和音质，避免本地或直链播放时给出误导性的来源提示。
    val playbackResolveInfo = playingState?.resolverSourceId
        ?.takeIf { it.isNotBlank() }
        ?.let { resolverId ->
            val resolverName = savedUserApis.firstOrNull { it.id == resolverId }
                ?.name
                ?.takeIf { it.isNotBlank() }
                ?: resolverId
            "解析源：$resolverName · 音质：${playingState.quality.lxName}"
        }

    LaunchedEffect(displayMusic, activePlaybackMusic, capabilities.value) {
        val metadataMusic = displayMusic
        if (metadataMusic == null) {
            lyricText = ""
            lyricPreview = "暂无当前歌词"

            artworkPath = ""
            artworkUrl = ""

            return@LaunchedEffect
        }
        lyricText = ""
        lyricPreview = "正在加载歌词..."
        artworkPath = ""
        artworkUrl = metadataMusic.artworkUrl.orEmpty()

        val lyricTargets = listOfNotNull(
            metadataMusic,
            activePlaybackMusic?.takeUnless { it.playbackIdentityKey() == metadataMusic.playbackIdentityKey() },
        )
        runCatching {
            loadPlaybackLyricFor(lyricTargets)
        }.getOrElse { error ->
            currentCoroutineContext().ensureActive()
            lyricText = ""
            lyricPreview = "歌词加载失败：${error.message}"
            lyricPreview
        }
        artworkPath = ""
        artworkUrl = metadataMusic.artworkUrl.orEmpty()

        runCatching {
            loadPlaybackArtworkFor(lyricTargets)
        }.onFailure { error ->
            currentCoroutineContext().ensureActive()
            artworkPath = ""
            artworkUrl = metadataMusic.artworkUrl.orEmpty()

        }
    }

    LaunchedEffect(lyricText, playerState.currentPositionMs) {
        if (lyricText.isBlank()) return@LaunchedEffect
        lyricPreview = previewCurrentLyricLine(
            rawLyric = lyricText,
            positionMs = playerState.currentPositionMs,
        )
    }

    fun currentSleepTimerLabel(): String {
        val endAt = sleepTimerEndAtMs ?: return if (currentPlaybackSettings.sleepTimerMinutes > 0) {
            "${currentPlaybackSettings.sleepTimerMinutes} 分"
        } else {
            "定时"
        }
        val remainingMinutes = ((endAt - System.currentTimeMillis()).coerceAtLeast(0L) + 59_999L) / 60_000L
        return "${remainingMinutes.coerceAtLeast(1L)} 分"
    }

    DisposableEffect(Unit) {
        // long: UI 只清理自身下载表单；播放会话与自动续播消费者由应用进程持有。
        onDispose { downloadTaskChannel.close() }
    }

    fun playPauseCurrent() {
        scope.launch {
            if (playerState.isPlaying) {
                playbackController.saveCurrentPlaybackPosition()?.let { error ->
                    logText = "保存播放进度失败：${error.message}"
                }
                session.pause()
            } else {
                val musicToStart = nowPlayingMusic ?: selectedMusic
                if (playerState.currentUrl == null && musicToStart != null) {
                    logText = "正在解析 ${musicToStart.name}..."
                    logText = runCatching {
                        playMusic(musicToStart, restoreSavedPosition = nowPlayingMusic != null)
                    }.getOrElse { "播放失败：${it.message}" }
                } else {
                    player.play()
                }
            }
        }
    }

    fun playPrevious() {
        scope.launch {
            logText = "正在播放上一首..."
            logText = runCatching {
                playPreviousQueuedMusic()
            }.getOrElse { "播放上一首失败：${it.message}" }
        }
    }

    fun playNext() {
        scope.launch {
            logText = "正在播放下一首..."
            logText = runCatching {
                playNextQueuedMusic()
            }.getOrElse { "播放下一首失败：${it.message}" }
        }
    }

    fun removeQueueIndex(index: Int) {
        scope.launch {
            logText = runCatching {
                removeQueueItem(index)
            }.getOrElse { "移除队列歌曲失败：${it.message}" }
        }
    }

    fun clearQueue() {
        scope.launch {
            logText = runCatching {
                clearPlaybackQueue()
            }.getOrElse { "清空队列失败：${it.message}" }
        }
    }

    fun prepareQueueForMusic(music: MusicItem, tracks: List<MusicItem>): MusicItem {
        val musicKey = music.playbackIdentityKey()
        val dedupedTracks = tracks
            .ifEmpty { listOf(music) }
            .distinctBy { it.playbackIdentityKey() }
        val queueItems = if (dedupedTracks.any { it.playbackIdentityKey() == musicKey }) {
            dedupedTracks
        } else {
            listOf(music) + dedupedTracks
        }
        val startIndex = queueItems
            .indexOfFirst { it.playbackIdentityKey() == musicKey }
            .takeIf { it >= 0 }
            ?: 0
        return queue.replaceAll(queueItems, startIndex = startIndex) ?: music
    }

    fun playMusicFromListSafely(music: MusicItem, tracks: List<MusicItem>, actionLabel: String) {
        playbackDetailVisible = true
        scope.launch {
            logText = "正在解析 ${music.name}..."
            logText = runCatching {
                val selectedMusic = prepareQueueForMusic(music, tracks)
                applyMusicToForm(selectedMusic)
                libraryRepository.upsertMusic(selectedMusic)
                playMusic(selectedMusic, restoreSavedPosition = false)
            }.getOrElse { "$actionLabel 失败：${it.message}" }
        }
    }

    fun openMusicDetail(
        music: MusicItem,
        tracks: List<MusicItem> = emptyList(),
        fromTitle: String? = null,
    ) {
        val selectedMusic = prepareQueueForMusic(music, tracks)
        applyMusicToForm(selectedMusic)
        playbackDetailVisible = true
        scope.launch {
            logText = fromTitle
                ?.let { "正在播放 $it / ${selectedMusic.name}..." }
                ?: "正在播放 ${selectedMusic.name}..."
            logText = runCatching {
                playMusic(selectedMusic, restoreSavedPosition = false)
            }.getOrElse { "播放失败：${it.message}" }
        }
    }

    fun openQueueMusicDetail(index: Int) {
        val music = queue.select(index) ?: return
        applyMusicToForm(music)
        playbackDetailVisible = true
        scope.launch {
            logText = "正在播放队列歌曲：${music.name}..."
            logText = runCatching {
                playQueueItem(index, restoreSavedPosition = false)
            }.getOrElse { "队列歌曲播放失败：${it.message}" }
        }
    }

    fun favoriteMusicSafely(
        music: MusicItem,
        actionLabel: String,
        showResultFeedback: Boolean = true,
    ) {
        scope.launch {
            logText = runCatching {
                val favoriteKeys = favoriteMusic.map { it.playbackIdentityKey() }.toSet()
                if (music.playbackIdentityKey() in favoriteKeys) {
                    removeFavorite(music)
                } else {
                    addFavorite(music)
                }
            }.getOrElse { "$actionLabel 失败：${it.message}" }
            if (showResultFeedback) {
                showFeedback(logText)
            }
        }
    }

    fun toggleDisplayMusicFavorite() {
        val music = displayMusic
        if (music == null) {
            logText = "还没有可收藏的歌曲"
            return
        }
        favoriteMusicSafely(
            music = music,
            actionLabel = "收藏操作",
            showResultFeedback = false,
        )
    }

    fun cyclePlayModeSafely() {
        scope.launch {
            val nextMode = queue.cyclePlayMode()
            settingsStore.updatePlayMode(nextMode)
            // long 2026-07-04 00:13:06: 播放页工具按钮依靠图标和文案反馈状态变化，不再弹出全局提示遮挡控制区。
            logText = "播放模式：${nextMode.label}"
        }
    }

    fun toggleSleepTimer() {
        val minutes = currentPlaybackSettings.sleepTimerMinutes.takeIf { it > 0 } ?: 30
        session.toggleSleepTimer(minutes)
        logText = if (session.sleepTimerEndAtMs.value == null) "已取消倒计时暂停" else "已开启倒计时暂停：$minutes 分钟"
    }

    fun downloadMusicSafely(
        music: MusicItem,
        actionLabel: String,
        showResultFeedback: Boolean = true,
    ) {
        val keys = music.downloadStateKeys()
        val existingState = keys.firstNotNullOfOrNull(downloadStates::get)
        if (existingState != null) {
            val stateMessage = when (existingState) {
                TrackDownloadState.QUEUED -> "${music.name} 已在下载队列中"
                TrackDownloadState.DOWNLOADING -> "${music.name} 正在下载"
                TrackDownloadState.DOWNLOADED -> "${music.name} 已下载"
                TrackDownloadState.NONE -> "已加入下载队列：${music.name}"
            }

            logText = stateMessage
            if (showResultFeedback) {
                showFeedback(stateMessage)
            }
            return
        }
        nextDownloadTaskId += 1
        val task = QueuedMusicDownload(
            id = nextDownloadTaskId,
            music = music,
            actionLabel = actionLabel,
            keys = keys,
        )
        val pendingCount = queuedDownloadTasks.size + (activeDownloadTask?.let { 1 } ?: 0)
        queuedDownloadTasks += task
        val queueText = if (pendingCount > 0) "已加入下载队列：${music.name}（前方 $pendingCount 个任务）" else "已加入下载队列：${music.name}"

        logText = queueText
        if (showResultFeedback) {
            showFeedback(queueText)
        }
        if (downloadTaskChannel.trySend(task).isFailure) {
            queuedDownloadTasks = queuedDownloadTasks.filterNot { it.id == task.id }
            val failureMessage = "$actionLabel 失败：下载队列不可用"

            logText = failureMessage
            if (showResultFeedback) {
                showFeedback(failureMessage)
            }
        }
    }

    fun loadRankingPage(board: OnlineListInfo, page: String) {
        scope.launch {
            val currentPage = leaderboardMusicResult?.page ?: leaderboardPage.toIntOrNull() ?: 1
            val nextPage = page.toIntOrNull()?.coerceAtLeast(currentPage + 1) ?: (currentPage + 1)
            if (leaderboardMusicLoading) return@launch
            logText = "正在加载更多排行榜歌曲..."
            logText = runCatching {
                loadLeaderboardMusic(board, pageText = nextPage.toString(), append = true)
            }.getOrElse { "加载更多排行榜歌曲失败：${it.message}" }
        }
    }

    fun loadSongListPage(songList: OnlineListInfo, page: String) {
        scope.launch {
            if (songListMusicLoading) return@launch
            val currentPage = songListMusicResult?.page ?: songListPage.toIntOrNull() ?: 1
            val nextPage = page.toIntOrNull()?.coerceAtLeast(currentPage + 1) ?: (currentPage + 1)
            logText = "正在加载更多歌单歌曲..."
            logText = runCatching {
                // long: 只有成功返回才推进页码，失败后重试仍加载缺失的那一页。
                loadSongListMusic(songList, pageText = nextPage.toString(), append = true)
            }.getOrElse { "加载更多歌单歌曲失败：${it.message}" }
        }
    }

    fun addCurrentSongToPlaylist(playlistId: String, playlistDisplayName: String) {
        scope.launch {
            logText = runCatching {
                val music = displayMusic ?: buildMusicFromForm()
                libraryRepository.addToPlaylist(playlistId, music)
                "已将 ${music.name} 加入 $playlistDisplayName"
            }.getOrElse { "加入播放列表失败：${it.message}" }
        }
    }

    fun removePlaylistMusic(music: MusicItem) {
        val playlist = playlists.firstOrNull { it.id == selectedPlaylistId }
        if (playlist == null) {
            logText = "请先选择播放列表再移除歌曲"
        } else {
            scope.launch {
                logText = runCatching {
                    val removed = libraryRepository.removeFromPlaylist(playlist.id, music)
                    if (removed > 0) {
                        "已从 ${playlist.name} 移除 ${music.name}"
                    } else {
                        "${playlist.name} 中没有 ${music.name}"
                    }
                }.getOrElse { "移除播放列表歌曲失败：${it.message}" }
            }
        }
    }

    fun movePlaylistMusic(music: MusicItem, offset: Int) {
        val playlist = playlists.firstOrNull { it.id == selectedPlaylistId }
        if (playlist == null) {
            logText = "请先选择播放列表再移动歌曲"
        } else {
            scope.launch {
                logText = runCatching {
                    if (libraryRepository.movePlaylistMusic(playlist.id, music, offset = offset)) {
                        if (offset < 0) "已上移：${music.name}" else "已下移：${music.name}"
                    } else {
                        "无法移动：${music.name}"
                    }
                }.getOrElse { "移动播放列表歌曲失败：${it.message}" }
            }
        }
    }

    fun navigateUpFromCurrentPage(): Boolean {
        return when {
            playbackDetailVisible -> {
                playbackDetailVisible = false
                true
            }
            selectedSection == AppSection.RANKINGS && searchDetailVisible -> {
                searchDetailVisible = false
                true
            }
            selectedSection == AppSection.SONG_LISTS && songListDetailId != null -> {
                songListDetailId = null
                true
            }
            selectedSection == AppSection.PLAYLISTS && libraryRoute != LibraryRoute.HOME -> {
                libraryRouteName = LibraryRoute.HOME.name
                true
            }
            (selectedSection == AppSection.SETTINGS || selectedSection == AppSection.SOURCES) &&
                settingsRoute != SettingsRoute.MENU -> {
                settingsRouteName = SettingsRoute.MENU.name
                true
            }
            else -> false
        }
    }

    fun handleRootExitGesture() {
        val now = System.currentTimeMillis()
        if (now - lastExitGestureAt <= 2_000L) {
            (context as? Activity)?.finish()
        } else {
            lastExitGestureAt = now
            Toast.makeText(context, "再按一次退出", Toast.LENGTH_SHORT).show()
        }
    }

    fun handleAppBack() {
        if (!navigateUpFromCurrentPage()) {
            handleRootExitGesture()
        }
    }

    BackHandler {
        handleAppBack()
    }

    val isTopLevelPage = when (selectedSection) {
        AppSection.RANKINGS -> !searchDetailVisible
        AppSection.SONG_LISTS -> songListDetailId == null
        AppSection.PLAYLISTS -> libraryRoute == LibraryRoute.HOME
        AppSection.SETTINGS,
        AppSection.SOURCES -> settingsRoute == SettingsRoute.MENU
        else -> true
    }

    fun openSourceFileImport() {
        sourcePicker.launch(arrayOf("text/javascript", "application/javascript", "text/*", "*/*"))
    }

    fun importSourceUrlFromDialog() {
        // long: 请求使用提交瞬间的地址，清空表单或再次编辑不能影响已启动的导入。
        val submittedUrl = sourceUrl.trim()
        sourceUrl = ""
        sourceUrlDialogVisible = false
        scope.launch {
            logText = "正在导入解析源..."
            val result = runCatching {
                importAndLoadSourceUrl(
                    url = submittedUrl,
                    onProgress = sourceImportProgressUpdater("正在导入解析源"),
                )
            }
            logText = result.getOrElse { "导入解析源失败：${it.message}" }
            showFeedback(logText)
            settleSourceImportProgress(result.isSuccess)
        }
    }

    fun deleteAllSourcesFromDialog() {
        deleteAllSourcesDialogVisible = false
        scope.launch {
            logText = "正在删除全部已保存解析源..."
            logText = runCatching {
                deleteAllSavedUserApis()
            }.getOrElse { "删除全部已保存解析源失败：${it.message}" }
        }
    }

    fun startMusicSearch() {
        if (searchInput.isBlank() || searchLoading) return
        searchContentVersion++
        // long: 输入草稿与已提交关键词分离，编辑未提交时分页仍属于当前结果集。
        searchKeyword = searchInput.trim()
        searchSource = "all"
        searchPage = "1"
        searchResults = emptyList()
        searchTotal = 0
        searchAllPage = 0
        searchLoading = true
        searchDetailVisible = true
        scope.launch { logText = performSearch(searchKeyword, "all", pageText = "1") }
    }

    val fixedSubpageHeader: (@Composable () -> Unit)? = when {
        selectedSection == AppSection.RANKINGS && searchDetailVisible -> {
            { AppBackToolbar(title = "搜索结果", onBack = { searchDetailVisible = false }) }
        }
        selectedSection == AppSection.SONG_LISTS && songListDetailId != null -> {
            val title = songLists.firstOrNull { it.id == songListDetailId }?.title ?: "歌单详情"
            { AppBackToolbar(title = title, onBack = { songListDetailId = null }) }
        }
        selectedSection == AppSection.PLAYLISTS && libraryRoute != LibraryRoute.HOME -> {
            { AppBackToolbar(title = libraryRoute.title, onBack = { libraryRouteName = LibraryRoute.HOME.name }) }
        }
        (selectedSection == AppSection.SETTINGS || selectedSection == AppSection.SOURCES) &&
            settingsRoute == SettingsRoute.SOURCE -> {
            {
                AppBackToolbar(
                    title = settingsRoute.title,
                    onBack = { settingsRouteName = SettingsRoute.MENU.name },
                    actions = {
                        SourceToolbarActions(
                            savedCount = savedUserApis.size,
                            onUrlImport = { sourceUrl = ""; sourceUrlDialogVisible = true },
                            onFileImport = ::openSourceFileImport,
                            onDeleteAllSources = { deleteAllSourcesDialogVisible = true },
                        )
                    },
                )
            }
        }
        (selectedSection == AppSection.SETTINGS || selectedSection == AppSection.SOURCES) && settingsRoute != SettingsRoute.MENU -> {
            { AppBackToolbar(title = settingsRoute.title, onBack = { settingsRouteName = SettingsRoute.MENU.name }) }
        }
        else -> null
    }

    // long: 每个导航页保留独立位置；数据集变化只重置纵向锚点，不打断横向选择条，也不把分页视为新列表。
    val scrollContentKey = when (selectedSection) {
        AppSection.RANKINGS -> if (searchDetailVisible) "search" else "rankings"
        AppSection.SONG_LISTS -> if (songListDetailId == null) "song-browser" else "song-detail"
        AppSection.PLAYLISTS -> "library:${libraryRoute.name}"
        AppSection.SETTINGS, AppSection.SOURCES -> "settings:${settingsRoute.name}"
        else -> selectedSection.name
    }
    val scrollResetKey = when (selectedSection) {
        AppSection.RANKINGS -> if (searchDetailVisible) "$searchContentVersion"
            else "$leaderboardSource:${selectedLeaderboard?.id}:$rankingContentVersion"
        AppSection.SONG_LISTS -> if (songListDetailId == null) "$songListSource:$songBrowserContentVersion"
            else "$songListSource:$songListDetailId:$songDetailContentVersion"
        AppSection.PLAYLISTS -> if (libraryRoute == LibraryRoute.PLAYLISTS) selectedPlaylistId.orEmpty() else ""
        else -> ""
    }

    PlayerHomeShell(
        selectedSection = selectedSection,
        onSectionSelected = { section ->
            selectedSectionName = section.name
            playbackDetailVisible = false
            if (section != AppSection.RANKINGS) searchDetailVisible = false
            if (section != AppSection.SETTINGS) settingsRouteName = SettingsRoute.MENU.name
            if (section != AppSection.SONG_LISTS) songListDetailId = null
            if (section != AppSection.PLAYLISTS) libraryRouteName = LibraryRoute.HOME.name
        },
        playbackDetailVisible = playbackDetailVisible,
        showTopHeader = isTopLevelPage,
        showTopLevelNavigation = isTopLevelPage,
        scrollContentKey = scrollContentKey,
        scrollResetKey = scrollResetKey,
        onOpenPlaybackDetail = { playbackDetailVisible = true },
        onClosePlaybackDetail = { playbackDetailVisible = false },
        onPlayPause = ::playPauseCurrent,
        onPlayPrevious = ::playPrevious,
        onPlayNext = ::playNext,
        onOpenPlaybackQueue = { playbackQueueDialogVisible = true },
        currentMusic = displayMusic,
        playerState = playerState,
        lyricPreview = lyricPreview,
        feedbackMessage = feedbackMessage,
        feedbackNonce = feedbackNonce,
        artworkUrl = artworkUrl.ifBlank { displayMusic?.artworkUrl.orEmpty() },
        artworkPath = artworkPath,
        subpageHeader = fixedSubpageHeader,
        content = { isContentNearBottom ->
            when (selectedSection) {
                AppSection.RANKINGS -> {
                    val rankingsState = RankingsPageState(
                        searchKeyword = searchKeyword,
                        searchInput = searchInput,
                        recentSearches = recentSearchHistory.map { it.keyword }.distinct(),
                        recentlyPlayed = recentPlayedMusic.map { it.music }.distinctBy { it.playbackIdentityKey() },
                        searchPage = searchPage,
                        searchTotal = searchTotal,
                        searchAllPage = searchAllPage,
                        searchResults = searchResults,
                        isSearching = searchLoading,
                        searchError = searchError,
                        listsError = leaderboardListsError,
                        musicError = leaderboardMusicError,
                        supportedSources = sourceRegistry.registeredOnlineListSources(OnlineListType.LEADERBOARD),
                        source = leaderboardSource,
                        lists = leaderboardLists,
                        selectedList = selectedLeaderboard,
                        musicResult = leaderboardMusicResult,
                        page = leaderboardPage,
                        isLoadingLists = leaderboardListsLoading,
                        isLoadingMusic = leaderboardMusicLoading,
                        downloadStates = downloadStates,
                        playingMusicKeys = playingMusicKeys,
                        favoriteMusicKeys = favoriteMusicKeys,
                    )
                    if (searchDetailVisible) {
                        SearchDetailPage(
                            onAddMusicToPlaylist = { playlistTarget = it },
                            state = rankingsState,
                            canPlayMusic = ::canPlayMusic,
                            onBack = { searchDetailVisible = false },
                            onSearchKeywordChange = { searchInput = it },
                            onSearch = ::startMusicSearch,
                            onLoadSearchPage = { page ->
                                scope.launch {
                                    logText = performSearch(searchKeyword, "all", pageText = page, append = true)
                                }
                            },
                            onSelectMusic = { music -> openMusicDetail(music, searchResults, "搜索结果") },
                            onPlayMusic = { music -> playMusicFromListSafely(music, searchResults, "搜索歌曲播放") },
                            onAddFavorite = { music ->
                                favoriteMusicSafely(music, "搜索歌曲收藏", showResultFeedback = false)
                            },
                            onDownload = { music ->
                                // long 2026-07-04 12:07:22: 歌曲列表的收藏和下载按钮只改变按钮/列表状态，不再弹全局提示打断连续浏览。
                                downloadMusicSafely(music, "搜索歌曲下载", showResultFeedback = false)
                            },
                            onAddResultsToPlaylist = {
                                savePlaylistWithFeedback { saveSearchResultsToPlaylist() }
                            },
                            isContentNearBottom = isContentNearBottom,
                            showHeader = false,
                        )
                    } else {
                        RankingsPage(
                            onAddMusicToPlaylist = { playlistTarget = it },
                            state = rankingsState,
                            canPlayMusic = ::canPlayMusic,
                            onSearchKeywordChange = {
                                searchInput = it
                            },
                            onSearch = ::startMusicSearch,
                            onOpenFavorites = { selectedSectionName = AppSection.PLAYLISTS.name; libraryRouteName = LibraryRoute.FAVORITES.name },
                            onOpenPlaylists = { selectedSectionName = AppSection.PLAYLISTS.name; libraryRouteName = LibraryRoute.PLAYLISTS.name },
                            onPlayRecent = { music -> openMusicDetail(music, recentPlayedMusic.map { it.music }, "最近播放") },
                            onSourceChange = { leaderboardSource = it.trim() },
                            onLoadLists = {
                                scope.launch {
                                    logText = "正在加载排行榜..."
                                    logText = runCatching {
                                        loadLeaderboards(leaderboardSource)
                                    }.getOrElse { "排行榜加载失败：${it.message}" }
                                }
                            },
                            onSelectList = { board ->
                                selectedLeaderboard = board
                                leaderboardPage = "1"
                                leaderboardMusicResult = null
                                logText = "已选择排行榜：${board.title}"
                            },
                            onLoadMusic = { board ->
                                scope.launch {
                                    logText = "正在加载排行榜歌曲..."
                                    logText = runCatching {
                                        loadLeaderboardMusic(board)
                                    }.getOrElse { "排行榜歌曲加载失败：${it.message}" }
                                }
                            },
                            onLoadPage = ::loadRankingPage,
                            onSelectMusic = { result, music -> openMusicDetail(music, result.list, result.info.title) },
                            onPlayMusic = { music ->
                                playMusicFromListSafely(
                                    music = music,
                                    tracks = leaderboardMusicResult?.list.orEmpty(),
                                    actionLabel = "排行榜歌曲播放",
                                )
                            },
                            onAddMusicToFavorites = { music ->
                                favoriteMusicSafely(music, "排行榜歌曲收藏", showResultFeedback = false)
                            },
                            onDownloadMusic = { music ->
                                downloadMusicSafely(music, "排行榜歌曲下载", showResultFeedback = false)
                            },
                            onAddResultToPlaylist = { result ->
                                savePlaylistWithFeedback { saveOnlineResultToPlaylist(result) }
                            },
                            isContentNearBottom = isContentNearBottom,
                        )
                    }
                }

                AppSection.SONG_LISTS -> {
                    SongListsPage(
                            onAddMusicToPlaylist = { playlistTarget = it },
                        state = SongListsPageState(
                            supportedSources = sourceRegistry.registeredOnlineListSources(OnlineListType.SONG_LIST),
                            supportedImportSources = sourceRegistry.registeredPublicPlaylistImportSources(),
                            source = songListSource,
                            lists = songLists,
                            selectedList = selectedSongList,
                            musicResult = songListMusicResult,
                            page = songListPage,
                            isLoadingLists = songListsLoading,
                            isLoadingMusic = songListMusicLoading,
                            musicError = songListMusicError,
                            importInput = publicPlaylistImportInput,
                            importingPublicPlaylist = publicPlaylistImporting,
                            downloadStates = downloadStates,
                            playingMusicKeys = playingMusicKeys,
                            favoriteMusicKeys = favoriteMusicKeys,
                        ),
                        detailListId = songListDetailId,
                        onDetailListIdChange = { songListDetailId = it },
                        canPlayMusic = ::canPlayMusic,
                        onImportInputChange = { publicPlaylistImportInput = it },
                        onImportPublicPlaylist = {
                            scope.launch {
                                if (publicPlaylistImporting) return@launch
                                publicPlaylistImporting = true
                                logText = "正在导入公开歌单..."
                                logText = runCatching {
                                    importPublicPlaylist(publicPlaylistImportInput)
                                }.getOrElse { "导入公开歌单失败：${it.message}" }
                                publicPlaylistImporting = false
                            }
                        },
                        onSourceChange = {
                            songListMusicRequestId++
                            songListMusicLoading = false
                            songListMusicError = null
                            songListSource = it.trim()
                        },
                        onLoadLists = {
                            scope.launch {
                                logText = "正在加载歌单..."
                                logText = runCatching {
                                    loadSongLists(songListSource)
                                }.getOrElse { "歌单加载失败：${it.message}" }
                            }
                        },
                        onSelectList = { songList ->
                            songListMusicRequestId++
                            songListMusicLoading = false
                            songListMusicError = null
                            selectedSongList = songList
                            songListPage = "1"
                            songListMusicResult = null
                            logText = "已选择歌单：${songList.title}"
                        },
                        onLoadMusic = { songList ->
                            scope.launch {
                                logText = "正在加载歌单歌曲..."
                                logText = runCatching {
                                    loadSongListMusic(songList, pageText = "1")
                                }.getOrElse { "歌单歌曲加载失败：${it.message}" }
                            }
                        },
                        onLoadPage = ::loadSongListPage,
                        onSelectMusic = { result, music -> openMusicDetail(music, result.list, result.info.title) },
                        onPlayMusic = { music ->
                            playMusicFromListSafely(
                                music = music,
                                tracks = songListMusicResult?.list.orEmpty(),
                                actionLabel = "歌单歌曲播放",
                            )
                        },
                        onAddMusicToFavorites = { music ->
                            favoriteMusicSafely(music, "歌单歌曲收藏", showResultFeedback = false)
                        },
                        onDownloadMusic = { music ->
                            downloadMusicSafely(music, "歌单歌曲下载", showResultFeedback = false)
                        },
                        onAddResultToPlaylist = { result ->
                            savePlaylistWithFeedback { saveOnlineResultToPlaylist(result) }
                        },
                        isContentNearBottom = isContentNearBottom,
                        showDetailHeader = false,
                    )
                }

                AppSection.PLAYLISTS -> {
                    val visiblePlaylists = playlists.filterNot { it.id == DownloadsPlaylistId }
                    val visibleSelectedPlaylistId = selectedPlaylistId?.takeUnless { it == DownloadsPlaylistId }
                    val visibleSelectedPlaylistMusic = if (visibleSelectedPlaylistId == selectedPlaylistId) {
                        selectedPlaylistMusic
                    } else {
                        emptyList()
                    }
                    val visibleSelectedPlaylistName = visiblePlaylists
                        .firstOrNull { it.id == visibleSelectedPlaylistId }
                        ?.name
                    MyPlaylistsPage(
                        state = MyPlaylistsPageState(
                            queueState = queueState,
                            favoriteMusic = favoriteMusic,
                            downloadedMusic = downloadedMusic,
                            recentMusic = recentMusic,
                            playlists = visiblePlaylists,
                            selectedPlaylistId = visibleSelectedPlaylistId,
                            selectedPlaylistMusic = visibleSelectedPlaylistMusic,
                            recentPlayedMusic = recentPlayedMusic,
                            recentSearchHistory = recentSearchHistory,
                            playlistName = playlistName,
                            canAddCurrentSongToPlaylist = displayMusic != null || songmid.isNotBlank() || hash.isNotBlank(),
                        ),
                        route = libraryRoute,
                        onRouteChange = { libraryRouteName = it.name },
                        canPlayMusic = ::canPlayMusic,
                        onOpenQueueItem = ::openQueueMusicDetail,
                        onPlayQueueItem = ::openQueueMusicDetail,
                        onRemoveQueueItem = ::removeQueueIndex,
                        onClearQueue = ::clearQueue,
                        onOpenFavorite = { music -> openMusicDetail(music, favoriteMusic, "收藏") },
                        onPlayFavorite = { music -> openMusicDetail(music, favoriteMusic, "收藏") },
                        onRemoveFavorite = { music ->
                            scope.launch {
                                logText = runCatching {
                                    removeFavorite(music)
                                }.getOrElse { "取消收藏失败：${it.message}" }
                            }
                        },
                        onOpenDownloaded = { music -> openMusicDetail(music, downloadedMusic, "已下载歌曲") },
                        onPlayDownloaded = { music -> openMusicDetail(music, downloadedMusic, "已下载歌曲") },
                        onRemoveDownloaded = { music ->
                            scope.launch {
                                logText = runCatching {
                                    removeDownloadedMusic(music)
                                }.getOrElse { "移除已下载歌曲失败：${it.message}" }
                            }
                        },
                        onOpenRecent = { music -> openMusicDetail(music, recentMusic, "最近加入") },
                        onPlayRecent = { music -> openMusicDetail(music, recentMusic, "最近加入") },
                        onPlaylistNameChange = { playlistName = it },
                        onCreatePlaylist = {
                            scope.launch {
                                logText = runCatching {
                                    val createdId = libraryRepository.createPlaylist(playlistName.trim())
                                    selectedPlaylistId = createdId
                                    "已创建歌单：${playlistName.trim()}"
                                }.getOrElse { "创建播放列表失败：${it.message}" }
                                showFeedback(logText)
                            }
                        },
                        onSelectPlaylist = { playlist ->
                            selectedPlaylistId = playlist.id
                            playlistName = playlist.name
                            logText = "已选择播放列表：${playlist.name}"
                        },
                        onAddCurrentSongToPlaylist = { playlist ->
                            addCurrentSongToPlaylist(playlist.id, playlist.name)
                        },
                        onRenamePlaylist = { playlist ->
                            scope.launch {
                                logText = runCatching {
                                    val renamed = libraryRepository.renamePlaylist(
                                        playlistId = playlist.id,
                                        name = playlistName.trim(),
                                    )
                                    if (renamed) {
                                        "播放列表已重命名为 ${playlistName.trim()}"
                                    } else {
                                        "播放列表不存在：${playlist.name}"
                                    }
                                }.getOrElse { "重命名播放列表失败：${it.message}" }
                                showFeedback(logText)
                            }
                        },
                        onDeletePlaylist = { playlist ->
                            scope.launch {
                                logText = runCatching {
                                    val deleted = libraryRepository.deletePlaylist(playlist.id)
                                    if (deleted) {
                                        selectedPlaylistId = null
                                        "已删除播放列表：${playlist.name}"
                                    } else {
                                        "播放列表不存在：${playlist.name}"
                                    }
                                }.getOrElse { "删除播放列表失败：${it.message}" }
                            }
                        },
                        onPlayPlaylist = {
                            scope.launch {
                                logText = runCatching {
                                    playPlaylistMusic(selectedPlaylistMusic)
                                }.getOrElse { "播放列表播放失败：${it.message}" }
                            }
                        },
                        onOpenPlaylistMusic = { music ->
                            openMusicDetail(
                                music = music,
                                tracks = visibleSelectedPlaylistMusic,
                                fromTitle = visibleSelectedPlaylistName ?: "播放列表",
                            )
                        },
                        onPlayPlaylistMusic = { music ->
                            openMusicDetail(
                                music = music,
                                tracks = visibleSelectedPlaylistMusic,
                                fromTitle = visibleSelectedPlaylistName ?: "播放列表",
                            )
                        },
                        onMovePlaylistMusic = ::movePlaylistMusic,
                        onRemovePlaylistMusic = ::removePlaylistMusic,
                        onOpenHistory = { entry ->
                            openMusicDetail(
                                music = entry.music,
                                tracks = recentPlayedMusic.map { it.music },
                                fromTitle = "播放历史",
                            )
                        },
                        onPlayHistory = { entry ->
                            openMusicDetail(
                                music = entry.music,
                                tracks = recentPlayedMusic.map { it.music },
                                fromTitle = "播放历史",
                            )
                        },
                        onSearchAgain = { entry ->
                            if (!searchLoading) {
                                searchInput = entry.keyword
                                selectedSectionName = AppSection.RANKINGS.name
                                songListDetailId = null
                                libraryRouteName = LibraryRoute.HOME.name
                                settingsRouteName = SettingsRoute.MENU.name
                                // long: 历史重搜也先清空旧结果并锁定查询身份，失败后不能把旧列表当成新词的第一页。
                                startMusicSearch()
                            } else {
                                showFeedback("正在搜索，请稍后再试")
                            }
                        },
                        showDetailHeader = false,
                    )
                }

                AppSection.SETTINGS,
                AppSection.SOURCES -> {
                    when (settingsRoute) {
                        SettingsRoute.MENU -> {
                            val sanitizedContentSources = contentSourcePreferences.sanitized(sourceRegistry.allSources)
                            SettingsMenuSection(
                                currentSourceName = savedUserApis.firstOrNull { it.isCurrent }?.name,
                                savedSourceCount = savedUserApis.size,
                                enabledSourceCount = enabledPlaybackSourceCount,
                                sourceLoaded = enabledPlaybackSourceCount > 0 || capabilities.value.isNotEmpty(),
                                contentSourceSummary = "${sanitizedContentSources.enabledSourceIds.size} 个已启用 · 默认 ${musicSourceLabel(sanitizedContentSources.defaultSourceId)}",
                                currentPlaybackSettings = currentPlaybackSettings,
                                currentThemeMode = currentThemeMode,
                                notificationPermissionGranted = notificationPermissionGranted,
                                onThemeModeChange = ::updateThemeMode,
                                onOpenContentSource = { settingsRouteName = SettingsRoute.CONTENT_SOURCE.name },
                                onOpenSource = { settingsRouteName = SettingsRoute.SOURCE.name },
                                onOpenPlayback = { settingsRouteName = SettingsRoute.PLAYBACK.name },
                                onOpenNotification = { settingsRouteName = SettingsRoute.NOTIFICATION.name },
                                onOpenAppUpdate = { settingsRouteName = SettingsRoute.APP_UPDATE.name },
                                appVersion = appUpdates.currentVersion,
                            )
                        }

                        SettingsRoute.APP_UPDATE -> AppUpdateSection(appUpdateState, appUpdates)

                        SettingsRoute.CONTENT_SOURCE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ContentSourcesSection(
                                preferences = contentSourcePreferences,
                                availableSources = sourceRegistry.allSources,
                                onToggleSource = { sourceId, enabled ->
                                    scope.launch {
                                        logText = runCatching {
                                            saveContentSourcePreferences(
                                                nextPreferences = contentSourcePreferences.withEnabled(
                                                    source = sourceId,
                                                    enabled = enabled,
                                                    availableSources = sourceRegistry.allSources,
                                                ),
                                                message = "${if (enabled) "启用" else "停用"}内容来源：${sourceId.value.uppercase()}",
                                            )
                                        }.getOrElse { "更新内容来源失败：${it.message}" }
                                    }
                                },
                                onMoveSource = { sourceId, offset ->
                                    scope.launch {
                                        logText = runCatching {
                                            saveContentSourcePreferences(
                                                nextPreferences = contentSourcePreferences.moved(
                                                    source = sourceId,
                                                    offset = offset,
                                                    availableSources = sourceRegistry.allSources,
                                                ),
                                                message = if (offset < 0) "内容来源已上移" else "内容来源已下移",
                                            )
                                        }.getOrElse { "调整内容来源顺序失败：${it.message}" }
                                    }
                                },
                                onSetDefaultSource = { sourceId ->
                                    scope.launch {
                                        logText = runCatching {
                                            saveContentSourcePreferences(
                                                nextPreferences = contentSourcePreferences.withDefault(
                                                    source = sourceId,
                                                    availableSources = sourceRegistry.allSources,
                                                ),
                                                message = "默认内容来源：${sourceId.value.uppercase()}",
                                            )
                                        }.getOrElse { "设置默认内容来源失败：${it.message}" }
                                    }
                                },
                            )
                        }

                        SettingsRoute.SOURCE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SourcesSection(
                                state = SourcesSectionState(
                                    savedUserApis = savedUserApis,
                                    importProgress = sourceImportProgress,
                                ),
                                onConfigureSource = { configuringSource = it },
                                onLoadSavedSource = { apiId ->
                                    scope.launch {
                                        logText = "正在加载已保存解析源..."
                                        logText = runCatching {
                                            loadSavedUserApi(apiId)
                                        }.getOrElse { "加载已保存解析源失败：${it.message}" }
                                        showFeedback(logText)
                                    }
                                },
                                onTestSavedSource = { apiId ->
                                    scope.launch {
                                        logText = "正在测试已保存解析源..."
                                        logText = runCatching {
                                            testSavedUserApi(apiId)
                                        }.getOrElse { "测试已保存解析源失败：${it.message}" }
                                        showFeedback(logText)
                                    }
                                },
                                onViewRawSource = { apiId, onLoaded ->
                                    scope.launch {
                                        logText = "正在读取已保存解析源..."
                                        logText = runCatching {
                                            val rawScript = userApiRepository.readRawUserApiScript(apiId)
                                                ?: error("已保存 JS 解析源不存在")
                                            onLoaded(rawScript)
                                            "已载入解析源脚本"
                                        }.getOrElse { "读取已保存解析源失败：${it.message}" }
                                    }
                                },
                                onToggleSavedSource = { apiId, enabled ->
                                    scope.launch {
                                        logText = "正在更新已保存解析源..."
                                        logText = runCatching {
                                            toggleSavedUserApi(apiId, enabled)
                                        }.getOrElse { "更新已保存解析源失败：${it.message}" }
                                        showFeedback(logText)
                                    }
                                },
                                onMoveSavedSource = { apiId, offset ->
                                    scope.launch {
                                        logText = runCatching {
                                            if (userApiRepository.moveUserApi(apiId, offset)) {
                                                if (offset < 0) "解析源已上移" else "解析源已下移"
                                            } else {
                                                "解析源无法移动"
                                            }
                                        }.getOrElse { "移动已保存解析源失败：${it.message}" }
                                    }
                                },
                                onDeleteSavedSource = { apiId ->
                                    scope.launch {
                                        logText = "正在删除已保存解析源..."
                                        logText = runCatching {
                                            deleteSavedUserApi(apiId)
                                        }.getOrElse { "删除已保存解析源失败：${it.message}" }
                                    }
                                },
                            )
                        }

                        SettingsRoute.PLAYBACK -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsSection(
                            volumeText = volumeText,
                            onVolumeTextChange = { volumeText = it.trim() },
                            playbackRateText = playbackRateText,
                            onPlaybackRateTextChange = { playbackRateText = it.trim() },
                            sleepTimerText = sleepTimerText,
                            onSleepTimerTextChange = { sleepTimerText = it.trim() },
                            currentPlaybackSettings = currentPlaybackSettings,
                            currentMusicResolveSettings = currentMusicResolveSettings,
                            onSavePlaybackSettings = { settings, failurePrefix ->
                                scope.launch {
                                    logText = runCatching {
                                        savePlaybackSettings(settings)
                                    }.getOrElse { "$failurePrefix: ${it.message}" }
                                    showFeedback(logText)
                                }
                            },
                            onSaveMusicResolveSettings = { settings, failurePrefix ->
                                scope.launch {
                                    logText = runCatching {
                                        saveMusicResolveSettings(settings)
                                    }.getOrElse { "$failurePrefix: ${it.message}" }
                                    showFeedback(logText)
                                }
                            },
                            onCyclePlayMode = ::cyclePlayModeSafely,
                            onExportBackup = { backupExportPicker.launch("music-player-backup.json") },
                            onImportBackup = { backupImportPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        )
                        }
                        SettingsRoute.NOTIFICATION -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            NotificationSettingsSection(
                                currentPlaybackSettings = currentPlaybackSettings,
                                notificationPermissionGranted = notificationPermissionGranted,
                                showNotificationPermissionRequest = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                                onSavePlaybackSettings = { settings, failurePrefix ->
                                    scope.launch {
                                        logText = runCatching {
                                            savePlaybackSettings(settings)
                                        }.getOrElse { "$failurePrefix: ${it.message}" }
                                        showFeedback(logText)
                                    }
                                },
                                onRequestNotificationPermission = {
                                    if (hasNotificationPermission()) {
                                        notificationPermissionGranted = true
                                        logText = "通知权限已授权"
                                        showFeedback(logText)
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        notificationPermissionGranted = true
                                        logText = "当前系统无需单独通知授权"
                                        showFeedback(logText)
                                    }
                                },
                            )
                        }
                    }
                }

                else -> Unit
            }
        },
        playbackDetail = {
            PlaybackDetailPage(
                state = PlaybackDetailPageState(
                    currentMusic = displayMusic,
                    playerState = playerState,
                    queueState = queueState,
                    playbackUiState = playbackUiState,
                    logText = logText,
                    lyricText = lyricText,
                    lyricPreview = lyricPreview,
                    displayArtworkUrl = artworkUrl.ifBlank { displayMusic?.artworkUrl.orEmpty() },
                    displayArtworkPath = artworkPath,
                    playbackResolveInfo = playbackResolveInfo,
                    currentDownloadState = displayMusic
                        ?.downloadStateKeys()
                        ?.firstNotNullOfOrNull(downloadStates::get)
                        ?: TrackDownloadState.NONE,
                    isCurrentFavorite = displayMusic
                        ?.playbackIdentityKey()
                        ?.let { key -> favoriteMusic.any { it.playbackIdentityKey() == key } }
                        == true,
                    isSleepTimerActive = sleepTimerEndAtMs?.let { it > System.currentTimeMillis() } == true,
                    sleepTimerText = currentSleepTimerLabel(),
                ),
                onPlayPause = ::playPauseCurrent,
                onPrevious = ::playPrevious,
                onNext = ::playNext,
                onSeekToPosition = { positionMs -> player.seekTo(positionMs) },
                onToggleFavorite = ::toggleDisplayMusicFavorite,
                onCyclePlayMode = ::cyclePlayModeSafely,
                onOpenQueue = { playbackQueueDialogVisible = true },
                onDownloadCurrent = {
                    displayMusic?.let { music ->
                        downloadMusicSafely(music, "当前歌曲下载")
                    }
                },
                onToggleSleepTimer = ::toggleSleepTimer,
            )
        },
    )
    if (appUpdateState.dialogVisible) AppUpdateDialog(appUpdateState, appUpdates)
    playlistTarget?.let { music ->
        AddTrackToPlaylistDialog(
            music = music,
            playlists = playlists.filter { it.type == "manual" },
            onDismiss = { playlistTarget = null },
            onSave = { playlistId, name ->
                // long: 选曲保持不变，仅把目标曲目写入用户选择的歌单；新建与加入共用同一入口。
                if (playlistId == null) libraryRepository.createPlaylistWithMusic(name.trim(), music)
                else libraryRepository.addToPlaylist(playlistId, music)
                playlistTarget = null
                showFeedback("已加入歌单")
            },
        )
    }
    updateAlert?.let { alert ->
        fun dismissUpdate() {
            updateAlert = null
            scope.launch { userApiPreferences.dismissUpdate(alert) }
        }
        UserApiUpdateDialog(
            alert = alert,
            onDismiss = ::dismissUpdate,
            onOpen = { url ->
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    .onSuccess { dismissUpdate() }
                    .onFailure { Toast.makeText(context, "无法打开更新页面", Toast.LENGTH_SHORT).show() }
            },
        )
    }
    configuringSource?.let { apiId ->
        UserApiConfigDialog(
            scriptId = apiId, repository = userApiRepository, preferences = userApiPreferences,
            onSaved = {
                if (userApiRepository.getCurrentUserApiSummary()?.id == apiId) {
                    userApiRepository.loadUserApi(apiId)?.let { loadUserApiScript(it.script) }
                }
            },
            onDismiss = { configuringSource = null },
        )
    }
    if (sourceUrlDialogVisible) {
        UrlImportDialog(
            sourceUrl = sourceUrl,
            onSourceUrlChange = { sourceUrl = it },
            onDismiss = { sourceUrl = ""; sourceUrlDialogVisible = false },
            onImport = ::importSourceUrlFromDialog,
        )
    }
    if (deleteAllSourcesDialogVisible) {
        DeleteAllSourcesDialog(
            count = savedUserApis.size,
            onDismiss = { deleteAllSourcesDialogVisible = false },
            onConfirm = ::deleteAllSourcesFromDialog,
        )
    }
    if (playbackQueueDialogVisible) {
        PlaybackQueueDialog(
            queueState = queueState,
            canPlayMusic = ::canPlayMusic,
            onDismiss = { playbackQueueDialogVisible = false },
            onPlayQueueItem = { index ->
                playbackQueueDialogVisible = false
                openQueueMusicDetail(index)
            },
            onRemoveQueueItem = ::removeQueueIndex,
            onClearQueue = ::clearQueue,
        )
    }
}

private fun Set<Quality>.bestQuality(): Quality {
    val order = listOf(Quality.FLAC_24BIT, Quality.FLAC, Quality.K320, Quality.K128)
    return order.firstOrNull { it in this } ?: Quality.K320
}

private fun UserApiLoadResult.toLoadedMessage(): String {
    return "已加载 ${script.name}；能力=${capabilities.joinToString { capability ->
        capability.source.value + ':' + capability.qualities.joinToString { quality -> quality.lxName }
    }}"
}

private fun Throwable.readableMessage(): String {
    return message?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        ?: this::class.simpleName
        ?: "未知错误"
}

private fun MusicItem.toLyricLookupMusic(): MusicItem {
    val originalSource = sourceExtra["downloadSource"]?.takeIf { it.isNotBlank() }
        ?: return this
    val originalId = sourceExtra["downloadMusicId"]?.takeIf { it.isNotBlank() }
        ?: sourceExtra["songmid"]?.takeIf { it.isNotBlank() }
        ?: sourceExtra["hash"]?.takeIf { it.isNotBlank() }
        ?: sourceExtra["songId"]?.takeIf { it.isNotBlank() }
        ?: id.takeIf { it.isNotBlank() }
        ?: return this
    return copy(
        id = originalId,
        source = SourceId(originalSource),
        sourceExtra = sourceExtra - setOf(
            "uri",
            "downloadPath",
            "downloadQuality",
            "downloadByteSize",
            "downloadMimeType",
            "sourceUrl",
            "autoCache",
        ),
    )
}

internal fun SearchOutcome.toUserVisibleMessage(): String {
    val failureText = failureLabel
        .takeIf { it.isNotBlank() }
        ?.removePrefix("; failed: ")
        ?.let { "；失败：$it" }
        .orEmpty()
    val loadMoreText = if (page < allPage.coerceAtLeast(1)) "，上拉继续加载" else "，已加载全部"
    return "找到 ${results.size} / $total 首歌曲，来源 ${sourceLabel.toSourceDisplayLabel()}$loadMoreText$failureText"
}

internal fun LeaderboardListOutcome.toUserVisibleMessage(): String {
    return if (lists.isEmpty()) {
        "${selectedSource.toSourceDisplayLabel()} 暂无排行榜"
    } else {
        "已加载 ${lists.size} 个排行榜，来源 ${selectedSource.toSourceDisplayLabel()}；默认选中 ${lists.first().title}"
    }
}

internal fun LeaderboardMusicOutcome.toUserVisibleMessage(): String {
    return "已从 ${result.info.title} 加载 ${result.list.size} / ${result.total} 首歌曲${result.continuousLoadSuffix()}"
}

internal fun SongListListOutcome.toUserVisibleMessage(): String {
    return if (lists.isEmpty()) {
        "${selectedSource.toSourceDisplayLabel()} 暂无歌单"
    } else {
        "已加载 ${lists.size} 个歌单，来源 ${selectedSource.toSourceDisplayLabel()}；默认选中 ${lists.first().title}"
    }
}

internal fun SongListMusicOutcome.toUserVisibleMessage(): String {
    return "已从 ${result.info.title} 加载 ${result.list.size} / ${result.total} 首歌曲${result.continuousLoadSuffix()}"
}

internal fun PublicPlaylistImportOutcome.toUserVisibleMessage(): String {
    return "已从 ${reference.source.value.uppercase()} 导入 ${saveOutcome.savedCount} 首歌：${saveOutcome.playlistName}"
}

private fun String.toSourceDisplayLabel(): String {
    return split("/")
        .joinToString("/") { source ->
            when (source.lowercase()) {
                "all" -> "全部来源"
                else -> source.uppercase()
            }
        }
}

private fun OnlineMusicListResult.continuousLoadSuffix(): String {
    return if (page < allPage.coerceAtLeast(1)) "，上拉继续加载" else "，已加载全部"
}

private fun Long.toHumanBytes(): String {
    val units = listOf("B", "KB", "MB", "GB")
    var value = this.toDouble().coerceAtLeast(0.0)
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    return if (unitIndex == 0) {
        "${value.toLong()} ${units[unitIndex]}"
    } else {
        "%.1f %s".format(value, units[unitIndex])
    }
}
