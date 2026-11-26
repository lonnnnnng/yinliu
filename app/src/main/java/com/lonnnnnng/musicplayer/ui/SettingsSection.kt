package com.lonnnnnng.musicplayer.ui

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lonnnnnng.musicplayer.playback.PlaybackSettings
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private val SettingsInk get() = MusicAppColors.Ink
private val SettingsMuted get() = MusicAppColors.InkMuted
private val SettingsLine get() = MusicAppColors.Line
private val SettingsPanel get() = MusicAppColors.Surface
private val SettingsAccent get() = MusicAppColors.Primary
private val SettingsAccentDark get() = MusicAppColors.PrimaryDark
private val SettingsShape = MusicAppShapes.CompactCard

@Composable
fun SettingsSection(
    volumeText: String,
    onVolumeTextChange: (String) -> Unit,
    playbackRateText: String,
    onPlaybackRateTextChange: (String) -> Unit,
    sleepTimerText: String,
    onSleepTimerTextChange: (String) -> Unit,
    currentPlaybackSettings: PlaybackSettings,
    currentMusicResolveSettings: MusicResolveSettings,
    onSavePlaybackSettings: (PlaybackSettings, String) -> Unit,
    onSaveMusicResolveSettings: (MusicResolveSettings, String) -> Unit,
    onCyclePlayMode: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val parsedVolume = volumeText.toFloatOrNull()
    val parsedPlaybackRate = playbackRateText.toFloatOrNull()
    val parsedSleepTimer = sleepTimerText.toIntOrNull()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        PlaybackControlsPanel(
            volumeText = volumeText,
            onVolumeTextChange = onVolumeTextChange,
            playbackRateText = playbackRateText,
            onPlaybackRateTextChange = onPlaybackRateTextChange,
            sleepTimerText = sleepTimerText,
            onSleepTimerTextChange = onSleepTimerTextChange,
            currentPlaybackSettings = currentPlaybackSettings,
            parsedVolume = parsedVolume,
            parsedPlaybackRate = parsedPlaybackRate,
            parsedSleepTimer = parsedSleepTimer,
            onSavePlaybackSettings = onSavePlaybackSettings,
        )
        MusicResolveSettingsPanel(
            currentSettings = currentMusicResolveSettings,
            onSaveSettings = onSaveMusicResolveSettings,
        )
        SystemPanel(
            currentPlaybackSettings = currentPlaybackSettings,
            onSavePlaybackSettings = onSavePlaybackSettings,
            onCyclePlayMode = onCyclePlayMode,
        )
        BackupPanel(
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
        )
    }
}

private data class ResolveNumberOption(
    val title: String,
    val hint: String,
    val range: IntRange,
    val unit: String,
    val group: String,
    val read: (MusicResolveSettings) -> Int,
    val update: (MusicResolveSettings, Int) -> MusicResolveSettings,
)

