package com.lonnnnnng.musicplayer.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Album
import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lonnnnnng.musicplayer.lyric.LrcParser
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.model.playbackIdentityKey
import com.lonnnnnng.musicplayer.persistence.PlayedMusicItem
import com.lonnnnnng.musicplayer.persistence.PlaylistSummary
import com.lonnnnnng.musicplayer.persistence.SearchHistoryItem
import com.lonnnnnng.musicplayer.playback.PlaybackQueueState
import com.lonnnnnng.musicplayer.playback.PlaybackUiState
import com.lonnnnnng.musicplayer.playback.PlayMode
import com.lonnnnnng.musicplayer.playback.PlayerState
import com.lonnnnnng.musicplayer.playback.isPlaybackLoading
import com.lonnnnnng.musicplayer.source.OnlineListInfo
import com.lonnnnnng.musicplayer.source.OnlineMusicListResult

data class RankingsPageState(
    val searchKeyword: String,
    val searchInput: String = searchKeyword,
    val recentSearches: List<String> = emptyList(),
    val recentlyPlayed: List<MusicItem> = emptyList(),
    val searchPage: String,
    val searchTotal: Int,
    val searchAllPage: Int,
    val searchResults: List<MusicItem>,
    val isSearching: Boolean,
    val supportedSources: List<SourceId>,
    val source: String,
    val lists: List<OnlineListInfo>,
    val selectedList: OnlineListInfo?,
    val musicResult: OnlineMusicListResult?,
    val page: String,
    val isLoadingLists: Boolean,
    val isLoadingMusic: Boolean,
    val downloadStates: Map<String, TrackDownloadState> = emptyMap(),
    val playingMusicKeys: Set<String> = emptySet(),
    val favoriteMusicKeys: Set<String> = emptySet(),
)

data class SongListsPageState(
    val supportedSources: List<SourceId>,
    val supportedImportSources: List<SourceId>,
    val source: String,
    val lists: List<OnlineListInfo>,
    val selectedList: OnlineListInfo?,
    val musicResult: OnlineMusicListResult?,
    val page: String,
    val isLoadingLists: Boolean,
    val isLoadingMusic: Boolean,
    val importInput: String,
    val importingPublicPlaylist: Boolean,
    val musicError: String? = null,
    val downloadStates: Map<String, TrackDownloadState> = emptyMap(),
    val playingMusicKeys: Set<String> = emptySet(),
    val favoriteMusicKeys: Set<String> = emptySet(),
)

enum class TrackDownloadState {
    NONE,
    QUEUED,
    DOWNLOADING,
    DOWNLOADED,
}

data class MyPlaylistsPageState(
    val queueState: PlaybackQueueState,
    val favoriteMusic: List<MusicItem>,
    val downloadedMusic: List<MusicItem>,
    val recentMusic: List<MusicItem>,
    val playlists: List<PlaylistSummary>,
    val selectedPlaylistId: String?,
    val selectedPlaylistMusic: List<MusicItem>,
    val recentPlayedMusic: List<PlayedMusicItem>,
    val recentSearchHistory: List<SearchHistoryItem>,
    val playlistName: String,
    val canAddCurrentSongToPlaylist: Boolean,
)

data class PlaybackDetailPageState(
    val currentMusic: MusicItem?,
    val playerState: PlayerState,
    val queueState: PlaybackQueueState,
    val playbackUiState: PlaybackUiState,
    val logText: String,
    val lyricText: String,
    val lyricPreview: String,
    val displayArtworkUrl: String,
    val displayArtworkPath: String,
    val playbackResolveInfo: String? = null,
    val currentDownloadState: TrackDownloadState = TrackDownloadState.NONE,
    val isCurrentFavorite: Boolean = false,
    val isSleepTimerActive: Boolean = false,
    val sleepTimerText: String = "未开启",
)

private enum class OnlineListLayout {
    RANKING_CHIPS,
    SONG_LIST_CARDS,
}

private data class OnlineSourceBarAction(
    val text: String,
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val primary: Boolean = false,
)

enum class LibraryRoute(val title: String, val subtitle: String) {
    HOME("列表", "播放列表、队列、收藏、下载、最近和历史"),
    PLAYLISTS("我的歌单", "管理自建歌单"),
    QUEUE("播放队列", "当前待播放歌曲"),
    FAVORITES("收藏", "收藏的歌曲"),
    DOWNLOADS("已下载", "离线可播放歌曲"),
    RECENT("最近加入", "曲库最近加入歌曲"),
    HISTORY("历史", "最近播放和搜索"),
}

private val PageInk get() = MusicAppColors.Ink
private val PageMuted get() = MusicAppColors.InkMuted
private val PageLine get() = MusicAppColors.Line
private val PagePanel get() = MusicAppColors.Surface
private val PageAccent get() = MusicAppColors.Primary
private val PageAccentDark get() = MusicAppColors.PrimaryDark
private val PageMint = Color(0xFF31C27C)
private val PageBlue = Color(0xFF4C6FFF)
private val PageCream get() = MusicAppColors.OnDark
private val PageShape = MusicAppShapes.CompactCard
private val OnlineSourceBarSpacing = 4.dp
private val OnlineSourceBarButtonSize = 48.dp
private val OnlineSourcePanelSpacing = 8.dp

