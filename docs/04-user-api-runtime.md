# LX 自定义 JS 音源运行时

## 目标和边界

音流使用 Android QuickJS 执行导入的 LX 自定义音源。兼容目标是原版移动端提供的 lx 宿主 API 和常见解析脚本行为；这不是 Node.js 或浏览器环境，也不代表 QuickJS 实现、线程模型或全部 JavaScript 全局对象与原版完全相同。上游接口对照基于 lyswhut/lx-music-mobile 的 Android user-api-preload.js、QuickJS.java、AES.java、RSA.java。

当前运行时依赖 io.github.dokar3:quickjs-kt:1.0.18。该绑定的 evaluate 会排空 QuickJS 微任务并等待由 Kotlin async binding 创建的工作。因此宿主的定时器和 HTTP 注册必须立即返回，不能将长期 timer/网络任务作为 QuickJS async binding，否则递归轮询会使脚本加载的 evaluate 永远不结束。

## 生命周期和事件调度

每次 load 创建独立 Session。Session 内的 QuickJS 实例由 engineMutex 串行使用；JS 代码只在短 evaluate 中执行，初始化等待、计时等待、网络等待都发生在 JS 锁外。每次音乐解析请求有自己的 owner id，计时器和 HTTP call 记录归属，以便请求结束后清除仍未完成的工作。

```text
创建 Session
  -> 注册同步 native bridge
  -> evaluate preload 和用户脚本（均不等待后台任务）
  -> setTimeout 在 Kotlin CoroutineScope 注册延迟 Job
  -> 到期后排入 Session 事件，再次短暂 evaluate 执行脚本回调
  -> inited 通过 Deferred 唤醒 load
  -> request 事件在短 evaluate 内启动 Promise 链
  -> JS Promise 完成时通过 native response 完成 Deferred
  -> 音乐 URL 请求结束后取消其 owner 下残留 timers 和 HTTP calls
```

setTimeout(callback, delay, ...args) 使用毫秒延迟，参数会在到期时传给回调；clearTimeout 会取消调度 Job。递归 timer 不会阻止 load 返回。脚本 reload 或 destroy() 立即将 Session 标为 disposed、取消 timers 和 OkHttp calls，先发原生执行中断，随后在执行锁空闲时关闭 QuickJS。已进入队列的迟到事件会因 Session/owner 状态而丢弃。原版 setTimeout 对非函数参数会抛错，本实现也只接受函数回调；原版行为没有提供 setInterval。

## lx API

globalThis.lx 提供 EVENT_NAMES（request、inited、updateAlert、showConfigView）、request、on、send、utils.crypto、utils.buffer、currentScriptInfo、version='2.0.0'、env='mobile'。

加载脚本时等待 inited 事件，有独立的初始化 deadline。定时器或 HTTP 请求可以在初始化过程中完成并上报 inited。request 事件 handler 可同步返回值或 Promise；音乐 URL action 要求最终返回 HTTP(S) URL。运行时不提供通用 storage、Node require、process、DOM、fetch 或 zlib。

## HTTP 请求

lx.request(url, options, callback) 在后台用 OkHttp enqueue 发送请求，不持有 JS 执行锁。支持 method、timeout、headers、body、form、formData、binary，回调参数为 (error, response, body)，response 含 statusCode、statusMessage、headers、body。对象 body 以 JSON 发送，字符串 body 保持原始文本，数组/typed buffer 按二进制字节发送；form 使用 URL 编码，formData 使用 multipart 文本字段。二进制 body 和响应以 Base64 跨 native bridge，脚本侧转换为 Uint8Array。响应体最大 16 MiB。

正数 timeout 按整个 OkHttp call 的期限生效，包含连接和响应体读取，最大 60 秒；缺省或无效值使用 20 秒。lx.request 返回取消函数，调用后中断 OkHttp call，并恰好向脚本 callback 报告一次取消错误；取消后的迟到响应丢弃。Session 销毁、脚本重载、当前 musicUrl owner 结束、上层请求取消或 deadline 到期也会取消归属请求的网络 call。

## 加密和字节编码

- crypto.md5(string) 对字符串 UTF-8 字节计算 MD5；与原版“先 encodeURIComponent，再 native URL decode，最后 UTF-8 求 MD5”等价。
- crypto.randomBytes(size) 返回安全随机生成的 Uint8Array，长度限于 0..1 MiB；原版用 Math.random() 填充，因此随机序列不相同。
- crypto.aesEncrypt(data, mode, key, iv) 支持 aes-128-cbc 与 aes-128-ecb。CBC 使用 PKCS7 等效填充并将 IV 补零或截断到 16 字节；ECB 当前跟随原版 Android 实现向 JCA 传入 "AES" 的实际默认 transformation（SunJCE 与本次 Redmi 均产生附加填充块），而不是只按 preload 常量名猜测 NoPadding。其他设备 provider 差异尚未穷举。
- crypto.rsaEncrypt(data, publicKey) 接受 X.509 PEM 公钥并使用 RSA/ECB/NoPadding。AES/RSA native 加密错误按原版 helper 的行为返回空 Uint8Array。
- buffer.from / buffer.bufToString 支持 UTF-8（默认）、hex、Base64、binary。binary 字符串输入按 LX 协议拒绝；binary 输出返回原 typed buffer。视图、ArrayBuffer 和字节数组均可读；UTF-8 与 Base64 使用标准字节转换。
- 不提供 zlib；上游 Android preload 中的 zlib 实现也是注释状态。

