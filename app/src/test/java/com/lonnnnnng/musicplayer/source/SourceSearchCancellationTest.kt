package com.lonnnnnng.musicplayer.source

import kotlinx.coroutines.*
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SourceSearchCancellationTest {
    @Test fun allFivePlatformSearchesCancelTheirActualHttpCall() = runBlocking {
        for (index in 0..4) {
            val server=MockWebServer()
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            server.start()
            val failed=CountDownLatch(1)
            val client=OkHttpClient.Builder().eventListener(object:EventListener() {
                override fun callFailed(call:Call,ioe:IOException) { if(call.isCanceled()) failed.countDown() }
            }).build()
            try {
                val url=server.url("/search").toString()
                val source=when(index) {
                    0->KuwoSourceSdk(client,searchEndpoint=url)
                    1->TencentSourceSdk(client,searchEndpoint=url)
                    2->NeteaseSourceSdk(client,searchEndpoint=url)
                    3->KugouSourceSdk(client,searchEndpoint=url)
                    else->MiguSourceSdk(client,searchEndpoint=url)
                }
                val task=launch(Dispatchers.Default) { source.searchMusic("test",1,10) }
                assertNotNull(server.takeRequest(3,TimeUnit.SECONDS))
                withTimeout(2_000) {task.cancelAndJoin()}
                assertTrue("${source.source} must cancel socket",failed.await(2,TimeUnit.SECONDS))
            } finally {client.dispatcher.cancelAll();server.shutdown()}
        }
    }

    @Test fun cancellationRemainsActiveWhileReadingResponseBody() = runBlocking {
        val server=MockWebServer()
        server.enqueue(MockResponse().setBody("payload").setBodyDelay(2,TimeUnit.SECONDS))
        server.start()
        val headers=CountDownLatch(1)
        val reading=CountDownLatch(1)
        val failed=CountDownLatch(1)
        val client=OkHttpClient.Builder().eventListener(object:EventListener() {
            override fun responseHeadersEnd(call:Call,response:okhttp3.Response) {headers.countDown()}
            override fun callFailed(call:Call,ioe:IOException) {if(call.isCanceled()) failed.countDown()}
        }).build()
        try {
            val call=client.newCall(Request.Builder().url(server.url("/body")).build())
            val task=launch(Dispatchers.Default) {call.readCancellable {reading.countDown();it.body!!.string()}}
            assertTrue(headers.await(3,TimeUnit.SECONDS))
            assertTrue(reading.await(3,TimeUnit.SECONDS))
            withTimeout(2_000) {task.cancelAndJoin()}
            assertTrue(call.isCanceled())
            assertTrue(failed.await(2,TimeUnit.SECONDS))
        } finally {client.dispatcher.cancelAll();server.shutdown()}
    }
}
