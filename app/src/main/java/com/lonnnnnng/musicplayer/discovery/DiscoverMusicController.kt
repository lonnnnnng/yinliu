package com.lonnnnnng.musicplayer.discovery

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.MusicLibraryRepository
import com.lonnnnnng.musicplayer.playback.PlaybackQueue
import com.lonnnnnng.musicplayer.source.MultiSourceSearchResult
import com.lonnnnnng.musicplayer.source.OnlineListInfo
import com.lonnnnnng.musicplayer.source.OnlineListType
import com.lonnnnnng.musicplayer.source.OnlineMusicListResult
import com.lonnnnnng.musicplayer.source.PublicPlaylistImportParser
import com.lonnnnnng.musicplayer.source.SourceRegistry
import com.lonnnnnng.musicplayer.source.SourceSearchResult

class DiscoverMusicController(
    private val catalog: MusicCatalog,
    private val library: DiscoveryLibraryStore,
    private val queue: PlaybackQueue,
    private val contentSourcePreferencesProvider: () -> ContentSourcePreferences = { ContentSourcePreferences() },
) {
    suspend fun search(
        keyword: String,
        sourceQuery: String,
        pageText: String = "1",
        limitText: String = "20",
    ): SearchOutcome {
        val trimmedKeyword = keyword.trim()
        require(trimmedKeyword.isNotBlank()) { "Search keyword is required" }
        val selectedSource = sourceQuery.trim().ifBlank { AllSources }
        val page = pageText.toIntOrNull()?.coerceAtLeast(1)
            ?: error("Search page must be a number")
        val limit = limitText.toIntOrNull()?.coerceIn(1, 50)
            ?: error("Search limit must be 1..50")

        val resultList: List<MusicItem>
        val total: Int
        val allPage: Int
        val sourceLabel: String
        val failureLabel: String
        if (selectedSource.equals(AllSources, ignoreCase = true)) {
            val result = catalog.searchAcrossSources(trimmedKeyword, page = page, limit = limit)
            resultList = result.list
            total = result.total
            allPage = result.allPage
            sourceLabel = result.sources.joinToString("/") { it.value }
            failureLabel = result.failures
                .takeIf { it.isNotEmpty() }
                ?.joinToString(prefix = "; failed: ") { "${it.source.value}(${it.message})" }
                .orEmpty()
            library.recordSearch(
                keyword = trimmedKeyword,
                source = null,
                resultCount = result.total,
                results = result.list,
            )
        } else {
            val result = catalog.search(SourceId(selectedSource), trimmedKeyword, page = page, limit = limit)
            resultList = result.list
            total = result.total
            allPage = result.allPage
            sourceLabel = result.source.value
            failureLabel = ""
            library.recordSearch(
                keyword = trimmedKeyword,
                source = result.source,
                resultCount = result.total,
                results = result.list,
            )
        }

        val firstQueued = resultList.firstOrNull()

        return SearchOutcome(
            keyword = trimmedKeyword,
            selectedSource = selectedSource,
            page = page,
            limit = limit,
            results = resultList,
            total = total,
            allPage = allPage,
            sourceLabel = sourceLabel,
            failureLabel = failureLabel,
            firstQueued = firstQueued,
        )
    }

    suspend fun loadLeaderboards(sourceQuery: String): LeaderboardListOutcome {
        val selectedSource = sourceQuery.trim().ifBlank {
            preferredOnlineListSource(OnlineListType.LEADERBOARD)
        }
        val lists = catalog.getOnlineLists(
            source = SourceId(selectedSource),
            type = OnlineListType.LEADERBOARD,
        )
        return LeaderboardListOutcome(
            selectedSource = selectedSource,
            lists = lists,
            selected = lists.firstOrNull(),
        )
    }

    suspend fun loadLeaderboardMusic(
        board: OnlineListInfo,
        pageText: String,
        limitText: String,
    ): LeaderboardMusicOutcome {
        val page = pageText.toIntOrNull()?.coerceAtLeast(1)
            ?: error("Leaderboard page must be a number")
        val limit = limitText.toIntOrNull()?.coerceIn(1, 100)
            ?: error("Leaderboard limit must be 1..100")
        val result = catalog.getOnlineListMusic(
            source = board.source,
            listId = board.id,
            page = page,
            limit = limit,
        )

        val firstQueued = result.list.firstOrNull()
        if (result.list.isNotEmpty()) {
            library.upsertMusic(result.list)
        }

        return LeaderboardMusicOutcome(
            result = result,
            firstQueued = firstQueued,
        )
    }

    suspend fun loadSongLists(sourceQuery: String): SongListListOutcome {
        val selectedSource = sourceQuery.trim().ifBlank {
            preferredOnlineListSource(OnlineListType.SONG_LIST)
        }
        val lists = catalog.getOnlineLists(
            source = SourceId(selectedSource),
            type = OnlineListType.SONG_LIST,
        )
        return SongListListOutcome(
            selectedSource = selectedSource,
            lists = lists,
            selected = lists.firstOrNull(),
        )
    }

    suspend fun loadSongListMusic(
        songList: OnlineListInfo,
        pageText: String,
        limitText: String,
    ): SongListMusicOutcome {
        val page = pageText.toIntOrNull()?.coerceAtLeast(1)
            ?: error("Song list page must be a number")
        val limit = limitText.toIntOrNull()?.coerceIn(1, 100)
            ?: error("Song list limit must be 1..100")
        val result = catalog.getOnlineListMusic(
            source = songList.source,
            listId = songList.id,
            page = page,
            limit = limit,
        )

        val firstQueued = result.list.firstOrNull()
        if (result.list.isNotEmpty()) {
            library.upsertMusic(result.list)
        }

        return SongListMusicOutcome(
            result = result,
            firstQueued = firstQueued,
        )
    }

    suspend fun saveOnlineListAsPlaylist(result: OnlineMusicListResult): SaveOnlineListOutcome {
        require(result.list.isNotEmpty()) { "Online list has no songs to save" }
        val playlistId = result.info.localPlaylistId()
        val playlistName = result.info.title.ifBlank { "Online ${result.info.type.name.lowercase()}" }
        library.replacePlaylistMusic(
            playlistId = playlistId,
            name = playlistName,
            music = result.list,
            type = "manual",
        )
        return SaveOnlineListOutcome(
            playlistId = playlistId,
            playlistName = playlistName,
            savedCount = result.list.distinctBy { it.source.value + ":" + it.id }.size,
        )
    }

    suspend fun saveSearchResultsAsPlaylist(
        keyword: String,
        results: List<MusicItem>,
    ): SaveOnlineListOutcome {
        val trimmedKeyword = keyword.trim()
        require(trimmedKeyword.isNotBlank()) { "Search keyword is required" }
        require(results.isNotEmpty()) { "Search result has no songs to save" }
        val playlistId = "search_${trimmedKeyword.stablePlaylistIdPart()}"
        val playlistName = "搜索：$trimmedKeyword"
        library.replacePlaylistMusic(
            playlistId = playlistId,
            name = playlistName,
            music = results,
            type = "manual",
        )
        return SaveOnlineListOutcome(
            playlistId = playlistId,
            playlistName = playlistName,
            savedCount = results.distinctBy { it.source.value + ":" + it.id }.size,
        )
    }

    suspend fun importPublicPlaylist(input: String, limitText: String = "100"): PublicPlaylistImportOutcome {
        val reference = PublicPlaylistImportParser.parse(input)
        require(reference.source in catalog.registeredPublicPlaylistImportSources()) {
            "公开歌单来源已停用或不支持导入：${reference.source.value}"
        }
        val limit = limitText.toIntOrNull()?.coerceIn(1, 100)
            ?: error("Import limit must be 1..100")
        val firstResult = catalog.getPublicPlaylistMusic(
            source = reference.source,
            providerId = reference.providerId,
            page = 1,
            limit = limit,
        )
        val pages = mutableListOf(firstResult)
        var currentResult = firstResult
        while (
            currentResult.page < currentResult.allPage &&
            pages.size < MaxPublicPlaylistImportPages
        ) {
            currentResult = catalog.getPublicPlaylistMusic(
                source = reference.source,
                providerId = reference.providerId,
                page = currentResult.page + 1,
                limit = limit,
            )
            pages += currentResult
        }
        val result = pages.last().copy(
            list = pages
                .flatMap { it.list }
                .distinctBy { "${it.source.value}:${it.id}" },
            page = pages.last().page,
            total = pages.maxOfOrNull { it.total } ?: pages.sumOf { it.list.size },
            allPage = pages.maxOfOrNull { it.allPage } ?: pages.last().allPage,
        )
        val saveOutcome = saveOnlineListAsPlaylist(result)
        if (result.list.isNotEmpty()) {
            library.upsertMusic(result.list)
        }
        return PublicPlaylistImportOutcome(
            reference = reference,
            result = result,
            saveOutcome = saveOutcome,
        )
    }

    private companion object {
        const val AllSources = "all"
        const val MaxPublicPlaylistImportPages = 30
    }

    private fun preferredOnlineListSource(type: OnlineListType): String {
        val supportedSources = catalog.registeredOnlineListSources(type)
        val preferred = contentSourcePreferencesProvider()
            .sanitized(supportedSources)
            .defaultSourceId
        return supportedSources.firstOrNull { it.value == preferred }?.value
            ?: supportedSources.firstOrNull()?.value
            ?: error("没有启用支持${type.displayName()}的内容来源")
    }
}

