package com.lonnnnnng.musicplayer.resolver

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.ResolvedMusicUrl

interface MusicResolver {
    suspend fun resolve(
        music: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean = false,
        allowToggleSource: Boolean = false,
    ): ResolvedMusicUrl

    suspend fun invalidate(
        music: MusicItem,
        quality: Quality,
        url: String,
        resolverSourceId: String? = null,
    ) = Unit
}
