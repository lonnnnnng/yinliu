package com.lonnnnnng.musicplayer.userapi

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

class UserApiEngineRegressionTest {
    private val server = MockWebServer()
    private val calls = CopyOnWriteArrayList<Call>()
    private val client = OkHttpClient.Builder().eventListener(object : EventListener() {
        override fun callStart(call: Call) { calls.add(call) }
    }).build()
    private lateinit var runtime: QuickJsUserApiRuntime
    private val init = "lx.send(lx.EVENT_NAMES.inited, {status:true,sources:{kw:{type:'music',actions:['musicUrl'],qualitys:['320k']}}});"

    @Before fun start() {
        server.start()
        runtime = QuickJsUserApiRuntime(client, initializationTimeoutMs = 3_000, requestTimeoutMs = 3_000)
    }
    @After fun stop() {
        runtime.destroy()
        client.dispatcher.cancelAll()
        server.shutdown()
    }

    private fun script(code: String) = UserApiScript("regression", "回归脚本", "", rawScript = code)
    private fun payload(action: String = "musicUrl") = UserApiRequestPayload(
        "kw", action, UserApiRequestInfo("320k", UserApiMusicInfo("Test", "Singer", "kw", songmid = "12345")),
    )
    private fun url(path: String) = Json.encodeToString(server.url(path).toString())
    private suspend fun awaitCalls(count: Int) {
        withTimeout(2_000) { while (calls.size < count || server.requestCount < count) delay(10) }
    }

    @Test fun delayedInitializationAndRecursivePollingDoNotBlockRequests() = runBlocking {
        val start = System.nanoTime()
        runtime.load(script("""
            let ticks = 0;
            function poll() { ticks++; setTimeout(poll, 5000); }
            poll();
            setTimeout(() => { $init }, 180);
            lx.on(lx.EVENT_NAMES.request, () => new Promise(resolve => {
              const before = Date.now();
              setTimeout((a, b) => resolve({ticks, elapsed:Date.now()-before, args:a+b}), 120, 2, 3);
            }));
        """))
        val initElapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        assertTrue("Initialization must wait for timer: $initElapsed", initElapsed >= 150)
        val result = runtime.request(payload()).jsonObject
        assertEquals(1, result.getValue("ticks").jsonPrimitive.int)
        assertEquals(5, result.getValue("args").jsonPrimitive.int)
        assertTrue(result.getValue("elapsed").jsonPrimitive.long >= 100)
    }

    @Test fun clearTimeoutCancelsPendingCallbackAndMicrotasksRunFirst() = runBlocking {
        runtime.load(script("""
            let fired = false;
            const timer = setTimeout(() => { fired = true; }, 100);
            clearTimeout(timer); clearTimeout(timer);
            lx.on(lx.EVENT_NAMES.request, () => new Promise(resolve => {
              const order = [];
              setTimeout(() => resolve({fired,order}), 150);
              Promise.resolve().then(() => order.push('microtask'));
              order.push('sync');
            }));
            $init
        """))
        val result = runtime.request(payload()).jsonObject
        assertFalse(result.getValue("fired").jsonPrimitive.boolean)
        assertEquals("[\"sync\",\"microtask\"]", result.getValue("order").toString())
    }

