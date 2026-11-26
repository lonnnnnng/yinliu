# 数据模型与持久化

## 核心模型

### MusicItem

```kotlin
data class MusicItem(
    val id: String,
    val source: SourceId,
    val name: String,
    val singers: List<String>,
    val albumName: String?,
    val durationMs: Long?,
    val artworkUrl: String?,
    val qualities: Set<Quality>,
    val sourceExtra: Map<String, String>
)
```

`sourceExtra` 存平台私有字段:

- `songmid`
- `hash`
- `strMediaMid`
- `albumMid`
- `copyrightId`
- `lrcUrl`

### Quality

```kotlin
enum class Quality {
    K128,
    K320,
    FLAC,
    FLAC_24BIT
}
```

后续可扩展:

- `HIRES`
- `ATMOS`
- `MASTER`

### UserApi

```kotlin
data class UserApi(
    val id: String,
    val name: String,
    val description: String,
    val version: String?,
    val author: String?,
    val homepage: String?,
    val scriptPath: String,
    val allowShowUpdateAlert: Boolean
)
```

### UserApiCapability

```kotlin
data class UserApiCapability(
    val apiId: String,
    val source: SourceId,
    val actions: Set<UserApiAction>,
    val qualities: Set<Quality>
)
```

### Playlist

```kotlin
data class Playlist(
    val id: String,
    val name: String,
    val type: PlaylistType,
    val createdAt: Long,
    val updatedAt: Long
)
```

### PlaylistMusic

```kotlin
data class PlaylistMusic(
    val playlistId: String,
    val musicId: String,
    val sort: Int,
    val addedAt: Long
)
```

### PlaybackQueueSnapshot

```kotlin
data class PlaybackQueueSnapshot(
    val items: List<MusicItem>,
    val currentIndex: Int,
    val playMode: PlayMode
)
```

当前 MVP 用 DataStore 保存队列快照。它适合恢复“临时播放队列”这种小体量状态；长期歌单、收藏、播放历史仍放在 Room。

### LyricInfo

```kotlin
data class LyricInfo(
    val musicId: String,
    val lyric: String,
    val translatedLyric: String?,
    val romanizedLyric: String?,
    val source: SourceId,
    val updatedAt: Long
)
```

### PlaybackPositionInfo

```kotlin
data class PlaybackPositionInfo(
    val musicKey: String,
    val positionMs: Long,
    val durationMs: Long?,
    val updatedAt: Long
)
```

`save_play_position` 打开时，播放器会在切歌、暂停、停止、播放中定时保存当前位置。恢复规则由 `PlaybackPositionPolicy` 控制：太靠近开头或结尾的位置不恢复。

## Room 表建议

- `music`
- `playlist`
- `playlist_music`
- `play_history`
- `playback_position`
- `search_history`
- `user_api`
- `user_api_capability`
- `music_url_cache`
- `lyric_cache`
- `artwork_cache`

## DataStore 设置建议

```text
current_api_source
preferred_quality
play_mode
volume
playback_rate
cache_size
save_play_position
handle_audio_focus
enable_audio_offload
show_notification_artwork
show_translated_lyric
show_romanized_lyric
enable_desktop_lyric
language
theme
queue_snapshot
```

## 文件缓存

建议目录:

```text
cache/
  artwork/
  lyric/
  audio/
  temp/
scripts/
  user_api_xxx.js
backup/
```

策略:

- 封面缓存可长期保存，但设置总大小上限。
- 音频缓存必须有大小上限和 LRU 清理。
- 脚本文件单独存储，数据库只存元信息和路径。
- 临时文件启动时清理。

## 数据迁移

从第一版开始就给 Room 和 DataStore 留版本迁移。

建议:

- Room 使用明确 migration。
- DataStore 设置提供默认值。
- UserApi 脚本协议版本单独记录。
- 不同版本导入的脚本可重跑 capability 初始化。

## 备份格式

当前 MVP 使用 JSON 备份文件，顶层记录 `schemaVersion`、`app`、`exportedAt`、`settings` 和 `playlists`。

- `settings` 对应 DataStore 中的 `AppSettings`。
- `playlists` 记录歌单 id、名称、类型、创建/更新时间。
- 每个歌单条目记录 `MusicItem`、排序序号和加入时间。
- 恢复时只覆盖备份中出现的歌单成员，不删除备份外的其他歌单。
