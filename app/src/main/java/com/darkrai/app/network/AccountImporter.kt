package com.darkrai.app.network

import com.darkrai.app.data.local.DarkraiDao
import com.darkrai.app.data.model.SocialPlatform
import com.darkrai.app.data.DarkraiRepository
import com.darkrai.app.security.EncryptedVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/**
 * Turns a real Google or Facebook login into posting accounts.
 * After the user signs in, this reads the YouTube channel, the Facebook pages and the
 * Instagram business accounts that the login can post to, and adds the new ones.
 */
class AccountImporter(
    private val dao: DarkraiDao,
    private val repository: DarkraiRepository,
    private val vault: EncryptedVault,
    private val googleDriveApi: GoogleAuthAndDriveApi
) {

    suspend fun syncFromLogins(): List<String> = withContext(Dispatchers.IO) {
        val messages = mutableListOf<String>()
        runCatching { importYouTube(messages) }
        runCatching { importMeta(messages) }
        messages
    }

    private suspend fun importYouTube(messages: MutableList<String>) {
        val token = googleDriveApi.getValidAccessToken()
        if (token.isBlank()) return
        val url = "https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true"
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        HttpSupport.client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                messages += "YouTube channel read failed (${res.code})."
                return
            }
            val text = res.body?.string().orEmpty()
            val item = HttpSupport.json.parseToJsonElement(text).jsonObject["items"]?.jsonArray
                ?.firstOrNull()?.jsonObject ?: run {
                messages += "This Google account has no YouTube channel."
                return
            }
            val snippet = item["snippet"]?.jsonObject
            val channelId = item["id"]?.jsonPrimitive?.content.orEmpty()
            val title = snippet?.get("title")?.jsonPrimitive?.content.orEmpty()
            val customUrl = snippet?.get("customUrl")?.jsonPrimitive?.content.orEmpty()
            if (channelId.isBlank()) return
            if (dao.getAccounts().any { it.externalAccountId == channelId }) {
                messages += "YouTube channel already linked: $title"
                return
            }
            repository.addManualAccount(
                platform = SocialPlatform.YOUTUBE,
                handle = customUrl.ifBlank { title.ifBlank { channelId } },
                displayName = title.ifBlank { "YouTube channel" },
                externalId = channelId,
                accessToken = token
            ).fold(
                onSuccess = { messages += "Added YouTube account: ${it.handle}" },
                onFailure = { messages += "YouTube channel found, but adding it failed: ${it.message}" }
            )
        }
    }

    private suspend fun importMeta(messages: MutableList<String>) {
        val userToken = vault.getSecret(EncryptedVault.KEY_META_USER_TOKEN)
        if (userToken.isBlank()) return
        val url = "https://graph.facebook.com/v22.0/me/accounts" +
            "?fields=id,name,access_token,instagram_business_account{id,username}" +
            "&limit=50&access_token=$userToken"
        val data = HttpSupport.client.newCall(Request.Builder().url(url).build()).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                messages += "Facebook page read failed (${res.code}): ${text.take(160)}"
                return
            }
            HttpSupport.json.parseToJsonElement(text).jsonObject["data"]?.jsonArray.orEmpty()
        }
        if (data.isEmpty()) {
            messages += "This Facebook login has no Page. Make a Page, then log in again."
            return
        }

        var added = 0
        data.forEach { el ->
            val page = el.jsonObject
            val pageId = page["id"]?.jsonPrimitive?.content.orEmpty()
            val pageName = page["name"]?.jsonPrimitive?.content.orEmpty()
            val pageToken = page["access_token"]?.jsonPrimitive?.content.orEmpty()
            if (pageId.isBlank() || pageToken.isBlank()) return@forEach

            added += addIfNew(
                platform = SocialPlatform.FACEBOOK,
                handle = pageName.ifBlank { "Page $pageId" },
                displayName = pageName.ifBlank { "Facebook Page" },
                externalId = pageId,
                token = pageToken
            )

            val ig = page["instagram_business_account"]?.jsonObject
            val igId = ig?.get("id")?.jsonPrimitive?.content.orEmpty()
            if (igId.isNotBlank()) {
                val igUser = ig?.get("username")?.jsonPrimitive?.content.orEmpty()
                added += addIfNew(
                    platform = SocialPlatform.INSTAGRAM,
                    handle = if (igUser.isNotBlank()) "@$igUser" else "IG $igId",
                    displayName = if (igUser.isNotBlank()) "@$igUser" else pageName,
                    externalId = igId,
                    token = pageToken
                )
            }
        }
        messages += if (added > 0) "Linked $added Facebook/Instagram account(s) from your login."
        else "Your Facebook and Instagram accounts are already linked."
    }

    private suspend fun addIfNew(
        platform: SocialPlatform,
        handle: String,
        displayName: String,
        externalId: String,
        token: String
    ): Int {
        if (dao.getAccounts().any { it.externalAccountId == externalId }) return 0
        return repository.addManualAccount(platform, handle, displayName, externalId, token)
            .fold(onSuccess = { 1 }, onFailure = { 0 })
    }
}
