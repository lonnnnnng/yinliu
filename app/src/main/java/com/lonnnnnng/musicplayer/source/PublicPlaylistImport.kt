package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.SourceId
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object PublicPlaylistImportParser {
    fun parse(input: String): PublicPlaylistReference {
        val trimmed = input.trim()
        require(trimmed.isNotBlank()) { "歌单链接或 ID 不能为空" }

        parseUrl(trimmed)?.let { return it }
        parseSourcePrefixedId(trimmed)?.let { return it }
        error("无法识别公开歌单链接或 ID")
    }

    private fun parseUrl(input: String): PublicPlaylistReference? {
        val url = listOfNotNull(
            input,
            input.takeUnless { it.startsWith("http://") || it.startsWith("https://") }
                ?.takeIf { it.contains(".") }
                ?.let { "https://$it" },
            input.substringAfter("url=", missingDelimiterValue = "")
                .takeIf { it.isNotBlank() },
        ).firstNotNullOfOrNull { it.toHttpUrlOrNull() } ?: return null
        val host = url.host.lowercase()
        val text = url.toString()

        return when {
            host.contains("music.163.com") -> extractNeteaseId(url, text)
                ?.let { PublicPlaylistReference(SourceId("wy"), it, input) }

            host.contains("y.qq.com") || host.contains("i.y.qq.com") || host.contains("c.y.qq.com") -> {
                extractTencentId(url, text)
                    ?.let { PublicPlaylistReference(SourceId("tx"), it, input) }
            }

            host.contains("kuwo.cn") -> extractKuwoId(url, text)
                ?.let { PublicPlaylistReference(SourceId("kw"), it, input) }

            host.contains("kugou.com") -> extractKugouId(url, text)
                ?.let { PublicPlaylistReference(SourceId("kg"), it, input) }

            host.contains("migu.cn") -> extractMiguId(url, text)
                ?.let { PublicPlaylistReference(SourceId("mg"), it, input) }

            else -> null
        }
    }

    private fun parseSourcePrefixedId(input: String): PublicPlaylistReference? {
        val match = Regex("""^(kw|tx|wy|kg|mg)[:：\s]+(.+)$""", RegexOption.IGNORE_CASE).find(input)
            ?: return null
        val source = match.groupValues[1].lowercase()
        val providerId = when (source) {
            "kg" -> firstKugouId(match.groupValues[2])
            else -> firstNumericId(match.groupValues[2])
        } ?: error("无法识别 ${source.uppercase()} 公开歌单 ID")
        return PublicPlaylistReference(SourceId(source), providerId, input)
    }

    private fun extractNeteaseId(url: okhttp3.HttpUrl, text: String): String? {
        return url.queryParameter("id")
            ?: firstRegexGroup(text, """(?:playlist/|playlist\?id=|[?&]id=)(\d+)""")
            ?: firstNumericId(url.fragment.orEmpty())
    }

    private fun extractTencentId(url: okhttp3.HttpUrl, text: String): String? {
        return url.queryParameter("id")
            ?: url.queryParameter("disstid")
            ?: firstRegexGroup(text, """(?:taoge/|playlist/)(\d+)""")
            ?: firstRegexGroup(text, """[?&](?:id|disstid)=([^&#]+)""")
    }

    private fun extractKuwoId(url: okhttp3.HttpUrl, text: String): String? {
        return url.queryParameter("pid")
            ?: url.queryParameter("playlistId")
            ?: firstRegexGroup(text, """(?:playlist_detail/|play_detail/|playlist/)(\d+)""")
            ?: firstRegexGroup(text, """[?&](?:pid|playlistId)=([^&#]+)""")
    }

    private fun extractKugouId(url: okhttp3.HttpUrl, text: String): String? {
        return url.queryParameter("specialid")
            ?: url.queryParameter("id")
            ?: url.queryParameter("src_cid")?.let(::normalizeKugouGcid)
            ?: firstRegexGroup(text, """(?:songlist/)(gcid_[A-Za-z0-9]+)""")
            ?: firstRegexGroup(text, """(?:plist/list/|playlist/|special/single/)(\d+)""")
            ?: firstRegexGroup(text, """[?&](?:specialid|id)=([^&#]+)""")
    }

    private fun extractMiguId(url: okhttp3.HttpUrl, text: String): String? {
        return url.queryParameter("playlistId")
            ?: url.queryParameter("playListId")
            ?: url.queryParameter("id")
            ?: firstRegexGroup(text, """(?:playlist/|musiclist/|songlist/)(\d+)""")
            ?: firstRegexGroup(text, """[?&](?:playlistId|playListId|id)=([^&#]+)""")
    }

    private fun firstNumericId(value: String): String? {
        return Regex("""\d{4,}""").find(value)?.value
    }

    private fun firstKugouId(value: String): String? {
        return firstRegexGroup(value, """(gcid_[A-Za-z0-9]+)""")
            ?: firstNumericId(value)
    }

    private fun normalizeKugouGcid(value: String): String? {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return null
        return if (trimmed.startsWith("gcid_", ignoreCase = true)) {
            trimmed
        } else {
            "gcid_$trimmed"
        }
    }

    private fun firstRegexGroup(value: String, pattern: String): String? {
        return Regex(pattern, RegexOption.IGNORE_CASE)
            .find(value)
            ?.groupValues
            ?.getOrNull(1)
            ?.takeIf { it.isNotBlank() }
    }
}

data class PublicPlaylistReference(
    val source: SourceId,
    val providerId: String,
    val rawInput: String,
)
