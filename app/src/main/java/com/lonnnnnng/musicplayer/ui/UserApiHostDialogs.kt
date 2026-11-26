package com.lonnnnnng.musicplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.lonnnnnng.musicplayer.persistence.UserApiPreferences
import com.lonnnnnng.musicplayer.persistence.UserApiRepository
import com.lonnnnnng.musicplayer.userapi.QuickJsUserApiRuntime
import com.lonnnnnng.musicplayer.userapi.UserApiConfigView
import com.lonnnnnng.musicplayer.userapi.UserApiUpdateAlert
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Composable
fun UserApiUpdateDialog(alert: UserApiUpdateAlert, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${alert.scriptName} 更新提示") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(alert.log)
                alert.updateUrl?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            alert.updateUrl?.let { url -> TextButton(onClick = { onOpen(url) }) { Text("打开更新页面") } }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
fun UserApiConfigDialog(
    scriptId: String,
    repository: UserApiRepository,
    preferences: UserApiPreferences,
    onSaved: suspend () -> Unit,
    onDismiss: () -> Unit,
) {
    // long: 编辑使用独立实例，未点击保存前不会影响正在播放的音源，也不会隐式更换默认源。
    val runtime = remember(scriptId) { QuickJsUserApiRuntime(configStore = preferences, restoreConfiguration = false) }
    val scope = rememberCoroutineScope()
    var view by remember(scriptId) { mutableStateOf<UserApiConfigView?>(null) }
    val values = remember(scriptId) { mutableStateMapOf<String, String>() }
    var name by remember(scriptId) { mutableStateOf("音源配置") }
    var loading by remember(scriptId) { mutableStateOf(true) }
    var saving by remember(scriptId) { mutableStateOf(false) }
    var error by remember(scriptId) { mutableStateOf<String?>(null) }
    var allowUpdates by remember(scriptId) { mutableStateOf(true) }
    var sourceLoaded by remember(scriptId) { mutableStateOf(false) }
    DisposableEffect(runtime) { onDispose { runtime.destroy() } }
    LaunchedEffect(runtime) {
        try {
            val saved = repository.loadUserApi(scriptId) ?: error("音源已删除")
            name = saved.script.name
            allowUpdates = saved.script.allowShowUpdateAlert
            sourceLoaded = true
            runtime.load(saved.script)
            view = runtime.openConfig()
            view?.config?.forEach { values[it.key] = it.value }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            error = failure.message ?: "无法读取音源配置"
        } finally { loading = false }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(view?.title ?: "$name 配置") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (sourceLoaded) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("允许更新提示", Modifier.weight(1f))
                    Switch(checked = allowUpdates, enabled = !saving && !loading, onCheckedChange = { allowUpdates = it })
                }
                view?.config?.forEach { field ->
                    OutlinedTextField(
                        value = values[field.key].orEmpty(),
                        onValueChange = { if (it.length <= 4096) values[field.key] = it },
                        label = { Text(field.title) },
                        placeholder = { Text(field.placeholder) },
                        supportingText = if (field.description.isNotBlank()) ({ Text(field.description) }) else null,
                        visualTransformation = if (field.type == "password") PasswordVisualTransformation() else VisualTransformation.None,
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !loading && !saving && sourceLoaded, onClick = {
                saving = true
                scope.launch {
                    try {
                        view?.let { current ->
                            val result = runtime.saveConfig(current, JsonObject(values.mapValues { JsonPrimitive(it.value) }))
                            check(result.result) { result.message }
                        }
                        repository.setUpdateAlertAllowed(scriptId, allowUpdates)
                        onSaved()
                        onDismiss()
                    } catch (failure: Exception) {
                        if (failure is CancellationException) throw failure
                        error = failure.message ?: "保存失败，请重试"
                    } finally { saving = false }
                }
            }) { Text(if (saving) "正在保存…" else "保存") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("取消") } },
    )
}
