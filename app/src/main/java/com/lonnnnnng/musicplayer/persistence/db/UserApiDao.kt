package com.lonnnnnng.musicplayer.persistence.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface UserApiDao {
    @Upsert
    suspend fun upsertUserApi(api: UserApiEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCapabilities(capabilities: List<UserApiCapabilityEntity>)

    @Query("DELETE FROM user_api_capability WHERE apiId = :apiId")
    suspend fun deleteCapabilities(apiId: String)

    @Query("DELETE FROM user_api WHERE id = :apiId")
    suspend fun deleteUserApi(apiId: String): Int

    @Query("DELETE FROM user_api")
    suspend fun deleteAllUserApis(): Int

    @Query("UPDATE user_api SET isCurrent = 0 WHERE isCurrent = 1")
    suspend fun clearCurrent()

    @Query("UPDATE user_api SET isCurrent = CASE WHEN id = :apiId THEN 1 ELSE 0 END, updatedAt = :updatedAt")
    suspend fun setCurrent(apiId: String, updatedAt: Long)

    @Query("UPDATE user_api SET enabled = :enabled, updatedAt = :updatedAt WHERE id = :apiId")
    suspend fun setEnabled(apiId: String, enabled: Boolean, updatedAt: Long): Int

    @Query("UPDATE user_api SET allowShowUpdateAlert = :allowed WHERE id = :apiId")
    suspend fun setUpdateAlertAllowed(apiId: String, allowed: Boolean): Int

    @Query("UPDATE user_api SET sortOrder = :sortOrder, updatedAt = :updatedAt WHERE id = :apiId")
    suspend fun updateSortOrder(apiId: String, sortOrder: Int, updatedAt: Long): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM user_api")
    suspend fun nextSortOrder(): Int

    @Query("SELECT COALESCE(MIN(sortOrder), 0) FROM user_api")
    suspend fun firstSortOrder(): Int

    @Query("SELECT * FROM user_api WHERE isCurrent = 1 AND enabled = 1 ORDER BY sortOrder ASC, updatedAt DESC LIMIT 1")
    suspend fun getCurrentUserApi(): UserApiEntity?

    @Query("SELECT * FROM user_api WHERE enabled = 1 ORDER BY isCurrent DESC, sortOrder ASC, updatedAt DESC")
    suspend fun getEnabledUserApis(): List<UserApiEntity>

    @Query("SELECT * FROM user_api WHERE id = :apiId LIMIT 1")
    suspend fun getUserApi(apiId: String): UserApiEntity?

    @Query("SELECT * FROM user_api ORDER BY sortOrder ASC, updatedAt DESC")
    suspend fun getUserApis(): List<UserApiEntity>

    @Query("SELECT * FROM user_api_capability WHERE apiId = :apiId ORDER BY source ASC")
    suspend fun getCapabilities(apiId: String): List<UserApiCapabilityEntity>

    @Query("SELECT * FROM user_api ORDER BY sortOrder ASC, updatedAt DESC")
    fun observeUserApis(): Flow<List<UserApiEntity>>
}
