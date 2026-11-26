package com.lonnnnnng.musicplayer.persistence

import androidx.room.withTransaction
import com.lonnnnnng.musicplayer.model.ArtworkInfo
import com.lonnnnnng.musicplayer.model.AudioCacheInfo
import com.lonnnnnng.musicplayer.model.LyricInfo
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.PlaybackPositionInfo
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.db.AppDatabase
import com.lonnnnnng.musicplayer.persistence.db.ArtworkCacheEntity
import com.lonnnnnng.musicplayer.persistence.db.AudioCacheEntity
import com.lonnnnnng.musicplayer.persistence.db.LyricCacheEntity
import com.lonnnnnng.musicplayer.persistence.db.MusicEntity
import com.lonnnnnng.musicplayer.persistence.db.MusicUrlCacheEntity
import com.lonnnnnng.musicplayer.persistence.db.PlayHistoryEntity
import com.lonnnnnng.musicplayer.persistence.db.PlaybackPositionEntity
import com.lonnnnnng.musicplayer.persistence.db.PlaylistEntity
import com.lonnnnnng.musicplayer.persistence.db.PlaylistMusicEntity
import com.lonnnnnng.musicplayer.persistence.db.SearchHistoryEntity
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MusicLibraryRepository(
    private val database: AppDatabase,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    fun observePlaylists(): Flow<List<PlaylistSummary>> {
        return database.playlistDao().observePlaylists().map { playlists ->
            playlists.map { it.toPlaylistSummary() }
        }
    }

    fun observeRecentMusic(limit: Int = 50): Flow<List<MusicItem>> {
        return database.musicDao().observeRecentMusic(limit).map { entities ->
            entities.map { it.toMusicItem() }
        }
    }

    fun observeRecentPlayedMusic(limit: Int = 50): Flow<List<PlayedMusicItem>> {
        return database.historyDao().observeRecentPlayedMusic(limit).map { history ->
            history.map {
                PlayedMusicItem(
                    music = it.music.toMusicItem(),
                    quality = it.history.quality,
                    playedAt = it.history.playedAt,
                )
            }
        }
    }

    fun observeRecentSearchHistory(limit: Int = 20): Flow<List<SearchHistoryItem>> {
        return database.historyDao().observeRecentSearchHistory(limit).map { history ->
            history.map { it.toSearchHistoryItem() }
        }
    }

    fun observePlaylistMusic(playlistId: String): Flow<List<MusicItem>> {
        return database.playlistDao().observePlaylistMusic(playlistId).map { entities ->
            entities.map { it.toMusicItem() }
        }
    }

    suspend fun ensurePlaylist(
        playlistId: String,
        name: String,
        type: String = "manual",
    ): String {
        require(playlistId.isNotBlank()) { "Playlist id is required" }
        require(name.isNotBlank()) { "Playlist name is required" }

        val now = nowProvider()
        val existing = database.playlistDao().getPlaylist(playlistId)
        database.playlistDao().upsertPlaylist(
            existing?.copy(
                name = name,
                type = type,
                updatedAt = now,
            ) ?: PlaylistEntity(
                id = playlistId,
                name = name,
                type = type,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return playlistId
    }

    suspend fun upsertMusic(music: MusicItem) {
        database.musicDao().upsertMusic(music.toEntity(updatedAt = nowProvider()))
    }

    suspend fun upsertMusic(music: List<MusicItem>) {
        if (music.isEmpty()) return
        val now = nowProvider()
        database.musicDao().upsertMusic(music.map { it.toEntity(updatedAt = now) })
    }

    suspend fun recordSearch(
        keyword: String,
        source: SourceId?,
        resultCount: Int,
        results: List<MusicItem> = emptyList(),
    ) {
        val now = nowProvider()
        database.withTransaction {
            if (results.isNotEmpty()) {
                database.musicDao().upsertMusic(results.map { it.toEntity(updatedAt = now) })
            }
            database.historyDao().insertSearchHistory(
                SearchHistoryEntity(
                    keyword = keyword,
                    source = source?.value,
                    resultCount = resultCount,
                    searchedAt = now,
                ),
            )
        }
    }

    suspend fun recordPlay(music: MusicItem, quality: Quality?) {
        val now = nowProvider()
        database.withTransaction {
            database.musicDao().upsertMusic(music.toEntity(updatedAt = now))
            database.historyDao().insertPlayHistory(
                PlayHistoryEntity(
                    musicKey = music.musicKey,
                    quality = quality,
                    playedAt = now,
                ),
            )
        }
    }

    suspend fun savePlaybackPosition(
        music: MusicItem,
        positionMs: Long,
        durationMs: Long?,
    ) {
        val now = nowProvider()
        database.withTransaction {
            database.musicDao().upsertMusic(music.toEntity(updatedAt = now))
            database.playbackPositionDao().upsertPosition(
                PlaybackPositionEntity(
                    musicKey = music.musicKey,
                    positionMs = positionMs.coerceAtLeast(0),
                    durationMs = durationMs?.takeIf { it > 0 },
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun getPlaybackPosition(music: MusicItem): PlaybackPositionInfo? {
        return database.playbackPositionDao()
            .getPosition(music.musicKey)
            ?.toPlaybackPositionInfo()
    }

    suspend fun deletePlaybackPosition(music: MusicItem): Int {
        return database.playbackPositionDao().deletePosition(music.musicKey)
    }

    suspend fun createPlaylist(
        name: String,
        type: String = "manual",
    ): String {
        require(name.isNotBlank()) { "Playlist name is required" }
        val now = nowProvider()
        val id = UUID.randomUUID().toString()
        database.playlistDao().upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = name,
                type = type,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    suspend fun createPlaylistWithMusic(name: String, music: MusicItem): String {
        // long: 新建并加入作为一次保存，歌曲写入失败或取消时回滚空歌单，重试不会留下重复列表。
        return database.withTransaction {
            val id = createPlaylist(name)
            addToPlaylist(id, music)
            id
        }
    }

    suspend fun renamePlaylist(
        playlistId: String,
        name: String,
        allowSystemPlaylist: Boolean = false,
    ): Boolean {
        require(playlistId.isNotBlank()) { "Playlist id is required" }
        require(name.isNotBlank()) { "Playlist name is required" }
        val playlist = database.playlistDao().getPlaylist(playlistId) ?: return false
        require(allowSystemPlaylist || playlist.type == "manual") {
            "Only manual playlists can be renamed"
        }
        database.playlistDao().upsertPlaylist(
            playlist.copy(
                name = name,
                updatedAt = nowProvider(),
            ),
        )
        return true
    }

    suspend fun deletePlaylist(
        playlistId: String,
        allowSystemPlaylist: Boolean = false,
    ): Boolean {
        require(playlistId.isNotBlank()) { "Playlist id is required" }
        val playlist = database.playlistDao().getPlaylist(playlistId) ?: return false
        require(allowSystemPlaylist || playlist.type == "manual") {
            "Only manual playlists can be deleted"
        }
        return database.playlistDao().deletePlaylist(playlistId) > 0
    }

    suspend fun addToPlaylist(
        playlistId: String,
        music: MusicItem,
    ) {
        val now = nowProvider()
        database.withTransaction {
            database.musicDao().upsertMusic(music.toEntity(updatedAt = now))
            val playlist = database.playlistDao().getPlaylist(playlistId)
                ?: PlaylistEntity(
                    id = playlistId,
                    name = "Playlist",
                    type = "manual",
                    createdAt = now,
                    updatedAt = now,
                )
            database.playlistDao().upsertPlaylist(playlist.copy(updatedAt = now))
            database.playlistDao().upsertPlaylistMusic(
                PlaylistMusicEntity(
                    playlistId = playlistId,
                    musicKey = music.musicKey,
                    sort = database.playlistDao().nextSort(playlistId),
                    addedAt = now,
                ),
            )
        }
    }

    suspend fun replacePlaylistMusic(
        playlistId: String,
        name: String,
        music: List<MusicItem>,
        type: String = "manual",
    ): String {
        require(playlistId.isNotBlank()) { "Playlist id is required" }
        require(name.isNotBlank()) { "Playlist name is required" }
        require(music.isNotEmpty()) { "Playlist music is required" }

        val now = nowProvider()
        val distinctMusic = music.distinctBy { it.musicKey }
        database.withTransaction {
            val existing = database.playlistDao().getPlaylist(playlistId)
            database.playlistDao().upsertPlaylist(
                existing?.copy(
                    name = name,
                    type = type,
                    updatedAt = now,
                ) ?: PlaylistEntity(
                    id = playlistId,
                    name = name,
                    type = type,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            database.playlistDao().clearPlaylistMusic(playlistId)
            database.musicDao().upsertMusic(distinctMusic.map { it.toEntity(updatedAt = now) })
            distinctMusic.forEachIndexed { index, item ->
                database.playlistDao().upsertPlaylistMusic(
                    PlaylistMusicEntity(
                        playlistId = playlistId,
                        musicKey = item.musicKey,
                        sort = index,
                        addedAt = now,
                    ),
                )
            }
        }
        return playlistId
    }

    suspend fun removeFromPlaylist(
        playlistId: String,
        music: MusicItem,
    ): Int {
        return database.playlistDao().removePlaylistMusic(playlistId, music.musicKey)
    }

    suspend fun movePlaylistMusic(
        playlistId: String,
        music: MusicItem,
        offset: Int,
    ): Boolean {
        require(playlistId.isNotBlank()) { "Playlist id is required" }
        require(offset == -1 || offset == 1) { "Playlist move offset must be -1 or 1" }

        val now = nowProvider()
        return database.withTransaction {
            val playlist = database.playlistDao().getPlaylist(playlistId) ?: return@withTransaction false
            val entries = database.playlistDao().listPlaylistMusicEntries(playlistId)
            val currentIndex = entries.indexOfFirst { it.musicKey == music.musicKey }
            if (currentIndex < 0) return@withTransaction false
            val targetIndex = currentIndex + offset
            if (targetIndex !in entries.indices) return@withTransaction false

            val current = entries[currentIndex]
            val target = entries[targetIndex]
            database.playlistDao().updatePlaylistMusicSort(
                playlistId = playlistId,
                musicKey = current.musicKey,
                sort = target.sort,
            )
            database.playlistDao().updatePlaylistMusicSort(
                playlistId = playlistId,
                musicKey = target.musicKey,
                sort = current.sort,
            )
            database.playlistDao().upsertPlaylist(playlist.copy(updatedAt = now))
            true
        }
    }

    suspend fun cacheResolvedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String,
        url: String,
        ttlMs: Long = defaultUrlCacheTtlMs,
    ) {
        require(resolverSourceId.isNotBlank()) { "Resolver source id is required" }
        val now = nowProvider()
        database.withTransaction {
            database.musicDao().upsertMusic(music.toEntity(updatedAt = now))
            database.musicUrlCacheDao().upsertCache(
                MusicUrlCacheEntity(
                    musicKey = music.musicKey,
                    quality = quality,
                    resolverSourceId = resolverSourceId,
                    url = url,
                    createdAt = now,
                    expireAt = now + ttlMs,
                ),
            )
        }
    }

    suspend fun getCachedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String,
    ): MusicUrlCacheEntity? {
        require(resolverSourceId.isNotBlank()) { "Resolver source id is required" }
        return database.musicUrlCacheDao().getValidCache(
            musicKey = music.musicKey,
            quality = quality,
            resolverSourceId = resolverSourceId,
            now = nowProvider(),
        )
    }

    suspend fun deleteCachedUrl(
        music: MusicItem,
        quality: Quality,
        resolverSourceId: String?,
        url: String,
    ): Int {
        return database.musicUrlCacheDao().deleteCache(
            musicKey = music.musicKey,
            quality = quality,
            resolverSourceId = resolverSourceId?.takeIf { it.isNotBlank() },
            url = url,
        )
    }

    suspend fun deleteExpiredUrlCaches(): Int {
        return database.musicUrlCacheDao().deleteExpired(nowProvider())
    }

    suspend fun cacheLyric(
        music: MusicItem,
        lyric: String,
        translatedLyric: String? = null,
        romanizedLyric: String? = null,
    ) {
        val now = nowProvider()
        database.withTransaction {
            database.musicDao().upsertMusic(music.toEntity(updatedAt = now))
            database.lyricCacheDao().upsertLyric(
                LyricCacheEntity(
                    musicKey = music.musicKey,
                    source = music.source.value,
                    lyric = lyric,
                    translatedLyric = translatedLyric,
                    romanizedLyric = romanizedLyric,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun getCachedLyric(music: MusicItem): LyricInfo? {
        return database.lyricCacheDao().getLyric(music.musicKey)?.toLyricInfo()
    }

    suspend fun deleteCachedLyric(music: MusicItem): Int {
        return database.lyricCacheDao().deleteLyric(music.musicKey)
    }

    suspend fun cacheArtwork(
        music: MusicItem,
        localPath: String,
        remoteUrl: String? = music.artworkUrl,
        mimeType: String? = null,
        byteSize: Long = 0L,
    ) {
        require(localPath.isNotBlank()) { "Artwork local path is required" }
        require(byteSize >= 0L) { "Artwork byte size cannot be negative" }

        val now = nowProvider()
        database.withTransaction {
            database.musicDao().upsertMusic(music.toEntity(updatedAt = now))
            database.artworkCacheDao().upsertArtwork(
                ArtworkCacheEntity(
                    musicKey = music.musicKey,
                    source = music.source.value,
                    remoteUrl = remoteUrl,
                    localPath = localPath,
                    mimeType = mimeType,
                    byteSize = byteSize,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun getCachedArtwork(music: MusicItem): ArtworkInfo? {
        return database.artworkCacheDao().getArtwork(music.musicKey)?.toArtworkInfo()
    }

    suspend fun deleteCachedArtwork(music: MusicItem): Int {
        return database.artworkCacheDao().deleteArtwork(music.musicKey)
    }

    suspend fun cacheAudio(
        music: MusicItem,
        quality: Quality,
        localPath: String,
        sourceUrl: String,
        mimeType: String? = null,
        byteSize: Long,
    ) {
        require(localPath.isNotBlank()) { "Audio cache local path is required" }
        require(sourceUrl.isNotBlank()) { "Audio cache source URL is required" }
        require(byteSize >= 0L) { "Audio cache byte size cannot be negative" }

        val now = nowProvider()
        database.withTransaction {
            database.musicDao().upsertMusic(music.toEntity(updatedAt = now))
            database.audioCacheDao().upsertAudio(
                AudioCacheEntity(
                    musicKey = music.musicKey,
                    source = music.source.value,
                    quality = quality,
                    localPath = localPath,
                    sourceUrl = sourceUrl,
                    mimeType = mimeType,
                    byteSize = byteSize,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun getCachedAudio(
        music: MusicItem,
        quality: Quality,
    ): AudioCacheInfo? {
        return database.audioCacheDao()
            .getAudio(music.musicKey, quality)
            ?.toAudioCacheInfo()
    }

    suspend fun getAnyCachedAudio(music: MusicItem): AudioCacheInfo? {
        return database.audioCacheDao()
            .getAnyAudio(music.musicKey)
            ?.toAudioCacheInfo()
    }

    suspend fun touchCachedAudio(cache: AudioCacheInfo): Int {
        return database.audioCacheDao().touchAudioByLocalPath(
            localPath = cache.localPath,
            updatedAt = nowProvider(),
        )
    }

    suspend fun trimAudioCache(maxBytes: Long): AudioCacheTrimResult {
        val normalizedMaxBytes = maxBytes.coerceAtLeast(0L)
        val groups = database.audioCacheDao()
            .listAudioOldestFirst()
            .groupBy { it.localPath }
            .values
            .map { entries ->
                AudioCacheFileGroup(
                    localPath = entries.first().localPath,
                    byteSize = entries.maxOf { it.byteSize },
                    lastUsedAt = entries.maxOf { it.updatedAt },
                )
            }
            .sortedBy { it.lastUsedAt }
        val initialBytes = groups.sumOf { it.byteSize }
        var remainingBytes = initialBytes
        var freedBytes = 0L
        var deletedFiles = 0
        var deletedEntries = 0

        for (group in groups) {
            if (remainingBytes <= normalizedMaxBytes) break
            val file = File(group.localPath)
            if (file.exists() && file.isFile && !file.delete()) {
                continue
            }
            deletedEntries += database.audioCacheDao().deleteAudioByLocalPath(group.localPath)
            deletedFiles += 1
            freedBytes += group.byteSize
            remainingBytes -= group.byteSize
        }

        return AudioCacheTrimResult(
            maxBytes = normalizedMaxBytes,
            initialBytes = initialBytes,
            remainingBytes = remainingBytes,
            freedBytes = freedBytes,
            deletedFiles = deletedFiles,
            deletedEntries = deletedEntries,
        )
    }

    suspend fun deleteCachedAudio(music: MusicItem): Int {
        return database.audioCacheDao().deleteAudio(music.musicKey)
    }

    suspend fun exportPlaylistBackups(): List<PlaylistBackup> {
        return database.withTransaction {
            database.playlistDao().listPlaylists().map { playlist ->
                val items = database.playlistDao()
                    .listPlaylistMusicEntries(playlist.id)
                    .mapNotNull { entry ->
                        database.musicDao().getMusic(entry.musicKey)?.let { music ->
                            PlaylistMusicBackupItem(
                                music = music.toMusicItem(),
                                sort = entry.sort,
                                addedAt = entry.addedAt,
                            )
                        }
                    }
                playlist.toPlaylistBackup(items)
            }
        }
    }

    suspend fun importPlaylistBackups(
        playlists: List<PlaylistBackup>,
    ): PlaylistBackupImportSummary {
        val sanitizedPlaylists = playlists
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .distinctBy { it.id }
        val musicKeys = mutableSetOf<String>()

        database.withTransaction {
            sanitizedPlaylists.forEach { backup ->
                val playlist = PlaylistEntity(
                    id = backup.id,
                    name = backup.name,
                    type = backup.type.ifBlank { "manual" },
                    createdAt = backup.createdAt,
                    updatedAt = backup.updatedAt,
                )
                database.playlistDao().upsertPlaylist(playlist)
                database.playlistDao().clearPlaylistMusic(backup.id)

                backup.items
                    .sortedWith(compareBy<PlaylistMusicBackupItem> { it.sort }.thenBy { it.addedAt })
                    .distinctBy { it.music.musicKey }
                    .forEachIndexed { index, item ->
                        val music = item.music
                        if (music.id.isBlank() || music.source.value.isBlank()) return@forEachIndexed
                        database.musicDao().upsertMusic(music.toEntity(updatedAt = nowProvider()))
                        musicKeys += music.musicKey
                        database.playlistDao().upsertPlaylistMusic(
                            PlaylistMusicEntity(
                                playlistId = backup.id,
                                musicKey = music.musicKey,
                                sort = index,
                                addedAt = item.addedAt.takeIf { it > 0L } ?: nowProvider(),
                            ),
                        )
                    }
            }
        }

        return PlaylistBackupImportSummary(
            playlistCount = sanitizedPlaylists.size,
            musicCount = musicKeys.size,
        )
    }

    private fun MusicItem.toEntity(updatedAt: Long): MusicEntity {
        return MusicEntity(
            musicKey = musicKey,
            id = id,
            source = source.value,
            name = name,
            singers = singers,
            albumName = albumName,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            qualities = qualities,
            sourceExtra = sourceExtra,
            updatedAt = updatedAt,
        )
    }

    private fun MusicEntity.toMusicItem(): MusicItem {
        return MusicItem(
            id = id,
            source = SourceId(source),
            name = name,
            singers = singers,
            albumName = albumName,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            qualities = qualities,
            sourceExtra = sourceExtra,
        )
    }

    private fun PlaylistEntity.toPlaylistSummary(): PlaylistSummary {
        return PlaylistSummary(
            id = id,
            name = name,
            type = type,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun PlaylistEntity.toPlaylistBackup(
        items: List<PlaylistMusicBackupItem>,
    ): PlaylistBackup {
        return PlaylistBackup(
            id = id,
            name = name,
            type = type,
            createdAt = createdAt,
            updatedAt = updatedAt,
            items = items,
        )
    }

    private fun SearchHistoryEntity.toSearchHistoryItem(): SearchHistoryItem {
        return SearchHistoryItem(
            keyword = keyword,
            source = source?.let(::SourceId),
            resultCount = resultCount,
            searchedAt = searchedAt,
        )
    }

    private fun LyricCacheEntity.toLyricInfo(): LyricInfo {
        return LyricInfo(
            musicKey = musicKey,
            source = SourceId(source),
            lyric = lyric,
            translatedLyric = translatedLyric,
            romanizedLyric = romanizedLyric,
            updatedAt = updatedAt,
        )
    }

    private fun ArtworkCacheEntity.toArtworkInfo(): ArtworkInfo {
        return ArtworkInfo(
            musicKey = musicKey,
            source = SourceId(source),
            remoteUrl = remoteUrl,
            localPath = localPath,
            mimeType = mimeType,
            byteSize = byteSize,
            updatedAt = updatedAt,
        )
    }

    private fun AudioCacheEntity.toAudioCacheInfo(): AudioCacheInfo {
        return AudioCacheInfo(
            musicKey = musicKey,
            source = SourceId(source),
            quality = quality,
            localPath = localPath,
            sourceUrl = sourceUrl,
            mimeType = mimeType,
            byteSize = byteSize,
            updatedAt = updatedAt,
        )
    }

    private fun PlaybackPositionEntity.toPlaybackPositionInfo(): PlaybackPositionInfo {
        return PlaybackPositionInfo(
            musicKey = musicKey,
            positionMs = positionMs,
            durationMs = durationMs,
            updatedAt = updatedAt,
        )
    }

    private data class AudioCacheFileGroup(
        val localPath: String,
        val byteSize: Long,
        val lastUsedAt: Long,
    )

    companion object {
        const val defaultUrlCacheTtlMs: Long = 30 * 60 * 1000L

        val MusicItem.musicKey: String
            get() = "${source.value}:$id"
    }
}

data class PlaylistSummary(
    val id: String,
    val name: String,
    val type: String,
    val createdAt: Long,
    val updatedAt: Long,
)

data class PlayedMusicItem(
    val music: MusicItem,
    val quality: Quality?,
    val playedAt: Long,
)

data class SearchHistoryItem(
    val keyword: String,
    val source: SourceId?,
    val resultCount: Int,
    val searchedAt: Long,
)

data class AudioCacheTrimResult(
    val maxBytes: Long,
    val initialBytes: Long,
    val remainingBytes: Long,
    val freedBytes: Long,
    val deletedFiles: Int,
    val deletedEntries: Int,
)
