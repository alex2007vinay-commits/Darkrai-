package com.darkrai.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DarkraiDao {

    // Video Jobs
    @Query("SELECT * FROM video_jobs ORDER BY updatedAtMs DESC")
    fun observeAllJobs(): Flow<List<VideoJobEntity>>

    @Query("SELECT * FROM video_jobs WHERE status IN (:statuses) ORDER BY updatedAtMs ASC")
    suspend fun getJobsByStatuses(statuses: List<String>): List<VideoJobEntity>

    @Query("SELECT * FROM video_jobs WHERE id = :id LIMIT 1")
    suspend fun getJobById(id: String): VideoJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: VideoJobEntity)

    @Update
    suspend fun updateJob(job: VideoJobEntity)

    @Query("UPDATE video_jobs SET status = :status, progress = :progress, errorMessage = :error, updatedAtMs = :now WHERE id = :id")
    suspend fun updateJobStatus(id: String, status: String, progress: Int, error: String? = null, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM video_jobs WHERE id = :id")
    suspend fun deleteJobById(id: String)

    // Social Accounts
    @Query("SELECT * FROM social_accounts ORDER BY platform ASC, handle ASC")
    fun observeAccounts(): Flow<List<SocialAccountEntity>>

    @Query("SELECT * FROM social_accounts ORDER BY platform ASC, handle ASC")
    suspend fun getAccounts(): List<SocialAccountEntity>

    @Query("SELECT * FROM social_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: String): SocialAccountEntity?

    @Query("SELECT COUNT(*) FROM social_accounts")
    suspend fun countAccounts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: SocialAccountEntity)

    @Query("UPDATE social_accounts SET enabled = :enabled WHERE id = :id")
    suspend fun setAccountEnabled(id: String, enabled: Boolean)

    @Delete
    suspend fun deleteAccount(account: SocialAccountEntity)

    // Logo Presets
    @Query("SELECT * FROM logo_presets ORDER BY updatedAtMs DESC")
    fun observeLogoPresets(): Flow<List<LogoPresetEntity>>

    @Query("SELECT * FROM logo_presets ORDER BY updatedAtMs DESC")
    suspend fun getLogoPresets(): List<LogoPresetEntity>

    @Query("SELECT * FROM logo_presets WHERE id = :id LIMIT 1")
    suspend fun getLogoPresetById(id: String): LogoPresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLogoPreset(preset: LogoPresetEntity)

    @Query("DELETE FROM logo_presets WHERE id = :id")
    suspend fun deleteLogoPreset(id: String)

    // Analytics
    @Query("SELECT * FROM analytics_snapshots ORDER BY recordedAtMs DESC")
    fun observeAnalytics(): Flow<List<AnalyticsSnapshotEntity>>

    @Query("SELECT * FROM analytics_snapshots ORDER BY views DESC LIMIT :limit")
    suspend fun getTopPerformingSnapshots(limit: Int = 5): List<AnalyticsSnapshotEntity>

    @Query("SELECT * FROM analytics_snapshots WHERE accountId = :accountId AND remotePostId = :remotePostId LIMIT 1")
    suspend fun findSnapshot(accountId: String, remotePostId: String): AnalyticsSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnalytics(snapshot: AnalyticsSnapshotEntity)

    // Chat Messages
    @Query("SELECT * FROM chat_messages ORDER BY createdAtMs ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAtMs DESC LIMIT :limit")
    suspend fun getRecentChatMessages(limit: Int = 14): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clearChatMessages()
}