private val resolveNumberOptions = listOf(
    ResolveNumberOption("单曲总预算", "含所有源、同曲重试和播放启动", 10..300, "秒", "等待预算",
        { it.totalBudgetSeconds }, { settings, value -> settings.copy(totalBudgetSeconds = value) }),
    ResolveNumberOption("连续跳歌总预算", "含当前曲；达到上限就停止本轮", 10..1800, "秒", "等待预算",
        { it.autoSkipRoundBudgetSeconds }, { settings, value -> settings.copy(autoSkipRoundBudgetSeconds = value) }),
    ResolveNumberOption("每轮最多尝试歌曲", "包含当前曲，每首只进入一次", 1..100, "首", "等待预算",
        { it.maxAutoSkipTracks }, { settings, value -> settings.copy(maxAutoSkipTracks = value) }),
    ResolveNumberOption("每源请求次数", "每首原曲或候选曲，含首次 URL 请求", 1..5, "次", "源内请求",
        { it.requestsPerSource }, { settings, value -> settings.copy(requestsPerSource = value) }),
    ResolveNumberOption("单次 URL 请求超时", "脚本一次 musicUrl 请求的等待上限", 1..60, "秒", "源内请求",
        { it.requestTimeoutSeconds }, { settings, value -> settings.copy(requestTimeoutSeconds = value) }),
    ResolveNumberOption("单源尝试上限", "脚本加载、请求与重试间隔共用", 3..60, "秒", "源内请求",
        { it.sourceTimeoutSeconds }, { settings, value -> settings.copy(sourceTimeoutSeconds = value) }),
    ResolveNumberOption("同源重试间隔", "限流响应时等待两倍间隔", 0..5000, "毫秒", "源内请求",
        { it.retryDelayMilliseconds }, { settings, value -> settings.copy(retryDelayMilliseconds = value) }),
    ResolveNumberOption("同曲尝试次数", "含首次，多轮共用单曲总预算", 1..5, "次", "源内请求",
        { it.trackAttempts }, { settings, value -> settings.copy(trackAttempts = value) }),
    ResolveNumberOption("同曲重试间隔", "第二轮等 1 倍，此后等 3 倍间隔", 0..5000, "毫秒", "源内请求",
        { it.trackRetryDelayMilliseconds }, { settings, value -> settings.copy(trackRetryDelayMilliseconds = value) }),
    ResolveNumberOption("候选搜索超时", "各音乐平台并行搜索的等待上限", 1..30, "秒", "跨平台候选",
        { it.alternateSearchTimeoutSeconds }, { settings, value -> settings.copy(alternateSearchTimeoutSeconds = value) }),
    ResolveNumberOption("每平台搜索数量", "参与匹配的搜索结果数", 1..50, "首", "跨平台候选",
        { it.alternateSearchResultLimit }, { settings, value -> settings.copy(alternateSearchResultLimit = value) }),
    ResolveNumberOption("候选解析上限", "匹配后最多解析的候选歌曲数", 1..20, "首", "跨平台候选",
        { it.maxAlternateCandidates }, { settings, value -> settings.copy(maxAlternateCandidates = value) }),
    ResolveNumberOption("播放启动超时", "有地址但未真正开始播放时换源", 3..60, "秒", "播放恢复",
        { it.playbackStartTimeoutSeconds }, { settings, value -> settings.copy(playbackStartTimeoutSeconds = value) }),
    ResolveNumberOption("播放中断恢复次数", "每首在冷却期内的上限，0 为不恢复", 0..10, "次", "播放恢复",
        { it.maxPlaybackRecoveryAttempts }, { settings, value -> settings.copy(maxPlaybackRecoveryAttempts = value) }),
    ResolveNumberOption("失败源冷却", "坏地址所属源对当前曲暂时跳过", 1..120, "分", "播放恢复",
        { it.failureCooldownMinutes }, { settings, value -> settings.copy(failureCooldownMinutes = value) }),
)

