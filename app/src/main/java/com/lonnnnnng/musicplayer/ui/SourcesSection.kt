package com.lonnnnnng.musicplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lonnnnnng.musicplayer.persistence.UserApiScriptSummary

data class SourcesSectionState(
    val savedUserApis: List<UserApiScriptSummary>,
    val importProgress: SourceImportProgress? = null,
)

data class SourceImportProgress(
    val title: String,
    val completed: Int,
    val total: Int,
)

private data class RawSourceView(
    val title: String,
    val rawScript: String,
)

private val SourceInk get() = MusicAppColors.Ink
private val SourceMuted get() = MusicAppColors.InkMuted
private val SourceLine get() = MusicAppColors.Line
private val SourcePanel get() = MusicAppColors.Surface
private val SourceAccent get() = MusicAppColors.Primary
private val SourceAccentDark get() = MusicAppColors.PrimaryDark
private val SourceCream get() = MusicAppColors.OnDark
private val SourceShape = MusicAppShapes.Card

@Composable
fun SourcesSection(
    state: SourcesSectionState,
    onLoadSavedSource: (String) -> Unit,
    onTestSavedSource: (String) -> Unit,
    onConfigureSource: (String) -> Unit,
    onViewRawSource: (String, (String) -> Unit) -> Unit,
    onToggleSavedSource: (String, Boolean) -> Unit,
    onMoveSavedSource: (String, Int) -> Unit,
    onDeleteSavedSource: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var deletingSource by remember { mutableStateOf<UserApiScriptSummary?>(null) }
    var rawSourceView by remember { mutableStateOf<RawSourceView?>(null) }

    SourceManagementPanel(
        modifier = modifier,
        savedSources = state.savedUserApis,
        importProgress = state.importProgress,
        onLoadSavedSource = onLoadSavedSource,
        onTestSavedSource = onTestSavedSource,
        onConfigureSource = onConfigureSource,
        onViewRawSource = { api ->
            onViewRawSource(api.id) { rawScript ->
                rawSourceView = RawSourceView(title = api.name, rawScript = rawScript)
            }
        },
        onToggleSavedSource = onToggleSavedSource,
        onMoveSavedSource = onMoveSavedSource,
        onDeleteSource = { deletingSource = it },
    )

    deletingSource?.let { api ->
        DeleteSourceDialog(
            api = api,
            onDismiss = { deletingSource = null },
            onConfirm = {
                onDeleteSavedSource(api.id)
                deletingSource = null
            },
        )
    }

    rawSourceView?.let { rawView ->
        RawSourceDialog(
            title = rawView.title,
            rawScript = rawView.rawScript,
            onDismiss = { rawSourceView = null },
        )
    }
}

@Composable
private fun SourceManagementPanel(
    savedSources: List<UserApiScriptSummary>,
    importProgress: SourceImportProgress?,
    onLoadSavedSource: (String) -> Unit,
    onTestSavedSource: (String) -> Unit,
    onConfigureSource: (String) -> Unit,
    onViewRawSource: (UserApiScriptSummary) -> Unit,
    onToggleSavedSource: (String, Boolean) -> Unit,
    onMoveSavedSource: (String, Int) -> Unit,
    onDeleteSource: (UserApiScriptSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val orderedSources = savedSources.sortedWith(
        compareBy<UserApiScriptSummary> { it.sortOrder }
            .thenByDescending { it.updatedAt },
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SourcePanel,
        shape = SourceShape,
        shadowElevation = 0.dp,
    ) {
        Column {
            importProgress?.let { progress ->
                SourceImportProgressPanel(progress = progress)
                SourceDivider()
            }
            SourceListCaption(count = savedSources.size)

            if (orderedSources.isEmpty()) {
                EmptySourceRow()
            } else {
                orderedSources.forEachIndexed { index, api ->
                    SavedSourceRow(
                        api = api,
                        canMoveUp = index > 0,
                        canMoveDown = index < orderedSources.lastIndex,
                        onLoadSavedSource = onLoadSavedSource,
                        onTestSavedSource = onTestSavedSource,
                        onConfigureSource = onConfigureSource,
                        onViewRawSource = onViewRawSource,
                        onToggleSavedSource = onToggleSavedSource,
                        onMoveSavedSource = onMoveSavedSource,
                        onDeleteSource = onDeleteSource,
                    )
                    if (index != orderedSources.lastIndex) {
                        SourceDivider(startIndent = 54.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceImportProgressPanel(progress: SourceImportProgress) {
    val safeTotal = progress.total.coerceAtLeast(1)
    val safeCompleted = progress.completed.coerceIn(0, safeTotal)
    val fraction = safeCompleted.toFloat() / safeTotal.toFloat()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = progress.title,
                color = SourceInk,
                style = MusicAppTextStyles.CompactSection,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "完成 $safeCompleted/$safeTotal",
                color = SourceAccentDark,
                style = MusicAppTextStyles.CompactMeta,
                maxLines = 1,
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = SourceAccent,
            trackColor = MusicAppColors.SurfaceSoft,
        )
    }
}

@Composable
fun SourceToolbarActions(
    savedCount: Int,
    onUrlImport: () -> Unit,
    onFileImport: () -> Unit,
    onDeleteAllSources: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceTopAction(icon = Icons.Default.Link, label = "URL 导入", onClick = onUrlImport)
        SourceTopAction(icon = Icons.Default.Add, label = "文件导入", onClick = onFileImport)
        SourceTopAction(
            icon = Icons.Default.Delete,
            label = "删除全部",
            enabled = savedCount > 0,
            onClick = onDeleteAllSources,
        )
    }
}

@Composable
private fun SourceTopAction(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, label, Modifier.size(22.dp), tint = if (enabled) SourceInk else SourceMuted.copy(alpha = 0.4f)) }
}

@Composable
private fun SourceInitial(
    label: String,
    active: Boolean,
) {
    Surface(
        modifier = Modifier.size(44.dp),
        color = if (active) SourceAccent else MusicAppColors.SurfaceSoft,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else SourceInk,
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, if (active) SourceAccentDark.copy(alpha = 0.34f) else SourceLine),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label.firstOrNull()?.toString().orEmpty(),
                style = MusicAppTextStyles.CompactInitial,
            )
        }
    }
}

