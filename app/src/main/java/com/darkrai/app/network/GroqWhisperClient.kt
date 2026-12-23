package com.darkrai.app.network

import com.darkrai.app.data.model.TranscriptResult
import com.darkrai.app.data.model.TranscriptSegment
import com.darkrai.app.media.AudioExtractor
import com.darkrai.app.security.EncryptedVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

class GroqWhisperClient(private val vault: EncryptedVault) {

    suspend fun transcribe(audioFile: File): Result<TranscriptResult> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = vault.snapshot.value.groqApiKey
            require(apiKey.isNotBlank()) { "Add your free Groq API key in Vault first." }
            require(audioFile.exists() && audioFile.length() > 0L) { "Audio track file missing." }
            require(audioFile.length() <= AudioExtractor.MAX_WHISPER_BYTES) {
                "Audio exceeds Groq's 25 MB free limit. Trim clip shorter."
            }

            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("model", "whisper-large-v3-turbo")
                .addFormDataPart("response_format", "verbose_json")
                .addFormDataPart("timestamp_granularities[]", "segment")
                .addFormDataPart(
                    "file",
                    audioFile.name,
                    audioFile.asRequestBody("audio/mp4".toMediaType())
                )
                .build()

            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/audio/transcriptions")
                .header("Authorization", "Bearer $apiKey")
                .post(body)
                .build()

            HttpSupport.client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Groq Whisper error (${res.code}): $text")
                val obj = HttpSupport.json.parseToJsonElement(text).jsonObject
                val fullText = obj["text"]?.jsonPrimitive?.content.orEmpty()
                val lang = obj["language"]?.jsonPrimitive?.content ?: "en"
                val segments = obj["segments"]?.jsonArray?.mapNotNull { el ->
                    val s = el.jsonObject
                    val segText = s["text"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (segText.isBlank()) return@mapNotNull null
                    TranscriptSegment(
                        startSec = s["start"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                        endSec = s["end"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                        text = segText
                    )
                }.orEmpty()
                TranscriptResult(fullText = fullText, segments = segments, language = lang)
            }
        }
    }
}