## 与原版的当前差距

| 范围 | 当前音流行为 | 原版/边界 | 验证状态 |
| --- | --- | --- | --- |
| QuickJS binding | quickjs-kt 1.0.18，单 Session 串行 evaluate | 原版 Android 使用另一套 QuickJS wrapper 和 HandlerThread | 实现不同；常见脚本行为可测 |
| timers | 延迟 Job、owner 归属、clear/reload/destroy 取消 | 原版 Handler 延迟回调 | Redmi Note 8 Pro Android QuickJS 回归通过；Fish fixture 观察无高频轮询 |
| HTTP | OkHttp 非阻塞 call、总期限、取消回调、16 MiB 上限 | 原版经 RN/native event 通道代理；其全部底层 timeout 默认值需逐版本核对 | JVM MockWebServer + Redmi 竞速、超时、显式取消、销毁回归通过 |
| crypto | CBC/ECB、RSA、MD5、随机数已提供 | 原版 ECB 常量名和 JCA transformation 字符串存在差别；randomBytes 算法也不同 | JVM known vectors + Redmi QuickJS 字节/加密向量通过 |
| encoding | 标准 UTF-8/二进制字节转换；常见 hex 前缀和未知 encoding 回退已对齐 | 原版 preload 的 UTF-8 辅助函数对部分 emoji/非法字节并非标准实现 | 明确保留健壮字节语义，非逐 bug 复制 |
| 全局保护 | 冻结 lx/现有全局属性，禁用 eval/动态构造器，宿主令牌隔离 | 未移植原版 toString 伪装；非进程级沙箱 | 目标设备保护与正常异步桥接回归通过 |
| 事件功能 | 更新提示/开关/去重，showConfigView 表单与 onSave 持久化 | 配置扩展限文本/密码项；已有 lyric/pic 客户端未穷举 local actions | 更新与配置界面、重启恢复、真实溯音配置通过 |
| 同步 JS 死循环 | 原生 5 秒执行期限、主动取消/销毁中断；截断后 Session 失效 | 不覆盖任意 native 外部调用卡死 | while(true)、无限微任务、timer/HTTP/onSave 忙循环中断与重新 load 通过 |

因此本实现的目标是让常见 LX 音源脚本无需修改地完成初始化、网络解析、计时和加密，而不是宣称整个执行环境逐指令或逐边缘行为相同。原版上游版本变化、设备 JCA provider、HTTP native 默认参数均需要按固定上游提交和目标 Android 版本做回归。

## 宿主事件与执行中断

更新提示和配置表单、令牌/全局属性保护、QuickJS 1.0.18 原生抢占已实现，详见 [第二轮实现与验收](13-host-parity-20261125.md)。compileSdk 已升至 37，minSdk/targetSdk 保持 26/36。配置页使用独立会话，只有用户保存且 onSave 接受后才持久化；加载时恢复，临时兜底解析实例也使用同份配置。

## 验证记录（2026-11-25）

- 第二轮：218 项 JVM + 26 项 Redmi 合并回归通过；19 源 mock 复核无新增初始化退化，溯音真实网络取得有效 Ogg 音频头。
- 第一轮：217 项 JVM 单元测试通过；debug/release APK 与 Android instrumentation 编译、打包通过。
- Redmi Note 8 Pro，Android 16 / Lineage：15 项合并回归通过，覆盖延迟/清理、HTTP 超时/取消/竞速/二进制、加密向量和真实脚本 fixture。
- README 19 源逐个 mock/live 审计：真实初始化成功 17 个，样本返回 URL 10 个，其中有效音频头 7 个；见[完整逐源报告](12-engine-validation-20261125.md)。
- 同签名修复包已覆盖安装到原正式应用，首次安装时间及原有音源保留；样本歌曲播放进度正常推进。未清音频缓存、未逐源隔离正式 UI 播放，因此不将其直接归因于当前选中的源。
- Fish GitHub Raw URL 在手机上下载时 Connection reset；已用相同 SHA-256 的本地脚本通过系统文件打开入口导入成功，原有两源仍保留。Fish 的独立真实网络解析取得有效 MP3 响应。
- Gradle connectedDebugAndroidTest 因 Google UTP Maven TLS 握手失败未启动；相同测试 APK 使用 adb am instrument 执行通过。

## 验证入口

- JVM codec 与 HTTP bridge 单测：./gradlew :app:testDebugUnitTest
- Android QuickJS 行为测试：./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.lonnnnnng.musicplayer.userapi.UserApiEngineRegressionTest
- instrumentation build：./gradlew :app:compileDebugAndroidTestKotlin :app:assembleDebugAndroidTest
- 真机用独立 debug application id 执行 QuickJS 回归；正式包同签名覆盖安装用于现有音源的真实播放核验。
