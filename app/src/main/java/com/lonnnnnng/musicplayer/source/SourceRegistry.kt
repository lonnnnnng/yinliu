package com.lonnnnnng.musicplayer.source

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import com.lonnnnnng.musicplayer.resolver.ResolveSettingsContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

class SourceRegistry(
    private val sources: List<SourceSdk> = listOf(
        KuwoSourceSdk(),
        TencentSourceSdk(),
        NeteaseSourceSdk(),
        KugouSourceSdk(),
        MiguSourceSdk(),
    ),
    private val preferencesProvider: () -> ContentSourcePreferences = { ContentSourcePreferences() },
    private val resolveSettingsProvider: () -> MusicResolveSettings = { MusicResolveSettings() },
) : AlternateMusicCandidateProvider {
    private val sourcesById = sources.associateBy { it.source.value }
    private val availableSources: List<SourceId> = sources.map { it.source }
    val allSources: List<SourceId> = availableSources
    val registeredSources: List<SourceId>
        get() = preferencesProvider().enabledOrderedSources(availableSources)

    suspend fun searchMusic(
        keyword: String,
        page: Int = 1,
        limit: Int = 20,
    ): SourceSearchResult {
        val source = defaultSearchSource() ?: error("No source sdk is registered")
        return source.searchMusic(keyword, page, limit)
    }

    suspend fun searchMusic(
        source: SourceId,
        keyword: String,
        page: Int = 1,
        limit: Int = 20,
    ): SourceSearchResult {
        val sourceSdk = sourcesById[source.value] ?: error("No source sdk is registered for ${source.value}")
        requireSourceEnabled(source)
        return sourceSdk.searchMusic(keyword, page, limit)
    }

    fun registeredOnlineListSources(type: OnlineListType): List<SourceId> {
        val enabledIds = registeredSources.map { it.value }.toSet()
        return orderedSources()
            .filter { it.source.value in enabledIds }
            .filter { it.supportsOnlineList(type) }
            .map { it.source }
    }

    suspend fun getOnlineLists(
        source: SourceId,
        type: OnlineListType,
    ): List<OnlineListInfo> {
        val sourceSdk = sourcesById[source.value] ?: error("No source sdk is registered for ${source.value}")
        requireSourceEnabled(source)
        require(sourceSdk.supportsOnlineList(type)) {
            "Online list type $type is not supported for ${source.value}"
        }
        return sourceSdk.getOnlineLists(type)
    }

    suspend fun getOnlineListMusic(
        source: SourceId,
        listId: String,
        page: Int = 1,
        limit: Int = 100,
    ): OnlineMusicListResult {
        val sourceSdk = sourcesById[source.value] ?: error("No source sdk is registered for ${source.value}")
        requireSourceEnabled(source)
        return sourceSdk.getOnlineListMusic(listId, page, limit)
    }

    fun registeredPublicPlaylistImportSources(): List<SourceId> {
        val enabledIds = registeredSources.map { it.value }.toSet()
        return orderedSources()
            .filter { it.source.value in enabledIds }
            .filter { it.supportsPublicPlaylistImport() }
            .map { it.source }
    }

    suspend fun getPublicPlaylistMusic(
        source: SourceId,
        providerId: String,
        page: Int = 1,
        limit: Int = 100,
    ): OnlineMusicListResult {
        val sourceSdk = sourcesById[source.value] ?: error("No source sdk is registered for ${source.value}")
        requireSourceEnabled(source)
        require(sourceSdk.supportsPublicPlaylistImport()) {
            "Public playlist import is not supported for ${source.value}"
        }
        return sourceSdk.getPublicPlaylistMusic(providerId, page, limit)
    }

    fun supportsLyric(music: MusicItem): Boolean {
        return sourcesById[music.source.value]?.supportsLyric(music) == true
    }

    suspend fun getLyric(music: MusicItem): String? {
        return sourcesById[music.source.value]?.getLyric(music)
    }

    suspend fun searchMusicAcrossSources(
        keyword: String,
        sourceIds: List<SourceId> = registeredSources,
        page: Int = 1,
        limit: Int = 20,
    ): MultiSourceSearchResult {
        val distinctSources = sourceIds
            .distinctBy { it.value }
            .ifEmpty { registeredSources }
            .filter { it.value in registeredSources.map { source -> source.value }.toSet() }
            .ifEmpty { registeredSources }
        val results = mutableListOf<SourceSearchResult>()
        val failures = mutableListOf<SourceSearchFailure>()

        distinctSources.forEach { source ->
            runCatching {
                searchMusic(source, keyword, page, limit)
            }.onSuccess { result ->
                results += result
            }.onFailure { error ->
                if (error is CancellationException) throw error
                failures += SourceSearchFailure(
                    source = source,
                    message = error.message ?: error::class.java.simpleName,
                )
            }
        }

        val mergedList = results
            .flatMap { it.list }
            .distinctBy { it.source.value + ":" + it.id }
        return MultiSourceSearchResult(
            sources = distinctSources,
            page = page,
            limit = limit,
            total = results.sumOf { it.total },
            allPage = results.maxOfOrNull { it.allPage } ?: 0,
            list = mergedList,
            results = results,
            failures = failures,
        )
    }

    override suspend fun findAlternatives(
        music: MusicItem,
        targetSources: List<SourceId>,
    ): List<MusicItem> {
        val settings = currentCoroutineContext()[ResolveSettingsContext]?.settings ?: resolveSettingsProvider().sanitized()
        val keyword = music.searchKeyword()
        if (keyword.isBlank()) return emptyList()
        val enabledIds = registeredSources.map { it.value }.toSet()
        return coroutineScope { targetSources
            .distinctBy { it.value }
            .filter { it.value in enabledIds }
            .filter { it != music.source }
            .map { targetSource -> async {
                // long: 一个音乐平台失联不应吃掉候选阶段预算，成功平台的候选仍保留；外层取消必须继续传播。
                try {
                    withTimeoutOrNull(settings.alternateSearchTimeoutMs) {
                        searchMusic(targetSource, keyword, limit = settings.alternateSearchResultLimit).list
                    }.orEmpty()
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    emptyList()
                }
            } }.awaitAll().flatten()
        }
    }

    private fun orderedSources(): List<SourceSdk> {
        val order = preferencesProvider()
            .orderedSources(availableSources)
            .map { it.value }
        return order.mapNotNull(sourcesById::get)
    }

    private fun defaultSearchSource(): SourceSdk? {
        val preferences = preferencesProvider().sanitized(availableSources)
        return sourcesById[preferences.defaultSourceId]
            ?: registeredSources.firstOrNull()?.let { sourcesById[it.value] }
            ?: orderedSources().firstOrNull()
    }

    private fun requireSourceEnabled(source: SourceId) {
        require(preferencesProvider().isEnabled(source, availableSources)) {
            "Content source is disabled: ${source.value}"
        }
    }

    private fun MusicItem.searchKeyword(): String {
        val singer = singers.firstOrNull()
            ?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
        return listOfNotNull(name.takeIf { it.isNotBlank() }, singer)
            .joinToString(" ")
            .trim()
    }

}