@Composable
fun RankingsPage(
    onAddMusicToPlaylist: (MusicItem) -> Unit,
    state: RankingsPageState,
    canPlayMusic: (MusicItem) -> Boolean,
    onSearchKeywordChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSourceChange: (String) -> Unit,
    onLoadLists: () -> Unit,
    onSelectList: (OnlineListInfo) -> Unit,
    onLoadMusic: (OnlineListInfo) -> Unit,
    onLoadPage: (OnlineListInfo, String) -> Unit,
    onSelectMusic: (OnlineMusicListResult, MusicItem) -> Unit,
    onPlayMusic: (MusicItem) -> Unit,
    onAddMusicToFavorites: (MusicItem) -> Unit,
    onDownloadMusic: (MusicItem) -> Unit,
    onAddResultToPlaylist: (OnlineMusicListResult) -> Unit,
    isContentNearBottom: Boolean,
    modifier: Modifier = Modifier,
    onOpenFavorites: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onPlayRecent: (MusicItem) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        MusicSearchField(state.searchInput, onSearchKeywordChange, onSearch, state.isSearching)
        if (state.recentSearches.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.recentSearches.take(6).forEach { keyword ->
                    FilterChip(selected = false, onClick = { onSearchKeywordChange(keyword); onSearch() }, label = { Text(keyword) })
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(onClick = onOpenFavorites, color = MusicAppColors.PrimarySoft, shape = MusicAppShapes.CompactCard, modifier = Modifier.weight(1f)) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Favorite, null, Modifier.size(20.dp), tint = PageAccent)
                    Text("我喜欢的", color = PageInk, style = MaterialTheme.typography.labelLarge)
                }
            }
            Surface(onClick = onOpenPlaylists, color = MusicAppColors.SurfaceSoft, shape = MusicAppShapes.CompactCard, modifier = Modifier.weight(1f)) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LibraryMusic, null, Modifier.size(20.dp), tint = PageMuted)
                    Text("我的歌单", color = PageInk, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (state.recentlyPlayed.isNotEmpty()) {
            Text("最近听过", color = PageInk, style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                state.recentlyPlayed.take(8).forEach { music ->
                    Column(Modifier.width(112.dp).clickable { onPlayRecent(music) }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlbumArtworkImage("", music.artworkUrl.orEmpty(), music.name, Modifier.size(112.dp))
                        Text(music.name, color = PageInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(music.singers.joinToString(" / "), color = PageMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Text("排行榜", color = PageInk, style = MaterialTheme.typography.titleLarge)
        OnlineListPanel(
                onAddMusicToPlaylist = onAddMusicToPlaylist,
            title = "排行榜",
            listLayout = OnlineListLayout.RANKING_CHIPS,
            supportedSources = state.supportedSources,
            source = state.source,
            lists = state.lists,
            selectedList = state.selectedList,
            musicResult = state.musicResult,
            page = state.page,
            isLoadingLists = state.isLoadingLists,
            isLoadingMusic = state.isLoadingMusic,
            canPlayMusic = canPlayMusic,
            onSourceChange = onSourceChange,
            onLoadLists = onLoadLists,
            onSelectList = onSelectList,
            onLoadMusic = onLoadMusic,
            onLoadPage = onLoadPage,
            onSelectMusic = onSelectMusic,
            onPlayMusic = onPlayMusic,
            onAddFavorite = onAddMusicToFavorites,
            onDownload = onDownloadMusic,
            onAddToPlaylist = onAddResultToPlaylist,
            downloadStates = state.downloadStates,
            playingMusicKeys = state.playingMusicKeys,
            favoriteMusicKeys = state.favoriteMusicKeys,
            isContentNearBottom = isContentNearBottom,

        )
    }
}

@Composable
fun SearchDetailPage(
    onAddMusicToPlaylist: (MusicItem) -> Unit,
    state: RankingsPageState,
    canPlayMusic: (MusicItem) -> Boolean,
    onBack: () -> Unit,
    onSearchKeywordChange: (String) -> Unit,
    onSearch: () -> Unit,
    onLoadSearchPage: (String) -> Unit,
    onSelectMusic: (MusicItem) -> Unit,
    onPlayMusic: (MusicItem) -> Unit,
    onAddFavorite: (MusicItem) -> Unit,
    onDownload: (MusicItem) -> Unit,
    onAddResultsToPlaylist: () -> Unit,
    isContentNearBottom: Boolean,
    showHeader: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showHeader) {
            AppBackToolbar(title = "搜索结果", onBack = onBack)
        }
        MusicSearchField(state.searchInput, onSearchKeywordChange, onSearch, state.isSearching)
        if (state.isSearching && state.searchResults.isEmpty()) {
            TrackListSkeleton(title = state.searchKeyword.ifBlank { "搜索结果" }, rows = 8)
        } else {
            SearchResultsPanel(
                onAddMusicToPlaylist = onAddMusicToPlaylist,
                keyword = state.searchKeyword,
                tracks = state.searchResults,
                total = state.searchTotal,
                page = state.searchPage,
                allPage = state.searchAllPage,
                isLoadingMore = state.isSearching,
                canPlayMusic = canPlayMusic,
                onSelectMusic = onSelectMusic,
                onPlayMusic = onPlayMusic,
                onAddFavorite = onAddFavorite,
                onDownload = onDownload,
                onAddToPlaylist = onAddResultsToPlaylist,
                downloadStates = state.downloadStates,
                playingMusicKeys = state.playingMusicKeys,
                favoriteMusicKeys = state.favoriteMusicKeys,
                onLoadMore = {
                    val currentPage = state.searchPage.toIntOrNull() ?: 1
                    onLoadSearchPage((currentPage + 1).toString())
                },
                isContentNearBottom = isContentNearBottom,
            )
        }
    }
}

@Composable
fun SongListsPage(
    onAddMusicToPlaylist: (MusicItem) -> Unit,
    state: SongListsPageState,
    detailListId: String?,
    onDetailListIdChange: (String?) -> Unit,
    canPlayMusic: (MusicItem) -> Boolean,
    onImportInputChange: (String) -> Unit,
    onImportPublicPlaylist: () -> Unit,
    onSourceChange: (String) -> Unit,
    onLoadLists: () -> Unit,
    onSelectList: (OnlineListInfo) -> Unit,
    onLoadMusic: (OnlineListInfo) -> Unit,
    onLoadPage: (OnlineListInfo, String) -> Unit,
    onSelectMusic: (OnlineMusicListResult, MusicItem) -> Unit,
    onPlayMusic: (MusicItem) -> Unit,
    onAddMusicToFavorites: (MusicItem) -> Unit,
    onDownloadMusic: (MusicItem) -> Unit,
    onAddResultToPlaylist: (OnlineMusicListResult) -> Unit,
    isContentNearBottom: Boolean,
    showDetailHeader: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val detailList = detailListId?.let { id -> state.lists.firstOrNull { it.id == id } }

    // long: 仅来源切换回调清空详情；播放器收起后重新组合时保留用户原先浏览的歌单。
    LaunchedEffect(detailListId, state.lists) {
        if (detailListId != null && detailList == null) {
            onDetailListIdChange(null)
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (detailList == null) {
            SongListBrowserPanel(
                supportedSources = state.supportedSources,
                supportedImportSources = state.supportedImportSources,
                source = state.source,
                lists = state.lists,
                selectedList = state.selectedList,
                isLoadingLists = state.isLoadingLists,
                importInput = state.importInput,
                importingPublicPlaylist = state.importingPublicPlaylist,
                onImportInputChange = onImportInputChange,
                onImportPublicPlaylist = onImportPublicPlaylist,
                onSourceChange = { value ->
                    onDetailListIdChange(null)
                    onSourceChange(value)
                },
                onLoadLists = onLoadLists,
                onOpenList = { item ->
                    onDetailListIdChange(item.id)
                    onSelectList(item)
                    onLoadMusic(item)
                },
            )
        } else {
            SongListDetailPanel(
                onAddMusicToPlaylist = onAddMusicToPlaylist,
                list = detailList,
                result = state.musicResult?.takeIf { it.info.id == detailList.id },
                isLoadingMusic = state.isLoadingMusic,
                musicError = state.musicError,
                canPlayMusic = canPlayMusic,
                onBack = { onDetailListIdChange(null) },
                onReload = { onLoadMusic(detailList) },
                onLoadPage = { page -> onLoadPage(detailList, page) },
                onSelectMusic = { result, music -> onSelectMusic(result, music) },
                onPlayMusic = onPlayMusic,
                onAddFavorite = onAddMusicToFavorites,
                onDownload = onDownloadMusic,
                onAddToPlaylist = onAddResultToPlaylist,
                downloadStates = state.downloadStates,
                playingMusicKeys = state.playingMusicKeys,
                favoriteMusicKeys = state.favoriteMusicKeys,
                isContentNearBottom = isContentNearBottom,
                showHeader = showDetailHeader,
            )
        }
    }
}

@Composable
fun MyPlaylistsPage(
    state: MyPlaylistsPageState,
    route: LibraryRoute,
    onRouteChange: (LibraryRoute) -> Unit,
    canPlayMusic: (MusicItem) -> Boolean,
    onOpenQueueItem: (Int) -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onOpenFavorite: (MusicItem) -> Unit,
    onPlayFavorite: (MusicItem) -> Unit,
    onRemoveFavorite: (MusicItem) -> Unit,
    onOpenDownloaded: (MusicItem) -> Unit,
    onPlayDownloaded: (MusicItem) -> Unit,
    onRemoveDownloaded: (MusicItem) -> Unit,
    onOpenRecent: (MusicItem) -> Unit,
    onPlayRecent: (MusicItem) -> Unit,
    onPlaylistNameChange: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onSelectPlaylist: (PlaylistSummary) -> Unit,
    onAddCurrentSongToPlaylist: (PlaylistSummary) -> Unit,
    onRenamePlaylist: (PlaylistSummary) -> Unit,
    onDeletePlaylist: (PlaylistSummary) -> Unit,
    onPlayPlaylist: () -> Unit,
    onOpenPlaylistMusic: (MusicItem) -> Unit,
    onPlayPlaylistMusic: (MusicItem) -> Unit,
    onMovePlaylistMusic: (MusicItem, Int) -> Unit,
    onRemovePlaylistMusic: (MusicItem) -> Unit,
    onOpenHistory: (PlayedMusicItem) -> Unit,
    onPlayHistory: (PlayedMusicItem) -> Unit,
    onSearchAgain: (SearchHistoryItem) -> Unit,
    showDetailHeader: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val selectedPlaylist = state.playlists.firstOrNull { it.id == state.selectedPlaylistId }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (route == LibraryRoute.HOME) {
            LibraryOverviewPanel(
                playlistCount = state.playlists.size,
                queueCount = state.queueState.items.size,
                favoriteCount = state.favoriteMusic.size,
                downloadedCount = state.downloadedMusic.size,
                recentCount = state.recentMusic.size,
                historyCount = state.recentPlayedMusic.size + state.recentSearchHistory.size,
                onOpenPlaylists = { onRouteChange(LibraryRoute.PLAYLISTS) },
                onOpenQueue = { onRouteChange(LibraryRoute.QUEUE) },
                onOpenFavorites = { onRouteChange(LibraryRoute.FAVORITES) },
                onOpenDownloads = { onRouteChange(LibraryRoute.DOWNLOADS) },
                onOpenRecent = { onRouteChange(LibraryRoute.RECENT) },
                onOpenHistory = { onRouteChange(LibraryRoute.HISTORY) },
            )
        } else {
            if (showDetailHeader) {
                LibraryDetailHeader(route = route, onBack = { onRouteChange(LibraryRoute.HOME) })
            }
            when (route) {
                LibraryRoute.PLAYLISTS -> PlaylistManagerPanel(
                    state = state,
                    selectedPlaylist = selectedPlaylist,
                    canPlayMusic = canPlayMusic,
                    onPlaylistNameChange = onPlaylistNameChange,
                    onCreatePlaylist = onCreatePlaylist,
                    onSelectPlaylist = onSelectPlaylist,
                    onAddCurrentSongToPlaylist = onAddCurrentSongToPlaylist,
                    onRenamePlaylist = onRenamePlaylist,
                    onDeletePlaylist = onDeletePlaylist,
                    onPlayPlaylist = onPlayPlaylist,
                    onOpenPlaylistMusic = onOpenPlaylistMusic,
                    onPlayPlaylistMusic = onPlayPlaylistMusic,
                    onMovePlaylistMusic = onMovePlaylistMusic,
                    onRemovePlaylistMusic = onRemovePlaylistMusic,
                )

                LibraryRoute.QUEUE -> QueuePanel(
                    queueState = state.queueState,
                    canPlayMusic = canPlayMusic,
                    onOpenQueueItem = onOpenQueueItem,
                    onPlayQueueItem = onPlayQueueItem,
                    onRemoveQueueItem = onRemoveQueueItem,
                    onClearQueue = onClearQueue,
                )

                LibraryRoute.FAVORITES -> CompactLibraryPanel(
                    title = "收藏",
                    emptyText = "还没有收藏歌曲",
                    tracks = state.favoriteMusic,
                    canPlayMusic = canPlayMusic,
                    primaryText = "播放",
                    secondaryText = "移除",
                    onOpenMusic = onOpenFavorite,
                    onPrimary = onPlayFavorite,
                    onSecondary = onRemoveFavorite,
                )

                LibraryRoute.DOWNLOADS -> CompactLibraryPanel(
                    title = "已下载",
                    emptyText = "还没有下载歌曲",
                    tracks = state.downloadedMusic,
                    canPlayMusic = canPlayMusic,
                    primaryText = "播放",
                    secondaryText = "移除",
                    onOpenMusic = onOpenDownloaded,
                    onPrimary = onPlayDownloaded,
                    onSecondary = onRemoveDownloaded,
                )

                LibraryRoute.RECENT -> CompactLibraryPanel(
                    title = "最近加入",
                    emptyText = "曲库里还没有歌曲",
                    tracks = state.recentMusic,
                    canPlayMusic = canPlayMusic,
                    primaryText = "播放",
                    secondaryText = null,
                    onOpenMusic = onOpenRecent,
                    onPrimary = onPlayRecent,
                    onSecondary = {},
                )

                LibraryRoute.HISTORY -> HistoryPanel(
                    recentPlayedMusic = state.recentPlayedMusic,
                    recentSearchHistory = state.recentSearchHistory,
                    canPlayMusic = canPlayMusic,
                    onOpenHistory = onOpenHistory,
                    onPlayHistory = onPlayHistory,
                    onSearchAgain = onSearchAgain,
                )

                LibraryRoute.HOME -> Unit
            }
        }
    }
}

@Composable
private fun LibraryOverviewPanel(playlistCount: Int, queueCount: Int, favoriteCount: Int, downloadedCount: Int,
    recentCount: Int, historyCount: Int, onOpenPlaylists: () -> Unit, onOpenQueue: () -> Unit,
    onOpenFavorites: () -> Unit, onOpenDownloads: () -> Unit, onOpenRecent: () -> Unit, onOpenHistory: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Surface(onClick = onOpenFavorites, color = MusicAppColors.PrimarySoft, shape = MusicAppShapes.Card) {
            Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Icon(Icons.Filled.Favorite, null, Modifier.size(46.dp), tint = PageAccent)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("我喜欢的音乐", color = PageInk, style = MaterialTheme.typography.titleLarge)
                    Text("$favoriteCount 首 · 每一次心动，都值得留住", color = PageMuted, style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = PageAccent)
            }
        }
        Text("你的音乐库", color = PageInk, style = MaterialTheme.typography.titleLarge)
        Column {
        LibraryRouteRow("我的歌单", "$playlistCount 个歌单", Icons.Filled.LibraryMusic, PageAccent, onOpenPlaylists)
        LibraryDivider()
        LibraryRouteRow("已下载", "$downloadedCount 首，可离线播放", Icons.Filled.FileDownload, PageInk, onOpenDownloads)
        LibraryDivider()
        LibraryRouteRow("最近播放", "$historyCount 条播放和搜索记录", Icons.Filled.History, PageInk, onOpenHistory)
        LibraryDivider()
        LibraryRouteRow("最近加入", "$recentCount 首曲库歌曲", Icons.Filled.LibraryMusic, PageInk, onOpenRecent)
        LibraryDivider()
        LibraryRouteRow("播放队列", "$queueCount 首待播放", Icons.AutoMirrored.Filled.QueueMusic, PageInk, onOpenQueue)
        }
    }
}

@Composable
private fun LibraryDetailHeader(
    route: LibraryRoute,
    onBack: () -> Unit,
) {
    AppBackToolbar(title = route.title, onBack = onBack)
}



@Composable
private fun LibraryRouteRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        contentColor = PageInk,
        shape = MusicAppShapes.CompactCard,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                color = accent.copy(alpha = if (accent == PageInk) 0.10f else 0.13f),
                contentColor = accent,
                shape = MusicAppShapes.Pill,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    color = PageInk,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = PageMuted,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = PageMuted.copy(alpha = 0.78f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LibraryDivider() {
    HorizontalDivider(
        color = PageLine,
        modifier = Modifier.padding(start = 56.dp),
    )
}

@Composable
fun PlaybackDetailPage(state: PlaybackDetailPageState, onPlayPause: () -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit, onSeekToPosition: (Long) -> Unit,
    onToggleFavorite: () -> Unit, onCyclePlayMode: () -> Unit, onOpenQueue: () -> Unit,
    onDownloadCurrent: () -> Unit, onToggleSleepTimer: () -> Unit, modifier: Modifier = Modifier) {
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val coverSize = minOf(maxWidth - 56.dp, (maxHeight * 0.43f).coerceAtLeast(168.dp), 340.dp)
        val bottomBreathingRoom = if (maxHeight >= 700.dp) 40.dp else 8.dp
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                    FilterChip(selected = !showLyrics, onClick = { showLyrics = false }, label = { Text("封面") })
                    FilterChip(selected = showLyrics, onClick = { showLyrics = true }, label = { Text("歌词") })
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    // long: 余下高度分给封面和曲目信息两组之间的留白，不拉散组内文字；短屏内容超高时仍可滚动。
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                            .heightIn(min = maxHeight).padding(horizontal = 28.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (showLyrics) {
                                LyricDisplayPanel(state, Modifier.fillMaxWidth().height(coverSize))
                            } else {
                                AlbumArtworkImage(state.displayArtworkPath, state.displayArtworkUrl, state.currentMusic?.name ?: "音流",
                                    Modifier.size(coverSize))
                            }
                        }
                        Column(Modifier.fillMaxWidth().padding(top = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(state.currentMusic?.name ?: "还没有正在播放的歌曲", color = PageInk,
                                        style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(state.currentMusic?.singers?.joinToString(" / ")?.ifBlank { "未知歌手" } ?: "搜索一首喜欢的歌，开始聆听",
                                        color = PageMuted, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = onToggleFavorite, enabled = state.currentMusic != null) {
                                    Icon(if (state.isCurrentFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        if (state.isCurrentFavorite) "取消收藏" else "收藏当前歌曲", tint = if (state.isCurrentFavorite) PageAccent else PageMuted)
                                }
                            }
                            if (!showLyrics && state.lyricPreview.isNotBlank() && state.lyricPreview != "暂无当前歌词") {
                                Text(state.lyricPreview, color = PageMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().clickable { showLyrics = true })
                            }
                            state.playbackResolveInfo?.takeIf(String::isNotBlank)?.let {
                                Text(it, color = PageMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, textAlign = TextAlign.Center)
                            }
                            BufferingStatusLine(state.playerState, state.playbackUiState, state.logText, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            // long: 整组控制适度离开屏幕底边，与歌曲信息均匀衔接；最底一排仍然只保留三项播放主控。
            Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 8.dp, bottom = bottomBreathingRoom),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    PlayerUtilityButton("切换播放模式：${state.queueState.playMode.shortLabel()}", state.queueState.playMode.icon(), onCyclePlayMode)
                    PlayerDownloadUtilityButton(state.currentDownloadState, state.currentMusic != null && state.currentDownloadState == TrackDownloadState.NONE, onDownloadCurrent)
                    PlayerUtilityButton("定时关闭：${state.sleepTimerText}", Icons.Filled.Schedule, onToggleSleepTimer, active = state.isSleepTimerActive)
                    PlayerUtilityButton("播放队列", Icons.AutoMirrored.Filled.QueueMusic, onOpenQueue)
                }
                PlayerSeekBar(state.playerState, state.playbackUiState is PlaybackUiState.ResolvingUrl, onSeekToPosition, Modifier.fillMaxWidth())
                PlaybackControlRow(state, onPlayPause, onPrevious, onNext, Modifier.fillMaxWidth())
            }
        }
    }
}



@Composable
private fun PlayerUtilityButton(
    contentDescription: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(48.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> PageMuted.copy(alpha = 0.40f)
                active -> PageAccent
                else -> PageInk
            },
            modifier = Modifier.size(if (active) 25.dp else 23.dp),
        )
    }
}

