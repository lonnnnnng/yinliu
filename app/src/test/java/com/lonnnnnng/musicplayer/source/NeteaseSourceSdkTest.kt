package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseSourceSdkTest {
    @Test
    fun searchesAndMapsNeteaseResultToMusicItems() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = NeteaseSourceSdk(
            client = fixtureClient(requestedUrls) { neteaseSearchJson },
            searchEndpoint = "https://music.example.test/api/search/get/web",
        )

        val result = sdk.searchMusic("hello world", page = 2, limit = 10)

        assertEquals("wy", result.source.value)
        assertEquals(2, result.page)
        assertEquals(10, result.limit)
        assertEquals(38, result.total)
        assertEquals(4, result.allPage)
        assertEquals(1, result.list.size)

        val requestUrl = requestedUrls.single()
        assertEquals("hello world", requestUrl.queryParameter("s"))
        assertEquals("1", requestUrl.queryParameter("type"))
        assertEquals("10", requestUrl.queryParameter("offset"))
        assertEquals("10", requestUrl.queryParameter("limit"))

        val music = result.list.single()
        assertEquals("509781655", music.id)
        assertEquals("wy", music.source.value)
        assertEquals("想你就写信 (Live)", music.name)
        assertEquals(listOf("周杰伦", "李硕"), music.singers)
        assertEquals("中国新歌声第二季 第13期", music.albumName)
        assertEquals(238698L, music.durationMs)
        assertEquals("https://p1.music.126.net/album.jpg", music.artworkUrl)
        assertEquals(setOf(Quality.K128), music.qualities)
        assertEquals("509781655", music.sourceExtra["songmid"])
        assertEquals("36412633", music.sourceExtra["albumId"])
        assertEquals("36412633", music.sourceExtra["albumMid"])
        assertEquals("1", music.sourceExtra["fee"])
    }

    @Test
    fun exposesNeteaseLeaderboards() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = NeteaseSourceSdk(
            client = fixtureClient(requestedUrls) { neteaseToplistsJson },
            toplistEndpoint = "https://music.example.test/api/toplist/detail",
        )

        val leaderboards = sdk.getOnlineLists(OnlineListType.LEADERBOARD)

        assertTrue(sdk.supportsOnlineList(OnlineListType.LEADERBOARD))
        assertTrue(sdk.supportsOnlineList(OnlineListType.SONG_LIST))
        assertEquals(2, leaderboards.size)
        val first = leaderboards.first()
        assertEquals("wy__19723756", first.id)
        assertEquals("wy", first.source.value)
        assertEquals(OnlineListType.LEADERBOARD, first.type)
        assertEquals("飙升榜", first.title)
        assertEquals("19723756", first.providerId)
        assertEquals("刚刚更新 / 100 songs", first.description)
        assertEquals("https://p2.music.126.net/top.jpg", first.artworkUrl)
        assertEquals("/api/toplist/detail", requestedUrls.single().encodedPath)
    }

    @Test
    fun loadsAndMapsNeteaseLeaderboardMusic() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = NeteaseSourceSdk(
            client = fixtureClient(requestedUrls) { neteasePlaylistDetailJson },
            playlistDetailEndpoint = "https://music.example.test/api/v6/playlist/detail",
        )

        val result = sdk.getOnlineListMusic("wy__19723756", page = 2, limit = 10)

        assertEquals("wy__19723756", result.info.id)
        assertEquals(OnlineListType.LEADERBOARD, result.info.type)
        assertEquals("飙升榜", result.info.title)
        assertEquals("网易云音乐 / 100 songs / 榜单介绍", result.info.description)
        assertEquals("https://p2.music.126.net/detail.jpg", result.info.artworkUrl)
        assertEquals("wy", result.source.value)
        assertEquals(2, result.page)
        assertEquals(10, result.limit)
        assertEquals(100, result.total)
        assertEquals(10, result.allPage)
        assertEquals(1, result.list.size)

        val requestUrl = requestedUrls.single()
        assertEquals("19723756", requestUrl.queryParameter("id"))
        assertEquals("10", requestUrl.queryParameter("n"))
        assertEquals("10", requestUrl.queryParameter("offset"))

        val music = result.list.single()
        assertEquals("3389763669", music.id)
        assertEquals("借过一下 (live)", music.name)
        assertEquals(listOf("胡彦斌", "Jony J"), music.singers)
        assertEquals("歌手2026 第3期", music.albumName)
        assertEquals(285760L, music.durationMs)
        assertEquals("https://p1.music.126.net/song.jpg", music.artworkUrl)
        assertEquals(setOf(Quality.K128, Quality.K320, Quality.FLAC, Quality.FLAC_24BIT), music.qualities)
        assertEquals("3389763669", music.sourceExtra["songmid"])
    }

    @Test
    fun loadsAndMapsNeteaseSongLists() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = NeteaseSourceSdk(
            client = fixtureClient(requestedUrls) { neteaseSongListsJson },
            playlistEndpoint = "https://music.example.test/api/playlist/list",
        )

        val lists = sdk.getOnlineLists(OnlineListType.SONG_LIST)

        assertEquals(1, lists.size)
        val songList = lists.single()
        assertEquals("wy_songlist__17932002922", songList.id)
        assertEquals(OnlineListType.SONG_LIST, songList.type)
        assertEquals("日语R&B金曲甄选", songList.title)
        assertEquals("17932002922", songList.providerId)
        assertEquals("索尼音乐国际 / 77 songs", songList.description)
        assertEquals("https://p1.music.126.net/list.jpg", songList.artworkUrl)

        val requestUrl = requestedUrls.single()
        assertEquals("全部", requestUrl.queryParameter("cat"))
        assertEquals("hot", requestUrl.queryParameter("order"))
        assertEquals("36", requestUrl.queryParameter("limit"))
    }

    @Test
    fun loadsAndMapsNeteaseSongListMusic() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = NeteaseSourceSdk(
            client = fixtureClient(requestedUrls) { neteasePlaylistDetailJson },
            playlistDetailEndpoint = "https://music.example.test/api/v6/playlist/detail",
        )

        val result = sdk.getOnlineListMusic("wy_songlist__17932002922", page = 1, limit = 30)

        assertEquals("wy_songlist__17932002922", result.info.id)
        assertEquals(OnlineListType.SONG_LIST, result.info.type)
        assertEquals("飙升榜", result.info.title)
        assertEquals("17932002922", result.info.providerId)
        assertEquals(1, result.page)
        assertEquals(30, result.limit)
        assertEquals(100, result.total)
        assertEquals(4, result.allPage)

        val requestUrl = requestedUrls.single()
        assertEquals("17932002922", requestUrl.queryParameter("id"))
        assertEquals("30", requestUrl.queryParameter("n"))
        assertEquals("0", requestUrl.queryParameter("offset"))
    }

    @Test
    fun loadsNeteasePublicPlaylistMusicFromTrackIdsWhenTracksArePartial() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = NeteaseSourceSdk(
            client = fixtureClient(requestedUrls) { url ->
                when (url.encodedPath) {
                    "/api/v6/playlist/detail" -> neteasePartialPlaylistDetailJson
                    "/api/song/detail" -> neteaseSongDetailJson
                    else -> error("Unexpected URL: $url")
                }
            },
            playlistDetailEndpoint = "https://music.example.test/api/v6/playlist/detail",
            songDetailEndpoint = "https://music.example.test/api/song/detail",
        )

        val result = sdk.getPublicPlaylistMusic("480104248", page = 2, limit = 2)

        assertEquals("wy_songlist__480104248", result.info.id)
        assertEquals("-路还长喜欢的音乐", result.info.title)
        assertEquals(187, result.total)
        assertEquals(94, result.allPage)
        assertEquals(listOf("1482867143", "2156437430"), result.list.map { it.id })
        assertEquals(listOf("夏夜最后的烟火", "夏夜最后的烟火 (Live版)"), result.list.map { it.name })

        assertEquals(2, requestedUrls.size)
        assertEquals("/api/v6/playlist/detail", requestedUrls[0].encodedPath)
        assertEquals("480104248", requestedUrls[0].queryParameter("id"))
        assertEquals("2", requestedUrls[0].queryParameter("n"))
        assertEquals("2", requestedUrls[0].queryParameter("offset"))
        assertEquals("/api/song/detail", requestedUrls[1].encodedPath)
        assertEquals("[1482867143,2156437430]", requestedUrls[1].queryParameter("ids"))
    }

    @Test
    fun loadsNeteaseLyric() = runTest {
        val requestedUrls = mutableListOf<okhttp3.HttpUrl>()
        val sdk = NeteaseSourceSdk(
            client = fixtureClient(requestedUrls) { neteaseLyricJson },
            lyricEndpoint = "https://music.example.test/api/song/lyric",
        )

        val lyric = sdk.getLyric(neteaseMusic())

        assertTrue(sdk.supportsLyric(neteaseMusic()))
        assertEquals(
            "[00:00.00] 作词 : 唐恬\n[00:24.99]少年扬起脸庞",
            lyric,
        )
        val requestUrl = requestedUrls.single()
        assertEquals("/api/song/lyric", requestUrl.encodedPath)
        assertEquals("3389763669", requestUrl.queryParameter("id"))
        assertEquals("-1", requestUrl.queryParameter("lv"))
        assertEquals("-1", requestUrl.queryParameter("kv"))
        assertEquals("-1", requestUrl.queryParameter("tv"))
    }

    @Test
    fun returnsNullForEmptyNeteaseLyric() = runTest {
        val sdk = NeteaseSourceSdk(
            client = fixtureClient(mutableListOf()) { neteaseEmptyLyricJson },
            lyricEndpoint = "https://music.example.test/api/song/lyric",
        )

        assertEquals(null, sdk.getLyric(neteaseMusic()))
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

    private fun neteaseMusic() = MusicItem(
        id = "3389763669",
        source = SourceId("wy"),
        name = "借过一下 (live)",
        singers = listOf("胡彦斌", "Jony J"),
        sourceExtra = mapOf("songmid" to "3389763669"),
    )

    private val neteaseSearchJson = """
        {
          "code": 200,
          "result": {
            "songCount": 38,
            "songs": [
              {
                "id": 509781655,
                "name": "想你就写信 (Live)",
                "duration": 238698,
                "fee": 1,
                "artists": [
                  { "id": 6452, "name": "周杰伦" },
                  { "id": 12010120, "name": "李硕" }
                ],
                "album": {
                  "id": 36412633,
                  "name": "中国新歌声第二季 第13期",
                  "picUrl": "http://p1.music.126.net/album.jpg"
                }
              }
            ]
          }
        }
    """.trimIndent()

    private val neteaseToplistsJson = """
        {
          "code": 200,
          "list": [
            {
              "id": 19723756,
              "name": "飙升榜",
              "updateFrequency": "刚刚更新",
              "trackCount": 100,
              "coverImgUrl": "http://p2.music.126.net/top.jpg"
            },
            {
              "id": 3779629,
              "name": "新歌榜",
              "updateFrequency": "每天更新",
              "trackCount": 100,
              "coverImgUrl": "https://p2.music.126.net/new.jpg"
            }
          ]
        }
    """.trimIndent()

    private val neteaseSongListsJson = """
        {
          "code": 200,
          "total": 713,
          "more": true,
          "playlists": [
            {
              "id": 17932002922,
              "name": "日语R&B金曲甄选",
              "trackCount": 77,
              "coverImgUrl": "http://p1.music.126.net/list.jpg",
              "creator": {
                "nickname": "索尼音乐国际"
              }
            }
          ]
        }
    """.trimIndent()

    private val neteasePlaylistDetailJson = """
        {
          "code": 200,
          "playlist": {
            "id": 19723756,
            "name": "飙升榜",
            "trackCount": 100,
            "coverImgUrl": "http://p2.music.126.net/detail.jpg",
            "description": "榜单介绍",
            "creator": {
              "nickname": "网易云音乐"
            },
            "tracks": [
              {
                "id": 3389763669,
                "name": "借过一下 (live)",
                "dt": 285760,
                "fee": 8,
                "ar": [
                  { "id": 3066, "name": "胡彦斌" },
                  { "id": 784257, "name": "Jony J" }
                ],
                "al": {
                  "id": 379903763,
                  "name": "歌手2026 第3期",
                  "picUrl": "http://p1.music.126.net/song.jpg"
                },
                "l": { "size": 4573101 },
                "h": { "size": 11432685 },
                "sq": { "size": 35641909 },
                "hr": { "size": 63147086 }
              }
            ]
          }
        }
    """.trimIndent()

    private val neteasePartialPlaylistDetailJson = """
        {
          "code": 200,
          "playlist": {
            "id": 480104248,
            "name": "-路还长喜欢的音乐",
            "trackCount": 187,
            "coverImgUrl": "http://p2.music.126.net/playlist.jpg",
            "creator": {
              "nickname": "-路还长"
            },
            "tracks": [
              {
                "id": 1996258177,
                "name": "Falling You",
                "dt": 229000,
                "ar": [{ "id": 34804304, "name": "曾可妮" }],
                "al": { "id": 154506461, "name": "点燃我，温暖你", "picUrl": "http://p1.music.126.net/falling.jpg" }
              }
            ],
            "trackIds": [
              { "id": 1996258177 },
              { "id": 1847975477 },
              { "id": 1482867143 },
              { "id": 2156437430 }
            ]
          }
        }
    """.trimIndent()

    private val neteaseSongDetailJson = """
        {
          "songs": [
            {
              "id": 1482867143,
              "name": "夏夜最后的烟火",
              "duration": 225000,
              "artists": [{ "id": 31376161, "name": "颜人中" }],
              "album": { "id": 96667912, "name": "夏夜最后的烟火", "picUrl": "http://p1.music.126.net/summer.jpg" }
            },
            {
              "id": 2156437430,
              "name": "夏夜最后的烟火 (Live版)",
              "duration": 260000,
              "artists": [
                { "id": 1050282, "name": "张碧晨" },
                { "id": 12276205, "name": "陈立农" }
              ],
              "album": { "id": 236384988, "name": "天赐的声音第五季 第3期", "picUrl": "http://p1.music.126.net/live.jpg" }
            }
          ]
        }
    """.trimIndent()

    private val neteaseLyricJson = """
        {
          "code": 200,
          "lrc": {
            "version": 7,
            "lyric": "[00:00.00] 作词 : 唐恬\n[00:24.99]少年扬起脸庞"
          },
          "tlyric": {
            "version": 0,
            "lyric": ""
          }
        }
    """.trimIndent()

    private val neteaseEmptyLyricJson = """
        {
          "code": 200,
          "nolyric": true,
          "lrc": {
            "version": 0,
            "lyric": ""
          }
        }
    """.trimIndent()
}
