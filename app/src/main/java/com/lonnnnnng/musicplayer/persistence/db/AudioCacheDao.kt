package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.lonnnnnng.musicplayer.model.Quality

@Dao
interface AudioCacheDao {
    @Upsert
    suspend fun upsertAudio(cache: AudioCacheEntity)

    @Query(
        """
        SELECT * FROM audio_cache
        WHERE musicKey = :musicKey AND quality = :quality
        LIMIT 1
        """,
    )
    suspend fun getAudio(
        musicKey: String,
        quality: Quality,
    ): AudioCacheEntity?

    @Query(
        """
        SELECT * FROM audio_cache
        WHERE musicKey = :musicKey
        ORDER BY updatedAt DESC
        LIMIT 1
        """,
    )
    suspend fun getAnyAudio(musicKey: String): AudioCacheEntity?

    @Query("SELECT * FROM audio_cache ORDER BY updatedAt ASC")
    suspend fun listAudioOldestFirst(): List<AudioCacheEntity>

    @Query("UPDATE audio_cache SET updatedAt = :updatedAt WHERE localPath = :localPath")
    suspend fun touchAudioByLocalPath(localPath: String, updatedAt: Long): Int

    @Query("DELETE FROM audio_cache WHERE musicKey = :musicKey")
    suspend fun deleteAudio(musicKey: String): Int

    @Query("DELETE FROM audio_cache WHERE localPath = :localPath")
    suspend fun deleteAudioByLocalPath(localPath: String): Int

    @Query("SELECT COUNT(*) FROM audio_cache")
    suspend fun countAudio(): Int
}
