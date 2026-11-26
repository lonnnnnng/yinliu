package com.lonnnnnng.musicplayer.ui

enum class AppSection(val label: String) {
    RANKINGS("听歌"),
    SONG_LISTS("歌单"),
    PLAYLISTS("音乐库"),
    SETTINGS("设置"),
    PLAYER("播放"),
    DISCOVER("发现"),
    LIBRARY("曲库"),
    SOURCES("解析源");

    companion object {
        val Default: AppSection = RANKINGS
        val NavigationOrder: List<AppSection> = listOf(
            RANKINGS,
            SONG_LISTS,
            PLAYLISTS,
            SETTINGS,
        )

        fun fromName(name: String): AppSection {
            return entries.firstOrNull { it.name == name } ?: Default
        }
    }
}
