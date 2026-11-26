# 内容数据源与接入方式

> 核验日期：2026-11-25。本文以仓库当前 Kotlin 实现为主。第三方接口和用户提供的远程脚本会变化，本文不代表服务端仍可用或获得接口授权。

## 先区分三类来源

| 来源类别 | 用途 | 当前实现 | 会不会直接给播放器可播 URL |
| --- | --- | --- | --- |
| 内置内容源 | 搜索歌曲、榜单、歌单、歌词和歌曲元数据 | 酷我、QQ 音乐、网易云、酷狗、咪咕五个平台 SDK | 不会。它们将平台响应映射为 `MusicItem`，播放 URL 另由解析源取得 |
| 播放解析源 | 根据歌曲平台 ID 和音质取播放 URL | 用户导入的 LX 风格 JS 脚本，经 QuickJS 运行 | 会。返回的 HTTP(S) URL 交给 Media3 |
| 本地媒体与直链 | 播放外部打开/分享的文件及下载缓存 | `content://` / `file://`、已下载音频 | 会绕过 JS 解析，直接交给播放器 |

所以“酷我搜索到歌曲”与“酷我解析出播放地址”是两件事：前者由内置 SDK 取得元数据，后者取决于已导入脚本是否声明并实现相应平台的 `musicUrl` 能力。

## 五个内置平台

以下域名和路径是源码当前配置的 HTTP 接口。个别 SDK 允许构造时注入 endpoint；表格记录默认值。代码使用这些地址、网页 Referer 或客户端参数，不等于它们是稳定、公开、受支持的开发者 API。

| 平台（source ID） | 默认请求域名与主要路径 | 已接入能力 |
| --- | --- | --- |
| 酷我（`kw`） | `search.kuwo.cn/r.s`；`wbd.kuwo.cn/api/bd/bang/bang_info`；`wapi.kuwo.cn/api/pc/classify/playlist/getRcmPlayList`；`nplserver.kuwo.cn/pl.svc`；`kuwo.cn/openapi/v1/www/lyric/getlyric` | 搜索、榜单、歌单、歌词、公开歌单导入 |
| QQ 音乐（`tx`） | `u.y.qq.com/cgi-bin/musics.fcg`；`c.y.qq.com/splcloud/fcgi-bin/fcg_get_diss_by_tag.fcg`；`c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg`；详情回退 `u.y.qq.com/cgi-bin/musicu.fcg` | 搜索、榜单、歌单、歌词、公开歌单导入 |
| 网易云（`wy`） | `music.163.com/api/search/get/web`；`/api/toplist/detail`；`/api/playlist/list`；`/api/v6/playlist/detail`；`/api/song/detail`；`/api/song/lyric` | 搜索、榜单、歌单、歌词、公开歌单导入 |
| 酷狗（`kg`） | `songsearch.kugou.com/song_search_v2`；`m.kugou.com/rank/list`、`/rank/info/`；列表 `m.kugou.com/plist/index`；详情 `http://www2.kugou.kugou.com/yueku/v9/special/single/{id}-5-9999.html`；分享歌单 `m.kugou.com/songlist/{id}/` | 搜索、榜单、歌单、公开歌单导入；当前 SDK 未实现歌词 |
| 咪咕（`mg`） | `app.c.nf.migu.cn/MIGUM2.0/v1.0/content/search_all.do`；`/MIGUM3.0/v1.0/template/rank-list/release`；`/MIGUM2.0/v1.0/content/querycontentbyId.do`；`/MIGUM3.0/resource/playlist/v2.0`、`/MIGUM3.0/resource/playlist/song/v2.0`；榜单详情另用 `c.musicapp.migu.cn` | 搜索、榜单、歌单、公开歌单导入；当前 SDK 未实现歌词 |

代码位置：[SourceRegistry.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/SourceRegistry.kt)、[SourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/SourceSdk.kt)、[NeteaseSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/NeteaseSourceSdk.kt)、[TencentSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/TencentSourceSdk.kt)、[KugouSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/KugouSourceSdk.kt)、[KuwoSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/KuwoSourceSdk.kt)、[MiguSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/MiguSourceSdk.kt)。

### 各接口怎样接入和解析