@Composable
private fun PlayerDownloadUtilityButton(
    state: TrackDownloadState,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = when (state) {
        TrackDownloadState.NONE -> "下载当前歌曲"
        TrackDownloadState.QUEUED -> "当前歌曲已加入下载队列"
        TrackDownloadState.DOWNLOADING -> "当前歌曲正在下载"
        TrackDownloadState.DOWNLOADED -> "当前歌曲已下载"
    }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(48.dp),
    ) {
        // long 2026-07-04 09:30:46: 下载按钮留在播放页工具行内，通过图标状态表达队列进度，避免新增文字挤压播放器控制区。
        when (state) {
            TrackDownloadState.DOWNLOADING -> CircularProgressIndicator(
                modifier = Modifier
                    .size(22.dp)
                    .semantics { contentDescription = description },
                color = PageAccent,
                strokeWidth = 2.dp,
            )
            TrackDownloadState.DOWNLOADED -> Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = description,
                tint = PageAccent,
                modifier = Modifier.size(24.dp),
            )
            TrackDownloadState.QUEUED,
            TrackDownloadState.NONE -> Icon(
                imageVector = Icons.Filled.FileDownload,
                contentDescription = description,
                tint = when {
                    state == TrackDownloadState.QUEUED -> PageAccent.copy(alpha = 0.78f)
                    !enabled -> PageMuted.copy(alpha = 0.40f)
                    else -> PageInk
                },
                modifier = Modifier.size(23.dp),
            )
        }
    }
}

@Composable
private fun CompactSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "歌曲、歌手、专辑",
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = PageInk,
            lineHeight = 18.sp,
        ),
        modifier = modifier.heightIn(min = 52.dp),
        decorationBox = { innerTextField ->
            Surface(
                color = MusicAppColors.SurfaceSoft,
                shape = MusicAppShapes.Pill,
                border = BorderStroke(1.dp, Color.Transparent),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 13.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isBlank()) {
                        Text(
                            text = placeholder,
                            color = PageMuted.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            }
        },
    )
}

@Composable
private fun CompactActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    loading: Boolean = false,
    icon: ImageVector? = null,
    contentDescription: String? = null,
) {
    Surface(
        modifier = modifier.clickable(enabled = enabled && !loading, onClick = onClick),
        color = when {
            loading -> PageAccent
            !enabled -> PageLine.copy(alpha = 0.32f)
            primary -> PageAccent
            else -> MusicAppColors.SurfaceSoft
        },
        contentColor = when {
            loading -> PageCream
            !enabled -> PageMuted.copy(alpha = 0.56f)
            primary -> PageCream
            else -> PageInk
        },
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, if (primary || loading) Color.Transparent else PageLine),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = PageCream,
                )
            } else if (icon == null) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp),
                    maxLines = 1,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription ?: text.takeIf { it.isNotBlank() },
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}



