package com.darkrai.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class AspectPreset(val label: String, val ratioLabel: String) {
    VERTICAL_9_16("9:16", "Reels / Shorts"),
    SQUARE_1_1("1:1", "Square"),
    LANDSCAPE_16_9("16:9", "Widescreen"),
    ORIGINAL("Original", "Source")
}

@Serializable
enum class EffectPreset(val label: String, val swatchHex: String) {
    CLEAN("Clean", "#E4E4E7"),
    DARKRAI_NOIR("Darkrai Noir", "#18181B"),
    WARM_CINEMA("Warm Cinema", "#EA580C"),
    TEAL_ORANGE("Teal & Orange", "#0D9488"),
    POP_BOOST("Pop Boost", "#E11D48"),
    CRISP_VLOG("Crisp Vlog", "#3B82F6"),
    VINTAGE_FADE("Vintage Fade", "#A16207"),
    NIGHT_PULSE("Night Pulse", "#4F46E5")
}

@Serializable
enum class WatermarkAnchor(
    val label: String,
    val bgX: Float,
    val bgY: Float,
    val overlayX: Float,
    val overlayY: Float
) {
    TOP_LEFT("Top Left", -0.88f, 0.88f, -1f, 1f),
    TOP_RIGHT("Top Right", 0.88f, 0.88f, 1f, 1f),
    BOTTOM_LEFT("Bottom Left", -0.88f, -0.88f, -1f, -1f),
    BOTTOM_RIGHT("Bottom Right", 0.88f, -0.88f, 1f, -1f),
    CENTER("Center", 0f, 0f, 0f, 0f)
}

@Serializable
enum class LogoShape(val label: String) {
    NONE("None"),
    PILL("Pill"),
    BOX("Box"),
    OUTLINE("Outline"),
    CIRCLE_BADGE("Circle")
}

@Serializable
enum class LogoEmblem(val label: String) {
    NONE("None"),
    CRESCENT("Crescent"),
    BOLT("Bolt"),
    PLAY("Play"),
    CROWN("Crown"),
    STAR("Star")
}

@Serializable
enum class QueueStatus(val label: String) {
    BATCH("Batch"),
    PENDING("Pending"),
    RENDERING("Rendering"),
    SCHEDULED("Scheduled"),
    UPLOADING("Uploading"),
    PUBLISHED("Published"),
    FAILED("Failed")
}

@Serializable
enum class SocialPlatform(val label: String, val shortLabel: String) {
    YOUTUBE("YouTube Shorts", "YT"),
    INSTAGRAM("Instagram Reels", "IG"),
    FACEBOOK("Facebook Reels", "FB")
}

@Serializable
enum class VideoSourceType {
    LOCAL,
    DRIVE
}

@Serializable
data class AiEditPlan(
    val aspect: String = AspectPreset.VERTICAL_9_16.name,
    val effect: String = EffectPreset.CLEAN.name,
    val speed: Float = 1.0f,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val mute: Boolean = false,
    val targetHeight: Int = 1080,
    val reason: String = ""
) {
    fun resolveAspect(): AspectPreset =
        AspectPreset.entries.firstOrNull {
            it.name.equals(aspect, ignoreCase = true) ||
                it.label.equals(aspect, ignoreCase = true) ||
                (aspect.contains("9") && it == AspectPreset.VERTICAL_9_16) ||
                (aspect.contains("16") && it == AspectPreset.LANDSCAPE_16_9) ||
                (aspect.contains("1:1") && it == AspectPreset.SQUARE_1_1)
        } ?: AspectPreset.VERTICAL_9_16

    fun resolveEffect(): EffectPreset =
        EffectPreset.entries.firstOrNull {
            it.name.equals(effect, ignoreCase = true) ||
                it.label.equals(effect, ignoreCase = true) ||
                it.name.replace("_", "").equals(effect.replace(" ", "").replace("_", ""), ignoreCase = true)
        } ?: EffectPreset.CLEAN

    fun clampedSpeed(): Float = speed.coerceIn(0.75f, 2.0f)
    fun clampedHeight(): Int = if (targetHeight <= 720) 720 else 1080
}

