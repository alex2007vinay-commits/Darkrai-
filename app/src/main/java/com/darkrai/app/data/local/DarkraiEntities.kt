package com.darkrai.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "video_jobs")
data class VideoJobEntity(
    @PrimaryKey val id: String,
    val title: String,
    val sourceType: String,
    val sourceUri: String,
    val driveFileId: String? = null,
    val driveFileName: String? = null,
    val cachedLocalPath: String? = null,
    val renderedPath: String? = null,
    val durationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val aspectPreset: String = "VERTICAL_9_16",
    val effectPreset: String = "CLEAN",
    val speed: Float = 1.0f,
    val muteAudio: Boolean = false,
    val targetHeight: Int = 1080,
    val watermarkEnabled: Boolean = true,
    val watermarkPresetId: String? = null,
    val watermarkAnchor: String = "BOTTOM_RIGHT",
    val watermarkScale: Float = 0.28f,
    val watermarkAlpha: Float = 0.90f,
    val status: String = "BATCH",
    val progress: Int = 0,
    val errorMessage: String? = null,
    val hookText: String = "",
    val ytTitle: String = "",
    val ytDescription: String = "",
    val igCaption: String = "",
    val fbCaption: String = "",
    val hashtags: String = "",
    val seoKeywords: String = "",
    val seoScore: Int = 0,
    val viralScore: Int = 0,
    val viralHookScore: Int = 0,
    val viralRetentionScore: Int = 0,
    val viralSeoScore: Int = 0,
    val viralTimingScore: Int = 0,
    val bestPostingTime: String = "7:30 PM",
    val viralFixesJson: String = "[]",
    val transcriptText: String = "",
    val transcriptCritique: String = "",
    val targetAccountIdsJson: String = "[]",
    val scheduledAtMs: Long? = null,
    val publishedLinksJson: String = "[]",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "social_accounts")
data class SocialAccountEntity(
    @PrimaryKey val id: String,
    val platform: String,
    val handle: String,
    val displayName: String,
    val externalAccountId: String,
    val vaultTokenKey: String,
    val enabled: Boolean = true,
    val followersCount: Long = 0L,
    val lastSyncMs: Long = 0L
)

@Entity(tableName = "logo_presets")
data class LogoPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val handleText: String,
    val subtitle: String,
    val shape: String,
    val emblem: String,
    val customImagePath: String? = null,
    val pngOutputPath: String? = null,
    val bgColorHex: String = "#09090B",
    val accentColorHex: String = "#E11D48",
    val textColorHex: String = "#FFFFFF",
    val opacity: Float = 0.92f,
    val scale: Float = 0.28f,
    val anchor: String = "BOTTOM_RIGHT",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "analytics_snapshots")
data class AnalyticsSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val videoJobId: String? = null,
    val accountId: String,
    val platform: String,
    val remotePostId: String,
    val title: String,
    val hookText: String,
    val views: Long = 0L,
    val avgWatchPct: Float = 0f,
    val engagementPct: Float = 0f,
    val likes: Long = 0L,
    val comments: Long = 0L,
    val shares: Long = 0L,
    val recordedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val role: String,
    val content: String,
    val actionJson: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)