private fun OnlineListType.displayName(): String {
    return when (this) {
        OnlineListType.LEADERBOARD -> "排行榜"
        OnlineListType.SONG_LIST -> "歌单"
    }
}

private fun OnlineListInfo.localPlaylistId(): String {
    val stableId = id.stablePlaylistIdPart()
        .ifBlank { providerId.ifBlank { title }.stablePlaylistIdPart() }
    return "online_${source.value}_${type.name.lowercase()}_$stableId"
}

private fun String.stablePlaylistIdPart(): String {
    return map { char -> if (char.isLetterOrDigit()) char else '_' }
        .joinToString(separator = "")
        .trim('_')
        .ifBlank { "list" }
        .take(80)
}

interface MusicCatalog {
    suspend fun search(
        source: SourceId,
        keyword: String,
        page: Int,
        limit: Int,
    ): SourceSearchResult

    suspend fun searchAcrossSources(
        keyword: String,
        page: Int,
        limit: Int,
    ): MultiSourceSearchResult

    fun registeredOnlineListSources(type: OnlineListType): List<SourceId>

    suspend fun getOnlineLists(
        source: SourceId,
        type: OnlineListType,
    ): List<OnlineListInfo>

    suspend fun getOnlineListMusic(
        source: SourceId,
        listId: String,
        page: Int,
        limit: Int,
    ): OnlineMusicListResult

