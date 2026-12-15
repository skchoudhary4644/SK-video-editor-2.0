package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import com.example.R
import com.example.data.model.AudioTrackClip
import com.example.data.model.ChromaKeyConfig
import com.example.data.model.OverlayLayer
import com.example.data.model.OverlayType
import com.example.data.model.ProjectTimelineData
import com.example.data.model.TextAnimationPreset
import com.example.data.model.TransitionType
import com.example.data.model.VideoClip
import com.example.data.model.VideoEffectPreset
import com.example.data.model.WatermarkConfig
import com.example.ui.theme.OverlayFontOption
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.sin

/**
 * Custom OpenGL ES 2.0 Media3 GlEffect implementing real Chroma Key (green/blue/custom screen removal)
 * with adjustable intensity, smooth edge feathering, and green-spill suppression.
 */
@OptIn(UnstableApi::class)
class ChromaKeyGlEffect(
    private val keyColorHex: Long,
    private val intensity: Float,
    private val edgeFeather: Float
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ChromaKeyShaderProgram(useHdr, keyColorHex, intensity, edgeFeather)
    }

    private class ChromaKeyShaderProgram(
        useHdr: Boolean,
        keyColorHex: Long,
        private val intensity: Float,
        private val edgeFeather: Float
    ) : BaseGlShaderProgram(useHdr, 1) {

        private val glProgram: GlProgram
        private val keyR = Color.red(keyColorHex.toInt()) / 255f
        private val keyG = Color.green(keyColorHex.toInt()) / 255f
        private val keyB = Color.blue(keyColorHex.toInt()) / 255f

        init {
            val vertexShader = """
                #version 100
                attribute vec4 aFramePosition;
                varying vec2 vTexSamplingCoord;
                void main() {
                    gl_Position = aFramePosition;
                    vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
                }
            """.trimIndent()

            val fragmentShader = """
                #version 100
                precision mediump float;
                uniform sampler2D uTexSampler;
                uniform vec3 uKeyColor;
                uniform float uThreshold;
                uniform float uSmoothness;
                varying vec2 vTexSamplingCoord;

                vec2 rgbToCbCr(vec3 c) {
                    float cb = -0.168736 * c.r - 0.331264 * c.g + 0.5 * c.b;
                    float cr = 0.5 * c.r - 0.418688 * c.g - 0.081312 * c.b;
                    return vec2(cb, cr);
                }

                void main() {
                    vec4 texColor = texture2D(uTexSampler, vTexSamplingCoord);
                    vec2 pixelChroma = rgbToCbCr(texColor.rgb);
                    vec2 keyChroma = rgbToCbCr(uKeyColor);
                    float dist = distance(pixelChroma, keyChroma);
                    float mask = smoothstep(uThreshold, uThreshold + max(uSmoothness, 0.02), dist);

                    // Subtle studio dark-gradient backdrop replacement + spill reduction
                    vec3 studioBg = mix(vec3(0.05, 0.08, 0.13), vec3(0.02, 0.14, 0.20), vTexSamplingCoord.y);
                    vec3 despilled = texColor.rgb;
                    if (uKeyColor.g > uKeyColor.r && uKeyColor.g > uKeyColor.b) {
                        float maxRB = max(despilled.r, despilled.b);
                        despilled.g = min(despilled.g, mix(despilled.g, maxRB, (1.0 - mask) * 0.85));
                    }
                    vec3 outRgb = mix(studioBg, despilled, mask);
                    gl_FragColor = vec4(outRgb, 1.0);
                }
            """.trimIndent()

            try {
                glProgram = GlProgram(vertexShader, fragmentShader)
                glProgram.setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                )
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e)
            }
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatsUniform("uKeyColor", floatArrayOf(keyR, keyG, keyB))
                glProgram.setFloatUniform("uThreshold", (intensity * 0.48f).coerceIn(0.05f, 0.55f))
                glProgram.setFloatUniform("uSmoothness", (edgeFeather * 0.35f).coerceIn(0.02f, 0.4f))
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            runCatching { glProgram.delete() }
        }
    }
}

