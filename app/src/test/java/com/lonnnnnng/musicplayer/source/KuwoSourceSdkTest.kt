package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.Quality
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KuwoSourceSdkTest {
    @Test
    fun buildsAndDecodesWbdParams() {
        val encrypted = KuwoWbdCrypto.buildParams(
            data = """{"id":"16","pn":1,"rn":30}""",
            time = 1_700_000_000_000,
        )

        assertEquals("y67sprxhhpws", encrypted.appId)
        assertEquals(1_700_000_000_000, encrypted.time)
        assertTrue(encrypted.data.isNotBlank())
        assertTrue(encrypted.sign.matches(Regex("[0-9A-F]{32}")))
        assertEquals("""{"id":"16","pn":1,"rn":30}""", KuwoWbdCrypto.decodeData(encrypted.data))
    }

    @Test
    fun searchesAndMapsKuwoResultToMusicItems() = runTest {
        val requestedUrls = mutableListOf<String>()
        val sdk = KuwoSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url.toString()
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(kuwoSearchJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://search.example.test/r.s",
        )

        val result = sdk.searchMusic("hello world", page = 2, limit = 10)

        assertEquals("kw", result.source.value)
        assertEquals(2, result.page)
        assertEquals(10, result.limit)
        assertEquals(38, result.total)
        assertEquals(4, result.allPage)
        assertEquals(1, result.list.size)
        val music = result.list.single()
        assertEquals("12345", music.id)
        assertEquals("kw", music.source.value)
        assertEquals("Song & Name", music.name)
        assertEquals(listOf("Singer A", "Singer B"), music.singers)
        assertEquals("Album", music.albumName)
        assertEquals(215000L, music.durationMs)
        assertEquals("https://img1.kuwo.cn/star/albumcover/1.jpg", music.artworkUrl)
        assertEquals("12345", music.sourceExtra["songmid"])
        assertEquals("ALB1", music.sourceExtra["albumId"])
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC), music.qualities)
        assertTrue(requestedUrls.single().contains("all=hello%20world"))
        assertTrue(requestedUrls.single().contains("pn=1"))
    }

    @Test
    fun exposesKuwoLeaderboards() = runTest {
        val sdk = KuwoSourceSdk()

        val leaderboards = sdk.getOnlineLists(OnlineListType.LEADERBOARD)

        assertTrue(sdk.supportsOnlineList(OnlineListType.LEADERBOARD))
        assertEquals("kw__93", leaderboards.first().id)
        assertEquals("飙升榜", leaderboards.first().title)
        assertEquals("93", leaderboards.first().providerId)
        assertTrue(leaderboards.any { it.id == "kw__16" && it.title == "热歌榜" })
    }

    @Test
    fun loadsAndMapsKuwoSongLists() = runTest {
        val requestedUrls = mutableListOf<String>()
        val sdk = KuwoSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url.toString()
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(kuwoSongListsJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            songListEndpoint = "https://wapi.example.test/api/pc/classify/playlist/getRcmPlayList",
        )

        val lists = sdk.getOnlineLists(OnlineListType.SONG_LIST)

        assertTrue(sdk.supportsOnlineList(OnlineListType.SONG_LIST))
        assertEquals(1, lists.size)
        val songList = lists.single()
        assertEquals("kw_songlist__digest-8__2886046289", songList.id)
        assertEquals(OnlineListType.SONG_LIST, songList.type)
        assertEquals("夏日歌单", songList.title)
        assertEquals("digest-8__2886046289", songList.providerId)
        assertEquals("Kuwo Editor / 42 songs / 清爽一整天", songList.description)
        assertEquals("https://img.example.test/cover.jpg", songList.artworkUrl)

        val requestUrl = requestedUrls.single()
        assertTrue(requestUrl.startsWith("https://wapi.example.test/api/pc/classify/playlist/getRcmPlayList?"))
        assertTrue(requestUrl.contains("pn=1"))
        assertTrue(requestUrl.contains("rn=36"))
        assertTrue(requestUrl.contains("order=hot"))
    }

    @Test
    fun loadsAndMapsKuwoLeaderboardMusic() = runTest {
        val requestedUrls = mutableListOf<String>()
        val sdk = KuwoSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url.toString()
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(kuwoLeaderboardJson.toResponseBody("text/plain".toMediaType()))
                        .build()
                }
                .build(),
            leaderboardEndpoint = "https://wbd.example.test/api/bd/bang/bang_info",
            leaderboardResponseDecoder = { it },
            timeProvider = { 1_700_000_000_000 },
        )

        val result = sdk.getOnlineListMusic("kw__16", page = 2, limit = 30)

        assertEquals("kw__16", result.info.id)
        assertEquals("热歌榜", result.info.title)
        assertEquals("kw", result.source.value)
        assertEquals(2, result.page)
        assertEquals(30, result.limit)
        assertEquals(75, result.total)
        assertEquals(3, result.allPage)
        assertEquals(1, result.list.size)

        val requestUrl = requestedUrls.single()
        assertTrue(requestUrl.startsWith("https://wbd.example.test/api/bd/bang/bang_info?"))
        assertTrue(requestUrl.contains("time=1700000000000"))
        assertTrue(requestUrl.contains("appId=y67sprxhhpws"))
        assertTrue(requestUrl.contains("sign="))

        val decodedRequest = KuwoWbdCrypto.decodeData(
            requestUrl.substringAfter("data=").substringBefore("&"),
        )
        val requestBody = Json.parseToJsonElement(decodedRequest).jsonObject
        assertEquals("16", requestBody.getValue("id").jsonPrimitive.content)
        assertEquals("1", requestBody.getValue("pn").jsonPrimitive.content)
        assertEquals("30", requestBody.getValue("rn").jsonPrimitive.content)

        val music = result.list.single()
        assertEquals("12345", music.id)
        assertEquals("Leaderboard Song", music.name)
        assertEquals(listOf("Singer A", "Singer B"), music.singers)
        assertEquals("Leaderboard Album", music.albumName)
        assertEquals(180000L, music.durationMs)
        assertEquals("https://img1.kuwo.cn/star/albumcover/leader.jpg", music.artworkUrl)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC_24BIT), music.qualities)
        assertEquals("12345", music.sourceExtra["songmid"])
        assertEquals("ALB2", music.sourceExtra["albumId"])
    }

    @Test
    fun loadsAndMapsKuwoSongListMusic() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = KuwoSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(kuwoSongListDetailJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            songListDetailEndpoint = "https://npl.example.test/pl.svc",
        )

        val result = sdk.getOnlineListMusic("kw_songlist__digest-8__2886046289", page = 2, limit = 30)

        assertEquals("kw_songlist__digest-8__2886046289", result.info.id)
        assertEquals(OnlineListType.SONG_LIST, result.info.type)
        assertEquals("夏日歌单", result.info.title)
        assertEquals("digest-8__2886046289", result.info.providerId)
        assertEquals("清爽一整天", result.info.description)
        assertEquals("https://img.example.test/cover.jpg", result.info.artworkUrl)
        assertEquals("kw", result.source.value)
        assertEquals(2, result.page)
        assertEquals(30, result.limit)
        assertEquals(55, result.total)
        assertEquals(2, result.allPage)
        assertEquals(1, result.list.size)

        val requestUrl = requestedUrls.single()
        assertEquals("getlistinfo", requestUrl.queryParameter("op"))
        assertEquals("2886046289", requestUrl.queryParameter("pid"))
        assertEquals("1", requestUrl.queryParameter("pn"))
        assertEquals("30", requestUrl.queryParameter("rn"))
        assertEquals("utf8", requestUrl.queryParameter("encode"))

        val music = result.list.single()
        assertEquals("98765", music.id)
        assertEquals("Song & List", music.name)
        assertEquals(listOf("Singer A", "Singer B"), music.singers)
        assertEquals("List Album", music.albumName)
        assertEquals(201000L, music.durationMs)
        assertEquals("https://img1.kuwo.cn/albumcover/list.jpg", music.artworkUrl)
        assertEquals(setOf(Quality.K320), music.qualities)
        assertEquals("98765", music.sourceExtra["songmid"])
        assertEquals("ALB3", music.sourceExtra["albumId"])
    }

    private val kuwoSearchJson = """
        {
          "TOTAL": "38",
          "SHOW": "1",
          "abslist": [
            {
              "MUSICRID": "MUSIC_12345",
              "SONGNAME": "Song &amp; Name",
              "ARTIST": "Singer A&Singer B",
              "ALBUM": "Album",
              "ALBUMID": "ALB1",
              "DURATION": "215",
              "web_albumpic": "albumcover/1.jpg",
              "N_MINFO": "level:ff,bitrate:128,format:mp3,size:3.1M;level:p,bitrate:320,format:mp3,size:8.1M;level:p,bitrate:2000,format:flac,size:25M"
            }
          ]
        }
    """.trimIndent()

    private val kuwoSongListsJson = """
        {
          "code": 200,
          "data": {
            "data": [
              {
                "id": "2886046289",
                "digest": "8",
                "name": "夏日歌单",
                "desc": "清爽一整天",
                "uname": "Kuwo Editor",
                "total": "42",
                "img": "https://img.example.test/cover.jpg"
              }
            ]
          }
        }
    """.trimIndent()

    private val kuwoLeaderboardJson = """
        {
          "code": 200,
          "data": {
            "total": "75",
            "musiclist": [
              {
                "id": "12345",
                "name": "Leaderboard Song",
                "artist": "Singer A&Singer B",
                "album": "Leaderboard Album",
                "albumid": "ALB2",
                "duration": "180",
                "pic": "albumcover/leader.jpg",
                "n_minfo": "level:ff,bitrate:128,format:mp3,size:3.1M;level:p,bitrate:320,format:mp3,size:8.1M;level:hires,bitrate:4000,format:flac,size:80M"
              }
            ]
          }
        }
    """.trimIndent()

    private val kuwoSongListDetailJson = """
        {
          "result": "ok",
          "title": "夏日歌单",
          "info": "清爽一整天",
          "pic": "//img.example.test/cover.jpg",
          "total": "55",
          "musiclist": [
            {
              "rid": "98765",
              "name": "Song &amp; List",
              "artist": "Singer A/Singer B",
              "album": "List Album",
              "albumid": "ALB3",
              "duration": "201",
              "pic": "/albumcover/list.jpg",
              "n_minfo": "level:p,bitrate:320,format:mp3,size:8.1M"
            }
          ]
        }
    """.trimIndent()
}
