package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AnimationCurve
import com.example.data.model.OverlayType
import com.example.data.model.TextAnimationPreset
import com.example.data.model.TransitionType
import com.example.data.model.VideoEffectPreset
import com.example.engine.AudioProcessingEngine
import com.example.engine.CaptionRecognitionState
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberTextTrack
import com.example.ui.theme.CoralRecord
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAudioTrack
import com.example.ui.theme.OverlayFontOption
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VioletEffectTrack
import com.example.ui.viewmodel.EditorSessionState
import com.example.ui.viewmodel.SelectedItemKind
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun EffectsAndTransitionsPanel(
    session: EditorSessionState,
    viewModel: StudioViewModel
) {
    val strings = LocalAppStrings.current
    val clip = session.selectedVideoClip
    if (clip == null) {
        EmptySelectionNotice("Select a video clip on the timeline to apply Effects & Transitions.")
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(strings.effects, style = MaterialTheme.typography.labelLarge, color = VioletEffectTrack)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(VideoEffectPreset.entries) { fx ->
                FilterChip(
                    selected = clip.effectPreset == fx,
                    onClick = { viewModel.updateSelectedVideoClip { it.copy(effectPreset = fx) } },
                    label = { Text(fx.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = VioletEffectTrack,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        if (clip.effectPreset != VideoEffectPreset.NONE) {
            StudioSliderRow(
                label = "Effect Intensity: ${(clip.effectIntensity * 100).toInt()}%",
                value = clip.effectIntensity,
                valueRange = 0.1f..1.0f,
                accent = VioletEffectTrack
            ) { v ->
                viewModel.updateSelectedVideoClip { it.copy(effectIntensity = v) }
            }
        }

        Text(strings.transitions, style = MaterialTheme.typography.labelLarge, color = CoralRecord)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TransitionType.entries) { tr ->
                FilterChip(
                    selected = clip.transitionIn == tr,
                    onClick = { viewModel.updateSelectedVideoClip { it.copy(transitionIn = tr) } },
                    label = { Text(tr.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CoralRecord,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        if (clip.transitionIn != TransitionType.NONE) {
            StudioSliderRow(
                label = "Transition Duration: ${clip.transitionDurationMs} ms",
                value = clip.transitionDurationMs.toFloat(),
                valueRange = 200f..1500f,
                accent = CoralRecord
            ) { ms ->
                viewModel.updateSelectedVideoClip { it.copy(transitionDurationMs = ms.toLong()) }
            }
        }

        if (clip.trackIndex >= 1) {
            StudioSliderRow(
                label = "PIP Scale: ${(clip.pipScale * 100).toInt()}%",
                value = clip.pipScale,
                valueRange = 0.2f..0.85f,
                accent = ElectricCyan
            ) { s ->
                viewModel.updateSelectedVideoClip { it.copy(pipScale = s) }
            }
        }
    }
}

@Composable
fun KeyframeAnimationPanel(
    session: EditorSessionState,
    viewModel: StudioViewModel
) {
    val strings = LocalAppStrings.current
    val hasTarget = session.selectedKind == SelectedItemKind.VIDEO || session.selectedKind == SelectedItemKind.OVERLAY
    if (!hasTarget) {
        EmptySelectionNotice("Select a Video Clip or Text/Sticker Layer to animate Position, Scale, Rotation, and Opacity keyframes.")
        return
    }

    var posX by remember(session.selectedId, session.playheadMs) { mutableFloatStateOf(session.selectedOverlayLayer?.posX ?: 0f) }
    var posY by remember(session.selectedId, session.playheadMs) { mutableFloatStateOf(session.selectedOverlayLayer?.posY ?: 0f) }
    var scale by remember(session.selectedId, session.playheadMs) { mutableFloatStateOf(session.selectedOverlayLayer?.scale ?: 1f) }
    var rotation by remember(session.selectedId, session.playheadMs) { mutableFloatStateOf(session.selectedOverlayLayer?.rotation ?: 0f) }
    var opacity by remember(session.selectedId, session.playheadMs) { mutableFloatStateOf(session.selectedOverlayLayer?.opacity ?: 1f) }
    var curve by remember { mutableStateOf(AnimationCurve.EASE_IN_OUT) }

    val existingCount = session.selectedVideoClip?.keyframes?.size
        ?: session.selectedOverlayLayer?.keyframes?.size ?: 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { viewModel.upsertKeyframeAtPlayhead(posX, posY, scale, rotation, opacity, curve) },
                colors = ButtonDefaults.buttonColors(containerColor = AmberTextTrack, contentColor = StudioBgDeep),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("add_keyframe_button")
            ) {
                Text("◆ ${strings.addKeyframe} ($existingCount)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { viewModel.removeKeyframeNearPlayhead() },
                border = BorderStroke(1.dp, CoralRecord),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(strings.removeKeyframe, color = CoralRecord, fontSize = 11.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimationCurve.entries.forEach { c ->
                FilterChip(
                    selected = curve == c,
                    onClick = { curve = c },
                    label = { Text(c.label, fontSize = 10.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan,
                        selectedLabelColor = StudioBgDeep
                    )
                )
            }
        }

        StudioSliderRow("Position X: ${(posX * 100).toInt()}%", posX, -0.45f..0.45f, ElectricCyan) { posX = it }
        StudioSliderRow("Position Y: ${(posY * 100).toInt()}%", posY, -0.45f..0.45f, ElectricCyan) { posY = it }
        StudioSliderRow("Scale: ${String.format("%.2fx", scale)}", scale, 0.25f..2.5f, AmberTextTrack) { scale = it }
        StudioSliderRow("Rotation: ${rotation.toInt()}°", rotation, -180f..180f, VioletEffectTrack) { rotation = it }
        StudioSliderRow("Opacity: ${(opacity * 100).toInt()}%", opacity, 0f..1f, EmeraldAudioTrack) { opacity = it }
    }
}

@Composable
fun TextAndCaptionsPanel(
    session: EditorSessionState,
    captionState: CaptionRecognitionState,
    language: AppLanguage,
    viewModel: StudioViewModel,
    onRequestAutoCaption: (Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val selected = session.selectedOverlayLayer
    val stickers = listOf("🔥", "🎬", "⭐", "💥", "❤️", "👑", "🚀", "🔔", "🎵", "🇮🇳", "✨", "⚡")
    val textColors = listOf(0xFFFFFFFFL, 0xFF00E5FFL, 0xFFFFEB3BL, 0xFFFF5722L, 0xFF00E676L, 0xFFFF4081L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Add Text / Subtitle / Auto Captions buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { viewModel.addTextOverlay(type = OverlayType.TEXT) },
                colors = ButtonDefaults.buttonColors(containerColor = AmberTextTrack, contentColor = StudioBgDeep),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("add_text_layer_button")
            ) {
                Icon(Icons.Default.Title, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.addTextLayer, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
            }

            Button(
                onClick = {
                    if (captionState.isListening) viewModel.stopAutoCaptionListening()
                    else onRequestAutoCaption(language == AppLanguage.HINDI)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (captionState.isListening) CoralRecord else ElectricCyan,
                    contentColor = if (captionState.isListening) Color.White else StudioBgDeep
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("auto_captions_button")
            ) {
                Icon(
                    if (captionState.isListening) Icons.Default.Stop else Icons.Default.ClosedCaption,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    if (captionState.isListening) strings.stopListening else strings.autoCaptions,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }

        if (captionState.isListening || captionState.partialText.isNotBlank() || captionState.lastError != null) {
            Surface(
                color = StudioSurfaceElevated,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
            ) {
                Text(
                    text = when {
                        captionState.partialText.isNotBlank() -> "Listening: ${captionState.partialText}"
                        captionState.isListening -> "Speak now (${captionState.languageTag})..."
                        else -> captionState.lastError.orEmpty()
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricCyan,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Stickers & Emojis Strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(stickers) { emoji ->
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.addStickerOverlay(emoji) },
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(emoji, fontSize = 20.sp)
                    }
                }
            }
        }

        // Selected Text / Overlay Inspector
        if (selected != null) {
            OutlinedTextField(
                value = selected.text,
                onValueChange = { txt -> viewModel.updateSelectedOverlay { it.copy(text = txt) } },
                label = { Text("Text / हिंदी सबटाइटल") },
                singleLine = false,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("overlay_text_input")
            )

            // Fonts (Hindi Devanagari + Stylish English Fonts)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(OverlayFontOption.entries) { fontOpt ->
                    FilterChip(
                        selected = selected.fontId == fontOpt.id,
                        onClick = { viewModel.updateSelectedOverlay { it.copy(fontId = fontOpt.id) } },
                        label = { Text(fontOpt.label, fontFamily = fontOpt.family, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberTextTrack,
                            selectedLabelColor = StudioBgDeep
                        )
                    )
                }
            }

            // Text color swatches + Shadow toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    textColors.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    if (selected.textColorHex == hex) 2.dp else 1.dp,
                                    if (selected.textColorHex == hex) ElectricCyan else StudioBorder,
                                    CircleShape
                                )
                                .clickable { viewModel.updateSelectedOverlay { it.copy(textColorHex = hex) } }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Shadow", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Switch(
                        checked = selected.shadowEnabled,
                        onCheckedChange = { sh -> viewModel.updateSelectedOverlay { it.copy(shadowEnabled = sh) } }
                    )
                }
            }

            // Entrance Animation Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TextAnimationPreset.entries) { anim ->
                    FilterChip(
                        selected = selected.entranceAnimation == anim,
                        onClick = { viewModel.updateSelectedOverlay { it.copy(entranceAnimation = anim) } },
                        label = { Text("In: ${anim.label}", fontSize = 10.sp) }
                    )
                }
            }

            StudioSliderRow("Size: ${selected.fontSizeSp.toInt()}sp", selected.fontSizeSp, 12f..64f, AmberTextTrack) { sz ->
                viewModel.updateSelectedOverlay { it.copy(fontSizeSp = sz) }
            }
            StudioSliderRow("Outline: ${selected.outlineWidth.toInt()}px", selected.outlineWidth, 0f..10f, ElectricCyan) { ow ->
                viewModel.updateSelectedOverlay { it.copy(outlineWidth = ow) }
            }
            StudioSliderRow("Duration: ${String.format("%.1fs", selected.durationMs / 1000f)}", selected.durationMs.toFloat(), 500f..15000f, EmeraldAudioTrack) { dur ->
                viewModel.updateSelectedOverlay { it.copy(endMs = it.startMs + dur.toLong()) }
            }
        }

        // Custom Watermark Section
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.watermark, style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                    Switch(
                        checked = session.timeline.watermark.enabled,
                        onCheckedChange = { on -> viewModel.updateWatermark { it.copy(enabled = on) } }
                    )
                }
                if (session.timeline.watermark.enabled) {
                    OutlinedTextField(
                        value = session.timeline.watermark.text,
                        onValueChange = { txt -> viewModel.updateWatermark { it.copy(text = txt) } },
                        singleLine = true,
                        label = { Text("Custom Watermark Text") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun AudioStudioPanel(
    session: EditorSessionState,
    language: AppLanguage,
    viewModel: StudioViewModel,
    onPickMusic: () -> Unit,
    onRequestVoiceoverRecord: () -> Unit
) {
    val strings = LocalAppStrings.current
    val audioClip = session.selectedAudioClip
    val videoClip = session.selectedVideoClip

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPickMusic,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAudioTrack, contentColor = StudioBgDeep),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("audio_panel_import_music")
            ) {
                Icon(Icons.Default.Audiotrack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.addAudioMusic, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
            }

            Button(
                onClick = {
                    if (session.isRecordingVoiceover) viewModel.stopVoiceoverRecording()
                    else onRequestVoiceoverRecord()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (session.isRecordingVoiceover) Color(0xFFFF1744) else CoralRecord,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("record_voiceover_button")
            ) {
                Icon(
                    if (session.isRecordingVoiceover) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (session.isRecordingVoiceover) strings.stopRecording else strings.recordVoiceover,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }

        // Live Microphone Level Meter during Voiceover Recording
        if (session.isRecordingVoiceover) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("● RECORDING LIVE VOICEOVER (WAV + NOISE SUPPRESSOR)", style = MaterialTheme.typography.labelSmall, color = CoralRecord)
                LinearProgressIndicator(
                    progress = { session.voiceoverAmplitude.coerceIn(0.04f, 1f) },
                    color = CoralRecord,
                    trackColor = StudioSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }

        // Built-in Synthesized Sound Effects Library
        Text(strings.soundEffects, style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AudioProcessingEngine.builtInSfxLibrary, key = { it.id }) { sfx ->
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.addBuiltInSfx(sfx) },
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, EmeraldAudioTrack.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = EmeraldAudioTrack, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (language == AppLanguage.HINDI) sfx.titleHi else sfx.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Selected Audio Clip Mixer Controls
        if (audioClip != null) {
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, EmeraldAudioTrack.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(audioClip.displayName, style = MaterialTheme.typography.titleSmall, color = EmeraldAudioTrack)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SmallIconAction(
                                if (audioClip.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                if (audioClip.isMuted) "Muted" else "Mute"
                            ) {
                                viewModel.updateSelectedAudioClip { it.copy(isMuted = !it.isMuted) }
                            }
                            SmallIconAction(Icons.Default.Delete, "Del") {
                                viewModel.deleteSelectedItem()
                            }
                        }
                    }

                    StudioSliderRow("${strings.volume}: ${(audioClip.volume * 100).toInt()}%", audioClip.volume, 0f..2f, EmeraldAudioTrack) { v ->
                        viewModel.updateSelectedAudioClip { it.copy(volume = v) }
                    }
                    StudioSliderRow("${strings.fadeIn}: ${audioClip.fadeInMs}ms", audioClip.fadeInMs.toFloat(), 0f..3000f, ElectricCyan) { ms ->
                        viewModel.updateSelectedAudioClip { it.copy(fadeInMs = ms.toLong()) }
                    }
                    StudioSliderRow("${strings.fadeOut}: ${audioClip.fadeOutMs}ms", audioClip.fadeOutMs.toFloat(), 0f..3000f, CoralRecord) { ms ->
                        viewModel.updateSelectedAudioClip { it.copy(fadeOutMs = ms.toLong()) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.noiseReduction, style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Switch(
                            checked = audioClip.noiseReductionEnabled,
                            onCheckedChange = { nr -> viewModel.updateSelectedAudioClip { it.copy(noiseReductionEnabled = nr) } }
                        )
                    }
                }
            }
        } else if (videoClip != null) {
            // Video Clip Original Audio Controls
            StudioSliderRow("Video Audio Volume: ${(videoClip.volume * 100).toInt()}%", videoClip.volume, 0f..2f, EmeraldAudioTrack) { v ->
                viewModel.updateSelectedVideoClip { it.copy(volume = v) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.updateSelectedVideoClip { it.copy(isMuted = !it.isMuted) } },
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (videoClip.isMuted) "Unmute Video" else "Mute Video", color = Color.White, fontSize = 11.sp)
                }
                Button(
                    onClick = { viewModel.extractAudioFromSelectedVideo() },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioBgDeep),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.extractAudio, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }
    }
}
