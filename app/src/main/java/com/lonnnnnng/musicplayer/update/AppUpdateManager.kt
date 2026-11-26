package com.lonnnnnng.musicplayer.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

enum class UpdatePhase { IDLE, CHECKING, CURRENT, AVAILABLE, DOWNLOADING, VERIFYING, READY, ERROR }

data class AppUpdateState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val release: AppRelease? = null,
    val downloaded: Long = 0,
    val total: Long = 0,
    val message: String? = null,
    val dialogVisible: Boolean = false,
    val autoCheck: Boolean = true,
    val route: UpdateRoute = UpdateRoute.AUTO,
    val checkedAt: Long = 0,
) {
    val busy get() = phase in setOf(UpdatePhase.CHECKING, UpdatePhase.DOWNLOADING, UpdatePhase.VERIFYING)
}

class AppUpdateManager(context: Context, private val client: AppUpdateClient = AppUpdateClient()) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val directory = File(app.cacheDir, "app-updates")
    val currentVersion: String = app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "1.0.0"
    private val mutableState = MutableStateFlow(AppUpdateState(
        autoCheck = prefs.getBoolean("auto", true),
        route = UpdateRoute.entries.firstOrNull { it.name == prefs.getString("route", "AUTO") } ?: UpdateRoute.AUTO,
        checkedAt = prefs.getLong("checkedAt", 0),
    ))
    val state = mutableState.asStateFlow()
    private var task: Job? = null
    private var lastAttempt = 0L
    private var dismissedVersion: String? = null
    private var readyFile: File? = null
    private var waitingForPermission = false
    private var downloadGeneration = 0L

    init {
        // long: 已下载状态只引用应用缓存目录，进程重建后仍能继续安装；正式交给安装器前再次校验。
        val name = prefs.getString("readyFile", null)
        val release = prefs.getString("readyRelease", null)?.let { runCatching { Json.decodeFromString<AppRelease>(it) }.getOrNull() }
        if (name != null && name == File(name).name && release != null && runCatching { compareVersions(release.version, currentVersion) > 0 }.getOrDefault(false)) {
            val file = File(directory, name)
            if (file.isFile) {
                readyFile = file
                waitingForPermission = prefs.getBoolean("waitingForPermission", false)
                mutableState.value = mutableState.value.copy(phase = UpdatePhase.READY, release = release)
            }
        }
    }

    fun onForeground() {
        if (waitingForPermission) {
            waitingForPermission = false
            prefs.edit().putBoolean("waitingForPermission", false).apply()
            if (app.packageManager.canRequestPackageInstalls()) install() else showDialog()
            return
        }
        val now = System.currentTimeMillis()
        val elapsed = now - maxOf(state.value.checkedAt, lastAttempt)
        // long: 自动检查最多每六小时一次；手动检查立即执行。下载和待安装状态不被前台事件覆盖。
        if (state.value.autoCheck && !state.value.busy && state.value.phase != UpdatePhase.READY &&
            (elapsed >= 6 * 60 * 60 * 1000 || elapsed < 0)) check(manual = false)
    }

    fun setAutoCheck(enabled: Boolean) {
        prefs.edit().putBoolean("auto", enabled).apply()
        mutableState.value = state.value.copy(autoCheck = enabled)
        if (enabled) onForeground()
    }
    fun setRoute(route: UpdateRoute) {
        if (state.value.busy) return
        prefs.edit().putString("route", route.name).apply()
        mutableState.value = state.value.copy(route = route)
    }
    fun showDialog() { mutableState.value = state.value.copy(dialogVisible = true) }
    fun dismissDialog() {
        dismissedVersion = state.value.release?.version
        mutableState.value = state.value.copy(dialogVisible = false)
    }

    fun check(manual: Boolean = true) {
        if (task?.isActive == true) return
        if (state.value.phase == UpdatePhase.READY) { if (manual) showDialog(); return }
        lastAttempt = System.currentTimeMillis()
        task = scope.launch {
            val previous = state.value
            mutableState.value = previous.copy(phase = UpdatePhase.CHECKING, message = null)
            try {
                val release = client.latest(previous.route)
                val newer = compareVersions(release.version, currentVersion) > 0
                val checkedAt = System.currentTimeMillis()
                prefs.edit().putLong("checkedAt", checkedAt).apply()
                mutableState.value = state.value.copy(phase = if (newer) UpdatePhase.AVAILABLE else UpdatePhase.CURRENT,
                    release = release.takeIf { newer }, checkedAt = checkedAt,
                    dialogVisible = newer && (manual || release.version != dismissedVersion),
                    message = if (newer) null else "已是最新版本")
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableState.value = state.value.copy(phase = if (manual) UpdatePhase.ERROR else previous.phase,
                    release = previous.release, message = if (manual) friendly(error) else previous.message)
            }
        }
    }

    fun download() {
        val release = state.value.release ?: return
        if (task?.isActive == true || state.value.phase == UpdatePhase.READY) return
        val generation = ++downloadGeneration
        task = scope.launch {
            mutableState.value = state.value.copy(phase = UpdatePhase.DOWNLOADING, downloaded = 0, total = release.size, message = null)
            var candidate: File? = null
            try {
                candidate = client.download(release, directory, state.value.route) { done, total ->
                    // long: 进度来自 HTTP 线程，切回主线程并验证下载代次，取消后的迟到回调不能恢复旧状态。
                    scope.launch {
                        if (generation == downloadGeneration && state.value.phase == UpdatePhase.DOWNLOADING) {
                            mutableState.value = state.value.copy(downloaded = done, total = total)
                        }
                    }
                }
                mutableState.value = state.value.copy(phase = UpdatePhase.VERIFYING)
                withContext(Dispatchers.IO) { validateApk(app, candidate, release) }
                readyFile = candidate
                prefs.edit().putString("readyFile", candidate.name).putString("readyRelease", Json.encodeToString(release)).apply()
                mutableState.value = state.value.copy(phase = UpdatePhase.READY, message = null)
            } catch (error: Exception) {
                candidate?.delete()
                if (error is CancellationException) {
                    mutableState.value = state.value.copy(phase = UpdatePhase.AVAILABLE, message = "下载已取消", downloaded = 0)
                    throw error
                }
                mutableState.value = state.value.copy(phase = UpdatePhase.ERROR, message = friendly(error))
            }
        }
    }
    fun cancelDownload() {
        if (state.value.phase in setOf(UpdatePhase.DOWNLOADING, UpdatePhase.VERIFYING)) {
            downloadGeneration++
            task?.cancel()
        }
    }

    fun install() {
        val file = readyFile ?: return
        val release = state.value.release ?: return
        if (task?.isActive == true) return
        if (!app.packageManager.canRequestPackageInstalls()) {
            waitingForPermission = true
            prefs.edit().putBoolean("waitingForPermission", true).apply()
            mutableState.value = state.value.copy(message = "允许音流安装应用后，即可继续更新")
            try { app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { waitingForPermission = false; prefs.edit().putBoolean("waitingForPermission", false).apply(); mutableState.value = state.value.copy(message = "无法打开安装授权，请在系统设置中允许音流安装应用") }
            return
        }
        task = scope.launch {
            mutableState.value = state.value.copy(phase = UpdatePhase.VERIFYING)
            try {
                withContext(Dispatchers.IO) { validateApk(app, file, release) }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", file)
                app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
                mutableState.value = state.value.copy(phase = UpdatePhase.READY, message = "请在系统安装界面完成更新")
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                readyFile = null
                prefs.edit().remove("readyFile").remove("readyRelease").apply()
                file.delete()
                mutableState.value = state.value.copy(phase = UpdatePhase.ERROR, message = friendly(error))
            }
        }
    }

    private fun friendly(error: Exception): String = when (error) {
        is java.net.UnknownHostException, is java.net.ConnectException -> "网络连接失败，请检查网络或切换下载线路后重试"
        is java.net.SocketTimeoutException -> "连接超时，请稍后重试或切换下载线路"
        else -> error.message?.take(160) ?: "更新失败，请稍后重试"
    }
}

internal fun validateApk(context: Context, file: File, release: AppRelease) {
    require(file.isFile && file.length() == release.size) { "安装包已失效，请重新下载" }
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input -> val buffer = ByteArray(65536); while (true) {
        val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count)
    } }
    require(digest.digest().joinToString("") { "%02x".format(it) } == release.sha256) { "安装包校验失败，请重新下载" }
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    val pm = context.packageManager
    val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: error("下载内容不是有效的安装包")
    val installed = pm.getPackageInfo(context.packageName, flags)
    // long: 加速站点只能改变传输路线；即使元数据被替换，也不能安装其他应用或不同签名的程序。
    require(archive.packageName == context.packageName) { "安装包与当前应用不匹配，请使用正式版检查更新" }
    require(archive.versionName == release.version && archive.code() > installed.code()) { "安装包版本不符合更新信息" }
    require(archive.signers() == installed.signers() && archive.signers().isNotEmpty()) { "安装包签名与当前应用不一致" }
}

private fun PackageInfo.code(): Long = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
private fun PackageInfo.signers(): Set<String> = (if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures)
    .orEmpty().map { signature -> MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