@Composable
private fun MusicResolveSettingsPanel(
    currentSettings: MusicResolveSettings,
    onSaveSettings: (MusicResolveSettings, String) -> Unit,
) {
    var values by rememberSaveable(currentSettings) {
        mutableStateOf(resolveNumberOptions.map { it.read(currentSettings).toString() })
    }
    var autoSkip by rememberSaveable(currentSettings) { mutableStateOf(currentSettings.autoSkipFailedTracks) }
    var crossPlatform by rememberSaveable(currentSettings) { mutableStateOf(currentSettings.allowCrossPlatform) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val valid = resolveNumberOptions.indices.all { index -> values[index].toIntOrNull()?.let { it in resolveNumberOptions[index].range } == true }
    var draft = currentSettings.copy(autoSkipFailedTracks = autoSkip, allowCrossPlatform = crossPlatform)
    resolveNumberOptions.forEachIndexed { index, field ->
        values[index].toIntOrNull()?.let { draft = field.update(draft, it) }
    }

    SectionPanel(title = "解析与失败处理", subtitle = "修改后统一保存，从下一次播放请求生效") {
        SettingActionRow(
            title = "失败后自动尝试下一首",
            subtitle = "依播放模式轮转；暂停或切歌会取消旧任务",
            value = if (autoSkip) "开启" else "关闭",
            checked = autoSkip,
            icon = Icons.Filled.GraphicEq,
            onClick = { autoSkip = !autoSkip },
        )
        Text(
            text = if (valid) {
                val single = if (autoSkip) minOf(draft.totalBudgetSeconds, draft.autoSkipRoundBudgetSeconds) else draft.totalBudgetSeconds
                val round = if (autoSkip) minOf(draft.autoSkipRoundBudgetSeconds, single * draft.maxAutoSkipTracks) else single
                "最长等待：单曲 $single 秒，本轮 $round 秒。次数是上限，成功即停止重试。"
            } else "请输入各项允许范围内的整数。",
            style = MusicAppTextStyles.CompactSubtitle,
            color = if (valid) SettingsMuted else MaterialTheme.colorScheme.error,
        )
        resolveNumberOptions.forEachIndexed { index, field ->
            if (field.group == "等待预算" || advanced) {
                if (index == 0 || field.group != resolveNumberOptions[index - 1].group) {
                    Text(field.group, style = MusicAppTextStyles.CompactTitle, color = SettingsInk,
                        modifier = Modifier.padding(top = 16.dp))
                }
                val fieldValid = values[index].toIntOrNull()?.let { it in field.range } == true
                PlaybackInputRow(
                    title = field.title,
                    subtitle = "${field.range.first}–${field.range.last} ${field.unit} · ${field.hint}",
                    value = values[index],
                    onValueChange = { text -> values = values.toMutableList().also { it[index] = text.take(8) } },
                    suffix = field.unit,
                    icon = Icons.Filled.Tune,
                    keyboardType = KeyboardType.Number,
                    valid = fieldValid,
                )
                SettingsDivider(startIndent = 48.dp)
            }
        }
        if (advanced) {
            SettingActionRow(
                title = "允许跨音乐平台找歌",
                subtitle = "原曲的所有启用 JS 源都失败后，才寻找其他平台候选",
                value = if (crossPlatform) "开启" else "关闭",
                checked = crossPlatform,
                icon = Icons.Filled.GraphicEq,
                onClick = { crossPlatform = !crossPlatform },
            )
        }
        OutlinedButton(onClick = { advanced = !advanced }, shape = MusicAppShapes.Pill,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(if (advanced) "收起高级解析参数" else "展开高级解析参数")
        }
        Button(
            onClick = { onSaveSettings(draft, "保存解析设置失败") },
            enabled = valid,
            shape = MusicAppShapes.Pill,
            colors = ButtonDefaults.buttonColors(
                containerColor = MusicAppColors.PrimarySoft,
                contentColor = SettingsAccentDark,
                disabledContainerColor = MusicAppColors.SurfaceSoft,
                disabledContentColor = SettingsMuted,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(if (valid) "保存解析设置" else "检查输入数值") }
        OutlinedButton(
            onClick = {
                val defaults = MusicResolveSettings()
                values = resolveNumberOptions.map { it.read(defaults).toString() }
                autoSkip = defaults.autoSkipFailedTracks
                crossPlatform = defaults.allowCrossPlatform
            },
            shape = MusicAppShapes.Pill,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("恢复默认值（保存后生效）") }
    }
}

@Composable
private fun PlaybackControlsPanel(
    volumeText: String,
    onVolumeTextChange: (String) -> Unit,
    playbackRateText: String,
    onPlaybackRateTextChange: (String) -> Unit,
    sleepTimerText: String,
    onSleepTimerTextChange: (String) -> Unit,
    currentPlaybackSettings: PlaybackSettings,
    parsedVolume: Float?,
    parsedPlaybackRate: Float?,
    parsedSleepTimer: Int?,
    onSavePlaybackSettings: (PlaybackSettings, String) -> Unit,
) {
    val volumeValid = parsedVolume?.let { it in PlaybackSettings.MIN_VOLUME..PlaybackSettings.MAX_VOLUME } == true
    val rateValid = parsedPlaybackRate?.let { it in PlaybackSettings.MIN_PLAYBACK_RATE..PlaybackSettings.MAX_PLAYBACK_RATE } == true
    val sleepTimerValid = parsedSleepTimer?.let {
        it in PlaybackSettings.MIN_SLEEP_TIMER_MINUTES..PlaybackSettings.MAX_SLEEP_TIMER_MINUTES
    } == true
    val canSave = volumeValid && rateValid && sleepTimerValid

    SectionPanel(
        title = "播放参数",
        subtitle = "调整音量、倍速和默认倒计时",
    ) {
        PlaybackInputRow(
            title = "默认音量",
            subtitle = "范围 0.0 - 1.0",
            value = volumeText,
            onValueChange = onVolumeTextChange,
            suffix = "",
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            keyboardType = KeyboardType.Decimal,
            valid = volumeValid,
        )
        SettingsDivider(startIndent = 48.dp)
        PlaybackInputRow(
            title = "播放倍速",
            subtitle = "范围 0.25 - 4.0",
            value = playbackRateText,
            onValueChange = onPlaybackRateTextChange,
            suffix = "x",
            icon = Icons.Filled.Speed,
            keyboardType = KeyboardType.Decimal,
            valid = rateValid,
        )
        SettingsDivider(startIndent = 48.dp)
        PlaybackInputRow(
            title = "倒计时暂停",
            subtitle = "0 表示关闭，最大 180 分钟",
            value = sleepTimerText,
            onValueChange = onSleepTimerTextChange,
            suffix = "分",
            icon = Icons.Filled.Bedtime,
            keyboardType = KeyboardType.Number,
            valid = sleepTimerValid,
        )
        Button(
            onClick = {
                val volume = parsedVolume ?: return@Button
                val playbackRate = parsedPlaybackRate ?: return@Button
                val sleepTimer = parsedSleepTimer ?: return@Button
                onSavePlaybackSettings(
                    currentPlaybackSettings.copy(
                        volume = volume,
                        playbackRate = playbackRate,
                        sleepTimerMinutes = sleepTimer,
                    ),
                    "Save playback settings failed",
                )
            },
            enabled = canSave,
            shape = MusicAppShapes.Pill,
            colors = ButtonDefaults.buttonColors(
                containerColor = MusicAppColors.PrimarySoft,
                contentColor = SettingsAccentDark,
                disabledContainerColor = MusicAppColors.SurfaceSoft,
                disabledContentColor = SettingsMuted,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (canSave) "保存播放参数" else "检查输入数值",
                modifier = Modifier.padding(start = 6.dp),
                style = MusicAppTextStyles.CompactTitle,
            )
        }
    }
}

@Composable
private fun PlaybackInputRow(
    title: String,
    subtitle: String,
    value: String,
    onValueChange: (String) -> Unit,
    suffix: String,
    icon: ImageVector,
    keyboardType: KeyboardType,
    valid: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon = icon, active = true)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = SettingsInk,
                style = MusicAppTextStyles.CompactTitle,
            )
            Text(
                text = subtitle,
                color = SettingsMuted,
                style = MusicAppTextStyles.CompactSubtitle,
            )
        }
        CompactNumberField(
            value = value,
            onValueChange = onValueChange,
            suffix = suffix,
            keyboardType = keyboardType,
            valid = valid,
            label = title,
        )
    }
}

