package com.lonnnnnng.musicplayer.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.playback.PlayerState
import com.lonnnnnng.musicplayer.playback.isPlaybackLoading

@Composable
fun PlayerHomeShell(
    selectedSection: AppSection,
    onSectionSelected: (AppSection) -> Unit,
    playbackDetailVisible: Boolean,
    showTopHeader: Boolean,
    showTopLevelNavigation: Boolean,
    scrollContentKey: String,
    scrollResetKey: String = "",
    onOpenPlaybackDetail: () -> Unit,
    onClosePlaybackDetail: () -> Unit,
    onPlayPause: () -> Unit,
    onPlayPrevious: () -> Unit,
    onPlayNext: () -> Unit,
    onOpenPlaybackQueue: () -> Unit,
    currentMusic: MusicItem?,
    playerState: PlayerState,
    lyricPreview: String,
    feedbackMessage: String?,
    feedbackNonce: Int,
    modifier: Modifier = Modifier,
    artworkUrl: String = currentMusic?.artworkUrl.orEmpty(),
    artworkPath: String = "",
    subpageHeader: (@Composable () -> Unit)? = null,
    content: @Composable (isContentNearBottom: Boolean) -> Unit,
    playbackDetail: @Composable () -> Unit,
) {
    val focus = LocalFocusManager.current
    val snackbar = remember { SnackbarHostState() }
    // long: 保存器必须在播放器分支之外存活，否则收起播放器时整页锚点仍会丢失；固定路由槽避免每次搜索无限积累状态。
    val pageStates = rememberSaveableStateHolder()
    var lastFeedback by remember { mutableStateOf(feedbackNonce) }
    val view = LocalView.current
    val palette = MusicAppColors.current
    SideEffect {
        view.context.findActivity()?.window?.let { window ->
            @Suppress("DEPRECATION")
            run {
                window.statusBarColor = palette.background.toArgb()
                window.navigationBarColor = palette.background.toArgb()
            }
            if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !palette.dark
                isAppearanceLightNavigationBars = !palette.dark
            }
        }
    }
    LaunchedEffect(selectedSection, playbackDetailVisible) { focus.clearFocus() }
    LaunchedEffect(feedbackNonce) {
        if (feedbackNonce != lastFeedback) {
            lastFeedback = feedbackNonce
            feedbackMessage?.takeIf(String::isNotBlank)?.let { snackbar.showSnackbar(it) }
        }
    }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BoxWithConstraints(
        modifier = modifier.fillMaxSize().background(palette.background).statusBarsPadding().imePadding(),
    ) {
        val physicalWidth = with(LocalMusicPhysicalDensity.current) { constraints.maxWidth.toDp() }
        val expanded = physicalWidth >= 600.dp
        if (playbackDetailVisible) {
            Column(Modifier.fillMaxSize().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClosePlaybackDetail) {
                        Icon(Icons.Filled.KeyboardArrowDown, "收起播放器", tint = palette.ink)
                    }
                    Text("正在播放", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = palette.inkMuted)
                    Spacer(Modifier.size(48.dp / MusicUiScale))
                }
                Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f)) { playbackDetail() }
            }
        } else {
            Row(Modifier.fillMaxSize()) {
                if (expanded && showTopLevelNavigation) {
                    NavigationRail(containerColor = palette.background) {
                        Spacer(Modifier.height(24.dp))
                        AppSection.NavigationOrder.forEach { section ->
                            NavigationRailItem(selected = section == selectedSection,
                                onClick = { onSectionSelected(section) },
                                icon = { Icon(section.navigationIcon(), null) }, label = { Text(section.label) })
                        }
                    }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 840.dp).fillMaxWidth().weight(1f)) {
                        if (!showTopHeader) Box(Modifier.padding(horizontal = 16.dp)) { subpageHeader?.invoke() }
                        // long: 页面进入详情或播放页时内容组合会卸载，按路由身份保存自己的纵横向锚点。
                        pageStates.SaveableStateProvider(scrollContentKey) {
                            val scroll = rememberPageScrollState(scrollResetKey)
                            val nearBottom by remember(scroll) { derivedStateOf { scroll.maxValue > 0 && scroll.value >= scroll.maxValue - 420 } }
                            Column(
                                Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                if (showTopHeader) AppHeader(selectedSection)
                                content(nearBottom)
                                Spacer(Modifier.height(20.dp))
                            }
                        }
                    }
                    // long: 播放条与导航按真实高度排布，搜索和设置子页仍能暂停音乐，不再互相叠压。
                    if (!keyboardVisible) {
                        if (currentMusic != null) {
                            BottomPlaybackBar(currentMusic, playerState, artworkUrl, artworkPath,
                                onOpenPlaybackDetail, onPlayPause, onPlayPrevious, onPlayNext, onOpenPlaybackQueue,
                                Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                        if (showTopLevelNavigation && !expanded) {
                            NavigationBar(containerColor = palette.background, tonalElevation = 0.dp) {
                                AppSection.NavigationOrder.forEach { section ->
                                    NavigationBarItem(selected = section == selectedSection,
                                        onClick = { if (section != selectedSection) onSectionSelected(section) },
                                        icon = { Icon(section.navigationIcon(), null, Modifier.size(24.dp)) },
                                        label = { Text(section.label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = palette.primary, selectedTextColor = palette.primary,
                                            indicatorColor = palette.primarySoft,
                                            unselectedIconColor = palette.inkMuted, unselectedTextColor = palette.inkMuted))
                                }
                            }
                        } else Spacer(Modifier.navigationBarsPadding())
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }
}

@Composable
private fun rememberPageScrollState(contentIdentity: String): ScrollState {
    // long: 恢复时一并校验数据集身份；新搜索、切换歌单才归顶，分页、返回和播放进度更新不能重置位置。
    // long: inputs 不会校验卸载前保存的输入，因此把身份也写进 Saver，防止后台换数据后套用旧锚点。
    val saver = Saver<ScrollState, List<Any>>(
        save = { listOf(contentIdentity, it.value) },
        restore = { ScrollState(if (it[0] == contentIdentity) it[1] as Int else 0) },
    )
    return rememberSaveable(contentIdentity, saver = saver) { ScrollState(0) }
}

@Composable
fun AppBackToolbar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = MusicAppColors.Ink) }
        Text(title, Modifier.weight(1f).padding(start = 4.dp), color = MusicAppColors.Ink,
            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
private fun AppHeader(section: AppSection) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(when (section) {
                AppSection.RANKINGS -> "听点什么？"
                AppSection.SONG_LISTS -> "发现歌单"
                AppSection.PLAYLISTS -> "我的音乐"
                else -> "设置"
            }, Modifier.weight(1f), color = MusicAppColors.Ink, style = MaterialTheme.typography.headlineLarge)
            if (section == AppSection.RANKINGS) {
                Icon(Icons.Outlined.GraphicEq, null, Modifier.size(28.dp), tint = MusicAppColors.Primary)
            }
        }
    }
}

