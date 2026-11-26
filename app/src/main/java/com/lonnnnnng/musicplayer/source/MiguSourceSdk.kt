package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class MiguSourceSdk(
    private val client: OkHttpClient = defaultSourceHttpClient(),
    private val searchEndpoint: String = "https://app.c.nf.migu.cn/MIGUM2.0/v1.0/content/search_all.do",
    private val rankListEndpoint: String = "https://app.c.nf.migu.cn/MIGUM3.0/v1.0/template/rank-list/release",
    private val rankDetailEndpoint: String = "https://c.musicapp.migu.cn/MIGUM2.0/v1.0/content/querycontentbyId.do",
    private val playlistMetaEndpoint: String = "https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/v2.0",
    private val playlistSongEndpoint: String = "https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/song/v2.0",
) : SourceSdk {
    override val source: SourceId = SourceId("mg")

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun searchMusic(
        keyword: String,
        page: Int,
        limit: Int,
    ): SourceSearchResult = withContext(Dispatchers.IO) {
        val trimmedKeyword = keyword.trim()
        require(trimmedKeyword.isNotBlank()) { "Search keyword is required" }
        require(page > 0) { "Search page must be positive" }
        require(limit in 1..50) { "Search limit must be 1..50" }

        val root = getSearchResult(
            keyword = trimmedKeyword,
            page = page,
            limit = limit,
            searchSwitch = SongSearchSwitch,
        )
        val data = root.obj("songResultData") ?: root
        val total = data.firstScalarString("totalCount")?.toIntOrNull() ?: 0
        val list = data.array("result")
            .orEmpty()
            .mapNotNull(::parseMusicItem)
        SourceSearchResult(
            source = source,
            page = page,
            limit = limit,
            total = total,
            allPage = ceil(total.toDouble() / limit).toInt().coerceAtLeast(1),
            list = list,
        )
    }

    override fun supportsOnlineList(type: OnlineListType): Boolean {
        return type == OnlineListType.LEADERBOARD || type == OnlineListType.SONG_LIST
    }

    override suspend fun getOnlineLists(type: OnlineListType): List<OnlineListInfo> {
        return when (type) {
            OnlineListType.LEADERBOARD -> withContext(Dispatchers.IO) { loadLeaderboards() }
            OnlineListType.SONG_LIST -> withContext(Dispatchers.IO) { searchSongLists("热歌", page = 1, limit = SongListPageSize) }
        }
    }

    override suspend fun getOnlineListMusic(
        listId: String,
        page: Int,
        limit: Int,
    ): OnlineMusicListResult = withContext(Dispatchers.IO) {
        if (isSongListId(listId)) {
            loadPlaylistMusic(listId.removePrefix(SongListIdPrefix), page, limit)
        } else {
            loadLeaderboardMusic(listId, page, limit)
        }
    }

    override fun supportsPublicPlaylistImport(): Boolean = true

    override suspend fun getPublicPlaylistMusic(
        providerId: String,
        page: Int,
        limit: Int,
    ): OnlineMusicListResult = withContext(Dispatchers.IO) {
        val playlistId = providerId.trim()
            .removePrefix(SongListIdPrefix)
            .takeIf { it.isNotBlank() }
            ?: error("Migu playlist id is required")
        loadPlaylistMusic(playlistId, page, limit)
    }

    private fun loadLeaderboards(): List<OnlineListInfo> {
        val url = rankListEndpoint.toHttpUrl().newBuilder()
            .addQueryParameter("dataVersion", "1616467591000")
            .addQueryParameter("templateVersion", "1")
            .build()
        return withClientResponse(
            request = Request.Builder().miguGet(url.toString(), "https://music.migu.cn/v5/"),
            failureLabel = "Migu leaderboard failed",
        ) { body ->
            val root = parseMiguJson(body)
            require(root.string("code") == "000000") {
                "Migu leaderboard failed: code=${root.string("code")}, info=${root.string("info")}"
            }
            root.obj("data")
                ?.array("contentItemList")
                .orEmpty()
                .flatMap(::parseRankGroup)
                .distinctBy { it.id }
        }
    }

    private fun loadLeaderboardMusic(
        listId: String,
        page: Int,
        limit: Int,
    ): OnlineMusicListResult {
        require(page > 0) { "Online list page must be positive" }
        require(limit in 1..100) { "Online list limit must be 1..100" }
        val columnId = listId.substringAfter("${source.value}__", listId)
            .takeIf { it.isNotBlank() }
            ?: error("Migu leaderboard is not registered: $listId")
        val url = rankDetailEndpoint.toHttpUrl().newBuilder()
            .addQueryParameter("columnId", columnId)
            .build()
        return withClientResponse(
            request = Request.Builder().miguGet(url.toString(), "https://music.migu.cn/v5/"),
            failureLabel = "Migu leaderboard detail failed",
        ) { body ->
            val root = parseMiguJson(body)
            require(root.string("code") == "000000") {
                "Migu leaderboard detail failed: code=${root.string("code")}, info=${root.string("info")}"
            }
            val column = root.obj("columnInfo")
                ?: error("Migu leaderboard detail response is missing columnInfo")
            val allItems = column.array("contents")
                .orEmpty()
                .mapNotNull { raw -> raw.jsonObjectOrNull()?.obj("objectInfo") ?: raw.jsonObjectOrNull() }
            val list = allItems
                .drop((page - 1) * limit)
                .take(limit)
                .mapNotNull(::parseMusicItem)
            val total = column.int("contentsCount") ?: allItems.size
            val info = OnlineListInfo(
                id = "${source.value}__$columnId",
                source = source,
                type = OnlineListType.LEADERBOARD,
                title = column.string("columnTitle")?.takeIf { it.isNotBlank() } ?: "Migu $columnId",
                providerId = columnId,
                description = listOfNotNull(
                    column.string("columnSubtitle")?.takeIf { it.isNotBlank() },
                    "$total songs",
                    column.string("columnDes")?.takeIf { it.isNotBlank() },
                ).joinToString(" / ").takeIf { it.isNotBlank() },
                artworkUrl = column.firstScalarString("columnPicUrl", "columnSmallpicUrl", "recommendPicUrl")?.normalizeMiguUrl(),
            )
            OnlineMusicListResult(
                info = info,
                source = source,
                page = page,
                limit = limit,
                total = total,
                allPage = ceil(total.toDouble() / limit).toInt().coerceAtLeast(1),
                list = list,
            )
        }
    }

    private suspend fun searchSongLists(
        keyword: String,
        page: Int,
        limit: Int,
    ): List<OnlineListInfo> {
        val root = getSearchResult(
            keyword = keyword,
            page = page,
            limit = limit,
            searchSwitch = PlaylistSearchSwitch,
        )
        val data = root.obj("songListResultData") ?: root
        return data.array("result")
            .orEmpty()
            .mapNotNull(::parseSongListInfo)
    }

    private fun loadPlaylistMusic(
        playlistId: String,
        page: Int,
        limit: Int,
    ): OnlineMusicListResult {
        require(page > 0) { "Online list page must be positive" }
        require(limit in 1..100) { "Online list limit must be 1..100" }
        val meta = loadPlaylistMeta(playlistId)
        val url = playlistSongEndpoint.toHttpUrl().newBuilder()
            .addQueryParameter("playlistId", playlistId)
            .addQueryParameter("pageNo", page.toString())
            .addQueryParameter("pageSize", limit.toString())
            .build()
        return withClientResponse(
            request = Request.Builder().miguGet(url.toString(), "https://music.migu.cn/v5/"),
            failureLabel = "Migu playlist songs failed",
        ) { body ->
            val root = parseMiguJson(body)
            require(root.string("code") == "000000") {
                "Migu playlist songs failed: code=${root.string("code")}, info=${root.string("info")}"
            }
            val data = root.obj("data") ?: root
            val list = data.array("songList")
                .orEmpty()
                .mapNotNull(::parseMusicItem)
            val total = data.int("totalCount") ?: meta?.int("musicNum") ?: list.size
            val info = OnlineListInfo(
                id = "$SongListIdPrefix$playlistId",
                source = source,
                type = OnlineListType.SONG_LIST,
                title = meta?.string("title")?.takeIf { it.isNotBlank() } ?: "Migu $playlistId",
                providerId = playlistId,
                description = listOfNotNull(
                    meta?.string("ownerName")?.takeIf { it.isNotBlank() },
                    "$total songs",
                    meta?.string("summary")?.takeIf { it.isNotBlank() },
                ).joinToString(" / ").takeIf { it.isNotBlank() },
                artworkUrl = meta?.obj("imgItem")?.string("img")?.normalizeMiguUrl()
                    ?: meta?.string("originalImgUrl")?.normalizeMiguUrl(),
            )
            OnlineMusicListResult(
                info = info,
                source = source,
                page = page,
                limit = limit,
                total = total,
                allPage = ceil(total.toDouble() / limit).toInt().coerceAtLeast(1),
                list = list,
            )
        }
    }

    private fun loadPlaylistMeta(playlistId: String): JsonObject? {
        val url = playlistMetaEndpoint.toHttpUrl().newBuilder()
            .addQueryParameter("playlistId", playlistId)
            .build()
        return withClientResponse(
            request = Request.Builder().miguGet(url.toString(), "https://music.migu.cn/v5/"),
            failureLabel = "Migu playlist meta failed",
        ) { body ->
            val root = parseMiguJson(body)
            require(root.string("code") == "000000") {
                "Migu playlist meta failed: code=${root.string("code")}, info=${root.string("info")}"
            }
            root.obj("data")
        }
    }

    private suspend fun getSearchResult(
        keyword: String,
        page: Int,
        limit: Int,
        searchSwitch: String,
    ): JsonObject {
        val url = searchEndpoint.toHttpUrl().newBuilder()
            .addQueryParameter("isCopyright", "1")
            .addQueryParameter("isCorrect", "1")
            .addQueryParameter("text", keyword)
            .addQueryParameter("pageNo", page.toString())
            .addQueryParameter("pageSize", limit.toString())
            .addQueryParameter("searchSwitch", searchSwitch)
            .build()
        return client.readSourceBody(
            request = Request.Builder().miguGet(url.toString(), "https://music.migu.cn/v5/"),
            failureLabel = "Migu search failed",
        ) { body ->
            val root = parseMiguJson(body)
            require(root.string("code") == "000000") {
                "Migu search failed: code=${root.string("code")}, info=${root.string("info")}"
            }
            root
        }
    }

    private fun parseRankGroup(raw: JsonElement): List<OnlineListInfo> {
        val group = raw.jsonObjectOrNull() ?: return emptyList()
        return group.array("itemList")
            .orEmpty()
            .flatMap { itemElement ->
                val item = itemElement.jsonObjectOrNull() ?: return@flatMap emptyList()
                val nested = item.array("itemList").orEmpty()
                (nested + itemElement).mapNotNull(::parseLeaderboardInfo)
            }
    }

    private fun parseLeaderboardInfo(raw: JsonElement): OnlineListInfo? {
        val item = raw.jsonObjectOrNull() ?: return null
        val actionUrl = item.string("actionUrl").orEmpty()
        val providerId = Regex("""rank-info\?id=([^"&]+)""")
            .find(actionUrl)
            ?.groupValues
            ?.getOrNull(1)
            ?: item.obj("displayLogId")?.obj("param")?.string("rankId")
            ?: return null
        val title = item.obj("displayLogId")?.obj("param")?.string("rankName")
            ?: stripRankTitle(item.string("title").orEmpty())
            ?: return null
        return OnlineListInfo(
            id = "${source.value}__$providerId",
            source = source,
            type = OnlineListType.LEADERBOARD,
            title = title,
            providerId = providerId,
            description = item.array("barList")
                ?.firstOrNull()
                ?.jsonObjectOrNull()
                ?.string("title")
                ?.takeIf { it.isNotBlank() },
            artworkUrl = item.string("imageUrl")?.normalizeMiguUrl(),
        )
    }

    private fun parseSongListInfo(raw: JsonElement): OnlineListInfo? {
        val item = raw.jsonObjectOrNull() ?: return null
        val providerId = item.firstScalarString("id", "musicListId")?.takeIf { it.isNotBlank() } ?: return null
        val title = item.firstScalarString("name", "title")?.takeIf { it.isNotBlank() } ?: return null
        val total = item.firstScalarString("musicNum", "totalCount")?.takeIf { it.isNotBlank() }
        return OnlineListInfo(
            id = "$SongListIdPrefix$providerId",
            source = source,
            type = OnlineListType.SONG_LIST,
            title = title,
            providerId = providerId,
            description = listOfNotNull(
                item.firstScalarString("userName", "ownerName")?.takeIf { it.isNotBlank() },
                total?.let { "$it songs" },
                item.array("ts")?.mapNotNull { tag -> tag.jsonPrimitive.contentOrNull }?.joinToString(", ")?.takeIf { it.isNotBlank() },
            ).joinToString(" / ").takeIf { it.isNotBlank() },
            artworkUrl = item.firstScalarString("musicListPicUrl", "img", "originalImgUrl")?.normalizeMiguUrl(),
        )
    }

    private fun parseMusicItem(raw: JsonElement): MusicItem? {
        val item = raw.jsonObjectOrNull() ?: return null
        val songId = item.firstScalarString("songId", "id")
            ?: item.firstScalarString("contentId", "copyrightId")
            ?: return null
        val contentId = item.firstScalarString("contentId")
        val copyrightId = item.firstScalarString("copyrightId")
        val title = item.firstScalarString("songName", "name")?.takeIf { it.isNotBlank() } ?: return null
        val album = item.firstScalarString("album")
            ?: item.array("albums")?.firstOrNull()?.jsonObjectOrNull()?.string("name")
        val durationSeconds = item.long("duration")
            ?: item.long("length")?.div(1000)
        return MusicItem(
            id = copyrightId ?: contentId ?: songId,
            source = source,
            name = title,
            singers = parseSingers(item),
            albumName = album?.takeIf { it.isNotBlank() },
            durationMs = durationSeconds?.times(1000),
            artworkUrl = parseArtworkUrl(item),
            qualities = parseQualities(item),
            sourceExtra = buildMap {
                put("songmid", copyrightId ?: contentId ?: songId)
                copyrightId?.let { put("copyrightId", it) }
                contentId?.let { put("contentId", it) }
                put("songId", songId)
                item.firstScalarString("albumId")?.let {
                    put("albumId", it)
                    put("albumMid", it)
                }
                item.firstScalarString("lrcUrl", "lyricUrl")?.let { put("lyricUrl", it) }
            },
        )
    }

    private fun parseSingers(item: JsonObject): List<String> {
        val direct = item.string("singer")
            ?: item.string("singerName")
        if (!direct.isNullOrBlank()) {
            return direct.split("/", "|", "、", ",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf("Unknown") }
        }
        return listOfNotNull(
            item.array("singerList"),
            item.array("singers"),
            item.array("artists"),
        ).firstOrNull()
            .orEmpty()
            .mapNotNull { singer -> singer.jsonObjectOrNull()?.string("name")?.takeIf { it.isNotBlank() } }
            .ifEmpty { listOf("Unknown") }
    }

    private fun parseQualities(item: JsonObject): Set<Quality> {
        val audioFormats = item.array("audioFormats")
            ?: item.array("rateFormats")
            ?: item.array("newRateFormats")
        val fromFormats = audioFormats.orEmpty()
            .mapNotNull { format ->
                when (format.jsonObjectOrNull()?.string("formatType")?.uppercase()) {
                    "PQ" -> Quality.K128
                    "HQ" -> Quality.K320
                    "SQ" -> Quality.FLAC
                    "ZQ24", "Z3D", "HIR" -> Quality.FLAC_24BIT
                    else -> null
                }
            }
            .toSet()
        if (fromFormats.isNotEmpty()) return fromFormats

        return item.array("relatedSongs")
            .orEmpty()
            .mapNotNull { related ->
                when (related.jsonObjectOrNull()?.string("resourceType")) {
                    "2" -> Quality.K128
                    "3" -> Quality.K320
                    "E" -> Quality.FLAC
                    else -> null
                }
            }
            .toSet()
            .ifEmpty { setOf(Quality.K128) }
    }

    private fun parseArtworkUrl(item: JsonObject): String? {
        return item.firstScalarString("img3", "img2", "img1")
            ?.normalizeMiguUrl()
            ?: item.array("imgItems")
                ?.lastOrNull()
                ?.jsonObjectOrNull()
                ?.string("img")
                ?.normalizeMiguUrl()
            ?: item.array("albumImgs")
                ?.lastOrNull()
                ?.jsonObjectOrNull()
                ?.string("img")
                ?.normalizeMiguUrl()
    }

    private fun stripRankTitle(value: String): String? {
        return value
            .replace(Regex("""<[^>]+>"""), "")
            .replace(Regex("""^\d+\."""), "")
            .substringBefore(" · ")
            .trim()
            .takeIf { it.isNotBlank() }
    }

    private fun isSongListId(listId: String): Boolean = listId.startsWith(SongListIdPrefix)

    private fun parseMiguJson(body: String): JsonObject {
        val sanitized = body.replace(Regex(""",\s*([}\]])"""), "$1")
        return json.parseToJsonElement(sanitized).jsonObject
    }

    private fun <T> withClientResponse(
        request: Request,
        failureLabel: String,
        transform: (String) -> T,
    ): T {
        client.newCall(request).execute().use { response ->
            require(response.isSuccessful) { "$failureLabel: HTTP ${response.code}" }
            return transform(response.body?.string().orEmpty())
        }
    }

    private fun Request.Builder.miguGet(
        url: String,
        referer: String,
    ): Request {
        return url(url)
            .header("User-Agent", UserAgent)
            .header("Referer", referer)
            .header("Origin", "https://music.migu.cn")
            .get()
            .build()
    }

    private fun String.normalizeMiguUrl(): String {
        return when {
            startsWith("http://", ignoreCase = true) -> replaceFirst("http://", "https://")
            startsWith("https://", ignoreCase = true) -> this
            startsWith("//") -> "https:$this"
            startsWith("/") -> "https://d.musicapp.migu.cn$this"
            else -> this
        }
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key]?.jsonObjectOrNull()

    private fun JsonObject.array(key: String): JsonArray? = this[key]?.jsonArrayOrNull()

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull

    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull

    private fun JsonObject.firstScalarString(vararg keys: String): String? {
        return keys.firstNotNullOfOrNull { key -> string(key)?.takeIf { it.isNotBlank() } }
    }

    private fun JsonElement.jsonObjectOrNull(): JsonObject? = runCatching { jsonObject }.getOrNull()

    private fun JsonElement.jsonArrayOrNull(): JsonArray? = runCatching { jsonArray }.getOrNull()

    private companion object {
        const val SongListPageSize = 30
        const val SongListIdPrefix = "mg_songlist__"
        const val SongSearchSwitch =
            """{"song":1,"album":0,"singer":0,"tagSong":0,"mvSong":0,"songlist":0,"bestShow":0}"""
        const val PlaylistSearchSwitch =
            """{"song":0,"album":0,"singer":0,"tagSong":0,"mvSong":0,"songlist":1,"bestShow":0}"""
        val UserAgent: String = "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/125 Mobile Safari/537.36"
    }
}
