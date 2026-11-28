package com.lonnnnnng.musicplayer.ui

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lonnnnnng.musicplayer.lyric.LrcParser
import com.lonnnnnng.musicplayer.model.playbackIdentityKey
import com.lonnnnnng.musicplayer.playback.PlayMode
import com.lonnnnnng.musicplayer.playback.PlaybackUiState
import com.lonnnnnng.musicplayer.playback.isPlaybackLoading
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val playerInk = Color(0xFFF7F7FA)
private val playerMuted = Color(0xFFCED0D9)

@Composable
fun PlaybackDetailPage(state: PlaybackDetailPageState, onPlayPause: () -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit, onSeekToPosition: (Long) -> Unit,
    onToggleFavorite: () -> Unit, onCyclePlayMode: () -> Unit, onOpenQueue: () -> Unit,
    onDownloadCurrent: () -> Unit, onToggleSleepTimer: () -> Unit, modifier: Modifier = Modifier) {
    val pager = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val tint = rememberPlayerTint(state.displayArtworkPath, state.displayArtworkUrl)
    val resolving = state.playbackUiState is PlaybackUiState.ResolvingUrl
    val busy = resolving || state.playerState.isPlaybackLoading
    val error = (state.playbackUiState as? PlaybackUiState.Error)?.message ?: state.playerState.playbackErrorMessage
    BoxWithConstraints(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint, Color(0xFF0C0D14))))) {
        val compact = maxHeight < 560.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.Center) {
                listOf("封面", "歌词").forEachIndexed { index, label ->
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        modifier = Modifier.semantics { role = Role.Tab; selected = pager.currentPage == index }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, color = if (pager.currentPage == index) playerInk else playerMuted.copy(alpha = 0.65f),
                                style = MaterialTheme.typography.labelLarge)
                            Box(Modifier.padding(top = 5.dp).size(16.dp, 2.dp).background(
                                if (pager.currentPage == index) playerInk else Color.Transparent, CircleShape))
                        }
                    }
                }
            }
            HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f)) { page ->
                if (page == 0) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val disc = minOf(maxWidth - 72.dp, if (compact) 210.dp else 350.dp, (maxHeight * 0.72f).coerceAtLeast(160.dp))
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                            .padding(horizontal = 28.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                            VinylArtwork(state, Modifier.size(disc).clickable { scope.launch { pager.animateScrollToPage(1) } })
                            if (!compact) Text(state.lyricPreview.takeIf { it.isNotBlank() } ?: "轻点唱片，查看歌词",
                                color = playerMuted, style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 20.dp).clickable { scope.launch { pager.animateScrollToPage(1) } })
                        }
                    }
                } else SyncedLyrics(state, onSeekToPosition, Modifier.fillMaxSize())
            }
            // long: 歌曲信息与操作分组紧邻，短屏允许信息滚动；底部三项主控始终可达。
            Column(Modifier.fillMaxWidth().heightIn(max = if (compact) 104.dp else 168.dp)
                .verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(state.currentMusic?.name ?: "选择一首歌，开始聆听", color = playerInk,
                            style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(state.currentMusic?.singers?.joinToString(" / ")?.ifBlank { "未知歌手" } ?: "音流",
                            color = playerMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                    }
                    IconButton(onClick = onToggleFavorite, enabled = state.currentMusic != null) {
                        Icon(if (state.isCurrentFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            if (state.isCurrentFavorite) "取消收藏" else "收藏当前歌曲",
                            tint = if (state.isCurrentFavorite) MusicAppColors.Primary else playerInk)
                    }
                }
                val status = when {
                    !error.isNullOrBlank() -> "播放失败：$error"
                    resolving -> "正在尝试播放音源…"
                    busy -> "正在缓冲…"
                    else -> state.playbackResolveInfo.orEmpty()
                }
                if (status.isNotBlank()) Text(status, color = if (error != null) Color(0xFFFFB4AB) else playerMuted,
                    style = MaterialTheme.typography.labelSmall)
            }
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = if (compact) 4.dp else 24.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CloudUtility(when (state.queueState.playMode) {
                        PlayMode.SHUFFLE -> Icons.Filled.Shuffle
                        PlayMode.REPEAT_ONE -> Icons.Filled.RepeatOne
                        else -> Icons.Filled.Repeat
                    }, "切换播放模式：${state.queueState.playMode.label}", onCyclePlayMode)
                    val downloadLabel = when (state.currentDownloadState) {
                        TrackDownloadState.NONE -> "下载当前歌曲"
                        TrackDownloadState.QUEUED -> "当前歌曲已加入下载队列"
                        TrackDownloadState.DOWNLOADING -> "当前歌曲正在下载"
                        TrackDownloadState.DOWNLOADED -> "当前歌曲已下载"
                    }
                    CloudUtility(if (state.currentDownloadState == TrackDownloadState.DOWNLOADED) Icons.Filled.CheckCircle else Icons.Filled.FileDownload,
                        downloadLabel, onDownloadCurrent, enabled = state.currentMusic != null && state.currentDownloadState == TrackDownloadState.NONE,
                        active = state.currentDownloadState != TrackDownloadState.NONE)
                    CloudUtility(Icons.Filled.Schedule, "定时关闭：${state.sleepTimerText}", onToggleSleepTimer, active = state.isSleepTimerActive)
                    CloudUtility(Icons.AutoMirrored.Filled.QueueMusic, "播放队列", onOpenQueue)
                }
                CloudSeekBar(state, onSeekToPosition)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically) {
                    CloudTransport(Icons.Filled.SkipPrevious, "上一曲", onPrevious, state.queueState.hasPrevious)
                    Surface(onClick = onPlayPause, color = Color.Transparent, border = androidx.compose.foundation.BorderStroke(1.5.dp, playerInk),
                        shape = CircleShape, modifier = Modifier.size(if (compact) 66.dp else 76.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            if (busy) CircularProgressIndicator(Modifier.size(28.dp).semantics { contentDescription = "暂停" },
                                color = playerInk, strokeWidth = 2.dp)
                            else Icon(if (state.playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (state.playerState.isPlaying) "暂停" else "播放", Modifier.size(36.dp), tint = playerInk)
                        }
                    }
                    CloudTransport(Icons.Filled.SkipNext, "下一曲", onNext, state.queueState.hasNext)
                }
            }
        }
    }
}

