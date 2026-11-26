package com.lonnnnnng.musicplayer.source

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class KugouPlaylistParsingTest {
    @Test fun parsesPlaylistWithAndroidRegexAndKeepsMilliseconds() = runBlocking {
        // long: ICU 与 JVM 对字面量括号的规则不同，这条离线真机用例保证 HTML 解析无需在线服务也能回归。
        val body = """
            <script>
              var global = { name: "测试歌单", pic: "https://example.test/cover.jpg" };
              global.data = [{"hash":"FIRST","songname":"歌曲一","duration":245000},
                {"hash":"SECOND","songname":"歌曲二","duration":231000}];
            </script>
        """.trimIndent()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("text/html".toMediaType())).build()
        }.build()
        val result = KugouSourceSdk(client = client).getOnlineListMusic("kg_songlist__12345", 2, 1)
        assertEquals("测试歌单", result.info.title)
        assertEquals("https://example.test/cover.jpg", result.info.artworkUrl)
        assertEquals(2, result.total)
        assertEquals("SECOND", result.list.single().id)
        assertEquals(231000L, result.list.single().durationMs)
    }
}
