package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId

fun interface AlternateMusicCandidateProvider {
    suspend fun findAlternatives(
        music: MusicItem,
        targetSources: List<SourceId>,
    ): List<MusicItem>
}