@Composable
private fun CloudUtility(icon: ImageVector, label: String, action: () -> Unit, enabled: Boolean = true, active: Boolean = false) {
    IconButton(onClick = action, enabled = enabled) {
        Icon(icon, label, Modifier.size(23.dp), tint = if (active) MusicAppColors.Primary else if (enabled) playerMuted else playerMuted.copy(alpha = 0.4f))
    }
}

@Composable
private fun CloudTransport(icon: ImageVector, label: String, action: () -> Unit, enabled: Boolean) {
    IconButton(onClick = action, enabled = enabled, modifier = Modifier.size(60.dp)) {
        Icon(icon, label, Modifier.size(36.dp), tint = if (enabled) playerInk else playerMuted.copy(alpha = 0.4f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CloudSeekBar(state: PlaybackDetailPageState, onSeek: (Long) -> Unit) {
    val resolving = state.playbackUiState is PlaybackUiState.ResolvingUrl
    val duration = if (resolving) 0L else state.playerState.durationMs?.coerceAtLeast(0) ?: 0L
    var drag by remember(state.currentMusic?.playbackIdentityKey()) { mutableStateOf<Float?>(null) }
    val progress = drag ?: if (duration > 0) state.playerState.currentPositionMs.toFloat() / duration else 0f
    Slider(progress.coerceIn(0f, 1f), { drag = it }, enabled = duration > 0,
        onValueChangeFinished = { drag?.let { onSeek((duration * it).toLong()) }; drag = null },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "播放进度" },
        thumb = { Box(Modifier.size(10.dp).background(playerInk, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(3.dp).background(playerInk.copy(alpha = 0.2f), CircleShape)) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(playerInk, CircleShape))
            }
        })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text((if (drag != null) (duration * progress).toLong() else if (resolving) 0 else state.playerState.currentPositionMs).clockLabel(),
            color = playerMuted, style = MaterialTheme.typography.labelSmall)
        Text(if (duration > 0) duration.clockLabel() else "--:--", color = playerMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun VinylArtwork(state: PlaybackDetailPageState, modifier: Modifier) {
    var angle by rememberSaveable { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // long: 装饰旋转仅在播放器可见且实际播放时运行；生命周期停止和系统减少动画时停止，暂停保留角度。
    LaunchedEffect(state.playerState.isPlaying, lifecycle) {
        if (!state.playerState.isPlaying) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous = 0L
            while (isActive && ValueAnimator.areAnimatorsEnabled()) {
                withFrameNanos { frame ->
                    if (previous != 0L) angle = (angle + (frame - previous) / 1_000_000_000f * 9f) % 360f
                    previous = frame
                }
            }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize(0.9f).graphicsLayer { rotationZ = angle }.clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF36383E), Color(0xFF0A0B0D))))) {
            Canvas(Modifier.fillMaxSize()) {
                for (i in 0..12) drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.08f else 0.035f),
                    size.minDimension * (0.31f + i * 0.014f), style = Stroke(1.dp.toPx()))
                drawArc(Color.White.copy(alpha = 0.08f), 215f, 45f, false, style = Stroke(size.minDimension * 0.15f))
                drawArc(Color.White.copy(alpha = 0.06f), 35f, 45f, false, style = Stroke(size.minDimension * 0.15f))
            }
            AlbumArtworkImage(state.displayArtworkPath, state.displayArtworkUrl, state.currentMusic?.name ?: "音流",
                Modifier.fillMaxSize(0.66f).align(Alignment.Center).clip(CircleShape))
        }
        Canvas(Modifier.fillMaxSize()) {
            val top = Offset(size.width * 0.54f, size.height * 0.005f)
            val elbow = Offset(size.width * 0.66f, size.height * 0.18f)
            val end = Offset(size.width * 0.82f, size.height * 0.26f)
            drawCircle(Color(0xFF42444D), size.width * 0.042f, top)
            drawCircle(playerInk, size.width * 0.022f, top)
            drawLine(playerInk, top, elbow, size.width * 0.017f, StrokeCap.Round)
            drawLine(playerInk, elbow, end, size.width * 0.017f, StrokeCap.Round)
            drawLine(Color(0xFFA5A7B0), end, Offset(size.width * 0.85f, size.height * 0.29f), size.width * 0.04f, StrokeCap.Round)
        }
    }
}

