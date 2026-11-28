package com.lonnnnnng.musicplayer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.persistence.PlaylistSummary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddTrackToPlaylistDialog(
    music: MusicItem,
    playlists: List<PlaylistSummary>,
    onDismiss: () -> Unit,
    onSave: suspend (String?, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun save(id: String?, title: String) {
        if (saving) return
        saving = true
        error = null
        scope.launch {
            try { onSave(id, title) }
            catch (exception: kotlinx.coroutines.CancellationException) { throw exception }
            catch (exception: Exception) { error = exception.message ?: "保存失败，请重试" }
            finally { saving = false }
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !saving })
    ModalBottomSheet(onDismissRequest = { if (!saving) onDismiss() }, sheetState = sheet,
        containerColor = MusicAppColors.Surface) {
        // long: 键盘与大字体会缩短可用高度，整张表单可滚动才能保证提交和错误提示始终可达。
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("加入歌单", style = MaterialTheme.typography.titleLarge, color = MusicAppColors.Ink)
            Text(music.name, style = MaterialTheme.typography.bodyMedium, color = MusicAppColors.InkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                playlists.forEach { playlist ->
                    TextButton(onClick = { save(playlist.id, playlist.name) }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.LibraryMusic, null, Modifier.size(20.dp))
                        Text(playlist.name, Modifier.weight(1f).padding(start = 12.dp), maxLines = 2, color = MusicAppColors.Ink)
                    }
                }
            }
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("新建歌单名称") },
                singleLine = true, enabled = !saving, modifier = Modifier.fillMaxWidth(), shape = MusicAppShapes.CompactCard)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = { save(null, name) }, enabled = name.isNotBlank() && !saving,
                modifier = Modifier.fillMaxWidth(), shape = MusicAppShapes.Pill) {
                Text(if (saving) "正在保存" else "新建并加入")
            }
            TextButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text("取消") }
        }
    }
}
