package com.darkrai.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.darkrai.app.data.model.VaultSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class EncryptedVault(context: Context) {

    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val vaultFile: File = File(context.filesDir, "vault/darkrai_vault.enc").apply {
        parentFile?.mkdirs()
    }

    private val _snapshot = MutableStateFlow(readSnapshotLocked())
    val snapshot: StateFlow<VaultSnapshot> = _snapshot.asStateFlow()

    fun getSecret(key: String): String = synchronized(lock) {
        readMapLocked()[key].orEmpty()
    }

    fun putSecret(key: String, value: String) = synchronized(lock) {
        val map = readMapLocked().toMutableMap()
        if (value.isBlank()) map.remove(key) else map[key] = value.trim()
        writeMapLocked(map)
        _snapshot.value = buildSnapshot(map)
    }

    fun putSecrets(entries: Map<String, String>) = synchronized(lock) {
        val map = readMapLocked().toMutableMap()
        entries.forEach { (k, v) ->
            if (v.isBlank()) map.remove(k) else map[k] = v.trim()
        }
        writeMapLocked(map)
        _snapshot.value = buildSnapshot(map)
    }

    fun removeSecret(key: String) = synchronized(lock) {
        val map = readMapLocked().toMutableMap()
        map.remove(key)
        writeMapLocked(map)
        _snapshot.value = buildSnapshot(map)
    }

    fun setPin(newPin: String): Boolean = synchronized(lock) {
        if (!PinHasher.isValidPinFormat(newPin)) return false
        val salt = PinHasher.generateSaltBase64()
        val hash = PinHasher.hashPinBase64(newPin, salt)
        val map = readMapLocked().toMutableMap()
        map[KEY_PIN_SALT] = salt
        map[KEY_PIN_HASH] = hash
        map[KEY_LOCK_ON_LAUNCH] = "true"
        writeMapLocked(map)
        _snapshot.value = buildSnapshot(map)
        true
    }

    fun clearPin() = synchronized(lock) {
        val map = readMapLocked().toMutableMap()
        map.remove(KEY_PIN_SALT)
        map.remove(KEY_PIN_HASH)
        map[KEY_LOCK_ON_LAUNCH] = "false"
        map[KEY_BIOMETRIC_ENABLED] = "false"
        writeMapLocked(map)
        _snapshot.value = buildSnapshot(map)
    }

    fun verifyPin(inputPin: String): Boolean = synchronized(lock) {
        val map = readMapLocked()
        PinHasher.verifyPin(
            inputPin = inputPin,
            expectedHashBase64 = map[KEY_PIN_HASH].orEmpty(),
            saltBase64 = map[KEY_PIN_SALT].orEmpty()
        )
    }

    fun isPinConfigured(): Boolean = synchronized(lock) {
        val map = readMapLocked()
        !map[KEY_PIN_HASH].isNullOrBlank() && !map[KEY_PIN_SALT].isNullOrBlank()
    }

    fun isLockEnabled(): Boolean = synchronized(lock) {
        val map = readMapLocked()
        val pinSet = !map[KEY_PIN_HASH].isNullOrBlank()
        pinSet && map[KEY_LOCK_ON_LAUNCH] == "true"
    }

    fun isBiometricEnabled(): Boolean = synchronized(lock) {
        val map = readMapLocked()
        isLockEnabled() && map[KEY_BIOMETRIC_ENABLED] == "true"
    }

    fun setBiometricEnabled(enabled: Boolean) = synchronized(lock) {
        val map = readMapLocked().toMutableMap()
        map[KEY_BIOMETRIC_ENABLED] = (enabled && isPinConfigured()).toString()
        writeMapLocked(map)
        _snapshot.value = buildSnapshot(map)
    }

    fun saveAccountToken(accountId: String, token: String) {
        putSecret("account_token_$accountId", token)
    }

    fun getAccountToken(vaultTokenKey: String): String = getSecret(vaultTokenKey)

    fun saveOAuthPkceVerifier(verifier: String, state: String) {
        putSecrets(mapOf(KEY_OAUTH_VERIFIER to verifier, KEY_OAUTH_STATE to state))
    }

    fun getOAuthPkceVerifier(): String = getSecret(KEY_OAUTH_VERIFIER)
    fun getOAuthState(): String = getSecret(KEY_OAUTH_STATE)
    fun clearOAuthPkce() = synchronized(lock) {
        val map = readMapLocked().toMutableMap()
        map.remove(KEY_OAUTH_VERIFIER)
        map.remove(KEY_OAUTH_STATE)
        writeMapLocked(map)
    }

    private fun readSnapshotLocked(): VaultSnapshot = buildSnapshot(readMapLocked())

    private fun buildSnapshot(map: Map<String, String>): VaultSnapshot {
        val pinSet = !map[KEY_PIN_HASH].isNullOrBlank() && !map[KEY_PIN_SALT].isNullOrBlank()
        return VaultSnapshot(
            geminiApiKey = map[KEY_GEMINI_API_KEY].orEmpty(),
            geminiModel = map[KEY_GEMINI_MODEL]?.ifBlank { VaultSnapshot.DEFAULT_GEMINI_MODEL }
                ?: VaultSnapshot.DEFAULT_GEMINI_MODEL,
            groqApiKey = map[KEY_GROQ_API_KEY].orEmpty(),
            googleClientId = map[KEY_GOOGLE_CLIENT_ID].orEmpty(),
            googleAccessToken = map[KEY_GOOGLE_ACCESS_TOKEN].orEmpty(),
            googleRefreshToken = map[KEY_GOOGLE_REFRESH_TOKEN].orEmpty(),
            googleTokenExpiryMs = map[KEY_GOOGLE_TOKEN_EXPIRY]?.toLongOrNull() ?: 0L,
            metaAppId = map[KEY_META_APP_ID].orEmpty(),
            metaUserToken = map[KEY_META_USER_TOKEN].orEmpty(),
            cloudinaryCloudName = map[KEY_CLOUDINARY_CLOUD].orEmpty(),
            cloudinaryUnsignedPreset = map[KEY_CLOUDINARY_PRESET].orEmpty(),
            driveFolderId = map[KEY_DRIVE_FOLDER_ID].orEmpty(),
            driveFolderName = map[KEY_DRIVE_FOLDER_NAME].orEmpty(),
            creatorNiche = map[KEY_CREATOR_NICHE]?.ifBlank { "AI Shorts & Tech Automation" }
                ?: "AI Shorts & Tech Automation",
            pinConfigured = pinSet,
            biometricEnabled = pinSet && map[KEY_BIOMETRIC_ENABLED] == "true",
            lockOnLaunch = pinSet && map[KEY_LOCK_ON_LAUNCH] == "true"
        )
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun readMapLocked(): Map<String, String> {
        if (!vaultFile.exists()) return emptyMap()
        return runCatching {
            val payload = vaultFile.readBytes()
            if (payload.size <= GCM_IV_LENGTH) return emptyMap()
            val iv = payload.copyOfRange(0, GCM_IV_LENGTH)
            val ciphertext = payload.copyOfRange(GCM_IV_LENGTH, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            json.decodeFromString<Map<String, String>>(plain)
        }.getOrElse {
            emptyMap()
        }
    }

    private fun writeMapLocked(map: Map<String, String>) {
        vaultFile.parentFile?.mkdirs()
        val plain = json.encodeToString(map).toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        val output = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, output, 0, iv.size)
        System.arraycopy(encrypted, 0, output, iv.size, encrypted.size)
        val tmp = File(vaultFile.parentFile, "${vaultFile.name}.tmp")
        tmp.writeBytes(output)
        if (!tmp.renameTo(vaultFile)) {
            vaultFile.writeBytes(output)
            tmp.delete()
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "darkrai_vault_aes256_gcm"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128

        const val KEY_GEMINI_API_KEY = "gemini_api_key"
        const val KEY_GEMINI_MODEL = "gemini_model"
        const val KEY_GROQ_API_KEY = "groq_api_key"
        const val KEY_GOOGLE_CLIENT_ID = "google_client_id"
        const val KEY_GOOGLE_ACCESS_TOKEN = "google_access_token"
        const val KEY_GOOGLE_REFRESH_TOKEN = "google_refresh_token"
        const val KEY_GOOGLE_TOKEN_EXPIRY = "google_token_expiry"
        const val KEY_META_APP_ID = "meta_app_id"
        const val KEY_META_USER_TOKEN = "meta_user_token"
        const val KEY_CLOUDINARY_CLOUD = "cloudinary_cloud"
        const val KEY_CLOUDINARY_PRESET = "cloudinary_preset"
        const val KEY_DRIVE_FOLDER_ID = "drive_folder_id"
        const val KEY_DRIVE_FOLDER_NAME = "drive_folder_name"
        const val KEY_CREATOR_NICHE = "creator_niche"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        const val KEY_LOCK_ON_LAUNCH = "lock_on_launch"
        private const val KEY_OAUTH_VERIFIER = "oauth_pkce_verifier"
        private const val KEY_OAUTH_STATE = "oauth_pkce_state"
    }
}
