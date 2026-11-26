package com.lonnnnnng.musicplayer.update

import com.lonnnnnng.musicplayer.source.readCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

class AppUpdateClient(
    private val client: OkHttpClient = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS).callTimeout(120, TimeUnit.SECONDS).build(),
    private val apiUrl: String = LatestReleaseApi,
    private val manifestUrl: String = LatestUpdateManifest,
) {
    suspend fun latest(route: UpdateRoute): AppRelease {
        val endpoints = if (route == UpdateRoute.PROXY) {
            updateCandidates(manifestUrl, route).map { it to true } + (apiUrl to false)
        } else listOf(apiUrl to false) + updateCandidates(manifestUrl, route).map { it to true }
        var failure: Exception? = null
        for ((url, manifest) in endpoints.distinct()) {
            try {
                val call = client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build().newCall(request(url))
                val text = call.readCancellable { response ->
                    if (!response.isSuccessful) throw IOException("更新服务暂时不可用（HTTP ${response.code}）")
                    val source = response.body?.source() ?: throw IOException("更新信息为空")
                    source.request(262_145)
                    val bytes = source.readByteArray(source.buffer.size.coerceAtMost(262_145))
                    require(bytes.size <= 262_144) { "更新信息过大" }
                    bytes.toString(Charsets.UTF_8)
                }
                return parseAppRelease(text, manifest)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                failure = error
            }
        }
        throw failure ?: IOException("暂时无法检查更新，请稍后重试")
    }

    suspend fun download(release: AppRelease, directory: File, route: UpdateRoute,
        onProgress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        val rawUrl = requireNotNull(release.apkUrl) { "该版本暂未提供可用安装包" }
        require(release.size in 1..MAX_APK_BYTES && release.sha256?.matches(Regex("[0-9a-f]{64}")) == true) { "安装包校验信息缺失" }
        directory.mkdirs()
        var failure: Exception? = null
        for (url in updateCandidates(rawUrl, route)) {
            currentCoroutineContext().ensureActive()
            val part = File(directory, "${UUID.randomUUID()}.part")
            val call = client.newCall(request(url))
            try {
                call.readCancellable { response ->
                    try {
                        if (!response.isSuccessful) throw IOException("下载失败（HTTP ${response.code}）")
                        val body = response.body ?: throw IOException("安装包内容为空")
                        val declared = body.contentLength()
                        require(declared <= 0 || declared == release.size) { "安装包大小不匹配，请重试" }
                        val digest = MessageDigest.getInstance("SHA-256")
                        var count = 0L
                        var previousPercent = -1
                        body.byteStream().use { input ->
                            part.outputStream().use { output ->
                                val bytes = ByteArray(64 * 1024)
                                while (true) {
                                    if (call.isCanceled()) throw IOException("下载已取消")
                                    val read = input.read(bytes)
                                    if (read < 0) break
                                    count += read
                                    require(count <= release.size) { "安装包大小超出预期" }
                                    output.write(bytes, 0, read)
                                    digest.update(bytes, 0, read)
                                    val percent = (count * 100 / release.size).toInt()
                                    if (percent != previousPercent) { previousPercent = percent; onProgress(count, release.size) }
                                }
                            }
                        }
                        require(count == release.size) { "安装包未下载完整，请重试" }
                        val actual = digest.digest().joinToString("") { "%02x".format(it) }
                        require(actual == release.sha256) { "安装包校验失败，请重新下载" }
                    } finally {
                        if (call.isCanceled()) part.delete()
                    }
                }
                currentCoroutineContext().ensureActive()
                // long: 临时文件按请求隔离，只有下载及哈希完整校验后才交给安装检查，取消不能留下可安装的半包。
                val result = File(directory, "yinliu-${release.version}-${UUID.randomUUID()}.apk")
                check(part.renameTo(result)) { "无法保存安装包" }
                return@withContext result
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                failure = error
            } finally { part.delete() }
        }
        throw failure ?: IOException("下载未完成，请检查网络后重试")
    }

    private fun request(url: String) = Request.Builder().url(url).header("User-Agent", "Yinliu-Android")
        .header("Accept", "application/vnd.github+json, application/octet-stream").build()
}
