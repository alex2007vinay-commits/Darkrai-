package com.darkrai.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.darkrai.app.data.model.AspectPreset
import com.darkrai.app.data.model.EffectPreset
import com.darkrai.app.data.model.WatermarkAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class RenderConfig(
    val inputUri: Uri,
    val outputFile: File,
    val aspectPreset: AspectPreset = AspectPreset.VERTICAL_9_16,
    val effectPreset: EffectPreset = EffectPreset.CLEAN,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = Long.MAX_VALUE,
    val speed: Float = 1.0f,
    val muteAudio: Boolean = false,
    val targetHeight: Int = 1080,
    val watermarkPngPath: String? = null,
    val watermarkAnchor: WatermarkAnchor = WatermarkAnchor.BOTTOM_RIGHT,
    val watermarkScale: Float = 0.28f,
    val watermarkAlpha: Float = 0.90f
)

@OptIn(UnstableApi::class)
class VideoTransformerEngine(private val context: Context) {

    suspend fun probeDurationMs(uri: Uri): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "file" && uri.path != null) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun render(
        config: RenderConfig,
        onProgress: (Int) -> Unit = {}
    ): File = withContext(Dispatchers.Main) {
        coroutineScope {
            config.outputFile.parentFile?.mkdirs()
            if (config.outputFile.exists()) config.outputFile.delete()

            val mediaItemBuilder = MediaItem.Builder().setUri(config.inputUri)
            val safeStart = config.trimStartMs.coerceAtLeast(0L)
            val hasTrimEnd = config.trimEndMs in (safeStart + 250L) until Long.MAX_VALUE
            if (safeStart > 0L || hasTrimEnd) {
                val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(safeStart)
                if (hasTrimEnd) {
                    clipBuilder.setEndPositionMs(config.trimEndMs)
                }
                mediaItemBuilder.setClippingConfiguration(clipBuilder.build())
            }

            val videoEffects = buildVideoEffects(config)
            val audioProcessors = buildAudioProcessors(config)

            val editedMediaItem = EditedMediaItem.Builder(mediaItemBuilder.build())
                .setRemoveAudio(config.muteAudio)
                .setEffects(Effects(audioProcessors, videoEffects))
                .build()

            var progressJob: Job? = null

            suspendCancellableCoroutine { cont ->
                val encoderFactory = DefaultEncoderFactory.Builder(context)
                    .setEnableFallback(true)
                    .build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            progressJob?.cancel()
                            onProgress(100)
                            if (cont.isActive) cont.resume(config.outputFile)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            progressJob?.cancel()
                            if (config.outputFile.exists()) config.outputFile.delete()
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    })
                    .build()

                transformer.start(editedMediaItem, config.outputFile.absolutePath)

                progressJob = launch {
                    val holder = ProgressHolder()
                    while (isActive) {
                        val state = transformer.getProgress(holder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(holder.progress.coerceIn(0, 99))
                        }
                        delay(250L)
                    }
                }

                cont.invokeOnCancellation {
                    progressJob?.cancel()
                    transformer.cancel()
                    if (config.outputFile.exists()) config.outputFile.delete()
                }
            }
        }
    }

    private fun buildVideoEffects(config: RenderConfig): List<Effect> {
        val effects = mutableListOf<Effect>()

        val clampedSpeed = config.speed.coerceIn(0.75f, 2.0f)
        if (clampedSpeed != 1.0f) {
            effects += SpeedChangeEffect(clampedSpeed)
        }

        val shortSide = if (config.targetHeight <= 720) 720 else 1080
        val longSide = if (shortSide == 720) 1280 else 1920
        effects += when (config.aspectPreset) {
            AspectPreset.VERTICAL_9_16 -> Presentation.createForWidthAndHeight(
                shortSide, longSide, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )
            AspectPreset.SQUARE_1_1 -> Presentation.createForWidthAndHeight(
                shortSide, shortSide, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )
            AspectPreset.LANDSCAPE_16_9 -> Presentation.createForWidthAndHeight(
                longSide, shortSide, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )
            AspectPreset.ORIGINAL -> Presentation.createForShortSide(shortSide)
        }

        when (config.effectPreset) {
            EffectPreset.CLEAN -> Unit
            EffectPreset.DARKRAI_NOIR -> {
                effects += RgbFilter.createGrayscaleFilter()
                effects += Contrast(0.28f)
            }
            EffectPreset.WARM_CINEMA -> {
                effects += RgbAdjustment.Builder()
                    .setRedScale(1.12f)
                    .setGreenScale(1.02f)
                    .setBlueScale(0.90f)
                    .build()
                effects += Contrast(0.12f)
            }
            EffectPreset.TEAL_ORANGE -> {
                effects += HslAdjustment.Builder().adjustSaturation(18f).build()
                effects += RgbAdjustment.Builder()
                    .setRedScale(1.08f)
                    .setGreenScale(1.02f)
                    .setBlueScale(1.06f)
                    .build()
            }
            EffectPreset.POP_BOOST -> {
                effects += HslAdjustment.Builder().adjustSaturation(28f).adjustLightness(4f).build()
                effects += Contrast(0.18f)
            }
            EffectPreset.CRISP_VLOG -> {
                effects += Contrast(0.15f)
                effects += HslAdjustment.Builder().adjustSaturation(10f).build()
            }
            EffectPreset.VINTAGE_FADE -> {
                effects += RgbAdjustment.Builder()
                    .setRedScale(1.06f)
                    .setGreenScale(1.01f)
                    .setBlueScale(0.86f)
                    .build()
                effects += Contrast(-0.12f)
            }
            EffectPreset.NIGHT_PULSE -> {
                effects += RgbAdjustment.Builder()
                    .setRedScale(0.92f)
                    .setGreenScale(0.96f)
                    .setBlueScale(1.18f)
                    .build()
                effects += Contrast(0.22f)
            }
        }

        config.watermarkPngPath?.let { path ->
            val bitmap = decodeSafeWatermark(path, maxDimension = 512)
            if (bitmap != null) {
                val scale = config.watermarkScale.coerceIn(0.10f, 0.70f)
                val alpha = config.watermarkAlpha.coerceIn(0.15f, 1.0f)
                val anchor = config.watermarkAnchor
                val settings = StaticOverlaySettings.Builder()
                    .setBackgroundFrameAnchor(anchor.bgX, anchor.bgY)
                    .setOverlayFrameAnchor(anchor.overlayX, anchor.overlayY)
                    .setScale(scale, scale)
                    .setAlphaScale(alpha)
                    .build()
                effects += OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(bitmap, settings)))
            }
        }

        return effects
    }

    private fun buildAudioProcessors(config: RenderConfig): List<AudioProcessor> {
        val clampedSpeed = config.speed.coerceIn(0.75f, 2.0f)
        if (config.muteAudio || clampedSpeed == 1.0f) return emptyList()
        return listOf(
            SonicAudioProcessor().apply {
                setSpeed(clampedSpeed)
            }
        )
    }

    private fun decodeSafeWatermark(path: String, maxDimension: Int): Bitmap? {
        val file = File(path)
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension * 2 ||
                bounds.outHeight / sampleSize > maxDimension * 2
            ) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }
}
