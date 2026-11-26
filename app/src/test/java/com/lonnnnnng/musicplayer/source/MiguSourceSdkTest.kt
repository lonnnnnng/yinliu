package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.Quality
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiguSourceSdkTest {
    @Test
    fun searchesAndMapsMiguResultToMusicItems() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = MiguSourceSdk(
            client = fixtureClient(requestedUrls) { miguSearchJson },
            searchEndpoint = "https://app.example.test/search_all.do",
        )

        val result = sdk.searchMusic("hello world", page = 2, limit = 10)

        assertEquals("mg", result.source.value)
        assertEquals(2, result.page)
        assertEquals(10, result.limit)
        assertEquals(38, result.total)
        assertEquals(4, result.allPage)

        val requestUrl = requestedUrls.single()
        assertEquals("hello world", requestUrl.queryParameter("text"))
        assertEquals("2", requestUrl.queryParameter("pageNo"))
        assertEquals("10", requestUrl.queryParameter("pageSize"))

        val music = result.list.single()
        assertEquals("COPYRIGHT1", music.id)
        assertEquals("太阳之子", music.name)
        assertEquals(listOf("周杰伦"), music.singers)
        assertEquals("太阳之子", music.albumName)
        assertEquals("https://d.musicapp.migu.cn/data/oss/resource/cover-03.webp", music.artworkUrl)
        assertEquals(setOf(Quality.FLAC), music.qualities)
        assertEquals("COPYRIGHT1", music.sourceExtra["songmid"])
        assertEquals("COPYRIGHT1", music.sourceExtra["copyrightId"])
        assertEquals("CONTENT1", music.sourceExtra["contentId"])
    }

    @Test
    fun loadsAndMapsMiguLeaderboardsAndMusic() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = MiguSourceSdk(
            client = fixtureClient(requestedUrls) { url ->
                if (url.encodedPath.contains("querycontentbyId")) miguRankDetailJson else miguRankListJson
            },
            rankListEndpoint = "https://app.example.test/rank-list/release",
            rankDetailEndpoint = "https://c.example.test/querycontentbyId.do",
        )

        val leaderboards = sdk.getOnlineLists(OnlineListType.LEADERBOARD)
        val result = sdk.getOnlineListMusic("mg__27553319", page = 1, limit = 10)

        assertTrue(sdk.supportsOnlineList(OnlineListType.LEADERBOARD))
        assertEquals("mg__27553319", leaderboards.single().id)
        assertEquals("尖叫新歌榜", leaderboards.single().title)
        assertEquals("27553319", leaderboards.single().providerId)
        assertEquals("https://d.musicapp.migu.cn/data/oss/rank.webp", leaderboards.single().artworkUrl)

        assertEquals("mg__27553319", result.info.id)
        assertEquals("尖叫新歌榜", result.info.title)
        assertEquals("每小时更新 / 50 songs / 榜单介绍", result.info.description)
        assertEquals(50, result.total)
        assertEquals(5, result.allPage)

        val music = result.list.single()
        assertEquals("COPYRIGHT2", music.id)
        assertEquals("玻璃", music.name)
        assertEquals(listOf("Gareth.T"), music.singers)
        assertEquals("玻璃", music.albumName)
        assertEquals(180000L, music.durationMs)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC), music.qualities)
        assertEquals("COPYRIGHT2", music.sourceExtra["copyrightId"])

        val detailUrl = requestedUrls.last()
        assertEquals("27553319", detailUrl.queryParameter("columnId"))
    }

    @Test
    fun loadsAndMapsMiguSongListsAndPublicPlaylist() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = MiguSourceSdk(
            client = fixtureClient(requestedUrls) { url ->
                when {
                    url.encodedPath.contains("search_all") -> miguSongListSearchJson
                    url.encodedPath.contains("playlist/song") -> miguPlaylistSongsJson
                    else -> miguPlaylistMetaJson
                }
            },
            searchEndpoint = "https://app.example.test/search_all.do",
            playlistMetaEndpoint = "https://app.example.test/playlist/v2.0",
            playlistSongEndpoint = "https://app.example.test/playlist/song/v2.0",
        )

        val songLists = sdk.getOnlineLists(OnlineListType.SONG_LIST)
        val result = sdk.getPublicPlaylistMusic("233754996", page = 1, limit = 5)

        assertTrue(sdk.supportsOnlineList(OnlineListType.SONG_LIST))
        assertTrue(sdk.supportsPublicPlaylistImport())
        assertEquals("mg_songlist__233754996", songLists.single().id)
        assertEquals("周杰伦精选100首", songLists.single().title)
        assertEquals("100 songs / 流行, 国语", songLists.single().description)

        assertEquals("mg_songlist__233754996", result.info.id)
        assertEquals("山间啊 / 100 songs / 百听不厌", result.info.description)
        assertEquals("晴天", result.list.single().name)
        assertEquals(listOf("周杰伦"), result.list.single().singers)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC, Quality.FLAC_24BIT), result.list.single().qualities)

        val songUrl = requestedUrls.last()
        assertEquals("233754996", songUrl.queryParameter("playlistId"))
        assertEquals("1", songUrl.queryParameter("pageNo"))
        assertEquals("5", songUrl.queryParameter("pageSize"))
    }

    private fun fixtureClient(
        requestedUrls: MutableList<okhttp3.HttpUrl>,
        responseFor: (okhttp3.HttpUrl) -> String,
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requestedUrls += request.url
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(responseFor(request.url).toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
    }

    private val miguSearchJson = """
        {
          "code": "000000",
          "songResultData": {
            "totalCount": "38",
            "result": [
              {
                "id": "SONG1",
                "contentId": "CONTENT1",
                "copyrightId": "COPYRIGHT1",
                "name": "太阳之子",
                "singers": [{ "id": "112", "name": "周杰伦" }],
                "albums": [{ "id": "ALB1", "name": "太阳之子" }],
                "imgItems": [
                  { "imgSizeType": "01", "img": "https://d.musicapp.migu.cn/data/oss/resource/cover-01.webp" },
                  { "imgSizeType": "03", "img": "https://d.musicapp.migu.cn/data/oss/resource/cover-03.webp" }
                ],
                "relatedSongs": [
                  { "resourceType": "E", "copyrightId": "COPYRIGHT1" }
                ]
              }
            ]
          }
        }
    """.trimIndent()

    private val miguRankListJson = """
        {
          "code": "000000",
          "data": {
            "contentItemList": [
              {
                "itemList": [
                  {
                    "template": "row1",
                    "actionUrl": "mgmusic://rank-info?id=27553319",
                    "displayLogId": {
                      "param": {
                        "rankId": "27553319",
                        "rankName": "尖叫新歌榜"
                      }
                    },
                    "barList": [{ "title": "每小时更新" }],
                    "imageUrl": "http://d.musicapp.migu.cn/data/oss/rank.webp"
                  }
                ]
              }
            ]
          }
        }
    """.trimIndent()

    private val miguRankDetailJson = """
        {
          "code": "000000",
          "columnInfo": {
            "columnTitle": "尖叫新歌榜",
            "columnId": "27553319",
            "contentsCount": 50,
            "columnSubtitle": "每小时更新",
            "columnDes": "榜单介绍",
            "columnPicUrl": "https://d.musicapp.migu.cn/data/oss/rank-detail.webp",
            "contents": [
              {
                "objectInfo": {
                  "contentId": "CONTENT2",
                  "songId": "SONG2",
                  "songName": "玻璃",
                  "copyrightId": "COPYRIGHT2",
                  "singer": "Gareth.T",
                  "album": "玻璃",
                  "length": 180000,
                  "newRateFormats": [
                    { "formatType": "PQ" },
                    { "formatType": "HQ" },
                    { "formatType": "SQ" }
                  ],
                  "albumImgs": [
                    { "img": "/data/oss/resource/rank-song.webp" }
                  ]
                }
              }
            ]
          }
        }
    """.trimIndent()

    private val miguSongListSearchJson = """
        {
          "code": "000000",
          "songListResultData": {
            "totalCount": "200",
            "result": [
              {
                "id": "233754996",
                "resourceType": "2021",
                "name": "周杰伦精选100首",
                "musicNum": "100",
                "ts": ["流行", "国语"],
                "musicListPicUrl": "https://d.musicapp.migu.cn/data/oss/list.webp"
              }
            ]
          }
        }
    """.trimIndent()

    private val miguPlaylistMetaJson = """
        {
          "code": "000000",
          "data": {
            "resourceType": "2021",
            "title": "周杰伦精选100首",
            "musicListId": "233754996",
            "ownerName": "山间啊",
            "summary": "百听不厌",
            "musicNum": 100,
            "imgItem": {
              "img": "https://d.musicapp.migu.cn/data/oss/list-cover.webp"
            }
          }
        }
    """.trimIndent()

    private val miguPlaylistSongsJson = """
        {
          "code": "000000",
          "data": {
            "totalCount": 100,
            "songList": [
              {
                "resourceType": "2",
                "contentId": "CONTENT3",
                "songId": "3790007",
                "songName": "晴天",
                "copyrightId": "COPYRIGHT3",
                "duration": 270,
                "albumId": "8592",
                "album": "叶惠美",
                "img1": "/data/oss/resource/cover1.webp",
                "singerList": [
                  { "id": "112", "name": "周杰伦" }
                ],
                "audioFormats": [
                  { "formatType": "PQ" },
                  { "formatType": "HQ" },
                  { "formatType": "SQ" },
                  { "formatType": "ZQ24" }
                ],
                "lrcUrl": "https://d.musicapp.migu.cn/data/oss/resource/lrc"
              }
            ]
          }
        }
    """.trimIndent()
}
