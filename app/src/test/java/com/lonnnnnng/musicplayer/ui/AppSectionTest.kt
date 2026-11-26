package com.lonnnnnng.musicplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSectionTest {
    @Test
    fun navigationOrderUsesMusicPlayerTabs() {
        assertEquals(
            listOf(
                AppSection.RANKINGS,
                AppSection.SONG_LISTS,
                AppSection.PLAYLISTS,
                AppSection.SETTINGS,
            ),
            AppSection.NavigationOrder,
        )
    }

    @Test
    fun labelsMatchTabNavigationText() {
        assertEquals(
            listOf("听歌", "歌单", "音乐库", "设置"),
            AppSection.NavigationOrder.map { it.label },
        )
    }

    @Test
    fun libraryRoutesExposeDownloadedMusic() {
        assertEquals("已下载", LibraryRoute.DOWNLOADS.title)
        assertEquals("离线可播放歌曲", LibraryRoute.DOWNLOADS.subtitle)
    }

    @Test
    fun fromNameFallsBackToDefaultSection() {
        assertEquals(AppSection.SETTINGS, AppSection.fromName("SETTINGS"))
        assertEquals(AppSection.Default, AppSection.fromName("missing"))
    }
}
