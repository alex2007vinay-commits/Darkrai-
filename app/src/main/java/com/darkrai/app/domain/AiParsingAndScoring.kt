package com.darkrai.app.domain

import com.darkrai.app.data.model.AiEditPlan
import com.darkrai.app.data.model.AspectPreset
import com.darkrai.app.data.model.EffectPreset
import com.darkrai.app.data.model.SeoPackage
import com.darkrai.app.data.model.ViralAudit
import com.darkrai.app.data.model.ViralFixItem
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.roundToInt

object AiPlanParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        val unfenced = fenceRegex.find(trimmed)?.groupValues?.get(1)?.trim() ?: trimmed
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        return if (start in 0 until end) {
            unfenced.substring(start, end + 1)
        } else {
            unfenced
        }
    }

    fun parseEditPlan(raw: String): AiEditPlan {
        val candidate = extractJsonObject(raw)
        val parsed = runCatching {
            json.decodeFromString<AiEditPlan>(candidate)
        }.getOrElse {
            return parseEditPlanFromKeywords(raw)
        }
        return parsed.copy(
            aspect = parsed.resolveAspect().name,
            effect = parsed.resolveEffect().name,
            speed = parsed.clampedSpeed(),
            trimStartMs = parsed.trimStartMs.coerceAtLeast(0L),
            trimEndMs = parsed.trimEndMs.coerceAtLeast(0L),
            targetHeight = parsed.clampedHeight()
        )
    }

    fun parseEditPlanFromKeywords(instruction: String): AiEditPlan {
        val lower = instruction.lowercase()
        val aspect = when {
            "16:9" in lower || "landscape" in lower || "youtube video" in lower -> AspectPreset.LANDSCAPE_16_9
            "1:1" in lower || "square" in lower -> AspectPreset.SQUARE_1_1
            "original" in lower -> AspectPreset.ORIGINAL
            else -> AspectPreset.VERTICAL_9_16
        }
        val effect = when {
            "noir" in lower || "black and white" in lower || "b&w" in lower -> EffectPreset.DARKRAI_NOIR
            "warm" in lower || "cinema" in lower || "golden" in lower -> EffectPreset.WARM_CINEMA
            "teal" in lower || "orange" in lower -> EffectPreset.TEAL_ORANGE
            "pop" in lower || "vibrant" in lower || "boost" in lower -> EffectPreset.POP_BOOST
            "vlog" in lower || "crisp" in lower -> EffectPreset.CRISP_VLOG
            "vintage" in lower || "retro" in lower || "fade" in lower -> EffectPreset.VINTAGE_FADE
            "night" in lower || "neon" in lower || "pulse" in lower || "cyber" in lower -> EffectPreset.NIGHT_PULSE
            else -> EffectPreset.CLEAN
        }
        val speedMatch = Regex("([0-2]\\.[0-9]{1,2})\\s*x").find(lower)
        val speed = when {
            speedMatch != null -> speedMatch.groupValues[1].toFloatOrNull()?.coerceIn(0.75f, 2.0f) ?: 1.0f
            "fast" in lower || "speed up" in lower || "snappy" in lower -> 1.25f
            "slow" in lower -> 0.85f
            else -> 1.0f
        }
        val trimStart = Regex("(?:trim|cut|skip)\\s*(?:first)?\\s*(\\d+)\\s*s").find(lower)
            ?.groupValues?.get(1)?.toLongOrNull()?.times(1000L) ?: 0L
        val mute = "mute" in lower || "no audio" in lower || "silent" in lower
        val height = if ("720" in lower) 720 else 1080
        return AiEditPlan(
            aspect = aspect.name,
            effect = effect.name,
            speed = speed,
            trimStartMs = trimStart,
            trimEndMs = 0L,
            mute = mute,
            targetHeight = height,
            reason = "Matched locally from keywords (offline mode)."
        )
    }

    fun parseSeoPackage(raw: String): SeoPackage {
        val candidate = extractJsonObject(raw)
        val parsed = runCatching {
            json.decodeFromString<SeoPackage>(candidate)
        }.getOrNull() ?: return SeoPackage(usedFallback = true)
        return parsed.copy(
            seoScore = parsed.seoScore.coerceIn(0, 100),
            hashtags = parsed.hashtags.map { tag ->
                val clean = tag.trim()
                if (clean.startsWith("#")) clean else "#$clean"
            }.filter { it.length > 1 }.distinct()
        )
    }

    fun parseViralAudit(raw: String): ViralAudit {
        val candidate = extractJsonObject(raw)
        val parsed = runCatching {
            json.decodeFromString<ViralAudit>(candidate)
        }.getOrNull() ?: return ViralAudit(usedFallback = true)
        val hook = parsed.hookScore.coerceIn(0, 100)
        val retention = parsed.retentionScore.coerceIn(0, 100)
        val seo = parsed.seoScore.coerceIn(0, 100)
        val timing = parsed.timingScore.coerceIn(0, 100)
        val total = ViralScorer.computeScore(hook, retention, seo, timing)
        return parsed.copy(
            hookScore = hook,
            retentionScore = retention,
            seoScore = seo,
            timingScore = timing,
            totalScore = total,
            suggestedEditPlan = parsed.suggestedEditPlan?.let {
                it.copy(
                    aspect = it.resolveAspect().name,
                    effect = it.resolveEffect().name,
                    speed = it.clampedSpeed(),
                    targetHeight = it.clampedHeight()
                )
            }
        )
    }
}

