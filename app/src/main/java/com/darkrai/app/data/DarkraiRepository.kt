package com.darkrai.app.data

import android.content.Context
import com.darkrai.app.data.local.AppSettingsStore
import com.darkrai.app.data.local.DarkraiDao
import com.darkrai.app.data.local.LogoPresetEntity
import com.darkrai.app.data.local.SocialAccountEntity
import com.darkrai.app.data.local.VideoJobEntity
import com.darkrai.app.data.model.LogoDraft
import com.darkrai.app.data.model.LogoEmblem
import com.darkrai.app.data.model.LogoShape
import com.darkrai.app.data.model.QueueStatus
import com.darkrai.app.data.model.SocialPlatform
import com.darkrai.app.data.model.StudioDraft
import com.darkrai.app.data.model.WatermarkAnchor
import com.darkrai.app.media.LogoRenderer
import com.darkrai.app.network.GoogleAuthAndDriveApi
import com.darkrai.app.network.HttpSupport
import com.darkrai.app.network.MetaAndCloudinaryClient
import com.darkrai.app.network.YouTubeApiClient
import com.darkrai.app.security.EncryptedVault
import com.darkrai.app.work.PipelineScheduler
import kotlinx.serialization.encodeToString
import java.util.UUID

class DarkraiRepository(
    private val context: Context,
    val dao: DarkraiDao,
    val vault: EncryptedVault,
    val settingsStore: AppSettingsStore,
    private val logoRenderer: LogoRenderer,
    private val googleDriveApi: GoogleAuthAndDriveApi,
    private val youtubeApi: YouTubeApiClient,
    private val metaApi: MetaAndCloudinaryClient
) {

    suspend fun ensureDefaultLogoPreset() {
        val existing = dao.getLogoPresets()
        if (existing.isEmpty()) {
            val id = "default_voltomni"
            val draft = LogoDraft(
                editingId = id,
                name = "VoltOmni Pill",
                handleText = "@VoltOmni",
                subtitle = "DARKRAI",
                shape = LogoShape.PILL,
                emblem = LogoEmblem.BOLT,
                bgColorHex = "#09090B",
                accentColorHex = "#E11D48",
                textColorHex = "#FFFFFF",
                opacity = 0.92f,
                scale = 0.28f,
                anchor = WatermarkAnchor.BOTTOM_RIGHT
            )
            val png = logoRenderer.renderToPng(draft, id)
            dao.upsertLogoPreset(
                LogoPresetEntity(
                    id = id,
                    name = draft.name,
                    handleText = draft.handleText,
                    subtitle = draft.subtitle,
                    shape = draft.shape.name,
                    emblem = draft.emblem.name,
                    pngOutputPath = png.absolutePath,
                    bgColorHex = draft.bgColorHex,
                    accentColorHex = draft.accentColorHex,
                    textColorHex = draft.textColorHex,
                    opacity = draft.opacity,
                    scale = draft.scale,
                    anchor = draft.anchor.name
                )
            )
            settingsStore.setActiveLogoPresetId(id)
        }
    }

    suspend fun createJobFromDraft(draft: StudioDraft, startRenderImmediately: Boolean): VideoJobEntity {
        val id = UUID.randomUUID().toString().take(12)
        val initialStatus = if (startRenderImmediately) QueueStatus.RENDERING else QueueStatus.BATCH
        val job = VideoJobEntity(
            id = id,
            title = draft.sourceTitle.ifBlank { "Clip_${id.take(4)}" },
            sourceType = draft.sourceType.name,
            sourceUri = draft.sourceUri,
            driveFileId = draft.driveFileId,
            driveFileName = draft.driveFileName,
            durationMs = draft.durationMs,
            trimStartMs = draft.trimStartMs,
            trimEndMs = if (draft.trimEndMs > draft.trimStartMs) draft.trimEndMs else 0L,
            aspectPreset = draft.aspectPreset.name,
            effectPreset = draft.effectPreset.name,
            speed = draft.speed,
            muteAudio = draft.muteAudio,
            targetHeight = draft.targetHeight,
            watermarkEnabled = draft.watermarkEnabled,
            watermarkPresetId = draft.watermarkPresetId,
            watermarkAnchor = draft.watermarkAnchor.name,
            watermarkScale = draft.watermarkScale,
            watermarkAlpha = draft.watermarkAlpha,
            status = initialStatus.name,
            progress = 0,
            hookText = draft.hookText,
            ytTitle = draft.ytTitle,
            ytDescription = draft.ytDescription,
            igCaption = draft.igCaption,
            fbCaption = draft.fbCaption,
            hashtags = draft.hashtags,
            seoKeywords = draft.seoKeywords,
            seoScore = draft.seoScore,
            targetAccountIdsJson = HttpSupport.json.encodeToString(draft.selectedAccountIds.toList())
        )
        dao.upsertJob(job)
        if (startRenderImmediately) {
            PipelineScheduler.enqueueRender(context, job.id)
        }
        return job
    }

    suspend fun startBatchProcessing(): Int {
        val batchJobs = dao.getJobsByStatuses(listOf(QueueStatus.BATCH.name))
        batchJobs.forEach { job ->
            dao.updateJobStatus(job.id, QueueStatus.RENDERING.name, 0, null)
            PipelineScheduler.enqueueRender(context, job.id)
        }
        return batchJobs.size
    }

    suspend fun saveLogoPreset(draft: LogoDraft): LogoPresetEntity {
        val id = draft.editingId?.ifBlank { null } ?: UUID.randomUUID().toString().take(10)
        val png = logoRenderer.renderToPng(draft, id)
        val entity = LogoPresetEntity(
            id = id,
            name = draft.name.trim().ifBlank { "Custom Watermark" },
            handleText = draft.handleText.trim().ifBlank { "@Darkrai" },
            subtitle = draft.subtitle.trim(),
            shape = draft.shape.name,
            emblem = draft.emblem.name,
            customImagePath = draft.customImagePath,
            pngOutputPath = png.absolutePath,
            bgColorHex = draft.bgColorHex,
            accentColorHex = draft.accentColorHex,
            textColorHex = draft.textColorHex,
            opacity = draft.opacity.coerceIn(0.15f, 1.0f),
            scale = draft.scale.coerceIn(0.10f, 0.70f),
            anchor = draft.anchor.name,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertLogoPreset(entity)
        settingsStore.setActiveLogoPresetId(id)
        return entity
    }

    suspend fun addManualAccount(
        platform: SocialPlatform,
        handle: String,
        displayName: String,
        externalId: String,
        accessToken: String
    ): Result<SocialAccountEntity> {
        if (dao.countAccounts() >= 6) {
            return Result.failure(IllegalStateException("Maximum 6 accounts allowed."))
        }
        if (handle.isBlank() || externalId.isBlank()) {
            return Result.failure(IllegalArgumentException("Handle and Account/Channel/Page ID are required."))
        }
        val id = UUID.randomUUID().toString().take(10)
        val vaultKey = "account_token_$id"
        if (accessToken.isNotBlank()) {
            vault.putSecret(vaultKey, accessToken.trim())
        }
        val entity = SocialAccountEntity(
            id = id,
            platform = platform.name,
            handle = if (handle.startsWith("@")) handle.trim() else "@${handle.trim()}",
            displayName = displayName.trim().ifBlank { handle.trim() },
            externalAccountId = externalId.trim(),
            vaultTokenKey = vaultKey,
            enabled = true
        )
        dao.upsertAccount(entity)
        return Result.success(entity)
    }

    suspend fun syncAnalytics(): Result<Int> = runCatching {
        val accounts = dao.getAccounts().filter { it.enabled }
        val snap = vault.snapshot.value
        var syncedCount = 0

        for (account in accounts) {
            val token = vault.getAccountToken(account.vaultTokenKey).ifBlank {
                if (account.platform == SocialPlatform.YOUTUBE.name) googleDriveApi.getValidAccessToken()
                else snap.metaUserToken
            }
            if (token.isBlank()) continue

            val fetched = when (account.platform) {
                SocialPlatform.YOUTUBE.name -> youtubeApi.syncChannelSnapshots(account, token).getOrDefault(emptyList())
                SocialPlatform.INSTAGRAM.name -> metaApi.syncInstagramInsights(account, token).getOrDefault(emptyList())
                else -> emptyList()
            }
            for (item in fetched) {
                val existing = dao.findSnapshot(account.id, item.remotePostId)
                dao.upsertAnalytics(if (existing != null) item.copy(id = existing.id) else item)
                syncedCount++
            }
            dao.upsertAccount(account.copy(lastSyncMs = System.currentTimeMillis()))
        }
        syncedCount
    }
}
