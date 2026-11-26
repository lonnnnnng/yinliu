package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TencentSourceSdkTest {
    @Test
    fun signsRequestBodyLikeLxTxMusicSdk() {
        assertEquals(
            "zzcf8e26805gyafigxmxjehoe02mvsjjgtwzw6f1a05f9",
            TencentSourceSdk.zzcSign("{}"),
        )
    }

    @Test
    fun searchesAndMapsTencentResultToMusicItems() = runTest {
        val requestedUrls = mutableListOf<String>()
        val requestedBodies = mutableListOf<String>()
        val sdk = TencentSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url.toString()
                    val buffer = Buffer()
                    request.body?.writeTo(buffer)
                    requestedBodies += buffer.readUtf8()
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(tencentSearchJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://u.example.test/cgi-bin/musics.fcg",
            searchIdProvider = { "fixed-search-id" },
        )

        val result = sdk.searchMusic("hello world", page = 2, limit = 10)

        assertEquals("tx", result.source.value)
        assertEquals(2, result.page)
        assertEquals(10, result.limit)
        assertEquals(38, result.total)
        assertEquals(4, result.allPage)
        assertEquals(1, result.list.size)
        assertTrue(requestedUrls.single().startsWith("https://u.example.test/cgi-bin/musics.fcg?sign=zzc"))

        val requestBody = Json.parseToJsonElement(requestedBodies.single()).jsonObject
        val req = requestBody.getValue("req").jsonObject
        assertEquals("music.search.SearchCgiService", req.getValue("module").jsonPrimitive.content)
        assertEquals("DoSearchForQQMusicMobile", req.getValue("method").jsonPrimitive.content)
        val param = req.getValue("param").jsonObject
        assertEquals("hello world", param.getValue("query").jsonPrimitive.content)
        assertEquals("fixed-search-id", param.getValue("searchid").jsonPrimitive.content)

        val music = result.list.single()
        assertEquals("001TXMID", music.id)
        assertEquals("tx", music.source.value)
        assertEquals("Tencent Song", music.name)
        assertEquals(listOf("Singer A", "Singer B"), music.singers)
        assertEquals("Tencent Album", music.albumName)
        assertEquals(215000L, music.durationMs)
        assertEquals("https://y.gtimg.cn/music/photo_new/T002R500x500M000003ALBUM.jpg", music.artworkUrl)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC, Quality.FLAC_24BIT), music.qualities)
        assertEquals("001TXMID", music.sourceExtra["songmid"])
        assertEquals("003MEDIA", music.sourceExtra["strMediaMid"])
        assertEquals("003ALBUM", music.sourceExtra["albumMid"])
        assertEquals("003ALBUM", music.sourceExtra["albumId"])
        assertEquals("98765", music.sourceExtra["songId"])
    }

    @Test
    fun exposesTencentLeaderboards() = runTest {
        val requestedBodies = mutableListOf<String>()
        val sdk = TencentSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    val buffer = Buffer()
                    request.body?.writeTo(buffer)
                    requestedBodies += buffer.readUtf8()
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(tencentLeaderboardsJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://u.example.test/cgi-bin/musics.fcg",
        )

        val leaderboards = sdk.getOnlineLists(OnlineListType.LEADERBOARD)

        assertTrue(sdk.supportsOnlineList(OnlineListType.LEADERBOARD))
        assertTrue(sdk.supportsOnlineList(OnlineListType.SONG_LIST))
        assertEquals(2, leaderboards.size)
        val first = leaderboards.first()
        assertEquals("tx__135", first.id)
        assertEquals("tx", first.source.value)
        assertEquals(OnlineListType.LEADERBOARD, first.type)
        assertEquals("巅峰潮流榜", first.title)
        assertEquals("135", first.providerId)
        assertEquals("巅峰榜 / 300 songs", first.description)
        assertEquals("https://img.example.test/top135.jpg", first.artworkUrl)

        val requestBody = Json.parseToJsonElement(requestedBodies.single()).jsonObject
        val topList = requestBody.getValue("topList").jsonObject
        assertEquals("musicToplist.ToplistInfoServer", topList.getValue("module").jsonPrimitive.content)
        assertEquals("GetAll", topList.getValue("method").jsonPrimitive.content)
    }

    @Test
    fun exposesTencentSongLists() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = TencentSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(tencentSongListsJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://u.example.test/cgi-bin/musics.fcg",
            songListEndpoint = "https://c.example.test/splcloud/fcgi-bin/fcg_get_diss_by_tag.fcg",
        )

        val songLists = sdk.getOnlineLists(OnlineListType.SONG_LIST)

        assertEquals(2, songLists.size)
        val first = songLists.first()
        assertEquals("tx_songlist__7707261125", first.id)
        assertEquals("tx", first.source.value)
        assertEquals(OnlineListType.SONG_LIST, first.type)
        assertEquals("甜度爆表 | 旋律说唱狙击少女心", first.title)
        assertEquals("7707261125", first.providerId)
        assertEquals("我想要两颗西柚 / 853.6万 plays", first.description)
        assertEquals("https://qpic.y.qq.com/music_cover/cover/300?n=1", first.artworkUrl)

        val requestUrl = requestedUrls.single()
        assertEquals("10000000", requestUrl.queryParameter("categoryId"))
        assertEquals("5", requestUrl.queryParameter("sortId"))
        assertEquals("0", requestUrl.queryParameter("sin"))
        assertEquals("29", requestUrl.queryParameter("ein"))
    }

    @Test
    fun loadsAndMapsTencentLeaderboardMusic() = runTest {
        val requestedBodies = mutableListOf<String>()
        val sdk = TencentSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    val buffer = Buffer()
                    request.body?.writeTo(buffer)
                    val requestBody = buffer.readUtf8()
                    requestedBodies += requestBody
                    val root = Json.parseToJsonElement(requestBody).jsonObject
                    val responseJson = when {
                        root["detail"]?.jsonObject?.get("method")?.jsonPrimitive?.content == "GetDetail" ->
                            tencentLeaderboardDetailJson
                        root["detail"]?.jsonObject?.get("method")?.jsonPrimitive?.content == "GetTrackInfo" ->
                            tencentTrackInfoJson
                        else -> error("Unexpected Tencent request body: $requestBody")
                    }
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(responseJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://u.example.test/cgi-bin/musics.fcg",
        )

        val result = sdk.getOnlineListMusic("tx__135", page = 2, limit = 10)

        assertEquals("tx__135", result.info.id)
        assertEquals("巅峰潮流榜", result.info.title)
        assertEquals("每日更新 / 300 songs / 当前周期", result.info.description)
        assertEquals("https://img.example.test/top135-detail.jpg", result.info.artworkUrl)
        assertEquals("tx", result.source.value)
        assertEquals(2, result.page)
        assertEquals(10, result.limit)
        assertEquals(300, result.total)
        assertEquals(30, result.allPage)
        assertEquals(1, result.list.size)

        val detailRequest = Json.parseToJsonElement(requestedBodies[0]).jsonObject
            .getValue("detail")
            .jsonObject
        assertEquals("musicToplist.ToplistInfoServer", detailRequest.getValue("module").jsonPrimitive.content)
        assertEquals("GetDetail", detailRequest.getValue("method").jsonPrimitive.content)
        val detailParam = detailRequest.getValue("param").jsonObject
        assertEquals("135", detailParam.getValue("topId").jsonPrimitive.content)
        assertEquals("10", detailParam.getValue("offset").jsonPrimitive.content)
        assertEquals("10", detailParam.getValue("num").jsonPrimitive.content)

        val trackRequest = Json.parseToJsonElement(requestedBodies[1]).jsonObject
            .getValue("detail")
            .jsonObject
        assertEquals("music.trackInfo.UniformRuleCtrl", trackRequest.getValue("module").jsonPrimitive.content)
        assertEquals("GetTrackInfo", trackRequest.getValue("method").jsonPrimitive.content)
        val trackParam = trackRequest.getValue("param").jsonObject
        assertEquals("[670876266,111]", trackParam.getValue("ids").toString())
        assertEquals("[0,0]", trackParam.getValue("types").toString())

        val music = result.list.single()
        assertEquals("003xi4dG0HPhN3", music.id)
        assertEquals("tx", music.source.value)
        assertEquals("宇宙游乐场", music.name)
        assertEquals(listOf("梓渝"), music.singers)
        assertEquals("宇宙游乐场", music.albumName)
        assertEquals(172000L, music.durationMs)
        assertEquals("https://y.gtimg.cn/music/photo_new/T002R500x500M000001YF9mT23fsBQ_1.jpg", music.artworkUrl)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC), music.qualities)
        assertEquals("003xi4dG0HPhN3", music.sourceExtra["songmid"])
        assertEquals("003xi4dG0HPhN3", music.sourceExtra["strMediaMid"])
        assertEquals("001YF9mT23fsBQ", music.sourceExtra["albumMid"])
        assertEquals("001YF9mT23fsBQ", music.sourceExtra["albumId"])
        assertEquals("001YF9mT23fsBQ_1", music.sourceExtra["albumPmid"])
        assertEquals("670876266", music.sourceExtra["songId"])
    }

    @Test
    fun loadsAndDecodesTencentLyric() = runTest {
        val requestedBodies = mutableListOf<String>()
        val sdk = TencentSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    val buffer = Buffer()
                    request.body?.writeTo(buffer)
                    requestedBodies += buffer.readUtf8()
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(tencentLyricJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://u.example.test/cgi-bin/musics.fcg",
        )

        val music = tencentMusic()
        val lyric = sdk.getLyric(music)

        assertTrue(sdk.supportsLyric(music))
        assertEquals("[00:00.18]宇宙游乐场\n[00:00.88]词：林一棵", lyric)
        val requestBody = Json.parseToJsonElement(requestedBodies.single()).jsonObject
        val lyricRequest = requestBody.getValue("lyric").jsonObject
        assertEquals("music.musichallSong.PlayLyricInfo", lyricRequest.getValue("module").jsonPrimitive.content)
        assertEquals("GetPlayLyricInfo", lyricRequest.getValue("method").jsonPrimitive.content)
        val param = lyricRequest.getValue("param").jsonObject
        assertEquals("003xi4dG0HPhN3", param.getValue("songMID").jsonPrimitive.content)
    }

    @Test
    fun returnsNullForEmptyTencentLyric() = runTest {
        val sdk = TencentSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(tencentEmptyLyricJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://u.example.test/cgi-bin/musics.fcg",
        )

        assertEquals(null, sdk.getLyric(tencentMusic()))
    }

    @Test
    fun importsTencentPublicPlaylistMusic() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = TencentSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(tencentPlaylistJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://u.example.test/cgi-bin/musics.fcg",
            playlistDetailEndpoint = "https://c.example.test/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg",
        )

        val result = sdk.getPublicPlaylistMusic("1483145148", page = 2, limit = 1)

        assertTrue(sdk.supportsPublicPlaylistImport())
        assertEquals("tx_songlist__1483145148", result.info.id)
        assertEquals(OnlineListType.SONG_LIST, result.info.type)
        assertEquals("记忆辗转成歌", result.info.title)
        assertEquals("1483145148", result.info.providerId)
        assertEquals("尐尐 / 40 songs / 最爱听的歌", result.info.description)
        assertEquals("https://qpic.example.test/cover.jpg", result.info.artworkUrl)
        assertEquals(2, result.page)
        assertEquals(1, result.limit)
        assertEquals(40, result.total)
        assertEquals(40, result.allPage)

        val music = result.list.single()
        assertEquals("0005zEwU3rHd4u", music.id)
        assertEquals("tx", music.source.value)
        assertEquals("不爱了也是一种爱", music.name)
        assertEquals(listOf("周蕙"), music.singers)
        assertEquals("自己的房间", music.albumName)
        assertEquals(248000L, music.durationMs)
        assertEquals("https://y.gtimg.cn/music/photo_new/T002R500x500M000004LvzLG2x4m5h.jpg", music.artworkUrl)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC), music.qualities)
        assertEquals("0005zEwU3rHd4u", music.sourceExtra["songmid"])
        assertEquals("004CqsmE45F7Iz", music.sourceExtra["strMediaMid"])
        assertEquals("004LvzLG2x4m5h", music.sourceExtra["albumMid"])
        assertEquals("1003842", music.sourceExtra["songId"])

        val requestUrl = requestedUrls.single()
        assertEquals("1483145148", requestUrl.queryParameter("disstid"))
        assertEquals("1", requestUrl.queryParameter("song_begin"))
        assertEquals("1", requestUrl.queryParameter("song_num"))
    }

    @Test
    fun loadsTencentSongListMusicThroughOnlineListApi() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = TencentSourceSdk(
            client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requestedUrls += request.url
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(tencentPlaylistJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
            searchEndpoint = "https://u.example.test/cgi-bin/musics.fcg",
            playlistDetailEndpoint = "https://c.example.test/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg",
        )

        val result = sdk.getOnlineListMusic("tx_songlist__1483145148", page = 1, limit = 30)

        assertEquals("tx_songlist__1483145148", result.info.id)
        assertEquals(OnlineListType.SONG_LIST, result.info.type)
        assertEquals("不爱了也是一种爱", result.list.single().name)
        assertEquals("1483145148", requestedUrls.single().queryParameter("disstid"))
    }

    @Test
    fun fallsBackForPublicPlaylistPrivacyErrorAndKeepsPageAndMediaMetadata() = runTest {
        val requests = mutableListOf<okhttp3.Request>()
        val sdk = TencentSourceSdk(
            client = playlistFallbackClient(requests) { param ->
                val index = param.getValue("song_begin").jsonPrimitive.content.toInt()
                """{"code":0,"req_1":{"code":0,"data":{"code":0,"subcode":0,"total_song_num":2,
                    "dirinfo":{"title":"公开歌单","host_nick":"作者","desc":"简介","picurl":"https://example.test/cover.jpg"},
                    "songlist":[{"id":$index,"mid":"MID$index","title":"歌曲$index","interval":245,
                      "singer":[{"name":"歌手"}],"album":{"mid":"ALBUM","name":"专辑"},
                      "file":{"media_mid":"MEDIA$index","size_128mp3":100,"size_320mp3":200,"size_flac":300}}]}}}"""
            },
            playlistDetailEndpoint = "https://example.test/legacy",
            playlistFallbackEndpoint = "https://example.test/modern",
        )
        val first = sdk.getOnlineListMusic("tx_songlist__7707261125", 1, 1)
        val second = sdk.getOnlineListMusic("tx_songlist__7707261125", 2, 1)
        assertEquals("MID0", first.list.single().id)
        assertEquals("MID1", second.list.single().id)
        assertEquals(2, second.page)
        assertEquals(2, second.total)
        assertEquals(2, second.allPage)
        assertEquals("tx_songlist__7707261125", second.info.id)
        assertEquals("公开歌单", second.info.title)
        assertEquals("MEDIA1", second.list.single().sourceExtra["strMediaMid"])
        assertEquals("专辑", second.list.single().albumName)
        assertEquals(245000L, second.list.single().durationMs)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC), second.list.single().qualities)
        assertEquals(listOf("GET", "POST", "GET", "POST"), requests.map { it.method })
        assertEquals("https://y.qq.com", requests.last().header("Origin"))
        val param = Json.parseToJsonElement(Buffer().also { requests.last().body!!.writeTo(it) }.readUtf8())
            .jsonObject.getValue("req_1").jsonObject.getValue("param").jsonObject
        assertEquals("7707261125", param.getValue("disstid").jsonPrimitive.content)
        assertEquals("1", param.getValue("song_begin").jsonPrimitive.content)
        assertEquals("1", param.getValue("song_num").jsonPrimitive.content)
    }

    @Test
    fun rejectsFallbackBusinessFailureAndMissingSongListInsteadOfReportingEmptySuccess() = runTest {
        for (body in listOf(
            """{"code":0,"req_1":{"code":1000}}""",
            """{"code":0,"req_1":{"code":0,"data":{"dirinfo":{"title":"歌单"}}}}""",
            """{"code":0,"req_1":{"code":0,"data":{"subcode":4000,"msg":"unavailable"}}}""",
        )) {
            val sdk = TencentSourceSdk(
                client = playlistFallbackClient(mutableListOf()) { body },
                playlistDetailEndpoint = "https://example.test/legacy",
                playlistFallbackEndpoint = "https://example.test/modern",
            )
            val error = runCatching { sdk.getOnlineListMusic("tx_songlist__12345", 1, 30) }.exceptionOrNull()
            assertTrue("Unusable playlist response must fail", error != null)
        }
    }

    private fun playlistFallbackClient(
        requests: MutableList<okhttp3.Request>,
        fallbackBody: (kotlinx.serialization.json.JsonObject) -> String,
    ): OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        requests += request
        val body = if (request.method == "GET") {
            """{"code":0,"subcode":4000,"msg":"check privacy error!"}"""
        } else {
            val payload = Json.parseToJsonElement(Buffer().also { request.body!!.writeTo(it) }.readUtf8()).jsonObject
            val operation = payload.getValue("req_1").jsonObject
            assertEquals("uniform_get_Dissinfo", operation.getValue("method").jsonPrimitive.content)
            fallbackBody(operation.getValue("param").jsonObject)
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()

    private val tencentSearchJson = """
        {
          "code": 0,
          "req": {
            "code": 0,
            "data": {
              "body": {
                "item_song": [
                  {
                    "id": 98765,
                    "mid": "001TXMID",
                    "title": "Tencent Song",
                    "interval": 215,
                    "singer": [
                      { "name": "Singer A", "mid": "001SINGER" },
                      { "name": "Singer B", "mid": "002SINGER" }
                    ],
                    "album": {
                      "name": "Tencent Album",
                      "mid": "003ALBUM"
                    },
                    "file": {
                      "media_mid": "003MEDIA",
                      "size_128mp3": 1000,
                      "size_320mp3": 2000,
                      "size_flac": 3000,
                      "size_hires": 4000
                    }
                  },
                  {
                    "id": 111,
                    "mid": "NO_MEDIA",
                    "title": "Skipped",
                    "file": {
                      "media_mid": ""
                    }
                  }
                ]
              },
              "meta": {
                "estimate_sum": 38
              }
            }
          }
        }
    """.trimIndent()

    private val tencentLeaderboardsJson = """
        {
          "code": 0,
          "topList": {
            "code": 0,
            "data": {
              "group": [
                {
                  "groupName": "巅峰榜",
                  "toplist": [
                    {
                      "topId": 135,
                      "title": "巅峰潮流榜",
                      "totalNum": 300,
                      "headPicUrl": "https://img.example.test/top135.jpg"
                    },
                    {
                      "topId": 4,
                      "title": "流行指数榜",
                      "totalNum": 100,
                      "frontPicUrl": "https://img.example.test/top4.jpg"
                    }
                  ]
                }
              ]
            }
          }
        }
    """.trimIndent()

    private val tencentSongListsJson = """
        {
          "code": 0,
          "subcode": 0,
          "message": "",
          "data": {
            "sum": 11619,
            "list": [
              {
                "dissid": "7707261125",
                "dissname": "甜度爆表 | 旋律说唱狙击少女心",
                "imgurl": "http://qpic.y.qq.com/music_cover/cover/300?n=1",
                "introduction": "",
                "listennum": 8535550,
                "creator": {
                  "name": "我想要两颗西柚"
                }
              },
              {
                "dissid": "7578943835",
                "dissname": "丧系Rap丨渐渐不再期待任何东西",
                "imgurl": "https://qpic.y.qq.com/music_cover/cover2/300?n=1",
                "introduction": "情绪说唱",
                "listennum": 1809840,
                "creator": {
                  "name": "离妄."
                }
              }
            ]
          }
        }
    """.trimIndent()

    private val tencentLeaderboardDetailJson = """
        {
          "code": 0,
          "detail": {
            "code": 0,
            "data": {
              "data": {
                "topId": 135,
                "title": "巅峰潮流榜",
                "titleSub": "每日更新",
                "updateTips": "当前周期",
                "totalNum": 300,
                "headPicUrl": "https://img.example.test/top135-detail.jpg",
                "song": [
                  {
                    "rank": 1,
                    "songId": 670876266,
                    "title": "宇宙游乐场",
                    "singerName": "梓渝"
                  },
                  {
                    "rank": 2,
                    "songId": 111,
                    "title": "Missing Track",
                    "singerName": "Skipped"
                  }
                ]
              }
            }
          }
        }
    """.trimIndent()

    private val tencentTrackInfoJson = """
        {
          "code": 0,
          "detail": {
            "code": 0,
            "data": {
              "tracks": [
                {
                  "id": 670876266,
                  "mid": "003xi4dG0HPhN3",
                  "name": "宇宙游乐场",
                  "interval": 172,
                  "singer": [
                    { "name": "梓渝", "mid": "002Mp50T4HjMya" }
                  ],
                  "album": {
                    "mid": "001YF9mT23fsBQ",
                    "name": "宇宙游乐场",
                    "pmid": "001YF9mT23fsBQ_1"
                  },
                  "file": {
                    "media_mid": "003xi4dG0HPhN3",
                    "size_128mp3": 2767507,
                    "size_320mp3": 6918318,
                    "size_flac": 38901956,
                    "size_hires": 0
                  }
                }
              ]
            }
          }
        }
    """.trimIndent()

    private fun tencentMusic() = MusicItem(
        id = "003xi4dG0HPhN3",
        source = SourceId("tx"),
        name = "宇宙游乐场",
        singers = listOf("梓渝"),
        sourceExtra = mapOf("songmid" to "003xi4dG0HPhN3"),
    )

    private val tencentLyricJson = """
        {
          "code": 0,
          "lyric": {
            "code": 0,
            "data": {
              "lyric": "WzAwOjAwLjE4XeWuh+Wumea4uOS5kOWcugpbMDA6MDAuODhd6K+N77ya5p6X5LiA5qO1"
            }
          }
        }
    """.trimIndent()

    private val tencentEmptyLyricJson = """
        {
          "code": 0,
          "lyric": {
            "code": 0,
            "data": {
              "lyric": ""
            }
          }
        }
    """.trimIndent()

    private val tencentPlaylistJson = """
        {
          "code": 0,
          "subcode": 0,
          "cdlist": [
            {
              "disstid": "1483145148",
              "dissname": "记忆辗转成歌",
              "nickname": "尐尐",
              "desc": "最爱听的歌",
              "logo": "https://qpic.example.test/cover.jpg",
              "total_song_num": 40,
              "songlist": [
                {
                  "albumid": 85366,
                  "albummid": "004LvzLG2x4m5h",
                  "albumname": "自己的房间",
                  "interval": 248,
                  "singer": [
                    { "id": 5116, "mid": "002wKZIw1fcghM", "name": "周蕙" }
                  ],
                  "size128": 3969982,
                  "size320": 9924647,
                  "sizeflac": 26948283,
                  "songid": 1003842,
                  "songmid": "0005zEwU3rHd4u",
                  "songname": "不爱了也是一种爱",
                  "strMediaMid": "004CqsmE45F7Iz"
                }
              ]
            }
          ]
        }
    """.trimIndent()
}
