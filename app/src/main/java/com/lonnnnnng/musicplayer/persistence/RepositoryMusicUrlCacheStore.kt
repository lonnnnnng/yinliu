package com.lonnnnnng.musicplayer.persistence

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.resolver.CachedMusicUrl
import com.lonnnnnng.musicplayer.resolver.MusicUrlCacheStore

class RepositoryMusicUrlCacheStore(
    private val repository: MusicLibraryRepository,
) : MusicUrlCacheStore {
    override suspend fun getCachedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String,
    ): CachedMusicUrl? {
        return repository.getCachedUrl(music, quality, resolverSourceId)?.let { cache ->
            CachedMusicUrl(
                url = cache.url,
                expireAt = cache.expireAt,
                resolverSourceId = cache.resolverSourceId,
            )
        }
    }

    override suspend fun putCachedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String,
        url: String,
        ttlMs: Long,
    ) {
        repository.cacheResolvedUrl(music, quality, resolverSourceId, url, ttlMs)
    }

    override suspend fun deleteCachedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String?,
        url: String,
    ): Int {
        return repository.deleteCachedUrl(music, quality, resolverSourceId, url)
    }
}