@Composable
private fun SearchResultsPanel(
    onAddMusicToPlaylist: (MusicItem) -> Unit,
    keyword: String,
    tracks: List<MusicItem>,
    total: Int,
    page: String,
    allPage: Int,
    isLoadingMore: Boolean,
    canPlayMusic: (MusicItem) -> Boolean,
    onSelectMusic: (MusicItem) -> Unit,
    onPlayMusic: (MusicItem) -> Unit,
    onAddFavorite: (MusicItem) -> Unit,
    onDownload: (MusicItem) -> Unit,
    onAddToPlaylist: () -> Unit,
    downloadStates: Map<String, TrackDownloadState>,
    playingMusicKeys: Set<String>,
    favoriteMusicKeys: Set<String>,
    onLoadMore: () -> Unit,
    isContentNearBottom: Boolean,
) {
    val currentPage = page.toIntOrNull() ?: 1
    SectionPanel(
        title = keyword.ifBlank { "搜索结果" },
        subtitle = if (tracks.isEmpty()) "没有找到匹配歌曲" else "已加载 ${tracks.size} / $total 首",
        action = {
            PlaylistHeaderActionButton(
                onClick = onAddToPlaylist,
                enabled = tracks.isNotEmpty(),
            )
        },
    ) {
        if (tracks.isEmpty() && !isLoadingMore) {
            EmptyText("暂无搜索结果，换个歌曲、歌手或专辑关键词再试。")
        } else {
            tracks.forEachIndexed { index, music ->
                TrackRow(
                        onAddToPlaylist = { onAddMusicToPlaylist(music) },
                    index = index + 1,
                    music = music,
                    canPlay = canPlayMusic(music),
                    onSelect = { onSelectMusic(music) },
                    onPlay = { onPlayMusic(music) },
                    onFavorite = { onAddFavorite(music) },
                    onDownload = { onDownload(music) },
                    downloadState = music.downloadStateFrom(downloadStates),
                    playing = music.matchesPlayingKeys(playingMusicKeys),
                    favorite = music.isFavoriteIn(favoriteMusicKeys),
                )
            }
        }
        if (isLoadingMore) {
            repeat(3) {
                SkeletonTrackRow()
            }
        }
        LoadMoreSearchFooter(
            currentPage = currentPage,
            allPage = allPage,
            isLoadingMore = isLoadingMore,
            onLoadMore = onLoadMore,
            isContentNearBottom = isContentNearBottom,
        )
    }
}

@Composable
private fun LoadMoreSearchFooter(
    currentPage: Int,
    allPage: Int,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit,
    isContentNearBottom: Boolean,
) {
    val maxPage = allPage.coerceAtLeast(1)
    val hasMore = currentPage < maxPage

    LaunchedEffect(isContentNearBottom, hasMore, isLoadingMore, currentPage, maxPage) {
        if (isContentNearBottom && hasMore && !isLoadingMore) {
            onLoadMore()
        }
    }

    Surface(
        onClick = onLoadMore,
        enabled = hasMore && !isLoadingMore,
        color = MusicAppColors.SurfaceSoft,
        contentColor = if (hasMore) PageMuted else PageMuted.copy(alpha = 0.72f),
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, Color.Transparent),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = when {
                isLoadingMore -> "正在加载更多..."
                hasMore -> "上拉加载更多"
                else -> "已加载全部"
            },
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(vertical = 7.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun SongListBrowserPanel(
    supportedSources: List<SourceId>,
    supportedImportSources: List<SourceId>,
    source: String,
    lists: List<OnlineListInfo>,
    selectedList: OnlineListInfo?,
    isLoadingLists: Boolean,
    importInput: String,
    importingPublicPlaylist: Boolean,
    onImportInputChange: (String) -> Unit,
    onImportPublicPlaylist: () -> Unit,
    onSourceChange: (String) -> Unit,
    onLoadLists: () -> Unit,
    onOpenList: (OnlineListInfo) -> Unit,
) {
    var importDialogOpen by remember { mutableStateOf(false) }

    LaunchedEffect(importingPublicPlaylist, importInput) {
        if (!importingPublicPlaylist && importInput.isBlank()) {
            importDialogOpen = false
        }
    }

    if (importDialogOpen) {
        PublicPlaylistImportDialog(
            supportedSources = supportedImportSources,
            importInput = importInput,
            importing = importingPublicPlaylist,
            onImportInputChange = onImportInputChange,
            onImportPublicPlaylist = onImportPublicPlaylist,
            onDismiss = { if (!importingPublicPlaylist) importDialogOpen = false },
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(OnlineSourcePanelSpacing),
    ) {
        OnlineSourceActionBar(
            supportedSources = supportedSources,
            source = source,
            onSourceChange = onSourceChange,
            actions = listOf(
                OnlineSourceBarAction(
                    text = "导入",
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    contentDescription = "导入公开歌单",
                    onClick = { importDialogOpen = true },
                ),
                OnlineSourceBarAction(
                    text = "刷新",
                    icon = Icons.Filled.Refresh,
                    contentDescription = "刷新歌单",
                    onClick = onLoadLists,
                ),
            ),
        )
        if (isLoadingLists && lists.isEmpty()) {
            SongListSkeleton(rows = 5)
        } else if (lists.isEmpty()) {
            EmptyState(
                title = "暂无可选歌单",
                message = "点刷新重新拉取 ${source.ifBlank { "默认" }} 内容来源歌单。",
                actionText = "刷新歌单",
                onAction = onLoadLists,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                lists.take(20).forEach { item ->
                    SongListCard(
                        item = item,
                        selected = item.id == selectedList?.id,
                        onSelect = { onOpenList(item) },
                    )
                }
            }
        }
    }
}



@Composable
private fun PublicPlaylistImportDialog(
    supportedSources: List<SourceId>,
    importInput: String,
    importing: Boolean,
    onImportInputChange: (String) -> Unit,
    onImportPublicPlaylist: () -> Unit,
    onDismiss: () -> Unit,
) {
    PromptDialogFrame(onDismiss = onDismiss) {
        Text(
            text = "公开歌单导入",
            color = PageInk,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = supportedSources.joinToString(" / ") { it.value.uppercase() }.ifBlank { "KW / TX / WY" },
            color = PageMuted,
            style = MaterialTheme.typography.labelMedium.copy(lineHeight = 16.sp),
        )
        CompactSearchField(
            value = importInput,
            onValueChange = onImportInputChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = "链接或 kw:/tx:/wy:ID",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !importing,
                modifier = Modifier.weight(1f),
                shape = MusicAppShapes.Pill,
            ) {
                Text("取消")
            }
            Button(
                onClick = onImportPublicPlaylist,
                enabled = importInput.isNotBlank() && !importing,
                modifier = Modifier.weight(1f),
                shape = MusicAppShapes.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = PageAccent, contentColor = PageCream),
            ) {
                Text(if (importing) "导入中" else "导入")
            }
        }
    }
}

@Composable
private fun PromptDialogFrame(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = PagePanel,
                contentColor = PageInk,
                shape = MusicAppShapes.Card,
                border = BorderStroke(1.dp, PageLine),
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun SongListDetailPanel(
    onAddMusicToPlaylist: (MusicItem) -> Unit,
    list: OnlineListInfo,
    result: OnlineMusicListResult?,
    isLoadingMusic: Boolean,
    musicError: String?,
    canPlayMusic: (MusicItem) -> Boolean,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onLoadPage: (String) -> Unit,
    onSelectMusic: (OnlineMusicListResult, MusicItem) -> Unit,
    onPlayMusic: (MusicItem) -> Unit,
    onAddFavorite: (MusicItem) -> Unit,
    onDownload: (MusicItem) -> Unit,
    onAddToPlaylist: (OnlineMusicListResult) -> Unit,
    downloadStates: Map<String, TrackDownloadState>,
    playingMusicKeys: Set<String>,
    favoriteMusicKeys: Set<String>,
    isContentNearBottom: Boolean,
    showHeader: Boolean = true,
) {
    if (showHeader) {
        AppBackToolbar(title = list.title, onBack = onBack)
    }

    Surface(
        color = PagePanel,
        contentColor = PageInk,
        shape = PageShape,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArtworkImage(
                localPath = "",
                remoteUrl = list.artworkUrl.orEmpty(),
                fallbackLabel = list.source.value,
                modifier = Modifier.size(48.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = result?.let { "已加载 ${it.list.size} / ${it.total} 首" }
                        ?: "${list.source.value.uppercase()} 在线歌单",
                    color = PageInk,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = list.description?.takeIf { it.isNotBlank() } ?: "上拉自动加载更多歌曲",
                    color = PageMuted,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CompactActionButton(
                text = "刷新",
                icon = Icons.Filled.Refresh,
                contentDescription = "刷新歌曲",
                onClick = onReload,
                modifier = Modifier.size(48.dp),
            )
        }
    }

    result?.let { loadedResult ->
        InlineTrackList(
                onAddMusicToPlaylist = onAddMusicToPlaylist,
            title = loadedResult.info.title,
            subtitle = "${loadedResult.list.size} / ${loadedResult.total} 首",
            emptyText = "还没有歌曲",
            tracks = loadedResult.list,
            isLoadingMore = isLoadingMusic,
            canPlayMusic = canPlayMusic,
            onSelectMusic = { music -> onSelectMusic(loadedResult, music) },
            onPlayMusic = onPlayMusic,
            onAddFavorite = onAddFavorite,
            onDownload = onDownload,
            onAddToPlaylist = { onAddToPlaylist(loadedResult) },
            downloadStates = downloadStates,
            playingMusicKeys = playingMusicKeys,
            favoriteMusicKeys = favoriteMusicKeys,
        )
        if (musicError != null) {
            // long: 分页失败保留已加载歌曲，暂停自动翻页，等用户重试缺失的一页。
            EmptyState(
                title = "歌曲加载失败", message = musicError, actionText = "重试",
                onAction = { onLoadPage((loadedResult.page + 1).toString()) },
            )
        } else {
            LoadMoreListFooter(
                result = loadedResult,
                isLoadingMore = isLoadingMusic,
                onLoadMore = { onLoadPage((loadedResult.page + 1).toString()) },
                isContentNearBottom = isContentNearBottom,
            )
        }
    } ?: if (isLoadingMusic) {
        TrackListLoadingCenter(
            title = list.title,
            subtitle = "正在加载歌曲",
        )
    } else {
        EmptyState(
            title = if (musicError != null) "歌曲加载失败" else "尚未加载歌曲",
            message = musicError ?: "点击下方按钮获取歌单歌曲。",
            actionText = if (musicError != null) "重试" else "加载歌曲",
            onAction = onReload,
        )
    }
}

@Composable
private fun OnlineListPanel(
    onAddMusicToPlaylist: (MusicItem) -> Unit,
    title: String,
    listLayout: OnlineListLayout,
    supportedSources: List<SourceId>,
    source: String,
    lists: List<OnlineListInfo>,
    selectedList: OnlineListInfo?,
    musicResult: OnlineMusicListResult?,
    page: String,
    isLoadingLists: Boolean,
    isLoadingMusic: Boolean,
    canPlayMusic: (MusicItem) -> Boolean,
    onSourceChange: (String) -> Unit,
    onLoadLists: () -> Unit,
    onSelectList: (OnlineListInfo) -> Unit,
    onLoadMusic: (OnlineListInfo) -> Unit,
    onLoadPage: (OnlineListInfo, String) -> Unit,
    onSelectMusic: (OnlineMusicListResult, MusicItem) -> Unit,
    onPlayMusic: (MusicItem) -> Unit,
    onAddFavorite: (MusicItem) -> Unit,
    onDownload: (MusicItem) -> Unit,
    onAddToPlaylist: (OnlineMusicListResult) -> Unit,
    downloadStates: Map<String, TrackDownloadState>,
    playingMusicKeys: Set<String>,
    favoriteMusicKeys: Set<String>,
    isContentNearBottom: Boolean,
    modifier: Modifier = Modifier,
    topBarActions: List<OnlineSourceBarAction> = emptyList(),
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(OnlineSourcePanelSpacing),
    ) {
        OnlineSourceActionBar(
            supportedSources = supportedSources,
            source = source,
            onSourceChange = onSourceChange,
            actions = topBarActions + OnlineSourceBarAction(
                text = "刷新",
                icon = Icons.Filled.Refresh,
                contentDescription = "刷新$title",
                onClick = onLoadLists,
            ),
        )
        if (isLoadingLists && lists.isEmpty()) {
            when (listLayout) {
                OnlineListLayout.RANKING_CHIPS -> RankingChipSkeleton()
                OnlineListLayout.SONG_LIST_CARDS -> SongListSkeleton(rows = 4)
            }
        } else if (lists.isEmpty()) {
            EmptyState(
                title = "暂无可选$title",
                message = "点刷新重新拉取 ${source.ifBlank { "默认" }} 内容来源列表。",
                actionText = "刷新列表",
                onAction = onLoadLists,
            )
        } else {
            when (listLayout) {
                OnlineListLayout.RANKING_CHIPS -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    lists.take(20).forEach { item ->
                        OnlineListCard(
                            item = item,
                            selected = item.id == selectedList?.id,
                            onSelect = {
                                onSelectList(item)
                                onLoadMusic(item)
                            },
                        )
                    }
                }

                OnlineListLayout.SONG_LIST_CARDS -> Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    lists.take(12).forEach { item ->
                        SongListCard(
                            item = item,
                            selected = item.id == selectedList?.id,
                            onSelect = {
                                onSelectList(item)
                                onLoadMusic(item)
                            },
                        )
                    }
                }
            }
        }
        val visibleResult = musicResult?.takeIf { it.info.id == selectedList?.id }
        if (isLoadingMusic && visibleResult == null && selectedList != null) {
            TrackListLoadingCenter(
                title = selectedList.title,
                subtitle = "正在加载歌曲",
            )
        }
        visibleResult?.let { result ->
            InlineTrackList(
                onAddMusicToPlaylist = onAddMusicToPlaylist,
                title = result.info.title,
                subtitle = "${result.list.size} / ${result.total} 首",
                emptyText = "还没有歌曲",
                tracks = result.list,
                isLoadingMore = isLoadingMusic,
                canPlayMusic = canPlayMusic,
                onSelectMusic = { music -> onSelectMusic(result, music) },
                onPlayMusic = onPlayMusic,
                onAddFavorite = onAddFavorite,
                onDownload = onDownload,
                onAddToPlaylist = { onAddToPlaylist(result) },
                downloadStates = downloadStates,
                playingMusicKeys = playingMusicKeys,
                favoriteMusicKeys = favoriteMusicKeys,
            )
            LoadMoreListFooter(
                result = result,
                isLoadingMore = isLoadingMusic,
                onLoadMore = { onLoadPage(result.info, (result.page + 1).toString()) },
                isContentNearBottom = isContentNearBottom,
            )
        }
    }
}

