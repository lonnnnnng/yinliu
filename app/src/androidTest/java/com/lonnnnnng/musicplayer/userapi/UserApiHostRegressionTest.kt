package com.lonnnnnng.musicplayer.userapi

import com.dokar.quickjs.QuickJsInterruptedException
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

class UserApiHostRegressionTest {
    private val init = "lx.send(lx.EVENT_NAMES.inited,{sources:{kw:{type:'music',actions:['musicUrl'],qualitys:['320k']}}});"
    private fun script(code: String, allowUpdate: Boolean = true) = UserApiScript("host-test", "宿主回归", "", rawScript = code, allowShowUpdateAlert = allowUpdate)
    private fun payload() = UserApiRequestPayload("kw", "musicUrl", UserApiRequestInfo("320k", UserApiMusicInfo("test", "test", "kw")))

    @Test fun nativeDeadlineStopsSyncLoopAndInfiniteMicrotasksThenReloads() = runBlocking {
        val runtime = QuickJsUserApiRuntime(executionTimeoutMs = 200, initializationTimeoutMs = 2_000)
        try {
            for (loop in listOf("while(true){}", "function spin(){Promise.resolve().then(spin)};spin();")) {
                val start = System.nanoTime()
                val failure = runCatching { runtime.load(script(loop)) }.exceptionOrNull()
                assertNotNull(failure)
                assertTrue("native deadline must stop loop", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 1_800)
                runtime.load(script("lx.on(lx.EVENT_NAMES.request,()=>42); $init"))
                assertEquals(42, runtime.request(payload()).jsonPrimitive.int)
            }
        } finally { runtime.destroy() }
    }