/**
 * Real PCM AudioProcessor implementing smooth Fade-In, Fade-Out, Volume gain, and
 * gentle soft-knee Noise Gate reduction for voiceovers & music tracks.
 */
@OptIn(UnstableApi::class)
class StudioAudioDspProcessor(
    private val volume: Float,
    private val fadeInMs: Long,
    private val fadeOutMs: Long,
    private val totalDurationMs: Long,
    private val noiseReduction: Boolean
) : BaseAudioProcessor() {

    private var processedFrames: Long = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != androidx.media3.common.C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        processedFrames = 0L
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val bytesPerFrame = channels * 2
        val frameCount = remaining / bytesPerFrame

        for (f in 0 until frameCount) {
            val currentMs = (processedFrames * 1000L) / sampleRate
            var gain = volume.coerceIn(0f, 2f)

            if (fadeInMs > 0L && currentMs < fadeInMs) {
                gain *= (currentMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
            }
            if (fadeOutMs > 0L && totalDurationMs > fadeOutMs) {
                val fadeOutStart = totalDurationMs - fadeOutMs
                if (currentMs > fadeOutStart) {
                    val rem = (totalDurationMs - currentMs).coerceAtLeast(0L)
                    gain *= (rem.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
                }
            }

            for (ch in 0 until channels) {
                val sample = inputBuffer.short.toFloat()
                var processed = sample * gain
                // Soft noise-floor gate when AI/DSP Noise Reduction is enabled
                if (noiseReduction && abs(processed) < 420f) {
                    processed *= 0.18f
                }
                val clamped = processed.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                outputBuffer.putShort(clamped)
            }
            processedFrames++
        }

        outputBuffer.flip()
    }
}

@OptIn(UnstableApi::class)
object Media3EffectFactory {

    fun buildVideoEffectsForClip(
        context: Context,
        clip: VideoClip
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // 1. Speed effect (video frames)
        if (abs(clip.speed - 1.0f) > 0.02f && clip.mediaKind == com.example.data.model.MediaKind.VIDEO) {
            effects.add(SpeedChangeEffect(clip.speed.coerceIn(0.25f, 4.0f)))
        }

        // 2. Crop (normalized device coordinates -1..1)
        if (clip.cropLeft > 0.01f || clip.cropTop > 0.01f || clip.cropRight < 0.99f || clip.cropBottom < 0.99f) {
            val ndcLeft = (clip.cropLeft * 2f - 1f).coerceIn(-1f, 0.8f)
            val ndcRight = (clip.cropRight * 2f - 1f).coerceIn(ndcLeft + 0.1f, 1f)
            val ndcBottom = ((1f - clip.cropBottom) * 2f - 1f).coerceIn(-1f, 0.8f)
            val ndcTop = ((1f - clip.cropTop) * 2f - 1f).coerceIn(ndcBottom + 0.1f, 1f)
            effects.add(Crop(ndcLeft, ndcRight, ndcBottom, ndcTop))
        }

        // 3. Rotate, Flip Horizontal/Vertical, and Stabilization crop zoom
        val scaleX = (if (clip.flipHorizontal) -1f else 1f) * (if (clip.stabilizationEnabled) 1.08f else 1f)
        val scaleY = (if (clip.flipVertical) -1f else 1f) * (if (clip.stabilizationEnabled) 1.08f else 1f)
        if (clip.rotationDegrees != 0 || clip.flipHorizontal || clip.flipVertical || clip.stabilizationEnabled) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(clip.rotationDegrees.toFloat())
                    .setScale(scaleX, scaleY)
                    .build()
            )
        }

        // 4. Chroma Key (Green Screen) OpenGL Shader Effect
        if (clip.chromaKey.enabled || clip.chromaKey.aiBackgroundRemoval) {
            effects.add(
                ChromaKeyGlEffect(
                    keyColorHex = clip.chromaKey.keyColorHex,
                    intensity = if (clip.chromaKey.aiBackgroundRemoval) 0.55f else clip.chromaKey.intensity,
                    edgeFeather = clip.chromaKey.edgeRefinement
                )
            )
        }

        // 5. Color Grading & LUT Filters
        val grade = clip.colorGrade
        val lut = grade.lutFilter
        val totalBrightness = (grade.brightness + grade.exposure * 0.7f + grade.sharpness * 0.08f).coerceIn(-0.85f, 0.85f)
        if (abs(totalBrightness) > 0.01f) {
            effects.add(Brightness(totalBrightness))
        }

        val totalContrast = (grade.contrast + lut.contrastBoost + grade.sharpness * 0.18f).coerceIn(-0.85f, 0.85f)
        if (abs(totalContrast) > 0.01f) {
            effects.add(Contrast(totalContrast))
        }

        val totalSaturation = ((grade.saturation + lut.saturationBoost) * 100f).coerceIn(-100f, 100f)
        if (abs(totalSaturation) > 1f) {
            effects.add(HslAdjustment.Builder().adjustSaturation(totalSaturation).build())
        }

        val tempShift = grade.temperature
        val redScale = (lut.redGain + tempShift * 0.35f).coerceIn(0.4f, 1.8f)
        val greenScale = lut.greenGain.coerceIn(0.4f, 1.8f)
        val blueScale = (lut.blueGain - tempShift * 0.35f).coerceIn(0.4f, 1.8f)
        if (abs(redScale - 1f) > 0.01f || abs(greenScale - 1f) > 0.01f || abs(blueScale - 1f) > 0.01f) {
            effects.add(
                RgbAdjustment.Builder()
                    .setRedScale(redScale)
                    .setGreenScale(greenScale)
                    .setBlueScale(blueScale)
                    .build()
            )
        }

        // 6. Blur / Video FX / Transitions / Keyframe Matrix Animation
        if (clip.effectPreset == VideoEffectPreset.BLUR) {
            effects.add(GaussianBlur((clip.effectIntensity * 12f).coerceIn(1.5f, 14f)))
        }

        val needsDynamicMatrix = clip.keyframes.isNotEmpty() ||
            clip.effectPreset in setOf(
                VideoEffectPreset.ZOOM_IN,
                VideoEffectPreset.ZOOM_OUT,
                VideoEffectPreset.SHAKE,
                VideoEffectPreset.GLITCH,
                VideoEffectPreset.PIP_FRAME
            ) ||
            clip.transitionIn != TransitionType.NONE

        if (needsDynamicMatrix) {
            val durMs = clip.effectiveDurationMs.coerceAtLeast(300L)
            effects.add(
                MatrixTransformation { presentationTimeUs ->
                    val tMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
                    val progress = (tMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                    val matrix = Matrix()

                    // Keyframes interpolation
                    if (clip.keyframes.isNotEmpty()) {
                        val kf = KeyframeInterpolator.evaluate(clip.keyframes, tMs)
                        matrix.postScale(kf.scale, kf.scale)
                        matrix.postRotate(kf.rotation)
                        matrix.postTranslate(kf.posX, -kf.posY)
                    }

                    // Video FX motion
                    when (clip.effectPreset) {
                        VideoEffectPreset.ZOOM_IN -> {
                            val s = 1f + progress * 0.28f * clip.effectIntensity
                            matrix.postScale(s, s)
                        }
                        VideoEffectPreset.ZOOM_OUT -> {
                            val s = (1f + 0.28f * clip.effectIntensity) - progress * 0.28f * clip.effectIntensity
                            matrix.postScale(s, s)
                        }
                        VideoEffectPreset.SHAKE -> {
                            val amp = 0.035f * clip.effectIntensity
                            val dx = sin(tMs * 0.045).toFloat() * amp
                            val dy = sin(tMs * 0.062 + 1.3).toFloat() * amp
                            matrix.postScale(1.08f, 1.08f)
                            matrix.postTranslate(dx, dy)
                        }
                        VideoEffectPreset.GLITCH -> {
                            if ((tMs / 120L) % 5L == 0L) {
                                val jitter = sin(tMs * 0.25).toFloat() * 0.05f * clip.effectIntensity
                                matrix.postTranslate(jitter, 0f)
                            }
                        }
                        VideoEffectPreset.PIP_FRAME -> {
                            matrix.postScale(0.72f, 0.72f)
                        }
                        else -> Unit
                    }

                    // Entrance transitions
                    val transDur = clip.transitionDurationMs.coerceAtLeast(150L)
                    if (clip.transitionIn != TransitionType.NONE && tMs < transDur) {
                        val tr = (tMs.toFloat() / transDur.toFloat()).coerceIn(0f, 1f)
                        when (clip.transitionIn) {
                            TransitionType.ZOOM_CUT -> {
                                val s = 0.72f + 0.28f * tr
                                matrix.postScale(s, s)
                            }
                            TransitionType.WIPE_LEFT -> {
                                matrix.postTranslate((1f - tr) * 2f, 0f)
                            }
                            TransitionType.SLIDE_UP -> {
                                matrix.postTranslate(0f, -(1f - tr) * 2f)
                            }
                            TransitionType.GLITCH_CUT -> {
                                val shake = (1f - tr) * 0.09f * sin(tMs * 0.3).toFloat()
                                matrix.postTranslate(shake, 0f)
                            }
                            else -> Unit
                        }
                    }

                    matrix
                }
            )
        }

        // 7. Vignette / Cinema Scope overlay on clip
        if (grade.vignette > 0.05f || clip.effectPreset == VideoEffectPreset.CINEMATIC) {
            val overlayBmp = createVignetteAndBarsBitmap(
                vignetteIntensity = grade.vignette,
                cinemaScope = clip.effectPreset == VideoEffectPreset.CINEMATIC
            )
            effects.add(OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlayBmp))))
        }

        return effects
    }

    fun buildAudioProcessorsForClip(clip: VideoClip): List<AudioProcessor> {
        val processors = mutableListOf<AudioProcessor>()
        if (abs(clip.speed - 1.0f) > 0.02f) {
            val sonic = SonicAudioProcessor().apply {
                setSpeed(clip.speed.coerceIn(0.25f, 4.0f))
            }
            processors.add(sonic)
        }
        if (abs(clip.volume - 1.0f) > 0.02f) {
            processors.add(
                StudioAudioDspProcessor(
                    volume = clip.volume,
                    fadeInMs = 0L,
                    fadeOutMs = 0L,
                    totalDurationMs = clip.effectiveDurationMs,
                    noiseReduction = false
                )
            )
        }
        return processors
    }

    fun buildAudioProcessorsForAudioTrack(audioClip: AudioTrackClip): List<AudioProcessor> {
        val processors = mutableListOf<AudioProcessor>()
        val needsDsp = abs(audioClip.volume - 1f) > 0.02f ||
            audioClip.fadeInMs > 0L ||
            audioClip.fadeOutMs > 0L ||
            audioClip.noiseReductionEnabled
        if (needsDsp) {
            processors.add(
                StudioAudioDspProcessor(
                    volume = if (audioClip.isMuted) 0f else audioClip.volume,
                    fadeInMs = audioClip.fadeInMs,
                    fadeOutMs = audioClip.fadeOutMs,
                    totalDurationMs = audioClip.effectiveDurationMs,
                    noiseReduction = audioClip.noiseReductionEnabled
                )
            )
        }
        return processors
    }

    /**
     * Creates global timed OverlayEffect rendering Text, Hindi Subtitles, Stickers, Image Overlays,
     * and Custom Watermark directly into the exported MP4 video frames via Media3 BitmapOverlay.
     */
    fun buildGlobalOverlaysEffect(
        context: Context,
        timeline: ProjectTimelineData,
        includeWatermark: Boolean,
        outputWidth: Int,
        outputHeight: Int
    ): Effect? {
        val overlays = mutableListOf<TextureOverlay>()

        timeline.overlayLayers.forEach { layer ->
            val bitmap = renderOverlayLayerToBitmap(context, layer, outputWidth, outputHeight)
            if (bitmap != null) {
                val timedOverlay = object : BitmapOverlay() {
                    override fun getBitmap(presentationTimeUs: Long): Bitmap = bitmap

                    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                        val tMs = presentationTimeUs / 1000L
                        val visible = tMs in layer.startMs..layer.endMs
                        if (!visible) {
                            return OverlaySettings.Builder().setAlphaScale(0f).build()
                        }
                        val localMs = (tMs - layer.startMs).coerceAtLeast(0L)
                        val remMs = (layer.endMs - tMs).coerceAtLeast(0L)
                        val kf = KeyframeInterpolator.evaluate(
                            keyframes = layer.keyframes,
                            timeOffsetMs = localMs,
                            defaultPosX = layer.posX,
                            defaultPosY = layer.posY,
                            defaultScale = layer.scale,
                            defaultRotation = layer.rotation,
                            defaultOpacity = layer.opacity
                        )

                        var alpha = kf.opacity
                        var scale = kf.scale
                        var yOffset = kf.posY

                        // Entrance animation (first 450ms)
                        val entProgress = (localMs / 450f).coerceIn(0f, 1f)
                        when (layer.entranceAnimation) {
                            TextAnimationPreset.FADE -> alpha *= entProgress
                            TextAnimationPreset.POP_SCALE -> scale *= (0.4f + 0.6f * entProgress)
                            TextAnimationPreset.SLIDE_UP -> {
                                alpha *= entProgress
                                yOffset += (1f - entProgress) * 0.14f
                            }
                            TextAnimationPreset.GLOW_PULSE -> {
                                alpha *= (0.75f + 0.25f * sin(localMs * 0.01).toFloat())
                            }
                            else -> Unit
                        }

                        // Exit animation (last 400ms)
                        val exitProgress = (remMs / 400f).coerceIn(0f, 1f)
                        if (layer.exitAnimation == TextAnimationPreset.FADE) {
                            alpha *= exitProgress
                        }

                        return OverlaySettings.Builder()
                            .setAlphaScale(alpha.coerceIn(0f, 1f))
                            .setScale(scale.coerceIn(0.15f, 3f), scale.coerceIn(0.15f, 3f))
                            .setRotationDegrees(-kf.rotation)
                            .setBackgroundFrameAnchor(
                                (kf.posX * 2f).coerceIn(-0.95f, 0.95f),
                                (-yOffset * 2f).coerceIn(-0.95f, 0.95f)
                            )
                            .build()
                    }
                }
                overlays.add(timedOverlay)
            }
        }

        // Optional Custom Watermark
        if (includeWatermark || timeline.watermark.enabled) {
            val wm = timeline.watermark
            val wmBitmap = renderWatermarkBitmap(context, wm, outputWidth)
            val (anchorX, anchorY) = when (wm.position) {
                "TOP_LEFT" -> -0.62f to 0.85f
                "TOP_RIGHT" -> 0.62f to 0.85f
                "BOTTOM_LEFT" -> -0.62f to -0.85f
                else -> 0.62f to -0.85f
            }
            val wmSettings = OverlaySettings.Builder()
                .setAlphaScale(wm.opacity.coerceIn(0.1f, 1f))
                .setBackgroundFrameAnchor(anchorX, anchorY)
                .build()
            overlays.add(BitmapOverlay.createStaticBitmapOverlay(wmBitmap, wmSettings))
        }

        return if (overlays.isEmpty()) null else OverlayEffect(overlays)
    }

    private fun renderOverlayLayerToBitmap(
        context: Context,
        layer: OverlayLayer,
        outW: Int,
        outH: Int
    ): Bitmap? {
        if (layer.type == OverlayType.IMAGE && !layer.imageUri.isNullOrBlank()) {
            return runCatching {
                val raw = context.contentResolver.openInputStream(Uri.parse(layer.imageUri))?.use {
                    BitmapFactory.decodeStream(it)
                } ?: return null
                val targetW = (outW * 0.42f).toInt().coerceAtLeast(160)
                val targetH = ((raw.height.toFloat() / raw.width.coerceAtLeast(1)) * targetW).toInt().coerceAtLeast(120)
                val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                if (scaled !== raw) raw.recycle()
                scaled
            }.getOrNull()
        }

        val displayStr = when (layer.type) {
            OverlayType.STICKER -> layer.stickerEmoji ?: "🔥"
            else -> layer.text
        }
        if (displayStr.isBlank()) return null

        val scaleFactor = (outW / 720f).coerceIn(0.75f, 2.5f)
        val fontOpt = OverlayFontOption.fromId(layer.fontId)
        val typeface = runCatching { ResourcesCompat.getFont(context, fontOpt.fontResId) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD

        val pxSize = (layer.fontSizeSp * 2.1f * scaleFactor).coerceIn(28f, 180f)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = pxSize
            color = layer.textColorHex.toInt()
            if (layer.shadowEnabled) {
                setShadowLayer(8f * scaleFactor, 0f, 4f * scaleFactor, Color.argb(190, 0, 0, 0))
            }
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = pxSize
            style = Paint.Style.STROKE
            strokeWidth = (layer.outlineWidth * 2.2f * scaleFactor).coerceAtLeast(0f)
            strokeJoin = Paint.Join.ROUND
            color = layer.outlineColorHex.toInt()
        }

        val lines = displayStr.split("\n")
        val padH = (28f * scaleFactor).toInt()
        val padV = (18f * scaleFactor).toInt()
        val lineHeight = (fillPaint.fontSpacing * 1.1f).toInt().coerceAtLeast(40)
        val maxLineW = lines.maxOfOrNull { fillPaint.measureText(it) } ?: 120f
        val bmpW = (maxLineW + padH * 2).toInt().coerceIn(80, outW.coerceAtLeast(320))
        val bmpH = (lineHeight * lines.size + padV * 2).toInt().coerceIn(64, outH.coerceAtLeast(240))

        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgAlpha = Color.alpha(layer.backgroundColorHex.toInt())
        if (bgAlpha > 0 && layer.type != OverlayType.STICKER) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = layer.backgroundColorHex.toInt()
            }
            canvas.drawRoundRect(
                RectF(4f, 4f, bmpW - 4f, bmpH - 4f),
                18f * scaleFactor,
                18f * scaleFactor,
                bgPaint
            )
        }

        var baseline = padV - fillPaint.ascent()
        lines.forEach { line ->
            val lw = fillPaint.measureText(line)
            val x = (bmpW - lw) / 2f
            if (layer.outlineWidth > 0.2f && layer.type != OverlayType.STICKER) {
                canvas.drawText(line, x, baseline, strokePaint)
            }
            canvas.drawText(line, x, baseline, fillPaint)
            baseline += lineHeight
        }

        return bmp
    }

    private fun renderWatermarkBitmap(context: Context, wm: WatermarkConfig, outW: Int): Bitmap {
        val text = wm.text.ifBlank { "SK VIDEO EDITOR PRO" }
        val scale = (outW / 1080f).coerceIn(0.6f, 2f)
        val tf = runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = 28f * scale
            color = Color.WHITE
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
        }
        val tw = paint.measureText(text)
        val w = (tw + 36f * scale).toInt().coerceAtLeast(120)
        val h = (52f * scale).toInt().coerceAtLeast(40)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 11, 14, 20) }
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 14f * scale, 14f * scale, bg)
        c.drawText(text, 18f * scale, h * 0.68f, paint)
        return bmp
    }

    private fun createVignetteAndBarsBitmap(vignetteIntensity: Float, cinemaScope: Boolean): Bitmap {
        val w = 512
        val h = 512
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        if (vignetteIntensity > 0.05f) {
            val alpha = (vignetteIntensity.coerceIn(0f, 1f) * 210).toInt()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w / 2f, h / 2f, w * 0.72f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(alpha / 3, 0, 0, 0), Color.argb(alpha, 0, 0, 0)),
                    floatArrayOf(0.45f, 0.78f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        }

        if (cinemaScope) {
            val barPaint = Paint().apply { color = Color.BLACK }
            val barH = h * 0.12f
            canvas.drawRect(0f, 0f, w.toFloat(), barH, barPaint)
            canvas.drawRect(0f, h - barH, w.toFloat(), h.toFloat(), barPaint)
        }
        return bmp
    }
}