    fun registeredPublicPlaylistImportSources(): List<SourceId>

    suspend fun getPublicPlaylistMusic(
        source: SourceId,
        providerId: String,
        page: Int,
        limit: Int,
    ): OnlineMusicListResult
}

class SourceRegistryMusicCatalog(
    private val sourceRegistry: SourceRegistry,
) : MusicCatalog {
    override suspend fun search(
        source: SourceId,
        keyword: String,
        page: Int,
        limit: Int,
    ): SourceSearchResult {
        return sourceRegistry.searchMusic(source = source, keyword = keyword, page = page, limit = limit)
    }

    override suspend fun searchAcrossSources(
        keyword: String,
        page: Int,
        limit: Int,
    ): MultiSourceSearchResult {
        return sourceRegistry.searchMusicAcrossSources(keyword = keyword, page = page, limit = limit)
    }

    override fun registeredOnlineListSources(type: OnlineListType): List<SourceId> {
        return sourceRegistry.registeredOnlineListSources(type)
    }

    override suspend fun getOnlineLists(
        source: SourceId,
        type: OnlineListType,
    ): List<OnlineListInfo> {
        return sourceRegistry.getOnlineLists(source = source, type = type)
    }

    override suspend fun getOnlineListMusic(
        source: SourceId,
        listId: String,
        page: Int,
        limit: Int,
    ): OnlineMusicListResult {
        return sourceRegistry.getOnlineListMusic(
            source = source,
            listId = listId,
            page = page,
            limit = limit,
        )
    }

    override fun registeredPublicPlaylistImportSources(): List<SourceId> {
        return sourceRegistry.registeredPublicPlaylistImportSources()
    }

    override suspend fun getPublicPlaylistMusic(
        source: SourceId,
        providerId: String,
        page: Int,
        limit: Int,
    ): OnlineMusicListResult {
        return sourceRegistry.getPublicPlaylistMusic(
            source = source,
            providerId = providerId,
            page = page,
            limit = limit,
        )
    }
}

