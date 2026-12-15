package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.AudioSourceType
import com.example.data.model.AudioTrackClip
import com.example.data.model.OverlayLayer
import com.example.data.model.OverlayType
import com.example.data.model.TransitionType
import com.example.data.model.VideoClip
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTextTrack
import com.example.ui.theme.CoralRecord
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.EmeraldAudioTrack
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletEffectTrack
import com.example.ui.viewmodel.EditorSessionState
import com.example.ui.viewmodel.SelectedItemKind
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MultiLayerTimeline(
    session: EditorSessionState,
    onSeek: (Long) -> Unit,
    onSelectVideo: (String) -> Unit,
    onSelectOverlay: (String) -> Unit,
    onSelectAudio: (String) -> Unit,
    onDragItemStart: (SelectedItemKind, String, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    val pxPerSec = with(density) { session.zoomDpPerSecond.dp.toPx() }
    val pxPerMs = pxPerSec / 1000f

    val totalMs = session.timeline.totalDurationMs.coerceAtLeast(10_000L) + 4_000L
    val timelineWidthDp = ((totalMs / 1000f) * session.zoomDpPerSecond).dp.coerceAtLeast(420.dp)
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()

    // Keep playhead gently in view during playback
    LaunchedEffect(session.playheadMs, session.isPlaying) {
        if (session.isPlaying) {
            val targetPx = (session.playheadMs * pxPerMs).toInt()
            if (targetPx > horizontalScroll.value + 500 || targetPx < horizontalScroll.value) {
                horizontalScroll.scrollTo((targetPx - 140).coerceAtLeast(0))
            }
        }
    }

    val mainClips = session.timeline.videoClips.filter { it.trackIndex == 0 }.sortedBy { it.timelineStartMs }
    val pipClips = session.timeline.videoClips.filter { it.trackIndex >= 1 }.sortedBy { it.timelineStartMs }
    val overlays = session.timeline.overlayLayers.sortedBy { it.startMs }
    val audios = session.timeline.audioClips.sortedBy { it.timelineStartMs }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioBgDeep)
            .border(width = 1.dp, color = StudioBorder)
    ) {
        // Left Track Header Gutter
        Column(
            modifier = Modifier
                .width(46.dp)
                .fillMaxHeight()
                .background(StudioSurface)
                .border(width = 0.5.dp, color = StudioBorder)
        ) {
            // Ruler spacer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(StudioSurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Text("TRK", style = MaterialTheme.typography.labelSmall, color = ElectricCyan, fontSize = 8.sp)
            }
            Column(modifier = Modifier.verticalScroll(verticalScroll)) {
                TrackHeaderCell(icon = Icons.Default.Movie, label = "V1", tint = ElectricCyan, height = 56.dp)
                if (pipClips.isNotEmpty()) {
                    TrackHeaderCell(icon = Icons.Default.Layers, label = "PIP", tint = VioletEffectTrack, height = 42.dp)
                }
                TrackHeaderCell(icon = Icons.Default.TextFields, label = "TXT", tint = AmberTextTrack, height = 40.dp)
                TrackHeaderCell(icon = Icons.Default.Audiotrack, label = "AUD", tint = EmeraldAudioTrack, height = 46.dp)
            }
        }

        // Scrollable Multi-Layer Canvas + Playhead Overlay
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(horizontalScroll)
        ) {
            Column(
                modifier = Modifier
                    .width(timelineWidthDp)
                    .fillMaxHeight()
            ) {
                // 1. Timecode Ruler (Tap & Drag to Scrub Playhead)
                TimelineRuler(
                    totalMs = totalMs,
                    zoomDpPerSecond = session.zoomDpPerSecond,
                    onSeek = onSeek,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                )

                // 2. Vertically Scrollable Tracks Stack
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(verticalScroll)
                ) {
                    // Track V1: Main Video & Images
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .background(Color(0xFF0E131D))
                            .border(0.5.dp, StudioBorder.copy(alpha = 0.5f))
                    ) {
                        if (mainClips.isEmpty()) {
                            Text(
                                text = strings.timelineEmptyPrompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 16.dp)
                            )
                        } else {
                            mainClips.forEachIndexed { idx, clip ->
                                VideoTrackClipBlock(
                                    clip = clip,
                                    isSelected = session.selectedKind == SelectedItemKind.VIDEO && session.selectedId == clip.id,
                                    pxPerMs = pxPerMs,
                                    zoomDpPerSecond = session.zoomDpPerSecond,
                                    accent = ElectricCyan,
                                    bg = ElectricCyanContainer,
                                    onSelect = { onSelectVideo(clip.id) },
                                    onDragDeltaMs = { deltaMs ->
                                        onDragItemStart(SelectedItemKind.VIDEO, clip.id, clip.timelineStartMs + deltaMs)
                                    }
                                )
                                // Transition connector badge between adjacent clips
                                if (idx > 0) {
                                    val xDp = ((clip.timelineStartMs / 1000f) * session.zoomDpPerSecond).dp
                                    val hasTrans = clip.transitionIn != TransitionType.NONE
                                    Box(
                                        modifier = Modifier
                                            .offset(x = xDp - 9.dp, y = 19.dp)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(if (hasTrans) CoralRecord else StudioSurfaceElevated)
                                            .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                                            .clickable { onSelectVideo(clip.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (hasTrans) "✦" else "|",
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Track PIP: Overlay Videos / Image PIPs
                    if (pipClips.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .background(Color(0xFF101220))
                                .border(0.5.dp, StudioBorder.copy(alpha = 0.5f))
                        ) {
                            pipClips.forEach { clip ->
                                VideoTrackClipBlock(
                                    clip = clip,
                                    isSelected = session.selectedKind == SelectedItemKind.VIDEO && session.selectedId == clip.id,
                                    pxPerMs = pxPerMs,
                                    zoomDpPerSecond = session.zoomDpPerSecond,
                                    accent = VioletEffectTrack,
                                    bg = VioletContainer,
                                    onSelect = { onSelectVideo(clip.id) },
                                    onDragDeltaMs = { deltaMs ->
                                        onDragItemStart(SelectedItemKind.VIDEO, clip.id, clip.timelineStartMs + deltaMs)
                                    }
                                )
                            }
                        }
                    }

                    // Track TXT: Text, Subtitles, Stickers & Image Overlays
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .background(Color(0xFF121219))
                            .border(0.5.dp, StudioBorder.copy(alpha = 0.5f))
                    ) {
                        overlays.forEach { layer ->
                            OverlayTrackBlock(
                                layer = layer,
                                isSelected = session.selectedKind == SelectedItemKind.OVERLAY && session.selectedId == layer.id,
                                pxPerMs = pxPerMs,
                                zoomDpPerSecond = session.zoomDpPerSecond,
                                onSelect = { onSelectOverlay(layer.id) },
                                onDragDeltaMs = { deltaMs ->
                                    onDragItemStart(SelectedItemKind.OVERLAY, layer.id, layer.startMs + deltaMs)
                                }
                            )
                        }
                    }

                    // Track AUD: Music, Voiceovers, Extracted Audio, SFX with Real Waveforms
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .background(Color(0xFF0C1514))
                            .border(0.5.dp, StudioBorder.copy(alpha = 0.5f))
                    ) {
                        audios.forEach { audio ->
                            AudioTrackBlock(
                                clip = audio,
                                isSelected = session.selectedKind == SelectedItemKind.AUDIO && session.selectedId == audio.id,
                                pxPerMs = pxPerMs,
                                zoomDpPerSecond = session.zoomDpPerSecond,
                                onSelect = { onSelectAudio(audio.id) },
                                onDragDeltaMs = { deltaMs ->
                                    onDragItemStart(SelectedItemKind.AUDIO, audio.id, audio.timelineStartMs + deltaMs)
                                }
                            )
                        }
                    }
                }
            }

            // Glowing Precision Playhead Needle spanning Ruler + All Tracks
            val playheadX = (session.playheadMs * pxPerMs).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(playheadX - 8, 0) }
                    .width(16.dp)
                    .fillMaxHeight()
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    // Top playhead diamond cap
                    val cap = Path().apply {
                        moveTo(cx - 7f, 0f)
                        lineTo(cx + 7f, 0f)
                        lineTo(cx + 7f, 12f)
                        lineTo(cx, 22f)
                        lineTo(cx - 7f, 12f)
                        close()
                    }
                    drawPath(cap, color = CoralRecord)
                    drawLine(
                        color = CoralRecord,
                        start = Offset(cx, 20f),
                        end = Offset(cx, size.height),
                        strokeWidth = 3f
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackHeaderCell(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    height: Dp
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .border(0.5.dp, StudioBorder.copy(alpha = 0.45f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, fontSize = 8.sp)
    }
}

@Composable
private fun TimelineRuler(
    totalMs: Long,
    zoomDpPerSecond: Float,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val pxPerSec = with(density) { zoomDpPerSecond.dp.toPx() }

    Box(
        modifier = modifier
            .background(StudioSurfaceElevated)
            .testTag("timeline_ruler")
            .pointerInput(zoomDpPerSecond) {
                detectTapGestures { offset ->
                    val ms = ((offset.x / pxPerSec) * 1000f).toLong().coerceAtLeast(0L)
                    onSeek(ms)
                }
            }
            .pointerInput(zoomDpPerSecond) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val ms = ((change.position.x / pxPerSec) * 1000f).toLong().coerceAtLeast(0L)
                    onSeek(ms)
                }
            }
    ) {
        val totalSeconds = (totalMs / 1000L).toInt().coerceAtLeast(10)
        Canvas(modifier = Modifier.fillMaxSize()) {
            for (sec in 0..totalSeconds) {
                val x = sec * pxPerSec
                drawLine(
                    color = Color(0xFF64748B),
                    start = Offset(x, size.height * 0.45f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.6f
                )
                val halfX = x + pxPerSec / 2f
                drawLine(
                    color = Color(0xFF334155),
                    start = Offset(halfX, size.height * 0.72f),
                    end = Offset(halfX, size.height),
                    strokeWidth = 1f
                )
            }
        }
        val stepSec = if (zoomDpPerSecond < 36f) 2 else 1
        for (sec in 0..totalSeconds step stepSec) {
            Text(
                text = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 8.sp),
                color = Color(0xFF94A3B8),
                modifier = Modifier.offset(x = (sec * zoomDpPerSecond + 3f).dp, y = 2.dp)
            )
        }
    }
}

