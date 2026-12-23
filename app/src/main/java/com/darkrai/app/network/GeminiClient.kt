package com.darkrai.app.network

import com.darkrai.app.data.model.AiEditPlan
import com.darkrai.app.data.model.SeoPackage
import com.darkrai.app.data.model.VaultSnapshot
import com.darkrai.app.data.model.ViralAudit
import com.darkrai.app.domain.AiPlanParser
import com.darkrai.app.domain.ViralScorer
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

class GeminiClient(private val vault: EncryptedVault) {

    private suspend fun callGenerateContent(systemPrompt: String, userPrompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val snap = vault.snapshot.value
                require(snap.geminiApiKey.isNotBlank()) { "Gemini API key not configured." }
                val model = snap.geminiModel.ifBlank { VaultSnapshot.DEFAULT_GEMINI_MODEL }
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=${snap.geminiApiKey}"
                val payload = buildJsonObject {
                    put("systemInstruction", buildJsonObject {
                        putJsonArray("parts") {
                            addJsonObject { put("text", systemPrompt) }
                        }
                    })
                    putJsonArray("contents") {
                        addJsonObject {
                            put("role", "user")
                            putJsonArray("parts") {
                                addJsonObject { put("text", userPrompt) }
                            }
                        }
                    }
                    put("generationConfig", buildJsonObject {
                        put("temperature", 0.65)
                    })
                }.toString()

                val req = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(HttpSupport.jsonMediaType))
                    .build()

                HttpSupport.client.newCall(req).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("Gemini error (${res.code}): $text")
                    val root = HttpSupport.json.parseToJsonElement(text).jsonObject
                    val candidateText = root["candidates"]?.jsonArray
                        ?.firstOrNull()?.jsonObject
                        ?.get("content")?.jsonObject
                        ?.get("parts")?.jsonArray
                        ?.firstOrNull()?.jsonObject
                        ?.get("text")?.jsonPrimitive?.content
                    candidateText?.takeIf { it.isNotBlank() } ?: error("Empty Gemini response")
                }
            }
        }

    suspend fun chat(
        userMessage: String,
        niche: String,
        topHooks: List<String>
    ): String {
        val hooksLine = if (topHooks.isNotEmpty()) topHooks.joinToString(" | ") else "None synced yet"
        val system = "You are Darkrai, a concise personal short-form video assistant for niche '$niche'. " +
            "Top performing hooks so far: $hooksLine. Reply cleanly in practical creator terms."
        return callGenerateContent(system, userMessage).getOrElse {
            val hookTip = topHooks.firstOrNull()?.let { " Your best hook so far is \"$it\" — try a fresh twist on that structure." }.orEmpty()
            "Offline Mode (add a free Gemini API key in Vault for live AI): For '$niche', focus on a 3–6 word pattern-interrupt hook in the first 1.5s, keep pacing tight at 1.05x–1.2x, and finish with a loop or single question CTA.$hookTip"
        }
    }

    suspend fun generateEditPlan(instruction: String, durationMs: Long): AiEditPlan {
        val system = """
            Convert the user's editing request into STRICT JSON only (no markdown explanation):
            {"aspect":"VERTICAL_9_16|SQUARE_1_1|LANDSCAPE_16_9|ORIGINAL","effect":"CLEAN|DARKRAI_NOIR|WARM_CINEMA|TEAL_ORANGE|POP_BOOST|CRISP_VLOG|VINTAGE_FADE|NIGHT_PULSE","speed":1.0,"trimStartMs":0,"trimEndMs":0,"mute":false,"targetHeight":1080,"reason":"short reason"}
            Rules: speed must be between 0.75 and 2.0. Clip duration is ${durationMs}ms. Set trimEndMs=0 to keep to the end.
        """.trimIndent()
        return callGenerateContent(system, instruction).fold(
            onSuccess = { AiPlanParser.parseEditPlan(it) },
            onFailure = { AiPlanParser.parseEditPlanFromKeywords(instruction) }
        )
    }

    suspend fun generateSeoPackage(topic: String, niche: String, transcript: String): SeoPackage {
        val system = """
            Output STRICT JSON only for a short-form video SEO package:
            {"hooks":["h1","h2","h3"],"ytTitle":"...","ytDescription":"...","igCaption":"...","fbCaption":"...","hashtags":["#shorts"],"keywords":["kw"],"seoScore":86}
        """.trimIndent()
        val prompt = "Topic: $topic\nNiche: $niche\nTranscript: ${transcript.take(1600)}"
        return callGenerateContent(system, prompt).fold(
            onSuccess = { raw ->
                val parsed = AiPlanParser.parseSeoPackage(raw)
                if (parsed.usedFallback || parsed.hooks.isEmpty()) {
                    ViralScorer.computeDeterministicSeo(topic, niche)
                } else parsed
            },
            onFailure = { ViralScorer.computeDeterministicSeo(topic, niche) }
        )
    }

    suspend fun auditAndCritique(
        hookText: String,
        transcript: String,
        hashtags: String,
        durationMs: Long,
        seoScore: Int,
        niche: String,
        topHooks: List<String>
    ): ViralAudit {
        val system = """
            You are Darkrai Viral Caretaker for niche '$niche'. Output STRICT JSON only:
            {"hookScore":85,"retentionScore":82,"seoScore":80,"timingScore":78,"bestPostingTime":"7:30 PM","transcriptCritique":"exact trim/pacing suggestion","fixes":[{"title":"...","detail":"...","impact":"High|Medium|Low"}],"suggestedEditPlan":{"aspect":"VERTICAL_9_16","effect":"POP_BOOST","speed":1.15,"trimStartMs":0,"trimEndMs":0,"mute":false,"targetHeight":1080,"reason":"..."}}
        """.trimIndent()
        val prompt = buildString {
            appendLine("Hook: $hookText")
            appendLine("DurationMs: $durationMs")
            appendLine("Hashtags: $hashtags")
            appendLine("Current SEO score: $seoScore")
            appendLine("Top historical hooks: ${topHooks.joinToString(" | ")}")
            appendLine("Transcript: ${transcript.take(2200)}")
        }
        return callGenerateContent(system, prompt).fold(
            onSuccess = { raw ->
                val parsed = AiPlanParser.parseViralAudit(raw)
                if (parsed.usedFallback) {
                    ViralScorer.computeDeterministicAudit(hookText, transcript, hashtags, durationMs, seoScore, topHooks)
                } else parsed
            },
            onFailure = {
                ViralScorer.computeDeterministicAudit(hookText, transcript, hashtags, durationMs, seoScore, topHooks)
            }
        )
    }
}
