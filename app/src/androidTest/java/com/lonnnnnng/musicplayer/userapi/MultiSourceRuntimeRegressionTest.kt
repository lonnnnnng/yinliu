package com.lonnnnnng.musicplayer.userapi

import com.lonnnnnng.musicplayer.model.*
import com.lonnnnnng.musicplayer.persistence.SavedUserApi
import com.lonnnnnng.musicplayer.resolver.*
import com.lonnnnnng.musicplayer.source.AlternateMusicCandidateProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MultiSourceRuntimeRegressionTest {
    private val init="lx.send(lx.EVENT_NAMES.inited,{sources:{kw:{type:'music',actions:['musicUrl'],qualitys:['320k']},tx:{type:'music',actions:['musicUrl'],qualitys:['320k']}}});"
    private fun api(id:String,code:String)=SavedUserApi(UserApiScript(id,id,"",rawScript=code),listOf("kw","tx").map {
        UserApiCapability(id,SourceId(it),setOf("musicUrl"),setOf(Quality.K320))
    })
    private fun music(source:String="kw")=MusicItem("song-$source",SourceId(source),"Song",listOf("Singer"),qualities=setOf(Quality.K320))

    @Test fun realInitializationRequestAndSyncLoopTimeoutsFallBackToSecondSource():Unit=runBlocking {
        for(code in listOf("void 0;", "$init lx.on(lx.EVENT_NAMES.request,()=>new Promise(()=>{}));", "$init lx.on(lx.EVENT_NAMES.request,()=>{while(true){}});")) {
            val a=api("a",code)
            val b=api("b","$init lx.on(lx.EVENT_NAMES.request,()=> 'https://example.test/good');")
            val current=QuickJsUserApiRuntime()
            try {
                val result=EnabledUserApiMusicResolver(current,{null},{emptyList()},{listOf(a,b)},
                    runtimeFactory={QuickJsUserApiRuntime(initializationTimeoutMs=300,requestTimeoutMs=300,executionTimeoutMs=100)},
                    maxRetries=0,sourceAttemptTimeoutMs=800,totalTimeoutMs=3_000).resolve(music(),Quality.K320)
                assertEquals("b",result.resolverSourceId)
            } finally {current.destroy()}
        }
    }

    @Test fun realOriginalSourcePassFinishesBeforeAnyAlternateSearch():Unit=runBlocking {
        val a=api("a","$init lx.on(lx.EVENT_NAMES.request,({source})=>{if(source==='kw')throw Error('kw failed');return 'https://example.test/wrong-version'});")
        val b=api("b","$init lx.on(lx.EVENT_NAMES.request,()=> 'https://example.test/original');")
        val current=QuickJsUserApiRuntime()
        var searched=false
        try {
            current.load(a.script)
            val result=EnabledUserApiMusicResolver(current,{"a"},{a.capabilities},{listOf(a,b)},
                alternateMusicCandidateProvider=AlternateMusicCandidateProvider {_,_->searched=true;listOf(music("tx"))},
                maxRetries=0).resolve(music(),Quality.K320,allowToggleSource=true)
            assertFalse(searched)
            assertEquals("b",result.resolverSourceId)
            assertEquals("kw",result.music.source.value)
        } finally {current.destroy()}
    }

    @Test fun interruptedCurrentSessionIsRecreatedBeforeCandidateRequest():Unit=runBlocking {
        val a=api("a","$init lx.on(lx.EVENT_NAMES.request,({source})=>{if(source==='kw')while(true){};return 'https://example.test/rebuilt'});")
        val current=QuickJsUserApiRuntime(executionTimeoutMs=100)
        try {
            current.load(a.script)
            val result=EnabledUserApiMusicResolver(current,{"a"},{a.capabilities},{listOf(a)},
                runtimeFactory={QuickJsUserApiRuntime(executionTimeoutMs=100)},
                alternateMusicCandidateProvider=AlternateMusicCandidateProvider {_,_->listOf(music("tx"))},
                maxRetries=0).resolve(music(),Quality.K320,allowToggleSource=true)
            assertFalse(current.isReadyForRequests)
            assertTrue(result.toggled)
            assertEquals("tx",result.music.source.value)
        } finally {current.destroy()}
    }
}
