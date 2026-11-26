package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface PlaybackPositionDao {
    @Upsert
    suspend fun upsertPosition(position: PlaybackPositionEntity)

    @Query("SELECT * FROM playback_position WHERE musicKey = :musicKey LIMIT 1")
    suspend fun getPosition(musicKey: String): PlaybackPositionEntity?

    @Query("DELETE FROM playback_position WHERE musicKey = :musicKey")
    suspend fun deletePosition(musicKey: String): Int

    @Query("SELECT COUNT(*) FROM playback_position")
    suspend fun countPositions(): Int
}
