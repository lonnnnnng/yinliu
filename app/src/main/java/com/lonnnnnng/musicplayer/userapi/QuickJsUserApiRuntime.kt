package com.lonnnnnng.musicplayer.userapi

import android.util.Log
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsInterruptedException
import com.dokar.quickjs.binding.function
import com.dokar.quickjs.evaluate
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.UUID

private const val QuickJsLogTag = "QuickJsUserApiRuntime"

class QuickJsUserApiRuntime(
    client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val initializationTimeoutMs: Long = 15_000L,
    private val requestTimeoutMs: Long = 15_000L,
    private val executionTimeoutMs: Long = 5_000L,
    private val configStore: UserApiConfigStore? = null,
    private val restoreConfiguration: Boolean = true,
    private val onUpdateAlert: (UserApiUpdateAlert) -> Unit = {},
) : UserApiRuntime {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val http = UserApiHttpBridge(client)
    private val lifecycleLock = Any()
    private val loadMutex = Mutex()
    private val nextRequestId = AtomicLong(1)
    @Volatile private var session: Session? = null
    override val isReadyForRequests: Boolean
        get() = session?.let { !it.disposed.get() && it.initialized.isCompleted && !it.initialized.isCancelled } == true

    override suspend fun load(script: UserApiScript): UserApiLoadResult = loadMutex.withLock {
        val current = Session(script)
        val previous = synchronized(lifecycleLock) { session.also { session = current } }
        previous?.shutdown()
        try {
            previous?.closed?.await()
            withTimeoutOrNull(initializationTimeoutMs) {
                current.evaluate(0) {
                    installNativeBridge(current)
                    buildUserApiPreload(script, current.hostKey)
                }
                // long: 只等待 inited 事件，后台轮询不属于初始化完成条件；末尾 void 0 避免绑定库等待顶层 Promise。
                current.evaluate(0) { script.rawScript }
                val info = current.initialized.await()
                require(info.status) { info.errorMessage ?: "Script initialization failed" }
                // long: 配置属于脚本实例的闭包；重新加载时调用该脚本自己的 onSave 恢复，兜底解析也使用相同配置。
                configStore?.read(script.id)?.takeIf { current.configSupported && restoreConfiguration }?.let { values ->
                    command(current, "configRestore", buildJsonObject { put("values", values) })
                }
                UserApiLoadResult(script, info.sources.map { (source, entry) ->
                    UserApiCapability(script.id, SourceId(source), entry.actions.toSet(),
                        entry.qualitys.ifEmpty { entry.qualities }.mapNotNull(Quality::fromLxName).toSet())
                })
            } ?: error("Script initialization timed out after ${initializationTimeoutMs}ms")
        } catch (error: Throwable) {
            synchronized(lifecycleLock) { if (session === current) session = null }
            current.shutdown()
            if (error is CancellationException) throw error
            log("Load script failed: ${script.name}: ${error.readableMessage()}")
            throw IllegalStateException("JS load failed: ${error.readableMessage()}", error)
        }
    }

    override suspend fun requestMusicUrl(payload: UserApiRequestPayload): String {
        val value = request(payload)
        val url = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: error("User api returned invalid URL")
        require(url.length <= 2048 && (url.startsWith("http://") || url.startsWith("https://"))) {
            "User api returned invalid URL"
        }
        return url
    }

    override suspend fun request(payload: UserApiRequestPayload): JsonElement {
        val current = session ?: error("User api is not loaded")
        return command(current, "request", buildJsonObject { put("payload", json.encodeToJsonElement(payload)) })
    }

    suspend fun openConfig(): UserApiConfigView {
        val current = session ?: error("请先加载音源")
        check(current.configSupported) { "此音源未提供配置项" }
        val view = json.decodeFromJsonElement<UserApiConfigView>(command(current, "configOpen", buildJsonObject {}))
        val saved = configStore?.read(current.script.id)
        return view.copy(session = current.hostKey, config = view.config.map { field ->
            field.copy(value = saved?.get(field.key)?.jsonPrimitive?.contentOrNull ?: field.value)
        })
    }

    suspend fun saveConfig(view: UserApiConfigView, values: JsonObject): UserApiConfigResult {
        val current = session ?: error("音源已关闭，请重新打开配置")
        check(view.session == current.hostKey) { "音源已切换，请重新打开配置" }
        val result = json.decodeFromJsonElement<UserApiConfigResult>(command(current, "configSave", buildJsonObject {
            put("viewId", view.id); put("values", values)
        }))
        if (result.result) configStore?.write(current.script.id, values)
        return result
    }

    private suspend fun command(current: Session, event: String, data: JsonObject): JsonElement {
        return current.requestMutex.withLock {
            val id = nextRequestId.getAndIncrement()
            val result = CompletableDeferred<JsonElement>()
            current.results[id] = result
            try {
                // long: 只转换本层期限为普通失败，外层切歌/取消仍传播，避免一个慢源终止整条换源链。
                withTimeoutOrNull(requestTimeoutMs) {
                    current.initialized.await()
                    current.dispatch(id, event, buildJsonObject {
                        data.forEach { (key, value) -> put(key, value) }
                        put("id", id)
                    })
                    result.await()
                } ?: error("Script request timed out after ${requestTimeoutMs}ms")
            } catch (error: Throwable) {
                // long: 回调运行在 Session 作用域，调用者取消不会自动传播；先按 owner 中断再等待 JS 锁清理。
                current.abortCommand(id, error, event != "request")
                throw error
            } finally {
                current.results.remove(id)
                // long: 超时、切歌、竞速成功后均取消本次请求的剩余网络与计时器，不让旧结果污染下一首歌。
                withContext(NonCancellable) { current.finishRequest(id) }
            }
        }
    }

    override fun destroy() {
        val current = synchronized(lifecycleLock) { session.also { session = null } }
        // long: 立即关闭入口和取消在途操作；native close 排到 JS 锁之后，避免 UI 线程等待网络或解析而卡死。
        current?.shutdown()
    }

    private inner class Session(val script: UserApiScript) {
        val hostKey = UUID.randomUUID().toString()
        @Volatile var configSupported = false
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val initialized = CompletableDeferred<InitInfo>()
        val closed = CompletableDeferred<Unit>()
        val requestMutex = Mutex()
        val results = ConcurrentHashMap<Long, CompletableDeferred<JsonElement>>()
        val timers = ConcurrentHashMap<Long, OwnedTimer>()
        val calls = ConcurrentHashMap<Long, OwnedCall>()
        val disposed = AtomicBoolean(false)
        private val engineMutex = Mutex()
        private val resourcesLock = Any()
        @Volatile private var instance: QuickJs? = null
        @Volatile var executingOwner = 0L
            private set

        suspend fun evaluate(owner: Long, code: () -> String) = withContext(Dispatchers.Default) {
            engineMutex.withLock {
                check(!disposed.get()) { "User api runtime is closed" }
                if (owner != 0L && !results.containsKey(owner)) return@withLock
                val engine = instance ?: QuickJs.create(Dispatchers.Default).also {
                    it.evaluationTimeoutMillis = executionTimeoutMs.coerceAtLeast(1)
                    synchronized(resourcesLock) {
                        if (disposed.get()) { it.close(); error("User api runtime is closed") }
                        instance = it
                    }
                }
                synchronized(resourcesLock) { executingOwner = owner }
                try {
                    engine.evaluate<Any?>(code() + "\n;void 0;")
                } catch (error: Throwable) {
                    // long: 中断后的脚本状态可能只更新了一半；整段会话失效，不能继续复用被截断的闭包。
                    if (error is QuickJsInterruptedException || error is CancellationException) shutdown(error)
                    throw error
                } finally {
                    synchronized(resourcesLock) { executingOwner = 0 }
                }
            }
        }

        fun bindNative(block: (Array<out Any?>) -> String) {
            checkNotNull(instance).function("__lx_native_call__") { args -> block(args) }
        }

        fun abortCommand(owner: Long, cause: Throwable, configuration: Boolean) {
            synchronized(resourcesLock) {
                // long: 配置失败后销毁编辑会话，避免旧异步表单或 onSave 的迟到结果串到下一次编辑。
                if (configuration || executingOwner == owner) shutdown(cause)
            }
        }

        suspend fun dispatch(owner: Long, event: String, data: JsonObject) {
            evaluate(owner) { dispatchCode(event, data) }
        }

        fun dispatchCode(event: String, data: JsonObject) =
            "globalThis.__lx_dispatch__(${json.encodeToString(hostKey)},${json.encodeToString(event)},$data);"

        fun post(owner: Long, event: String, data: JsonObject) {
            if (disposed.get()) return
            scope.launch {
                try { dispatch(owner, event, data) }
                catch (error: Throwable) {
                    if (error is CancellationException || disposed.get()) return@launch
                    log("Script callback failed: ${error.readableMessage()}")
                    initialized.completeExceptionally(error)
                    results[owner]?.completeExceptionally(error)
                }
            }
        }

        fun scheduleTimer(id: Long, delayMs: Long) {
            check(!disposed.get()) { "User api runtime is closed" }
            val owner = executingOwner
            val job = scope.launch(start = CoroutineStart.LAZY) {
                delay(delayMs)
                if (timers.remove(id) != null && !disposed.get()) {
                    post(owner, "timer", buildJsonObject { put("id", id) })
                }
            }
            synchronized(resourcesLock) {
                check(!disposed.get()) { "User api runtime is closed" }
                timers.put(id, OwnedTimer(owner, job))?.job?.cancel()
            }
            job.start()
        }

        fun startHttp(payload: UserApiHttpRequest) {
            check(!disposed.get()) { "User api runtime is closed" }
            val owner = executingOwner
            val call = http.newCall(payload)
            synchronized(resourcesLock) {
                check(!disposed.get()) { "User api runtime is closed" }
                calls[payload.id] = OwnedCall(owner, call)
            }
            // long: 网络不占 JS 锁，Promise.any 才能真正竞速，定时取消也能在读取期间执行。
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = completeHttp(null, e)
                override fun onResponse(call: Call, response: Response) {
                    try { completeHttp(http.readResponse(response, payload.options.binary), null) }
                    catch (error: Throwable) { completeHttp(null, error) }
                }
                private fun completeHttp(response: UserApiHttpResponse?, error: Throwable?) {
                    val pending = calls[payload.id] ?: return
                    if (pending.call !== call || !calls.remove(payload.id, pending)) return
                    post(owner, "http", buildJsonObject {
                        put("id", payload.id)
                        if (error != null) put("error", error.readableMessage())
                        else put("response", json.encodeToJsonElement(checkNotNull(response)))
                    })
                }
            })
        }

        suspend fun finishRequest(owner: Long) = withContext(Dispatchers.Default) {
            engineMutex.withLock {
                if (disposed.get()) return@withLock
                val timerIds = timers.entries.filter { it.value.owner == owner }.map { it.key }
                val callIds = calls.entries.filter { it.value.owner == owner }.map { it.key }
                timerIds.forEach { timers.remove(it)?.job?.cancel() }
                callIds.forEach { calls.remove(it)?.call?.cancel() }
                val discarded = buildJsonObject {
                    put("owner", owner)
                }
                instance?.evaluate<Any?>(dispatchCode("discard", discarded) + "void 0;")
            }
        }

        fun shutdown(cause: Throwable = CancellationException("User api runtime destroyed")) {
            if (!disposed.compareAndSet(false, true)) return
            // long: 原生 busy loop 持有 JS 锁，必须先发中断信号，再排队 close，否则销毁永远等不到锁。
            synchronized(resourcesLock) { instance?.let { runCatching { it.interruptEvaluation() } } }
            initialized.completeExceptionally(cause)
            results.values.forEach { it.completeExceptionally(cause) }
            results.clear()
            synchronized(resourcesLock) {
                timers.values.forEach { it.job.cancel() }
                calls.values.forEach { it.call.cancel() }
                timers.clear()
                calls.clear()
            }
            scope.cancel()
            // long: 清理作用域独立于已取消的脚本作用域，确保每个 native 实例最终都在串行锁内释放。
            cleanupScope.launch {
                try {
                    engineMutex.withLock { instance?.close(); instance = null }
                    closed.complete(Unit)
                } catch (error: Throwable) { closed.completeExceptionally(error) }
            }
        }
    }

    private fun installNativeBridge(current: Session) {
        current.bindNative { args ->
            try {
                val action = args.getOrNull(0) as? String ?: error("Missing native action")
                check(args.getOrNull(2) == current.hostKey) { "Invalid host bridge token" }
                check(!current.disposed.get()) { "User api runtime is closed" }
                val data = json.parseToJsonElement(args.getOrNull(1) as? String ?: "{}").jsonObject
                val value: JsonElement = when (action) {
                    "init" -> {
                        val info = json.decodeFromJsonElement<InitInfo>(data)
                        if (info.status) current.initialized.complete(info)
                        else current.initialized.completeExceptionally(IllegalStateException(info.errorMessage ?: "Script initialization failed"))
                        JsonNull
                    }
                    "response" -> {
                        val pending = current.results[data.long("id")]
                        if (data["ok"]?.jsonPrimitive?.boolean == true) {
                            val value = data["value"] ?: JsonNull
                            pending?.complete(value)
                        } else pending?.completeExceptionally(IllegalStateException(data.string("error")))
                        JsonNull
                    }
                    "setTimeout" -> { current.scheduleTimer(data.long("id"), data.long("delay")); JsonNull }
                    "owner" -> JsonPrimitive(current.executingOwner)
                    "clearTimeout" -> { current.timers.remove(data.long("id"))?.job?.cancel(); JsonNull }
                    "httpRequest" -> { current.startHttp(json.decodeFromJsonElement(data)); JsonNull }
                    "cancelRequest" -> { current.calls.remove(data.long("id"))?.call?.cancel(); JsonNull }
                    "decode" -> UserApiBinaryCodec.decode(data.string("value"), data.string("encoding")).toJsonBytes()
                    "encode" -> JsonPrimitive(UserApiBinaryCodec.encode(data.bytes("bytes"), data.string("encoding")))
                    "md5" -> JsonPrimitive(UserApiBinaryCodec.md5(data.string("value")))
                    "randomBytes" -> {
                        val size = data.long("size")
                        require(size in 0..1_048_576) { "Invalid random byte count" }
                        UserApiBinaryCodec.randomBytes(size.toInt()).toJsonBytes()
                    }
                    "aesEncrypt" -> UserApiBinaryCodec.aesEncrypt(data.bytes("bytes"), data.string("mode"), data.bytes("key"), data.bytes("iv")).toJsonBytes()
                    "rsaEncrypt" -> UserApiBinaryCodec.rsaEncrypt(data.bytes("bytes"), data.string("key")).toJsonBytes()
                    "log" -> { log(data.string("text")); JsonNull }
                    "configSupport" -> { current.configSupported = true; JsonNull }
                    "updateAlert" -> {
                        val updateLog = data.string("log").take(1027)
                        if (current.script.allowShowUpdateAlert) onUpdateAlert(UserApiUpdateAlert(
                            current.script.id, current.script.name, updateLog,
                            safeUserApiUpdateUrl(data["updateUrl"]?.jsonPrimitive?.contentOrNull),
                        ))
                        JsonNull
                    }
                    else -> error("Unsupported native action: $action")
                }
                buildJsonObject { put("value", value) }.toString()
            } catch (error: Exception) {
                buildJsonObject { put("error", error.readableMessage()) }.toString()
            }
        }
    }

    @Serializable
    private data class InitInfo(
        val status: Boolean = true,
        val errorMessage: String? = null,
        val sources: Map<String, SourceInfo> = emptyMap(),
    )

    @Serializable
    private data class SourceInfo(
        val type: String = "music",
        val actions: List<String> = emptyList(),
        val qualitys: List<String> = emptyList(),
        val qualities: List<String> = emptyList(),
    )

    private data class OwnedTimer(val owner: Long, val job: Job)
    private data class OwnedCall(val owner: Long, val call: Call)

    private fun log(message: String) { Log.i(QuickJsLogTag, message.take(2048)) }
    private fun JsonObject.long(key: String): Long = getValue(key).jsonPrimitive.long
    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content
    private fun JsonObject.bytes(key: String): ByteArray = getValue(key).jsonArray.map { it.jsonPrimitive.int.toByte() }.toByteArray()
    private fun ByteArray.toJsonBytes(): JsonArray = JsonArray(map { JsonPrimitive(it.toInt() and 255) })

    private companion object {
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}

private fun Throwable.readableMessage(): String = message
    ?.takeIf { it.isNotBlank() && !it.equals("null", true) } ?: this::class.java.name
