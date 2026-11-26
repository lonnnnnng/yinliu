package com.lonnnnnng.musicplayer.playback

import com.lonnnnnng.musicplayer.download.MusicDownloadManager
import com.lonnnnnng.musicplayer.model.AudioCacheInfo
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.MusicLibraryRepository
import java.io.File

class CachedAudioPlayback(
    private val libraryRepository: MusicLibraryRepository,
) {
    suspend fun localMusic(
        music: MusicItem,
        quality: Quality,
    ): MusicItem? {
        val cached = libraryRepository.getCachedAudio(music, quality)
            ?: libraryRepository.getAnyCachedAudio(music)
            ?: return null
        val file = File(cached.localPath)
        if (!file.isFile) {
            libraryRepository.deleteCachedAudio(music)
            return null
        }
        libraryRepository.touchCachedAudio(cached)
        return buildCachedLocalMusic(music, cached, file)
    }

    suspend fun fallback(
        music: MusicItem,
        quality: Quality,
    ): LocalPlaybackFallback? {
        val localMusic = localMusic(music, quality) ?: return null
        val localUrl = localMusic.cachePlaybackUrl() ?: return null
        return LocalPlaybackFallback(
            music = localMusic,
            url = localUrl,
            quality = localMusic.qualities.firstOrNull() ?: quality,
        )
    }
}

fun buildCachedLocalMusic(
    music: MusicItem,
    cache: AudioCacheInfo,
    file: File = File(cache.localPath),
): MusicItem {
    return music.copy(
        id = file.absolutePath,
        source = SourceId("local"),
        qualities = setOf(cache.quality),
        sourceExtra = music.sourceExtra + buildMap {
            put("uri", file.toURI().toString())
            put("downloadMusicId", music.id)
            put("downloadSource", music.source.value)
            put("downloadQuality", cache.quality.lxName)
            put("downloadPath", "${MusicDownloadManager.audioCacheDirectoryName}/${file.name}")
            put("sourceUrl", cache.sourceUrl)
            put("autoCache", "true")
            put("downloadByteSize", cache.byteSize.toString())
            cache.mimeType
                ?.takeIf { it.isNotBlank() }
                ?.let { put("downloadMimeType", it) }
        },
    )
}

fun MusicItem.cachePlaybackUrl(): String? {
    return sourceExtra["uri"]?.takeIf { it.startsWith("file://") }
        ?: id.takeIf { it.isNotBlank() }?.let { File(it).takeIf(File::isFile)?.toURI()?.toString() }
}
