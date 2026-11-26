package com.lonnnnnng.musicplayer.userapi

import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import kotlinx.serialization.Serializable

@Serializable
data class UserApiScript(
    val id: String,
    val name: String,
    val description: String,
    val version: String? = null,
    val author: String? = null,
    val homepage: String? = null,
    val rawScript: String,
    val allowShowUpdateAlert: Boolean = true,
)

@Serializable
data class UserApiCapability(
    val apiId: String,
    val source: SourceId,
    val actions: Set<String>,
    val qualities: Set<Quality>,
)

@Serializable
data class UserApiLoadResult(
    val script: UserApiScript,
    val capabilities: List<UserApiCapability>,
)

@Serializable
data class UserApiMusicInfo(
    val name: String,
    val singer: String,
    val source: String,
    val songmid: String? = null,
    val hash: String? = null,
    val copyrightId: String? = null,
    val strMediaMid: String? = null,
    val albumMid: String? = null,
    val albumId: String? = null,
    val albumName: String? = null,
    val interval: String? = null,
)

fun MusicItem.toUserApiMusicInfo(): UserApiMusicInfo {
    return UserApiMusicInfo(
        name = name,
        singer = singers.joinToString(" / "),
        source = source.value,
        songmid = sourceExtra["songmid"] ?: id.takeIf { it.isNotBlank() },
        hash = sourceExtra["hash"],
        copyrightId = sourceExtra["copyrightId"],
        strMediaMid = sourceExtra["strMediaMid"],
        albumMid = sourceExtra["albumMid"],
        albumId = sourceExtra["albumId"],
        albumName = albumName,
        interval = durationMs?.let { (it / 1000).toString() },
    )
}

@Serializable
data class UserApiRequestInfo(
    val type: String,
    val musicInfo: UserApiMusicInfo,
)

@Serializable
data class UserApiRequestPayload(
    val source: String,
    val action: String,
    val info: UserApiRequestInfo,
)

@Serializable
data class UserApiLyricResponse(
    val lyric: String,
    val tlyric: String? = null,
    val rlyric: String? = null,
    val lxlyric: String? = null,
)