@Composable
private fun SourceListCaption(count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "我的音源",
            color = SourceInk,
            style = MusicAppTextStyles.CompactSection,
        )
        Text(
            text = "$count 个",
            color = SourceMuted,
            style = MusicAppTextStyles.CompactMeta,
        )
    }
}

@Composable
private fun EmptySourceRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceInitial(label = "空", active = false)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "还没有保存解析源",
                color = SourceInk,
                style = MusicAppTextStyles.CompactTitle,
            )
            Text(
                text = "从单个 JS URL 或本地 JS 文件导入播放解析源",
                color = SourceMuted,
                style = MusicAppTextStyles.CompactFootnote,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SavedSourceRow(
    api: UserApiScriptSummary,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onLoadSavedSource: (String) -> Unit,
    onTestSavedSource: (String) -> Unit,
    onConfigureSource: (String) -> Unit,
    onViewRawSource: (UserApiScriptSummary) -> Unit,
    onToggleSavedSource: (String, Boolean) -> Unit,
    onMoveSavedSource: (String, Int) -> Unit,
    onDeleteSource: (UserApiScriptSummary) -> Unit,
) {
    Surface(
        onClick = { onLoadSavedSource(api.id) },
        modifier = Modifier.fillMaxWidth(),
        color = if (api.isCurrent) MusicAppColors.PrimarySoft else Color.Transparent,
        contentColor = SourceInk,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceInitial(label = api.name, active = api.isCurrent && api.enabled)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = api.name,
                        color = if (api.enabled) SourceInk else SourceMuted,
                        style = MusicAppTextStyles.CompactTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (api.isCurrent) {
                        SourceTinyBadge("当前")
                    }
                    if (!api.enabled) {
                        SourceTinyBadge("停用")
                    }
                }
                Text(
                    text = api.detailText(),
                    color = SourceMuted,
                    style = MusicAppTextStyles.CompactFootnote,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SourceRowActions(
                api = api,
                canMoveUp = canMoveUp,
                canMoveDown = canMoveDown,
                onLoadSavedSource = onLoadSavedSource,
                onTestSavedSource = onTestSavedSource,
                onConfigureSource = onConfigureSource,
                onViewRawSource = onViewRawSource,
                onToggleSavedSource = onToggleSavedSource,
                onMoveSavedSource = onMoveSavedSource,
                onDeleteSource = onDeleteSource,
            )
        }
    }
}