object ViralScorer {
    fun computeScore(hook: Int, retention: Int, seo: Int, timing: Int): Int {
        val weighted = hook.coerceIn(0, 100) * 0.35 +
            retention.coerceIn(0, 100) * 0.35 +
            seo.coerceIn(0, 100) * 0.20 +
            timing.coerceIn(0, 100) * 0.10
        return weighted.roundToInt().coerceIn(0, 100)
    }

    fun shouldAutoApprove(score: Int, threshold: Int, enabled: Boolean): Boolean =
        enabled && threshold in 1..100 && score >= threshold

    fun computeDeterministicSeo(topic: String, niche: String): SeoPackage {
        val cleanTopic = topic.trim().ifBlank { niche.ifBlank { "short video" } }
        val baseSlug = cleanTopic.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), "")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 }
            .take(3)
        val tags = (listOf("#shorts", "#reels", "#viral") + baseSlug.map { "#$it" }).distinct().take(8)
        val keywords = (listOf(cleanTopic, niche, "mobile creator", "viral hook") + baseSlug).distinct().take(8)
        val hooks = listOf(
            "Stop scrolling — nobody tells you this about $cleanTopic",
            "I tried $cleanTopic so you don't waste hours doing it wrong",
            "The 10-second fix for $cleanTopic that actually works"
        )
        return SeoPackage(
            hooks = hooks,
            ytTitle = "$cleanTopic Explained in 10 Seconds #Shorts".take(95),
            ytDescription = "${hooks[0]}.\n\nBuilt for $niche creators. Save this clip and comment your setup below.\n\n${tags.joinToString(" ")}",
            igCaption = "${hooks[1]}.\nDrop \"GUIDE\" in comments if you want part 2.\n\n${tags.joinToString(" ")}",
            fbCaption = "${hooks[2]}.\nFollow for daily $niche clips!\n\n${tags.joinToString(" ")}",
            hashtags = tags,
            keywords = keywords,
            seoScore = 76,
            usedFallback = true
        )
    }

    fun computeDeterministicAudit(
        hookText: String,
        transcript: String,
        hashtags: String,
        durationMs: Long,
        seoScore: Int,
        topHistoricalHooks: List<String>
    ): ViralAudit {
        val hookTrim = hookText.trim()
        val powerWords = listOf("stop", "secret", "mistake", "never", "how", "why", "hack", "fix", "nobody", "before")
        var hook = 56
        if (hookTrim.length in 18..75) hook += 14
        if (hookTrim.any { it.isDigit() }) hook += 7
        if ('?' in hookTrim || '!' in hookTrim) hook += 5
        if (powerWords.any { it in hookTrim.lowercase() }) hook += 10
        val topTokens = topHistoricalHooks
            .flatMap { it.lowercase().split(Regex("[^a-z0-9]+")) }
            .filter { it.length >= 4 }
            .toSet()
        if (topTokens.any { it in hookTrim.lowercase() }) hook += 6

        var retention = 62
        when (durationMs / 1000L) {
            in 8..22 -> retention += 24
            in 23..45 -> retention += 18
            in 46..60 -> retention += 12
            in 1..7 -> retention += 6
            else -> if (durationMs > 60_000L) retention -= 4
        }
        val words = transcript.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size >= 15) retention += 6

        val tagCount = hashtags.split(Regex("\\s+")).count { it.startsWith("#") }
        val resolvedSeo = if (seoScore > 0) seoScore else (52 + (tagCount.coerceAtMost(8) * 5))
        val timing = 78

        val fixes = mutableListOf<ViralFixItem>()
        if (hookTrim.length < 18) {
            fixes += ViralFixItem("Strengthen opening hook", "Aim for 4–12 punchy words in the first 1.5 seconds.", "High")
        }
        if (durationMs > 45_000L) {
            fixes += ViralFixItem("Tighten clip pacing", "Try trimming pauses or bumping speed to 1.15x–1.25x.", "High")
        }
        if (tagCount < 3) {
            fixes += ViralFixItem("Add niche hashtags", "Include 3–6 focused hashtags across YouTube, IG, and FB.", "Medium")
        }
        if (transcript.isBlank()) {
            fixes += ViralFixItem("Extract & transcribe audio", "Add Groq Whisper API key in Vault to unlock transcript cuts.", "Low")
        }
        if (fixes.isEmpty()) {
            fixes += ViralFixItem("Ready for peak slot", "Schedule near 7:30 PM IST for strongest Shorts/Reels velocity.", "Low")
        }

        val total = computeScore(hook, retention, resolvedSeo, timing)
        val critique = if (transcript.isNotBlank()) {
            "Offline pacing check: ${words.size} words detected. Cut any opening filler before the first hook word and boost contrast slightly."
        } else {
            "Offline audit complete using duration, hook clarity, and hashtag density. Add Gemini/Groq keys in Vault for deep AI critiques."
        }

        return ViralAudit(
            hookScore = hook.coerceIn(0, 100),
            retentionScore = retention.coerceIn(0, 100),
            seoScore = resolvedSeo.coerceIn(0, 100),
            timingScore = timing,
            totalScore = total,
            bestPostingTime = "7:30 PM",
            transcriptCritique = critique,
            fixes = fixes,
            suggestedEditPlan = AiEditPlan(
                aspect = AspectPreset.VERTICAL_9_16.name,
                effect = if (durationMs in 1..25_000L) EffectPreset.POP_BOOST.name else EffectPreset.CRISP_VLOG.name,
                speed = if (durationMs > 40_000L) 1.15f else 1.0f,
                reason = "Offline Viral Caretaker pacing preset"
            ),
            usedFallback = true
        )
    }
}

