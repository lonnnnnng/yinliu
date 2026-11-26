# 应用图标重设计（2026-11-26）

## 设计

用户认为旧白圆盘红底音符与现有界面不搭，并选择“流动声纹与唱片融合”。图标沿用深色主界面与珊瑚红识别色：炭黑 `#111113` 背景，珊瑚红 `#FF728A` 唱片，一条贯穿唱片的声纹留白和浅色轴心。唱片刻纹只留两段细弧，避免图标缩小时与声纹争抢。

- Android 8–12：自适应圆形与圆角遮罩共用 VectorDrawable 前景和炭黑背景，所有主体收在系统 72dp 内容区域。
- Android 13+：提供几何相同、由系统着色的单色图层，适配主题图标。
- 通知小图标：沿用声纹与轴心轮廓，移除唱片细纹以适应 24dp 绘制。
- 启动页继续使用现有透明启动标记，不另加第二套图形。

## 验证

设备：Redmi Note 8 Pro（`wsvwypiz7xwslvl7`，Android 16）。

- `BrandIconCaptureTest` 用 Android 的 VectorDrawable 和 AdaptiveIconDrawable 绘制圆形、圆角、设备遮罩、单色着色及 24/32/48/64px 缩放。输出：`/tmp/yinliu-icon-20261126/native/brand-icons.png`。
- 正式包安装后在系统“应用信息”页确认包图标，Android 16 主题图标预览见 `brand-icons.png` 的单色样本。
- 独立视觉复核结论：圆形/圆角裁切通过；32–64px 清晰，24px 时刻纹变弱但唱片、声纹和轴心仍可辨；单色版几何一致。复核范围仅图标，不涉及播放器页面。
- 230 项 JVM 单测、Android 测试编译、正式 APK 构建通过；发布时以最终 Gradle 输出为准。

## 资源

- 彩色前景：`app/src/main/res/drawable/ic_launcher_foreground.xml`
- 单色前景：`app/src/main/res/drawable/ic_launcher_monochrome.xml`
- 通知标记：`app/src/main/res/drawable/ic_notification_music.xml`
- Android 13+ adaptive icon：`app/src/main/res/mipmap-anydpi-v33/`

发布版本：音流 1.0.34（versionCode 39）。
