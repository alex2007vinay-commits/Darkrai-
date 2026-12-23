package com.darkrai.app.network

import com.darkrai.app.data.model.DriveFileItem
import com.darkrai.app.data.model.DriveFolderItem
import com.darkrai.app.security.EncryptedVault
import com.darkrai.app.security.OAuthPkce
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class GoogleAuthAndDriveApi(private val vault: EncryptedVault) {

    suspend fun exchangeAuthCode(code: String, codeVerifier: String, clientId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = FormBody.Builder()
                    .add("client_id", clientId)
                    .add("code", code)
                    .add("code_verifier", codeVerifier)
                    .add("redirect_uri", OAuthPkce.REDIRECT_URI)
                    .add("grant_type", "authorization_code")
                    .build()
                val req = Request.Builder()
                    .url("https://oauth2.googleapis.com/token")
                    .post(body)
                    .build()
                HttpSupport.client.newCall(req).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("Google token error (${res.code}): $text")
                    val obj = HttpSupport.json.parseToJsonElement(text).jsonObject
                    val access = obj["access_token"]?.jsonPrimitive?.content.orEmpty()
                    val refresh = obj["refresh_token"]?.jsonPrimitive?.content.orEmpty()
                    val expiresIn = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L
                    val updates = mutableMapOf(
                        EncryptedVault.KEY_GOOGLE_ACCESS_TOKEN to access,
                        EncryptedVault.KEY_GOOGLE_TOKEN_EXPIRY to (System.currentTimeMillis() + (expiresIn - 60) * 1000L).toString()
                    )
                    if (refresh.isNotBlank()) updates[EncryptedVault.KEY_GOOGLE_REFRESH_TOKEN] = refresh
                    vault.putSecrets(updates)
                }
            }
        }

    suspend fun getValidAccessToken(): String = withContext(Dispatchers.IO) {
        val snap = vault.snapshot.value
        val now = System.currentTimeMillis()
        if (snap.googleAccessToken.isNotBlank() && (snap.googleTokenExpiryMs == 0L || now < snap.googleTokenExpiryMs)) {
            return@withContext snap.googleAccessToken
        }
        if (snap.googleRefreshToken.isBlank() || snap.googleClientId.isBlank()) {
            return@withContext snap.googleAccessToken
        }
        val body = FormBody.Builder()
            .add("client_id", snap.googleClientId)
            .add("refresh_token", snap.googleRefreshToken)
            .add("grant_type", "refresh_token")
            .build()
        val req = Request.Builder()
            .url("https://oauth2.googleapis.com/token")
            .post(body)
            .build()
        HttpSupport.client.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) return@withContext snap.googleAccessToken
            val obj = HttpSupport.json.parseToJsonElement(text).jsonObject
            val access = obj["access_token"]?.jsonPrimitive?.content.orEmpty()
            val expiresIn = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L
            if (access.isNotBlank()) {
                vault.putSecrets(
                    mapOf(
                        EncryptedVault.KEY_GOOGLE_ACCESS_TOKEN to access,
                        EncryptedVault.KEY_GOOGLE_TOKEN_EXPIRY to (System.currentTimeMillis() + (expiresIn - 60) * 1000L).toString()
                    )
                )
                return@withContext access
            }
            snap.googleAccessToken
        }
    }

    suspend fun listFolders(): Result<List<DriveFolderItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getValidAccessToken()
            require(token.isNotBlank()) { "Connect Google OAuth first in Vault." }
            val query = URLEncoder.encode(
                "mimeType='application/vnd.google-apps.folder' and trashed=false",
                StandardCharsets.UTF_8.name()
            )
            val url = "https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name)&pageSize=50&orderBy=name"
            val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
            HttpSupport.client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Drive folders error (${res.code}): $text")
                val files = HttpSupport.json.parseToJsonElement(text).jsonObject["files"]?.jsonArray ?: return@use emptyList()
                files.mapNotNull { elem ->
                    val o = elem.jsonObject
                    val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val name = o["name"]?.jsonPrimitive?.content ?: "Folder"
                    DriveFolderItem(id, name)
                }
            }
        }
    }

    suspend fun listVideos(folderId: String?): Result<List<DriveFileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getValidAccessToken()
            require(token.isNotBlank()) { "Connect Google OAuth first in Vault." }
            val qRaw = if (!folderId.isNullOrBlank()) {
                "'$folderId' in parents and mimeType contains 'video/' and trashed=false"
            } else {
                "mimeType contains 'video/' and trashed=false"
            }
            val query = URLEncoder.encode(qRaw, StandardCharsets.UTF_8.name())
            val url = "https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name,mimeType,size,modifiedTime)&pageSize=50&orderBy=modifiedTime%20desc"
            val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
            HttpSupport.client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Drive list error (${res.code}): $text")
                val files = HttpSupport.json.parseToJsonElement(text).jsonObject["files"]?.jsonArray ?: return@use emptyList()
                files.mapNotNull { elem ->
                    val o = elem.jsonObject
                    val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    DriveFileItem(
                        id = id,
                        name = o["name"]?.jsonPrimitive?.content ?: "clip.mp4",
                        mimeType = o["mimeType"]?.jsonPrimitive?.content ?: "video/mp4",
                        sizeBytes = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                        modifiedTime = o["modifiedTime"]?.jsonPrimitive?.content.orEmpty()
                    )
                }
            }
        }
    }

    suspend fun downloadFile(
        fileId: String,
        targetFile: File,
        onProgress: (Int) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getValidAccessToken()
            require(token.isNotBlank()) { "Google access token missing." }
            targetFile.parentFile?.mkdirs()
            val url = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
            val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
            HttpSupport.client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Drive download error (${res.code})")
                val body = res.body ?: error("Empty Drive download body")
                val total = body.contentLength()
                var copied = 0L
                val buf = ByteArray(64 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            copied += read
                            if (total > 0L) onProgress(((copied * 100L) / total).toInt().coerceIn(0, 99))
                        }
                    }
                }
                onProgress(100)
                targetFile
            }
        }
    }
}