@Composable
private fun CompactNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    suffix: String,
    keyboardType: KeyboardType,
    valid: Boolean,
) {
    val accent = if (valid) SettingsAccent else MaterialTheme.colorScheme.error
    Surface(
        color = if (valid) MusicAppColors.SurfaceSoft else MaterialTheme.colorScheme.errorContainer,
        contentColor = if (valid) SettingsInk else MaterialTheme.colorScheme.onErrorContainer,
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.34f)),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = TextStyle(
                    color = if (valid) SettingsInk else MaterialTheme.colorScheme.onErrorContainer,
                    fontSize = MusicAppTextStyles.CompactTitle.fontSize,
                    lineHeight = MusicAppTextStyles.CompactTitle.lineHeight,
                    textAlign = TextAlign.End,
                ),
                modifier = Modifier.width(64.dp).semantics { contentDescription = label },
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterEnd) {
                        if (value.isBlank()) {
                            Text(
                                text = "0",
                                color = SettingsMuted.copy(alpha = 0.58f),
                                style = MusicAppTextStyles.CompactTitle,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (suffix.isNotBlank()) {
                Text(
                    text = suffix,
                    color = if (valid) SettingsMuted else MaterialTheme.colorScheme.onErrorContainer,
                    style = MusicAppTextStyles.CompactMeta,
                )
            }
        }
    }
}

