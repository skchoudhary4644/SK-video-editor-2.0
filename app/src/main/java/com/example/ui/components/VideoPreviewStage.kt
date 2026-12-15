package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.MediaKind
import com.example.data.model.OverlayLayer
import com.example.data.model.OverlayType
import com.example.data.model.TextAnimationPreset
import com.example.data.model.VideoClip
import com.example.data.model.VideoEffectPreset
import com.example.engine.KeyframeInterpolator
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.OverlayFontOption
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.viewmodel.EditorSessionState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewStage(
    session: EditorSessionState,
    proxyPreview: Boolean,
    onPlayheadAdvance: (Long) -> Unit,
    onPlaybackEnded: () -> Unit,
    onSelectOverlay: (String) -> Unit,
    onDragOverlay: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeClip = session.activeMainClipAtPlayhead
    val activeAudio = remember(session.timeline.audioClips, session.playheadMs) {
        session.timeline.audioClips.firstOrNull {
            !it.isMuted && session.playheadMs in it.timelineStartMs..it.timelineEndMs
        }
    }

    // Real Media3 ExoPlayer for Main Video Preview
    val videoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    // Secondary Media3 ExoPlayer for Synchronized Background Music / Voiceover / SFX Preview
    val audioPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            videoPlayer.release()
            audioPlayer.release()
        }
    }

    // Sync active video clip URI into ExoPlayer
    LaunchedEffect(activeClip?.id, activeClip?.activePlaybackUri, activeClip?.mediaKind) {
        if (activeClip != null && activeClip.mediaKind == MediaKind.VIDEO) {
            val mediaItem = MediaItem.fromUri(Uri.parse(activeClip.activePlaybackUri))
            videoPlayer.setMediaItem(mediaItem)
            videoPlayer.prepare()
            val localMs = ((session.playheadMs - activeClip.timelineStartMs).coerceAtLeast(0L) * activeClip.speed).toLong()
            videoPlayer.seekTo((activeClip.trimStartMs + localMs).coerceIn(0L, activeClip.sourceDurationMs))
        } else {
            videoPlayer.stop()
            videoPlayer.clearMediaItems()
        }
    }

    // Sync speed & volume
    LaunchedEffect(activeClip?.speed, activeClip?.volume, activeClip?.isMuted) {
        if (activeClip != null && activeClip.mediaKind == MediaKind.VIDEO) {
            videoPlayer.playbackParameters = PlaybackParameters(activeClip.speed.coerceIn(0.25f, 4f))
            videoPlayer.volume = if (activeClip.isMuted) 0f else activeClip.volume.coerceIn(0f, 1f)
        }
    }

    // Sync secondary audio track clip
    LaunchedEffect(activeAudio?.id, activeAudio?.uri) {
        if (activeAudio != null) {
            audioPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(activeAudio.uri)))
            audioPlayer.prepare()
            val offset = (session.playheadMs - activeAudio.timelineStartMs).coerceAtLeast(0L)
            audioPlayer.seekTo((activeAudio.trimStartMs + offset).coerceIn(0L, activeAudio.sourceDurationMs))
        } else {
            audioPlayer.stop()
            audioPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(activeAudio?.volume, activeAudio?.isMuted) {
        audioPlayer.volume = if (activeAudio == null || activeAudio.isMuted) 0f else activeAudio.volume.coerceIn(0f, 1f)
    }

    // Seek player cleanly when user scrubs while paused
    LaunchedEffect(session.playheadMs, session.isPlaying) {
        if (!session.isPlaying) {
            videoPlayer.pause()
            audioPlayer.pause()
            if (activeClip != null && activeClip.mediaKind == MediaKind.VIDEO) {
                val localMs = ((session.playheadMs - activeClip.timelineStartMs).coerceAtLeast(0L) * activeClip.speed).toLong()
                val target = (activeClip.trimStartMs + localMs).coerceIn(0L, activeClip.sourceDurationMs)
                if (abs(videoPlayer.currentPosition - target) > 80L) {
                    videoPlayer.seekTo(target)
                }
            }
            if (activeAudio != null) {
                val target = (activeAudio.trimStartMs + (session.playheadMs - activeAudio.timelineStartMs).coerceAtLeast(0L))
                    .coerceIn(0L, activeAudio.sourceDurationMs)
                if (abs(audioPlayer.currentPosition - target) > 100L) {
                    audioPlayer.seekTo(target)
                }
            }
        } else {
            if (activeClip != null && activeClip.mediaKind == MediaKind.VIDEO) {
                videoPlayer.play()
            } else {
                videoPlayer.pause()
            }
            if (activeAudio != null) audioPlayer.play() else audioPlayer.pause()
        }
    }

    // Master playback clock driving multi-layer timeline playhead smoothly at ~30Hz
    LaunchedEffect(session.isPlaying, session.timeline.totalDurationMs) {
        if (session.isPlaying) {
            val totalDur = session.timeline.totalDurationMs.coerceAtLeast(1000L)
            var lastTick = System.currentTimeMillis()
            var cursor = session.playheadMs
            while (session.isPlaying) {
                delay(if (proxyPreview) 48L else 33L)
                val now = System.currentTimeMillis()
                val delta = (now - lastTick).coerceIn(0L, 120L)
                lastTick = now
                cursor += delta
                if (cursor >= totalDur) {
                    onPlayheadAdvance(totalDur)
                    onPlaybackEnded()
                    break
                } else {
                    onPlayheadAdvance(cursor)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF06080C))
            .padding(vertical = 6.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val ratio = session.timeline.aspectRatio.ratio
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                .background(Color.Black)
                .clipToBounds()
        ) {
            val stageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val stageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            // 1. Chroma Key Replacement Background Layer (when Green Screen / AI BG is active)
            if (activeClip != null && (activeClip.chromaKey.enabled || activeClip.chromaKey.aiBackgroundRemoval)) {
                if (activeClip.chromaKey.useBuiltInStudioBg) {
                    Image(
                        painter = painterResource(id = R.drawable.img_chroma_sample_bg_1797329057673),
                        contentDescription = "Studio Chroma Backdrop",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else if (!activeClip.chromaKey.backgroundUri.isNullOrBlank()) {
                    AsyncImage(
                        model = Uri.parse(activeClip.chromaKey.backgroundUri),
                        contentDescription = "Custom Chroma Backdrop",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            // 2. Main Video / Image Layer with Live Keyframe, Transform, Blur, Glitch, Shake & Color Preview
            if (activeClip != null) {
                val clipLocalMs = (session.playheadMs - activeClip.timelineStartMs).coerceAtLeast(0L)
                val kf = KeyframeInterpolator.evaluate(activeClip.keyframes, clipLocalMs)
                val fxTransform = computeFxPreviewModifier(activeClip, clipLocalMs, kf.scale, kf.posX, kf.posY, kf.rotation, kf.opacity)

                val colorFilter = remember(activeClip.colorGrade) {
                    buildComposeColorFilter(activeClip)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (activeClip.effectPreset == VideoEffectPreset.BLUR) {
                                Modifier.blur((activeClip.effectIntensity * 10f).dp)
                            } else Modifier
                        )
                        .graphicsLayer {
                            scaleX = fxTransform.scaleX * (if (activeClip.flipHorizontal) -1f else 1f) * (if (activeClip.stabilizationEnabled) 1.08f else 1f)
                            scaleY = fxTransform.scaleY * (if (activeClip.flipVertical) -1f else 1f) * (if (activeClip.stabilizationEnabled) 1.08f else 1f)
                            rotationZ = activeClip.rotationDegrees.toFloat() + fxTransform.rotation
                            translationX = fxTransform.tx * stageWidthPx
                            translationY = fxTransform.ty * stageHeightPx
                            alpha = if (activeClip.chromaKey.enabled || activeClip.chromaKey.aiBackgroundRemoval) {
                                (fxTransform.alpha * (1f - activeClip.chromaKey.intensity * 0.25f)).coerceIn(0.65f, 1f)
                            } else fxTransform.alpha
                        }
                ) {
                    if (activeClip.mediaKind == MediaKind.IMAGE) {
                        AsyncImage(
                            model = Uri.parse(activeClip.activePlaybackUri),
                            contentDescription = activeClip.displayName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            colorFilter = colorFilter
                        )
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    player = videoPlayer
                                }
                            },
                            update = { view ->
                                if (view.player !== videoPlayer) view.player = videoPlayer
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        // Subtle color-grade & LUT translucent preview tint over Video SurfaceView
                        val lut = activeClip.colorGrade.lutFilter
                        val tintAlpha = (abs(activeClip.colorGrade.temperature) * 0.28f +
                            if (lut != com.example.data.model.LutFilterPreset.NONE) 0.16f else 0f).coerceIn(0f, 0.35f)
                        if (tintAlpha > 0.01f) {
                            val r = (lut.redGain + activeClip.colorGrade.temperature * 0.4f).coerceIn(0f, 1.5f)
                            val g = lut.greenGain.coerceIn(0f, 1.5f)
                            val b = (lut.blueGain - activeClip.colorGrade.temperature * 0.4f).coerceIn(0f, 1.5f)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Color(
                                            red = (r / 1.5f).coerceIn(0f, 1f),
                                            green = (g / 1.5f).coerceIn(0f, 1f),
                                            blue = (b / 1.5f).coerceIn(0f, 1f),
                                            alpha = tintAlpha
                                        )
                                    )
                            )
                        }
                        if (abs(activeClip.colorGrade.brightness + activeClip.colorGrade.exposure) > 0.03f) {
                            val lum = (activeClip.colorGrade.brightness + activeClip.colorGrade.exposure).coerceIn(-0.6f, 0.6f)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (lum > 0) Color.White.copy(alpha = lum * 0.55f) else Color.Black.copy(alpha = -lum * 0.7f))
                            )
                        }
                    }
                }

                // Vignette preview
                if (activeClip.colorGrade.vignette > 0.05f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = (activeClip.colorGrade.vignette * 0.78f).coerceIn(0f, 0.85f))
                                    )
                                )
                            )
                    )
                }

                // Cinema Scope bars
                if (activeClip.effectPreset == VideoEffectPreset.CINEMATIC) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.11f)
                            .align(Alignment.TopCenter)
                            .background(Color.Black)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.11f)
                            .align(Alignment.BottomCenter)
                            .background(Color.Black)
                    )
                }
            } else {
                // Empty Stage Prompt
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StudioBgDeep),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SK VIDEO EDITOR PRO\n${session.timeline.aspectRatio.label} • ${session.timeline.targetFps} FPS",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 3. PIP Overlay Video/Image Clips (trackIndex >= 1)
            session.timeline.videoClips
                .filter { it.trackIndex >= 1 && session.playheadMs in it.timelineStartMs..it.timelineEndMs }
                .forEach { pipClip ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset {
                                IntOffset(
                                    (pipClip.pipOffsetX * stageWidthPx).roundToInt(),
                                    (pipClip.pipOffsetY * stageHeightPx).roundToInt()
                                )
                            }
                            .fillMaxWidth(pipClip.pipScale.coerceIn(0.2f, 0.85f))
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (session.selectedId == pipClip.id) 2.dp else 1.dp,
                                color = if (session.selectedId == pipClip.id) ElectricCyan else Color.White.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(8.dp)
                            )
                    ) {
                        AsyncImage(
                            model = Uri.parse(pipClip.activePlaybackUri),
                            contentDescription = pipClip.displayName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

            // 4. Interactive Timed Overlay Layers (Text, Hindi Subtitles, Stickers, Image Overlays)
            session.timeline.overlayLayers
                .filter { session.playheadMs in it.startMs..it.endMs }
                .forEach { layer ->
                    OverlayLayerPreviewItem(
                        layer = layer,
                        playheadMs = session.playheadMs,
                        isSelected = session.selectedId == layer.id,
                        stageWidthPx = stageWidthPx,
                        stageHeightPx = stageHeightPx,
                        onSelect = { onSelectOverlay(layer.id) },
                        onDrag = { dx, dy -> onDragOverlay(layer.id, dx, dy) }
                    )
                }

            // 5. Custom Watermark Preview
            if (session.timeline.watermark.enabled) {
                val wm = session.timeline.watermark
                val align = when (wm.position) {
                    "TOP_LEFT" -> Alignment.TopStart
                    "TOP_RIGHT" -> Alignment.TopEnd
                    "BOTTOM_LEFT" -> Alignment.BottomStart
                    else -> Alignment.BottomEnd
                }
                Box(
                    modifier = Modifier
                        .align(align)
                        .padding(8.dp)
                        .alpha(wm.opacity)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioBgDeep.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = wm.text,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayLayerPreviewItem(
    layer: OverlayLayer,
    playheadMs: Long,
    isSelected: Boolean,
    stageWidthPx: Float,
    stageHeightPx: Float,
    onSelect: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    val localMs = (playheadMs - layer.startMs).coerceAtLeast(0L)
    val remMs = (layer.endMs - playheadMs).coerceAtLeast(0L)
    val kf = KeyframeInterpolator.evaluate(
        keyframes = layer.keyframes,
        timeOffsetMs = localMs,
        defaultPosX = layer.posX,
        defaultPosY = layer.posY,
        defaultScale = layer.scale,
        defaultRotation = layer.rotation,
        defaultOpacity = layer.opacity
    )

    var alphaVal = kf.opacity
    var scaleVal = kf.scale
    var extraY = 0f

    val ent = (localMs / 400f).coerceIn(0f, 1f)
    when (layer.entranceAnimation) {
        TextAnimationPreset.FADE -> alphaVal *= ent
        TextAnimationPreset.POP_SCALE -> scaleVal *= (0.4f + 0.6f * ent)
        TextAnimationPreset.SLIDE_UP -> {
            alphaVal *= ent
            extraY = (1f - ent) * 0.1f
        }
        TextAnimationPreset.GLOW_PULSE -> alphaVal *= (0.78f + 0.22f * sin(localMs * 0.01).toFloat())
        else -> Unit
    }
    val ext = (remMs / 350f).coerceIn(0f, 1f)
    if (layer.exitAnimation == TextAnimationPreset.FADE) {
        alphaVal *= ext
    }

    val visibleText = if (layer.entranceAnimation == TextAnimationPreset.TYPEWRITER) {
        val count = ((localMs / 65L).toInt()).coerceIn(1, layer.text.length.coerceAtLeast(1))
        layer.text.take(count)
    } else layer.text

    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (kf.posX * stageWidthPx).roundToInt(),
                        ((kf.posY + extraY) * stageHeightPx).roundToInt()
                    )
                }
                .graphicsLayer {
                    scaleX = scaleVal
                    scaleY = scaleVal
                    rotationZ = kf.rotation
                    alpha = alphaVal.coerceIn(0f, 1f)
                }
                .pointerInput(layer.id) {
                    detectTapGestures(onTap = { onSelect() })
                }
                .pointerInput(layer.id) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x / stageWidthPx, dragAmount.y / stageHeightPx)
                    }
                }
                .then(
                    if (isSelected) Modifier.border(1.5.dp, ElectricCyan, RoundedCornerShape(8.dp)) else Modifier
                )
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (layer.type == OverlayType.STICKER || layer.type == OverlayType.IMAGE) Color.Transparent
                    else Color(layer.backgroundColorHex)
                )
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            when (layer.type) {
                OverlayType.IMAGE -> {
                    layer.imageUri?.let { uriStr ->
                        AsyncImage(
                            model = Uri.parse(uriStr),
                            contentDescription = "Image Overlay",
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
                OverlayType.STICKER -> {
                    Text(
                        text = layer.stickerEmoji ?: "🔥",
                        fontSize = layer.fontSizeSp.sp
                    )
                }
                else -> {
                    val fontOption = OverlayFontOption.fromId(layer.fontId)
                    Text(
                        text = visibleText,
                        style = TextStyle(
                            fontFamily = fontOption.family,
                            fontSize = (layer.fontSizeSp * 0.72f).coerceIn(11f, 38f).sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(layer.textColorHex),
                            shadow = if (layer.shadowEnabled) {
                                Shadow(color = Color(layer.outlineColorHex), blurRadius = 8f)
                            } else null
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private data class FxPreviewTransform(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val tx: Float = 0f,
    val ty: Float = 0f,
    val rotation: Float = 0f,
    val alpha: Float = 1f
)

private fun computeFxPreviewModifier(
    clip: VideoClip,
    localMs: Long,
    kfScale: Float,
    kfX: Float,
    kfY: Float,
    kfRot: Float,
    kfAlpha: Float
): FxPreviewTransform {
    val dur = clip.effectiveDurationMs.coerceAtLeast(300L)
    val progress = (localMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    var sx = kfScale
    var sy = kfScale
    var tx = kfX
    var ty = kfY
    var alpha = kfAlpha

    when (clip.effectPreset) {
        VideoEffectPreset.ZOOM_IN -> {
            val z = 1f + progress * 0.25f * clip.effectIntensity
            sx *= z; sy *= z
        }
        VideoEffectPreset.ZOOM_OUT -> {
            val z = (1f + 0.25f * clip.effectIntensity) - progress * 0.25f * clip.effectIntensity
            sx *= z; sy *= z
        }
        VideoEffectPreset.SHAKE -> {
            sx *= 1.08f; sy *= 1.08f
            tx += sin(localMs * 0.045).toFloat() * 0.025f * clip.effectIntensity
            ty += sin(localMs * 0.062 + 1.3).toFloat() * 0.025f * clip.effectIntensity
        }
        VideoEffectPreset.GLITCH -> {
            if ((localMs / 120L) % 5L == 0L) {
                tx += sin(localMs * 0.25).toFloat() * 0.03f * clip.effectIntensity
            }
        }
        VideoEffectPreset.BRIGHTNESS_PULSE -> {
            alpha *= (0.78f + 0.22f * sin(localMs * 0.008).toFloat())
        }
        VideoEffectPreset.PIP_FRAME -> {
            sx *= 0.78f; sy *= 0.78f
        }
        else -> Unit
    }

    return FxPreviewTransform(sx, sy, tx, ty, kfRot, alpha)
}

private fun buildComposeColorFilter(clip: VideoClip): ColorFilter {
    val g = clip.colorGrade
    val lut = g.lutFilter
    val cm = ColorMatrix()
    cm.setToSaturation((1f + g.saturation + lut.saturationBoost).coerceIn(0f, 2.2f))

    val contrast = (1f + g.contrast + lut.contrastBoost + g.sharpness * 0.15f).coerceIn(0.4f, 2f)
    val brightness = ((g.brightness + g.exposure * 0.7f) * 255f).coerceIn(-160f, 160f)
    val translate = (-0.5f * contrast + 0.5f) * 255f + brightness

    val rGain = (lut.redGain + g.temperature * 0.35f).coerceIn(0.4f, 1.7f)
    val gGain = lut.greenGain.coerceIn(0.4f, 1.7f)
    val bGain = (lut.blueGain - g.temperature * 0.35f).coerceIn(0.4f, 1.7f)

    val gradeMatrix = ColorMatrix(
        floatArrayOf(
            contrast * rGain, 0f, 0f, 0f, translate,
            0f, contrast * gGain, 0f, 0f, translate,
            0f, 0f, contrast * bGain, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    cm.timesAssign(gradeMatrix)
    return ColorFilter.colorMatrix(cm)
}
