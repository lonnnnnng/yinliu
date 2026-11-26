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

class KugouSourceSdkTest {
    @Test
    fun searchesAndMapsKugouResultToMusicItems() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = KugouSourceSdk(
            client = fixtureClient(requestedUrls) { kugouSearchJson },
            searchEndpoint = "https://songsearch.example.test/song_search_v2",
        )

        val result = sdk.searchMusic("hello world", page = 2, limit = 10)

        assertEquals("kg", result.source.value)
        assertEquals(2, result.page)
        assertEquals(10, result.limit)
        assertEquals(38, result.total)
        assertEquals(4, result.allPage)

        val requestUrl = requestedUrls.single()
        assertEquals("hello world", requestUrl.queryParameter("keyword"))
        assertEquals("2", requestUrl.queryParameter("page"))
        assertEquals("10", requestUrl.queryParameter("pagesize"))

        val music = result.list.single()
        assertEquals("HASH128", music.id)
        assertEquals("Kugou Song", music.name)
        assertEquals(listOf("Singer A"), music.singers)
        assertEquals(215000L, music.durationMs)
        assertEquals("https://imge.kugou.com/stdmusic/400/cover.jpg", music.artworkUrl)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC), music.qualities)
        assertEquals("HASH128", music.sourceExtra["hash"])
        assertEquals("HASH128", music.sourceExtra["songmid"])
        assertEquals("ALB1", music.sourceExtra["albumId"])
    }

    @Test
    fun loadsAndMapsKugouLeaderboardsAndMusic() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = KugouSourceSdk(
            client = fixtureClient(requestedUrls) { url ->
                if (url.encodedPath.contains("/rank/info")) kugouLeaderboardDetailJson else kugouLeaderboardsJson
            },
            leaderboardEndpoint = "https://m.example.test/rank/list",
            leaderboardDetailEndpoint = "https://m.example.test/rank/info/",
        )

        val leaderboards = sdk.getOnlineLists(OnlineListType.LEADERBOARD)
        val result = sdk.getOnlineListMusic("kg__8888", page = 2, limit = 10)

        assertTrue(sdk.supportsOnlineList(OnlineListType.LEADERBOARD))
        assertEquals("kg__8888", leaderboards.single().id)
        assertEquals("TOP500", leaderboards.single().title)
        assertEquals("8888", leaderboards.single().providerId)
        assertEquals("https://imge.kugou.com/mcommon/400/rank.png", leaderboards.single().artworkUrl)

        assertEquals("kg__8888", result.info.id)
        assertEquals("TOP500", result.info.title)
        assertEquals(2, result.page)
        assertEquals(30, result.limit)
        assertEquals(500, result.total)
        assertEquals(17, result.allPage)
        assertEquals("Rank Song", result.list.single().name)

        val detailUrl = requestedUrls.last()
        assertEquals("8888", detailUrl.queryParameter("rankid"))
        assertEquals("2", detailUrl.queryParameter("page"))
        assertEquals("true", detailUrl.queryParameter("json"))
    }

    @Test
    fun loadsAndMapsKugouSongListsAndPublicPlaylist() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = KugouSourceSdk(
            client = fixtureClient(requestedUrls) { url ->
                when {
                    url.encodedPath.contains("/single/") -> kugouSongListHtml
                    url.encodedPath.contains("/songlist/") -> kugouGcidSongListHtml
                    else -> kugouSongListsJson
                }
            },
            songListEndpoint = "https://m.example.test/plist/index",
            songListDetailEndpoint = "https://m.example.test/yy/special/single",
        )

        val songLists = sdk.getOnlineLists(OnlineListType.SONG_LIST)
        val onlineFirstPage = sdk.getOnlineListMusic(songLists.single().id, page = 1, limit = 1)
        val onlineSecondPage = sdk.getOnlineListMusic(songLists.single().id, page = 2, limit = 1)
        val result = sdk.getPublicPlaylistMusic("8304355", page = 1, limit = 10)

        assertTrue(sdk.supportsOnlineList(OnlineListType.SONG_LIST))
        assertTrue(sdk.supportsPublicPlaylistImport())
        assertEquals("kg_songlist__8304355", songLists.single().id)
        assertEquals("车载热歌", songLists.single().title)
        assertEquals("159 songs / 开车听", songLists.single().description)

        assertEquals("kg_songlist__8304355", onlineFirstPage.info.id)
        assertEquals(2, onlineFirstPage.total)
        assertEquals(2, onlineFirstPage.allPage)
        assertEquals("凌", onlineFirstPage.list.single().name)
        assertEquals(201000L, onlineFirstPage.list.single().durationMs)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC), onlineFirstPage.list.single().qualities)
        assertEquals("PAGE2HASH", onlineSecondPage.list.single().id)
        assertEquals(2, onlineSecondPage.page)
        assertEquals("车载热歌", onlineFirstPage.info.title)
        assertEquals("https://imge.kugou.com/soft/collection/240/cover.jpg", onlineFirstPage.info.artworkUrl)

        assertEquals("kg_songlist__8304355", result.info.id)
        assertEquals(OnlineListType.SONG_LIST, result.info.type)
        assertEquals("车载热歌", result.info.title)
        assertEquals(2, result.total)
        assertEquals(onlineFirstPage.list + onlineSecondPage.list, result.list)
        assertEquals("HASH320", result.list.first().sourceExtra["hash320"])
        assertEquals("HASHSQ", result.list.first().sourceExtra["hashFlac"])
        assertEquals("/yy/special/single/8304355-5-9999.html", requestedUrls.first { it.encodedPath.contains("/single/") }.encodedPath)
    }

    @Test
    fun changedKugouSongListPageFailsInsteadOfBecomingAnEmptyPlaylist() = runTest {
        val sdk = KugouSourceSdk(
            client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("<html>access denied</html>".toResponseBody("text/html".toMediaType())).build()
            }.build(),
            songListDetailEndpoint = "https://example.test/yy/special/single",
        )
        val error = runCatching { sdk.getOnlineListMusic("kg_songlist__8304355", 1, 30) }.exceptionOrNull()
        assertTrue("An unrecognized page must be reported as a failure", error?.message?.contains("结构") == true)
    }

    @Test
    fun loadsKugouGcidPublicPlaylistFromSharedPage() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = KugouSourceSdk(
            client = fixtureClient(requestedUrls) { kugouGcidSongListHtml },
            newSongListDetailEndpoint = "https://m.example.test/songlist",
        )

        val result = sdk.getPublicPlaylistMusic("gcid_3z16s6ta1z6z0d7", page = 1, limit = 30)

        assertEquals("kg_songlist__gcid_3z16s6ta1z6z0d7", result.info.id)
        assertEquals("-路还长喜欢的音乐", result.info.title)
        assertEquals("路还长 / 187 songs / shared preview 2 songs", result.info.description)
        assertEquals(2, result.total)
        assertEquals(1, result.allPage)
        assertEquals(2, result.list.size)
        assertEquals("目及皆是你", result.list.first().name)
        assertEquals(listOf("小蓝背心"), result.list.first().singers)
        assertEquals("目及皆是你", result.list.first().albumName)
        assertEquals(231079L, result.list.first().durationMs)
        assertEquals("FDCE75F4195C7650681D5BE6ADF5973F", result.list.first().sourceExtra["hash"])

        val requestUrl = requestedUrls.single()
        assertEquals("/songlist/gcid_3z16s6ta1z6z0d7/", requestUrl.encodedPath)
        assertEquals("3z16s6ta1z6z0d7", requestUrl.queryParameter("src_cid"))
        assertEquals("1", requestUrl.queryParameter("iszlist"))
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

    private val kugouSearchJson = """
        {
          "status": 1,
          "data": {
            "total": 38,
            "lists": [
              {
                "FileHash": "HASH128",
                "FileName": "Singer A - Kugou Song",
                "SingerName": "Singer A",
                "Duration": 215,
                "AlbumID": "ALB1",
                "Image": "http://imge.kugou.com/stdmusic/{size}/cover.jpg",
                "HQFileHash": "HASH320",
                "SQFileHash": "HASHSQ",
                "HQFileSize": 10,
                "SQFileSize": 20
              }
            ]
          }
        }
    """.trimIndent()

    private val kugouLeaderboardsJson = """
        {
          "rank": {
            "list": [
              {
                "rankid": 8888,
                "rankname": "TOP500",
                "update_frequency": "每天",
                "imgurl": "http://imge.kugou.com/mcommon/{size}/rank.png"
              }
            ]
          }
        }
    """.trimIndent()

    private val kugouLeaderboardDetailJson = """
        {
          "info": {
            "rankid": 8888,
            "rankname": "TOP500",
            "intro": "榜单介绍",
            "imgurl": "http://imge.kugou.com/mcommon/{size}/rank-detail.png"
          },
          "songs": {
            "total": 500,
            "page": 2,
            "pagesize": 30,
            "list": [
              {
                "hash": "RANKHASH",
                "filename": "Singer B - Rank Song",
                "duration": 200,
                "320hash": "RANK320"
              }
            ]
          }
        }
    """.trimIndent()

    private val kugouSongListsJson = """
        {
          "plist": {
            "list": {
              "info": [
                {
                  "specialid": 8304355,
                  "specialname": "车载热歌",
                  "songcount": 159,
                  "intro": "开车听",
                  "imgurl": "https://img.example.test/kg.jpg"
                }
              ]
            }
          }
        }
    """.trimIndent()

    private val kugouSongListHtml = """
        <html><head><title>车载热歌_精选集_酷狗音乐</title></head><body>
          <script>
            global.data = [
              {"hash":"FIRSTHASH","filename":"歌手 - 凌","songname":"凌","singername":"歌手","duration":201000,"320hash":"HASH320","filesize_320":200,"hash_flac":"HASHSQ","filesize_flac":300},
              {"hash":"PAGE2HASH","filename":"歌手 - 第二页","songname":"第二页","singername":"歌手","duration":199000}
            ];
            var global = { name: "车载热歌", pic: "http://imge.kugou.com/soft/collection/240/cover.jpg" };
          </script>
        </body></html>
    """.trimIndent()

    private val kugouGcidSongListHtml = """
        <!doctype html>
        <html>
          <body>
            <script>
              window.${'$'}output = {
                "encode_gic": "gcid_3z16s6ta1z6z0d7",
                "info": {
                  "listinfo": {
                    "name": "-路还长喜欢的音乐",
                    "pic": "http://c1.kgimg.com/stdmusic/{size}/20210527/cover.jpg",
                    "list_create_username": "路还长",
                    "count": 187
                  },
                  "songs": [
                    {
                      "hash": "FDCE75F4195C7650681D5BE6ADF5973F",
                      "name": "小蓝背心 - 目及皆是你",
                      "album_id": "45030137",
                      "albuminfo": {"name": "目及皆是你"},
                      "singerinfo": [{"name": "小蓝背心"}],
                      "cover": "http://imge.kugou.com/stdmusic/{size}/cover.jpg",
                      "timelen": 231079,
                      "relate_goods": [
                        {"bitrate": 320, "hash": "HASH320"},
                        {"bitrate": 812, "hash": "HASHFLAC"}
                      ]
                    },
                    {
                      "hash": "4E418EDAB22093B51C78C81C0A8C9B31",
                      "name": "颜人中 - 夏夜最后的烟火",
                      "albuminfo": {"name": "夏夜最后的烟火"},
                      "singerinfo": [{"name": "颜人中"}],
                      "timelen": 279614
                    }
                  ]
                }
              };
            </script>
          </body>
        </html>
    """.trimIndent()
}
