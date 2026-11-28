package com.lonnnnnng.musicplayer.ui

import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lonnnnnng.musicplayer.MainActivity
import com.lonnnnnng.musicplayer.model.AppThemeMode
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.playback.PlaybackQueueState
import com.lonnnnnng.musicplayer.playback.PlaybackUiState
import com.lonnnnnng.musicplayer.playback.PlayerState
import com.lonnnnnng.musicplayer.persistence.PlaylistSummary
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** long: 系统无障碍动作驱动真实 Compose 页面，避免测试框架依赖 ROM 已移除的私有输入接口。 */
@RunWith(AndroidJUnit4::class)
class PlayerHomeShellScrollStateTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private lateinit var scenario: ActivityScenario<MainActivity>
    private val player = mutableStateOf(false)
    private val route = mutableStateOf("browser")
    private val version = mutableStateOf("first")
    private val count = mutableIntStateOf(60)

    @Before fun setUp() {
        check(instrumentation.targetContext.packageName.endsWith(".regression"))
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }
    @After fun tearDown() { scenario.close() }

    @Test fun navigationPreservesBothAxesAppendKeepsPositionAndNewSearchResets() {
        showHarness()
        scroll(horizontal = true)
        val chip = anchor("chip-")
        repeat(2) { scroll() }
        val row = anchor("row-")
        change { player.value = true }
        waitFor { nodes().any { it.text?.toString() == "播放器测试页" } }
        change { player.value = false }
        assertAnchor(row)
        change { route.value = "detail" }
        waitFor { nodes().any { it.text?.toString() == "row-0" } }
        scroll()
        change { route.value = "browser" }
        assertAnchor(row)
        change { count.intValue += 20 }
        assertAnchor(row)
        change { version.value = "new-search" }
        waitFor { nodes().any { it.text?.toString() == "row-0" } }
        assertAnchor(chip)
    }

    @Test fun replacingHiddenDatasetDoesNotRestoreAnOldAnchor() {
        showHarness()
        repeat(2) { scroll() }
        change { player.value = true }
        waitFor { nodes().any { it.text?.toString() == "播放器测试页" } }
        change { version.value = "new-query" }
        change { player.value = false }
        waitFor { nodes().any { it.text?.toString() == "row-0" } }
    }

    @Test fun shortScreenLargeFontPlayerKeepsThreeControlsBelowUtilities() {
        scenario.onActivity { activity ->
            activity.setContentView(ComposeView(activity).apply {
                setContent {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                        MusicAppTheme(themeMode = AppThemeMode.LIGHT) {
                            Box(Modifier.fillMaxWidth().height(480.dp)) {
                                PlaybackDetailPage(
                                    state = PlaybackDetailPageState(
                                        currentMusic = MusicItem("fixture", SourceId("kw"), "较长的歌曲标题用于验证小屏布局", listOf("歌手")),
                                        playerState = PlayerState(durationMs = 180_000), queueState = PlaybackQueueState(),
                                        playbackUiState = PlaybackUiState.Idle, logText = "", lyricText = "", lyricPreview = "",
                                        displayArtworkUrl = "", displayArtworkPath = "",
                                    ),
                                    onPlayPause = {}, onPrevious = {}, onNext = {}, onSeekToPosition = {},
                                    onToggleFavorite = {}, onCyclePlayMode = {}, onOpenQueue = {},
                                    onDownloadCurrent = {}, onToggleSleepTimer = {},
                                )
                            }
                        }
                    }
                }
            })
        }
        waitFor { nodes().any { it.contentDescription?.toString() == "下一曲" } }
        val all = nodes()
        assertEquals(1, all.count { it.contentDescription?.toString() == "播放队列" })
        val queue = all.single { it.contentDescription?.toString() == "播放队列" }.bounds()
        val seek = all.firstOrNull { it.rangeInfo != null } ?: throw AssertionError("进度条没有无障碍范围信息")
        listOf("上一曲", "播放", "下一曲").forEach { label ->
            val control = all.single { it.contentDescription?.toString() == label }.bounds()
            assertTrue("$label 必须可见", control.height() > 0)
            assertTrue("$label 应位于进度条下方", control.top >= seek.bounds().bottom)
            assertTrue("辅助操作应位于进度条上方", seek.bounds().top >= queue.top)
        }
    }

    @Test fun realUrlImportFormClearsAfterCancelAndSubmit() {
        click("设置")
        click("播放解析源")
        click("URL 导入")
        setUrl("https://example.invalid/cancel.js")
        click("取消")
        click("URL 导入")
        assertEquals("", editField().text?.toString().orEmpty())
        // long: 使用无效协议触发本地校验，不访问第三方或改动用户音源；仍覆盖真实提交关闭与再次打开。
        setUrl("invalid://source.js")
        click("导入")
        click("URL 导入")
        assertEquals("", editField().text?.toString().orEmpty())
        click("取消")
    }

    @Test fun lyricsSelectionSeeksAndSurvivesClosingPlayer() {
        var seek = -1L
        val visible = mutableStateOf(true)
        scenario.onActivity { activity ->
            activity.setContentView(ComposeView(activity).apply {
                setContent {
                    MusicAppTheme(themeMode = AppThemeMode.DARK) {
                        PlayerHomeShell(
                            selectedSection = AppSection.RANKINGS, onSectionSelected = {},
                            playbackDetailVisible = visible.value, showTopHeader = true, showTopLevelNavigation = true,
                            scrollContentKey = "lyrics-test", onOpenPlaybackDetail = {}, onClosePlaybackDetail = { visible.value = false },
                            onPlayPause = {}, onPlayPrevious = {}, onPlayNext = {}, onOpenPlaybackQueue = {},
                            currentMusic = null, playerState = PlayerState(), lyricPreview = "", feedbackMessage = null, feedbackNonce = 0,
                            content = { Text("已收起") },
                            playbackDetail = {
                                PlaybackDetailPage(
                                    state = PlaybackDetailPageState(
                                        currentMusic = MusicItem("lyrics-fixture", SourceId("kw"), "歌词交互测试", listOf("测试歌手")),
                                        playerState = PlayerState(durationMs = 180_000, currentPositionMs = 20_000),
                                        queueState = PlaybackQueueState(), playbackUiState = PlaybackUiState.Idle,
                                        logText = "", lyricText = "[00:00.00]第一句\n[00:10.00]第二句\n[00:20.00]当前歌词\n[00:30.00]点击跳到这里",
                                        lyricPreview = "当前歌词", displayArtworkUrl = "", displayArtworkPath = "",
                                    ), onPlayPause = {}, onPrevious = {}, onNext = {}, onSeekToPosition = { seek = it },
                                    onToggleFavorite = {}, onCyclePlayMode = {}, onOpenQueue = {}, onDownloadCurrent = {}, onToggleSleepTimer = {},
                                )
                            },
                        )
                    }
                }
            })
        }
        click("歌词")
        waitFor { isTabSelected("歌词") }
        click("点击跳到这里")
        waitFor { seek == 30_000L }
        click("收起播放器")
        waitFor { nodes().any { it.text?.toString() == "已收起" } }
        SystemClock.sleep(350)
        change { visible.value = true }
        waitFor { isTabSelected("歌词") }
        assertEquals(1, nodes().count { it.contentDescription?.toString() == "播放队列" })
    }

    @Test fun failedSearchRetriesCommittedPageWithoutSubmittingEditedDraft() {
        var submitted = false
        var retryPage: String? = null
        scenario.onActivity { activity ->
            activity.setContentView(ComposeView(activity).apply {
                setContent {
                    MusicAppTheme {
                        SearchDetailPage(
                            state = RankingsPageState(
                                searchKeyword = "已提交歌曲", searchInput = "未提交草稿", searchPage = "1", searchTotal = 0,
                                searchAllPage = 0, searchResults = emptyList(), isSearching = false, searchError = "网络连接失败",
                                supportedSources = emptyList(), source = "kw", lists = emptyList(), selectedList = null,
                                musicResult = null, page = "1", isLoadingLists = false, isLoadingMusic = false,
                            ), onAddMusicToPlaylist = {}, canPlayMusic = { false }, onBack = {}, onSearchKeywordChange = {},
                            onSearch = { submitted = true }, onLoadSearchPage = { retryPage = it }, onSelectMusic = {},
                            onPlayMusic = {}, onAddFavorite = {}, onDownload = {}, onAddResultsToPlaylist = {},
                            isContentNearBottom = true,
                        )
                    }
                }
            })
        }
        click("重试搜索")
        assertEquals("1", retryPage)
        assertFalse("重试不能提交输入草稿", submitted)
    }

    @Test fun addPlaylistFormKeepsSubmitReachableWithKeyboardAndLargeFont() {
        var savedName: String? = null
        scenario.onActivity { activity ->
            activity.setContentView(ComposeView(activity).apply {
                setContent {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                        MusicAppTheme {
                            AddTrackToPlaylistDialog(
                                MusicItem("sheet", SourceId("kw"), "加入歌单测试歌曲", listOf("歌手")),
                                List(12) { PlaylistSummary("$it", "测试歌单 $it", "custom", 0, 0) },
                                onDismiss = {}, onSave = { _, name -> savedName = name },
                            )
                        }
                    }
                }
            })
        }
        val field = editField()
        field.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        setUrl("新建验证歌单")
        repeat(4) {
            val button = nodes().firstOrNull { it.text?.toString() == "新建并加入" && it.bounds().height() > 0 }
            if (button == null) nodes().firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            SystemClock.sleep(200)
        }
        click("新建并加入")
        waitFor { savedName == "新建验证歌单" }
    }

    private fun isTabSelected(label: String): Boolean {
        var node = nodes().firstOrNull { it.text?.toString() == label } ?: return false
        // long: TextButton 的标签和选择语义可能分属子节点与父节点，沿真实无障碍层级读取选择状态。
        while (true) {
            if (node.isSelected) return true
            node = node.parent ?: return false
        }
    }

    private fun showHarness() {
        scenario.onActivity { activity ->
            activity.setContentView(ComposeView(activity).apply {
                setContent { Harness(player.value, route.value, version.value, count.intValue) }
            })
        }
        waitFor { nodes().any { it.text?.toString() == "row-0" } }
    }
    private fun change(action: () -> Unit) {
        scenario.onActivity { action() }
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(500, 5_000)
    }
    private fun scroll(horizontal: Boolean = false) {
        val oldVisible = visibleLabels(horizontal)
        val scroller = nodes().filter { it.isScrollable }.first { node ->
            val b = node.bounds()
            if (horizontal) b.width() > b.height() else b.height() > b.width()
        }
        assertTrue(scroller.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))
        waitFor { visibleLabels(horizontal) != oldVisible }
        // long: 无障碍滚动含动画；等待事件静止并刷新缓存后再记录坐标，避免拿首帧作为返回锚点。
        instrumentation.uiAutomation.waitForIdle(500, 5_000)
    }
    private fun anchor(prefix: String): ScrollAnchor {
        val horizontal = prefix.startsWith("chip-")
        val viewport = viewportBounds(horizontal)
        val candidates = nodes().filter {
            it.text?.toString()?.startsWith(prefix) == true && it.bounds().let { bounds ->
                bounds.height() > 0 && bounds.intersect(viewport)
            }
        }
        assertTrue("必须存在可见锚点 $prefix", candidates.isNotEmpty())
        val node = candidates[candidates.size / 2]
        val bounds = node.bounds()
        return ScrollAnchor(node.text.toString(), bounds.left - viewport.left, bounds.top - viewport.top)
    }
    private fun visibleLabels(horizontal: Boolean): Set<String> = nodes().mapNotNull { node ->
        val label = node.text?.toString() ?: return@mapNotNull null
        val matches = if (horizontal) label.startsWith("chip-") else label.startsWith("row-")
        val bounds = node.bounds()
        label.takeIf { matches && bounds.height() > 0 && bounds.intersect(viewportBounds(horizontal)) }
    }.toSet()
    private fun viewportBounds(horizontal: Boolean): Rect {
        val node = nodes().first { candidate ->
            if (!candidate.isScrollable) return@first false
            val bounds = candidate.bounds()
            if (horizontal) bounds.width() > bounds.height() else bounds.height() > bounds.width()
        }
        return node.bounds()
    }
    private fun assertAnchor(anchor: ScrollAnchor) {
        waitFor { nodes().any { it.text?.toString()?.startsWith("row-") == true } }
        val visibleNodes = nodes()
        val found = visibleNodes.firstOrNull { it.text?.toString() == anchor.label }
        assertNotNull("锚点 ${anchor.label} 返回后未恢复；当前文本=${visibleNodes.mapNotNull { it.text?.toString() }}", found)
        val actual = found!!.bounds()
        val viewport = viewportBounds(anchor.label.startsWith("chip-"))
        assertEquals(anchor.label, anchor.leftOffset.toFloat(), (actual.left - viewport.left).toFloat(), 2f)
        assertEquals(anchor.label, anchor.topOffset.toFloat(), (actual.top - viewport.top).toFloat(), 2f)
    }
    private fun click(label: String) {
        waitFor { nodes().any { it.text?.toString() == label || it.contentDescription?.toString() == label } }
        var node = nodes().first { it.text?.toString() == label || it.contentDescription?.toString() == label }
        while (!node.isClickable && node.parent != null) node = node.parent
        assertTrue("无法点击 $label", node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        SystemClock.sleep(400)
    }
    private fun editField(): AccessibilityNodeInfo {
        waitFor { nodes().any { it.isEditable } }
        return nodes().first { it.isEditable }
    }
    private fun setUrl(url: String) {
        assertTrue(editField().performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, url)
        }))
        SystemClock.sleep(250)
    }
    private fun waitFor(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 8_000
        while (SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync()
            if (condition()) return
            SystemClock.sleep(100)
        }
        assertTrue("页面状态在期限内未出现", condition())
    }
    private fun nodes(): List<AccessibilityNodeInfo> {
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.clearCache()
        val root = instrumentation.uiAutomation.rootInActiveWindow ?: return emptyList()
        val result = mutableListOf<AccessibilityNodeInfo>()
        fun collect(node: AccessibilityNodeInfo) {
            result += node
            repeat(node.childCount) { index -> node.getChild(index)?.let(::collect) }
        }
        collect(root)
        return result
    }
    private fun AccessibilityNodeInfo.bounds(): Rect = Rect().also(::getBoundsInScreen)
}

private data class ScrollAnchor(val label: String, val leftOffset: Int, val topOffset: Int)

@Composable
private fun Harness(player: Boolean, route: String, version: String, count: Int) {
    MusicAppTheme(themeMode = AppThemeMode.LIGHT) {
        PlayerHomeShell(
            selectedSection = AppSection.RANKINGS, onSectionSelected = {},
            playbackDetailVisible = player, showTopHeader = route == "browser", showTopLevelNavigation = route == "browser",
            scrollContentKey = route, scrollResetKey = version,
            onOpenPlaybackDetail = {}, onClosePlaybackDetail = {}, onPlayPause = {}, onPlayPrevious = {},
            onPlayNext = {}, onOpenPlaybackQueue = {}, currentMusic = null, playerState = PlayerState(),
            lyricPreview = "", feedbackMessage = null, feedbackNonce = 0,
            content = {
                Column {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        repeat(20) { Text("chip-$it", Modifier.width(100.dp).height(60.dp)) }
                    }
                    repeat(count) { Text("row-$it", Modifier.fillMaxWidth().height(60.dp)) }
                }
            },
            playbackDetail = { Text("播放器测试页") },
        )
    }
}
