package com.lonnnnnng.musicplayer.discovery

import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.playback.PlaybackQueue
import com.lonnnnnng.musicplayer.source.MultiSourceSearchResult
import com.lonnnnnng.musicplayer.source.OnlineListInfo
import com.lonnnnnng.musicplayer.source.OnlineListType
import com.lonnnnnng.musicplayer.source.OnlineMusicListResult
import com.lonnnnnng.musicplayer.source.SourceSearchFailure
import com.lonnnnnng.musicplayer.source.SourceSearchResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiscoverMusicControllerTest {
    @Test
    fun searchAcrossSourcesRecordsHistoryWithoutChangingQueue() = runTest {
        val queue = PlaybackQueue()
        val catalog = RecordingMusicCatalog(
            acrossResult = MultiSourceSearchResult(
                sources = listOf(SourceId("kw"), SourceId("tx")),
                page = 1,
                limit = 10,
                total = 8,
                allPage = 1,
                list = listOf(song("kw", "1"), song("tx", "2")),
                results = emptyList(),
                failures = listOf(SourceSearchFailure(SourceId("tx"), "timeout")),
            ),
        )
        val library = RecordingLibraryStore()
        val controller = DiscoverMusicController(catalog, library, queue)

        val outcome = controller.search("  hello  ", "all")

        assertEquals("hello", outcome.keyword)
        assertEquals("all", outcome.selectedSource)
        assertEquals("kw/tx", outcome.sourceLabel)
        assertEquals("; failed: tx(timeout)", outcome.failureLabel)
        assertEquals("Found 2 / 8 songs from kw/tx, page 1/1; failed: tx(timeout)", outcome.message)
        assertEquals(emptyList<MusicItem>(), queue.state.value.items)
        assertNull(queue.state.value.current)
        assertEquals(
            listOf(RecordedSearch("hello", null, 8, listOf("1", "2"))),
            library.recordedSearches,
        )
        assertEquals(listOf(AcrossSearchCall("hello", 1, 20)), catalog.acrossSearches)
    }

    @Test
    fun searchSelectedSourceRecordsSourceSpecificHistoryWithoutChangingQueue() = runTest {
        val queue = PlaybackQueue()
        val catalog = RecordingMusicCatalog(
            sourceResult = SourceSearchResult(
                source = SourceId("kw"),
                page = 1,
                limit = 10,
                total = 3,
                allPage = 1,
                list = listOf(song("kw", "kw-1")),
            ),
        )
        val library = RecordingLibraryStore()
        val controller = DiscoverMusicController(catalog, library, queue)

        val outcome = controller.search("海阔天空", "kw")

        assertEquals("kw", outcome.selectedSource)
        assertEquals("kw", outcome.sourceLabel)
        assertEquals(emptyList<MusicItem>(), queue.state.value.items)
        assertEquals(
            listOf(RecordedSearch("海阔天空", SourceId("kw"), 3, listOf("kw-1"))),
            library.recordedSearches,
        )
        assertEquals(listOf(SourceSearchCall(SourceId("kw"), "海阔天空", 1, 20)), catalog.sourceSearches)
    }

    @Test
    fun searchPassesRequestedPageAndLimitToSelectedSource() = runTest {
        val queue = PlaybackQueue()
        val catalog = RecordingMusicCatalog(
            sourceResult = SourceSearchResult(
                source = SourceId("kw"),
                page = 3,
                limit = 25,
                total = 90,
                allPage = 4,
                list = listOf(song("kw", "kw-page-3")),
            ),
        )
        val library = RecordingLibraryStore()
        val controller = DiscoverMusicController(catalog, library, queue)

        val outcome = controller.search(
            keyword = "周杰伦",
            sourceQuery = "kw",
            pageText = "3",
            limitText = "25",
        )

        assertEquals(3, outcome.page)
        assertEquals(25, outcome.limit)
        assertEquals(4, outcome.allPage)
        assertEquals("Found 1 / 90 songs from kw, page 3/4", outcome.message)
        assertEquals(emptyList<MusicItem>(), queue.state.value.items)
        assertEquals(listOf(SourceSearchCall(SourceId("kw"), "周杰伦", 3, 25)), catalog.sourceSearches)
    }

    @Test
    fun searchClampsLimitAndRejectsInvalidPage() = runTest {
        val catalog = RecordingMusicCatalog()
        val controller = DiscoverMusicController(
            catalog = catalog,
            library = RecordingLibraryStore(),
            queue = PlaybackQueue(),
        )

        controller.search("hello", "kw", pageText = "0", limitText = "500")
        val invalidPage = runCatching {
            controller.search("hello", "kw", pageText = "x", limitText = "20")
        }.exceptionOrNull()

        assertEquals(listOf(SourceSearchCall(SourceId("kw"), "hello", 1, 50)), catalog.sourceSearches)
        assertEquals("Search page must be a number", invalidPage?.message)
    }

    @Test
    fun loadLeaderboardsDefaultsToFirstSupportedSource() = runTest {
        val board = onlineList("kw", "kw__16")
        val catalog = RecordingMusicCatalog(
            leaderboardSources = listOf(SourceId("kw"), SourceId("tx")),
            onlineLists = listOf(board),
        )
        val controller = DiscoverMusicController(catalog, RecordingLibraryStore(), PlaybackQueue())

        val outcome = controller.loadLeaderboards("")

        assertEquals("kw", outcome.selectedSource)
        assertEquals(board, outcome.selected)
        assertEquals("Loaded 1 leaderboards from kw; selected Hot kw", outcome.message)
        assertEquals(listOf(OnlineListCall(SourceId("kw"), OnlineListType.LEADERBOARD)), catalog.onlineListCalls)
    }

    @Test
    fun loadLeaderboardsPrefersConfiguredDefaultSourceWhenSupported() = runTest {
        val board = onlineList("mg", "mg__20")
        val catalog = RecordingMusicCatalog(
            leaderboardSources = listOf(SourceId("kw"), SourceId("mg")),
            onlineLists = listOf(board),
        )
        val controller = DiscoverMusicController(
            catalog = catalog,
            library = RecordingLibraryStore(),
            queue = PlaybackQueue(),
            contentSourcePreferencesProvider = {
                ContentSourcePreferences(
                    orderedSourceIds = listOf("kw", "mg"),
                    enabledSourceIds = setOf("kw", "mg"),
                    defaultSourceId = "mg",
                )
            },
        )

        val outcome = controller.loadLeaderboards("")

        assertEquals("mg", outcome.selectedSource)
        assertEquals(listOf(OnlineListCall(SourceId("mg"), OnlineListType.LEADERBOARD)), catalog.onlineListCalls)
    }

    @Test
    fun loadLeaderboardMusicUpsertsSongsWithoutReplacingQueue() = runTest {
        val board = onlineList("kw", "kw__16")
        val songs = listOf(song("kw", "rank-1"), song("kw", "rank-2"))
        val queue = PlaybackQueue()
        queue.replaceAll(listOf(song("tx", "old")))
        val catalog = RecordingMusicCatalog(
            leaderboardMusicResult = OnlineMusicListResult(
                info = board,
                source = SourceId("kw"),
                page = 2,
                limit = 100,
                total = 200,
                allPage = 2,
                list = songs,
            ),
        )
        val library = RecordingLibraryStore()
        val controller = DiscoverMusicController(catalog, library, queue)

        val outcome = controller.loadLeaderboardMusic(board, pageText = "2", limitText = "500")

        assertEquals("rank-1", outcome.firstQueued?.id)
        assertEquals("Loaded 2 / 200 songs from Hot kw, page 2/2", outcome.message)
        assertEquals(listOf("old"), queue.state.value.items.map { it.id })
        assertEquals("old", queue.state.value.current?.id)
        assertEquals(listOf(listOf("rank-1", "rank-2")), library.upsertedMusic)
        assertEquals(listOf(OnlineMusicCall(SourceId("kw"), "kw__16", 2, 100)), catalog.onlineMusicCalls)
    }

    @Test
    fun loadLeaderboardMusicRejectsInvalidPage() = runTest {
        val controller = DiscoverMusicController(
            catalog = RecordingMusicCatalog(),
            library = RecordingLibraryStore(),
            queue = PlaybackQueue(),
        )

        val error = runCatching {
            controller.loadLeaderboardMusic(onlineList("kw", "kw__16"), pageText = "x", limitText = "30")
        }.exceptionOrNull()

        assertEquals("Leaderboard page must be a number", error?.message)
    }

    @Test
    fun loadSongListsDefaultsToFirstSupportedSource() = runTest {
        val songList = onlineList("kw", "kw_songlist__digest-8__2886046289", OnlineListType.SONG_LIST)
        val catalog = RecordingMusicCatalog(
            songListSources = listOf(SourceId("kw")),
            onlineLists = listOf(songList),
        )
        val controller = DiscoverMusicController(catalog, RecordingLibraryStore(), PlaybackQueue())

        val outcome = controller.loadSongLists("")

        assertEquals("kw", outcome.selectedSource)
        assertEquals(songList, outcome.selected)
        assertEquals("Loaded 1 song lists from kw; selected Hot kw", outcome.message)
        assertEquals(listOf(OnlineListCall(SourceId("kw"), OnlineListType.SONG_LIST)), catalog.onlineListCalls)
    }

    @Test
    fun loadSongListMusicUpsertsSongsWithoutReplacingQueue() = runTest {
        val songList = onlineList("kw", "kw_songlist__digest-8__2886046289", OnlineListType.SONG_LIST)
        val songs = listOf(song("kw", "list-1"), song("kw", "list-2"))
        val queue = PlaybackQueue()
        queue.replaceAll(listOf(song("tx", "old")))
        val catalog = RecordingMusicCatalog(
            songListMusicResult = OnlineMusicListResult(
                info = songList,
                source = SourceId("kw"),
                page = 2,
                limit = 30,
                total = 45,
                allPage = 2,
                list = songs,
            ),
        )
        val library = RecordingLibraryStore()
        val controller = DiscoverMusicController(catalog, library, queue)

        val outcome = controller.loadSongListMusic(songList, pageText = "2", limitText = "30")

        assertEquals("list-1", outcome.firstQueued?.id)
        assertEquals("Loaded 2 / 45 songs from Hot kw, page 2/2", outcome.message)
        assertEquals(listOf("old"), queue.state.value.items.map { it.id })
        assertEquals("old", queue.state.value.current?.id)
        assertEquals(listOf(listOf("list-1", "list-2")), library.upsertedMusic)
        assertEquals(listOf(OnlineMusicCall(SourceId("kw"), "kw_songlist__digest-8__2886046289", 2, 30)), catalog.onlineMusicCalls)
    }

    @Test
    fun loadSongListMusicRejectsInvalidPage() = runTest {
        val controller = DiscoverMusicController(
            catalog = RecordingMusicCatalog(),
            library = RecordingLibraryStore(),
            queue = PlaybackQueue(),
        )

        val error = runCatching {
            controller.loadSongListMusic(
                onlineList("kw", "kw_songlist__digest-8__2886046289", OnlineListType.SONG_LIST),
                pageText = "x",
                limitText = "30",
            )
        }.exceptionOrNull()

        assertEquals("Song list page must be a number", error?.message)
    }

    @Test
    fun savesSearchResultsAsPlaylist() = runTest {
        val library = RecordingLibraryStore()
        val controller = DiscoverMusicController(
            catalog = RecordingMusicCatalog(),
            library = library,
            queue = PlaybackQueue(),
        )

        val outcome = controller.saveSearchResultsAsPlaylist(
            keyword = " 周杰伦 ",
            results = listOf(song("kw", "one"), song("kw", "one"), song("tx", "two")),
        )

        assertEquals("search_周杰伦", outcome.playlistId)
        assertEquals("搜索：周杰伦", outcome.playlistName)
        assertEquals(2, outcome.savedCount)
        assertEquals(
            listOf(
                ReplacedPlaylist(
                    playlistId = "search_周杰伦",
                    name = "搜索：周杰伦",
                    musicIds = listOf("one", "one", "two"),
                    type = "manual",
                ),
            ),
            library.replacedPlaylists,
        )
    }

    @Test
    fun importsPublicPlaylistAndSavesAllLoadedPages() = runTest {
        val firstPage = OnlineMusicListResult(
            info = onlineList("tx", "tx_songlist__1483145148", OnlineListType.SONG_LIST),
            source = SourceId("tx"),
            page = 1,
            limit = 2,
            total = 3,
            allPage = 2,
            list = listOf(song("tx", "one"), song("tx", "two")),
        )
        val secondPage = firstPage.copy(
            page = 2,
            list = listOf(song("tx", "two"), song("tx", "three")),
        )
        val catalog = RecordingMusicCatalog(publicPlaylistMusicResults = listOf(firstPage, secondPage))
        val library = RecordingLibraryStore()
        val controller = DiscoverMusicController(catalog, library, PlaybackQueue())

        val outcome = controller.importPublicPlaylist("tx:1483145148", limitText = "2")

        assertEquals("tx", outcome.reference.source.value)
        assertEquals("1483145148", outcome.reference.providerId)
        assertEquals("Imported 3 songs from tx: Hot tx", outcome.message)
        assertEquals(
            listOf(
                PublicPlaylistMusicCall(SourceId("tx"), "1483145148", 1, 2),
                PublicPlaylistMusicCall(SourceId("tx"), "1483145148", 2, 2),
            ),
            catalog.publicPlaylistMusicCalls,
        )
        assertEquals(listOf("one", "two", "three"), library.replacedPlaylists.single().musicIds)
        assertEquals(listOf(listOf("one", "two", "three")), library.upsertedMusic)
    }

    @Test
    fun importPublicPlaylistRejectsDisabledImportSource() = runTest {
        val catalog = RecordingMusicCatalog(publicPlaylistSources = listOf(SourceId("kw")))
        val controller = DiscoverMusicController(catalog, RecordingLibraryStore(), PlaybackQueue())

        val error = runCatching {
            controller.importPublicPlaylist("tx:1483145148", limitText = "2")
        }.exceptionOrNull()

        assertEquals("公开歌单来源已停用或不支持导入：tx", error?.message)
        assertEquals(emptyList<PublicPlaylistMusicCall>(), catalog.publicPlaylistMusicCalls)
    }

    private class RecordingMusicCatalog(
        private val sourceResult: SourceSearchResult = SourceSearchResult(
            source = SourceId("kw"),
            page = 1,
            limit = 10,
            total = 0,
            allPage = 0,
            list = emptyList(),
        ),
        private val acrossResult: MultiSourceSearchResult = MultiSourceSearchResult(
            sources = listOf(SourceId("kw")),
            page = 1,
            limit = 10,
            total = 0,
            allPage = 0,
            list = emptyList(),
            results = emptyList(),
            failures = emptyList(),
        ),
        private val leaderboardSources: List<SourceId> = listOf(SourceId("kw")),
        private val songListSources: List<SourceId> = listOf(SourceId("kw")),
        private val onlineLists: List<OnlineListInfo> = emptyList(),
        private val leaderboardMusicResult: OnlineMusicListResult = OnlineMusicListResult(
            info = onlineList("kw", "kw__16"),
            source = SourceId("kw"),
            page = 1,
            limit = 30,
            total = 0,
            allPage = 0,
            list = emptyList(),
        ),
        private val songListMusicResult: OnlineMusicListResult = OnlineMusicListResult(
            info = onlineList("kw", "kw_songlist__digest-8__2886046289", OnlineListType.SONG_LIST),
            source = SourceId("kw"),
            page = 1,
            limit = 30,
            total = 0,
            allPage = 0,
            list = emptyList(),
        ),
        private val publicPlaylistMusicResults: List<OnlineMusicListResult> = emptyList(),
        private val publicPlaylistSources: List<SourceId> = listOf(SourceId("kw"), SourceId("tx"), SourceId("wy")),
    ) : MusicCatalog {
        val sourceSearches = mutableListOf<SourceSearchCall>()
        val acrossSearches = mutableListOf<AcrossSearchCall>()
        val onlineListCalls = mutableListOf<OnlineListCall>()
        val onlineMusicCalls = mutableListOf<OnlineMusicCall>()
        val publicPlaylistMusicCalls = mutableListOf<PublicPlaylistMusicCall>()

        override suspend fun search(
            source: SourceId,
            keyword: String,
            page: Int,
            limit: Int,
        ): SourceSearchResult {
            sourceSearches += SourceSearchCall(source, keyword, page, limit)
            return sourceResult
        }

        override suspend fun searchAcrossSources(
            keyword: String,
            page: Int,
            limit: Int,
        ): MultiSourceSearchResult {
            acrossSearches += AcrossSearchCall(keyword, page, limit)
            return acrossResult
        }

        override fun registeredOnlineListSources(type: OnlineListType): List<SourceId> {
            return when (type) {
                OnlineListType.LEADERBOARD -> leaderboardSources
                OnlineListType.SONG_LIST -> songListSources
            }
        }

        override suspend fun getOnlineLists(
            source: SourceId,
            type: OnlineListType,
        ): List<OnlineListInfo> {
            onlineListCalls += OnlineListCall(source, type)
            return onlineLists
        }

        override suspend fun getOnlineListMusic(
            source: SourceId,
            listId: String,
            page: Int,
            limit: Int,
        ): OnlineMusicListResult {
            onlineMusicCalls += OnlineMusicCall(source, listId, page, limit)
            return when {
                listId.startsWith("kw_songlist__") -> songListMusicResult
                else -> leaderboardMusicResult
            }
        }

        override fun registeredPublicPlaylistImportSources(): List<SourceId> {
            return publicPlaylistSources
        }

        override suspend fun getPublicPlaylistMusic(
            source: SourceId,
            providerId: String,
            page: Int,
            limit: Int,
        ): OnlineMusicListResult {
            publicPlaylistMusicCalls += PublicPlaylistMusicCall(source, providerId, page, limit)
            return publicPlaylistMusicResults
                .firstOrNull { it.source == source && it.page == page }
                ?: publicPlaylistMusicResults.firstOrNull()
                ?: songListMusicResult
        }
    }

    private class RecordingLibraryStore : DiscoveryLibraryStore {
        val recordedSearches = mutableListOf<RecordedSearch>()
        val upsertedMusic = mutableListOf<List<String>>()
        val replacedPlaylists = mutableListOf<ReplacedPlaylist>()

        override suspend fun recordSearch(
            keyword: String,
            source: SourceId?,
            resultCount: Int,
            results: List<MusicItem>,
        ) {
            recordedSearches += RecordedSearch(
                keyword = keyword,
                source = source,
                resultCount = resultCount,
                resultIds = results.map { it.id },
            )
        }

        override suspend fun upsertMusic(music: List<MusicItem>) {
            upsertedMusic += music.map { it.id }
        }

        override suspend fun replacePlaylistMusic(
            playlistId: String,
            name: String,
            music: List<MusicItem>,
            type: String,
        ) {
            replacedPlaylists += ReplacedPlaylist(
                playlistId = playlistId,
                name = name,
                musicIds = music.map { it.id },
                type = type,
            )
        }
    }

    private data class RecordedSearch(
        val keyword: String,
        val source: SourceId?,
        val resultCount: Int,
        val resultIds: List<String>,
    )

    private data class ReplacedPlaylist(
        val playlistId: String,
        val name: String,
        val musicIds: List<String>,
        val type: String,
    )

    private data class SourceSearchCall(
        val source: SourceId,
        val keyword: String,
        val page: Int,
        val limit: Int,
    )

    private data class AcrossSearchCall(
        val keyword: String,
        val page: Int,
        val limit: Int,
    )

    private data class OnlineListCall(
        val source: SourceId,
        val type: OnlineListType,
    )

    private data class OnlineMusicCall(
        val source: SourceId,
        val listId: String,
        val page: Int,
        val limit: Int,
    )

    private data class PublicPlaylistMusicCall(
        val source: SourceId,
        val providerId: String,
        val page: Int,
        val limit: Int,
    )

    private fun song(
        source: String,
        id: String,
    ) = MusicItem(
        id = id,
        source = SourceId(source),
        name = "Song $id",
        singers = listOf("Singer"),
    )

    private companion object {
        fun onlineList(
            source: String,
            id: String,
            type: OnlineListType = OnlineListType.LEADERBOARD,
        ) = OnlineListInfo(
            id = id,
            source = SourceId(source),
            type = type,
            title = "Hot $source",
            providerId = id,
        )
    }
}