interface DiscoveryLibraryStore {
    suspend fun recordSearch(
        keyword: String,
        source: SourceId?,
        resultCount: Int,
        results: List<MusicItem>,
    )

    suspend fun upsertMusic(music: List<MusicItem>)

    suspend fun replacePlaylistMusic(
        playlistId: String,
        name: String,
        music: List<MusicItem>,
        type: String,
    )
}

class RepositoryDiscoveryLibraryStore(
    private val repository: MusicLibraryRepository,
) : DiscoveryLibraryStore {
    override suspend fun recordSearch(
        keyword: String,
        source: SourceId?,
        resultCount: Int,
        results: List<MusicItem>,
    ) {
        repository.recordSearch(
            keyword = keyword,
            source = source,
            resultCount = resultCount,
            results = results,
        )
    }

    override suspend fun upsertMusic(music: List<MusicItem>) {
        repository.upsertMusic(music)
    }

    override suspend fun replacePlaylistMusic(
        playlistId: String,
        name: String,
        music: List<MusicItem>,
        type: String,
    ) {
        repository.replacePlaylistMusic(
            playlistId = playlistId,
            name = name,
            music = music,
            type = type,
        )
    }
}

data class SearchOutcome(
    val keyword: String,
    val selectedSource: String,
    val page: Int,
    val limit: Int,
    val results: List<MusicItem>,
    val total: Int,
    val allPage: Int,
    val sourceLabel: String,
    val failureLabel: String,
    val firstQueued: MusicItem?,
) {
    val message: String
        get() = "Found ${results.size} / $total songs from $sourceLabel, page $page/${allPage.coerceAtLeast(1)}$failureLabel"
}

data class LeaderboardListOutcome(
    val selectedSource: String,
    val lists: List<OnlineListInfo>,
    val selected: OnlineListInfo?,
) {
    val message: String
        get() = if (lists.isEmpty()) {
            "No leaderboards from $selectedSource"
        } else {
            "Loaded ${lists.size} leaderboards from $selectedSource; selected ${lists.first().title}"
        }
}

data class LeaderboardMusicOutcome(
    val result: OnlineMusicListResult,
    val firstQueued: MusicItem?,
) {
    val message: String
        get() = "Loaded ${result.list.size} / ${result.total} songs from ${result.info.title}, page ${result.page}/${result.allPage}"
}

data class SongListListOutcome(
    val selectedSource: String,
    val lists: List<OnlineListInfo>,
    val selected: OnlineListInfo?,
) {
    val message: String
        get() = if (lists.isEmpty()) {
            "No song lists from $selectedSource"
        } else {
            "Loaded ${lists.size} song lists from $selectedSource; selected ${lists.first().title}"
        }
}

data class SongListMusicOutcome(
    val result: OnlineMusicListResult,
    val firstQueued: MusicItem?,
) {
    val message: String
        get() = "Loaded ${result.list.size} / ${result.total} songs from ${result.info.title}, page ${result.page}/${result.allPage}"
}

data class SaveOnlineListOutcome(
    val playlistId: String,
    val playlistName: String,
    val savedCount: Int,
) {
    val message: String
        get() = "Saved $savedCount songs to playlist: $playlistName"
}

data class PublicPlaylistImportOutcome(
    val reference: com.lonnnnnng.musicplayer.source.PublicPlaylistReference,
    val result: OnlineMusicListResult,
    val saveOutcome: SaveOnlineListOutcome,
) {
    val message: String
        get() = "Imported ${saveOutcome.savedCount} songs from ${reference.source.value}: ${saveOutcome.playlistName}"
}
