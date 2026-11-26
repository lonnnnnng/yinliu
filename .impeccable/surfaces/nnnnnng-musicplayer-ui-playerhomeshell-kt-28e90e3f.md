---
version: 1
slug: "nnnnnng-musicplayer-ui-playerhomeshell-kt-28e90e3f"
primary_target: "app/src/main/java/com/lonnnnnng/musicplayer/ui/PlayerHomeShell.kt"
related_targets: ["app/src/main/java/com/lonnnnnng/musicplayer/ui/PlayerPages.kt","app/src/main/java/com/lonnnnnng/musicplayer/ui/MusicAppTheme.kt"]
---

# 音流整体界面重设计

Mode: Operate。手机端，优先搜索、播放和个人音乐整理；保留真实内容、现有业务回调、Android 返回和深浅主题。

## Direction contract

THESIS: 搜索直达的私人音乐空间。首页先呈现搜索与个人聆听入口；歌曲名称和封面优先，管理操作归入菜单。

OWN-WORLD: 用户选择经典音乐 App，以 Apple Music、Spotify 的布局和精致度为参照。保留音流红，使用白色/炭黑双主题、系统中文字体清晰字阶、较宽留白。封面与文字左对齐，播放页以单张大封面和同步歌词切换为标识。

STORY: 打开即能搜索，点歌曲进入播放，收藏与自己的歌单易达。榜单和在线歌单仍可浏览，音源配置在设置内完整保留。

FIRST VIEWPORT: 24dp 水平边距；32sp 页面标题；56dp 搜索框；真实内容来源和榜单；歌曲行使用封面、标题、歌手、收藏与更多菜单。底部播放条显示48dp封面、曲名、播放和队列，下面是四个原生导航项。全屏播放用约280dp封面、28sp曲名和72dp主播放按钮。

FORM: 用户明确选择经典音乐 App 的常规设计方向（canon），参考 Apple Music 与 Spotify；seed:2aa3f2eed9b8adae。采用手机四目的地导航、搜索优先的首页和封面主导的播放器，使用原生 Material 控件。

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
