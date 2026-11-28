package com.lonnnnnng.musicplayer.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
    val playerTint = rememberPlayerTint(artworkPath, artworkUrl)
    SideEffect {
        view.context.findActivity()?.window?.let { window ->
            @Suppress("DEPRECATION")
            run {
                window.statusBarColor = (if (playbackDetailVisible) playerTint else palette.background).toArgb()
                window.navigationBarColor = (if (playbackDetailVisible) Color(0xFF0C0D14) else palette.background).toArgb()
            }
            if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !playbackDetailVisible && !palette.dark
                isAppearanceLightNavigationBars = !playbackDetailVisible && !palette.dark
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
        modifier = modifier.fillMaxSize().background(if (playbackDetailVisible) playerTint else palette.background).statusBarsPadding().imePadding(),
    ) {
        val physicalWidth = with(LocalMusicPhysicalDensity.current) { constraints.maxWidth.toDp() }
        val expanded = physicalWidth >= 600.dp
        // long: 播放页从底部进入并沿原路收起；状态保存器在转场外，快速往返也保留浏览锚点。
        AnimatedContent(targetState = playbackDetailVisible, label = "播放器展开", transitionSpec = {
            if (targetState) (slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180))) togetherWith fadeOut(tween(120))
            else fadeIn(tween(160)) togetherWith slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it }
        }) { showingPlayer ->
        if (showingPlayer) {
            Column(Modifier.fillMaxSize().background(playerTint).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClosePlaybackDetail) {
                        Icon(Icons.Filled.KeyboardArrowDown, "收起播放器", tint = Color(0xFFF7F7FA))
                    }
                    Text("歌曲", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = Color(0xFFCED0D9))
                    Spacer(Modifier.size(48.dp / MusicUiScale))
                }
                Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f)) {
                    // long: 收起后再展开仍停在原来的歌词或封面页，装饰唱片也沿用暂停位置。
                    pageStates.SaveableStateProvider("full-player") { playbackDetail() }
                }
            }
        } else {
            Row(Modifier.fillMaxSize().background(palette.background)) {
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
                                Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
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
                                            indicatorColor = Color.Transparent,
                                            unselectedIconColor = palette.inkMuted, unselectedTextColor = palette.inkMuted))
                                }
                            }
                        } else Spacer(Modifier.navigationBarsPadding())
                    }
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
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 0.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(when (section) {
                AppSection.RANKINGS -> "音流"
                AppSection.SONG_LISTS -> "发现歌单"
                AppSection.PLAYLISTS -> "我的音乐"
                else -> "设置"
            }, Modifier.weight(1f), color = MusicAppColors.Ink, style = MaterialTheme.typography.headlineMedium)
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
        color = MusicAppColors.SurfaceElevated, shape = MusicAppShapes.Pill, shadowElevation = 3.dp,
    ) {
        Box {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = onOpen, color = Color.Transparent, modifier = Modifier.weight(1f)) {
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AlbumArtworkImage(artworkPath, artworkUrl, music.name, Modifier.size(44.dp).clip(CircleShape))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(music.name, color = MusicAppColors.Ink, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(music.singers.joinToString(" / ").ifBlank { "未知歌手" }, color = MusicAppColors.InkMuted,
                                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Box(contentAlignment = Alignment.Center) {
                val progress = state.durationMs?.takeIf { it > 0 }?.let { state.currentPositionMs.toFloat() / it } ?: 0f
                CircularProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.size(34.dp),
                    color = MusicAppColors.Ink, trackColor = MusicAppColors.LineStrong, strokeWidth = 1.5.dp)
                IconButton(onClick = onPlayPause) {
                    if (state.isPlaybackLoading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    else Icon(if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (state.isPlaying) "暂停" else "播放", Modifier.size(30.dp), tint = MusicAppColors.Ink)
                }
                }
                IconButton(onClick = onQueue) { Icon(Icons.AutoMirrored.Filled.QueueMusic, "播放队列", tint = MusicAppColors.Ink) }
            }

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
