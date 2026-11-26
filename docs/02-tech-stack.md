# 技术栈

## 推荐技术组合

| 层级 | 推荐技术 |
| --- | --- |
| 语言 | Kotlin |
| 异步 | Coroutines、Flow |
| UI | Jetpack Compose、Material 3 |
| 导航 | Navigation Compose |
| 架构 | MVVM 或 MVI |
| 依赖注入 | Hilt |
| 播放内核 | AndroidX Media3、ExoPlayer |
| 后台播放 | MediaSessionService |
| 网络 | OkHttp |
| JSON | kotlinx.serialization |
| 数据库 | Room |
| 设置存储 | DataStore Preferences |
| 图片加载 | Coil |
| JS 引擎 | QuickJS，优先评估 quickjs-kt |
| 后台任务 | WorkManager |
| 日志 | Timber |

## 播放相关技术

首选 AndroidX Media3:

- `ExoPlayer`: 负责实际播放。
- `MediaSession`: 对外暴露媒体控制能力。
- `MediaSessionService`: 后台播放服务。
- `PlayerNotificationManager` 或自定义通知: 媒体通知栏。

需要注意:

- Android 14+ 需要声明媒体播放前台服务类型。
- 后台播放必须用前台服务承载。
- 音频焦点、耳机断开、蓝牙控制要在播放层统一处理。

## JS 音源技术

推荐 QuickJS，而不是 WebView。

原因:

- 更接近 LX Music Mobile 的实现方式。
- 更容易隔离运行环境。
- 可以精确控制暴露给 JS 的 API。
- 不依赖 WebView 页面生命周期。

候选:

- quickjs-kt: Kotlin 生态友好。
- 自封装 QuickJS JNI: 控制力强，但成本高。
- Zipline: 基于 QuickJS，偏 Kotlin/JS 模块分发，不是最直接的 LX 脚本运行方案。

## 数据存储建议

DataStore 存:

- 当前音源。
- 默认音质。
- 播放模式。
- 音量、播放速度。
- 主题、语言。
- 是否启用后台歌词等开关。

Room 存:

- 歌曲。
- 歌单。
- 播放历史。
- 搜索历史。
- 已导入音源元信息。
- URL 缓存。
- 歌词缓存。

文件缓存存:

- 封面图片。
- 大歌词文件。
- 音频缓存。
- 导入备份临时文件。

## 网络层建议

统一封装 `NetworkClient`:

- 默认 UA。
- 超时。
- 重试策略。
- 代理。
- 请求取消。
- 限制响应大小。
- 自动 JSON 解析。

JS 音源的 `lx.request` 不直接暴露 OkHttp，而是由 Kotlin 收到请求后代理执行，再把结果回传给 JS。

