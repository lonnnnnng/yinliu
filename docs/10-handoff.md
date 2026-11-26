# 本地开发与交接

更新日期：2026-11-26

## 项目与工具链

- 仓库：`https://github.com/lonnnnnng/yinliu.git`，当前分支 `main`。
- 本机目录：`/Users/long/Documents/CodexProjects/yinliu`。
- 环境：macOS、zsh、JDK 21、Android SDK 37；使用仓库 Gradle Wrapper。
- 应用包名：`com.lonnnnnng.musicplayer`；版本 `1.0.0 / 1`。
- `minSdk=26`、`targetSdk=36`、`compileSdk=37`，QuickJS binding `1.0.18`。

`local.properties` 指向本机 SDK，不能复制其他机器的路径。macOS 常见 SDK 路径为 `/Users/<用户名>/Library/Android/sdk`。

## 构建与测试

```sh
./gradlew --no-daemon --no-parallel :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug :app:assembleRelease
```

- JVM 单测：`app/src/test`。
- Android 回归：`app/src/androidTest`；脚本夹具仅 `assets/fixtures` 中两份受控测试资产，不进入主 APK。
- 多源及后台播放验收使用 `-PisolatedPlaybackTests=true` 构建独立 `.regression` 包；普通 debug 包名为 `.debug`。
- 设备命令必须先列出并确认目标 serial，再用 `adb -s <serial>`；测试包安装不能覆盖正式数据。
- 完整设备测试需显式选择测试类；数据库迁移、宿主能力、多源与后台播放均保留回归覆盖。

## 发布

公开版已重新建立提交历史并从 1.0.0 开始。正式签名保存在 Actions Secrets，仓库中不包含 keystore 或密码。运行 `Android Release` 时选择与版本一致的 `vX.Y.Z` 标签，工作流会构建、校验并发布 APK、update.json 和 SHA256SUMS。普通推送不触发 CI。

私有测试版与公开 1.0.0 的签名不同，旧安装需卸载后重装。旧历史与末版产物仅在维护者的本地私有备份中保留。

## 当前实现

- 应用更新由进程级 `AppUpdateManager` 持有，页面关闭不会取消下载；安装授权返回后保留待安装文件。自动检查每 6 小时一次，手动检查即时执行。
- APK 不内置解析源，通过单个 JS URL 或脚本文件导入。
- JS 运行时支持延迟计时器、HTTP 超时/取消、加密编码、宿主更新/配置事件及执行中断；兼容边界见 [宿主记录](13-host-parity-20261125.md)。
- `PlaybackSession` 随进程存活；界面重建不销毁队列或自动切歌，见 [后台播放记录](14-background-playback-20261125.md)。
- 多源先解析原曲再搜索候选；失败冷却 5 分钟，解析总预算 60 秒，见 [多源记录](15-multi-source-fallback-20261125.md)。
- 媒体通知支持返回应用，QQ/酷狗歌单详情与分页修复及 18 项真机回归见 [修复记录](16-notification-playlist-fixes-20261125.md)。
- 全局 UI 缩放、导航锚点和播放页调整及 Redmi 真机回归见 [界面修复记录](18-uiux-navigation-20261126.md)。
- 当前 UI 见 [界面职责](09-ui-direction.md)，历史原型页面已经移除。

## 可再生成的目录

`.gradle/`、`.kotlin/`、根 `build/`、`app/build/` 均可重建。历史审计日志和截图不纳入公开版本；旧提交已清理。清理不包括 `.git`、Gradle Wrapper 或本机 `local.properties`。正式签名不得放回源码目录。
