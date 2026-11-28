# 音流项目文档

本目录是 Kotlin 原生音乐播放器的项目启动文档。项目目标是参考 LX Music Mobile 的架构思想，做一个 Android 原生播放器，支持内置搜索/歌单能力、LX 自定义 JS 音源、后台播放、自动换源、歌词与缓存。

## 文档索引

- [00-overview.md](./00-overview.md): 项目目标、边界、核心结论。
- [01-requirements.md](./01-requirements.md): 功能需求、非功能需求、MVP 范围。
- [02-tech-stack.md](./02-tech-stack.md): Kotlin 原生实现推荐技术栈。
- [03-architecture.md](./03-architecture.md): 模块划分与核心调用链。
- [04-user-api-runtime.md](./04-user-api-runtime.md): LX 自定义 JS 音源运行时设计。
- [05-playback-and-resolver.md](./05-playback-and-resolver.md): 播放状态机、取 URL、缓存、重试、自动换源。
- [06-data-model.md](./06-data-model.md): 核心数据模型与持久化规划。
- [07-roadmap.md](./07-roadmap.md): 分阶段实施路线。
- [08-risks.md](./08-risks.md): 技术风险、合规风险与工程注意事项。
- [09-ui-direction.md](./09-ui-direction.md): 当前播放器 UI 方向、壳层职责与后续拆分步骤。
- [10-handoff.md](./10-handoff.md): 换机交接、环境恢复、验证命令与当前状态。
- [11-content-sources.md](./11-content-sources.md): 当前内容数据源、请求接口、字段解析、JS 播放解析源和本地数据接入说明。

## 当前实现与验证

- [18-netease-ui-20261129.md](18-netease-ui-20261129.md)：1.1.0 网易云音乐风格 UI/UX 改造及 POCO 真机验收。

- [12-engine-validation-20261125.md](12-engine-validation-20261125.md)：第一轮引擎与外部源历史验收摘要。
- [13-host-parity-20261125.md](13-host-parity-20261125.md)：宿主扩展、执行中断和兼容边界。
- [14-background-playback-20261125.md](14-background-playback-20261125.md)：后台队列生命周期与连续播放。
- [15-multi-source-fallback-20261125.md](15-multi-source-fallback-20261125.md)：多源顺序、冷却和时间预算。
- [16-notification-playlist-fixes-20261125.md](16-notification-playlist-fixes-20261125.md)：媒体通知返回应用、QQ/酷狗歌单详情与统一真机验证。
- [17-icon-redesign-20261126.md](17-icon-redesign-20261126.md)：新应用图标、系统单色图标与真机渲染验收。

当前仓库保留可重复运行的回归测试；历史原始证据与一次性审计入口通过 Git 历史查询。当前模块为单一 `app`，多模块设计章节属于后续方向。
