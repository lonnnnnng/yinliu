package com.lonnnnnng.musicplayer.ui

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackDownloadStateTest {
    @Test
    fun downloadedLocalMusicKeysMatchOriginalOnlineMusic() {
        val onlineMusic = MusicItem(
            id = "song-1",
            source = SourceId("kw"),
            name = "Song",
            singers = listOf("Singer"),
            sourceExtra = mapOf("songmid" to "song-1"),
        )
        val localMusic = onlineMusic.copy(
            id = "/storage/emulated/0/Android/data/app/files/Music/music/song.mp3",
            source = SourceId("local"),
            sourceExtra = onlineMusic.sourceExtra + mapOf(
                "downloadMusicId" to "song-1",
                "downloadSource" to "kw",
                "downloadPath" to "music/song.mp3",
                "uri" to "file:///storage/emulated/0/Android/data/app/files/Music/music/song.mp3",
            ),
        )

        val downloadedKeys = localMusic.downloadStateKeys()

        assertTrue(downloadedKeys.any { it in onlineMusic.downloadStateKeys() })
    }

    @Test
    fun originalOnlineMusicMatchesDownloadedLocalPlayingKeys() {
        val onlineMusic = MusicItem(
            id = "song-1",
            source = SourceId("kw"),
            name = "Song",
            singers = listOf("Singer"),
            sourceExtra = mapOf("songmid" to "song-1"),
        )
        val localMusic = onlineMusic.copy(
            id = "/storage/emulated/0/Android/data/app/files/Music/music/song.mp3",
            source = SourceId("local"),
            sourceExtra = onlineMusic.sourceExtra + mapOf(
                "downloadMusicId" to "song-1",
                "downloadSource" to "kw",
                "uri" to "file:///storage/emulated/0/Android/data/app/files/Music/music/song.mp3",
            ),
        )

        assertTrue(onlineMusic.matchesPlayingKeys(localMusic.downloadStateKeys()))
    }
}
