package com.darkrai.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import com.darkrai.app.data.model.LogoDraft
import com.darkrai.app.data.model.LogoEmblem
import com.darkrai.app.data.model.LogoShape
import com.darkrai.app.domain.HexColorParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class LogoRenderer(private val context: Context) {

    private val watermarkDir: File = File(context.filesDir, "watermarks").apply { mkdirs() }

    suspend fun copyGalleryImageToPrivate(sourceUri: Uri, targetName: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val out = File(watermarkDir, "import_${targetName}.png")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    val raw = BitmapFactory.decodeStream(input) ?: return@use null
                    val maxDim = 512
                    val scale = min(1f, maxDim.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1))
                    val resized = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            raw,
                            (raw.width * scale).toInt().coerceAtLeast(1),
                            (raw.height * scale).toInt().coerceAtLeast(1),
                            true
                        )
                    } else raw
                    FileOutputStream(out).use { fos ->
                        resized.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    if (resized !== raw) raw.recycle()
                    resized.recycle()
                    out.absolutePath
                }
            }.getOrNull()
        }

    suspend fun renderToPng(draft: LogoDraft, presetId: String): File = withContext(Dispatchers.IO) {
        watermarkDir.mkdirs()
        val outputFile = File(watermarkDir, "logo_${presetId}.png")
        val width = 560
        val height = if (draft.shape == LogoShape.CIRCLE_BADGE) 360 else 180
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgInt = HexColorParser.parseArgb(draft.bgColorHex, 0xFF09090B.toInt())
        val accentInt = HexColorParser.parseArgb(draft.accentColorHex, 0xFFE11D48.toInt())
        val textInt = HexColorParser.parseArgb(draft.textColorHex, 0xFFFFFFFF.toInt())
        val alphaInt = (draft.opacity.coerceIn(0.15f, 1.0f) * 255).toInt()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val pad = 16f
        val rect = RectF(pad, pad, width - pad, height - pad)

        when (draft.shape) {
            LogoShape.NONE -> Unit
            LogoShape.PILL -> {
                paint.style = Paint.Style.FILL
                paint.color = bgInt
                paint.alpha = alphaInt
                canvas.drawRoundRect(rect, height / 2f, height / 2f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                paint.color = accentInt
                paint.alpha = alphaInt
                canvas.drawRoundRect(rect, height / 2f, height / 2f, paint)
            }
            LogoShape.BOX -> {
                paint.style = Paint.Style.FILL
                paint.color = bgInt
                paint.alpha = alphaInt
                canvas.drawRoundRect(rect, 28f, 28f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = accentInt
                paint.alpha = alphaInt
                canvas.drawRoundRect(rect, 28f, 28f, paint)
            }
            LogoShape.OUTLINE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 6f
                paint.color = accentInt
                paint.alpha = alphaInt
                canvas.drawRoundRect(rect, height / 2f, height / 2f, paint)
            }
            LogoShape.CIRCLE_BADGE -> {
                val radius = (min(width, height) / 2f) - pad
                val cx = width / 2f
                val cy = height / 2f
                paint.style = Paint.Style.FILL
                paint.color = bgInt
                paint.alpha = alphaInt
                canvas.drawCircle(cx, cy, radius, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 6f
                paint.color = accentInt
                paint.alpha = alphaInt
                canvas.drawCircle(cx, cy, radius, paint)
            }
        }

        val handle = draft.handleText.trim().ifBlank { "@Darkrai" }
        val subtitle = draft.subtitle.trim()

        if (draft.shape == LogoShape.CIRCLE_BADGE) {
            val cx = width / 2f
            drawVisualCenter(canvas, draft, cx, height * 0.34f, 44f, accentInt, alphaInt)
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textInt
                alpha = alphaInt
                textSize = 40f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(handle.take(14), cx, height * 0.62f, titlePaint)
            if (subtitle.isNotBlank()) {
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentInt
                    alpha = alphaInt
                    textSize = 22f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                    letterSpacing = 0.14f
                }
                canvas.drawText(subtitle.take(14).uppercase(), cx, height * 0.74f, subPaint)
            }
        } else {
            val hasVisual = !draft.customImagePath.isNullOrBlank() || draft.emblem != LogoEmblem.NONE
            val textStartX = if (hasVisual) 136f else 52f
            if (hasVisual) {
                drawVisualCenter(canvas, draft, 84f, height / 2f, 36f, accentInt, alphaInt)
            }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textInt
                alpha = alphaInt
                textSize = 48f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentInt
                alpha = alphaInt
                textSize = 24f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
                letterSpacing = 0.14f
            }

            val maxTextWidth = width - textStartX - 44f
            val measured = titlePaint.measureText(handle)
            if (measured > maxTextWidth && measured > 0f) {
                titlePaint.textSize = (titlePaint.textSize * (maxTextWidth / measured)).coerceAtLeast(24f)
            }

            if (subtitle.isNotBlank()) {
                canvas.drawText(handle, textStartX, height * 0.49f, titlePaint)
                canvas.drawText(subtitle.uppercase(), textStartX + 2f, height * 0.72f, subPaint)
            } else {
                val baseline = (height / 2f) - ((titlePaint.descent() + titlePaint.ascent()) / 2f)
                canvas.drawText(handle, textStartX, baseline, titlePaint)
            }
        }

        FileOutputStream(outputFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()
        outputFile
    }

    private fun drawVisualCenter(
        canvas: Canvas,
        draft: LogoDraft,
        cx: Float,
        cy: Float,
        radius: Float,
        accentInt: Int,
        alphaInt: Int
    ) {
        val customPath = draft.customImagePath
        if (!customPath.isNullOrBlank()) {
            val file = File(customPath)
            if (file.exists()) {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) {
                    val dst = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = alphaInt }
                    canvas.drawBitmap(bmp, null, dst, p)
                    bmp.recycle()
                    return
                }
            }
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentInt
            alpha = alphaInt
            style = Paint.Style.FILL
        }
        when (draft.emblem) {
            LogoEmblem.NONE -> Unit
            LogoEmblem.BOLT -> {
                val p = Path().apply {
                    moveTo(cx + radius * 0.16f, cy - radius * 0.95f)
                    lineTo(cx - radius * 0.55f, cy + radius * 0.08f)
                    lineTo(cx - radius * 0.02f, cy + radius * 0.08f)
                    lineTo(cx - radius * 0.22f, cy + radius * 0.95f)
                    lineTo(cx + radius * 0.58f, cy - radius * 0.10f)
                    lineTo(cx + radius * 0.05f, cy - radius * 0.10f)
                    close()
                }
                canvas.drawPath(p, paint)
            }
            LogoEmblem.PLAY -> {
                val p = Path().apply {
                    moveTo(cx - radius * 0.45f, cy - radius * 0.65f)
                    lineTo(cx + radius * 0.65f, cy)
                    lineTo(cx - radius * 0.45f, cy + radius * 0.65f)
                    close()
                }
                canvas.drawPath(p, paint)
            }
            LogoEmblem.CRESCENT -> {
                val outer = Path().apply { addCircle(cx, cy, radius * 0.78f, Path.Direction.CW) }
                val inner = Path().apply { addCircle(cx + radius * 0.32f, cy - radius * 0.18f, radius * 0.64f, Path.Direction.CW) }
                outer.op(inner, Path.Op.DIFFERENCE)
                canvas.drawPath(outer, paint)
            }
            LogoEmblem.CROWN -> {
                val p = Path().apply {
                    moveTo(cx - radius * 0.75f, cy + radius * 0.48f)
                    lineTo(cx - radius * 0.78f, cy - radius * 0.30f)
                    lineTo(cx - radius * 0.30f, cy + radius * 0.05f)
                    lineTo(cx, cy - radius * 0.55f)
                    lineTo(cx + radius * 0.30f, cy + radius * 0.05f)
                    lineTo(cx + radius * 0.78f, cy - radius * 0.30f)
                    lineTo(cx + radius * 0.75f, cy + radius * 0.48f)
                    close()
                }
                canvas.drawPath(p, paint)
            }
            LogoEmblem.STAR -> {
                val p = Path()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) radius * 0.85f else radius * 0.38f
                    val angle = Math.toRadians((i * 36 - 90).toDouble())
                    val x = (cx + cos(angle) * r).toFloat()
                    val y = (cy + sin(angle) * r).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, paint)
            }
        }
    }
}
