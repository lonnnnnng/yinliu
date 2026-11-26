package com.lonnnnnng.musicplayer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lonnnnnng.musicplayer.model.AppThemeMode
import com.lonnnnnng.musicplayer.playback.PlaybackSettings

enum class SettingsRoute(val title: String) {
    MENU("设置"), CONTENT_SOURCE("内容来源"), SOURCE("播放解析源"), PLAYBACK("播放设置"), NOTIFICATION("通知权限"), APP_UPDATE("应用更新"),
}

@Composable
fun SettingsMenuSection(
    currentSourceName: String?, savedSourceCount: Int, enabledSourceCount: Int, sourceLoaded: Boolean,
    contentSourceSummary: String, currentPlaybackSettings: PlaybackSettings, currentThemeMode: AppThemeMode,
    notificationPermissionGranted: Boolean, onThemeModeChange: (AppThemeMode) -> Unit,
    onOpenContentSource: () -> Unit, onOpenSource: () -> Unit, onOpenPlayback: () -> Unit,
    onOpenNotification: () -> Unit, onOpenAppUpdate: () -> Unit, appVersion: String, modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SettingsGroup("聆听体验") {
            SettingsMenuItem("播放设置", "音量、音效、播放模式与定时关闭", Icons.Filled.Tune, onOpenPlayback)
            HorizontalDivider(color = MusicAppColors.Line, modifier = Modifier.padding(start = 64.dp))
            SettingsMenuItem("通知与锁屏", if (notificationPermissionGranted) "已授权 · 在锁屏上控制音乐" else "开启通知，使用系统媒体控制", Icons.Filled.NotificationsNone, onOpenNotification)
        }
        SettingsGroup("音乐来源") {
            SettingsMenuItem("播放解析源", currentSourceName?.let { "$it · $enabledSourceCount 个已启用" } ?: "导入一个音源，开始在线聆听", Icons.Filled.GraphicEq, onOpenSource)
            HorizontalDivider(color = MusicAppColors.Line, modifier = Modifier.padding(start = 64.dp))
            SettingsMenuItem("内容来源", contentSourceSummary.ifBlank { "管理搜索、榜单和歌单的平台" }, Icons.Filled.Public, onOpenContentSource)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("外观", color = MusicAppColors.Ink, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    val selected = currentThemeMode == mode
                    Surface(onClick = { onThemeModeChange(mode) }, modifier = Modifier.weight(1f),
                        shape = MusicAppShapes.Card, color = if (selected) MusicAppColors.PrimarySoft else MusicAppColors.SurfaceSoft) {
                        Column(Modifier.padding(vertical = 20.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(when (mode) {
                                AppThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                                AppThemeMode.LIGHT -> Icons.Filled.LightMode
                                AppThemeMode.DARK -> Icons.Filled.DarkMode
                            }, null, Modifier.size(25.dp), tint = if (selected) MusicAppColors.Primary else MusicAppColors.InkMuted)
                            Text(mode.label, style = MaterialTheme.typography.labelMedium, color = if (selected) MusicAppColors.Primary else MusicAppColors.Ink)
                        }
                    }
                }
            }
        }
        SettingsGroup("关于音流") {
            SettingsMenuItem("应用更新", "当前版本 $appVersion", Icons.Filled.SystemUpdate, onOpenAppUpdate)
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MusicAppColors.Ink)
        Surface(color = MusicAppColors.Surface, shape = MusicAppShapes.Card) { Column(content = content) }
    }
}

@Composable
private fun SettingsMenuItem(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(24.dp), tint = MusicAppColors.Primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MusicAppColors.Ink)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MusicAppColors.InkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = MusicAppColors.InkMuted)
        }
    }
}
