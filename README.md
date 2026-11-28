# 音流

音流是一个 Android 原生音乐播放器，支持多内容源搜索、榜单、歌单、公开歌单导入、歌词、下载缓存、后台播放和系统媒体控制。

## 当前版本

- App 名称：音流
- 包名：`com.lonnnnnng.musicplayer`
- 版本：`1.1.0`
- 最低系统：Android 8.0
- 仓库可见性：Public

## 最近更新

- `1.1.0`：整体 UI/UX 迁移为网易云音乐风格，提供冷白/近黑主题、双列歌单、胶囊播放条、黑胶播放器、横滑歌词和底部操作面板；改善失败重试与键盘可达性。
- `1.0.1`：新增有界解析重试、失败自动跳歌，以及单曲/整轮预算、超时和冷却等可配置项。

- `1.0.0`：首次公开版本。支持设置页在线检查更新、自动检查、加速下载、安装包校验和系统安装；保留搜索、歌单、歌词、下载与后台播放。
- `1.0.0` 起使用公开发布签名；1.0.x 可直接升级，此前私有测试版本需卸载后重新安装。

## 基本能力

- 多内容源：内置酷我、QQ 音乐、网易云音乐、酷狗、咪咕五个内容源，用于搜索、排行榜、在线歌单和公开歌单导入。
- 搜索：默认跨已启用内容源搜索，合并展示各源结果，并记录失败来源。
- 榜单与歌单：支持按内容源切换排行榜和歌单，下拉刷新、上拉加载更多，并可将整组结果保存为本地歌单。
- 公开歌单导入：支持识别网易云、QQ 音乐、酷我、酷狗、咪咕公开歌单链接或源前缀 ID，分页拉取后保存为本地歌单。
- 播放列表：歌曲可加入播放队列，队列支持上一曲、下一曲、移除、清空和持久化恢复。
- 播放详情：播放页展示封面、歌曲信息、歌词、进度条和上一曲/播放暂停/下一曲控制。
- 歌词：支持从内容源拉取歌词，解析 LRC 时间轴，缓存歌词，并按播放进度自动定位当前歌词。
- 下载缓存：支持异步下载歌曲到 App 专属音乐目录，记录文件大小、来源 URL、音质和本地路径；已下载歌曲可在 App 内播放。
- 后台播放：基于 Media3 前台服务和 MediaSession，支持通知栏、锁屏和系统媒体按钮控制。
- 内容源管理：可以启用/停用内容源、调整顺序、设置默认内容源。
- 播放解析源管理：APK 不内置 JS 解析源，可通过单个 JS URL 或本地文件导入；导入后可启用/停用、排序和切换默认解析源。

## 核心实现逻辑

### 内容源和解析源

应用里有两类“源”：

- 内容源：负责拿到歌曲元数据，例如搜索结果、排行榜歌曲、歌单歌曲和歌词。当前实现集中在 `source/*SourceSdk.kt`，统一由 `SourceRegistry` 编排。
- 播放解析源：负责把一首歌的元数据解析成真实可播放 URL。当前基于 LX Music 自定义 JS 音源，使用 QuickJS 加载用户在线导入的脚本，通过原生 HTTP 桥接完成请求。安装后的 APK 是具备播放能力但不带 JS 源的空壳。

典型流程：

1. 用户在搜索、榜单或歌单中选择歌曲。
2. `SourceRegistry` 返回统一的 `MusicItem`。
3. `PlaybackController` 调用 `MusicResolver`。
4. `EnabledUserApiMusicResolver` 按启用顺序选择 JS 解析源；未导入或未启用解析源时，在线歌曲不会自动带源播放。
5. `QuickJsUserApiRuntime` 执行 JS 请求并返回真实播放 URL。
6. `Media3PlayerEngine` 将 URL 交给 ExoPlayer 播放。
7. 失败时会使当前 URL 缓存失效；若播放器收到 Source error、HTTP 404 等 URL 播放失败，会临时跳过“刚才这个解析源 + 这首歌 + 这个质量”，重新解析并尝试下一个启用源，或使用本地下载文件兜底。

