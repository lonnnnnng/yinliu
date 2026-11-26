package com.lonnnnnng.musicplayer.playback

import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Build
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import android.content.ComponentName
import android.os.PowerManager
import android.os.ParcelFileDescriptor
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.lonnnnnng.musicplayer.MainActivity
import com.lonnnnnng.musicplayer.MusicApplication
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.AppSettings
import com.lonnnnnng.musicplayer.persistence.PlaybackQueueStore
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import com.lonnnnnng.musicplayer.userapi.UserApiScript
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.RecordedRequest
import java.util.concurrent.CopyOnWriteArrayList
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class BackgroundPlaybackLifecycleTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var activity: ActivityScenario<MainActivity>
    private lateinit var session: PlaybackSession
    private lateinit var settings: AppSettings
    private lateinit var snapshot: PlaybackQueueSnapshot
    private var fixtureId: String? = null
    private val extraFixtureIds = mutableListOf<String>()
    private var previousSourceId: String? = null
    private val files = mutableListOf<File>()

    @Before fun setUp(): Unit = runBlocking {
        shell("input keyevent 224")
        shell("wm dismiss-keyguard")
        activity = ActivityScenario.launch(MainActivity::class.java)
        withContext(Dispatchers.Main) {
            session = (context.applicationContext as MusicApplication).playbackSession
            session.awaitReady()
            settings = session.settingsStore.settings.first()
            snapshot = session.queue.snapshot()
            previousSourceId = session.userApiRepository.getCurrentUserApiSummary()?.id
            session.stop()
            session.settingsStore.save(settings.copy(cacheSizeMb = 0, fadePlayback = false, playMode = PlayMode.SEQUENCE))
            session.queue.setPlayMode(PlayMode.SEQUENCE)
        }
    }

    @After fun tearDown() = runBlocking {
        withContext(Dispatchers.Main) {
            session.stop()
            fixtureId?.let { session.userApiRepository.deleteUserApi(it) }
            extraFixtureIds.forEach { session.userApiRepository.deleteUserApi(it) }
            previousSourceId?.let { id ->
                session.userApiRepository.loadUserApi(id)?.let { session.loadUserApiScript(it.script) }
            }
            session.settingsStore.save(settings)
            session.queue.restore(snapshot)
        }
        activity.close()
        files.forEach { it.delete() }
    }

    @Test fun externalQueueCommandsRemainExecutableWhenSingleItemPlayerRejectsThem() {
        val underlying = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
            when (method.name) {
                "getAvailableCommands" -> Player.Commands.EMPTY
                "isCommandAvailable" -> false
                else -> null
            }
        } as Player
        val wrapped = QueueAwareMediaSessionPlayer(underlying, MediaSessionQueueCommandBus)
        try {
            assertTrue(wrapped.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM))
            assertTrue(wrapped.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))
        } finally { wrapped.release() }
    }

    @Test fun identicalBadUrlsFromTwoApisStillReachThirdApiWithoutChangingQueue() = runBlocking {
        verifyMultiSourcePlayback(Quality.K320)
    }

    @Test fun downgradedPlaybackFailureSkipsFailedApisUsingRequestedQuality() = runBlocking {
        verifyMultiSourcePlayback(Quality.K128)
    }

    @Test fun media3StartupFailureAutomaticallySkipsToNextResolvableTrack() = runBlocking {
        check(context.packageName.endsWith(".regression")) { "Auto-skip test requires isolatedPlaybackTests=true" }
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/bad.wav" -> MockResponse().setResponseCode(404)
                "/good.wav" -> MockResponse().setHeader("Content-Type", "audio/wav").setBody(Buffer().write(wav(20)))
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        try {
            val endpoint = server.url("/").toString().removeSuffix("/")
            val sourceId = "auto-skip-${System.nanoTime()}"
            extraFixtureIds += sourceId
            withContext(Dispatchers.Main) {
                session.settingsStore.save(settings.copy(
                    cacheSizeMb = 0,
                    musicResolveSettings = MusicResolveSettings(
                        requestsPerSource = 1,
                        requestTimeoutSeconds = 5,
                        sourceTimeoutSeconds = 6,
                        trackAttempts = 1,
                        totalBudgetSeconds = 15,
                        autoSkipRoundBudgetSeconds = 35,
                        playbackStartTimeoutSeconds = 8,
                        autoSkipFailedTracks = true,
                    ),
                ))
                session.updateMusicResolveSettings(session.settingsStore.settings.first().musicResolveSettings)
                val script = """
                    lx.on(lx.EVENT_NAMES.request,({info})=> info.musicInfo.songmid === 'auto-fail'
                      ? '$endpoint/bad.wav' : '$endpoint/good.wav');
                    lx.send(lx.EVENT_NAMES.inited,{sources:{kw:{type:'music',actions:['musicUrl'],qualitys:['320k']}}});
                """.trimIndent()
                session.loadUserApiScript(UserApiScript(sourceId, "失败后跳曲回归", "", rawScript = script))
                val first = onlineTrack().copy(id = "auto-fail", sourceExtra = mapOf("songmid" to "auto-fail"))
                val next = onlineTrack().copy(id = "auto-next", sourceExtra = mapOf("songmid" to "auto-next"))
                session.playPlaylist(listOf(first, next))
            }
            withTimeout(15_000) {
                session.player.state.first {
                    it.currentUrl == server.url("/good.wav").toString() && it.isPlaying && it.currentPositionMs > 200
                }
            }
            assertEquals("auto-next", session.queue.state.value.current?.id)
            val playing = session.controller.state.value as PlaybackUiState.Playing
            assertEquals("auto-next", playing.music.id)
            assertEquals(1, session.queue.state.value.currentIndex)
        } finally {
            server.shutdown()
        }
    }

    @Test fun exhaustedTrackBudgetStillStartsNextTrack() = runBlocking {
        check(context.packageName.endsWith(".regression"))
        installFixture("https://example.test/too-late.wav", 30_000)
        val next = localTrack("预算耗尽后的下一首", 20)
        val options = MusicResolveSettings(totalBudgetSeconds = 10, autoSkipRoundBudgetSeconds = 30,
            sourceTimeoutSeconds = 40, requestTimeoutSeconds = 40, trackAttempts = 1)
        val started = android.os.SystemClock.elapsedRealtime()
        withContext(Dispatchers.Main) {
            session.settingsStore.updateMusicResolveSettings(options)
            session.updateMusicResolveSettings(options)
            session.playPlaylist(listOf(onlineTrack(), next))
        }
        waitPlaying(next)
        assertTrue(android.os.SystemClock.elapsedRealtime() - started >= 10_000L)
        assertEquals(1, session.queue.state.value.currentIndex)
        assertEquals(next.id, session.queue.state.value.current?.id)
    }

    private suspend fun verifyMultiSourcePlayback(actualQuality: Quality) {
        check(context.packageName.endsWith(".regression")) { "Multi-source fixtures require isolatedPlaybackTests=true" }
        val server=MockWebServer()
        val traces=CopyOnWriteArrayList<String>()
        server.dispatcher=object:Dispatcher() {
            override fun dispatch(request:RecordedRequest):MockResponse {
                val path=request.path.orEmpty()
                return when {
                    path.startsWith("/trace/")-> {traces += path;MockResponse().setBody("ok")}
                    path == "/good.wav" -> MockResponse().setHeader("Content-Type","audio/wav").setBody(Buffer().write(wav(20)))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        val endpoint = server.url("/").toString().removeSuffix("/")
        try {
            withContext(Dispatchers.Main) {
                session.settingsStore.save(settings.copy(cacheSizeMb=0,preferredQuality=Quality.K320,fadePlayback=false))
                // long: 倒序导入使 a 成为默认，b/c 为后备；唯一回归包没有用户源混入这条链路。
                for (name in listOf("c","b","a")) {
                    val id="multi-$name-${System.nanoTime()}"
                    extraFixtureIds += id
                    val url=endpoint + if(name=="c") "/good.wav" else "/bad.wav"
                    val code="""
                        lx.on(lx.EVENT_NAMES.request,({info})=>new Promise((resolve,reject)=>{
                          lx.request('$endpoint/trace/$name/'+info.type,{},(err)=>err?reject(err):resolve('$url'));
                        }));
                        lx.send(lx.EVENT_NAMES.inited,{sources:{kw:{type:'music',actions:['musicUrl'],qualitys:['${actualQuality.lxName}']}}});
                    """.trimIndent()
                    session.loadUserApiScript(UserApiScript(id,"多源回归$name","",rawScript=code))
                }
                // long: b 比 c 后导入，排序为 a,b,c。
                val original=onlineTrack().copy(qualities=setOf(Quality.K320,Quality.K128))
                session.playPlaylist(listOf(original))
            }
            withTimeout(20_000) {
                session.player.state.first {it.currentUrl==server.url("/good.wav").toString() && it.isPlaying && it.currentPositionMs>200}
            }
            assertEquals(listOf("/trace/a/${actualQuality.lxName}","/trace/b/${actualQuality.lxName}","/trace/c/${actualQuality.lxName}"),traces.toList())
            val playing=session.controller.state.value as PlaybackUiState.Playing
            assertEquals(Quality.K320,playing.requestedQuality)
            assertEquals(actualQuality,playing.quality)
            assertEquals(1,session.queue.state.value.items.size)
            assertEquals(session.queue.state.value.current,playing.displayMusic)
        } finally {server.shutdown()}
    }

    @Test fun finishingActivityKeepsNaturalAutoNextAndQueuePersistence() = runBlocking {
        val first = localTrack("first", 2)
        val second = localTrack("second", 20)
        withContext(Dispatchers.Main) { session.playPlaylist(listOf(first, second)) }
        waitPlaying(first)
        activity.close()
        waitPlaying(second)
        assertEquals(1, session.queue.state.value.currentIndex)
        withTimeout(3_000) {
            PlaybackQueueStore(context).snapshots.first { it?.currentIndex == 1 && it.items.getOrNull(1)?.id == second.id }
        }
        activity = ActivityScenario.launch(MainActivity::class.java)
        withContext(Dispatchers.Main) {
            assertSame(session, (context.applicationContext as MusicApplication).playbackSession)
        }
        delay(350)
        assertEquals(second.id, session.queue.state.value.current?.id)
        assertTrue(session.player.state.value.currentPositionMs > 0)
    }

    @Test fun recreatedActivityDoesNotDuplicateAutoNextConsumer() = runBlocking {
        val tracks = listOf(localTrack("a", 3), localTrack("b", 20), localTrack("c", 20))
        withContext(Dispatchers.Main) { session.playPlaylist(tracks) }
        waitPlaying(tracks[0])
        activity.recreate()
        waitPlaying(tracks[1])
        delay(400)
        assertEquals(1, session.queue.state.value.currentIndex)
        assertEquals(tracks[1].sourceExtra["uri"], session.player.state.value.currentUrl)
    }

    @Test fun mediaControllerNextPreviousAndPauseWorkAfterActivityFinish() = runBlocking {
        val tracks = listOf(localTrack("control-a", 30), localTrack("control-b", 30))
        withContext(Dispatchers.Main) { session.playPlaylist(tracks) }
        waitPlaying(tracks[0])
        val observer = controller()
        try {
            activity.close()
            withContext(Dispatchers.Main) { observer.seekToNextMediaItem() }
            waitPlaying(tracks[1])
            withContext(Dispatchers.Main) { observer.seekToPreviousMediaItem() }
            waitPlaying(tracks[0])
            withContext(Dispatchers.Main) { observer.pause() }
            withTimeout(3_000) { session.player.state.first { !it.isPlaying } }
            withContext(Dispatchers.Main) { observer.play() }
            waitPlaying(tracks[0])
        } finally { withContext(Dispatchers.Main) { observer.release() } }
    }

    @Test fun playbackNotificationReturnsToExistingAndRecreatedActivityWithoutRestartingPlayback() = runBlocking {
        check(context.packageName.endsWith(".regression")) { "Notification test requires isolatedPlaybackTests=true" }
        val notifications = context.getSystemService(NotificationManager::class.java)
        // long: 部分 ROM 会隐藏未授权测试包的媒体卡，先明确环境条件，避免把找不到通知误判为跳转失败。
        assertTrue("Enable notifications for the isolated test package before running this UI test", notifications.areNotificationsEnabled())
        val track = localTrack("notification-return", 120)
        withContext(Dispatchers.Main) { session.playPlaylist(listOf(track)) }
        waitPlaying(track)
        val observer = controller()
        var reopened: MainActivity? = null
        try {
            val sessionActivity = withContext(Dispatchers.Main) { observer.sessionActivity }
            assertNotNull("Media session must expose an app entry point", sessionActivity)
            val notification = withTimeout(5_000) {
                var posted = notifications.activeNotifications.firstOrNull {
                    it.notification.extras.getString(Notification.EXTRA_TITLE) == track.name
                }
                while (posted == null) {
                    delay(50)
                    posted = notifications.activeNotifications.firstOrNull {
                        it.notification.extras.getString(Notification.EXTRA_TITLE) == track.name
                    }
                }
                posted.notification
            }
            assertNotNull("Posted playback notification must be clickable", notification.contentIntent)
            assertEquals(sessionActivity, notification.contentIntent)

            val original = resumedMainActivity()
            val taskId = withContext(Dispatchers.Main) { original.taskId }
            repeat(2) {
                val position = session.player.state.value.currentPositionMs
                withContext(Dispatchers.Main) { assertTrue(original.moveTaskToBack(true)) }
                sendNotificationIntent(notification.contentIntent)
                assertSame("Repeated notification clicks must reuse the existing screen", original, resumedMainActivity())
                withContext(Dispatchers.Main) { assertEquals(taskId, original.taskId) }
                assertSingleMainActivityTask()
                assertPlaybackContinues(track, position)
            }

            activity.close()
            val position = session.player.state.value.currentPositionMs
            sendNotificationIntent(notification.contentIntent)
            reopened = resumedMainActivity()
            assertNotSame("A finished screen must be recreated", original, reopened)
            assertSame(session, (context.applicationContext as MusicApplication).playbackSession)
            assertSingleMainActivityTask()
            assertPlaybackContinues(track, position)
        } finally {
            shell("cmd statusbar collapse")
            withContext(Dispatchers.Main) {
                observer.release()
                reopened?.finish()
            }
        }
    }

    private fun sendNotificationIntent(pendingIntent: PendingIntent) {
        // long: 触发已发布通知的真实入口；测试发送方借用 shell 启动权限，避免 ROM 媒体卡布局和后台启动限制干扰生命周期断言。
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.adoptShellPermissionIdentity("android.permission.START_ACTIVITIES_FROM_BACKGROUND")
        try {
            val options = ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= 34) {
                options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }
            pendingIntent.send(context, 0, null, null, null, null, options.toBundle())
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    private suspend fun resumedMainActivity(): MainActivity = withTimeout(8_000) {
        var resumed: MainActivity? = null
        while (resumed == null) {
            resumed = withContext(Dispatchers.Main) {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<MainActivity>().singleOrNull()
            }
            if (resumed == null) delay(50)
        }
        resumed
    }

    private fun assertSingleMainActivityTask() {
        val tasks = context.getSystemService(ActivityManager::class.java).appTasks.mapNotNull { it.taskInfo }
            .filter { it.numActivities > 0 && it.baseActivity?.className == MainActivity::class.java.name }
        assertEquals("Notification must not create duplicate app tasks", 1, tasks.size)
        assertEquals("Notification must not stack duplicate main activities", 1, tasks.single().numActivities)
    }

    private suspend fun assertPlaybackContinues(track: MusicItem, previousPosition: Long) {
        withTimeout(3_000) {
            session.player.state.first {
                it.isPlaying && it.currentUrl == track.sourceExtra["uri"] && it.currentPositionMs > previousPosition
            }
        }
        assertEquals(track.id, session.queue.state.value.current?.id)
    }

    @Test fun uncachedJsResolutionContinuesWhenActivityIsDestroyed() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setHeader("Content-Type", "audio/wav").setBody(Buffer().write(wav(20))))
        server.start()
        try {
            installFixture(server.url("/background.wav").toString(), 900)
            val first = localTrack("online-first", 2)
            val second = onlineTrack()
            withContext(Dispatchers.Main) { session.playPlaylist(listOf(first, second)) }
            waitPlaying(first)
            activity.close()
            withTimeout(12_000) {
                session.player.state.first { it.currentUrl == server.url("/background.wav").toString() && it.isPlaying && it.currentPositionMs > 200 }
            }
            assertEquals(second.id, session.queue.state.value.current?.id)
            assertNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        } finally { server.shutdown() }
    }

    @Test fun mediaPauseCancelsPendingJsAndPreventsLateRestart() = runBlocking {
        installFixture("https://example.test/never-play.wav", 1_800)
        val tracks = listOf(localTrack("pause-first", 30), onlineTrack())
        withContext(Dispatchers.Main) { session.playPlaylist(tracks) }
        waitPlaying(tracks[0])
        val observer = controller()
        try {
            activity.close()
            withContext(Dispatchers.Main) { observer.seekToNextMediaItem() }
            withTimeout(3_000) { session.controller.state.first { it is PlaybackUiState.ResolvingUrl } }
            withContext(Dispatchers.Main) { observer.pause() }
            delay(2_200)
            assertFalse(session.player.state.value.isPlaying)
            assertNotEquals("https://example.test/never-play.wav", session.player.state.value.currentUrl)
        } finally { withContext(Dispatchers.Main) { observer.release() } }
    }

    @Test fun sleepTimerSurvivesActivityFinish() = runBlocking {
        val track = localTrack("timer", 20)
        withContext(Dispatchers.Main) { session.playPlaylist(listOf(track)) }
        waitPlaying(track)
        withContext(Dispatchers.Main) { session.scheduleSleepTimer(700) }
        activity.close()
        withTimeout(4_000) { session.sleepTimerEndAtMs.first { it == null } }
        withTimeout(4_000) { session.player.state.first { !it.isPlaying } }
        assertNull(session.sleepTimerEndAtMs.value)
    }

    @Test fun oldTrackEndingCannotSkipManuallySelectedSlowOnlineTrack() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setHeader("Content-Type", "audio/wav").setBody(Buffer().write(wav(20))))
        server.start()
        try {
            installFixture(server.url("/selected.wav").toString(), 2_500)
            val first = localTrack("old-track", 2)
            val selected = onlineTrack()
            val third = localTrack("must-not-skip-to", 20)
            withContext(Dispatchers.Main) { session.playPlaylist(listOf(first, selected, third)) }
            waitPlaying(first)
            activity.close()
            withContext(Dispatchers.Main) { session.next() }
            withTimeout(12_000) {
                session.player.state.first { it.currentUrl == server.url("/selected.wav").toString() && it.currentPositionMs > 200 }
            }
            assertEquals(1, session.queue.state.value.currentIndex)
        } finally { server.shutdown() }
    }

    @Test fun alreadyPausedMediaPauseAndStopBothCancelSlowResolution() = runBlocking {
        installFixture("https://example.test/no-late-start.wav", 1_000)
        val first = localTrack("already-paused", 30)
        val target = onlineTrack()
        val observer = controller()
        try {
            for (stop in listOf(false, true)) {
                withContext(Dispatchers.Main) { session.playPlaylist(listOf(first, target)) }
                waitPlaying(first)
                withContext(Dispatchers.Main) { observer.pause() }
                withTimeout(2_000) { session.player.state.first { !it.isPlaying } }
                withContext(Dispatchers.Main) { observer.seekToNextMediaItem() }
                withTimeout(3_000) { session.controller.state.first { it is PlaybackUiState.ResolvingUrl } }
                withContext(Dispatchers.Main) { if (stop) observer.stop() else observer.pause() }
                delay(1_300)
                assertFalse(session.player.state.value.isPlaying)
                assertEquals(PlaybackUiState.Idle, session.controller.state.value)
            }
        } finally { withContext(Dispatchers.Main) { observer.release() } }
    }

    @Test fun queueEndReleasesBackgroundBindingAndCanReconnect() = runBlocking {
        val first = localTrack("last-track", 2)
        withContext(Dispatchers.Main) { session.playPlaylist(listOf(first)) }
        waitPlaying(first)
        activity.close()
        withTimeout(8_000) { session.player.state.first { it.message == "Disconnected" } }
        activity = ActivityScenario.launch(MainActivity::class.java)
        val resumed = localTrack("reconnected", 20)
        withContext(Dispatchers.Main) { session.playPlaylist(listOf(resumed)) }
        waitPlaying(resumed)
    }

    @Test fun terminalMediaErrorReleasesBackgroundBinding() = runBlocking {
        val first = localTrack("before-error", 2)
        val missing = MusicItem("missing-fixture", SourceId("local"), "失效本地文件", emptyList(),
            sourceExtra = mapOf("uri" to File(context.cacheDir, "absent-${System.nanoTime()}.wav").toURI().toString()))
        withContext(Dispatchers.Main) { session.playPlaylist(listOf(first, missing)) }
        waitPlaying(first)
        activity.close()
        withTimeout(8_000) { session.player.state.first { it.message == "Disconnected" } }
        assertEquals(missing.id, session.queue.state.value.current?.id)
    }

    @Test fun screenOffStillResolvesAndPlaysUncachedNextTrack() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setHeader("Content-Type", "audio/wav").setBody(Buffer().write(wav(20))))
        server.start()
        try {
            installFixture(server.url("/screen-off.wav").toString(), 500)
            val first = localTrack("screen-off-first", 6)
            withContext(Dispatchers.Main) { session.playPlaylist(listOf(first, onlineTrack())) }
            waitPlaying(first)
            // long: 使用独立测试包锁屏；finally 唤醒屏幕，既不修改省电豁免也不改手机音量。
            shell("input keyevent 223")
            val power = context.getSystemService(PowerManager::class.java)
            withTimeout(3_000) { while (power.isInteractive) delay(50) }
            withTimeout(15_000) {
                session.player.state.first { it.currentUrl == server.url("/screen-off.wav").toString() && it.isPlaying && it.currentPositionMs > 200 }
            }
            assertFalse(power.isInteractive)
        } finally {
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
            server.shutdown()
        }
    }

    private suspend fun installFixture(url: String, delayMs: Long) {
        val id = "background-fixture-${System.nanoTime()}"
        fixtureId = id
        val code = """
            lx.on(lx.EVENT_NAMES.request,()=>new Promise(resolve=>setTimeout(()=>resolve('$url'),$delayMs)));
            lx.send(lx.EVENT_NAMES.inited,{sources:{kw:{type:'music',actions:['musicUrl'],qualitys:['320k']}}});
        """.trimIndent()
        withContext(Dispatchers.Main) {
            session.loadUserApiScript(UserApiScript(id, "后台生命周期回归", "", rawScript = code))
        }
    }

    private fun onlineTrack() = MusicItem(id = "fixture-online-${System.nanoTime()}", source = SourceId("kw"),
        name = "后台解析验收", singers = emptyList(), qualities = setOf(Quality.K320))

    private fun localTrack(name: String, seconds: Int): MusicItem {
        val file = File(context.cacheDir, "background-$name-${System.nanoTime()}.wav")
        file.writeBytes(wav(seconds))
        files += file
        return MusicItem(file.absolutePath, SourceId("local"), name, emptyList(), sourceExtra = mapOf("uri" to file.toURI().toString()))
    }

    private suspend fun waitPlaying(music: MusicItem) {
        try {
            withTimeout(12_000) {
                session.player.state.first { it.currentUrl == music.sourceExtra["uri"] && it.isPlaying && it.currentPositionMs >= 200 }
            }
        } catch (error: TimeoutCancellationException) {
            throw AssertionError("waitPlaying ${music.name}: playing=${session.player.state.value.isPlaying}, message=${session.player.state.value.message}, queue=${session.queue.state.value.currentIndex}", error)
        }
    }

    private suspend fun controller(): MediaController {
        val future = withContext(Dispatchers.Main) {
            MediaController.Builder(context, SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))).buildAsync()
        }
        return withContext(Dispatchers.IO) { future.get(10, TimeUnit.SECONDS) }
    }

    private fun shell(command: String) {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }

    // long: 生成可实际解码的静音 PCM，生命周期验收不依赖外部音源可用性，也不改变手机媒体音量。
    private fun wav(seconds: Int): ByteArray {
        val length = 8_000 * seconds * 2
        return ByteBuffer.allocate(44 + length).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + length); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(8_000); putInt(16_000)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(length)
        }.array()
    }
}