@Composable
private fun SyncedLyrics(state: PlaybackDetailPageState, onSeek: (Long) -> Unit, modifier: Modifier) {
    val lines = remember(state.lyricText) { LrcParser.parse(state.lyricText).lines }
    val active = lines.indexOfLast { it.timeMs <= state.playerState.currentPositionMs }.coerceAtLeast(0)
    val list = rememberLazyListState()
    LaunchedEffect(active, state.lyricText) {
        // long: 按实际视口定位当前句，不能假设前两句一定只占两行；大字体和长歌词也要露出正在唱的内容。
        if (lines.isNotEmpty() && !list.isScrollInProgress) {
            list.animateScrollToItem(active, -(list.layoutInfo.viewportSize.height / 3))
        }
    }
    if (lines.isEmpty()) Box(modifier, contentAlignment = Alignment.Center) {
        Text("暂无歌词\n向右滑动，返回唱片", color = playerMuted, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge)
    } else LazyColumn(modifier, state = list, contentPadding = PaddingValues(horizontal = 32.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(lines) { index, line ->
            Text(line.text, Modifier.fillMaxWidth().clickable { onSeek(line.timeMs) }.padding(vertical = 8.dp),
                color = if (index == active) playerInk else playerMuted.copy(alpha = 0.65f),
                style = if (index == active) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center)
        }
    }
}

private fun Long.clockLabel(): String = "${coerceAtLeast(0) / 60_000}:${(coerceAtLeast(0) / 1000 % 60).toString().padStart(2, '0')}"
