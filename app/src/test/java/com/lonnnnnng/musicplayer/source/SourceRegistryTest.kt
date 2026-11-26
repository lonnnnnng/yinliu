package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceRegistryTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun candidateTimeoutAndSearchDepthUseConfiguredValues() = runTest {
        var requestedLimit = 0
        var cancelled = false
        val source = object : SourceSdk {
            override val source = SourceId("tx")
            override suspend fun searchMusic(keyword: String, page: Int, limit: Int): SourceSearchResult {
                requestedLimit = limit
                try { awaitCancellation() } finally { cancelled = true }
            }
        }
        SourceRegistry(listOf(source), resolveSettingsProvider = {
            MusicResolveSettings(alternateSearchTimeoutSeconds = 2, alternateSearchResultLimit = 25)
        }).findAlternatives(song("kw", "original"), listOf(source.source))
        assertEquals(25, requestedLimit)
        assertEquals(2_000L, testScheduler.currentTime)
        assertEquals(true, cancelled)
    }
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun slowCandidatePlatformTimesOutWithoutDiscardingFastResults() = runTest {
        var cancelled=false
        val slow=object:SourceSdk {
            override val source=SourceId("tx")
            override suspend fun searchMusic(keyword:String,page:Int,limit:Int):SourceSearchResult {
                try {awaitCancellation()} finally {cancelled=true}
            }
        }
        val fast=RecordingSourceSdk("wy",listOf(song("wy","fast")))
        val result=SourceRegistry(listOf(slow,fast)).findAlternatives(song("kw","original"),listOf(slow.source,fast.source))
        assertEquals(listOf("fast"),result.map {it.id})
        assertEquals(5_000L,testScheduler.currentTime)
        assertEquals(true,cancelled)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun parentCancellationStopsAllCandidateSearches() = runTest {
        val cancelled=mutableSetOf<String>()
        val sources=listOf("tx","wy").map {id->object:SourceSdk {
            override val source=SourceId(id)
            override suspend fun searchMusic(keyword:String,page:Int,limit:Int):SourceSearchResult {
                try {awaitCancellation()} finally {cancelled+=id}
            }
        }}
        val job=launch {SourceRegistry(sources).findAlternatives(song("kw","original"),sources.map {it.source})}
        runCurrent()
        job.cancelAndJoin()
        assertEquals(setOf("tx","wy"),cancelled)
    }

    @Test
    fun exposesRegisteredSourcesInOrder() {
        val registry = SourceRegistry(
            listOf(
                RecordingSourceSdk("kw", emptyList()),
                RecordingSourceSdk("tx", emptyList()),
            ),
        )

        assertEquals(listOf(SourceId("kw"), SourceId("tx")), registry.registeredSources)
    }

    @Test
    fun searchesAcrossSourcesAndKeepsPartialFailures() = runTest {
        val kw = RecordingSourceSdk("kw", listOf(song("kw", "kw-1")), total = 12, allPage = 2)
        val tx = RecordingSourceSdk("tx", listOf(song("tx", "tx-1")), total = 8, allPage = 1)
        val failing = FailingSourceSdk("wy", RuntimeException("network down"))
        val registry = SourceRegistry(listOf(kw, tx, failing))

        val result = registry.searchMusicAcrossSources(
            keyword = "hello",
            sourceIds = listOf(SourceId("tx"), SourceId("tx"), SourceId("kw"), SourceId("wy")),
            page = 2,
            limit = 5,
        )

        assertEquals(listOf(SourceId("tx"), SourceId("kw"), SourceId("wy")), result.sources)
        assertEquals(2, result.page)
        assertEquals(5, result.limit)
        assertEquals(20, result.total)
        assertEquals(2, result.allPage)
        assertEquals(listOf("tx-1", "kw-1"), result.list.map { it.id })
        assertEquals(listOf("hello"), tx.searches)
        assertEquals(listOf("hello"), kw.searches)
        assertEquals(listOf("hello"), failing.searches)
        assertEquals(listOf(SourceId("wy")), result.failures.map { it.source })
        assertEquals("network down", result.failures.single().message)
    }

    @Test
    fun respectsContentSourcePreferencesForSearchAndOnlineLists() = runTest {
        val kwLeaderboard = onlineList("kw", "kw__16", "16")
        val mgLeaderboard = onlineList("mg", "mg__20", "20")
        val kw = RecordingSourceSdk(
            source = "kw",
            songs = listOf(song("kw", "kw-1")),
            onlineLists = mapOf(OnlineListType.LEADERBOARD to listOf(kwLeaderboard)),
        )
        val tx = RecordingSourceSdk("tx", listOf(song("tx", "tx-1")))
        val mg = RecordingSourceSdk(
            source = "mg",
            songs = listOf(song("mg", "mg-1")),
            onlineLists = mapOf(OnlineListType.LEADERBOARD to listOf(mgLeaderboard)),
        )
        var preferences = ContentSourcePreferences(
            orderedSourceIds = listOf("mg", "tx", "kw"),
            enabledSourceIds = setOf("mg", "kw"),
            defaultSourceId = "mg",
        )
        val registry = SourceRegistry(listOf(kw, tx, mg), preferencesProvider = { preferences })

        val defaultResult = registry.searchMusic("hello")
        val acrossResult = registry.searchMusicAcrossSources("hello")
        val leaderboardSources = registry.registeredOnlineListSources(OnlineListType.LEADERBOARD)
        val disabledError = runCatching {
            registry.searchMusic(SourceId("tx"), "hello")
        }.exceptionOrNull()
        preferences = preferences.withEnabled(SourceId("mg"), enabled = false, availableSources = registry.allSources)

        assertEquals("mg", defaultResult.source.value)
        assertEquals(listOf(SourceId("mg"), SourceId("kw")), acrossResult.sources)
        assertEquals(listOf("mg-1", "kw-1"), acrossResult.list.map { it.id })
        assertEquals(listOf(SourceId("mg"), SourceId("kw")), leaderboardSources)
        assertEquals("Content source is disabled: tx", disabledError?.message)
        assertEquals(listOf(SourceId("kw")), registry.registeredSources)
    }

    @Test
    fun findsAlternativesFromRequestedSourcesOnly() = runTest {
        val kw = RecordingSourceSdk("kw", listOf(song("kw", "kw-1")))
        val tx = RecordingSourceSdk("tx", listOf(song("tx", "tx-1")))
        val wy = RecordingSourceSdk("wy", listOf(song("wy", "wy-1")))
        val registry = SourceRegistry(listOf(kw, tx, wy))

        val alternatives = registry.findAlternatives(
            music = song("kw", "original"),
            targetSources = listOf(SourceId("tx"), SourceId("tx"), SourceId("kw")),
        )

        assertEquals(listOf("tx-1"), alternatives.map { it.id })
        assertEquals(emptyList<String>(), kw.searches)
        assertEquals(listOf("Song Singer"), tx.searches)
        assertEquals(emptyList<String>(), wy.searches)
    }

    @Test
    fun exposesOnlySourcesThatSupportRequestedOnlineListType() {
        val kwLeaderboard = onlineList("kw", "kw__16", "16")
        val txSongList = onlineList(
            source = "tx",
            id = "tx_songlist__daily",
            providerId = "daily",
            type = OnlineListType.SONG_LIST,
        )
        val kw = RecordingSourceSdk(
            source = "kw",
            songs = emptyList(),
            onlineLists = mapOf(OnlineListType.LEADERBOARD to listOf(kwLeaderboard)),
        )
        val tx = RecordingSourceSdk(
            source = "tx",
            songs = emptyList(),
            onlineLists = mapOf(OnlineListType.SONG_LIST to listOf(txSongList)),
        )
        val registry = SourceRegistry(listOf(kw, tx))

        assertEquals(
            listOf(SourceId("kw")),
            registry.registeredOnlineListSources(OnlineListType.LEADERBOARD),
        )
        assertEquals(
            listOf(SourceId("tx")),
            registry.registeredOnlineListSources(OnlineListType.SONG_LIST),
        )
    }

    @Test
    fun delegatesOnlineListMetadataToSelectedSource() = runTest {
        val kwLeaderboard = onlineList("kw", "kw__16", "16")
        val kw = RecordingSourceSdk(
            source = "kw",
            songs = emptyList(),
            onlineLists = mapOf(OnlineListType.LEADERBOARD to listOf(kwLeaderboard)),
        )
        val registry = SourceRegistry(listOf(kw))

        val lists = registry.getOnlineLists(SourceId("kw"), OnlineListType.LEADERBOARD)

        assertEquals(listOf(kwLeaderboard), lists)
        assertEquals(listOf(OnlineListType.LEADERBOARD), kw.onlineListRequests)
    }

    @Test
    fun delegatesSongListMetadataToSelectedSource() = runTest {
        val kwSongList = onlineList(
            source = "kw",
            id = "kw_songlist__digest-8__2886046289",
            providerId = "digest-8__2886046289",
            type = OnlineListType.SONG_LIST,
        )
        val kw = RecordingSourceSdk(
            source = "kw",
            songs = emptyList(),
            onlineLists = mapOf(OnlineListType.SONG_LIST to listOf(kwSongList)),
        )
        val registry = SourceRegistry(listOf(kw))

        val lists = registry.getOnlineLists(SourceId("kw"), OnlineListType.SONG_LIST)

        assertEquals(listOf(kwSongList), lists)
        assertEquals(listOf(OnlineListType.SONG_LIST), kw.onlineListRequests)
    }

    @Test
    fun delegatesOnlineListMusicToSelectedSource() = runTest {
        val kwLeaderboard = onlineList("kw", "kw__16", "16")
        val musicResult = OnlineMusicListResult(
            info = kwLeaderboard,
            source = SourceId("kw"),
            page = 2,
            limit = 30,
            total = 99,
            allPage = 4,
            list = listOf(song("kw", "kw-song-1")),
        )
        val kw = RecordingSourceSdk(
            source = "kw",
            songs = emptyList(),
            onlineMusicResult = musicResult,
        )
        val registry = SourceRegistry(listOf(kw))

        val result = registry.getOnlineListMusic(
            source = SourceId("kw"),
            listId = "kw__16",
            page = 2,
            limit = 30,
        )

        assertEquals(musicResult, result)
        assertEquals(listOf(OnlineMusicRequest("kw__16", 2, 30)), kw.onlineMusicRequests)
    }

    @Test
    fun delegatesSongListMusicToSelectedSource() = runTest {
        val kwSongList = onlineList(
            source = "kw",
            id = "kw_songlist__digest-8__2886046289",
            providerId = "digest-8__2886046289",
            type = OnlineListType.SONG_LIST,
        )
        val musicResult = OnlineMusicListResult(
            info = kwSongList,
            source = SourceId("kw"),
            page = 1,
            limit = 30,
            total = 2,
            allPage = 1,
            list = listOf(song("kw", "kw-list-song-1")),
        )
        val kw = RecordingSourceSdk(
            source = "kw",
            songs = emptyList(),
            onlineMusicResult = musicResult,
        )
        val registry = SourceRegistry(listOf(kw))

        val result = registry.getOnlineListMusic(
            source = SourceId("kw"),
            listId = "kw_songlist__digest-8__2886046289",
            page = 1,
            limit = 30,
        )

        assertEquals(musicResult, result)
        assertEquals(
            listOf(OnlineMusicRequest("kw_songlist__digest-8__2886046289", 1, 30)),
            kw.onlineMusicRequests,
        )
    }

    @Test
    fun exposesPublicPlaylistImportSourcesAndDelegatesImport() = runTest {
        val txSongList = onlineList(
            source = "tx",
            id = "tx_songlist__1483145148",
            providerId = "1483145148",
            type = OnlineListType.SONG_LIST,
        )
        val musicResult = OnlineMusicListResult(
            info = txSongList,
            source = SourceId("tx"),
            page = 1,
            limit = 100,
            total = 1,
            allPage = 1,
            list = listOf(song("tx", "tx-list-song-1")),
        )
        val kw = RecordingSourceSdk(source = "kw", songs = emptyList())
        val tx = RecordingSourceSdk(
            source = "tx",
            songs = emptyList(),
            supportsPublicPlaylistImport = true,
            publicPlaylistMusicResult = musicResult,
        )
        val registry = SourceRegistry(listOf(kw, tx))

        val result = registry.getPublicPlaylistMusic(
            source = SourceId("tx"),
            providerId = "1483145148",
            page = 1,
            limit = 100,
        )

        assertEquals(listOf(SourceId("tx")), registry.registeredPublicPlaylistImportSources())
        assertEquals(musicResult, result)
        assertEquals(
            listOf(PublicPlaylistMusicRequest("1483145148", 1, 100)),
            tx.publicPlaylistMusicRequests,
        )
    }

    private class RecordingSourceSdk(
        source: String,
        private val songs: List<MusicItem>,
        private val total: Int = songs.size,
        private val allPage: Int = 1,
        private val onlineLists: Map<OnlineListType, List<OnlineListInfo>> = emptyMap(),
        private val onlineMusicResult: OnlineMusicListResult? = null,
        private val supportsPublicPlaylistImport: Boolean = false,
        private val publicPlaylistMusicResult: OnlineMusicListResult? = null,
    ) : SourceSdk {
        override val source = SourceId(source)
        val searches = mutableListOf<String>()
        val onlineListRequests = mutableListOf<OnlineListType>()
        val onlineMusicRequests = mutableListOf<OnlineMusicRequest>()
        val publicPlaylistMusicRequests = mutableListOf<PublicPlaylistMusicRequest>()

        override suspend fun searchMusic(
            keyword: String,
            page: Int,
            limit: Int,
        ): SourceSearchResult {
            searches += keyword
            return SourceSearchResult(
                source = source,
                page = page,
                limit = limit,
                total = total,
                allPage = allPage,
                list = songs,
            )
        }

        override fun supportsOnlineList(type: OnlineListType): Boolean {
            return onlineLists.containsKey(type)
        }

        override suspend fun getOnlineLists(type: OnlineListType): List<OnlineListInfo> {
            onlineListRequests += type
            return onlineLists[type] ?: emptyList()
        }

        override suspend fun getOnlineListMusic(
            listId: String,
            page: Int,
            limit: Int,
        ): OnlineMusicListResult {
            onlineMusicRequests += OnlineMusicRequest(listId, page, limit)
            return onlineMusicResult ?: error("No online music result")
        }

        override fun supportsPublicPlaylistImport(): Boolean {
            return supportsPublicPlaylistImport
        }

        override suspend fun getPublicPlaylistMusic(
            providerId: String,
            page: Int,
            limit: Int,
        ): OnlineMusicListResult {
            publicPlaylistMusicRequests += PublicPlaylistMusicRequest(providerId, page, limit)
            return publicPlaylistMusicResult ?: error("No public playlist music result")
        }
    }

    private class FailingSourceSdk(
        source: String,
        private val error: Throwable,
    ) : SourceSdk {
        override val source = SourceId(source)
        val searches = mutableListOf<String>()

        override suspend fun searchMusic(
            keyword: String,
            page: Int,
            limit: Int,
        ): SourceSearchResult {
            searches += keyword
            throw error
        }
    }

    private data class OnlineMusicRequest(
        val listId: String,
        val page: Int,
        val limit: Int,
    )

    private data class PublicPlaylistMusicRequest(
        val providerId: String,
        val page: Int,
        val limit: Int,
    )

    private fun onlineList(
        source: String,
        id: String,
        providerId: String,
        type: OnlineListType = OnlineListType.LEADERBOARD,
    ) = OnlineListInfo(
        id = id,
        source = SourceId(source),
        type = type,
        title = "Hot songs",
        providerId = providerId,
    )

    private fun song(
        source: String,
        id: String,
    ) = MusicItem(
        id = id,
        source = SourceId(source),
        name = "Song",
        singers = listOf("Singer"),
    )
}