@Composable
private fun BottomPlaybackBar(
    music: MusicItem,
    state: PlayerState,
    artworkUrl: String,
    artworkPath: String,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.pointerInput(onPrevious, onNext) {
            var distance = 0f
            detectHorizontalDragGestures(onDragStart = { distance = 0f }, onHorizontalDrag = { change, amount ->
                distance += amount
                change.consume()
            }, onDragEnd = {
                if (distance > 72.dp.toPx()) onPrevious() else if (distance < -72.dp.toPx()) onNext()
            })
        },
        color = MusicAppColors.SurfaceElevated, shape = MusicAppShapes.Card, tonalElevation = 2.dp,
    ) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = onOpen, color = Color.Transparent, modifier = Modifier.weight(1f)) {
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AlbumArtworkImage(artworkPath, artworkUrl, music.name, Modifier.size(48.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(music.name, color = MusicAppColors.Ink, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(music.singers.joinToString(" / ").ifBlank { "未知歌手" }, color = MusicAppColors.InkMuted,
                                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                IconButton(onClick = onPlayPause) {
                    if (state.isPlaybackLoading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    else Icon(if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (state.isPlaying) "暂停" else "播放", Modifier.size(30.dp), tint = MusicAppColors.Ink)
                }
                IconButton(onClick = onQueue) { Icon(Icons.AutoMirrored.Filled.QueueMusic, "播放队列", tint = MusicAppColors.Ink) }
            }
            val progress = state.durationMs?.takeIf { it > 0 }?.let { state.currentPositionMs.toFloat() / it } ?: 0f
            LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(2.dp),
                color = MusicAppColors.Primary, trackColor = MusicAppColors.Line, drawStopIndicator = {})
        }
    }
}

private fun AppSection.navigationIcon(): ImageVector = when (this) {
    AppSection.RANKINGS -> Icons.Outlined.Search
    AppSection.SONG_LISTS -> Icons.Outlined.Explore
    AppSection.PLAYLISTS -> Icons.Outlined.LibraryMusic
    AppSection.SETTINGS -> Icons.Outlined.Settings
    else -> Icons.Outlined.LibraryMusic
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