@Composable
private fun OnlineSourceActionBar(
    supportedSources: List<SourceId>,
    source: String,
    onSourceChange: (String) -> Unit,
    actions: List<OnlineSourceBarAction>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(OnlineSourceBarSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceSelectorRow(
            supportedSources = supportedSources,
            source = source,
            onSourceChange = onSourceChange,
            modifier = Modifier.weight(1f),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(OnlineSourceBarSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEach { action ->
                CompactActionButton(
                    text = action.text,
                    icon = action.icon,
                    contentDescription = action.contentDescription,
                    onClick = action.onClick,
                    enabled = action.enabled,
                    primary = action.primary,
                    modifier = Modifier.size(OnlineSourceBarButtonSize),
                )
            }
        }
    }
}

@Composable
private fun SourceSelectorRow(supportedSources: List<SourceId>, source: String,
    onSourceChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { open = true }, enabled = supportedSources.isNotEmpty()) {
            Text(musicSourceLabel(source), style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.padding(start = 6.dp).size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            supportedSources.forEach { item ->
                DropdownMenuItem(text = { Text(musicSourceLabel(item.value)) },
                    trailingIcon = { if (item.value.equals(source, true)) Icon(Icons.Filled.CheckCircle, null, tint = PageAccent) },
                    onClick = { open = false; onSourceChange(item.value) })
            }
        }
    }
}



