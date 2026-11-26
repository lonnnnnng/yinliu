package com.lonnnnnng.musicplayer.source

import org.junit.Assert.assertEquals
import org.junit.Test

class PublicPlaylistImportParserTest {
    @Test
    fun parsesNeteasePlaylistUrl() {
        val reference = PublicPlaylistImportParser.parse(
            "https://music.163.com/#/playlist?id=3389763669",
        )

        assertEquals("wy", reference.source.value)
        assertEquals("3389763669", reference.providerId)
    }

    @Test
    fun parsesNeteaseMobilePlaylistUrl() {
        val reference = PublicPlaylistImportParser.parse(
            "https://music.163.com/m/playlist?id=480104248&creatorId=122691375",
        )

        assertEquals("wy", reference.source.value)
        assertEquals("480104248", reference.providerId)
    }

    @Test
    fun parsesTencentPlaylistUrl() {
        val reference = PublicPlaylistImportParser.parse(
            "https://y.qq.com/n/ryqq/playlist/1483145148",
        )

        assertEquals("tx", reference.source.value)
        assertEquals("1483145148", reference.providerId)
    }

    @Test
    fun parsesKuwoPlaylistUrl() {
        val reference = PublicPlaylistImportParser.parse(
            "https://www.kuwo.cn/playlist_detail/2886046289",
        )

        assertEquals("kw", reference.source.value)
        assertEquals("2886046289", reference.providerId)
    }

    @Test
    fun parsesKuwoMobilePlaylistUrl() {
        val reference = PublicPlaylistImportParser.parse(
            "https://m.kuwo.cn/newh5app/playlist_detail/3707168357?t=plantform&from=ar",
        )

        assertEquals("kw", reference.source.value)
        assertEquals("3707168357", reference.providerId)
    }

    @Test
    fun parsesKugouPlaylistUrl() {
        val reference = PublicPlaylistImportParser.parse(
            "https://m.kugou.com/plist/list/8304355",
        )

        assertEquals("kg", reference.source.value)
        assertEquals("8304355", reference.providerId)
    }

    @Test
    fun parsesKugouGcidSongListUrl() {
        val reference = PublicPlaylistImportParser.parse(
            "https://m.kugou.com/songlist/gcid_3z16s6ta1z6z0d7/?src_cid=3z16s6ta1z6z0d7&uid=2195707501&chl=wechat",
        )

        assertEquals("kg", reference.source.value)
        assertEquals("gcid_3z16s6ta1z6z0d7", reference.providerId)
    }

    @Test
    fun parsesKugouSourcePrefixedGcid() {
        val reference = PublicPlaylistImportParser.parse("kg:gcid_3z16s6ta1z6z0d7")

        assertEquals("kg", reference.source.value)
        assertEquals("gcid_3z16s6ta1z6z0d7", reference.providerId)
    }

    @Test
    fun parsesMiguPlaylistUrl() {
        val reference = PublicPlaylistImportParser.parse(
            "https://music.migu.cn/v5/playlist/233754996",
        )

        assertEquals("mg", reference.source.value)
        assertEquals("233754996", reference.providerId)
    }

    @Test
    fun parsesSourcePrefixedId() {
        val reference = PublicPlaylistImportParser.parse("mg:233754996")

        assertEquals("mg", reference.source.value)
        assertEquals("233754996", reference.providerId)
    }

    @Test
    fun rejectsAmbiguousBareNumericId() {
        val error = runCatching {
            PublicPlaylistImportParser.parse("1483145148")
        }.exceptionOrNull()

        assertEquals("无法识别公开歌单链接或 ID", error?.message)
    }
}