@Composable
private fun SourceRowActions(api: UserApiScriptSummary, canMoveUp: Boolean, canMoveDown: Boolean,
    onLoadSavedSource: (String) -> Unit, onTestSavedSource: (String) -> Unit, onConfigureSource: (String) -> Unit,
    onViewRawSource: (UserApiScriptSummary) -> Unit, onToggleSavedSource: (String, Boolean) -> Unit,
    onMoveSavedSource: (String, Int) -> Unit, onDeleteSource: (UserApiScriptSummary) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, "${api.name}的操作", tint = SourceInk) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(if (api.isCurrent) "当前默认音源" else "设为默认音源") },
                onClick = { expanded = false; onLoadSavedSource(api.id) })
            DropdownMenuItem(text = { Text(if (api.enabled) "停用音源" else "启用音源") },
                onClick = { expanded = false; onToggleSavedSource(api.id, !api.enabled) })
            DropdownMenuItem(text = { Text("音源配置") }, onClick = { expanded = false; onConfigureSource(api.id) })
            DropdownMenuItem(text = { Text("测试音源") }, onClick = { expanded = false; onTestSavedSource(api.id) })
            DropdownMenuItem(text = { Text("查看 JS") }, onClick = { expanded = false; onViewRawSource(api) })
            DropdownMenuItem(text = { Text("上移") }, enabled = canMoveUp, onClick = { expanded = false; onMoveSavedSource(api.id, -1) })
            DropdownMenuItem(text = { Text("下移") }, enabled = canMoveDown, onClick = { expanded = false; onMoveSavedSource(api.id, 1) })
            DropdownMenuItem(text = { Text("删除音源", color = MaterialTheme.colorScheme.error) }, onClick = { expanded = false; onDeleteSource(api) })
        }
    }
}

@Composable
private fun SourceDivider(
    startIndent: Dp = 0.dp,
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        color = SourceLine,
        thickness = 1.dp,
    )
}

@Composable
private fun SourceTinyBadge(text: String) {
    Surface(
        color = SourceAccent.copy(alpha = 0.16f),
        contentColor = SourceAccentDark,
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, SourceAccent.copy(alpha = 0.32f)),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}



@Composable
fun UrlImportDialog(
    sourceUrl: String,
    onSourceUrlChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
) {
    SourceDialogFrame(
        title = "URL 导入解析源",
        description = "填写单个 JS 解析源地址；也可以从本地文件导入 JS 脚本。",
        confirmText = "导入",
        confirmEnabled = sourceUrl.isNotBlank(),
        onDismiss = onDismiss,
        onConfirm = onImport,
    ) {
        OutlinedTextField(
            value = sourceUrl,
            onValueChange = onSourceUrlChange,
            label = { Text("JS 源 URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            minLines = 1,
            maxLines = 1,
            trailingIcon = {
                if (sourceUrl.isNotEmpty()) {
                    IconButton(onClick = { onSourceUrlChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "清空 URL")
                    }
                }
            },
        )
    }
}

@Composable
private fun RawSourceDialog(
    title: String,
    rawScript: String,
    onDismiss: () -> Unit,
) {
    SourceDialogFrame(
        title = title,
        description = "原始 JS 解析源内容",
        confirmText = "关闭",
        confirmEnabled = true,
        onDismiss = onDismiss,
        onConfirm = onDismiss,
    ) {
        Text(
            text = rawScript,
            color = SourceInk,
            style = MusicAppTextStyles.CompactCode,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SourceDialogFrame(
    title: String,
    description: String,
    confirmText: String,
    confirmEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 620.dp),
            color = SourcePanel,
            shape = SourceShape,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, SourceAccent.copy(alpha = 0.22f)),
        ) {
            Column {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = title,
                        color = SourceInk,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = description,
                        color = SourceMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    content()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        shape = SourceShape,
                        colors = ButtonDefaults.buttonColors(containerColor = SourceAccent, contentColor = SourceCream),
                    ) {
                        Text(confirmText)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteSourceDialog(
    api: UserApiScriptSummary,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SourcePanel,
        titleContentColor = SourceInk,
        textContentColor = SourceMuted,
        title = { Text("删除解析源") },
        text = { Text("确定要删除 ${api.name} 吗？") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = SourceAccentDark)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
fun DeleteAllSourcesDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SourcePanel,
        titleContentColor = SourceInk,
        textContentColor = SourceMuted,
        title = { Text("删除全部解析源") },
        text = { Text("确定要删除全部 $count 个已保存解析源吗？当前解析源也会卸载。") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除全部", color = SourceAccentDark)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

private fun UserApiScriptSummary.detailText(savedCount: Int? = null): String {
    val versionText = version?.trim()?.takeIf { it.isNotBlank() }?.let { value ->
        if (value.startsWith("v", ignoreCase = true)) value else "v$value"
    }
    val authorText = author?.takeIf { it.isNotBlank() }
    val descriptionText = description.takeIf { it.isNotBlank() }
    val homepageText = homepage?.takeIf { it.isNotBlank() }
    return listOfNotNull(
        if (isCurrent) "当前" else "已保存",
        if (enabled) "启用" else "停用",
        savedCount?.let { "共 $it 个" },
        versionText,
        authorText,
        descriptionText,
        homepageText,
    ).joinToString(" / ")
}
