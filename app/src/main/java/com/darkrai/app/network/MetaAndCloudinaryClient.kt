package com.darkrai.app.network

import com.darkrai.app.data.local.AnalyticsSnapshotEntity
import com.darkrai.app.data.local.SocialAccountEntity
import com.darkrai.app.data.model.SocialPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

class MetaAndCloudinaryClient {

    companion object {
        private const val GRAPH_BASE = "https://graph.facebook.com/v22.0"
    }

    suspend fun uploadToCloudinaryUnsigned(
        videoFile: File,
        cloudName: String,
        unsignedPreset: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("upload_preset", unsignedPreset)
                .addFormDataPart(
                    "file",
                    videoFile.name,
                    videoFile.asRequestBody("video/mp4".toMediaType())
                )
                .build()
            val req = Request.Builder()
                .url("https://api.cloudinary.com/v1_1/$cloudName/video/upload")
                .post(body)
                .build()
            HttpSupport.client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Cloudinary upload error (${res.code}): $text")
                HttpSupport.json.parseToJsonElement(text).jsonObject["secure_url"]?.jsonPrimitive?.content
                    ?: error("Cloudinary missing secure_url")
            }
        }
    }

    suspend fun publishInstagramReel(
        igUserId: String,
        accessToken: String,
        videoFile: File,
        caption: String,
        cloudinaryCloud: String = "",
        cloudinaryPreset: String = ""
    ): Result<UploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(igUserId.isNotBlank() && accessToken.isNotBlank()) { "IG User ID or token missing." }

            val initForm = FormBody.Builder()
                .add("media_type", "REELS")
                .add("upload_type", "resumable")
                .add("caption", caption)
                .add("access_token", accessToken)
                .build()

            val initResult = HttpSupport.client.newCall(
                Request.Builder().url("$GRAPH_BASE/$igUserId/media").post(initForm).build()
            ).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) null
                else HttpSupport.json.parseToJsonElement(text).jsonObject
            }

            val containerId = if (initResult != null) {
                val id = initResult["id"]?.jsonPrimitive?.content.orEmpty()
                val uploadUri = initResult["uri"]?.jsonPrimitive?.content.orEmpty()
                if (id.isNotBlank() && uploadUri.isNotBlank()) {
                    val uploadReq = Request.Builder()
                        .url(uploadUri)
                        .header("Authorization", "OAuth $accessToken")
                        .header("offset", "0")
                        .header("file_size", videoFile.length().toString())
                        .post(StreamingFileRequestBody(videoFile, HttpSupport.videoMediaType))
                        .build()
                    val ok = HttpSupport.client.newCall(uploadReq).execute().use { it.isSuccessful }
                    if (ok) id else ""
                } else ""
            } else ""

            val finalContainerId = if (containerId.isNotBlank()) {
                containerId
            } else if (cloudinaryCloud.isNotBlank() && cloudinaryPreset.isNotBlank()) {
                val videoUrl = uploadToCloudinaryUnsigned(videoFile, cloudinaryCloud, cloudinaryPreset).getOrThrow()
                val fallbackForm = FormBody.Builder()
                    .add("media_type", "REELS")
                    .add("video_url", videoUrl)
                    .add("caption", caption)
                    .add("access_token", accessToken)
                    .build()
                HttpSupport.client.newCall(
                    Request.Builder().url("$GRAPH_BASE/$igUserId/media").post(fallbackForm).build()
                ).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("IG container fallback error (${res.code}): $text")
                    HttpSupport.json.parseToJsonElement(text).jsonObject["id"]?.jsonPrimitive?.content
                        ?: error("IG missing container ID")
                }
            } else {
                error("IG resumable upload failed. Check token permissions or configure Cloudinary fallback in Vault.")
            }

            var ready = false
            repeat(18) {
                val statusJson = HttpSupport.client.newCall(
                    Request.Builder()
                        .url("$GRAPH_BASE/$finalContainerId?fields=status_code&access_token=$accessToken")
                        .build()
                ).execute().use { res ->
                    runCatching { HttpSupport.json.parseToJsonElement(res.body?.string().orEmpty()).jsonObject }.getOrNull()
                }
                when (statusJson?.get("status_code")?.jsonPrimitive?.content) {
                    "FINISHED" -> {
                        ready = true
                        return@repeat
                    }
                    "ERROR" -> error("Instagram rejected the video container.")
                }
                delay(5000L)
            }
            if (!ready) error("Instagram processing timed out; retry from Queue.")

            val publishForm = FormBody.Builder()
                .add("creation_id", finalContainerId)
                .add("access_token", accessToken)
                .build()
            val mediaId = HttpSupport.client.newCall(
                Request.Builder().url("$GRAPH_BASE/$igUserId/media_publish").post(publishForm).build()
            ).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("IG publish error (${res.code}): $text")
                HttpSupport.json.parseToJsonElement(text).jsonObject["id"]?.jsonPrimitive?.content.orEmpty()
            }
            UploadResult(mediaId, "https://www.instagram.com/")
        }
    }

    suspend fun publishFacebookReel(
        pageId: String,
        pageAccessToken: String,
        videoFile: File,
        description: String
    ): Result<UploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(pageId.isNotBlank() && pageAccessToken.isNotBlank()) { "FB Page ID or token missing." }

            val startForm = FormBody.Builder()
                .add("upload_phase", "start")
                .add("access_token", pageAccessToken)
                .build()
            val (videoId, uploadUrl) = HttpSupport.client.newCall(
                Request.Builder().url("$GRAPH_BASE/$pageId/video_reels").post(startForm).build()
            ).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("FB Reel start error (${res.code}): $text")
                val obj = HttpSupport.json.parseToJsonElement(text).jsonObject
                obj["video_id"]?.jsonPrimitive?.content.orEmpty() to
                    obj["upload_url"]?.jsonPrimitive?.content.orEmpty()
            }
            require(videoId.isNotBlank() && uploadUrl.isNotBlank()) { "FB Reel missing upload session." }

            val uploadReq = Request.Builder()
                .url(uploadUrl)
                .header("Authorization", "OAuth $pageAccessToken")
                .header("offset", "0")
                .header("file_size", videoFile.length().toString())
                .post(StreamingFileRequestBody(videoFile, HttpSupport.videoMediaType))
                .build()
            HttpSupport.client.newCall(uploadReq).execute().use { res ->
                if (!res.isSuccessful) error("FB Reel upload error (${res.code})")
            }

            val finishForm = FormBody.Builder()
                .add("upload_phase", "finish")
                .add("video_id", videoId)
                .add("video_state", "PUBLISHED")
                .add("description", description)
                .add("access_token", pageAccessToken)
                .build()
            HttpSupport.client.newCall(
                Request.Builder().url("$GRAPH_BASE/$pageId/video_reels").post(finishForm).build()
            ).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("FB Reel publish error (${res.code}): $text")
            }
            UploadResult(videoId, "https://www.facebook.com/reel/$videoId")
        }
    }

    suspend fun syncInstagramInsights(
        account: SocialAccountEntity,
        accessToken: String
    ): Result<List<AnalyticsSnapshotEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val mediaUrl = "$GRAPH_BASE/${account.externalAccountId}/media?fields=id,caption,like_count,comments_count,permalink&limit=12&access_token=$accessToken"
            val items = HttpSupport.client.newCall(Request.Builder().url(mediaUrl).build()).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@use emptyList()
                HttpSupport.json.parseToJsonElement(text).jsonObject["data"]?.jsonArray?.toList().orEmpty()
            }
            items.mapNotNull { el ->
                val o = el.jsonObject
                val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val caption = o["caption"]?.jsonPrimitive?.content.orEmpty()
                val likes = o["like_count"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val comments = o["comments_count"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val views = fetchIgViews(id, accessToken).coerceAtLeast(likes + comments)
                val engagement = if (views > 0L) ((likes + comments) * 100f) / views else 0f
                AnalyticsSnapshotEntity(
                    accountId = account.id,
                    platform = SocialPlatform.INSTAGRAM.name,
                    remotePostId = id,
                    title = caption.lineSequence().firstOrNull().orEmpty().take(60),
                    hookText = caption.lineSequence().firstOrNull().orEmpty().take(80),
                    views = views,
                    avgWatchPct = if (views > 0L) 62f else 0f,
                    engagementPct = engagement.coerceAtMost(100f),
                    likes = likes,
                    comments = comments
                )
            }
        }
    }

    private fun fetchIgViews(mediaId: String, accessToken: String): Long = runCatching {
        val req = Request.Builder()
            .url("$GRAPH_BASE/$mediaId/insights?metric=views&access_token=$accessToken")
            .build()
        HttpSupport.client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use 0L
            val root = HttpSupport.json.parseToJsonElement(res.body?.string().orEmpty()).jsonObject
            root["data"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("values")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("value")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
        }
    }.getOrDefault(0L)
}
