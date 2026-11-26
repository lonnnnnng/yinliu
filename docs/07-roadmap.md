# 实施路线

## Phase 0: 项目骨架

目标:

- 创建 Kotlin Android 项目。
- 接入 Compose、Hilt、Room、DataStore、OkHttp、Media3。
- 建立多模块结构。

交付:

- App 可启动。
- 有基础页面导航。
- 有设置读取和保存。
- 有日志系统。
- 当前 MVP 已在 Compose 原型页加入 `Playback`、`Discover`、`Library`、`Sources`、`Settings` 分区导航，先把播放、发现、曲库、音源和设置从单页长卷中拆开。
- 当前导航和页面实现见 `PlayerHomeShell` / `PlayerPages`，旧线性原型已移除。

## Phase 1: 播放内核

目标:

- Media3 播放固定 URL。
- 后台播放。
- 通知栏控制。
- 锁屏控制。
- 基础播放状态流。

交付:

- 播放、暂停、停止、上一首、下一首、seek。
- Activity 关闭后仍可播放。
- 通知栏按钮可用。
- 当前 MVP 已接入 `MediaSessionService`、`ExoPlayer`、`MediaSession`，并在 Android 13+ 提供通知权限请求入口。
- 当前 MVP 已通过 `QueueAwareMediaSessionPlayer` 和 `MediaSessionQueueCommandBus` 将通知栏、锁屏、耳机/蓝牙的上一首/下一首桥回应用层 `PlaybackQueue`，避免外部控制只操作 ExoPlayer 的单首 media item。

## Phase 2: 播放队列与数据

目标:

- 建立 `MusicItem`、`Playlist`、`PlaybackQueue`。
- Room 持久化歌单和播放历史。
- 支持播放模式。

交付:

- 本地构造歌曲列表可播放。
- 顺序、循环、单曲、随机可用。
- App 重启后恢复队列。
- 队列页面可选择、播放、移除单项，并可清空队列。
- 当前 MVP 支持创建普通歌单、查看歌单详情、播放整张歌单、播放歌单内单曲、从歌单移除歌曲、上移/下移排序，并可重命名/删除普通歌单。

## Phase 3: 内置 SourceSdk

目标:

- 接入一个平台的搜索。
- 统一歌曲模型。
- 获取歌词和封面。
- 抽象榜单、歌单等在线列表能力。

交付:

- 搜索页面可查歌。
- 点击搜索结果进入播放流程。
- 歌曲元数据完整保存。
- 当前 MVP 已接入酷我、腾讯搜索 SDK，并支持酷我排行榜列表和排行榜歌曲分页获取。
- 当前 MVP 已在 Compose 原型页接入酷我排行榜入口，可加载榜单、分页加载歌曲、加入队列、播放整榜和播放单曲。

## Phase 4: JS 音源运行时

目标:

- 接入 QuickJS。
- 实现 LX `globalThis.lx` 协议。
- 支持导入 JS 文件和在线导入。
- 跑通一个 `lx-music-source` 脚本。

交付:

- JS 脚本能初始化。
- 能读取脚本声明的 sources/actions/qualitys。
- 能请求 `musicUrl` 并返回 URL。

## Phase 5: MusicResolver

目标:

- URL 缓存。
- 音质选择。
- 失败重试。
- 请求过频延迟。
- 自动换源。

交付:

- 搜索结果可真实播放。
- 当前源失败时能尝试其他源。
- URL 失败不会卡死播放器。

## Phase 6: 歌词与封面体验

目标:

- LRC 解析。
- 当前行同步。
- 歌词缓存。
- 封面缓存。
- 播放页体验完善。

交付:

- 播放页显示封面和歌词。
- 支持 seek 后歌词同步。
- 重启后可读取缓存。
- 当前 MVP 自动加载当前播放歌曲的缓存歌词，并随播放进度刷新当前行。
- 当前 MVP 自动加载当前播放歌曲的缓存封面，未命中缓存时回退歌曲远程封面。

## Phase 7: 系统能力与导入导出

目标:

- 文件选择器。
- Deep Link。
- JS 文件分享导入。
- 音频文件打开。
- 备份与恢复。

交付:

- 从外部打开 `.js` 可导入音源。
- 从外部打开音频可进入正式播放流程。
- 可备份/恢复歌单和设置。
- 当前 MVP 已接入从系统文件管理器打开或从其他 App 分享 JS 音源文件，并自动加载为当前音源。
- 当前 MVP 已接入从系统文件管理器或其他 App 分享音频文件，并以本地 `content://` 或 `file://` Uri 进入正式播放流程。
- 当前 MVP 已将本地音频和下载/缓存直链纳入 `PlaybackController.playDirectUrl()`，可记录播放历史、恢复/保存播放进度，并会尝试持久化 `content://` 读取权限。
- 当前 MVP 已接入通过系统文件选择器导出/导入 JSON 备份，覆盖歌单、歌单歌曲顺序和 DataStore 设置。

## Phase 8: 增强能力

目标:

- 多平台搜索。
- 更多平台歌单和排行榜。
- 同步服务。
- 桌面悬浮歌词。
- 代理设置。

交付:

- 接近完整播放器体验。

## 推荐迭代节奏

每个 Phase 都应有一个可手动验证的 Demo，不要堆到最后一起联调。

当前页面按榜单、歌单、列表、设置组织，播放职责已迁入 `PlaybackSession`。后续新增能力应落到相应页面或会话职责中。

最小可用版本定义:

```text
Phase 1 + Phase 2 + Phase 3 + Phase 4 + Phase 5
```

也就是:

- 能搜歌。
- 能导入 JS 音源。
- 能取 URL。
- 能后台播放。
- 能失败重试和换源。
