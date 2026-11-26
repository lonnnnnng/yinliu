package com.lonnnnnng.musicplayer.persistence

import com.lonnnnnng.musicplayer.model.MusicItem
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val BackupSchemaVersion = 1

@Serializable
data class MusicPlayerBackup(
    val schemaVersion: Int = BackupSchemaVersion,
    val app: String = "music-player",
    val exportedAt: Long,
    val settings: AppSettings = AppSettings(),
    val playlists: List<PlaylistBackup> = emptyList(),
)

@Serializable
data class PlaylistBackup(
    val id: String,
    val name: String,
    val type: String = "manual",
    val createdAt: Long,
    val updatedAt: Long,
    val items: List<PlaylistMusicBackupItem> = emptyList(),
)

@Serializable
data class PlaylistMusicBackupItem(
    val music: MusicItem,
    val sort: Int,
    val addedAt: Long,
)

data class PlaylistBackupImportSummary(
    val playlistCount: Int,
    val musicCount: Int,
)

data class MusicBackupImportResult(
    val playlistCount: Int,
    val musicCount: Int,
    val settingsRestored: Boolean,
)

class MusicBackupManager(
    private val libraryRepository: MusicLibraryRepository,
    private val settingsStore: AppSettingsStore,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun exportBackup(): String {
        val payload = MusicPlayerBackup(
            exportedAt = nowProvider(),
            settings = settingsStore.settings.firstOrNull() ?: AppSettings(),
            playlists = libraryRepository.exportPlaylistBackups(),
        )
        return MusicBackupJson.encode(payload)
    }

    suspend fun importBackup(rawJson: String): MusicBackupImportResult {
        val payload = MusicBackupJson.decode(rawJson)
        require(payload.schemaVersion == BackupSchemaVersion) {
            "Unsupported backup schema: ${payload.schemaVersion}"
        }

        settingsStore.save(payload.settings)
        val playlists = libraryRepository.importPlaylistBackups(payload.playlists)
        return MusicBackupImportResult(
            playlistCount = playlists.playlistCount,
            musicCount = playlists.musicCount,
            settingsRestored = true,
        )
    }
}

object MusicBackupJson {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun encode(payload: MusicPlayerBackup): String {
        return json.encodeToString(MusicPlayerBackup.serializer(), payload)
    }

    fun decode(rawJson: String): MusicPlayerBackup {
        return json.decodeFromString(MusicPlayerBackup.serializer(), rawJson)
    }
}
