package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicDao {
    @Upsert
    suspend fun upsertMusic(music: MusicEntity)

    @Upsert
    suspend fun upsertMusic(music: List<MusicEntity>)

    @Query("SELECT * FROM music WHERE musicKey = :musicKey LIMIT 1")
    suspend fun getMusic(musicKey: String): MusicEntity?

    @Query("SELECT * FROM music WHERE source = :source AND id = :id LIMIT 1")
    suspend fun getMusic(source: String, id: String): MusicEntity?

    @Query("SELECT * FROM music ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecentMusic(limit: Int = 50): Flow<List<MusicEntity>>

    @Query("SELECT COUNT(*) FROM music")
    suspend fun countMusic(): Int
}
