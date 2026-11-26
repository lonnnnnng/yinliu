package com.lonnnnnng.musicplayer.ui

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadDisplayMetadataTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun displaysFormatAndSizeFromSavedDownloadMetadata() {
        val music = downloadedMusic(
            sourceExtra = mapOf(
                "downloadMimeType" to "audio/mpeg",
                "downloadByteSize" to "1536",
                "downloadPath" to "music/song.mp3",
            ),
        )

        assertEquals("MP3 · 1.5 KB", music.downloadDisplayText())
    }

    @Test
    fun fallsBackToLocalFileSizeForLegacyDownloadedMusic() {
        val file = temporaryFolder.newFile("legacy.flac").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val music = downloadedMusic(
            id = file.absolutePath,
            sourceExtra = mapOf(
                "uri" to file.toURI().toString(),
                "downloadPath" to "music/legacy.flac",
            ),
        )

        assertEquals("FLAC · 4 B", music.downloadDisplayText())
    }

    @Test
    fun ignoresOnlineMusicWithoutDownloadMetadata() {
        val music = MusicItem(
            id = "song-1",
            source = SourceId("kw"),
            name = "Song",
            singers = listOf("Singer"),
        )

        assertNull(music.downloadDisplayText())
    }

    private fun downloadedMusic(
        id: String = "local-file",
        sourceExtra: Map<String, String>,
    ): MusicItem {
        return MusicItem(
            id = id,
            source = SourceId("local"),
            name = "Song",
            singers = listOf("Singer"),
            sourceExtra = sourceExtra,
        )
    }
}