- **网易云**：搜索请求使用 `s/type/offset/limit`，读取 `code`、`result.songCount` 和 `result.songs`；歌曲模型兼容 `ar/artists`、`al/album`、`dt/duration` 等字段。榜单从 `/api/toplist/detail` 的 `list` 解析，榜单曲目与歌单曲目走 playlist detail，缺字段时可再用 song detail 补齐。歌词从 `lrc.lyric` 取值。源码：[NeteaseSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/NeteaseSourceSdk.kt#L37)。
- **QQ 音乐**：搜索、榜单、歌词通过 POST JSON RPC 风格请求 `/cgi-bin/musics.fcg?sign=...`，请求体包含模块名、方法名和参数；歌曲结果从 `req.data.body.item_song` 读，歌词响应取 `lyric.data.lyric` 并 Base64 解码。歌单列表走 GET；旧详情返回非零 `subcode` 或缺少 `cdlist` 时，回退 POST `music.srfDissInfo.aiDissInfo/uniform_get_Dissinfo`，保留 `song_begin/song_num` 分页。歌曲映射兼容旧扁平字段与新版 `file/album` 嵌套结构。曲目模型保留 `mid`、`media_mid`、`albumMid` 等平台字段供解析脚本使用。源码：[TencentSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/TencentSourceSdk.kt#L43)。
- **酷狗**：搜索从 `data.total`、`data.lists` 读结果；榜单取 rank list/info JSON；歌单列表来自 plist 接口，普通歌单读取完整网页的 `global.data` JSON 数组，并从 `global` 对象提取标题与封面；歌曲按客户端页长切片，页面中的毫秒时长直接保留，不执行网页脚本，未识别的结构会报错，分享歌单则从 `window.$output` 中解析。歌曲标识以 hash 为主，额外保留不同音质对应的 hash。源码：[KugouSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/KugouSourceSdk.kt#L37)。
- **酷我**：搜索用 `all/pn/rn` 等参数读取 `TOTAL` 与 `abslist`。榜单请求将客户端参数、榜单 ID 和分页字段交给 `KuwoWbdCrypto` 组装签名参数，响应再解码 `data.musiclist` 或 `data.list`。歌单详情读 `musiclist/total/title/info/pic`；歌词优先取 `data.lyric`，否则将 `lrclist` 的行和时间组装为 LRC。源码：[KuwoSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/KuwoSourceSdk.kt#L43)。
- **咪咕**：搜索接口通过 `searchSwitch` 指定只查歌曲或歌单，读取 `songResultData.totalCount/result`；榜单由目录模板和榜单 ID 查询；歌单先取元信息，再按 `playlistId/pageNo/pageSize` 取 `data.songList`。响应要求 `code == "000000"`，歌曲字段兼容 `songId/id`、`songName/name` 等。源码：[MiguSourceSdk.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/MiguSourceSdk.kt#L35)。

各 SDK 将平台字段统一映射到 `MusicItem(id, source, name, singers, albumName, durationMs, artworkUrl, qualities, sourceExtra)`。`sourceExtra` 保留平台私有 ID（如 `songmid`、`hash`、`copyrightId`、`strMediaMid`、`albumMid`），后续 JS 脚本会用这些 ID 查询播放地址。字段定义见 [MusicModels.kt](../app/src/main/java/com/lonnnnnng/musicplayer/model/MusicModels.kt#L20)；共享 OkHttp 默认连接/读取超时 20 秒、整次调用 30 秒，见 [SourceHttpClient.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/SourceHttpClient.kt#L6)。

### 域名归属和 API 性质

源码显示五个平台 SDK 直接向上表中的平台域名发 HTTP 请求，没有看到统一的第三方音乐聚合服务器。QQ 请求构造模块/方法和签名参数；酷我部分接口带客户端标识并执行签名/响应解码；多处请求带网页 Referer 或模拟客户端参数。这些是当前实现方式的证据，**不能单凭它们证明接口是官方公开 API、已获授权、未来兼容或当前可用**。本轮读取到 [QQ 音乐开发者平台的 Android OpenAPI 文档](https://developer.y.qq.com/static/docs/edge/android/javadoc/core/com.tencent.qqmusic.openapisdk.core.openapi/-open-api/index.html)，但仓库这里使用的是原始 HTTP 接口，不能据此视为已接入该官方 SDK。项目没有记录其余平台接口的官方 API 合同或维护承诺。

## 播放解析源：单个 JS 脚本和播放 URL

APK 不内置 JS 解析脚本或远程清单 URL。用户可以导入单个 HTTP(S) JS 地址，也可以选择本地 JS 文件或从系统文件管理器/其他 App 接收脚本。在线导入要求脚本开头带 LX 元信息注释。[导入器](../app/src/main/java/com/lonnnnnng/musicplayer/userapi/UserApiImporter.kt#L13) [元信息解析器](../app/src/main/java/com/lonnnnnng/musicplayer/userapi/UserApiParser.kt#L3)

接入后大致按以下流程运行：

1. `UserApiImporter` 下载单个脚本，解析 `@name`、`@version`、`@author` 等注释元数据。
2. `QuickJsUserApiRuntime` 创建 QuickJS 上下文，装载 `lx` 兼容对象和原生 HTTP bridge，执行脚本并等待 `lx.EVENT_NAMES.inited`。脚本在 `sources` 中声明支持的平台、`actions` 和音质。
3. 应用把脚本原文存入私有 `filesDir/scripts/`，把元数据与每个平台能力存入 Room；导入成功才会保存该次初始化所得能力。[UserApiRepository.kt](../app/src/main/java/com/lonnnnnng/musicplayer/persistence/UserApiRepository.kt#L32)
4. 播放时 `PlaybackController` 调用 `EnabledUserApiMusicResolver`。解析器按当前/启用顺序挑出声明了对应平台 `musicUrl` 的脚本；请求 payload 包含 `source`、`action="musicUrl"`、`info.type`（音质）和平台歌曲信息（名称、歌手、平台 ID、时长等）。
5. JS 处理器调用 `lx.request()` 经 OkHttp bridge 请求它自己的上游，再返回 HTTP(S) URL。Kotlin 校验返回值后缓存 URL 并交给 Media3；播放 URL 失败会清缓存并刷新重试。

关键实现：[MusicPlayerApp.kt](../app/src/main/java/com/lonnnnnng/musicplayer/ui/MusicPlayerApp.kt#L1001) [QuickJsUserApiRuntime.kt](../app/src/main/java/com/lonnnnnng/musicplayer/userapi/QuickJsUserApiRuntime.kt#L47) [UserApiMusicResolver.kt](../app/src/main/java/com/lonnnnnng/musicplayer/resolver/UserApiMusicResolver.kt#L89) [EnabledUserApiMusicResolver.kt](../app/src/main/java/com/lonnnnnng/musicplayer/resolver/EnabledUserApiMusicResolver.kt#L32) [PlaybackController.kt](../app/src/main/java/com/lonnnnnng/musicplayer/playback/PlaybackController.kt#L97)。

`lx.request` 只接收 HTTP(S)，通过 OkHttp 异步请求，脚本 `timeout` 已作为整次 call 的期限生效（缺省 20 秒、上限 60 秒）；取消函数、脚本销毁和请求结束会中断相关网络任务。`setTimeout` 按真实延迟调度，重载/销毁会取消待执行计时器。AES、RSA、MD5 和字节编解码均已实现。解析器单次 `musicUrl` 请求默认 15 秒、失败重试一次，URL 校验要求以 HTTP(S) 开头；这些机制不保证第三方服务或所有 LX 脚本可用，详见[运行时实现与差距](04-user-api-runtime.md)。

## 公开歌单链接和本地音频

- **公开歌单链接**：`PublicPlaylistImportParser` 按域名或显式 source ID 识别网易云、QQ 音乐、酷我、酷狗、咪咕的公开歌单链接/ID，映射到相应 SDK 的歌单详情接口；导入控制器检查该内容源已启用且支持公开导入，然后分页拉取、合并去重并保存到本地歌单。它导入的是歌曲元数据，不会导入/绕过播放解析源。[PublicPlaylistImport.kt](../app/src/main/java/com/lonnnnnng/musicplayer/source/PublicPlaylistImport.kt#L6) [DiscoverMusicController.kt](../app/src/main/java/com/lonnnnnng/musicplayer/discovery/DiscoverMusicController.kt#L211)
- **外部打开/分享/缓存直链**：本地文件 URI 或已知直链直接交给 `PlaybackController.playDirectUrl()`；它们不进入在线解析源缓存、能力筛选或跨平台换源流程。[播放解析设计](./05-playback-and-resolver.md#本地音频与直链)

## 管理和排查入口

- 内容源开关、顺序和默认内容源保存在 `ContentSourcePreferences`；默认顺序 `kw → tx → wy → kg → mg`，调整后会影响跨源搜索、默认回退和歌单来源排序。[ContentSourcePreferences.kt](../app/src/main/java/com/lonnnnnng/musicplayer/model/ContentSourcePreferences.kt#L6)
- 播放解析源可单独导入、启用、停用、排序和设为当前源；“当前源”优先解析，其余启用脚本提供兜底。[UserApiDao.kt](../app/src/main/java/com/lonnnnnng/musicplayer/persistence/db/UserApiDao.kt#L45) [EnabledUserApiMusicResolver.kt](../app/src/main/java/com/lonnnnnng/musicplayer/resolver/EnabledUserApiMusicResolver.kt#L150)
- 找不到歌曲：检查内容源是否启用及 SDK 请求/字段解析；能搜索但不能播放：检查脚本是否已导入启用、初始化能力是否含当前平台 `musicUrl` 和可用音质；能播放但链接报错：检查解析脚本返回 URL 和上游服务。内容源 HTTP 响应不会自动作为播放 URL 使用。

## 本次核验的边界

- 已通过仓库源码核对五个内置 SDK、统一模型、来源注册、公开歌单、外部音频导入和用户脚本运行时。
- 不再内置或自动导入远程解析源清单；单个 JS 脚本的来源和上游 API 由用户选择并负责核验。
- 未执行线上歌曲搜索、歌单抓取、歌词请求或实际播放；接口实时可用性、账号/地区限制、内容授权状态均**未验证**。
- 本文是当前实现清单，不是接口规范；服务端改动时应以实际响应和脚本源文件重新核验。
