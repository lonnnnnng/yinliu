# 架构设计

## 当前后台播放所有权（2026-11-25）

`MusicApplication` 持有唯一 `PlaybackSession`。队列、MediaController、解析器、JS runtime、自动续播消费者、错误恢复、进度持久化和定时暂停随进程存活，`MusicPlaybackService` 持有 ExoPlayer/MediaSession。Compose 订阅会话状态，不再在销毁时释放播放资源。其他发现/曲库表单状态仍由 `MusicPlayerApp` 编排。下面的多模块/ViewModel 分层保留为设计方向，不能据此推断这些模块均已实现。

修复证据与边界见 [后台连续播放排查](14-background-playback-20261125.md)。

## 总体分层

```text
UI / Feature
  -> ViewModel
  -> UseCase
  -> Repository
  -> SourceSdk / UserApiRuntime / PlayerEngine
  -> Network / Database / Media3 / QuickJS
```

## 建议模块

```text
:app
:core:model
:core:network
:core:data
:core:player
:core:source
:core:userapi
:core:resolver
:core:lyric
:feature:home
:feature:search
:feature:playlist
:feature:player
:feature:settings
```

当前实现为单 `:app` 模块。`PlayerHomeShell` 承载听歌、歌单、音乐库和设置导航，`PlayerPages` 提供搜索、列表详情及播放详情；`SettingsSection` 与 `SourcesSection` 提供设置和音源管理。旧线性原型页面已移除。

## 核心职责

### PlayerEngine

封装 Media3/ExoPlayer。

职责:

- 初始化播放器。
- 加载媒体资源。
- 播放、暂停、停止、seek。
- 监听播放状态。
- 暴露 `StateFlow<PlaybackState>`。

### PlaybackService

承载后台播放。

职责:

- 持有 `MediaSession`。
- 响应通知栏、锁屏、耳机、蓝牙控制。
- 管理前台服务。

### SourceSdk

内置平台源。

职责:

- 搜索。
- 在线列表元数据，例如榜单、歌单。
- 在线列表歌曲分页获取。
- 歌词。
- 封面。
- 统一歌曲模型。

当前 MVP 的 `SourceSdk` 已抽象出 `OnlineListType`、`OnlineListInfo`、`OnlineMusicListResult`。酷我源已实现排行榜列表和排行榜歌曲分页获取，`SourceRegistry` 负责筛选支持指定在线列表类型的源，并把请求转发到对应 SDK。Compose 原型页已接入酷我排行榜入口，UI 层只依赖统一模型，不直接知道酷我榜单接口的加密参数和字段结构。

### UserApiRuntime

LX 自定义 JS 音源运行时。

职责:

- 导入脚本。
- 解析脚本元信息。
- 创建 QuickJS 环境。
- 注入 `globalThis.lx`。
- 接收 `inited`。
- 处理 `musicUrl` 请求。

### MusicResolver

播放 URL 解析中心。

职责:

- 选择音质。
- 查询 URL 缓存。
- 调用 JS 音源获取 URL。
- 失败重试。
- 自动换源。
- 保存成功结果。

### PlaylistManager

播放队列和列表管理。

职责:

- 当前队列。
- 播放模式。
- 上一首/下一首。
- 临时队列。
- 播放历史。
- 收藏列表。

### LyricEngine

歌词解析和同步。

职责:

- 解析 LRC。
- 合并翻译歌词。
- 计算当前行。
- 处理歌词偏移。

## 核心调用链

### 搜索

```text
SearchScreen
-> SearchViewModel
-> SearchMusicUseCase
-> SourceRegistry.search()
-> SourceSdk.searchMusic()
-> NetworkClient
-> MusicItem
```

### 播放

```text
PlayerScreen 或 PlaylistScreen
-> PlayerViewModel.play(music)
-> PlaybackController.play(music)
-> MusicResolver.resolve(music)
-> UserApiRuntime.requestMusicUrl(...)
-> PlayerEngine.setMediaItem(url)
-> PlayerEngine.play()
```

### 自动换源

```text
当前音乐取 URL 失败
-> MusicResolver.searchAlternative()
-> SourceSdk.findMusic(name, singer, album, duration)
-> 过滤相似歌曲
-> 尝试其他 source 的 musicUrl
-> 成功后更新当前播放映射
```

## 事件流

推荐用 Kotlin Flow 统一事件:

- `PlaybackStateFlow`
- `CurrentMusicFlow`
- `QueueFlow`
- `ResolverStateFlow`
- `LyricStateFlow`
- `UserApiStateFlow`

避免 UI 直接读写播放器或 QuickJS。

`MusicPlayerApp` 编排发现、曲库和设置交互，播放任务由进程级 `PlaybackSession` 承担。后续拆分应围绕现有页面和会话职责进行，不重新引入界面持有的播放生命周期。
