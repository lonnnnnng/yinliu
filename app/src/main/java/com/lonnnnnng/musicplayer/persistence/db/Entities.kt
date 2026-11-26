package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lonnnnnng.musicplayer.model.Quality

@Entity(tableName = "music")
data class MusicEntity(
    @PrimaryKey val musicKey: String,
    val id: String,
    val source: String,
    val name: String,
    val singers: List<String>,
    val albumName: String?,
    val durationMs: Long?,
    val artworkUrl: String?,
    val qualities: Set<Quality>,
    val sourceExtra: Map<String, String>,
    val updatedAt: Long,
)

@Entity(tableName = "playlist")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "playlist_music",
    primaryKeys = ["playlistId", "musicKey"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MusicEntity::class,
            parentColumns = ["musicKey"],
            childColumns = ["musicKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("playlistId"),
        Index("musicKey"),
        Index(value = ["playlistId", "sort"]),
    ],
)
data class PlaylistMusicEntity(
    val playlistId: String,
    val musicKey: String,
    val sort: Int,
    val addedAt: Long,
)

@Entity(
    tableName = "play_history",
    foreignKeys = [
        ForeignKey(
            entity = MusicEntity::class,
            parentColumns = ["musicKey"],
            childColumns = ["musicKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("musicKey"), Index("playedAt")],
)
data class PlayHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val musicKey: String,
    val quality: Quality?,
    val playedAt: Long,
)

@Entity(
    tableName = "playback_position",
    foreignKeys = [
        ForeignKey(
            entity = MusicEntity::class,
            parentColumns = ["musicKey"],
            childColumns = ["musicKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("updatedAt")],
)
data class PlaybackPositionEntity(
    @PrimaryKey val musicKey: String,
    val positionMs: Long,
    val durationMs: Long?,
    val updatedAt: Long,
)

@Entity(tableName = "search_history", indices = [Index("source"), Index("searchedAt")])
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val source: String?,
    val resultCount: Int,
    val searchedAt: Long,
)

data class PlayHistoryMusicEntity(
    @Embedded val history: PlayHistoryEntity,
    @Embedded(prefix = "music_") val music: MusicEntity,
)

@Entity(
    tableName = "music_url_cache",
    primaryKeys = ["musicKey", "quality", "resolverSourceId"],
    foreignKeys = [
        ForeignKey(
            entity = MusicEntity::class,
            parentColumns = ["musicKey"],
            childColumns = ["musicKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("musicKey"), Index("resolverSourceId"), Index("expireAt")],
)
data class MusicUrlCacheEntity(
    val musicKey: String,
    val quality: Quality,
    val resolverSourceId: String,
    val url: String,
    val createdAt: Long,
    val expireAt: Long,
)

@Entity(
    tableName = "lyric_cache",
    primaryKeys = ["musicKey"],
    foreignKeys = [
        ForeignKey(
            entity = MusicEntity::class,
            parentColumns = ["musicKey"],
            childColumns = ["musicKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("source"), Index("updatedAt")],
)
data class LyricCacheEntity(
    val musicKey: String,
    val source: String,
    val lyric: String,
    val translatedLyric: String?,
    val romanizedLyric: String?,
    val updatedAt: Long,
)

@Entity(
    tableName = "artwork_cache",
    primaryKeys = ["musicKey"],
    foreignKeys = [
        ForeignKey(
            entity = MusicEntity::class,
            parentColumns = ["musicKey"],
            childColumns = ["musicKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("source"), Index("updatedAt")],
)
data class ArtworkCacheEntity(
    val musicKey: String,
    val source: String,
    val remoteUrl: String?,
    val localPath: String,
    val mimeType: String?,
    val byteSize: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "audio_cache",
    primaryKeys = ["musicKey", "quality"],
    foreignKeys = [
        ForeignKey(
            entity = MusicEntity::class,
            parentColumns = ["musicKey"],
            childColumns = ["musicKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("musicKey"), Index("source"), Index("updatedAt")],
)
data class AudioCacheEntity(
    val musicKey: String,
    val source: String,
    val quality: Quality,
    val localPath: String,
    val sourceUrl: String,
    val mimeType: String?,
    val byteSize: Long,
    val updatedAt: Long,
)

@Entity(tableName = "user_api", indices = [Index("isCurrent"), Index("sortOrder")])
data class UserApiEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val version: String?,
    val author: String?,
    val homepage: String?,
    val scriptPath: String,
    val allowShowUpdateAlert: Boolean,
    val isCurrent: Boolean,
    val enabled: Boolean,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "user_api_capability",
    primaryKeys = ["apiId", "source"],
    foreignKeys = [
        ForeignKey(
            entity = UserApiEntity::class,
            parentColumns = ["id"],
            childColumns = ["apiId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("apiId")],
)
data class UserApiCapabilityEntity(
    val apiId: String,
    val source: String,
    val actions: List<String>,
    val qualities: Set<Quality>,
)
