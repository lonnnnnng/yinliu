package com.lonnnnnng.musicplayer.persistence

import android.content.Context
import androidx.room.withTransaction
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.db.AppDatabase
import com.lonnnnnng.musicplayer.persistence.db.UserApiCapabilityEntity
import com.lonnnnnng.musicplayer.persistence.db.UserApiEntity
import com.lonnnnnng.musicplayer.userapi.UserApiCapability
import com.lonnnnnng.musicplayer.userapi.UserApiLoadResult
import com.lonnnnnng.musicplayer.userapi.UserApiScript
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class UserApiRepository(
    context: Context,
    private val database: AppDatabase,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val scriptsDir = File(context.applicationContext.filesDir, scriptsDirectoryName)

    fun observeUserApis(): Flow<List<UserApiScriptSummary>> {
        return database.userApiDao().observeUserApis().map { entities ->
            entities.map { it.toSummary() }
        }
    }

    suspend fun saveLoadedUserApi(result: UserApiLoadResult, makeCurrent: Boolean = true) {
        val scriptPath = writeScript(result.script)
        val now = nowProvider()
        database.withTransaction {
            val existing = database.userApiDao().getUserApi(result.script.id)
            val createdAt = existing?.createdAt ?: now
            val sortOrder = existing?.sortOrder
                ?: if (makeCurrent) database.userApiDao().firstSortOrder() - 1
                else database.userApiDao().nextSortOrder()
            if (makeCurrent) {
                database.userApiDao().clearCurrent()
            }
            database.userApiDao().upsertUserApi(
                // long: 加载可在后台耗时，用户期间关闭的更新提示必须以当前数据库值为准，不能用加载前快照覆盖。
                result.script.copy(allowShowUpdateAlert = existing?.allowShowUpdateAlert ?: result.script.allowShowUpdateAlert).toEntity(
                    scriptPath = scriptPath,
                    createdAt = createdAt,
                    updatedAt = now,
                    isCurrent = makeCurrent || existing?.isCurrent == true,
                    enabled = makeCurrent || (existing?.enabled ?: true),
                    sortOrder = sortOrder,
                ),
            )
            database.userApiDao().deleteCapabilities(result.script.id)
            database.userApiDao().insertCapabilities(
                result.capabilities.map { capability ->
                    capability.toEntity(apiId = result.script.id)
                },
            )
        }
    }

    suspend fun repairSavedUserApiScript(script: UserApiScript): Boolean {
        val existing = database.userApiDao().getUserApi(script.id) ?: return false
        val scriptPath = writeScript(script)
        val now = nowProvider()
        database.userApiDao().upsertUserApi(
            script.toEntity(
                scriptPath = scriptPath,
                createdAt = existing.createdAt,
                updatedAt = now,
                isCurrent = existing.isCurrent,
                enabled = existing.enabled,
                sortOrder = existing.sortOrder,
            ),
        )
        return true
    }

    suspend fun loadCurrentUserApi(): SavedUserApi? {
        val entity = database.userApiDao().getCurrentUserApi() ?: return null
        return loadUserApi(entity) ?: run {
            database.userApiDao().clearCurrent()
            null
        }
    }

    suspend fun getCurrentUserApiSummary(): UserApiScriptSummary? {
        return database.userApiDao().getCurrentUserApi()?.toSummary()
    }

    suspend fun loadEnabledUserApis(): List<SavedUserApi> {
        val savedApis = mutableListOf<SavedUserApi>()
        val missingScriptApis = mutableListOf<UserApiEntity>()
        database.userApiDao().getEnabledUserApis().forEach { entity ->
            val saved = loadUserApi(entity)
            if (saved == null) {
                missingScriptApis += entity
            } else {
                savedApis += saved
            }
        }
        if (missingScriptApis.isNotEmpty()) {
            val now = nowProvider()
            database.withTransaction {
                missingScriptApis.forEach { entity ->
                    database.userApiDao().setEnabled(apiId = entity.id, enabled = false, updatedAt = now)
                }
                if (missingScriptApis.any { it.isCurrent }) {
                    database.userApiDao().clearCurrent()
                }
            }
        }
        return savedApis
    }

    suspend fun loadUserApi(apiId: String): SavedUserApi? {
        val entity = database.userApiDao().getUserApi(apiId) ?: return null
        return loadUserApi(entity)
    }

    suspend fun setUpdateAlertAllowed(apiId: String, allowed: Boolean) {
        database.userApiDao().setUpdateAlertAllowed(apiId, allowed)
    }

    suspend fun setCurrentUserApi(apiId: String): UserApiScriptSummary? {
        val entity = database.userApiDao().getUserApi(apiId) ?: return null
        val now = nowProvider()
        database.withTransaction {
            database.userApiDao().setEnabled(apiId = apiId, enabled = true, updatedAt = now)
            database.userApiDao().setCurrent(apiId = apiId, updatedAt = now)
        }
        return database.userApiDao().getUserApi(apiId)?.toSummary()
    }

    suspend fun setUserApiEnabled(apiId: String, enabled: Boolean): UserApiScriptSummary? {
        val entity = database.userApiDao().getUserApi(apiId) ?: return null
        val now = nowProvider()
        database.withTransaction {
            database.userApiDao().setEnabled(apiId = apiId, enabled = enabled, updatedAt = now)
            if (!enabled && entity.isCurrent) {
                database.userApiDao().clearCurrent()
            }
        }
        return database.userApiDao().getUserApi(apiId)?.toSummary()
    }

    suspend fun moveUserApi(apiId: String, offset: Int): Boolean {
        require(offset == -1 || offset == 1) { "Source move offset must be -1 or 1" }
        val now = nowProvider()
        return database.withTransaction {
            val items = database.userApiDao()
                .getUserApis()
                .mapIndexed { index, entity -> entity.copy(sortOrder = index) }
            items.forEach { entity ->
                database.userApiDao().updateSortOrder(entity.id, entity.sortOrder, now)
            }
            val currentIndex = items.indexOfFirst { it.id == apiId }
            if (currentIndex == -1) return@withTransaction false
            val targetIndex = currentIndex + offset
            if (targetIndex !in items.indices) return@withTransaction false
            val current = items[currentIndex]
            val target = items[targetIndex]
            database.userApiDao().updateSortOrder(current.id, target.sortOrder, now)
            database.userApiDao().updateSortOrder(target.id, current.sortOrder, now)
            true
        }
    }

    suspend fun readRawUserApiScript(apiId: String): String? {
        val entity = database.userApiDao().getUserApi(apiId) ?: return null
        return readScript(entity.scriptPath)
    }

    suspend fun deleteUserApi(apiId: String): DeletedUserApi? {
        val entity = database.userApiDao().getUserApi(apiId) ?: return null
        val deletedRows = database.withTransaction {
            database.userApiDao().deleteCapabilities(apiId)
            database.userApiDao().deleteUserApi(apiId)
        }
        if (deletedRows <= 0) return null

        val scriptDeleted = deleteScript(entity.scriptPath)
        return DeletedUserApi(
            id = entity.id,
            name = entity.name,
            wasCurrent = entity.isCurrent,
            scriptDeleted = scriptDeleted,
        )
    }

    suspend fun deleteAllUserApis(): DeletedAllUserApis {
        val entities = database.userApiDao().getUserApis()
        val deletedRows = database.withTransaction {
            database.userApiDao().deleteAllUserApis()
        }
        val deletedScripts = entities.count { deleteScript(it.scriptPath) }
        return DeletedAllUserApis(
            count = deletedRows,
            scriptDeletedCount = deletedScripts,
            hadCurrent = entities.any { it.isCurrent },
        )
    }

    private suspend fun loadUserApi(entity: UserApiEntity): SavedUserApi? {
        val rawScript = readScript(entity.scriptPath) ?: return null
        val script = entity.toScript(rawScript)
        val capabilities = database.userApiDao()
            .getCapabilities(entity.id)
            .map { it.toCapability() }
        return SavedUserApi(
            script = script,
            capabilities = capabilities,
        )
    }

    private suspend fun writeScript(script: UserApiScript): String = withContext(Dispatchers.IO) {
        scriptsDir.mkdirs()
        val file = File(scriptsDir, "${script.id.sanitizeFileName()}.js")
        file.writeText(script.rawScript)
        file.absolutePath
    }

    private suspend fun readScript(scriptPath: String): String? = withContext(Dispatchers.IO) {
        val file = File(scriptPath)
        if (!file.isFile) return@withContext null
        file.readText()
    }

    private suspend fun deleteScript(scriptPath: String): Boolean = withContext(Dispatchers.IO) {
        val root = scriptsDir.canonicalFile
        val target = runCatching { File(scriptPath).canonicalFile }.getOrNull()
            ?: return@withContext false
        if (!target.toPath().startsWith(root.toPath())) return@withContext false
        if (!target.exists()) return@withContext true
        target.delete()
    }

    private fun UserApiScript.toEntity(
        scriptPath: String,
        createdAt: Long,
        updatedAt: Long,
        isCurrent: Boolean,
        enabled: Boolean,
        sortOrder: Int,
    ): UserApiEntity {
        return UserApiEntity(
            id = id,
            name = name,
            description = description,
            version = version,
            author = author,
            homepage = homepage,
            scriptPath = scriptPath,
            allowShowUpdateAlert = allowShowUpdateAlert,
            isCurrent = isCurrent,
            enabled = enabled,
            sortOrder = sortOrder,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun UserApiEntity.toScript(rawScript: String): UserApiScript {
        return UserApiScript(
            id = id,
            name = name,
            description = description,
            version = version,
            author = author,
            homepage = homepage,
            rawScript = rawScript,
            allowShowUpdateAlert = allowShowUpdateAlert,
        )
    }

    private fun UserApiCapability.toEntity(apiId: String): UserApiCapabilityEntity {
        return UserApiCapabilityEntity(
            apiId = apiId,
            source = source.value,
            actions = actions.sorted(),
            qualities = qualities,
        )
    }

    private fun UserApiCapabilityEntity.toCapability(): UserApiCapability {
        return UserApiCapability(
            apiId = apiId,
            source = SourceId(source),
            actions = actions.toSet(),
            qualities = qualities,
        )
    }

    private fun UserApiEntity.toSummary(): UserApiScriptSummary {
        return UserApiScriptSummary(
            id = id,
            name = name,
            description = description,
            version = version,
            author = author,
            homepage = homepage,
            isCurrent = isCurrent,
            enabled = enabled,
            sortOrder = sortOrder,
            updatedAt = updatedAt,
        )
    }

    private fun String.sanitizeFileName(): String {
        return replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .ifBlank { "user_api" }
    }

    companion object {
        private const val scriptsDirectoryName = "scripts"
    }
}

data class SavedUserApi(
    val script: UserApiScript,
    val capabilities: List<UserApiCapability>,
)

data class DeletedUserApi(
    val id: String,
    val name: String,
    val wasCurrent: Boolean,
    val scriptDeleted: Boolean,
)

data class DeletedAllUserApis(
    val count: Int,
    val scriptDeletedCount: Int,
    val hadCurrent: Boolean,
)

data class UserApiScriptSummary(
    val id: String,
    val name: String,
    val description: String,
    val version: String?,
    val author: String?,
    val homepage: String?,
    val isCurrent: Boolean,
    val enabled: Boolean,
    val sortOrder: Int,
    val updatedAt: Long,
)
