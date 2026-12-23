package com.darkrai.app.network

import com.darkrai.app.data.local.AnalyticsSnapshotEntity
import com.darkrai.app.data.local.SocialAccountEntity
import com.darkrai.app.data.model.SocialPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.RandomAccessFile

data class UploadResult(
    val remotePostId: String,
    val url: String
)

class YouTubeApiClient {

    suspend fun uploadResumableVideo(
        accessToken: String,
        videoFile: File,
        title: String,
        description: String,
        tags: List<String>,
        privacyStatus: String = "public",
        onProgress: (Int) -> Unit = {}
    ): Result<UploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "YouTube access token missing." }
            require(videoFile.exists() && videoFile.length() > 0L) { "Rendered video missing." }

            val metadata = buildJsonObject {
                put("snippet", buildJsonObject {
                    put("title", title.take(98).ifBlank { "Darkrai Short #Shorts" })
                    put("description", description)
                    put("categoryId", "22")
                    putJsonArray("tags") {
                        tags.take(12).forEach { tag ->
                            val clean = tag.removePrefix("#").trim()
                            if (clean.isNotBlank()) add(JsonPrimitive(clean))
                        }
                    }
                })
                put("status", buildJsonObject {
                    put("privacyStatus", privacyStatus)
                    put("selfDeclaredMadeForKids", false)
                })
            }.toString()

            val fileLength = videoFile.length()
            val initReq = Request.Builder()
                .url("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
                .header("Authorization", "Bearer $accessToken")
                .header("X-Upload-Content-Type", "video/mp4")
                .header("X-Upload-Content-Length", fileLength.toString())
                .post(metadata.toRequestBody(HttpSupport.jsonMediaType))
                .build()

            val uploadUrl = HttpSupport.client.newCall(initReq).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("YouTube init error (${res.code}): $text")
                res.header("Location") ?: error("YouTube did not return resumable Location header.")
            }

            val chunkSize = 2 * 1024 * 1024
            val buffer = ByteArray(chunkSize)
            var offset = 0L
            var videoId = ""

            RandomAccessFile(videoFile, "r").use { raf ->
                while (offset < fileLength) {
                    val toRead = minOf(chunkSize.toLong(), fileLength - offset).toInt()
                    raf.seek(offset)
                    raf.readFully(buffer, 0, toRead)
                    val endByte = offset + toRead - 1

                    val chunkBody = buffer.copyOf(toRead).toRequestBody("video/mp4".toMediaType())
                    val putReq = Request.Builder()
                        .url(uploadUrl)
                        .header("Authorization", "Bearer $accessToken")
                        .header("Content-Range", "bytes $offset-$endByte/$fileLength")
                        .put(chunkBody)
                        .build()

                    HttpSupport.client.newCall(putReq).execute().use { res ->
                        val bodyText = res.body?.string().orEmpty()
                        if (res.code == 308) {
                            offset += toRead
                            onProgress(((offset * 100L) / fileLength).toInt().coerceIn(0, 99))
                        } else if (res.isSuccessful) {
                            offset += toRead
                            videoId = runCatching {
                                HttpSupport.json.parseToJsonElement(bodyText).jsonObject["id"]?.jsonPrimitive?.content.orEmpty()
                            }.getOrDefault("")
                            onProgress(100)
                        } else {
                            error("YouTube upload failed (${res.code}): $bodyText")
                        }
                    }
                }
            }

            require(videoId.isNotBlank()) { "YouTube upload finished without video ID." }
            UploadResult(videoId, "https://youtube.com/shorts/$videoId")
        }
    }

    suspend fun syncChannelSnapshots(
        account: SocialAccountEntity,
        accessToken: String
    ): Result<List<AnalyticsSnapshotEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "YouTube access token missing." }
            val channelUrl = if (account.externalAccountId.isNotBlank()) {
                "https://www.googleapis.com/youtube/v3/channels?part=contentDetails&id=${account.externalAccountId}"
            } else {
                "https://www.googleapis.com/youtube/v3/channels?part=contentDetails&mine=true"
            }
            val playlistId = HttpSupport.client.newCall(
                Request.Builder().url(channelUrl).header("Authorization", "Bearer $accessToken").build()
            ).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("YT channel error (${res.code}): $text")
                HttpSupport.json.parseToJsonElement(text).jsonObject["items"]?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("contentDetails")?.jsonObject
                    ?.get("relatedPlaylists")?.jsonObject?.get("uploads")?.jsonPrimitive?.content.orEmpty()
            }
            if (playlistId.isBlank()) return@runCatching emptyList()

            val itemsUrl = "https://www.googleapis.com/youtube/v3/playlistItems?part=contentDetails&playlistId=$playlistId&maxResults=15"
            val videoIds = HttpSupport.client.newCall(
                Request.Builder().url(itemsUrl).header("Authorization", "Bearer $accessToken").build()
            ).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@use emptyList()
                HttpSupport.json.parseToJsonElement(text).jsonObject["items"]?.jsonArray
                    ?.mapNotNull { it.jsonObject["contentDetails"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content }
                    .orEmpty()
            }
            if (videoIds.isEmpty()) return@runCatching emptyList()

            val statsUrl = "https://www.googleapis.com/youtube/v3/videos?part=snippet,statistics&id=${videoIds.joinToString(",")}"
            HttpSupport.client.newCall(
                Request.Builder().url(statsUrl).header("Authorization", "Bearer $accessToken").build()
            ).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@use emptyList()
                val items = HttpSupport.json.parseToJsonElement(text).jsonObject["items"]?.jsonArray ?: return@use emptyList()
                items.mapNotNull { el ->
                    val o = el.jsonObject
                    val vid = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val snippet = o["snippet"]?.jsonObject
                    val stats = o["statistics"]?.jsonObject
                    val views = stats?.get("viewCount")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                    val likes = stats?.get("likeCount")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                    val comments = stats?.get("commentCount")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                    val title = snippet?.get("title")?.jsonPrimitive?.content.orEmpty()
                    val engagement = if (views > 0L) ((likes + comments) * 100f) / views else 0f
                    AnalyticsSnapshotEntity(
                        accountId = account.id,
                        platform = SocialPlatform.YOUTUBE.name,
                        remotePostId = vid,
                        title = title,
                        hookText = title.substringBefore("#").trim(),
                        views = views,
                        avgWatchPct = if (views > 0L) 68f else 0f,
                        engagementPct = engagement.coerceAtMost(100f),
                        likes = likes,
                        comments = comments,
                        shares = 0L
                    )
                }
            }
        }
    }
}
