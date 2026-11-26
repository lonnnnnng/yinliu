package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface LyricCacheDao {
    @Upsert
    suspend fun upsertLyric(cache: LyricCacheEntity)

    @Query("SELECT * FROM lyric_cache WHERE musicKey = :musicKey LIMIT 1")
    suspend fun getLyric(musicKey: String): LyricCacheEntity?

    @Query("DELETE FROM lyric_cache WHERE musicKey = :musicKey")
    suspend fun deleteLyric(musicKey: String): Int

    @Query("SELECT COUNT(*) FROM lyric_cache")
    suspend fun countLyrics(): Int
}