    @Test fun destroyInterruptsBusyCallbackWithoutWaitingForDeadline() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val runtime = QuickJsUserApiRuntime(executionTimeoutMs = 10_000, onUpdateAlert = { entered.complete(Unit) })
        try {
            runtime.load(script("lx.on(lx.EVENT_NAMES.request,()=>{lx.send(lx.EVENT_NAMES.updateAlert,{log:'entered'});while(true){}}); $init"))
            val request = async(Dispatchers.Default) { runCatching { runtime.request(payload()) }.exceptionOrNull() }
            withTimeout(2_000) { entered.await() }
            val start = System.nanoTime()
            runtime.destroy()
            assertNotNull(withTimeout(2_000) { request.await() })
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 1_800)
            runtime.load(script("lx.on(lx.EVENT_NAMES.request,()=>7); $init"))
            assertEquals(7, runtime.request(payload()).jsonPrimitive.int)
        } finally { runtime.destroy() }
    }

    @Test fun callerCancellationInterruptsBusyRequest() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val runtime = QuickJsUserApiRuntime(executionTimeoutMs = 10_000, onUpdateAlert = { entered.complete(Unit) })
        try {
            runtime.load(script("lx.on(lx.EVENT_NAMES.request,()=>{lx.send(lx.EVENT_NAMES.updateAlert,{log:'entered'});while(true){}}); $init"))
            val task = async(Dispatchers.Default) { runtime.request(payload()) }
            withTimeout(2_000) { entered.await() }
            withTimeout(2_000) { task.cancelAndJoin() }
            runtime.load(script("lx.on(lx.EVENT_NAMES.request,()=>8); $init"))
            assertEquals(8, runtime.request(payload()).jsonPrimitive.int)
        } finally { runtime.destroy() }
    }

    @Test fun cancellationInterruptsBusyTimerAndHttpCallbacks() = runBlocking {
        for (callback in listOf("setTimeout(callback,20)", "lx.request('https://example.test/mock',{},callback)")) {
            val entered=CompletableDeferred<Unit>()
            val client=OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body("{}".toResponseBody()).build()
            }.build()
            val runtime=QuickJsUserApiRuntime(client, executionTimeoutMs=10_000, onUpdateAlert={entered.complete(Unit)})
            try {
                runtime.load(script("""
                    lx.on(lx.EVENT_NAMES.request,()=>new Promise(resolve=>{
                      const callback=()=>{lx.send(lx.EVENT_NAMES.updateAlert,{log:'entered'});while(true){}};
                      $callback;
                    }));$init
                """))
                val task=async(Dispatchers.Default) { runtime.request(payload()) }
                withTimeout(2_000) { entered.await() }
                withTimeout(2_000) { task.cancelAndJoin() }
                runtime.load(script("lx.on(lx.EVENT_NAMES.request,()=>9);$init"))
                assertEquals(9,runtime.request(payload()).jsonPrimitive.int)
            } finally { runtime.destroy() }
        }
    }

    @Test fun configurationTimeoutDiscardsLateViewAndAsyncSaveCanBeCanceled() = runBlocking {
        val entered=CompletableDeferred<Unit>()
        val runtime=QuickJsUserApiRuntime(executionTimeoutMs=10_000,requestTimeoutMs=200,onUpdateAlert={entered.complete(Unit)})
        try {
            runtime.load(script("lx.on(lx.EVENT_NAMES.showConfigView,()=>new Promise(resolve=>setTimeout(()=>resolve({title:'old',config:[],onSave:()=>({result:true})}),500)));$init"))
            assertTrue(runCatching { runtime.openConfig() }.isFailure)
            runtime.load(script("""
                lx.on(lx.EVENT_NAMES.showConfigView,()=>({title:'new',config:[],onSave:()=>new Promise(resolve=>setTimeout(()=>{
                  lx.send(lx.EVENT_NAMES.updateAlert,{log:'entered'});while(true){}
                },20))}));$init
            """))
            val view=runtime.openConfig()
            assertEquals("new",view.title)
            val task=async(Dispatchers.Default) { runtime.saveConfig(view,buildJsonObject {}) }
            withTimeout(2_000) { entered.await() }
            withTimeout(2_000) { task.cancelAndJoin() }
        } finally { runtime.destroy() }
    }

    @Test fun protectsHostGlobalsAndBlocksAllDynamicConstructors() = runBlocking {
        val runtime = QuickJsUserApiRuntime()
        try {
            runtime.load(script("""
                const attempts = [()=>eval('1'),()=>Function('return 1')(),()=>new Function('return 1'),
                  ()=>(function(){}).constructor('return 1')(),()=>Object.getPrototypeOf(async function(){}).constructor('return 1')(),
                  ()=>Object.getPrototypeOf(function*(){}).constructor('yield 1')(),()=>Object.getPrototypeOf(async function*(){}).constructor('yield 1')(),
                  ()=>__lx_dispatch__('wrong','request',{id:1})];
                let rejected = attempts.filter(fn=>{try{fn();return false}catch(_){return true}}).length;
                const original = lx.request;
                try { lx.request=()=>null; globalThis.lx={}; delete globalThis.setTimeout; Array.prototype.push=()=>{}; } catch(_) {}
                globalThis.userDefined='allowed';
                lx.on(lx.EVENT_NAMES.request,()=>new Promise(resolve=>setTimeout(()=>{
                  console.log('protected bridge works');
                  resolve({rejected,frozen:Object.isFrozen(lx)&&Object.isFrozen(lx.utils.crypto),same:lx.request===original,
                    hidden:typeof __lx_native_call__==='undefined',userDefined,normalArray:[1].concat([2]).length});
                },20)));
                $init
            """))
            val result = runtime.request(payload()).jsonObject
            assertEquals(8, result.getValue("rejected").jsonPrimitive.int)
            assertTrue(result.getValue("frozen").jsonPrimitive.boolean)
            assertTrue(result.getValue("same").jsonPrimitive.boolean)
            assertTrue(result.getValue("hidden").jsonPrimitive.boolean)
            assertEquals("allowed", result.getValue("userDefined").jsonPrimitive.content)
            assertEquals(2, result.getValue("normalArray").jsonPrimitive.int)
        } finally { runtime.destroy() }
    }

    @Test fun updateAlertHonorsPermissionValidatesPayloadAndLimitsFrequency() = runBlocking {
        val alerts = CopyOnWriteArrayList<UserApiUpdateAlert>()
        val runtime = QuickJsUserApiRuntime(onUpdateAlert = alerts::add)
        val code = """
            let duplicate = false;
            lx.send(lx.EVENT_NAMES.updateAlert,{log:'x'.repeat(1100),updateUrl:'javascript:alert(1)'});
            lx.send(lx.EVENT_NAMES.updateAlert,{log:'again'}).catch(()=>{duplicate=true});
            lx.on(lx.EVENT_NAMES.request,()=>duplicate); $init
        """
        try {
            runtime.load(script(code))
            assertTrue(runtime.request(payload()).jsonPrimitive.boolean)
            assertEquals(1, alerts.size)
            assertEquals(1027, alerts.single().log.length)
            assertNull(alerts.single().updateUrl)
            runtime.load(script(code, allowUpdate = false))
            assertEquals(1, alerts.size)
            runtime.load(script("let invalid=false;lx.send(lx.EVENT_NAMES.updateAlert,{}).catch(()=>invalid=true);lx.on(lx.EVENT_NAMES.request,()=>invalid);$init"))
            assertTrue(runtime.request(payload()).jsonPrimitive.boolean)
            assertEquals(1, alerts.size)
        } finally { runtime.destroy() }
    }

    @Test fun configurationCallbackPersistsRestoresAndRejectsStaleView() = runBlocking {
        val store = MemoryConfigStore()
        val runtime = QuickJsUserApiRuntime(configStore = store)
        val code = """
            let key='default';
            lx.on(lx.EVENT_NAMES.showConfigView,()=>lx.send(lx.EVENT_NAMES.showConfigView,{
              title:'源配置',config:[{key:'api_key',type:'password',title:'API Key',value:key}],
              onSave: async values=>{if(values.api_key==='bad')return {result:false,message:'拒绝'};key=values.api_key.trim();return {result:true,message:'已保存'};}
            }));
            lx.on(lx.EVENT_NAMES.request,()=>key); $init
        """
        try {
            runtime.load(script(code))
            val view = runtime.openConfig()
            assertEquals("default", view.config.single().value)
            assertFalse(runtime.saveConfig(view, buildJsonObject { put("api_key", "bad") }).result)
            assertNull(store.values)
            assertTrue(runtime.saveConfig(view, buildJsonObject { put("api_key", "secret") }).result)
            assertEquals("secret", runtime.request(payload()).jsonPrimitive.content)
            runtime.load(script(code))
            assertEquals("secret", runtime.request(payload()).jsonPrimitive.content)
            assertEquals("secret", runtime.openConfig().config.single().value)
            assertTrue(runCatching { runtime.saveConfig(view, buildJsonObject { put("api_key","stale") }) }.isFailure)
            assertEquals("secret", store.values!!.getValue("api_key").jsonPrimitive.content)
        } finally { runtime.destroy() }
    }

    @Test fun encodingEdgeCasesRemainLosslessAndMatchConversionRules() = runBlocking {
        val runtime = QuickJsUserApiRuntime()
        try {
            runtime.load(script("""
                lx.on(lx.EVENT_NAMES.request,()=>{
                  const b=lx.utils.buffer,c=lx.utils.crypto;
                  let invalid=0;for(const text of ['\ud800','\udc00'])try{c.md5(text)}catch(e){if(e.name==='URIError')invalid++}
                  return {invalid,hex:b.bufToString(b.from(' 1+f-10x','hex'),'hex'),empty:b.from('','hex').length,
                    count:c.randomBytes(3.9).length,nan:c.randomBytes(NaN).length,string:c.randomBytes('2').length,
                    utf8:b.bufToString(b.from('😀'),'hex'),binary:b.bufToString(b.from('AP8=','base64'),'hex'),
                    view:b.bufToString(new Uint8Array([9,128,255,8]).subarray(1,3),'base64')};
                });$init
            """))
            val r=runtime.request(payload()).jsonObject
            assertEquals(2,r.getValue("invalid").jsonPrimitive.int)
            assertEquals("010fff00",r.getValue("hex").jsonPrimitive.content)
            assertEquals(0,r.getValue("empty").jsonPrimitive.int)
            assertEquals(3,r.getValue("count").jsonPrimitive.int)
            assertEquals(0,r.getValue("nan").jsonPrimitive.int)
            assertEquals(2,r.getValue("string").jsonPrimitive.int)
            assertEquals("f09f9880",r.getValue("utf8").jsonPrimitive.content)
            assertEquals("00ff",r.getValue("binary").jsonPrimitive.content)
            assertEquals("gP8=",r.getValue("view").jsonPrimitive.content)
        } finally { runtime.destroy() }
    }

    private class MemoryConfigStore : UserApiConfigStore {
        var values: JsonObject? = null
        override suspend fun read(scriptId: String) = values
        override suspend fun write(scriptId: String, values: JsonObject) { this.values=values }
    }
}
