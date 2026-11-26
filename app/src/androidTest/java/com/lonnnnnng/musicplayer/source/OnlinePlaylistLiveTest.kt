package com.lonnnnnng.musicplayer.source

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class OnlinePlaylistLiveTest {
    @Test fun qqPlaylistListsAndAllDetailPages() = runBlocking { verifyPlaylist(TencentSourceSdk()) }

    @Test fun kugouPlaylistListsAndAllDetailPages() = runBlocking { verifyPlaylist(KugouSourceSdk()) }

    private suspend fun verifyPlaylist(sdk: SourceSdk) {
        // long: 在线验收依赖平台和网络，只在显式指定 livePlaylists 时运行；不改用户音源、歌单或队列。
        assumeTrue(InstrumentationRegistry.getArguments().getString("livePlaylists") == "true")
        withTimeout(90_000) {
            val list = sdk.getOnlineLists(OnlineListType.SONG_LIST).first()
            val first = sdk.getOnlineListMusic(list.id, 1, 30)
            assertEquals(list.id, first.info.id)
            assertTrue("First page must contain playable metadata", first.list.isNotEmpty())
            assertTrue(first.allPage in 1..20)
            val tracks = first.list.toMutableList()
            for (page in 2..first.allPage) {
                val next = sdk.getOnlineListMusic(list.id, page, 30)
                assertEquals(page, next.page)
                assertEquals(first.total, next.total)
                assertTrue("Page $page must not be empty", next.list.isNotEmpty())
                tracks += next.list
            }
            assertEquals("All declared songs must be reachable", first.total, tracks.size)
            assertEquals("Pages must not repeat songs", tracks.size, tracks.map { it.id }.distinct().size)
            assertTrue(tracks.all { it.name.isNotBlank() && it.source == sdk.source })
            assertTrue(tracks.first().durationMs in 1_000L..3_600_000L)
            InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply {
                putString("stream", "\n${sdk.source.value}: id=${list.providerId}, pages=${first.allPage}, songs=${tracks.size}, first=${tracks.first().name}\n")
            })
        }
    }
}