    @Test fun reloadAndDestroyCancelBackgroundTimersAndHttp() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        runtime.load(script("""
            lx.request(${url("/pending")}, {}, () => {});
            setTimeout(() => lx.request(${url("/old-timer")}, {}, () => {}), 300);
            $init
        """))
        awaitCalls(1)
        runtime.load(script("""
            setTimeout(() => lx.request(${url("/destroyed-timer")}, {}, () => {}), 300);
            lx.on(lx.EVENT_NAMES.request, () => 'https://example.test/new.mp3');
            $init
        """))
        assertTrue(calls.single().isCanceled())
        assertEquals("https://example.test/new.mp3", runtime.requestMusicUrl(payload()))
        runtime.destroy()
        delay(450)
        assertEquals(1, server.requestCount)
    }

    @Test fun httpRaceRunsInParallelAndCancelsLosingCall() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/slow" -> MockResponse().setBody("{\"url\":\"slow\"}").setBodyDelay(5, TimeUnit.SECONDS)
                else -> MockResponse().setBody("{\"url\":\"fast\"}").setBodyDelay(100, TimeUnit.MILLISECONDS)
            }
        }
        runtime.load(script("""
            let completed = 0;
            lx.on(lx.EVENT_NAMES.request, ({action}) => {
              if (action === 'state') return completed;
              const fetch = url => new Promise((resolve, reject) => lx.request(url, {}, (err, resp, body) => {
                completed++;
                if (err) reject(err); else resolve(body.url);
              }));
              return Promise.any([fetch(${url("/slow")}), fetch(${url("/fast")})]);
            });
            $init
        """))
        assertEquals("fast", runtime.request(payload()).jsonPrimitive.content)
        assertEquals(2, server.requestCount)
        assertTrue(calls.first { it.request().url.encodedPath == "/slow" }.isCanceled())
        delay(100)
        assertEquals(1, runtime.request(payload("state")).jsonPrimitive.int)
    }

    @Test fun httpTimeoutAndExplicitCancelNotifyExactlyOnce() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.enqueue(MockResponse().setBody("late").setBodyDelay(2, TimeUnit.SECONDS))
        runtime.load(script("""
            let callbacks = 0;
            lx.on(lx.EVENT_NAMES.request, ({action}) => new Promise(resolve => {
              const cancel = lx.request(${url("/slow")}, {timeout: action === 'timeout' ? 120 : 2000}, (err, resp, body) => {
                callbacks++;
                if (action === 'timeout') resolve({error:!!err, empty:resp===null && body===null});
              });
              if (action !== 'timeout') setTimeout(() => {
                cancel(); cancel();
                setTimeout(() => resolve(callbacks), 80);
              }, 40);
            }));
            $init
        """))
        val timeout = runtime.request(payload("timeout")).jsonObject
        assertTrue(timeout.getValue("error").jsonPrimitive.boolean)
        assertTrue(timeout.getValue("empty").jsonPrimitive.boolean)
        assertEquals(2, runtime.request(payload("cancel")).jsonPrimitive.int)
        assertTrue(calls.last().isCanceled())
    }

    @Test fun binaryHttpPreservesBytesAndCallbackResponseContract() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201).setHeader("X-Bridge", "ok")
            .setBody(Buffer().write(byteArrayOf(0, 127, -128, -1))))
        runtime.load(script("""
            lx.on(lx.EVENT_NAMES.request, () => new Promise((resolve, reject) => {
              lx.request(${url("/binary")}, {method:'POST',body:new Uint8Array([0,127,128,255]),binary:true}, (err, resp, body) => {
                if (err) return reject(err);
                resolve({status:resp.statusCode,same:resp.body===body,typed:body instanceof Uint8Array,
                  hex:lx.utils.buffer.bufToString(body,'hex'),headers:resp.headers});
              });
            }));
            $init
        """))
        val value = runtime.request(payload()).jsonObject
        assertEquals(201, value.getValue("status").jsonPrimitive.int)
        assertTrue(value.getValue("same").jsonPrimitive.boolean)
        assertTrue(value.getValue("typed").jsonPrimitive.boolean)
        assertEquals("007f80ff", value.getValue("hex").jsonPrimitive.content)
        assertEquals("ok", value.getValue("headers").jsonObject.entries.first { it.key.equals("X-Bridge", true) }.value.jsonPrimitive.content)
        assertArrayEquals(byteArrayOf(0, 127, -128, -1), server.takeRequest().body.readByteArray())
    }

    @Test fun httpInitializationAndJsonBodyCompleteThroughEventLoop() = runBlocking {
        server.enqueue(MockResponse().setBody("{\"ready\":true}"))
        runtime.load(script("""
            lx.request(${url("/init")}, {method:'POST',body:{name:'中文'}}, (err, resp, body) => {
              if (err) throw err;
              lx.on(lx.EVENT_NAMES.request, () => body.ready && resp.body===body);
              $init
            });
        """))
        assertTrue(runtime.request(payload()).jsonPrimitive.boolean)
        assertEquals("{\"name\":\"中文\"}", server.takeRequest().body.readUtf8())
    }

    @Test fun requestDeadlineCancelsResourcesAndLeavesRuntimeReusable() = runBlocking {
        runtime.destroy()
        runtime = QuickJsUserApiRuntime(client, requestTimeoutMs = 200)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        runtime.load(script("""
            let leaked = false;
            lx.on(lx.EVENT_NAMES.request, ({action}) => {
              if (action === 'state') return leaked;
              setTimeout(() => { leaked = true; }, 400);
              return new Promise(resolve => lx.request(${url("/pending")}, {}, () => resolve('late')));
            });
            $init
        """))
        val error = runCatching { runtime.request(payload()) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message!!.contains("timed out"))
        assertTrue(calls.single().isCanceled())
        delay(450)
        assertFalse(runtime.request(payload("state")).jsonPrimitive.boolean)
    }

    @Test fun callerCancellationAndDestroyStopPendingNetwork() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        runtime.load(script("""
            lx.on(lx.EVENT_NAMES.request, () => new Promise(resolve => lx.request(${url("/pending")}, {}, resolve)));
            $init
        """))
        val first = async { runtime.request(payload()) }
        awaitCalls(1)
        withTimeout(1_000) { first.cancelAndJoin() }
        assertTrue(calls[0].isCanceled())
        val second = async { runCatching { runtime.request(payload()) }.exceptionOrNull() }
        awaitCalls(2)
        runtime.destroy()
        assertTrue(withTimeout(1_000) { second.await() } is CancellationException)
        assertTrue(calls[1].isCanceled())
    }

    @Test fun initializationDeadlineClosesNetworkAndAllowsReload() = runBlocking {
        runtime.destroy()
        runtime = QuickJsUserApiRuntime(client, initializationTimeoutMs = 200)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val error = runCatching { runtime.load(script("""
            lx.request(${url("/pending")}, {}, () => {});
            setTimeout(() => { $init }, 1000);
        """)) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(calls.single().isCanceled())
        runtime.load(script("lx.on(lx.EVENT_NAMES.request, () => 42); $init"))
        assertEquals(42, runtime.request(payload()).jsonPrimitive.int)
    }

    @Test fun serializationFailureReturnsErrorImmediatelyAndRuntimeSurvives() = runBlocking {
        runtime.load(script("""
            lx.on(lx.EVENT_NAMES.request, ({action}) => {
              if (action === 'state') return 'ok';
              const cyclic = {}; cyclic.self = cyclic; return cyclic;
            });
            $init
        """))
        val error = withTimeout(1_000) { runCatching { runtime.request(payload()) }.exceptionOrNull() }
        assertNotNull(error)
        assertFalse(error!!.message.orEmpty().contains("timed out"))
        assertEquals("ok", runtime.request(payload("state")).jsonPrimitive.content)
    }

    @Test fun cryptoAndEncodingMatchVectorsInsideAndroidQuickJs() = runBlocking {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair().public as RSAPublicKey
        val pem = "-----BEGIN PUBLIC KEY-----\n${Base64.getEncoder().encodeToString(key.encoded)}\n-----END PUBLIC KEY-----"
        runtime.load(script("""
            lx.on(lx.EVENT_NAMES.request, () => {
              const b = lx.utils.buffer, c = lx.utils.crypto;
              const hex = text => b.from(text,'hex');
              const binary = new Uint8Array([0,127,128,255]);
              const cbc = c.aesEncrypt(hex('6bc1bee22e409f96e93d7e117393172a'),'aes-128-cbc',hex('2b7e151628aed2a6abf7158809cf4f3c'),hex('000102030405060708090a0b0c0d0e0f'));
              const ecb = c.aesEncrypt(hex('00112233445566778899aabbccddeeff'),'aes-128-ecb',hex('000102030405060708090a0b0c0d0e0f'));
              return {env:lx.env,md5:c.md5('中文'),utf8:b.bufToString(b.from('中文😀'),'hex'),
                binary:b.bufToString(b.from(b.bufToString(binary,'base64'),'base64'),'hex'),
                view:b.bufToString(binary.subarray(1,3),'hex'),cbc:b.bufToString(cbc,'hex'),ecb:b.bufToString(ecb,'hex'),
                rsa:b.bufToString(c.rsaEncrypt(binary,${Json.encodeToString(pem)}),'base64'),
                invalidRsa:c.rsaEncrypt(binary,'invalid').length,random:c.randomBytes(16).length,
                binaryIdentity:b.bufToString(binary,'binary')===binary};
            });
            $init
        """))
        val result = runtime.request(payload()).jsonObject
        fun text(key: String) = result.getValue(key).jsonPrimitive.content
        assertEquals("mobile", text("env"))
        assertEquals("a7bac2239fcdcb3a067903d8077c4a07", text("md5"))
        assertEquals("e4b8ade69687f09f9880", text("utf8"))
        assertEquals("007f80ff", text("binary"))
        assertEquals("7f80", text("view"))
        assertEquals(64, text("cbc").length)
        assertTrue(text("cbc").startsWith("7649abac8119b246cee98e9b12e9197d"))
        assertEquals(64, text("ecb").length)
        assertTrue(text("ecb").startsWith("69c4e0d86a7b0430d8cdb78070b4c55a"))
        assertEquals(BigInteger(1, byteArrayOf(0,127,-128,-1)).modPow(key.publicExponent, key.modulus),
            BigInteger(1, Base64.getDecoder().decode(text("rsa"))))
        assertEquals("0", text("invalidRsa"))
        assertEquals("16", text("random"))
        assertEquals("true", text("binaryIdentity"))
    }
}
