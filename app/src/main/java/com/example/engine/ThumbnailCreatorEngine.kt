package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.ui.theme.OverlayFontOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ThumbnailDesignState(
    val sourceUri: String? = null,
    val sourceIsVideo: Boolean = false,
    val frameTimeMs: Long = 1000L,
    val headline: String = "PRO EDITING MASTERCLASS",
    val subheadline: String = "SK VIDEO EDITOR PRO • हिंदी / EN",
    val badgeText: String = "4K 60FPS",
    val sticker: String = "🔥",
    val fontId: String = "bebas",
    val headlineColor: Int = Color.WHITE,
    val accentColor: Int = Color.parseColor("#00E5FF"),
    val boostContrast: Boolean = true,
    val darkVignette: Boolean = true
)

object ThumbnailCreatorEngine {

    suspend fun renderThumbnailBitmap(context: Context, state: ThumbnailDesignState): Bitmap =
        withContext(Dispatchers.IO) {
            val width = 1280
            val height = 720
            val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result)

            // 1. Background image/video frame or built-in studio artwork
            val bgBitmap: Bitmap? = state.sourceUri?.let { uriStr ->
                val uri = Uri.parse(uriStr)
                if (state.sourceIsVideo) {
                    MediaMetadataHelper.extractFrameBitmap(context, uri, state.frameTimeMs)
                } else {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                }
            } ?: BitmapFactory.decodeResource(context.resources, R.drawable.img_studio_hero_1797329057962)

            if (bgBitmap != null) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                if (state.boostContrast) {
                    val cm = ColorMatrix().apply {
                        setSaturation(1.25f)
                        val contrast = 1.15f
                        val translate = (-0.5f * contrast + 0.5f) * 255f
                        postConcat(
                            ColorMatrix(
                                floatArrayOf(
                                    contrast, 0f, 0f, 0f, translate,
                                    0f, contrast, 0f, 0f, translate,
                                    0f, 0f, contrast, 0f, translate,
                                    0f, 0f, 0f, 1f, 0f
                                )
                            )
                        )
                    }
                    paint.colorFilter = ColorMatrixColorFilter(cm)
                }
                val srcRect = centerCropRect(bgBitmap.width, bgBitmap.height, width, height)
                canvas.drawBitmap(bgBitmap, srcRect, Rect(0, 0, width, height), paint)
                bgBitmap.recycle()
            } else {
                canvas.drawColor(Color.parseColor("#0B0E14"))
            }

            // 2. Cinematic dark gradient scrim for readability
            if (state.darkVignette) {
                val scrimPaint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, width * 0.85f, height.toFloat(),
                        intArrayOf(Color.argb(210, 11, 14, 20), Color.argb(90, 11, 14, 20), Color.argb(220, 11, 14, 20)),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
            }

            // 3. Accent border glow frame
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
                color = state.accentColor
            }
            canvas.drawRoundRect(RectF(18f, 18f, width - 18f, height - 18f), 28f, 28f, borderPaint)

            val fontOption = OverlayFontOption.fromId(state.fontId)
            val typeface = runCatching {
                ResourcesCompat.getFont(context, fontOption.fontResId)
            }.getOrNull() ?: Typeface.DEFAULT_BOLD

            // 4. Top-left Badge Pill
            if (state.badgeText.isNotBlank()) {
                val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = state.accentColor }
                val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#0B0E14")
                    textSize = 36f
                    this.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val tw = badgeTextPaint.measureText(state.badgeText)
                val pillRect = RectF(64f, 64f, 64f + tw + 56f, 134f)
                canvas.drawRoundRect(pillRect, 20f, 20f, badgePaint)
                canvas.drawText(state.badgeText, 92f, 112f, badgeTextPaint)
            }

            // 5. Bold Headline with Outline & Drop Shadow
            if (state.headline.isNotBlank()) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = 104f
                    style = Paint.Style.STROKE
                    strokeWidth = 16f
                    strokeJoin = Paint.Join.ROUND
                    color = Color.BLACK
                }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = 104f
                    style = Paint.Style.FILL
                    color = state.headlineColor
                    setShadowLayer(18f, 0f, 8f, Color.argb(180, 0, 0, 0))
                }
                val lines = wrapText(state.headline, fillPaint, width - 160f).take(2)
                var y = height * 0.56f
                lines.forEach { line ->
                    canvas.drawText(line, 68f, y, strokePaint)
                    canvas.drawText(line, 68f, y, fillPaint)
                    y += 116f
                }
            }

            // 6. Subheadline bar
            if (state.subheadline.isNotBlank()) {
                val subTypeface = runCatching {
                    ResourcesCompat.getFont(context, R.font.noto_sans_devanagari)
                }.getOrNull() ?: Typeface.DEFAULT_BOLD
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = subTypeface
                    textSize = 44f
                    color = state.accentColor
                    setShadowLayer(10f, 0f, 4f, Color.BLACK)
                }
                canvas.drawText(state.subheadline, 72f, height - 76f, subPaint)
            }

            // 7. Sticker / Emoji stamp top-right
            if (state.sticker.isNotBlank()) {
                val stickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 128f }
                canvas.drawText(state.sticker, width - 210f, 175f, stickerPaint)
            }

            result
        }

    suspend fun saveThumbnailToGallery(context: Context, bitmap: Bitmap): Result<Uri> =
        withContext(Dispatchers.IO) {
            try {
                val fileName = "SK_Thumb_${System.currentTimeMillis()}.jpg"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SK Video Editor Pro")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext Result.failure(IllegalStateException("MediaStore insert failed"))
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    Result.success(uri)
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "SK Video Editor Pro").apply { mkdirs() }
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
                    Result.success(Uri.fromFile(file))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun centerCropRect(srcW: Int, srcH: Int, dstW: Int, dstH: Int): Rect {
        val srcRatio = srcW.toFloat() / srcH.coerceAtLeast(1)
        val dstRatio = dstW.toFloat() / dstH.coerceAtLeast(1)
        return if (srcRatio > dstRatio) {
            val newW = (srcH * dstRatio).toInt()
            val left = (srcW - newW) / 2
            Rect(left, 0, left + newW, srcH)
        } else {
            val newH = (srcW / dstRatio).toInt()
            val top = (srcH - newH) / 2
            Rect(0, top, srcW, top + newH)
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }
}
