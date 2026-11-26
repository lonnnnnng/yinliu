# 在线更新与公开发布

公开版本从 1.0.0 / versionCode 1 开始，采用新的发布签名。私有测试版需卸载重装；应用代码不含签名文件或密码。

## 使用

设置 → 应用更新，支持手动检查、自动检查（每六小时最多一次）、下载线路选择、进度查看、取消和重试。离开页面可以继续下载，下载完成后由用户点击安装。首次安装需允许音流安装应用，授权返回后继续。更新提示使用与应用一致的深浅主题、字号、圆角和珊瑚红操作色。

## 实现

- `AppUpdateClient` 先读取 GitHub latest release，连接失败时从 `update.json` 及加速地址回退；仅接受固定命名的正式 APK。
- `AppUpdateManager` 由 Application 持有，检查与下载互斥；进度回调切回主线程，并以代次忽略取消后的迟到事件。
- 下载验证已发布大小及 SHA-256；安装前验证包名、递增版本号和当前应用签名。镜像只负责传输。
- 待安装文件与授权状态可在进程重建后恢复。FileProvider 仅共享 `cache/app-updates/`。
- 检查失败不会报告已是最新版，自动失败不弹窗；手动可重试或切换线路。发现版本后仍可重新检查元数据。

## 发布

仓库使用 GitHub Actions Secrets：`ANDROID_RELEASE_KEYSTORE_BASE64`、`ANDROID_RELEASE_STORE_PASSWORD`、`ANDROID_RELEASE_KEY_ALIAS`、`ANDROID_RELEASE_KEY_PASSWORD`。解码文件仅存在于 runner 临时目录，任务完成后删除。普通推送不触发 CI；从匹配 `versionName` 的版本标签手动运行 Android Release。

`tools/prepare_release.py` 从最终签名 APK 校验包名与版本，生成同名 APK、`update.json` 和 `SHA256SUMS`。工作流将三份文件作为同一个正式 Release 发布。

## 验证

- 236 项 JVM 测试通过，覆盖版本排序、正式资产识别、线路去重、元数据回退、未知响应长度、大小/摘要不匹配与取消清理。
- Redmi Note 8 Pro 独立包完成两项仪器测试：最新/失败页面、真实 APK 流式下载、重复请求拦截、签名校验、进程状态恢复、安装授权及权限返回恢复。
- 仪器测试通过 ActivityMonitor 拦截安装跳转，避免真的替换测试应用；正式 1.0.0 的在线检查在发布后另做公开 endpoint 与手机回验。
- `AppUpdateDeviceTest` 的 APK 夹具位于测试包外部 files 目录 `update-fixture.apk`，要求同 debug 签名、同测试包名和更高版本；不随源码或正式 APK 分发。
