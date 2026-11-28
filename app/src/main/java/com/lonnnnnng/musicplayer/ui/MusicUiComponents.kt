package com.lonnnnnng.musicplayer.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lonnnnnng.musicplayer.model.MusicItem

internal fun musicSourceLabel(source: String): String = when (source.lowercase()) {
    "kw" -> "酷我"
    "tx" -> "QQ 音乐"
    "wy" -> "网易云"
    "kg" -> "酷狗"
    "mg" -> "咪咕"
    "local" -> "本地"
    else -> source.uppercase()
}

@Composable
internal fun MusicSearchField(value: String, onChange: (String) -> Unit, onSearch: () -> Unit, busy: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
        shape = MusicAppShapes.Pill,
        placeholder = { Text("搜索歌曲、歌手、专辑", style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = {
            IconButton(onClick = onSearch, enabled = value.isNotBlank() && !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Filled.ArrowForward, "搜索")
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { if (value.isNotBlank() && !busy) onSearch() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MusicAppColors.Surface, unfocusedContainerColor = MusicAppColors.Surface,
            focusedBorderColor = MusicAppColors.Primary, unfocusedBorderColor = Color.Transparent,
            unfocusedPlaceholderColor = MusicAppColors.InkMuted,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicTrackRow(
    music: MusicItem,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
    canPlay: Boolean,
    favorite: Boolean,
    playing: Boolean,
    downloadState: TrackDownloadState,
    onAddToPlaylist: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(color = if (playing) MusicAppColors.PrimarySoft else Color.Transparent, shape = MusicAppShapes.CompactCard) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box {
                AlbumArtworkImage("", music.artworkUrl.orEmpty(), music.name, Modifier.size(48.dp))
                if (playing) Surface(color = MusicAppColors.Primary, shape = CircleShape, modifier = Modifier.align(Alignment.BottomEnd).size(20.dp)) {
                    Icon(Icons.Filled.GraphicEq, "当前歌曲", Modifier.padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(music.name, color = if (playing) MusicAppColors.Primary else MusicAppColors.Ink,
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(music.singers.joinToString(" / ").ifBlank { "未知歌手" }, musicSourceLabel(music.source.value)).joinToString(" · "),
                    color = MusicAppColors.InkMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onFavorite) {
                Icon(if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    if (favorite) "取消收藏" else "收藏", Modifier.size(22.dp), tint = if (favorite) MusicAppColors.Primary else MusicAppColors.InkMuted)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "歌曲操作", tint = MusicAppColors.InkMuted) }

            }
        }
    }
    if (menu) {
        ModalBottomSheet(onDismissRequest = { menu = false }, containerColor = MusicAppColors.Surface) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AlbumArtworkImage("", music.artworkUrl.orEmpty(), music.name, Modifier.size(56.dp))
                    Column(Modifier.weight(1f)) {
                        Text(music.name, color = MusicAppColors.Ink, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        Text(music.singers.joinToString(" / "), color = MusicAppColors.InkMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MusicAppColors.Line)
                DropdownMenuItem(text = { Text("加入歌单") }, leadingIcon = { Icon(Icons.Filled.LibraryMusic, null) },
                    onClick = { menu = false; onAddToPlaylist() })
                DropdownMenuItem(text = { Text("立即播放") }, enabled = canPlay, leadingIcon = { Icon(Icons.Filled.PlayArrow, null) },
                    onClick = { menu = false; onPlay() })
                DropdownMenuItem(text = { Text(if (favorite) "取消收藏" else "收藏歌曲") },
                    leadingIcon = { Icon(if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null) },
                    onClick = { menu = false; onFavorite() })
                DropdownMenuItem(text = { Text(when (downloadState) {
                    TrackDownloadState.NONE -> "下载歌曲"
                    TrackDownloadState.QUEUED -> "已加入下载队列"
                    TrackDownloadState.DOWNLOADING -> "正在下载"
                    TrackDownloadState.DOWNLOADED -> "已下载"
                }) }, enabled = canPlay && downloadState == TrackDownloadState.NONE,
                    leadingIcon = { Icon(Icons.Filled.FileDownload, null) }, onClick = { menu = false; onDownload() })
            }
        }
    }
}