@Composable
private fun VideoTrackClipBlock(
    clip: VideoClip,
    isSelected: Boolean,
    pxPerMs: Float,
    zoomDpPerSecond: Float,
    accent: Color,
    bg: Color,
    onSelect: () -> Unit,
    onDragDeltaMs: (Long) -> Unit
) {
    val startDp = ((clip.timelineStartMs / 1000f) * zoomDpPerSecond).dp
    val widthDp = ((clip.effectiveDurationMs / 1000f) * zoomDpPerSecond).dp.coerceAtLeast(44.dp)

    Box(
        modifier = Modifier
            .offset(x = startDp)
            .width(widthDp)
            .fillMaxHeight()
            .padding(vertical = 3.dp, horizontal = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) Color.White else accent.copy(alpha = 0.65f),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onSelect() }
            .pointerInput(clip.id, pxPerMs) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val deltaMs = (dragAmount / pxPerMs).toLong()
                    if (kotlin.math.abs(deltaMs) > 15L) {
                        onDragDeltaMs(deltaMs)
                    }
                }
            }
    ) {
        AsyncImage(
            model = Uri.parse(clip.activePlaybackUri),
            contentDescription = clip.displayName,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
            alpha = 0.42f
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.65f))
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = clip.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (clip.isMuted) {
                    Icon(Icons.Default.VolumeOff, contentDescription = "Muted", tint = CoralRecord, modifier = Modifier.size(11.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (clip.speed != 1.0f) {
                    TinyTag("${String.format(Locale.US, "%.2gx", clip.speed)}", accent)
                }
                if (clip.isReversed) TinyTag("REV", CoralRecord)
                if (clip.isFreezeFrame) TinyTag("FREEZE", AmberTextTrack)
                if (clip.chromaKey.enabled || clip.chromaKey.aiBackgroundRemoval) TinyTag("KEY", EmeraldAudioTrack)
            }
        }

        // Keyframe diamonds on clip
        clip.keyframes.forEach { kf ->
            val kx = ((kf.timeOffsetMs / 1000f) * zoomDpPerSecond).dp
            Text(
                text = "◆",
                color = AmberTextTrack,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = kx.coerceAtLeast(2.dp), y = (-2).dp)
            )
        }
    }
}

