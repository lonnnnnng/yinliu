package com.lonnnnnng.musicplayer.resolver

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality

interface MusicUrlCacheStore {
    suspend fun getCachedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String,
    ): CachedMusicUrl?

    suspend fun putCachedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String,
        url: String,
        ttlMs: Long,
    )

    suspend fun deleteCachedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String?,
        url: String,
    ): Int = 0
}

data class CachedMusicUrl(
    val url: String,
    val expireAt: Long,
    val resolverSourceId: String,
)
