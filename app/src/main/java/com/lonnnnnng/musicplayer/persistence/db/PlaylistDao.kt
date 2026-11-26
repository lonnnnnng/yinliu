package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("SELECT * FROM playlist ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist ORDER BY updatedAt DESC")
    suspend fun listPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylist(playlistId: String): PlaylistEntity?

    @Query("DELETE FROM playlist WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistMusic(entity: PlaylistMusicEntity)

    @Query("SELECT COALESCE(MAX(sort), -1) + 1 FROM playlist_music WHERE playlistId = :playlistId")
    suspend fun nextSort(playlistId: String): Int

    @Query(
        """
        SELECT music.* FROM music
        INNER JOIN playlist_music ON playlist_music.musicKey = music.musicKey
        WHERE playlist_music.playlistId = :playlistId
        ORDER BY playlist_music.sort ASC, playlist_music.addedAt ASC
        """,
    )
    fun observePlaylistMusic(playlistId: String): Flow<List<MusicEntity>>

    @Query(
        """
        SELECT * FROM playlist_music
        WHERE playlistId = :playlistId
        ORDER BY sort ASC, addedAt ASC
        """,
    )
    suspend fun listPlaylistMusicEntries(playlistId: String): List<PlaylistMusicEntity>

    @Query(
        """
        UPDATE playlist_music
        SET sort = :sort
        WHERE playlistId = :playlistId AND musicKey = :musicKey
        """,
    )
    suspend fun updatePlaylistMusicSort(
        playlistId: String,
        musicKey: String,
        sort: Int,
    ): Int

    @Query("DELETE FROM playlist_music WHERE playlistId = :playlistId")
    suspend fun clearPlaylistMusic(playlistId: String): Int

    @Query("DELETE FROM playlist_music WHERE playlistId = :playlistId AND musicKey = :musicKey")
    suspend fun removePlaylistMusic(playlistId: String, musicKey: String): Int
}
