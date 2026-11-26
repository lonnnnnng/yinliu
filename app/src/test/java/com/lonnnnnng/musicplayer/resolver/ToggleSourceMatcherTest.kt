package com.lonnnnnng.musicplayer.resolver

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import org.junit.Assert.assertEquals
import org.junit.Test

class ToggleSourceMatcherTest {
    @Test
    fun ranksHighlySimilarSongsAndRejectsDifferentDurations() {
        val original = song(
            id = "kw-1",
            source = "kw",
            name = "海阔天空",
            singers = listOf("Beyond"),
            albumName = "乐与怒",
            durationMs = 326_000L,
        )
        val exact = song(
            id = "tx-1",
            source = "tx",
            name = "海阔天空",
            singers = listOf("Beyond"),
            albumName = "乐与怒",
            durationMs = 327_000L,
        )
        val weakDuration = song(
            id = "wy-1",
            source = "wy",
            name = "海阔天空",
            singers = listOf("Beyond"),
            albumName = "乐与怒",
            durationMs = 340_000L,
        )
        val differentSinger = song(
            id = "kg-1",
            source = "kg",
            name = "海阔天空",
            singers = listOf("Other"),
            albumName = "乐与怒",
            durationMs = 326_500L,
        )

        val ranked = ToggleSourceMatcher.rank(
            original = original,
            candidates = listOf(weakDuration, differentSinger, exact),
        )

        assertEquals(listOf(exact), ranked)
    }

    @Test
    fun keepsCandidateWhenDurationIsMissingButNameAndSingerMatch() {
        val original = song(
            id = "kw-1",
            source = "kw",
            name = "Song Name",
            singers = listOf("Singer"),
            durationMs = null,
        )
        val candidate = song(
            id = "tx-1",
            source = "tx",
            name = "Song Name",
            singers = listOf("Singer"),
            durationMs = 120_000L,
        )

        assertEquals(listOf(candidate), ToggleSourceMatcher.rank(original, listOf(candidate)))
    }

    private fun song(
        id: String,
        source: String,
        name: String,
        singers: List<String>,
        albumName: String? = null,
        durationMs: Long? = null,
    ) = MusicItem(
        id = id,
        source = SourceId(source),
        name = name,
        singers = singers,
        albumName = albumName,
        durationMs = durationMs,
        qualities = setOf(Quality.K320),
        sourceExtra = mapOf("songmid" to id),
    )
}
