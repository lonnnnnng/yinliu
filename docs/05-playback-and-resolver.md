# 播放与 URL 解析设计

## 设计目标

不要让 UI 直接播放音源返回的 URL。在线音源返回的播放 URL 必须经过 `MusicResolver`；本地 `content://`、`file://` 或下载/缓存中的已知直链则走 `PlaybackController.playDirectUrl()`，仍由播放控制器统一管理历史、元数据和播放进度。

原因:

- URL 可能过期。
- 音源可能失败。
- 请求可能超时。
- 当前歌曲可能已经切换。
- 同一首歌可能需要自动换源。

## 播放状态机

建议状态:

```kotlin
sealed interface PlaybackUiState {
    data object Idle : PlaybackUiState
    data class ResolvingUrl(val music: MusicItem) : PlaybackUiState
    data class Buffering(val music: MusicItem) : PlaybackUiState
    data class Playing(val music: MusicItem) : PlaybackUiState
    data class Paused(val music: MusicItem) : PlaybackUiState
    data class Error(val music: MusicItem?, val message: String) : PlaybackUiState
}
```

内部播放请求必须带 `requestId`:

```kotlin
data class ResolveRequest(
    val requestId: String,
    val music: MusicItem,
    val preferredQuality: Quality,
    val refresh: Boolean
)
```

当旧请求返回时，如果 `requestId` 已不是当前请求，直接丢弃。

## MusicResolver 接口

```kotlin
interface MusicResolver {
    suspend fun resolve(
        music: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean = false,
        allowToggleSource: Boolean = true
    ): ResolvedMusicUrl
}
```

返回:

```kotlin
data class ResolvedMusicUrl(
    val music: MusicItem,
    val url: String,
    val quality: Quality,
    val fromCache: Boolean,
    val toggled: Boolean
)
```

## 解析流程

```text
resolve(原曲)
-> 默认 JS 源优先，其余按顺序，排除冷却中的源
-> 原曲依次尝试所有支持其平台的 JS 源
-> 全部失败后，仅一次跨平台候选搜索
-> 匹配排序后，每个候选依次尝试全部支持的 JS 源
-> 成功返回；全失败或总预算耗尽则结束
```

2026-11-25 实现：总解析预算 60 秒，单源初始化及解析尝试最多 15 秒；跨平台搜索按平台并行，每个平台限 5 秒，候选最多 5 首。失败源按原曲与请求音质冷却 5 分钟；坏 URL 缓存按实际媒体、实际音质和 JS 源删除。详细规则及证据见 [多源兜底验收](15-multi-source-fallback-20261125.md)。

## 音质选择

优先级建议:

```text
flac24bit -> flac -> 320k -> 128k
```

但必须同时满足:

- 歌曲本身声明支持该音质。
- 当前 JS 音源声明支持该 source 的该音质。
- 用户设置允许该音质。

## 自动换源

换源匹配条件:

- 歌名高度相似。
- 歌手相似。
- 时长误差小于 5 秒。
- 专辑名相似时优先级更高。

换源时应避免:

- 在同一个 source 无限重试。
- 对同一首歌频繁跨源搜索。
- 请求过频时立即继续轰炸音源。

建议缓存最近 10 到 50 条换源结果。

## URL 缓存策略

缓存字段:

```kotlin
data class MusicUrlCache(
    val musicId: String,
    val source: SourceId,
    val quality: Quality,
    val url: String,
    val createdAt: Long,
    val expireAt: Long?
)
```

建议:

- 没有明确过期时间时，短期缓存，例如 30 分钟到 2 小时。
- 播放失败时删除该 URL 缓存。
- 用户手动刷新时跳过缓存。

当前 MVP 已实现两层 URL 缓存:

- `UserApiMusicResolver` 内存缓存，用于同一进程内快速复用。
- `music_url_cache` Room 表，用于 App 重启后的短期复用。

当播放器上报当前 URL 播放失败时，流程会调用 `MusicResolver.invalidate(music, quality, url)`，同时清理内存缓存和持久缓存里匹配的坏 URL，然后用 `refresh = true` 重新解析，避免反复命中同一条失效链接。

## 错误处理

需要区分:

- 网络不可达。
- 请求超时。
- 请求过频。
- 音源初始化失败。
- 音源不支持当前 source。
- 音源不支持当前 quality。
- 返回 URL 非法。
- 播放器解码失败。

不同错误对应不同行为:

- 请求过频: 延迟重试。
- 请求超时: 结束当前等待，进入重试或自动换源。
- URL 过期: 刷新 URL。
- 当前源失败: 自动换源。
- 解码失败: 换音质或换源。
- 用户切歌: 取消旧请求。

当前 MVP 对每次 JS `musicUrl` 请求设置 15 秒默认超时。超时会作为普通解析失败交给现有重试和换源流程处理，避免播放器一直停在 Resolving 状态。

## 本地音频与直链

当前 MVP 支持两类无需 JS 音源解析的播放入口:

- 外部 App 打开或分享音频文件。
- 已下载或缓存的音频地址。

这些入口会构造 `source = local` 的 `MusicItem`，把 `content://`、`file://` 或直链 URL 放入 `sourceExtra["uri"]`，然后调用 `PlaybackController.playDirectUrl()`。因此它们不会进入 `MusicResolver` 的 URL 缓存和自动换源逻辑，但仍会:

- 记录播放历史。
- 恢复和保存播放进度。
- 进入播放队列并支持上一首、下一首和自动下一首。
- 尝试持久化 `content://` 读取权限，提升 App 重启后的复播成功率。

外部音频通过 Intent 授予的 URI 权限读取，当前不提供全库扫描或手填 URL 表单。

## 后台播放

2026-11-25：后台队列协调已从 Compose 迁入应用进程唯一 `PlaybackSession`。退出/重建 Activity 不再取消自动切歌、解析和定时暂停；系统上一首/下一首由同一消费者处理。主动暂停/停止、空队列、解析失败会终止转场保护，服务空闲且没有界面时释放内部 MediaController 绑定。真实设备回归及 Doze 验证范围见 [连续播放排查记录](14-background-playback-20261125.md)。

Kotlin 原生建议:

```text
MediaSessionService
-> ExoPlayer
-> MediaSession
-> Notification
```

需要支持:

- 前台服务。
- 通知栏媒体按钮。
- 锁屏控制。
- 蓝牙/耳机控制。
- Audio Focus。
- 耳机拔出自动暂停。

当前 MVP 已使用 `MediaSessionService` 承载后台播放服务，服务内部持有 `ExoPlayer` 和 `MediaSession`，前台服务类型声明为 `mediaPlayback`。Android 13 及以上会在 App 内提供 `POST_NOTIFICATIONS` 运行时权限请求入口，避免媒体通知因为权限未授权而不可见。

通知栏、锁屏、耳机/蓝牙等外部媒体控制的上一首/下一首不能直接依赖 ExoPlayer 自身的 media item 队列，因为在线歌曲 URL 需要先经过音源解析。当前 MVP 使用 `QueueAwareMediaSessionPlayer` 包装 ExoPlayer，并通过 `MediaSessionQueueCommandBus` 把 MediaSession 的上一首/下一首命令桥回应用层 `PlaybackQueue`，再复用页面按钮的切歌逻辑完成选曲、取 URL、本地直链播放、历史记录和播放进度保存。

服务播放器已启用 `setHandleAudioBecomingNoisy(true)`，耳机拔出或蓝牙音频断开导致音频即将外放时，ExoPlayer 会自动暂停播放。
