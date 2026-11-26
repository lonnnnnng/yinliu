# 媒体通知跳转与 QQ / 酷狗歌单详情修复

作者：long

验证日期：2026-11-25

基线：`453bbba`（1.0.32）；修复于 2026-11-25 完成验证，纳入 2026-11-26 的 1.0.33 发布。

## 已确认的问题

- 媒体会话没有设置 `sessionActivity`，设备 `dumpsys media_session` 显示 `launchIntent=null`。通知能控制播放，但没有返回应用的入口。
- QQ 推荐歌单 `7707261125` 列表正常，旧详情接口返回 `{"code":0,"subcode":4000,"msg":"check privacy error!"}`。原版 LX 会回退到统一详情接口，当前实现此前缺少回退。
- 酷狗详情依赖移动网页 `<em>` 内嵌数据，响应会受 UA 和重定向影响；桌面落地页的数据结构不同，移动预览也不代表完整歌单。Android ICU 正则与 JVM 不同，未转义的字面量右花括号会直接抛 `PatternSyntaxException`；新增解析的真机测试也复现了这一差异，已修正并加入离线 Android 回归。
- 歌单详情异常只写日志，界面在加载结束且没有结果时仍显示“正在加载歌曲”。分页失败时还会提前推进页码。

## 实现

- `MusicPlaybackService` 为 MediaSession 设置显式 MainActivity PendingIntent，使用不可变标记和 `CLEAR_TOP/SINGLE_TOP`，复用已有页面与进程级播放会话。
- QQ 保留旧接口，非零 `subcode` 或缺少 `cdlist` 时请求 `music.srfDissInfo.aiDissInfo/uniform_get_Dissinfo`；使用 `song_begin/song_num` 分页，校验业务响应，兼容新版嵌套 `file/album` 歌曲字段。
- 酷狗普通歌单使用原版完整页面 `http://www2.kugou.kugou.com/yueku/v9/special/single/{id}-5-9999.html`，只解析 `global.data` JSON 与标题/封面，不执行脚本。网页中的毫秒时长保留，客户端分页切片，保留 320k/FLAC hash；无法识别的页面明确报错。分享 GCID 路径保持原有实现。
- 详情页展示失败原因和重试入口；翻页失败保留已加载歌曲并停止自动重试，成功后才推进页码。刷新从第一页重新加载；请求序号阻止旧请求覆盖新歌单。

## 统一验证

设备：Redmi Note 8 Pro（`wsvwypiz7xwslvl7`），Android 16。未操作另连的 POCO。

- 230 项 JVM 单测全部通过。
- debug、release、Android 测试 APK 构建成功，`git diff --check` 通过。
- 同一最终代码的 18 项真机测试全部通过，耗时 106.638 秒：15 项后台播放生命周期回归、2 项在线歌单全分页验证、1 项 Android ICU 离线解析回归。
- QQ `7707261125`：3 页、66 首；酷狗 `9126490`：5 页、140 首。全页歌曲数量与总数一致，未发现跨页重复，检查了标题、平台和时长。
- 通知自动测试读取实际已发布通知的 `contentIntent`，确认其与 MediaController 的 sessionActivity 一致；使用测试发送方的 shell 启动权限触发该 PendingIntent，连续返回已有页面、关闭页面后重建均成功，同一任务/会话且播放继续。它不等同于下拉面板触摸测试。
- 正式 release 包手动点击锁屏媒体卡的曲名，实际回到原酷狗详情页，播放保持进行。该 ROM 的下拉面板未显示媒体卡，无法在该面板完成触摸验收；锁屏媒体卡已实际验收。
- 正式包界面确认 QQ“已加载 30 / 66 首”、酷狗“已加载 30 / 140 首”，歌曲、歌手与封面正常显示。在线测试验证其余分页。

独立回归包曾因通知权限未开启无法显示通知，授予权限后该 ROM 的下拉面板仍不展示媒体卡，故改为通知真实 PendingIntent 的生命周期测试，并补正式包锁屏点击。正式包的通知权限未自动修改。测试结束后恢复暂停，未清除正式包数据。

```sh
./gradlew --no-daemon --no-parallel -PisolatedPlaybackTests=true \
  :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease

adb -s wsvwypiz7xwslvl7 shell am instrument -w -r \
  -e class com.lonnnnnng.musicplayer.playback.BackgroundPlaybackLifecycleTest,com.lonnnnnng.musicplayer.source.OnlinePlaylistLiveTest,com.lonnnnnng.musicplayer.source.KugouPlaylistParsingTest \
  -e livePlaylists true \
  com.lonnnnnng.musicplayer.regression.test/androidx.test.runner.AndroidJUnitRunner
```

在线歌单测试需显式传入 `livePlaylists=true`，不作为普通离线测试的网络依赖，也不写用户资料。

## 安装与证据

已同签名覆盖 Redmi 正式包，版本为 `1.0.32 / 37`（本地修复构建，不是 GitHub 已发布二进制）。安装更新时间 `2026-11-25 23:45:46`，首次安装时间仍为 `2026-11-25 13:49:32`。

- 当时 APK：`app/build/outputs/apk/release/app-release.apk`（后续发版会覆盖此构建路径）
- SHA-256：`177fc0f5845c584db7b0c246695425d1b5473384087fb34545ab9c802461938c`
- 本轮临时证据：`/tmp/yinliu-notification-20261125/`；最终构建 `build-complete.log`，统一回归 `unified-device-complete.log`，正式包截图 `qq-detail-release.png`、`kg-detail-release.png`、`release-lock-media.png`、`release-lock-click-result.png`。

平台接口未来可用性与其它歌单未作保证；本轮验证的是公开内容元数据加载，不代表每首歌的 JS 播放解析均可用。

## 1.0.33 发布构建（2026-11-26）

- 版本：`1.0.33 / 38`，功能代码沿用上述真机通过版本，本次仅更新版本信息与文档。
- Gradle 单测、Android 测试编译和正式 APK 构建通过；230 项单测结果无失败。未重复运行上一节的 18 项真机回归。
- 制品：`yinliu-v1.0.33-release.apk`。
- APK SHA-256：`9f074c0ec137270dbb26900fadb9e250ea748eb9f501dd564207169864f523f9`。
- 签名证书 SHA-256：`f63b2f39ef358d19d3aaf8302c467dc69fab4668daa4a191029dc940f1fce3fa`，与现有正式版一致。
- 发布地址：[v1.0.33](https://github.com/lonnnnnng/yinliu/releases/tag/v1.0.33)。

## 参考正文

- [Media3 1.10.1 MediaSession](https://github.com/androidx/media/blob/1.10.1/libraries/session/src/main/java/androidx/media3/session/MediaSession.java)：API 33 起系统媒体通知直接从会话读取 sessionActivity，旧通知使用 contentIntent。
- [原版 LX QQ 歌单实现](https://github.com/lyswhut/lx-music-mobile/blob/master/src/utils/musicSdk/tx/songList.js)：`getListDetail` → `getListDetail2` 回退、统一详情接口及嵌套歌曲字段。
- [原版 LX 酷狗歌单实现](https://github.com/lyswhut/lx-music-mobile/blob/master/src/utils/musicSdk/kg/songList.js)：`getListDetailBySpecialId`、完整页面地址与 `global.data` 提取。

上述正文通过 smart-search 抓取，接口行为另以当前网络实际请求与真机结果核对。