object HexColorParser {
    fun parseArgb(hex: String, fallback: Int): Int {
        val clean = hex.trim().removePrefix("#")
        return runCatching {
            when (clean.length) {
                6 -> (0xFF000000L or clean.toLong(16)).toInt()
                8 -> clean.toLong(16).toInt()
                else -> fallback
            }
        }.getOrDefault(fallback)
    }

    fun isValidHex(hex: String): Boolean {
        val clean = hex.trim().removePrefix("#")
        return (clean.length == 6 || clean.length == 8) && clean.all {
            it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F'
        }
    }
}

object TimeFormatters {
    fun formatMs(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L)) / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatCompactCount(value: Long): String {
        val v = value.coerceAtLeast(0L)
        return when {
            v >= 1_000_000L -> String.format(Locale.US, "%.1fM", v / 1_000_000.0)
            v >= 1_000L -> String.format(Locale.US, "%.1fK", v / 1_000.0)
            else -> v.toString()
        }
    }

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L)
        return when {
            b >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", b / 1_073_741_824.0)
            b >= 1_048_576L -> String.format(Locale.US, "%.1f MB", b / 1_048_576.0)
            b >= 1_024L -> String.format(Locale.US, "%.0f KB", b / 1_024.0)
            else -> "$b B"
        }
    }
}
