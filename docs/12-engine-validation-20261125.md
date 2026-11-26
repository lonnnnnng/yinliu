# 引擎修复与 README 音源统一验收（2026-11-25）

> 历史验收摘要：本轮仓库清理已移除原始日志、JSON 和截图。原始证据可在 Git 提交 `3eece39` 中查阅，本文保留当时结论，不代表当前在线服务可用性。
本文件记录第一轮验收；后续宿主事件、保护、中断和溯音修复见 [第二轮验收](13-host-parity-20261125.md)。

## 结论

定时器、HTTP 超时/取消、AES/RSA 与字节编码三组修复已全部完成后统一验证：217 项 JVM 单元测试通过，15 项 Redmi Android QuickJS 回归通过，debug/release 构建通过。

[pdone/lx-music-source README](https://github.com/pdone/lx-music-source/blob/07dca9589e3734b140ec4ef396ee29dfe63687a2/README.md) 当前提供 **19 个可导入源**，另列一个已下架警告项 LX。19 个均在 Redmi 修复后的同一引擎中完成独立进程审计：**17 个在真实网络下初始化成功，10 个对样本返回 URL，其中 7 个媒体 URL 返回有效音频头**。这些是本次样本验证数量，不能换算成全平台/全部歌曲的兼容率。

## 环境和方法

- 设备：Redmi Note 8 Pro，Android 16 / Lineage；仅操作 serial `wsvwypiz7xwslvl7`。同时连接的 POCO 未操作。
- 代码：基于音流 1.0.30/35 的引擎修复（随后提交 f6f6b2f），未创建新 Release。正式 APK SHA-256：`c6a934fde2642808cb69baf6ee48ffea2b67fb0ff70f923957ba581848c4433d`。
- 上游脚本固定提交：`07dca9589e3734b140ec4ef396ee29dfe63687a2`；每份原始脚本 SHA-256、版本、能力、请求阶段和 HTTP 状态曾保存在历史 source-audit.json。脚本本身不内置到正式 APK。
- 原版移动端接口对照：[user-api-preload.js](https://github.com/lyswhut/lx-music-mobile/blob/0669d1b6d419967822ff52ec06e50b9613bfd136/android/app/src/main/assets/script/user-api-preload.js) 及同提交的 Android QuickJS/AES/RSA helper；未安装原版 App 做逐源 A/B，因此“原版也没有 showConfigView”是固定提交源码结论，不是原版设备实测。
- 先用模拟 HTTP 检查 QuickJS 能否执行，再用真实网络分别初始化、请求 URL、GET Range 读取最多 64 字节媒体头。每份脚本独立启动 instrumentation，外部进程期限 45 秒。本次没有触发进程超时。
- 样本：酷我 `kw:665790688`，“你走以后我才敢说爱你”/山野葫芦，优先 320k；Flower、Grass 按声明能力使用 128k。其他平台、其他歌曲、全曲完整性、全部音质未穷举。
- “通过”指取到 URL 后确认 HTTP 2xx 和 MP3/ID3 等媒体签名；仅返回 URL、仅初始化成功均不算媒体通过。批量探测没有逐个完整听播。
- 模拟响应只用于引擎探测，通用 JSON 不能满足所有源的业务协议，因此模拟失败不能直接定性不兼容。SixYin 模拟响应提示版本关闭，但真实响应初始化成功；Juhe 既有专用 fixture 用例通过，本次真实初始化受 HTTP 429 阻断。

## 19 个源逐项结果

| README 源 | 脚本版本 | 真实初始化 | 声明平台 | 样本解析/媒体结果 |
| --- | --- | --- | --- | --- |
| [changqing](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/changqing/latest.js) | 1.3.0 | 通过 | kg,tx,wy,kw,mg | 返回 URL，但媒体服务 yinyue.haitangw.net 回 HTTP 522 |
| [feichangdao](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/feichangdao/latest.js) | v5 | 通过 | wy,tx,kw,kg,mg,qs | 通过：HTTP 206 / audio/mpeg / ID3 音频头 |
| [fish](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/fish/latest.js) | 1.9.0 | 通过 | kw,wy,kg,tx,mg | 通过：HTTP 206 / audio/mpeg / ID3 音频头；真实更新检查也已执行 |
| [flower](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/flower/latest.js) | 1 | 通过 | kw,wy,mg,tx,kg | 解析失败：/flower/v1/url 接口 HTTP 404；本样本音质 128k |
| [grass](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/grass/latest.js) | 1 | 通过 | kw | 解析失败：/grass/v1/url 接口 HTTP 404；本样本音质 128k |
| [helloworld](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/helloworld/latest.js) | 260925 | 通过 | kw,kg,tx,wy,mg,local | 通过：HTTP 206 / audio/mpeg / MPEG 音频头 |
| [huanyin](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/huanyin/latest.js) | v3 | 通过 | tx,kw,wy,mg | 返回 URL，但 music-dl.sayqz.com 无法解析 DNS |
| [huibq](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/huibq/latest.js) | v1.2.0 | 通过 | kw,kg,tx,wy,mg | 解析失败：lxmusicapi.onrender.com 返回 HTTP 503 |
| [hyw](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/hyw/latest.js) | v1.2.0 | 通过 | kw,tx,wy,mg,qs,bili,ytb,xm,kg | 解析失败：103.79.184.97 HTTP/2 REFUSED_STREAM |
| [ikun](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/ikun/latest.js) | v22 | 通过 | kw,wy,git | 解析失败：api.ikunshare.com 无法解析 DNS |
| [jiexiang](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/jiexiang/latest.js) | 2.3.0 | 通过 | tx,wy,kw,kg,mg | 返回 URL，但 zrcdy.dpdns.org 返回 HTTP 404 / HTML |
| [juhe](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/juhe/latest.js) | 3 | 失败 | — | 初始化失败：/init.conf 返回 HTTP 429，脚本抛“脚本初始化失败” |
| [qdy](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/qdy/latest.js) | 9.3 93特供版 DeepSeek优化 | 通过 | wy,tx,kw,kg,mg,qsvip | 通过：HTTP 206 / audio/mpeg / ID3 音频头 |
| [qingliang](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/qingliang/latest.js) | 2.1.0 | 通过 | tx,wy,kw,kg | 通过：HTTP 206 / audio/mpeg / ID3 音频头 |
| [sixyin](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/sixyin/latest.js) | v1.2.1 | 通过 | kw,kg,tx,wy,mg | 初始化通过；解析请求 mobi.kuwo.cn 返回 HTTP 403 |
| [suyin](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/suyin/latest.js) | v1 | 失败 | — | 初始化不兼容：第 521 行注册 EVENT_NAMES.showConfigView，当前与对照原版移动端均未定义该事件 |
| [xinghai](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/xinghai/latest.js) | v3.2.18 | 通过 | wy,tx,kg,kw,mg,qs | 初始化通过；yy.zddyr.top 取令牌连续 Connection reset，未取得 URL |
| [xinglan](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/xinglan/latest.js) | v4.0.2 | 通过 | tx,wy,kw,kg,mg,qs | 通过：HTTP 206 / audio/mpeg / ID3 音频头 |
| [yuningxi](https://raw.githubusercontent.com/pdone/lx-music-source/07dca9589e3734b140ec4ef396ee29dfe63687a2/yuningxi/latest.js) | v1.2.5 | 通过 | tx,wy,kw,kg,mg | 通过：HTTP 206 / audio/mpeg / ID3 音频头 |

LX（独家音源）已从当前 README 的导入链接中移除。README 明确警告它可在具备 Node 能力的宿主中执行 shutdown 强制关机，并链接 Issue #16；本次不下载、不执行该已下架项。

## Fish 与正式应用验证

- GitHub Raw URL 导入在 Redmi 上失败于 **下载阶段 Connection reset**，还未进入 JS 执行；历史下载验证日志记录该错误，不能把 runner 的 `OK (1 test)` 当作导入成功，须查看其中 `audit.failedStage`。
- 从电脑取得并核对 SHA-256 的同一份 Fish v1.9.0 通过系统文件打开流程成功导入正式应用。页面显示 **3 个可用、已启用 3 个、已保存 3 个**；原有长青和非常刀保留。导入流程曾自动将 Fish 设为当前源；重启确认 Fish 已持久化后，已恢复用户原有长青默认选择，Fish 继续保留并启用。
- Fish 在独立真实网络审计中初始化成功，并为样本取得 HTTP 206、audio/mpeg、ID3 音频响应；不再发生旧实现中递归 timer 导致 load 不返回的问题。
- 正式包用相同签名覆盖安装，firstInstallTime 保持不变，未清数据。正式播放器中样本歌曲 MediaSession 为 PLAYING、进度推进到约 40 秒（后续恢复播放约 50 秒）。正式 UI 未做清缓存/逐源隔离，不能把这段播放单独归因到某一个解析源；逐源证据以独立审计为准。设备静音设置未调整，未做主观听音验收。

## 本次修复覆盖与仍存差距

| 项目 | 已验证结果 | 剩余边界 |
| --- | --- | --- |
| 定时器 | 真正毫秒延迟、参数传递、微任务先执行、clearTimeout；递归轮询不阻塞初始化；重载/销毁清理通过 | 调度器是协程 Job，原版是 Handler，极端同时到期顺序/时间误差未逐条对照 |
| HTTP | 实际异步竞速、整次 call 期限含流式 body、显式取消单次回调、切歌/请求结束/销毁取消、二进制 body/响应通过 | 底层网络栈不同；原版默认 timeout/取消回调具体时序未逐版本对照；multipart 仅文本字段 |
| 加密 | CBC PKCS7 等效填充、实际 ECB transformation、X.509 RSA NoPadding、MD5、随机字节通过 JVM 与 Android 向量 | 随机字节使用 SecureRandom；原版 Math.random；其他 Android provider 未测 |
| 编码 | 标准 UTF-8（含中文/emoji）、所有 256 字节 Base64 round-trip、hex、TypedArray 子视图通过 | 原版非标准 UTF-8/无效输入/多字节 typed array 的边缘行为未逐 bug 复制 |
| 扩展事件 | request/inited 协议可用，env 已改为 mobile | updateAlert 目前是 no-op；showConfigView 未实现，对照原版移动端也未定义，溯音脚本因此不兼容 |
| 安全与执行控制 | Session 隔离、native close 串行、挂起任务可取消通过 | 原版冻结全局、限制 eval/Function 等未逐项移植；当前 binding 不能可靠抢占同步 JS 死循环/无限微任务链 |
| 元数据与资源限制 | 通用 request 可返回 JSON，已有 lyric/pic 客户端继续存在 | 未穷举原版 local actions 校验规则、全局对象、日志/更新 UI、输入长度/内存限制等全部行为 |

结论是当前三组阻塞兼容性的引擎缺陷已修复，常见脚本可执行；**不能称为与原版 100% 相同**。绝大多数本次源失败发生在外部服务，完善引擎也不会修复 HTTP 404/429/503/522 或 DNS 失效。

## 回归证据与复现

- 217 项 JVM 测试统计
- 15 项合并 Android 回归输出
- 19 源 mock/live 分阶段结果与脚本指纹
- [运行时架构及接口](04-user-api-runtime.md)

Gradle connectedDebugAndroidTest 因下载 Google UTP 依赖 TLS 握手失败未启动；同一测试 APK 通过 am instrument 跑完。Lineage 的 run-as 因 SELinux fromRunAs context 拒绝访问，测试夹具改放 /data/local/tmp；没有改 SELinux、没有使用 root。

一次性外部音源批量审计入口及其临时目录已移除。当前回归保留自包含的引擎、HTTP、宿主事件和多源解析测试，不依赖设备上的历史临时文件。
