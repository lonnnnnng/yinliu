package com.lonnnnnng.musicplayer.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

internal const val UpdateRepository = "https://github.com/lonnnnnng/yinliu"
internal const val LatestReleaseApi = "https://api.github.com/repos/lonnnnnng/yinliu/releases/latest"
internal const val LatestUpdateManifest = "$UpdateRepository/releases/latest/download/update.json"

@Serializable
data class AppRelease(
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String? = null,
    val size: Long = 0,
    val sha256: String? = null,
)

enum class UpdateRoute(val label: String, val prefix: String) {
    AUTO("自动选择", ""), DIRECT("直连 GitHub", ""),
    PROXY("加速下载", "https://gh-proxy.org/"),
}

internal fun updateCandidates(url: String, route: UpdateRoute): List<String> = when (route) {
    UpdateRoute.DIRECT -> listOf(url)
    UpdateRoute.AUTO -> listOf(url, UpdateRoute.PROXY.prefix + url, "https://ghproxy.net/$url")
    UpdateRoute.PROXY -> listOf(UpdateRoute.PROXY.prefix + url, url, "https://ghproxy.net/$url")
}.distinct()

internal fun versionParts(version: String): List<Long> {
    val normalized = version.removePrefix("v")
    require(Regex("[0-9]+(?:\\.[0-9]+){1,3}").matches(normalized)) { "版本信息无效" }
    return normalized.split('.').map { it.toLongOrNull() ?: error("版本信息无效") }
}

internal fun compareVersions(left: String, right: String): Int {
    val a = versionParts(left)
    val b = versionParts(right)
    for (index in 0 until maxOf(a.size, b.size)) {
        val order = (a.getOrElse(index) { 0 }).compareTo(b.getOrElse(index) { 0 })
        if (order != 0) return order
    }
    return 0
}

internal fun parseAppRelease(text: String, manifest: Boolean = false): AppRelease {
    val root = Json.parseToJsonElement(text).jsonObject
    fun JsonObject.string(key: String) = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
    require(root["draft"]?.jsonPrimitive?.booleanOrNull != true && root["prerelease"]?.jsonPrimitive?.booleanOrNull != true) { "暂未发布正式版本" }
    val version = root.string(if (manifest) "version" else "tag_name").removePrefix("v")
    versionParts(version)
    val expectedName = "yinliu-v$version-release.apk"
    val asset = if (manifest) root else root["assets"]?.jsonArray?.map { it.jsonObject }
        ?.firstOrNull { it.string("name") == expectedName }
    val url = asset?.string(if (manifest) "apkUrl" else "browser_download_url").orEmpty()
    val expectedUrl = "$UpdateRepository/releases/download/v$version/$expectedName"
    val hash = asset?.string(if (manifest) "sha256" else "digest")?.removePrefix("sha256:")
        ?.lowercase()?.takeIf { Regex("[0-9a-f]{64}").matches(it) }
    val size = asset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L
    // long: 只识别本应用固定命名的正式 APK；缺少校验信息时仍展示版本，但让用户去发行页查看。
    return AppRelease(version, root.string(if (manifest) "notes" else "body").take(12_000),
        "$UpdateRepository/releases/tag/v$version",
        apkUrl = url.takeIf { it == expectedUrl && size in 1..MAX_APK_BYTES && hash != null },
        size = size, sha256 = hash)
}

internal const val MAX_APK_BYTES = 150L * 1024 * 1024