### 播放与队列

- `MusicApplication` 持有进程级 `PlaybackSession`，统一管理队列、自动切歌、解析/错误恢复、定时暂停和持久化；退出或重建界面不再中断这些任务。
- 播放控制由 `PlaybackController` 统一处理，负责解析 URL、保存播放进度、处理并发请求和播放失败状态。
- 播放引擎由 `PlayerEngine` 抽象，当前实现是 `Media3PlayerEngine`。
- 播放队列由 `PlaybackQueue` 管理，支持顺序、循环、随机等模式，并通过 `PlaybackQueueStore` 写入 DataStore。
- `MusicPlaybackService` 提供前台播放服务和 MediaSession，`MediaSessionQueueCommandBus` 将系统上一曲/下一曲命令转回队列。

### 数据存储

- Room 数据库：`AppDatabase`，文件名 `music-player.db`。
- 主要表：歌曲、歌单、歌单歌曲、播放历史、搜索历史、播放进度、播放 URL 缓存、歌词缓存、封面缓存、音频下载缓存、用户 JS 音源和能力表。
- DataStore：保存应用设置、内容源偏好、解析源偏好和播放队列快照。
- 下载文件：默认保存到 App 专属外部音乐目录 `Android/data/com.lonnnnnng.musicplayer/files/Music/Yinliu/`。

### UI 结构

- `MusicPlayerApp` 是主状态编排入口。
- 当前工作区的一级页面包括听歌、歌单、音乐库、设置；常驻搜索、单曲加入歌单、大封面/歌词播放器及深浅主题设计见 [DESIGN.md](DESIGN.md)。底部播放条与导航独立排布。
- 非一级页面使用统一顶部返回栏。
- 主要 UI 文件位于 `ui/`，颜色与形状集中在 `MusicAppTheme.kt`。

### 在线更新与发布

- 在“设置 → 应用更新”中手动检查，也可开启自动检查（打开应用时每 6 小时最多一次）。
- 支持自动选择、直连 GitHub、加速下载三种线路；可以取消下载、后台等待或重试。
- 下载完成后校验 SHA-256、包名、版本和当前应用签名，再交给系统安装器。只分享更新缓存文件，不开放其他应用文件。
- 首次安装更新可能需要授权“允许音流安装未知应用”，授权返回后继续安装。
- 普通 push/tag 不触发 CI。发布时在 GitHub Actions 的 Android Release 中选择 `vX.Y.Z` 标签，人工触发一次。
- Actions Secrets 保存 `ANDROID_RELEASE_KEYSTORE_BASE64`、`ANDROID_RELEASE_STORE_PASSWORD`、`ANDROID_RELEASE_KEY_ALIAS`、`ANDROID_RELEASE_KEY_PASSWORD`；源码不包含私钥或密码。
- 工作流发布签名 APK、`update.json`、`SHA256SUMS`；更新元数据由最终 APK 生成。

## 构建

播放解析与失败跳过的参数、默认值和预算边界见 [解析重试与自动跳歌](docs/解析重试与自动跳歌.md)。设置入口为“设置 → 播放设置 → 解析与失败处理”，高级参数可以展开，修改后统一保存。

```bash
ANDROID_HOME=/Users/long/Library/Android/sdk \
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
bash ./gradlew --no-daemon --no-parallel :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug
```

正式包由 GitHub Actions 注入签名。受信任的本地构建也可设置 `ANDROID_RELEASE_KEYSTORE_PATH` 和同名密码、别名环境变量后执行：

```sh
./gradlew --no-daemon --no-parallel :app:assembleRelease
```

测试源码位于 `app/src/test` 和 `app/src/androidTest`；必要脚本夹具位于 `app/src/androidTest/assets/fixtures`。历史批量音源审计、原始日志和旧原型页面已清理。使用 `-PisolatedPlaybackTests=true` 可构建独立 `.regression` 包运行多源和后台播放回归。
