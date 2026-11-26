package com.lonnnnnng.musicplayer.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lonnnnnng.musicplayer.update.*
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppUpdateSection(state: AppUpdateState, manager: AppUpdateManager) {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Surface(color = MusicAppColors.Surface, shape = MusicAppShapes.Card) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Filled.SystemUpdate, null, Modifier.size(32.dp), tint = MusicAppColors.Primary)
                    Column(Modifier.weight(1f)) {
                        Text("音流", style = MaterialTheme.typography.titleLarge, color = MusicAppColors.Ink)
                        Text("当前版本 ${manager.currentVersion}", style = MaterialTheme.typography.bodyMedium, color = MusicAppColors.InkMuted)
                    }
                }
                Text(updateStatus(state), color = if (state.phase == UpdatePhase.ERROR) MaterialTheme.colorScheme.error else MusicAppColors.InkMuted,
                    style = MaterialTheme.typography.bodyMedium)
                if (state.phase == UpdatePhase.DOWNLOADING || state.phase == UpdatePhase.VERIFYING) UpdateProgress(state)
                Button(onClick = { if (state.release != null) manager.showDialog() else manager.check() },
                    enabled = state.phase != UpdatePhase.CHECKING,
                    modifier = Modifier.fillMaxWidth(), shape = MusicAppShapes.Pill) {
                    Text(when {
                        state.phase == UpdatePhase.CHECKING -> "正在检查…"
                        state.phase == UpdatePhase.READY -> "安装更新"
                        state.phase == UpdatePhase.DOWNLOADING || state.phase == UpdatePhase.VERIFYING -> "查看更新进度"
                        state.release != null -> "查看新版本 ${state.release.version}"
                        else -> "检查更新"
                    })
                }
                if (state.release != null && !state.busy && state.phase != UpdatePhase.READY) {
                    TextButton(onClick = { manager.check() }) { Text("重新检查") }
                }
                if (state.checkedAt > 0) Text("上次检查 ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(state.checkedAt))}",
                    style = MaterialTheme.typography.bodySmall, color = MusicAppColors.InkMuted)
            }
        }
        Surface(color = MusicAppColors.Surface, shape = MusicAppShapes.Card) {
            Row(Modifier.fillMaxWidth().toggleable(state.autoCheck, role = Role.Switch, onValueChange = manager::setAutoCheck).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("自动检查更新", style = MaterialTheme.typography.titleSmall, color = MusicAppColors.Ink)
                    Text("打开应用时检查，每 6 小时最多一次", style = MaterialTheme.typography.bodySmall, color = MusicAppColors.InkMuted)
                }
                Switch(checked = state.autoCheck, onCheckedChange = null)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("下载线路", style = MaterialTheme.typography.titleMedium, color = MusicAppColors.Ink)
            Text("连接不畅时可切换加速线路", style = MaterialTheme.typography.bodySmall, color = MusicAppColors.InkMuted)
            Surface(color = MusicAppColors.Surface, shape = MusicAppShapes.Card) {
                Column {
                    UpdateRoute.entries.forEach { route ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).toggleable(state.route == route, enabled = !state.busy, role = Role.RadioButton,
                            onValueChange = { manager.setRoute(route) }).padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(route.label, Modifier.weight(1f), color = MusicAppColors.Ink, style = MaterialTheme.typography.bodyMedium)
                            RadioButton(selected = state.route == route, onClick = null, enabled = !state.busy)
                        }
                    }
                }
            }
        }
        ReleasePageButton("查看发行记录", UpdateRepository + "/releases")
    }
}

@Composable
fun AppUpdateDialog(state: AppUpdateState, manager: AppUpdateManager) {
    val release = state.release ?: return
    AlertDialog(
        onDismissRequest = manager::dismissDialog,
        icon = { Icon(Icons.Filled.SystemUpdate, null, tint = MusicAppColors.Primary) },
        title = { Text("音流 ${release.version}") },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("${manager.currentVersion} → ${release.version}", style = MaterialTheme.typography.labelLarge, color = MusicAppColors.Primary)
                Text(updateStatus(state), color = if (state.phase == UpdatePhase.ERROR) MaterialTheme.colorScheme.error else MusicAppColors.InkMuted)
                if (state.phase == UpdatePhase.DOWNLOADING || state.phase == UpdatePhase.VERIFYING) UpdateProgress(state)
                if (state.phase != UpdatePhase.DOWNLOADING && state.phase != UpdatePhase.VERIFYING) {
                    Text("更新内容", style = MaterialTheme.typography.titleSmall)
                    Text(release.notes.ifBlank { "本次更新包含体验优化。" }.replace(Regex("(?m)^#{1,6}\\s*"), "").replace("**", ""),
                        style = MaterialTheme.typography.bodyMedium)
                }
                if (release.apkUrl == null) Text("该版本暂未提供可在线安装的安装包，请查看发行页面。")
                ReleasePageButton("发行页面", release.pageUrl)
            }
        },
        confirmButton = {
            when (state.phase) {
                UpdatePhase.DOWNLOADING -> TextButton(onClick = manager::cancelDownload) { Text("取消下载") }
                UpdatePhase.VERIFYING -> TextButton(onClick = {}, enabled = false) { Text("正在校验…") }
                UpdatePhase.READY -> TextButton(onClick = manager::install) { Text("立即安装") }
                else -> if (release.apkUrl != null) TextButton(onClick = manager::download) { Text(if (state.phase == UpdatePhase.ERROR) "重新下载" else "下载更新") }
            }
        },
        dismissButton = { TextButton(onClick = manager::dismissDialog) { Text(if (state.phase == UpdatePhase.DOWNLOADING) "后台下载" else "稍后再说") } },
    )
}

@Composable
private fun UpdateProgress(state: AppUpdateState) {
    if (state.phase == UpdatePhase.DOWNLOADING && state.total > 0) {
        LinearProgressIndicator(progress = { (state.downloaded.toFloat() / state.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        Text("${String.format(Locale.ROOT, "%.1f", state.downloaded / 1048576.0)} / ${String.format(Locale.ROOT, "%.1f", state.total / 1048576.0)} MB",
            style = MaterialTheme.typography.bodySmall, color = MusicAppColors.InkMuted)
    } else LinearProgressIndicator(Modifier.fillMaxWidth())
}

private fun updateStatus(state: AppUpdateState): String = state.message ?: when (state.phase) {
    UpdatePhase.IDLE -> "让音流保持最新体验"
    UpdatePhase.CHECKING -> "正在获取最新版本…"
    UpdatePhase.CURRENT -> "已是最新版本"
    UpdatePhase.AVAILABLE -> "发现新版本，可以下载更新"
    UpdatePhase.DOWNLOADING -> "正在下载安装包，离开此页可继续下载"
    UpdatePhase.VERIFYING -> "正在校验安装包…"
    UpdatePhase.READY -> "安装包已就绪"
    UpdatePhase.ERROR -> "更新失败，请稍后重试"
}

@Composable
private fun ReleasePageButton(label: String, url: String) {
    val context = LocalContext.current
    TextButton(onClick = {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { android.widget.Toast.makeText(context, "无法打开浏览器", android.widget.Toast.LENGTH_SHORT).show() }
    }) { Text(label) }
}
