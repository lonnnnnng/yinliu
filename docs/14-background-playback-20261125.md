# 锁屏与界面退出后的连续播放排查（2026-11-25）

> 历史验收摘要：本轮仓库清理已移除原始日志、JSON 和截图。原始证据可在 Git 提交 `3eece39` 中查阅，本文保留当时结论，不代表当前在线服务可用性。
作者：long

## 排查依据与范围

对照 XMPro 的《锁屏播放中断排查与修复记录-2026-11-25.md》，分别检查省电联网、界面生命周期、队列消费、解析取消、转场锁与服务退出。XMPro 的一小时用户观察不作为音流的验证结果。

上一轮引擎修复已先提交：`52cb88a 完善音源宿主事件与执行抢占并升级编译SDK`。本轮在该提交上修改，不更改版本号、不发布 Release。

## 已确认的代码断点

修复前 `MusicPlayerApp` 在 Compose 内创建 Media3PlayerEngine、PlaybackQueue、QuickJS runtime 和 PlaybackController。唯一的 MediaSession 队列命令消费者，以及错误恢复、进度落盘、定时暂停，都依附于 `LaunchedEffect` / `rememberCoroutineScope`。退出界面时 `DisposableEffect` 释放 MediaController、销毁 runtime 并清零队列可用性；服务里的 ExoPlayer 没有一同停止。

因此存在“当前曲还能播放，下一首没有人处理”的确定代码路径。总线是有缓冲的 Channel，信号可能留在通道中等待下次界面打开，并不是 XMPro 的无 replay SharedFlow 零订阅者丢信号；两者的消费者生命周期缺陷相同。

已有保护包括 MediaSessionService、WAKE_MODE_NETWORK、切歌 CPU/Wi-Fi 锁、三分钟安全期限、自动切歌退避重试及用户主动申请的省电豁免入口。本轮没有把这些已有能力重复算作新增修复。

另外发现：命令入队成功被视为转场成功，但空队列、最终解析失败和取消缺少明确收尾；前台保留条件只判断“队列还有下一首”，暂停也可能持续保留前台。仅增大缓冲、重试或锁超时不能解决这些问题。

## 实现

- `MusicApplication` 持有唯一 `PlaybackSession`，只使用 Application Context；服务和界面共享同一播放队列、播放器控制器、解析器和 JS runtime。
- 会话 scope 负责唯一命令消费者、自动切歌、同曲重试、进度与队列落盘、自动音频缓存和定时暂停。UI await 被取消不会撤销已经受理的播放请求；用户切歌、暂停和停止则显式取消旧请求。
- UI 重建不重复恢复队列或创建第二个消费者。设置/队列恢复与 JS 初始化分离，本地音频和离线缓存不等待慢脚本。
- 慢解析期间旧曲的 ENDED 不覆盖已选中的下一曲；自动换源后的错误恢复使用原始队列歌曲，失效 URL 仍按实际解析媒体处理。
- 暂停、停止、无下一首、最终失败和超时均结束转场；成功提交媒体后等待新媒体 READY。超时不重新开放旧 ENDED 的派发窗口。
- 外部 MediaController 的 pause/stop 即使没有引起 playWhenReady 变化，也撤销待解析任务。取消后清除过期解析状态，迟到结果不能重新启动播放。
- 界面退出后仍在播放或转场的服务继续工作；播放结束、失败或暂停后释放内部绑定。下次前台播放可重新连接服务。
- 包装播放器的能力列表与 `isCommandAvailable()` 使用一致的应用队列能力，避免单曲 ExoPlayer 在执行检查时拒绝系统上一首/下一首。显式完整转发 Media3 的监听方法，仅重算队列能力，避免 Java 默认监听方法被 Kotlin 委托遗漏。
- 播放设置返回前台时重新查询电池优化豁免状态。没有自动替用户授予豁免。

## 诊断

Tag：`YinliuPlayback`。新增日志记录 Activity/服务创建销毁、命令派发与消费、解析起止与取消、错误类型链、播放器状态、转场锁，以及事件当时的 Doze、屏幕交互、供电、豁免和网络状态。

文件：`/sdcard/Android/data/<应用包名>/files/diagnostics/playback.log`，约 512 KiB 轮转并保留一份 `playback.previous.log`；外部目录不可用时回退内部 filesDir。结构化诊断不记录曲名、媒体 ID、URL、Cookie 或密钥。

区分字段：`elapsed_ms` 为单调时钟，`duration_ms` 为单次解析耗时，避免同名字段混淆。日志是故障时的状态快照，不能仅凭 `network=none` 判定限制一定来自 Doze 或厂商策略。

