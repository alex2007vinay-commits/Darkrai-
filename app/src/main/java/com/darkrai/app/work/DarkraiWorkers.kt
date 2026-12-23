package com.darkrai.app.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.darkrai.app.DarkraiApp
import com.darkrai.app.R
import com.darkrai.app.data.local.AnalyticsSnapshotEntity
import com.darkrai.app.data.local.DarkraiDao
import com.darkrai.app.data.model.AspectPreset
import com.darkrai.app.data.model.EffectPreset
import com.darkrai.app.data.model.PublishedLink
import com.darkrai.app.data.model.QueueStatus
import com.darkrai.app.data.model.SocialPlatform
import com.darkrai.app.data.model.VideoSourceType
import com.darkrai.app.data.model.WatermarkAnchor
import com.darkrai.app.domain.ViralScorer
import com.darkrai.app.media.RenderConfig
import com.darkrai.app.network.HttpSupport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.concurrent.TimeUnit

object PipelineNotification {
    const val CHANNEL_ID = "darkrai_pipeline"
    const val NOTIF_ID = 4042

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_pipeline_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_pipeline_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildForegroundInfo(context: Context, title: String, content: String, progress: Int): ForegroundInfo {
        ensureChannel(context)
        val notification: Notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notification)
        }
    }
}

class RenderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as DarkraiApp).container
        val dao = container.db.dao()
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val job = dao.getJobById(jobId) ?: return Result.failure()

        runCatching {
            setForeground(PipelineNotification.buildForegroundInfo(applicationContext, "Darkrai Rendering", job.title, 2))
        }

        dao.updateJobStatus(jobId, QueueStatus.RENDERING.name, 2, null)
        var tempDriveFile: File? = null
        val progressScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        return try {
            val inputUri: Uri = if (job.sourceType == VideoSourceType.DRIVE.name && !job.driveFileId.isNullOrBlank()) {
                val rawDir = File(applicationContext.cacheDir, "drive_raw").apply { mkdirs() }
                val rawTarget = File(rawDir, "${job.driveFileId}.mp4")
                tempDriveFile = rawTarget
                var lastPct = -1
                container.googleDriveApi.downloadFile(job.driveFileId, rawTarget) { pct ->
                    val scaled = (pct * 0.25f).toInt().coerceIn(0, 25)
                    if (scaled != lastPct) {
                        lastPct = scaled
                        progressScope.launch {
                            dao.updateJobStatus(jobId, QueueStatus.RENDERING.name, scaled, null)
                        }
                    }
                }.getOrThrow()
                Uri.fromFile(rawTarget)
            } else {
                Uri.parse(job.sourceUri)
            }

            val watermarkPath = if (job.watermarkEnabled && !job.watermarkPresetId.isNullOrBlank()) {
                dao.getLogoPresetById(job.watermarkPresetId)?.pngOutputPath
            } else null

            val exportDir = File(applicationContext.filesDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, "darkrai_${job.id}.mp4")

            val aspect = runCatching { AspectPreset.valueOf(job.aspectPreset) }.getOrDefault(AspectPreset.VERTICAL_9_16)
            val effect = runCatching { EffectPreset.valueOf(job.effectPreset) }.getOrDefault(EffectPreset.CLEAN)
            val anchor = runCatching { WatermarkAnchor.valueOf(job.watermarkAnchor) }.getOrDefault(WatermarkAnchor.BOTTOM_RIGHT)

            val config = RenderConfig(
                inputUri = inputUri,
                outputFile = outFile,
                aspectPreset = aspect,
                effectPreset = effect,
                trimStartMs = job.trimStartMs,
                trimEndMs = if (job.trimEndMs > job.trimStartMs) job.trimEndMs else Long.MAX_VALUE,
                speed = job.speed,
                muteAudio = job.muteAudio,
                targetHeight = job.targetHeight,
                watermarkPngPath = watermarkPath,
                watermarkAnchor = anchor,
                watermarkScale = job.watermarkScale,
                watermarkAlpha = job.watermarkAlpha
            )

            var lastRenderPct = -1
            val rendered = container.videoEngine.render(config) { pct ->
                val base = if (job.sourceType == VideoSourceType.DRIVE.name) 25 else 0
                val scaled = (base + ((pct * (100 - base)) / 100)).coerceIn(0, 99)
                if (scaled != lastRenderPct) {
                    lastRenderPct = scaled
                    progressScope.launch {
                        dao.updateJobStatus(jobId, QueueStatus.RENDERING.name, scaled, null)
                    }
                }
            }

            tempDriveFile?.let { if (it.exists()) it.delete() }

            val settings = container.settingsStore.settingsFlow.first()
            val topHooks = dao.getTopPerformingSnapshots(5).map { it.hookText }.filter { it.isNotBlank() }
            val scored = if (job.viralScore > 0) {
                job.viralScore
            } else {
                ViralScorer.computeDeterministicAudit(
                    hookText = job.hookText.ifBlank { job.title },
                    transcript = job.transcriptText,
                    hashtags = job.hashtags,
                    durationMs = job.durationMs,
                    seoScore = job.seoScore,
                    topHistoricalHooks = topHooks
                ).totalScore
            }

            val autoApprove = ViralScorer.shouldAutoApprove(
                score = scored,
                threshold = settings.autoApproveThreshold,
                enabled = settings.autoApproveEnabled
            )
            val nextStatus = if (autoApprove) QueueStatus.SCHEDULED else QueueStatus.PENDING
            val scheduleAt = if (autoApprove) {
                System.currentTimeMillis() + TimeUnit.HOURS.toMillis(settings.defaultScheduleHours.toLong())
            } else null

            val updated = job.copy(
                renderedPath = rendered.absolutePath,
                cachedLocalPath = null,
                status = nextStatus.name,
                progress = 100,
                errorMessage = null,
                viralScore = scored,
                scheduledAtMs = scheduleAt,
                updatedAtMs = System.currentTimeMillis()
            )
            dao.upsertJob(updated)

            if (autoApprove) {
                PipelineScheduler.schedulePublish(applicationContext, jobId, settings.defaultScheduleHours * 60L)
            }
            Result.success()
        } catch (t: Throwable) {
            tempDriveFile?.let { if (it.exists()) it.delete() }
            dao.updateJobStatus(jobId, QueueStatus.FAILED.name, 0, t.message ?: "Render failed")
            Result.failure()
        } finally {
            progressScope.cancel()
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
    }
}

class PublishWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as DarkraiApp).container
        val dao = container.db.dao()
        val vault = container.vault
        val jobId = inputData.getString(RenderWorker.KEY_JOB_ID) ?: return Result.failure()
        val job = dao.getJobById(jobId) ?: return Result.failure()

        val videoPath = job.renderedPath ?: return fail(dao, jobId, "Rendered video not found.")
        val videoFile = File(videoPath)
        if (!videoFile.exists()) return fail(dao, jobId, "Rendered video file was deleted.")

        runCatching {
            setForeground(PipelineNotification.buildForegroundInfo(applicationContext, "Darkrai Publishing", job.title, 10))
        }
        dao.updateJobStatus(jobId, QueueStatus.UPLOADING.name, 10, null)

        val targetIds = runCatching {
            HttpSupport.json.decodeFromString<List<String>>(job.targetAccountIdsJson)
        }.getOrDefault(emptyList())

        val accounts = dao.getAccounts().filter { acc ->
            acc.enabled && (targetIds.isEmpty() || acc.id in targetIds)
        }
        if (accounts.isEmpty()) {
            return fail(dao, jobId, "No enabled target accounts selected. Add accounts in Vault.")
        }

        val snap = vault.snapshot.value
        val tags = job.hashtags.split(Regex("\\s+")).filter { it.startsWith("#") }
        val existingLinks = runCatching {
            HttpSupport.json.decodeFromString<List<PublishedLink>>(job.publishedLinksJson)
        }.getOrDefault(emptyList()).toMutableList()
        val errors = mutableListOf<String>()

        accounts.forEachIndexed { index, account ->
            val token = vault.getAccountToken(account.vaultTokenKey).ifBlank {
                if (account.platform == SocialPlatform.YOUTUBE.name) container.googleDriveApi.getValidAccessToken()
                else snap.metaUserToken
            }
            val result = when (account.platform) {
                SocialPlatform.YOUTUBE.name -> {
                    val baseTitle = job.ytTitle.ifBlank { job.hookText.ifBlank { job.title } }
                    val finalTitle = if (job.aspectPreset == AspectPreset.VERTICAL_9_16.name && "#shorts" !in baseTitle.lowercase()) {
                        "$baseTitle #Shorts".take(98)
                    } else baseTitle
                    val desc = job.ytDescription.ifBlank { "${job.hookText}\n\n${job.hashtags}".trim() }
                    container.youtubeApi.uploadResumableVideo(token, videoFile, finalTitle, desc, tags)
                }
                SocialPlatform.INSTAGRAM.name -> {
                    val caption = job.igCaption.ifBlank { "${job.hookText}\n\n${job.hashtags}".trim() }
                    container.metaApi.publishInstagramReel(
                        igUserId = account.externalAccountId,
                        accessToken = token,
                        videoFile = videoFile,
                        caption = caption,
                        cloudinaryCloud = snap.cloudinaryCloudName,
                        cloudinaryPreset = snap.cloudinaryUnsignedPreset
                    )
                }
                SocialPlatform.FACEBOOK.name -> {
                    val caption = job.fbCaption.ifBlank { "${job.hookText}\n\n${job.hashtags}".trim() }
                    container.metaApi.publishFacebookReel(
                        pageId = account.externalAccountId,
                        pageAccessToken = token,
                        videoFile = videoFile,
                        description = caption
                    )
                }
                else -> kotlin.Result.failure(IllegalArgumentException("Unknown platform ${account.platform}"))
            }

            result.fold(
                onSuccess = { uploaded ->
                    val platformEnum = runCatching { SocialPlatform.valueOf(account.platform) }.getOrDefault(SocialPlatform.YOUTUBE)
                    existingLinks += PublishedLink(
                        accountId = account.id,
                        platform = platformEnum,
                        handle = account.handle,
                        remotePostId = uploaded.remotePostId,
                        url = uploaded.url
                    )
                    dao.upsertAnalytics(
                        AnalyticsSnapshotEntity(
                            videoJobId = job.id,
                            accountId = account.id,
                            platform = account.platform,
                            remotePostId = uploaded.remotePostId,
                            title = job.title,
                            hookText = job.hookText.ifBlank { job.title }
                        )
                    )
                },
                onFailure = { err ->
                    errors += "${account.handle}: ${err.message ?: "Failed"}"
                }
            )
            val pct = (((index + 1) * 100) / accounts.size).coerceIn(10, 99)
            dao.updateJobStatus(jobId, QueueStatus.UPLOADING.name, pct, errors.joinToString(" | ").ifBlank { null })
        }

        val finalStatus = if (existingLinks.isNotEmpty()) QueueStatus.PUBLISHED else QueueStatus.FAILED
        val updated = job.copy(
            status = finalStatus.name,
            progress = if (finalStatus == QueueStatus.PUBLISHED) 100 else 0,
            errorMessage = errors.joinToString(" | ").ifBlank { null },
            publishedLinksJson = HttpSupport.json.encodeToString(existingLinks),
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertJob(updated)
        return if (finalStatus == QueueStatus.PUBLISHED) Result.success() else Result.failure()
    }

    private suspend fun fail(dao: DarkraiDao, jobId: String, msg: String): Result {
        dao.updateJobStatus(jobId, QueueStatus.FAILED.name, 0, msg)
        return Result.failure()
    }
}

class AnalyticsSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as DarkraiApp).container
        return container.repository.syncAnalytics().fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() }
        )
    }
}

object PipelineScheduler {
    private const val UNIQUE_RENDER_QUEUE = "darkrai_sequential_render"
    private const val UNIQUE_PUBLISH_QUEUE = "darkrai_sequential_publish"

    private val networkConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun enqueueRender(context: Context, jobId: String) {
        val request = OneTimeWorkRequestBuilder<RenderWorker>()
            .setInputData(workDataOf(RenderWorker.KEY_JOB_ID to jobId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_RENDER_QUEUE,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun enqueuePublishNow(context: Context, jobId: String) {
        val request = OneTimeWorkRequestBuilder<PublishWorker>()
            .setInputData(workDataOf(RenderWorker.KEY_JOB_ID to jobId))
            .setConstraints(networkConstraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_PUBLISH_QUEUE,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun schedulePublish(context: Context, jobId: String, delayMinutes: Long) {
        val request = OneTimeWorkRequestBuilder<PublishWorker>()
            .setInputData(workDataOf(RenderWorker.KEY_JOB_ID to jobId))
            .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
            .setConstraints(networkConstraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "darkrai_scheduled_$jobId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelScheduled(context: Context, jobId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("darkrai_scheduled_$jobId")
    }

    fun enqueueAnalyticsSync(context: Context) {
        val request = OneTimeWorkRequestBuilder<AnalyticsSyncWorker>()
            .setConstraints(networkConstraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "darkrai_analytics_sync",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
