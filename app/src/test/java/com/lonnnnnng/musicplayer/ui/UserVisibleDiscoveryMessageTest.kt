package com.lonnnnnng.musicplayer.ui

import com.lonnnnnng.musicplayer.discovery.LeaderboardListOutcome
import com.lonnnnnng.musicplayer.discovery.LeaderboardMusicOutcome
import com.lonnnnnng.musicplayer.discovery.PublicPlaylistImportOutcome
import com.lonnnnnng.musicplayer.discovery.SaveOnlineListOutcome
import com.lonnnnnng.musicplayer.discovery.SearchOutcome
import com.lonnnnnng.musicplayer.discovery.SongListListOutcome
import com.lonnnnnng.musicplayer.discovery.SongListMusicOutcome
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.source.OnlineListInfo
import com.lonnnnnng.musicplayer.source.OnlineListType
import com.lonnnnnng.musicplayer.source.OnlineMusicListResult
import com.lonnnnnng.musicplayer.source.PublicPlaylistReference
import org.junit.Assert.assertEquals
import org.junit.Test

class UserVisibleDiscoveryMessageTest {
    @Test
    fun searchOutcomeUsesChineseStatusText() {
        val outcome = SearchOutcome(
            keyword = "hello",
            selectedSource = "all",
            page = 2,
            limit = 20,
            results = listOf(song("1"), song("2")),
            total = 8,
            allPage = 4,
            sourceLabel = "kw/tx",
            failureLabel = "; failed: tx(timeout)",
            firstQueued = null,
        )

        assertEquals(
            "找到 2 / 8 首歌曲，来源 KW/TX，上拉继续加载；失败：tx(timeout)",
            outcome.toUserVisibleMessage(),
        )
    }

    @Test
    fun onlineListOutcomesUseChineseStatusText() {
        val list = OnlineListInfo(
            id = "hot",
            source = SourceId("kw"),
            type = OnlineListType.LEADERBOARD,
            title = "热歌榜",
            providerId = "hot",
        )
        val musicResult = OnlineMusicListResult(
            source = SourceId("kw"),
            info = list,
            list = listOf(song("1"), song("2")),
            page = 1,
            limit = 20,
            total = 88,
            allPage = 5,
        )

        assertEquals(
            "已加载 1 个排行榜，来源 KW；默认选中 热歌榜",
            LeaderboardListOutcome("kw", listOf(list), list).toUserVisibleMessage(),
        )
        assertEquals(
            "已从 热歌榜 加载 2 / 88 首歌曲，上拉继续加载",
            LeaderboardMusicOutcome(musicResult, firstQueued = null).toUserVisibleMessage(),
        )
        assertEquals(
            "已加载 1 个歌单，来源 KW；默认选中 热歌榜",
            SongListListOutcome("kw", listOf(list), list).toUserVisibleMessage(),
        )
        assertEquals(
            "已从 热歌榜 加载 2 / 88 首歌曲，上拉继续加载",
            SongListMusicOutcome(musicResult, firstQueued = null).toUserVisibleMessage(),
        )
    }

    @Test
    fun publicPlaylistImportOutcomeUsesChineseStatusText() {
        val list = OnlineListInfo(
            id = "playlist",
            source = SourceId("tx"),
            type = OnlineListType.SONG_LIST,
            title = "公开歌单",
            providerId = "123",
        )
        val result = OnlineMusicListResult(
            source = SourceId("tx"),
            info = list,
            list = listOf(song("1"), song("2"), song("3")),
            page = 1,
            limit = 100,
            total = 3,
            allPage = 1,
        )
        val outcome = PublicPlaylistImportOutcome(
            reference = PublicPlaylistReference(SourceId("tx"), "123", "https://y.qq.com/n/ryqq/playlist/123"),
            result = result,
            saveOutcome = SaveOnlineListOutcome(
                playlistId = "online_tx_song_list_123",
                playlistName = "公开歌单",
                savedCount = 3,
            ),
        )

        assertEquals("已从 TX 导入 3 首歌：公开歌单", outcome.toUserVisibleMessage())
    }

    private fun song(id: String) = MusicItem(
        id = id,
        source = SourceId("kw"),
        name = "Song $id",
        singers = listOf("Singer"),
    )
}
