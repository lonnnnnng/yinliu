package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface ArtworkCacheDao {
    @Upsert
    suspend fun upsertArtwork(cache: ArtworkCacheEntity)

    @Query("SELECT * FROM artwork_cache WHERE musicKey = :musicKey LIMIT 1")
    suspend fun getArtwork(musicKey: String): ArtworkCacheEntity?

    @Query("DELETE FROM artwork_cache WHERE musicKey = :musicKey")
    suspend fun deleteArtwork(musicKey: String): Int

    @Query("SELECT COUNT(*) FROM artwork_cache")
    suspend fun countArtworks(): Int
}
