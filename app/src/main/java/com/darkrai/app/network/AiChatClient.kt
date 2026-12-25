package com.darkrai.app.network

import com.darkrai.app.data.model.VaultSnapshot
import com.darkrai.app.security.EncryptedVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class ChatTurn(
    val role: String,
    val content: String
)

data class ChatReply(
    val text: String,
    val provider: String
)

/**
 * Real chat client. It answers any question with a live model.
 * Order: Gemini, then Groq, then OpenAI. The first provider with a saved key answers.
 * There is no canned reply: if no key works, the caller gets the real error text.
 */
class AiChatClient(private val vault: EncryptedVault) {

    companion object {
        const val DEFAULT_GROQ_CHAT_MODEL = "llama-3.3-70b-versatile"
        const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"
        private const val KEY_OPENAI_API_KEY = "openai_api_key"
    }

    fun availableProviders(snap: VaultSnapshot = vault.snapshot.value): List<String> {
        val list = mutableListOf<String>()
        if (snap.geminiApiKey.isNotBlank()) list += "Gemini"
        if (snap.groqApiKey.isNotBlank()) list += "Groq"
        if (vault.getSecret(KEY_OPENAI_API_KEY).isNotBlank()) list += "OpenAI"
        return list
    }

    suspend fun answer(
        question: String,
        niche: String,
        topHooks: List<String>,
        history: List<ChatTurn> = emptyList()
    ): Result<ChatReply> = withContext(Dispatchers.IO) {
        val snap = vault.snapshot.value
        val system = buildSystemPrompt(niche, topHooks)
        val turns = history
            .filter { it.content.isNotBlank() && (it.role == "user" || it.role == "assistant") }
            .takeLast(12) + ChatTurn("user", question)

        val errors = mutableListOf<String>()

        if (snap.geminiApiKey.isNotBlank()) {
            gemini(snap, system, turns).fold(
                onSuccess = { return@withContext Result.success(ChatReply(it, "Gemini")) },
                onFailure = { errors += "Gemini: ${it.message}" }
            )
        }
        if (snap.groqApiKey.isNotBlank()) {
            groq(snap.groqApiKey, system, turns).fold(
                onSuccess = { return@withContext Result.success(ChatReply(it, "Groq")) },
                onFailure = { errors += "Groq: ${it.message}" }
            )
        }
        val openaiKey = vault.getSecret(KEY_OPENAI_API_KEY)
        if (openaiKey.isNotBlank()) {
            openai(openaiKey, system, turns).fold(
                onSuccess = { return@withContext Result.success(ChatReply(it, "OpenAI")) },
                onFailure = { errors += "OpenAI: ${it.message}" }
            )
        }

        if (errors.isEmpty()) {
            Result.failure(
                IllegalStateException(
                    "No AI key is saved yet. Open Vault and add one free key: " +
                        "Gemini (aistudio.google.com/apikey) or Groq (console.groq.com/keys). " +
                        "Then tap Encrypt & Save Keys and send the question again."
                )
            )
        } else {
            Result.failure(IllegalStateException(errors.joinToString("\n")))
        }
    }

    private fun buildSystemPrompt(niche: String, topHooks: List<String>): String {
        val hooksLine = if (topHooks.isNotEmpty()) topHooks.joinToString(" | ") else "None yet"
        return "You are Darkrai, a helpful AI assistant inside a short-form video studio app. " +
            "Answer every question the user asks, in clear and short sentences. " +
            "You can help with any topic: general knowledge, math, writing, code, ideas, or daily questions. " +
            "The user makes short videos in the niche '$niche'. Their best hooks so far: $hooksLine. " +
            "Use that context only when it helps; never refuse a normal question. " +
            "Keep answers practical and easy to read. Use short paragraphs or a small list."
    }

    private suspend fun gemini(
        snap: VaultSnapshot,
        system: String,
        turns: List<ChatTurn>
    ): Result<String> = runCatching {
        val model = snap.geminiModel.ifBlank { VaultSnapshot.DEFAULT_GEMINI_MODEL }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=${snap.geminiApiKey}"
        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                putJsonArray("parts") { addJsonObject { put("text", system) } }
            })
            putJsonArray("contents") {
                turns.forEach { turn ->
                    addJsonObject {
                        put("role", if (turn.role == "assistant") "model" else "user")
                        putJsonArray("parts") { addJsonObject { put("text", turn.content) } }
                    }
                }
            }
            put("generationConfig", buildJsonObject { put("temperature", 0.7) })
        }.toString()

        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(HttpSupport.jsonMediaType))
            .build()

        HttpSupport.client.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("error ${res.code}: ${text.take(220)}")
            val root = HttpSupport.json.parseToJsonElement(text).jsonObject
            val reply = root["candidates"]?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }
                ?.trim()
            reply?.takeIf { it.isNotBlank() } ?: error("empty reply")
        }
    }

    private suspend fun groq(apiKey: String, system: String, turns: List<ChatTurn>): Result<String> =
        runCatching {
            val payload = openAiStylePayload(DEFAULT_GROQ_CHAT_MODEL, system, turns)
            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .post(payload.toRequestBody(HttpSupport.jsonMediaType))
                .build()
            readOpenAiStyleReply(req)
        }

    private suspend fun openai(apiKey: String, system: String, turns: List<ChatTurn>): Result<String> =
        runCatching {
            val payload = openAiStylePayload(DEFAULT_OPENAI_MODEL, system, turns)
            val req = Request.Builder()
                .url("https://api.openai.com/v1/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .post(payload.toRequestBody(HttpSupport.jsonMediaType))
                .build()
            readOpenAiStyleReply(req)
        }

    private fun openAiStylePayload(model: String, system: String, turns: List<ChatTurn>): String =
        buildJsonObject {
            put("model", model)
            put("temperature", 0.7)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", system)
                }
                turns.forEach { turn ->
                    addJsonObject {
                        put("role", turn.role)
                        put("content", turn.content)
                    }
                }
            }
        }.toString()

    private fun readOpenAiStyleReply(req: Request): String =
        HttpSupport.client.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("error ${res.code}: ${text.take(220)}")
            HttpSupport.json.parseToJsonElement(text).jsonObject["choices"]?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.content
                ?.trim()?.takeIf { it.isNotBlank() } ?: error("empty reply")
        }
}