@Composable
private fun SystemPanel(
    currentPlaybackSettings: PlaybackSettings,
    onSavePlaybackSettings: (PlaybackSettings, String) -> Unit,
    onCyclePlayMode: () -> Unit,
) {
    SectionPanel(title = "播放行为", subtitle = "这些设置会立即同步到播放器") {
        SettingActionRow(
            title = "音频焦点",
            subtitle = "播放时请求系统音频焦点",
            value = if (currentPlaybackSettings.handleAudioFocus) "开启" else "关闭",
            checked = currentPlaybackSettings.handleAudioFocus,
            icon = Icons.Filled.Tune,
            onClick = {
                onSavePlaybackSettings(
                    currentPlaybackSettings.copy(
                        handleAudioFocus = !currentPlaybackSettings.handleAudioFocus,
                    ),
                    "Toggle audio focus failed",
                )
            },
        )
        SettingsDivider(startIndent = 48.dp)
        SettingActionRow(
            title = "淡入淡出",
            subtitle = "播放、暂停、停止时做短渐变",
            value = if (currentPlaybackSettings.fadePlayback) "开启" else "关闭",
            checked = currentPlaybackSettings.fadePlayback,
            icon = Icons.Filled.GraphicEq,
            onClick = {
                onSavePlaybackSettings(
                    currentPlaybackSettings.copy(
                        fadePlayback = !currentPlaybackSettings.fadePlayback,
                    ),
                    "Toggle fade playback failed",
                )
            },
        )
        SettingsDivider(startIndent = 48.dp)
        SettingActionRow(
            title = "播放进度",
            subtitle = "重新播放时恢复上次进度",
            value = if (currentPlaybackSettings.savePlayPosition) "保存" else "不保存",
            checked = currentPlaybackSettings.savePlayPosition,
            icon = Icons.Filled.Speed,
            onClick = {
                onSavePlaybackSettings(
                    currentPlaybackSettings.copy(
                        savePlayPosition = !currentPlaybackSettings.savePlayPosition,
                    ),
                    "Toggle save position failed",
                )
            },
        )
        SettingsDivider(startIndent = 48.dp)
        BatteryOptimizationRow()
        SettingsDivider(startIndent = 48.dp)
        OutlinedButton(
            onClick = onCyclePlayMode,
            shape = MusicAppShapes.Pill,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = "切换播放模式",
                style = MusicAppTextStyles.CompactTitle,
            )
        }
    }
}

