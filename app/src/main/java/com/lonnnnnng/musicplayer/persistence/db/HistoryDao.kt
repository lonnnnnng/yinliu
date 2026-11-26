package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Insert
    suspend fun insertPlayHistory(history: PlayHistoryEntity): Long

    @Insert
    suspend fun insertSearchHistory(history: SearchHistoryEntity): Long

    @Query(
        """
        SELECT
            play_history.*,
            music.musicKey AS music_musicKey,
            music.id AS music_id,
            music.source AS music_source,
            music.name AS music_name,
            music.singers AS music_singers,
            music.albumName AS music_albumName,
            music.durationMs AS music_durationMs,
            music.artworkUrl AS music_artworkUrl,
            music.qualities AS music_qualities,
            music.sourceExtra AS music_sourceExtra,
            music.updatedAt AS music_updatedAt
        FROM play_history
        INNER JOIN music ON music.musicKey = play_history.musicKey
        ORDER BY play_history.playedAt DESC
        LIMIT :limit
        """,
    )
    fun observeRecentPlayedMusic(limit: Int = 50): Flow<List<PlayHistoryMusicEntity>>

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecentSearchHistory(limit: Int = 50): Flow<List<SearchHistoryEntity>>

    @Query("SELECT COUNT(*) FROM play_history")
    suspend fun countPlayHistory(): Int

    @Query("SELECT COUNT(*) FROM search_history")
    suspend fun countSearchHistory(): Int
}