@Composable
private fun OverlayTrackBlock(
    layer: OverlayLayer,
    isSelected: Boolean,
    pxPerMs: Float,
    zoomDpPerSecond: Float,
    onSelect: () -> Unit,
    onDragDeltaMs: (Long) -> Unit
) {
    val startDp = ((layer.startMs / 1000f) * zoomDpPerSecond).dp
    val widthDp = ((layer.durationMs / 1000f) * zoomDpPerSecond).dp.coerceAtLeast(48.dp)

    Row(
        modifier = Modifier
            .offset(x = startDp)
            .width(widthDp)
            .fillMaxHeight()
            .padding(vertical = 3.dp, horizontal = 1.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(AmberContainer)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) Color.White else AmberTextTrack,
                shape = RoundedCornerShape(7.dp)
            )
            .clickable { onSelect() }
            .pointerInput(layer.id, pxPerMs) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val deltaMs = (dragAmount / pxPerMs).toLong()
                    if (kotlin.math.abs(deltaMs) > 15L) onDragDeltaMs(deltaMs)
                }
            }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (layer.type == OverlayType.SUBTITLE) Icons.Default.Subtitles else Icons.Default.TextFields,
            contentDescription = null,
            tint = AmberTextTrack,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = layer.stickerEmoji ?: layer.text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AudioTrackBlock(
    clip: AudioTrackClip,
    isSelected: Boolean,
    pxPerMs: Float,
    zoomDpPerSecond: Float,
    onSelect: () -> Unit,
    onDragDeltaMs: (Long) -> Unit
) {
    val startDp = ((clip.timelineStartMs / 1000f) * zoomDpPerSecond).dp
    val widthDp = ((clip.effectiveDurationMs / 1000f) * zoomDpPerSecond).dp.coerceAtLeast(52.dp)

    Box(
        modifier = Modifier
            .offset(x = startDp)
            .width(widthDp)
            .fillMaxHeight()
            .padding(vertical = 3.dp, horizontal = 1.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(EmeraldContainer)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) Color.White else EmeraldAudioTrack,
                shape = RoundedCornerShape(7.dp)
            )
            .clickable { onSelect() }
            .pointerInput(clip.id, pxPerMs) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val deltaMs = (dragAmount / pxPerMs).toLong()
                    if (kotlin.math.abs(deltaMs) > 15L) onDragDeltaMs(deltaMs)
                }
            }
    ) {
        // Real PCM Audio Waveform Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            val peaks = clip.waveformPeaks.ifEmpty { listOf(0.3f, 0.7f, 0.5f, 0.85f, 0.4f, 0.6f) }
            val barCount = (size.width / 4.5f).toInt().coerceIn(8, 160)
            val step = size.width / barCount
            val midY = size.height / 2f
            for (i in 0 until barCount) {
                val p = peaks[(i * peaks.size / barCount).coerceIn(0, peaks.lastIndex)]
                val barH = (p * size.height * 0.9f).coerceAtLeast(4f)
                val x = i * step + step * 0.5f
                drawLine(
                    color = if (clip.isMuted) Color.Gray else EmeraldAudioTrack.copy(alpha = 0.72f),
                    start = Offset(x, midY - barH / 2f),
                    end = Offset(x, midY + barH / 2f),
                    strokeWidth = 2.2f
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val icon = when (clip.sourceType) {
                AudioSourceType.VOICEOVER -> Icons.Default.Mic
                AudioSourceType.SFX -> Icons.Default.GraphicEq
                else -> Icons.Default.Audiotrack
            }
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = clip.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun TinyTag(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.25f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}