@Composable
private fun BatteryOptimizationRow() {
    val context = LocalContext.current
    val powerManager = remember(context) {
        context.getSystemService(PowerManager::class.java)
    }
    var batteryExempt by remember(context) {
        mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        // long: 用户可能从系统设置或通知返回，不能只依靠本页面启动器的回调刷新授权状态。
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryExempt = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        batteryExempt = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    SettingActionRow(
        title = "锁屏后台联网",
        subtitle = "允许锁屏切歌联网，可能增加待机耗电",
        value = if (batteryExempt) "已豁免" else "去允许",
        icon = Icons.Filled.Wifi,
        onClick = {
            // long: 自动切歌要在屏幕关闭后解析下一首地址，用户授权省电豁免可避免 Doze 暂停这次网络请求。
            val intent = if (batteryExempt) {
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            } else {
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            }
            runCatching { settingsLauncher.launch(intent) }.onFailure {
                settingsLauncher.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        },
    )
}

@Composable
fun NotificationSettingsSection(
    currentPlaybackSettings: PlaybackSettings,
    notificationPermissionGranted: Boolean,
    showNotificationPermissionRequest: Boolean,
    onSavePlaybackSettings: (PlaybackSettings, String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SectionPanel(
            title = "通知权限",
            subtitle = "锁屏控制和系统媒体通知依赖这里的权限和封面设置",
        ) {
            SettingActionRow(
                title = "系统通知",
                subtitle = if (showNotificationPermissionRequest) "Android 13 及以上需要单独授权" else "当前系统无需单独授权",
                value = if (notificationPermissionGranted) "已授权" else "去授权",
                icon = Icons.Filled.Notifications,
                onClick = onRequestNotificationPermission,
            )
            SettingsDivider(startIndent = 48.dp)
            SettingActionRow(
                title = "通知封面",
                subtitle = "媒体通知和锁屏控制中展示歌曲封面",
                value = if (currentPlaybackSettings.showNotificationArtwork) "显示" else "隐藏",
            checked = currentPlaybackSettings.showNotificationArtwork,
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                onClick = {
                    onSavePlaybackSettings(
                        currentPlaybackSettings.copy(
                            showNotificationArtwork = !currentPlaybackSettings.showNotificationArtwork,
                        ),
                        "Toggle notification artwork failed",
                    )
                },
            )
            SettingsDivider(startIndent = 48.dp)
            SettingActionRow(
                title = "倒计时暂停",
                subtitle = "默认 ${currentPlaybackSettings.sleepTimerMinutes.takeIf { it > 0 } ?: 30} 分钟，可在播放页快速启停",
                value = if (currentPlaybackSettings.sleepTimerMinutes > 0) "${currentPlaybackSettings.sleepTimerMinutes} 分" else "默认 30 分",
                icon = Icons.Filled.Bedtime,
                onClick = {},
            )
        }
    }
}

@Composable
private fun BackupPanel(
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    SectionPanel(title = "备份恢复", subtitle = "导出或导入歌单与 DataStore 设置") {
        SettingActionRow(
            title = "导出备份",
            subtitle = "保存当前歌单、设置和来源配置",
            value = "导出",
            icon = Icons.Filled.FileDownload,
            onClick = onExportBackup,
        )
        SettingsDivider(startIndent = 48.dp)
        SettingActionRow(
            title = "导入备份",
            subtitle = "从备份文件恢复应用数据",
            value = "导入",
            icon = Icons.Filled.FileUpload,
            onClick = onImportBackup,
        )
    }
}

@Composable
private fun SettingActionRow(
    title: String,
    subtitle: String,
    value: String,
    icon: ImageVector,
    onClick: () -> Unit,
    checked: Boolean? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (checked != null) Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = { onClick() }) else Modifier.clickable(onClick = onClick))
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon = icon, active = true)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = SettingsInk,
                style = MusicAppTextStyles.CompactTitle,
                maxLines = 2,
            )
            Text(
                text = subtitle,
                color = SettingsMuted,
                style = MusicAppTextStyles.CompactSubtitle,
                maxLines = 2,
            )
        }
        if (checked != null) {
            // long: 整行承担切换和无障碍语义，右侧原生开关同步状态，避免出现两个重复焦点。
            Switch(checked = checked, onCheckedChange = null)
        } else SettingsStateBadge(text = value, active = value in setOf("已授权", "已豁免"))
    }
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    active: Boolean,
) {
    Surface(
        modifier = Modifier.size(34.dp),
        color = if (active) SettingsAccent.copy(alpha = 0.14f) else MusicAppColors.SurfaceSoft,
        contentColor = if (active) SettingsAccentDark else SettingsMuted,
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, if (active) SettingsAccent.copy(alpha = 0.26f) else SettingsLine),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SettingsStateBadge(
    text: String,
    active: Boolean,
) {
    Surface(
        color = if (active) SettingsAccent.copy(alpha = 0.12f) else MusicAppColors.SurfaceSoft,
        contentColor = if (active) SettingsAccentDark else SettingsMuted,
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, if (active) SettingsAccent.copy(alpha = 0.28f) else SettingsLine),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MusicAppTextStyles.CompactBadge,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsDivider(
    startIndent: Dp = 0.dp,
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        color = SettingsLine,
        thickness = 1.dp,
    )
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = title,
            color = SettingsInk,
            style = MusicAppTextStyles.CompactHeader,
        )
        Text(
            text = subtitle,
            color = SettingsMuted,
            style = MusicAppTextStyles.CompactSubtitle,
            maxLines = 2,
        )
    }
}

@Composable
private fun SectionPanel(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = SettingsPanel,
        shape = SettingsShape,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            SectionHeader(title = title, subtitle = subtitle)
            content()
        }
    }
}
