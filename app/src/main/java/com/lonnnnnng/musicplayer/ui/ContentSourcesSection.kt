package com.lonnnnnng.musicplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.model.SourceId

data class ContentSourceItemState(
    val id: SourceId,
    val name: String,
    val rank: Int,
    val enabled: Boolean,
    val isDefault: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

private val ContentInk get() = MusicAppColors.Ink
private val ContentMuted get() = MusicAppColors.InkMuted
private val ContentLine get() = MusicAppColors.Line
private val ContentPanel get() = MusicAppColors.Surface
private val ContentAccent get() = MusicAppColors.Primary
private val ContentAccentDark get() = MusicAppColors.PrimaryDark
private val ContentMint get() = MusicAppColors.SurfaceSoft
private val ContentShape = MusicAppShapes.Card

@Composable
fun ContentSourcesSection(
    preferences: ContentSourcePreferences,
    availableSources: List<SourceId>,
    onToggleSource: (SourceId, Boolean) -> Unit,
    onMoveSource: (SourceId, Int) -> Unit,
    onSetDefaultSource: (SourceId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sanitized = preferences.sanitized(availableSources)
    val orderedSources = sanitized.orderedSources(availableSources)
    val items = orderedSources.mapIndexed { index, source ->
        ContentSourceItemState(
            id = source,
            name = source.displayName(),
            rank = index + 1,
            enabled = source.value in sanitized.enabledSourceIds,
            isDefault = source.value == sanitized.defaultSourceId,
            canMoveUp = index > 0,
            canMoveDown = index < orderedSources.lastIndex,
        )
    }

    Column(
        modifier = modifier,
    ) {
        ContentSourcePanel(
            items = items,
            onToggleSource = onToggleSource,
            onMoveSource = onMoveSource,
            onSetDefaultSource = onSetDefaultSource,
        )
    }
}

@Composable
private fun ContentSourcePanel(
    items: List<ContentSourceItemState>,
    onToggleSource: (SourceId, Boolean) -> Unit,
    onMoveSource: (SourceId, Int) -> Unit,
    onSetDefaultSource: (SourceId) -> Unit,
) {
    Surface(
        color = ContentPanel,
        shape = ContentShape,
        shadowElevation = 0.dp,
    ) {
        Column {
            ContentListCaption(count = items.size)

            items.forEachIndexed { index, item ->
                ContentSourceRow(
                    item = item,
                    onToggleSource = onToggleSource,
                    onMoveSource = onMoveSource,
                    onSetDefaultSource = onSetDefaultSource,
                )
                if (index != items.lastIndex) {
                    ContentDivider(startIndent = 54.dp)
                }
            }
        }
    }
}

@Composable
private fun ContentListCaption(count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "已配置内容来源",
            color = ContentInk,
            style = MusicAppTextStyles.CompactSection,
        )
        Text(
            text = "$count 个",
            color = ContentMuted,
            style = MusicAppTextStyles.CompactMeta,
        )
    }
}

@Composable
private fun ContentSourceRow(item: ContentSourceItemState, onToggleSource: (SourceId, Boolean) -> Unit,
    onMoveSource: (SourceId, Int) -> Unit, onSetDefaultSource: (SourceId) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Surface(onClick = { onSetDefaultSource(item.id) }, color = if (item.isDefault) MusicAppColors.PrimarySoft else Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ContentInitial(item.id.value.uppercase(), item.enabled && item.isDefault)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(item.name, color = ContentInk, style = MusicAppTextStyles.CompactTitle)
                Text(if (item.isDefault) "默认来源 · 优先级 ${item.rank}" else "${if (item.enabled) "已启用" else "已停用"} · 优先级 ${item.rank}",
                    color = ContentMuted, style = MusicAppTextStyles.CompactSubtitle)
            }
            Box {
                IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, "${item.name}的操作", tint = ContentInk) }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("设为默认来源") }, onClick = { expanded = false; onSetDefaultSource(item.id) })
                    DropdownMenuItem(text = { Text(if (item.enabled) "停用" else "启用") }, onClick = { expanded = false; onToggleSource(item.id, !item.enabled) })
                    DropdownMenuItem(text = { Text("上移") }, enabled = item.canMoveUp, onClick = { expanded = false; onMoveSource(item.id, -1) })
                    DropdownMenuItem(text = { Text("下移") }, enabled = item.canMoveDown, onClick = { expanded = false; onMoveSource(item.id, 1) })
                }
            }
        }
    }
}

@Composable
private fun ContentInitial(
    label: String,
    active: Boolean,
) {
    Surface(
        modifier = Modifier.size(44.dp),
        color = if (active) ContentAccent else MusicAppColors.SurfaceSoft,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else ContentInk,
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, if (active) ContentAccentDark.copy(alpha = 0.34f) else ContentLine),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label.take(2),
                style = MusicAppTextStyles.CompactInitialSmall,
                maxLines = 1,
            )
        }
    }
}





@Composable
private fun ContentDivider(
    startIndent: Dp = 0.dp,
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        color = ContentLine,
        thickness = 1.dp,
    )
}

private fun SourceId.displayName(): String {
    return when (value) {
        "kw" -> "酷我音乐"
        "tx" -> "QQ 音乐"
        "wy" -> "网易云音乐"
        "kg" -> "酷狗音乐"
        "mg" -> "咪咕音乐"
        else -> value.uppercase()
    }
}