## 验证

- 222 项 JVM 单测：全部通过。
- debug/release APK、Android instrumentation 编译打包通过；`git diff --check` 通过。
- 12 项 Redmi 真机回归：72.856 秒，全部通过。

| 真机用例 | 证明范围 |
|---|---|
| Activity finish 后自然下一曲 | 退出界面后仍消费 ENDED、选曲并播放；同时读 DataStore 验证索引落盘 |
| Activity recreate | 复用同一会话，没有双消费者跳过下一首 |
| 退出后系统媒体控制 | MediaController NEXT/PREVIOUS/PAUSE/PLAY 均有效 |
| 退出后未缓存 JS 解析 | 延迟 JS + 受控 HTTP WAV，解析和实际播放完成 |
| 真实熄屏自动续播 | `interactive=false` 时解析并播放下一首 |
| 解析中暂停 | 迟到 URL 不重启播放 |
| 已经暂停时再次暂停/停止 | 即使 playWhenReady 不变也取消待解析任务 |
| 定时暂停 | Activity 退出后计时任务仍生效 |
| 旧曲结束时正在手动解析下一曲 | 不取消已选曲或再推进到第三首 |
| 队列耗尽后释放并重连 | 服务内部绑定释放，重新打开可播放 |
| 终止媒体错误 | 无可恢复媒体后释放后台绑定 |
| 单曲底层播放器能力拒绝 | 应用队列的上一首/下一首能力仍可执行 |

本轮结构化日志 记录 317 个事件：同一进程只创建 1 个 PlaybackSession，经历 15 次 Activity 创建/销毁，3 次服务创建/销毁。熄屏解析成功事件耗时 935 毫秒，状态为 `interactive=false / doze=false / plugged=true / battery_exempt=false`。这证明熄屏续播，不证明深度 Doze 网络可用性。日志中的 FileNotFoundException 来自故意构造的失效本地媒体测试。

测试过程发现并修复了单曲播放器能力回调覆盖、取消收尾竞态；另修正 JUnit setup 返回类型和熄屏后锁屏界面的测试环境恢复。最终结果使用同一份修复代码的完整通过记录，不拼接失败批次中的局部成功。

测试使用 Redmi Note 8 Pro（`wsvwypiz7xwslvl7`）的独立 debug 包，真实 MediaSessionService / ExoPlayer / MediaController、可解码静音 PCM 和受控 HTTP/JS fixture；不把模拟 PlayerEngine 或构建通过当成后台播放实测。

## 设备安装

已将同签名 release APK 覆盖安装到目标 Redmi：版本仍为 `1.0.30 / 35`，最后更新时间 `2026-11-25 18:29:29`，首次安装时间仍为 `2026-11-25 13:49:32`。安装后页面确认 Fish、非常刀、长青均启用，默认仍为长青；未清数据、未改变音量，未操作 POCO。

- APK：`app/build/outputs/apk/release/app-release.apk`
- SHA-256：`3e5431b543bbc8834d9e3540fe204600e96ea12c11e4d090ce85a2651a63718b`
- 签名 SHA-256：`f63b2f39ef358d19d3aaf8302c467dc69fab4668daa4a191029dc940f1fce3fa`
- 当时已目视核对安装后音源页面。

本轮后台修复已于后续任务开始前提交为 `275fc8b`；未推送、未发布。

## 边界

本轮修复同一进程内的生命周期和取消问题；队列快照可以持久化，但不承诺整个进程被系统杀死后自动恢复并开始播放。用户主动下载任务仍是现有 UI 工作流；自动播放音频缓存已经迁到会话。

CPU/Wi-Fi 锁不能绕过所有省电联网限制。正式包与 debug 包的电池豁免分别生效；需要真实网络及长时间锁屏观察才能进一步判断特定 ROM 的 Doze/DNS 行为。

## 接口依据

- [Media3 1.10.1 MediaSessionService 源码](https://github.com/androidx/media/blob/1.10.1/libraries/session/src/main/java/androidx/media3/session/MediaSessionService.java)：内部控制器绑定、onTaskRemoved、triggerNotificationUpdate、前台宽限期。
- [Android 后台播放文档](https://developer.android.com/media/media3/session/background-playback)：Player 与 MediaSession 由服务承载、服务与界面生命周期分离。

本轮通过 smart-search 抓取正文核对。`setForegroundServiceTimeoutMs(0)` 表示暂停等状态不保留默认前台宽限期，不能解释为无限保活。
