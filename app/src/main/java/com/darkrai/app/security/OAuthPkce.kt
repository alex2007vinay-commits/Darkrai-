package com.darkrai.app.security

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class PkceSession(
    val provider: String,
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String
)

data class OAuthCallbackParams(
    val code: String?,
    val accessToken: String?,
    val state: String?,
    val error: String?
)

object OAuthPkce {
    const val REDIRECT_URI = "darkrai://oauth/callback"

    fun createSession(provider: String): PkceSession {
        val random = SecureRandom()
        val verifierBytes = ByteArray(48)
        random.nextBytes(verifierBytes)
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes)
        val stateBytes = ByteArray(16)
        random.nextBytes(stateBytes)
        val state = Base64.getUrlEncoder().withoutPadding().encodeToString(stateBytes)
        val challenge = deriveS256Challenge(verifier)
        return PkceSession(provider, verifier, challenge, state)
    }

    fun deriveS256Challenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildGoogleAuthUrl(clientId: String, session: PkceSession): String {
        val scopes = listOf(
            "https://www.googleapis.com/auth/drive.readonly",
            "https://www.googleapis.com/auth/youtube.upload",
            "https://www.googleapis.com/auth/youtube.readonly"
        ).joinToString(" ")
        return buildString {
            append("https://accounts.google.com/o/oauth2/v2/auth")
            append("?client_id=").append(enc(clientId))
            append("&redirect_uri=").append(enc(REDIRECT_URI))
            append("&response_type=code")
            append("&scope=").append(enc(scopes))
            append("&access_type=offline")
            append("&prompt=consent")
            append("&code_challenge=").append(enc(session.codeChallenge))
            append("&code_challenge_method=S256")
            append("&state=").append(enc(session.state))
        }
    }

    fun buildMetaAuthUrl(appId: String, state: String): String {
        val scopes = listOf(
            "pages_show_list",
            "pages_read_engagement",
            "pages_manage_posts",
            "instagram_basic",
            "instagram_content_publish",
            "instagram_manage_insights"
        ).joinToString(",")
        return buildString {
            append("https://www.facebook.com/v22.0/dialog/oauth")
            append("?client_id=").append(enc(appId))
            append("&redirect_uri=").append(enc(REDIRECT_URI))
            append("&response_type=token")
            append("&scope=").append(enc(scopes))
            append("&state=").append(enc(state))
        }
    }

    fun parseCallback(rawUri: String): OAuthCallbackParams {
        val query = rawUri.substringAfter("?", "").substringBefore("#")
        val fragment = rawUri.substringAfter("#", "")
        val map = mutableMapOf<String, String>()
        listOf(query, fragment).filter { it.isNotBlank() }.forEach { part ->
            part.split("&").forEach { pair ->
                val key = pair.substringBefore("=", "")
                val value = pair.substringAfter("=", "")
                if (key.isNotBlank()) {
                    map[dec(key)] = dec(value)
                }
            }
        }
        return OAuthCallbackParams(
            code = map["code"],
            accessToken = map["access_token"],
            state = map["state"],
            error = map["error_description"] ?: map["error"]
        )
    }

    private fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    private fun dec(value: String): String = URLDecoder.decode(value, StandardCharsets.UTF_8.name())
}
