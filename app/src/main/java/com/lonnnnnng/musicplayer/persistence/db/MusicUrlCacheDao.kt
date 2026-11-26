package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.lonnnnnng.musicplayer.model.Quality

@Dao
interface MusicUrlCacheDao {
    @Upsert
    suspend fun upsertCache(cache: MusicUrlCacheEntity)

    @Query(
        """
        SELECT * FROM music_url_cache
        WHERE musicKey = :musicKey
            AND quality = :quality
            AND resolverSourceId = :resolverSourceId
            AND expireAt > :now
        LIMIT 1
        """,
    )
    suspend fun getValidCache(
        musicKey: String,
        quality: Quality,
        resolverSourceId: String,
        now: Long,
    ): MusicUrlCacheEntity?

    @Query("DELETE FROM music_url_cache WHERE expireAt <= :now")
    suspend fun deleteExpired(now: Long): Int

    @Query(
        """
        DELETE FROM music_url_cache
        WHERE musicKey = :musicKey
            AND quality = :quality
            AND (:resolverSourceId IS NULL OR resolverSourceId = :resolverSourceId)
            AND url = :url
        """,
    )
    suspend fun deleteCache(
        musicKey: String,
        quality: Quality,
        resolverSourceId: String?,
        url: String,
    ): Int

    @Query("SELECT COUNT(*) FROM music_url_cache")
    suspend fun countCaches(): Int
}