@Composable
private fun LoadMoreListFooter(
    result: OnlineMusicListResult,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit,
    isContentNearBottom: Boolean,
) {
    val hasMore = result.page < result.allPage

    LaunchedEffect(isContentNearBottom, hasMore, isLoadingMore, result.info.id, result.page, result.allPage) {
        if (isContentNearBottom && hasMore && !isLoadingMore) {
            onLoadMore()
        }
    }

    Surface(
        onClick = onLoadMore,
        enabled = hasMore && !isLoadingMore,
        color = MusicAppColors.SurfaceSoft,
        contentColor = if (hasMore) PageMuted else PageMuted.copy(alpha = 0.72f),
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, Color.Transparent),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = when {
                isLoadingMore -> "正在加载更多..."
                hasMore -> "上拉加载更多"
                else -> "已加载全部"
            },
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(vertical = 7.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun InlineTrackList(
    onAddMusicToPlaylist: (MusicItem) -> Unit,
    title: String,
    subtitle: String,
    emptyText: String,
    tracks: List<MusicItem>,
    isLoadingMore: Boolean = false,
    canPlayMusic: (MusicItem) -> Boolean,
    onSelectMusic: (MusicItem) -> Unit,
    onPlayMusic: (MusicItem) -> Unit,
    onAddFavorite: (MusicItem) -> Unit,
    onDownload: (MusicItem) -> Unit,
    onAddToPlaylist: () -> Unit,
    downloadStates: Map<String, TrackDownloadState> = emptyMap(),
    playingMusicKeys: Set<String> = emptySet(),
    favoriteMusicKeys: Set<String> = emptySet(),
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "歌曲",
                color = PageInk,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$title / $subtitle",
                color = PageMuted,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            PlaylistHeaderActionButton(
                onClick = onAddToPlaylist,
                enabled = tracks.isNotEmpty(),
            )
        }
        if (tracks.isEmpty() && !isLoadingMore) {
            EmptyText(emptyText)
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                tracks.forEachIndexed { index, music ->
                    OnlineTrackRow(
                        onAddToPlaylist = { onAddMusicToPlaylist(music) },
                        index = index + 1,
                        music = music,
                        canPlay = canPlayMusic(music),
                        onSelect = { onSelectMusic(music) },
                        onPlay = { onPlayMusic(music) },
                        onFavorite = { onAddFavorite(music) },
                        onDownload = { onDownload(music) },
                        downloadState = music.downloadStateFrom(downloadStates),
                        playing = music.matchesPlayingKeys(playingMusicKeys),
                        favorite = music.isFavoriteIn(favoriteMusicKeys),
                    )
                    if (index != tracks.lastIndex) {
                        HorizontalDivider(color = PageLine, modifier = Modifier.padding(start = 48.dp))
                    }
                }
                if (isLoadingMore) {
                    if (tracks.isNotEmpty()) {
                        HorizontalDivider(color = PageLine, modifier = Modifier.padding(start = 48.dp))
                    }
                    repeat(3) { index ->
                        SkeletonTrackRow()
                        if (index != 2) {
                            HorizontalDivider(color = PageLine, modifier = Modifier.padding(start = 48.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    title: String,
    message: String,
    actionText: String,
    onAction: () -> Unit,
) {
    Surface(
        color = PagePanel,
        shape = PageShape,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = title, color = PageInk, style = MaterialTheme.typography.titleSmall)
            Text(text = message, color = PageMuted, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onAction, shape = PageShape) {
                Text(actionText)
            }
        }
    }
}

@Composable
private fun QueuePanel(
    queueState: PlaybackQueueState,
    canPlayMusic: (MusicItem) -> Boolean,
    onOpenQueueItem: (Int) -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearQueue: () -> Unit,
    previewLimit: Int? = null,
) {
    val visibleItems = previewLimit
        ?.let { limit -> queueState.items.take(limit.coerceAtLeast(0)) }
        ?: queueState.items
    Surface(
        color = PagePanel,
        shape = PageShape,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "播放队列",
                        color = PageInk,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${queueState.items.size} 首 / ${queueState.playMode.label}",
                        color = PageMuted,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                CompactActionButton(
                    text = "清空",
                    icon = Icons.Filled.Delete,
                    contentDescription = "清空队列",
                    onClick = onClearQueue,
                    enabled = queueState.items.isNotEmpty(),
                    modifier = Modifier.size(48.dp),
                )
            }
            if (queueState.items.isEmpty()) {
                EmptyText("队列为空")
            } else {
                Surface(
                    color = PagePanel,
                    shape = PageShape,

                ) {
                    Column {
                        visibleItems.forEachIndexed { index, music ->
                            QueueRow(
                                index = index,
                                music = music,
                                active = index == queueState.currentIndex,
                                canPlay = canPlayMusic(music),
                                onOpen = { onOpenQueueItem(index) },
                                onPlay = { onPlayQueueItem(index) },
                                onRemove = { onRemoveQueueItem(index) },
                            )
                            if (index != visibleItems.lastIndex) {
                                HorizontalDivider(color = PageLine)
                            }
                        }
                    }
                }
                if (visibleItems.size < queueState.items.size) {
                    Text(
                        text = "还有 ${queueState.items.size - visibleItems.size} 首在队列中",
                        color = PageMuted,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistManagerPanel(
    state: MyPlaylistsPageState,
    selectedPlaylist: PlaylistSummary?,
    canPlayMusic: (MusicItem) -> Boolean,
    onPlaylistNameChange: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onSelectPlaylist: (PlaylistSummary) -> Unit,
    onAddCurrentSongToPlaylist: (PlaylistSummary) -> Unit,
    onRenamePlaylist: (PlaylistSummary) -> Unit,
    onDeletePlaylist: (PlaylistSummary) -> Unit,
    onPlayPlaylist: () -> Unit,
    onOpenPlaylistMusic: (MusicItem) -> Unit,
    onPlayPlaylistMusic: (MusicItem) -> Unit,
    onMovePlaylistMusic: (MusicItem, Int) -> Unit,
    onRemovePlaylistMusic: (MusicItem) -> Unit,
) {
    var editorMode by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    editorMode?.let { mode ->
        AlertDialog(
            onDismissRequest = { editorMode = null },
            title = { Text(if (mode == "create") "新建歌单" else "重命名歌单") },
            text = {
                OutlinedTextField(value = state.playlistName, onValueChange = onPlaylistNameChange,
                    label = { Text("歌单名称") }, singleLine = true, shape = MusicAppShapes.CompactCard)
            },
            confirmButton = {
                TextButton(enabled = state.playlistName.isNotBlank(), onClick = {
                    if (mode == "create") onCreatePlaylist() else renameTarget?.let(onRenamePlaylist)
                    editorMode = null
                }) { Text(if (mode == "create") "创建" else "保存") }
            },
            dismissButton = { TextButton(onClick = { editorMode = null }) { Text("取消") } },
        )
    }
    Surface(
        color = PagePanel,
        shape = PageShape,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlaylistOverviewHeader(
                selectedPlaylist = selectedPlaylist,
                trackCount = state.selectedPlaylistMusic.size,
                playlistCount = state.playlists.size,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onPlaylistNameChange(""); editorMode = "create" }) {
                    Icon(Icons.Filled.Add, null, Modifier.size(20.dp))
                    Text("新建歌单", Modifier.padding(start = 6.dp))
                }
            }
            if (state.playlists.isEmpty()) {
                EmptyText("还没有播放列表")
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.playlists.forEach { playlist ->
                        PlaylistCard(
                            playlist = playlist,
                            selected = playlist.id == selectedPlaylist?.id,
                            trackCount = state.selectedPlaylistMusic.size.takeIf { playlist.id == selectedPlaylist?.id },
                            onSelect = { onSelectPlaylist(playlist) },
                        )
                    }
                }
            }
            selectedPlaylist?.let { playlist ->
                PlaylistActionBar(
                    playlist = playlist,
                    canPlay = state.selectedPlaylistMusic.firstOrNull()?.let(canPlayMusic) == true,
                    canAddCurrentSong = state.canAddCurrentSongToPlaylist,
                    canRename = playlist.type == "manual",
                    onPlayPlaylist = onPlayPlaylist,
                    onAddCurrentSongToPlaylist = { onAddCurrentSongToPlaylist(playlist) },
                    onRenamePlaylist = {
                        renameTarget = playlist
                        onPlaylistNameChange(playlist.name)
                        editorMode = "rename"
                    },
                    onDeletePlaylist = { onDeletePlaylist(playlist) },
                )
                HorizontalDivider(color = PageLine.copy(alpha = 0.72f))
                if (state.selectedPlaylistMusic.isEmpty()) {
                    EmptyText("这个播放列表还是空的")
                } else {
                    Surface(
                        color = PagePanel,
                        shape = PageShape,

                    ) {
                        Column {
                            state.selectedPlaylistMusic.forEachIndexed { index, music ->
                                PlaylistMusicRow(
                                    index = index + 1,
                                    music = music,
                                    canPlay = canPlayMusic(music),
                                    canMoveUp = index > 0,
                                    canMoveDown = index < state.selectedPlaylistMusic.lastIndex,
                                    onOpen = { onOpenPlaylistMusic(music) },
                                    onPlay = { onPlayPlaylistMusic(music) },
                                    onMoveUp = { onMovePlaylistMusic(music, -1) },
                                    onMoveDown = { onMovePlaylistMusic(music, 1) },
                                    onRemove = { onRemovePlaylistMusic(music) },
                                )
                                if (index != state.selectedPlaylistMusic.lastIndex) {
                                    HorizontalDivider(color = PageLine)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistOverviewHeader(selectedPlaylist: PlaylistSummary?, trackCount: Int, playlistCount: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(color = MusicAppColors.PrimarySoft, shape = MusicAppShapes.Card, modifier = Modifier.size(64.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.LibraryMusic, null, Modifier.size(30.dp), tint = PageAccent) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(selectedPlaylist?.name ?: "我的歌单", color = PageInk, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(selectedPlaylist?.let { "${it.type.toPlaylistTypeLabel()} · $trackCount 首歌曲" } ?: "$playlistCount 个歌单", color = PageMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}



@Composable
private fun PlaylistActionBar(playlist: PlaylistSummary, canPlay: Boolean, canAddCurrentSong: Boolean, canRename: Boolean,
    onPlayPlaylist: () -> Unit, onAddCurrentSongToPlaylist: () -> Unit, onRenamePlaylist: () -> Unit, onDeletePlaylist: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = onPlayPlaylist, enabled = canPlay, shape = MusicAppShapes.Pill, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.size(22.dp))
            Text("播放歌单", Modifier.padding(start = 8.dp))
        }
        Box {
            IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, "管理歌单", tint = PageInk) }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("加入当前歌曲") }, enabled = canAddCurrentSong, onClick = { expanded = false; onAddCurrentSongToPlaylist() })
                DropdownMenuItem(text = { Text("重命名歌单") }, enabled = canRename, onClick = { expanded = false; onRenamePlaylist() })
                DropdownMenuItem(text = { Text("删除歌单", color = MaterialTheme.colorScheme.error) }, enabled = playlist.type == "manual", onClick = { expanded = false; onDeletePlaylist() })
            }
        }
    }
}



@Composable
private fun CompactLibraryPanel(
    title: String,
    emptyText: String,
    tracks: List<MusicItem>,
    canPlayMusic: (MusicItem) -> Boolean,
    primaryText: String,
    secondaryText: String?,
    onOpenMusic: (MusicItem) -> Unit,
    onPrimary: (MusicItem) -> Unit,
    onSecondary: (MusicItem) -> Unit,
) {
    Surface(
        color = PagePanel,
        shape = PageShape,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = PageInk,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${tracks.size} 首",
                    color = PageMuted,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (tracks.isEmpty()) {
                EmptyText(emptyText)
            } else {
                Surface(
                    color = PagePanel,
                    shape = PageShape,

                ) {
                    Column {
                        tracks.forEachIndexed { index, music ->
                            CompactTrackRow(
                                index = index + 1,
                                music = music,
                                canPlay = canPlayMusic(music),
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                onOpen = { onOpenMusic(music) },
                                onPrimary = { onPrimary(music) },
                                onSecondary = { onSecondary(music) },
                            )
                            if (index != tracks.lastIndex) {
                                HorizontalDivider(color = PageLine)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryPanel(
    recentPlayedMusic: List<PlayedMusicItem>,
    recentSearchHistory: List<SearchHistoryItem>,
    canPlayMusic: (MusicItem) -> Boolean,
    onOpenHistory: (PlayedMusicItem) -> Unit,
    onPlayHistory: (PlayedMusicItem) -> Unit,
    onSearchAgain: (SearchHistoryItem) -> Unit,
) {
    Surface(
        color = PagePanel,
        shape = PageShape,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "历史",
                    color = PageInk,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${recentPlayedMusic.size} 播放 / ${recentSearchHistory.size} 搜索",
                    color = PageMuted,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (recentPlayedMusic.isNotEmpty()) {
                Surface(
                    color = PagePanel,
                    shape = PageShape,

                ) {
                    Column {
                        recentPlayedMusic.forEachIndexed { index, entry ->
                            CompactTrackRow(
                                index = 0,
                                music = entry.music,
                                canPlay = canPlayMusic(entry.music),
                                primaryText = "播放",
                                secondaryText = null,
                                onOpen = { onOpenHistory(entry) },
                                onPrimary = { onPlayHistory(entry) },
                                onSecondary = {},
                            )
                            if (index != recentPlayedMusic.lastIndex) {
                                HorizontalDivider(color = PageLine)
                            }
                        }
                    }
                }
            }
            if (recentPlayedMusic.isEmpty()) EmptyText("还没有播放历史")
            recentSearchHistory.take(6).forEach { entry ->
                Surface(
                    color = MusicAppColors.SurfaceSoft,
                    shape = MusicAppShapes.CompactCard,
                    border = BorderStroke(1.dp, Color.Transparent),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = entry.keyword, color = PageInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(text = "${entry.source?.value ?: "all"} / ${entry.resultCount} 个结果", color = PageMuted, style = MaterialTheme.typography.bodySmall)
                        }
                        CompactActionButton(
                            text = "再搜",
                            onClick = { onSearchAgain(entry) },
                            primary = true,
                            modifier = Modifier.size(width = 50.dp, height = 32.dp),
                        )
                    }
                }
            }
        }
    }
}





@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun PlayerSeekBar(playerState: PlayerState, isResolving: Boolean,
    onSeekToPosition: (Long) -> Unit, modifier: Modifier = Modifier) {
    val duration = if (isResolving) 0L else playerState.durationMs?.coerceAtLeast(0L) ?: 0L
    var dragging by remember { mutableStateOf<Float?>(null) }
    val progress = dragging ?: if (duration > 0) playerState.progressFraction() else 0f
    Column(modifier) {
        Slider(value = progress.coerceIn(0f, 1f), onValueChange = { dragging = it }, enabled = duration > 0,
            onValueChangeFinished = { dragging?.let { onSeekToPosition((duration * it).toLong()) }; dragging = null },
            modifier = Modifier.fillMaxWidth(),
            thumb = { Box(Modifier.size(12.dp).clip(MusicAppShapes.Pill).background(if (duration > 0) PageAccent else PageMuted)) },
            track = {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(MusicAppShapes.Pill).background(PageLine)) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(PageAccent))
                }
            })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text((if (dragging != null) (duration * progress).toLong() else if (isResolving) 0L else playerState.currentPositionMs).toClockText(), color = PageMuted, style = MaterialTheme.typography.labelSmall)
            Text(if (duration > 0) duration.toClockText() else "--:--", color = PageMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BufferingStatusLine(
    playerState: PlayerState,
    playbackUiState: PlaybackUiState,
    logText: String,
    modifier: Modifier = Modifier,
) {
    val text = when {
        playbackUiState is PlaybackUiState.ResolvingUrl -> "正在解析 ${playbackUiState.request.music.name}..."
        playbackUiState is PlaybackUiState.Error -> playbackUiState.message
            .takeIf { it.isNotBlank() }
            ?.let { "解析失败：$it" }
            .orEmpty()
        !playerState.playbackErrorMessage.isNullOrBlank() -> "播放失败：${playerState.playbackErrorMessage}"
        playerState.isBuffering -> "缓冲中..."
        playerState.message == "Preparing" || playerState.message == "Connecting player service" -> "正在准备播放..."
        logText.isPlaybackDetailErrorText() -> logText
        else -> ""
    }
    Box(
        modifier = modifier.heightIn(min = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = PageMuted.copy(alpha = if (text.isBlank()) 0f else 1f),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun String.isPlaybackDetailErrorText(): Boolean {
    return startsWith("播放失败") ||
        startsWith("解析失败") ||
        startsWith("刷新音频地址失败") ||
        startsWith("直链播放失败") ||
        startsWith("自动播放下一首失败") ||
        startsWith("播放上一首失败") ||
        startsWith("播放下一首失败") ||
        startsWith("队列歌曲播放失败")
}



@Composable
private fun PlaybackControlRow(
    state: PlaybackDetailPageState,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerRoundButton(
            icon = Icons.Filled.SkipPrevious,
            contentDescription = "上一曲",
            onClick = onPrevious,
            enabled = state.queueState.hasPrevious,
        )
        PlayerRoundButton(
            icon = if (state.playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (state.playerState.isPlaying) "暂停" else "播放",
            onClick = onPlayPause,
            primary = true,
            loading = state.playerState.isPlaybackLoading || state.playbackUiState is PlaybackUiState.ResolvingUrl,
            modifier = Modifier.size(76.dp),
        )
        PlayerRoundButton(
            icon = Icons.Filled.SkipNext,
            contentDescription = "下一曲",
            onClick = onNext,
            enabled = state.queueState.hasNext,
        )
    }
}

@Composable
private fun PlayerRoundButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit,
    modifier: Modifier = Modifier.size(60.dp), enabled: Boolean = true, primary: Boolean = false, loading: Boolean = false) {
    Surface(onClick = onClick, enabled = enabled, modifier = modifier,
        color = if (primary) PageInk else Color.Transparent,
        contentColor = if (primary) PagePanel else if (enabled) PageInk else PageMuted.copy(alpha = 0.38f),
        shape = MusicAppShapes.Pill) {
        Box(contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator(Modifier.size(28.dp).semantics { this.contentDescription = contentDescription }, color = PagePanel, strokeWidth = 2.dp)
            else Icon(icon, contentDescription, Modifier.size(if (primary) 38.dp else 32.dp))
        }
    }
}

@Composable
private fun LyricDisplayPanel(
    state: PlaybackDetailPageState,
    modifier: Modifier = Modifier,
) {
    val lyricRows = remember(state.lyricText, state.playerState.currentPositionMs) {
        state.lyricText.displayLyricRows(state.playerState.currentPositionMs)
    }
    LyricWindow(
        currentText = state.lyricPreview.ifBlank { "暂无当前歌词" },
        rows = lyricRows,
        modifier = modifier,
    )
}

@Composable
private fun LyricWindow(
    currentText: String,
    rows: List<LyricDisplayRow>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 2.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (rows.isEmpty()) {
            Text(
                text = currentText,
                color = PageInk,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            rows.forEach { row ->
                Text(
                    text = row.text,
                    color = if (row.active) PageInk else PageMuted,
                    style = if (row.active) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SectionPanel(title: String, subtitle: String, modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = PageInk, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) Text(subtitle, color = PageMuted, style = MaterialTheme.typography.bodySmall)
            }
            action?.invoke()
        }
        content()
    }
}

@Composable
private fun PlaylistHeaderActionButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(30.dp)
            .clickable(enabled = enabled, onClick = onClick),
        color = if (enabled) MusicAppColors.PrimarySoft else PageLine.copy(alpha = 0.32f),
        contentColor = if (enabled) PageAccent else PageMuted.copy(alpha = 0.56f),
        shape = MusicAppShapes.Pill,
        border = BorderStroke(1.dp, if (enabled) PageAccent.copy(alpha = 0.16f) else Color.Transparent),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = "加入播放列表",
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "加入列表",
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TrackListSkeleton(
    title: String,
    rows: Int,
) {
    Surface(
        color = PagePanel,
        shape = PageShape,
        border = BorderStroke(1.dp, PageLine),
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 1.8.dp,
                    color = PageAccent,
                )
                Text(
                    text = "正在加载",
                    color = PageInk,
                    style = MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp),
                    maxLines = 1,
                )
            }
            Text(
                text = title,
                color = PageMuted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            repeat(rows.coerceAtLeast(1)) {
                SkeletonTrackRow()
            }
        }
    }
}

@Composable
private fun TrackListLoadingCenter(
    title: String,
    subtitle: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "歌曲",
                color = PageInk,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = title,
                color = PageMuted,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            PlaylistHeaderActionButton(
                onClick = {},
                enabled = false,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.4.dp,
                    color = PageAccent,
                )
                Text(
                    text = subtitle,
                    color = PageInk,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
                Text(
                    text = "内容加载完成后会自动显示在这里",
                    color = PageMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RankingChipSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(6) {
            Surface(
                color = MusicAppColors.SurfaceSoft,
                shape = MusicAppShapes.CompactCard,
                modifier = Modifier.size(width = 88.dp, height = 46.dp),
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    SkeletonBar(width = 24.dp, height = 8.dp)
                    SkeletonBar(width = 58.dp, height = 10.dp)
                }
            }
        }
    }
}

@Composable
private fun SongListSkeleton(rows: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(rows.coerceAtLeast(1)) {
            Surface(
                color = PagePanel,
                shape = PageShape,
                border = BorderStroke(1.dp, PageLine),
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkeletonBar(width = 48.dp, height = 48.dp, shape = MusicAppShapes.CompactCard)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        SkeletonBar(width = 160.dp, height = 13.dp)
                        SkeletonBar(width = 220.dp, height = 10.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkeletonTrackRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkeletonBar(width = 26.dp, height = 20.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            SkeletonBar(width = 180.dp, height = 12.dp)
            SkeletonBar(width = 120.dp, height = 9.dp)
        }
        SkeletonBar(width = 30.dp, height = 30.dp, shape = MusicAppShapes.Pill)
        SkeletonBar(width = 32.dp, height = 32.dp, shape = MusicAppShapes.Pill)
    }
}

@Composable
private fun SkeletonBar(
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    shape: Shape = MusicAppShapes.Pill,
) {
    val brush = Brush.horizontalGradient(
        listOf(
            PageLine.copy(alpha = 0.42f),
            MusicAppColors.SurfaceSoft.copy(alpha = 0.95f),
            PageLine.copy(alpha = 0.54f),
        ),
    )
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(shape)
            .background(brush),
    )
}

@Composable
private fun TrackRow(onAddToPlaylist: () -> Unit, index: Int, music: MusicItem, canPlay: Boolean, onSelect: () -> Unit,
    onPlay: () -> Unit, onFavorite: () -> Unit, onDownload: () -> Unit,
    downloadState: TrackDownloadState = TrackDownloadState.NONE, playing: Boolean = false, favorite: Boolean = false) {
    MusicTrackRow(music, onSelect, onPlay, onFavorite, onDownload, canPlay, favorite, playing, downloadState, onAddToPlaylist)
}

@Composable
private fun OnlineTrackRow(onAddToPlaylist: () -> Unit, index: Int, music: MusicItem, canPlay: Boolean, onSelect: () -> Unit,
    onPlay: () -> Unit, onFavorite: () -> Unit, onDownload: () -> Unit,
    downloadState: TrackDownloadState = TrackDownloadState.NONE, playing: Boolean = false, favorite: Boolean = false) {
    MusicTrackRow(music, onSelect, onPlay, onFavorite, onDownload, canPlay, favorite, playing, downloadState, onAddToPlaylist)
}







@Composable
private fun LibraryTrackMeta(
    index: Int,
    music: MusicItem,
    modifier: Modifier = Modifier,
) {
    val indexPrefix = index.takeIf { it > 0 }?.let { "$it. " }.orEmpty()
    val detailText = listOfNotNull(
        "${music.artistText()} · ${musicSourceLabel(music.source.value)}",
        music.downloadDisplayText(),
    ).joinToString(" · ")
    Column(modifier = modifier) {
        Text(
            text = music.name,
            color = PageInk,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = detailText,
            color = PageMuted,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QueueRow(
    index: Int,
    music: MusicItem,
    active: Boolean,
    canPlay: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable(onClick = onOpen),
        color = if (active) PageAccent.copy(alpha = 0.12f) else Color.Transparent,
        shape = PageShape,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArtworkImage("", music.artworkUrl.orEmpty(), music.name, Modifier.size(52.dp))
            LibraryTrackMeta(index = index + 1, music = music, modifier = Modifier.weight(1f))
            CompactActionButton(
                text = "移除",
                icon = Icons.Filled.Delete,
                contentDescription = "移除",
                onClick = onRemove,
                modifier = Modifier.size(48.dp),
            )
            CompactActionButton(
                text = if (active) "当前" else "播放",
                icon = Icons.Filled.PlayArrow,
                contentDescription = if (active) "播放当前歌曲" else "播放",
                onClick = onPlay,
                enabled = canPlay,
                primary = true,
                modifier = Modifier.size(48.dp),
            )
        }
    }
}

@Composable
private fun PlaylistMusicRow(index: Int, music: MusicItem, canPlay: Boolean, canMoveUp: Boolean, canMoveDown: Boolean,
    onOpen: () -> Unit, onPlay: () -> Unit, onMoveUp: () -> Unit, onMoveDown: () -> Unit, onRemove: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AlbumArtworkImage("", music.artworkUrl.orEmpty(), music.name, Modifier.size(52.dp))
        LibraryTrackMeta(0, music, Modifier.weight(1f))
        Box {
            IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, "歌单歌曲操作", tint = PageMuted) }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("立即播放") }, enabled = canPlay, onClick = { expanded = false; onPlay() })
                DropdownMenuItem(text = { Text("上移") }, enabled = canMoveUp, onClick = { expanded = false; onMoveUp() })
                DropdownMenuItem(text = { Text("下移") }, enabled = canMoveDown, onClick = { expanded = false; onMoveDown() })
                DropdownMenuItem(text = { Text("从歌单移除") }, onClick = { expanded = false; onRemove() })
            }
        }
    }
}

@Composable
private fun CompactTrackRow(
    index: Int,
    music: MusicItem,
    canPlay: Boolean,
    primaryText: String,
    secondaryText: String?,
    onOpen: () -> Unit,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable(onClick = onOpen),
        color = Color.Transparent,
        shape = PageShape,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArtworkImage("", music.artworkUrl.orEmpty(), music.name, Modifier.size(52.dp))
            LibraryTrackMeta(index = index, music = music, modifier = Modifier.weight(1f))
            secondaryText?.let {
                CompactActionButton(
                    text = it,
                    icon = Icons.Filled.Delete,
                    contentDescription = it,
                    onClick = onSecondary,
                    modifier = Modifier.size(48.dp),
                )
            }
            CompactActionButton(
                text = primaryText,
                icon = Icons.Filled.PlayArrow,
                contentDescription = primaryText,
                onClick = onPrimary,
                enabled = canPlay,
                primary = true,
                modifier = Modifier.size(48.dp),
            )
        }
    }
}

@Composable
private fun OnlineListCard(item: OnlineListInfo, selected: Boolean, onSelect: () -> Unit) {
    Surface(onClick = onSelect, color = if (selected) MusicAppColors.PrimarySoft else MusicAppColors.SurfaceSoft,
        shape = MusicAppShapes.Card, modifier = Modifier.width(156.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Icon(Icons.Filled.LibraryMusic, null, Modifier.size(28.dp), tint = if (selected) PageAccent else PageMuted)
            Text(item.title, color = if (selected) PageAccent else PageInk, style = MaterialTheme.typography.titleMedium,
                maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (selected) "正在浏览" else musicSourceLabel(item.source.value), color = PageMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SongListCard(item: OnlineListInfo, selected: Boolean, onSelect: () -> Unit) {
    Surface(onClick = onSelect, color = if (selected) MusicAppColors.PrimarySoft else Color.Transparent,
        shape = MusicAppShapes.Card, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumArtworkImage("", item.artworkUrl.orEmpty(), item.title, Modifier.size(88.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(item.title, color = PageInk, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.description?.takeIf { it.isNotBlank() } ?: musicSourceLabel(item.source.value),
                    color = PageMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = PageMuted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun PlaylistCard(playlist: PlaylistSummary, selected: Boolean, trackCount: Int?, onSelect: () -> Unit) {
    FilterChip(selected = selected, onClick = onSelect, label = { Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis) })
}





@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun PlaybackQueueDialog(queueState: PlaybackQueueState, canPlayMusic: (MusicItem) -> Boolean, onDismiss: () -> Unit,
    onPlayQueueItem: (Int) -> Unit, onRemoveQueueItem: (Int) -> Unit, onClearQueue: () -> Unit, modifier: Modifier = Modifier) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PagePanel, modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("播放队列", color = PageInk, style = MaterialTheme.typography.headlineSmall)
                    Text("${queueState.items.size} 首 · ${queueState.playMode.label}", color = PageMuted, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onClearQueue, enabled = queueState.items.isNotEmpty()) { Icon(Icons.Filled.Delete, "清空队列", tint = PageMuted) }
            }
            if (queueState.items.isEmpty()) EmptyText("队列还是空的，选一首歌开始聆听。")
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                itemsIndexed(queueState.items) { index, music ->
                    QueueDialogRow(index, music, index == queueState.currentIndex, canPlayMusic(music),
                        { onPlayQueueItem(index) }, { onRemoveQueueItem(index) })
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QueueDialogRow(index: Int, music: MusicItem, active: Boolean, canPlay: Boolean, onPlay: () -> Unit, onRemove: () -> Unit) {
    Surface(onClick = onPlay, enabled = canPlay, color = if (active) MusicAppColors.PrimarySoft else Color.Transparent, shape = PageShape) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AlbumArtworkImage("", music.artworkUrl.orEmpty(), music.name, Modifier.size(48.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(music.name, color = if (active) PageAccent else PageInk, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(music.artistText(), color = PageMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (active) Icon(Icons.Filled.GraphicEq, "当前歌曲", Modifier.size(20.dp), tint = PageAccent)
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, "从队列移除", Modifier.size(20.dp), tint = PageMuted) }
        }
    }
}



private fun PlayMode.shortLabel(): String {
    return when (this) {
        PlayMode.SEQUENCE -> "顺序"
        PlayMode.REPEAT_ALL -> "循环"
        PlayMode.REPEAT_ONE -> "单曲"
        PlayMode.SHUFFLE -> "随机"
    }
}

private fun PlayMode.icon(): ImageVector {
    return when (this) {
        PlayMode.SHUFFLE -> Icons.Filled.Shuffle
        PlayMode.REPEAT_ONE -> Icons.Filled.RepeatOne
        else -> Icons.Filled.Repeat
    }
}

@Composable
private fun EmptyText(text: String) {
    Surface(
        color = MusicAppColors.SurfaceSoft,
        shape = MusicAppShapes.CompactCard,
        border = BorderStroke(1.dp, Color.Transparent),
    ) {
        Text(
            text = text,
            color = PageMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
        )
    }
}

private fun MusicItem.artistText(): String {
    return singers.joinToString(" / ").ifBlank { "未知歌手" }
}



private fun MusicItem.downloadStateFrom(states: Map<String, TrackDownloadState>): TrackDownloadState {
    return downloadStateKeys()
        .firstNotNullOfOrNull(states::get)
        ?: TrackDownloadState.NONE
}

fun MusicItem.matchesPlayingKeys(keys: Set<String>): Boolean {
    return playbackIdentityKey() in keys || downloadStateKeys().any { it in keys }
}

private fun MusicItem.isFavoriteIn(keys: Set<String>): Boolean {
    return playbackIdentityKey() in keys
}

fun MusicItem.downloadStateKeys(): Set<String> {
    val sourceValue = sourceExtra["downloadSource"]?.takeIf { it.isNotBlank() } ?: source.value
    val idValue = sourceExtra["downloadMusicId"]?.takeIf { it.isNotBlank() } ?: id
    return buildSet {
        add("$sourceValue:$idValue")
        sourceExtra["songmid"]?.takeIf { it.isNotBlank() }?.let { add("$sourceValue:$it") }
        sourceExtra["hash"]?.takeIf { it.isNotBlank() }?.let { add("$sourceValue:$it") }
        sourceExtra["songId"]?.takeIf { it.isNotBlank() }?.let { add("$sourceValue:$it") }
        sourceExtra["uri"]?.takeIf { it.isNotBlank() }?.let { add("local:$it") }
    }
}

private fun String.toPlaylistTypeLabel(): String {
    return when (this) {
        "manual" -> "自建"
        "favorite" -> "收藏"
        "download" -> "下载"
        else -> "歌单"
    }
}

private data class LyricDisplayRow(
    val text: String,
    val active: Boolean,
)

private fun String.displayLyricRows(positionMs: Long): List<LyricDisplayRow> {
    if (isBlank()) return emptyList()
    val lines = LrcParser.parse(this).lines
    if (lines.isEmpty()) return emptyList()

    val activeIndex = lines
        .indexOfLast { it.timeMs <= positionMs }
        .takeIf { it >= 0 }
        ?: 0
    val maxVisibleRows = 9
    val initialStart = (activeIndex - maxVisibleRows / 2).coerceAtLeast(0)
    val endExclusive = (initialStart + maxVisibleRows).coerceAtMost(lines.size)
    val start = (endExclusive - maxVisibleRows).coerceAtLeast(0)

    return lines.subList(start, endExclusive).mapIndexed { offset, line ->
        LyricDisplayRow(
            text = line.text,
            active = start + offset == activeIndex,
        )
    }
}

private fun PlayerState.progressFraction(): Float {
    val duration = durationMs ?: return if (isPlaying) 0.16f else 0f
    if (duration <= 0L) return 0f
    return (currentPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
}

private fun Long.toClockText(): String {
    val totalSeconds = (this / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