@Serializable
data class SeoPackage(
    val hooks: List<String> = emptyList(),
    val ytTitle: String = "",
    val ytDescription: String = "",
    val igCaption: String = "",
    val fbCaption: String = "",
    val hashtags: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val seoScore: Int = 0,
    val usedFallback: Boolean = false
)

@Serializable
data class TranscriptSegment(
    val startSec: Double = 0.0,
    val endSec: Double = 0.0,
    val text: String = ""
)

@Serializable
data class TranscriptResult(
    val fullText: String,
    val segments: List<TranscriptSegment>,
    val language: String = "en"
)

@Serializable
data class ViralFixItem(
    val title: String,
    val detail: String,
    val impact: String = "Medium"
)

@Serializable
data class ViralAudit(
    val hookScore: Int = 0,
    val retentionScore: Int = 0,
    val seoScore: Int = 0,
    val timingScore: Int = 0,
    val totalScore: Int = 0,
    val bestPostingTime: String = "7:30 PM",
    val transcriptCritique: String = "",
    val fixes: List<ViralFixItem> = emptyList(),
    val suggestedEditPlan: AiEditPlan? = null,
    val usedFallback: Boolean = false
)

@Serializable
data class DriveFolderItem(
    val id: String,
    val name: String
)

@Serializable
data class DriveFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long = 0L,
    val modifiedTime: String = ""
)

@Serializable
data class PublishedLink(
    val accountId: String,
    val platform: SocialPlatform,
    val handle: String,
    val remotePostId: String,
    val url: String
)

data class VaultSnapshot(
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val groqApiKey: String = "",
    val googleClientId: String = "",
    val googleAccessToken: String = "",
    val googleRefreshToken: String = "",
    val googleTokenExpiryMs: Long = 0L,
    val metaAppId: String = "",
    val metaUserToken: String = "",
    val cloudinaryCloudName: String = "",
    val cloudinaryUnsignedPreset: String = "",
    val driveFolderId: String = "",
    val driveFolderName: String = "",
    val creatorNiche: String = "AI Shorts & Tech Automation",
    val pinConfigured: Boolean = false,
    val biometricEnabled: Boolean = false,
    val lockOnLaunch: Boolean = false
) {
    val isGoogleConnected: Boolean
        get() = googleAccessToken.isNotBlank() || googleRefreshToken.isNotBlank()
    val isMetaConnected: Boolean
        get() = metaUserToken.isNotBlank()
    val hasGemini: Boolean
        get() = geminiApiKey.isNotBlank()
    val hasGroq: Boolean
        get() = groqApiKey.isNotBlank()

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
    }
}

data class StudioDraft(
    val sourceType: VideoSourceType = VideoSourceType.LOCAL,
    val sourceUri: String = "",
    val sourceTitle: String = "",
    val driveFileId: String? = null,
    val driveFileName: String? = null,
    val durationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val aspectPreset: AspectPreset = AspectPreset.VERTICAL_9_16,
    val effectPreset: EffectPreset = EffectPreset.CLEAN,
    val speed: Float = 1.0f,
    val muteAudio: Boolean = false,
    val targetHeight: Int = 1080,
    val watermarkEnabled: Boolean = true,
    val watermarkPresetId: String? = null,
    val watermarkAnchor: WatermarkAnchor = WatermarkAnchor.BOTTOM_RIGHT,
    val watermarkScale: Float = 0.28f,
    val watermarkAlpha: Float = 0.90f,
    val selectedAccountIds: Set<String> = emptySet(),
    val hookText: String = "",
    val ytTitle: String = "",
    val ytDescription: String = "",
    val igCaption: String = "",
    val fbCaption: String = "",
    val hashtags: String = "",
    val seoKeywords: String = "",
    val seoScore: Int = 0
)

data class LogoDraft(
    val editingId: String? = null,
    val name: String = "Main Brand",
    val handleText: String = "@VoltOmni",
    val subtitle: String = "DARKRAI",
    val shape: LogoShape = LogoShape.PILL,
    val emblem: LogoEmblem = LogoEmblem.BOLT,
    val customImagePath: String? = null,
    val bgColorHex: String = "#09090B",
    val accentColorHex: String = "#E11D48",
    val textColorHex: String = "#FFFFFF",
    val opacity: Float = 0.92f,
    val scale: Float = 0.28f,
    val anchor: WatermarkAnchor = WatermarkAnchor.BOTTOM_RIGHT
)
