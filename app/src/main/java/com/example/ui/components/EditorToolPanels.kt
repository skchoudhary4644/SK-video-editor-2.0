package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LutFilterPreset
import com.example.data.model.MediaKind
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberTextTrack
import com.example.ui.theme.CoralRecord
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAudioTrack
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VioletEffectTrack
import com.example.ui.viewmodel.EditorSessionState
import com.example.ui.viewmodel.StudioViewModel
import java.util.Locale

@Composable
fun MediaImportPanel(
    onPickMainVisuals: () -> Unit,
    onPickPipVisual: () -> Unit,
    onPickImageOverlay: () -> Unit,
    onPickAudio: () -> Unit,
    onAddBuiltInBackdrop: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionTileButton(
                icon = Icons.Default.VideoCall,
                label = strings.addVideoOrPhoto,
                accent = ElectricCyan,
                onClick = onPickMainVisuals,
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_video_photo_button")
            )
            ActionTileButton(
                icon = Icons.Default.Layers,
                label = strings.addOverlayLayer,
                accent = VioletEffectTrack,
                onClick = onPickPipVisual,
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_pip_button")
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionTileButton(
                icon = Icons.Default.Audiotrack,
                label = strings.addAudioMusic,
                accent = EmeraldAudioTrack,
                onClick = onPickAudio,
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_audio_button")
            )
            ActionTileButton(
                icon = Icons.Default.AddPhotoAlternate,
                label = "Image Layer",
                accent = AmberTextTrack,
                onClick = onPickImageOverlay,
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_image_overlay_button")
            )
        }
        OutlinedButton(
            onClick = onAddBuiltInBackdrop,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .testTag("add_builtin_backdrop_button")
        ) {
            Icon(Icons.Default.Wallpaper, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("${strings.builtInAssets}: Pro Studio Backdrop", color = Color.White, fontSize = 12.sp)
        }
    }
}

@Composable
fun ClipEditPanel(
    session: EditorSessionState,
    viewModel: StudioViewModel
) {
    val strings = LocalAppStrings.current
    val clip = session.selectedVideoClip

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Quick Universal Clip Actions
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                MiniActionPill(Icons.Default.ContentCut, strings.split, ElectricCyan, "split_clip_btn") {
                    viewModel.splitSelectedAtPlayhead()
                }
            }
            item {
                MiniActionPill(Icons.Default.FileCopy, strings.duplicate, ElectricCyan, "duplicate_clip_btn") {
                    viewModel.duplicateSelectedItem()
                }
            }
            item {
                MiniActionPill(Icons.Default.ContentCopy, strings.copy, AmberTextTrack, "copy_clip_btn") {
                    viewModel.copySelectedItem()
                }
            }
            if (session.hasClipboard) {
                item {
                    MiniActionPill(Icons.Default.ContentPaste, strings.paste, EmeraldAudioTrack, "paste_clip_btn") {
                        viewModel.pasteAtPlayhead()
                    }
                }
            }
            item {
                MiniActionPill(Icons.Default.AcUnit, strings.freezeFrame, ElectricCyan, "freeze_clip_btn") {
                    viewModel.createFreezeFrameAtPlayhead()
                }
            }
            item {
                MiniActionPill(
                    Icons.Default.FastRewind,
                    if (clip?.isReversed == true) "Forward" else strings.reverse,
                    CoralRecord,
                    "reverse_clip_btn"
                ) {
                    viewModel.toggleReverseSelectedVideo()
                }
            }
            item {
                MiniActionPill(Icons.Default.GraphicEq, strings.extractAudio, EmeraldAudioTrack, "extract_audio_btn") {
                    viewModel.extractAudioFromSelectedVideo()
                }
            }
            item {
                MiniActionPill(Icons.Default.Delete, strings.delete, Color(0xFFFF4D6A), "delete_clip_btn") {
                    viewModel.deleteSelectedItem()
                }
            }
        }

        if (clip == null) {
            Text(
                text = "Tap a video or image clip on the timeline to trim, adjust speed, crop, rotate, or stabilize.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return
        }

        // Transform & Order row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallIconAction(Icons.Default.RotateRight, "90°") {
                viewModel.updateSelectedVideoClip { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
            }
            SmallIconAction(Icons.Default.Flip, if (clip.flipHorizontal) "Flip H ✓" else "Flip H") {
                viewModel.updateSelectedVideoClip { it.copy(flipHorizontal = !it.flipHorizontal) }
            }
            SmallIconAction(Icons.Default.Flip, if (clip.flipVertical) "Flip V ✓" else "Flip V") {
                viewModel.updateSelectedVideoClip { it.copy(flipVertical = !it.flipVertical) }
            }
            SmallIconAction(Icons.AutoMirrored.Filled.ArrowBack, "Left") {
                viewModel.moveSelectedVideoOrder(-1)
            }
            SmallIconAction(Icons.AutoMirrored.Filled.ArrowForward, "Right") {
                viewModel.moveSelectedVideoOrder(1)
            }
        }

        // Speed Control (0.25x to 4.0x)
        StudioSliderRow(
            label = "${strings.speed}: ${String.format(Locale.US, "%.2fx", clip.speed)}",
            value = clip.speed,
            valueRange = 0.25f..4.0f,
            accent = ElectricCyan,
            onValueChange = { sp -> viewModel.updateSelectedVideoClip { it.copy(speed = sp) } }
        )

        // Trim / Duration Sliders
        if (clip.mediaKind == MediaKind.IMAGE) {
            StudioSliderRow(
                label = "Clip Duration: ${String.format(Locale.US, "%.1fs", clip.effectiveDurationMs / 1000f)}",
                value = clip.trimEndMs.toFloat(),
                valueRange = 1000f..20000f,
                accent = AmberTextTrack,
                onValueChange = { dur ->
                    viewModel.updateSelectedVideoClip { it.copy(trimStartMs = 0L, trimEndMs = dur.toLong(), sourceDurationMs = dur.toLong()) }
                }
            )
        } else {
            val maxDur = clip.sourceDurationMs.coerceAtLeast(1000L).toFloat()
            StudioSliderRow(
                label = "Trim In: ${String.format(Locale.US, "%.1fs", clip.trimStartMs / 1000f)}",
                value = clip.trimStartMs.toFloat().coerceIn(0f, (clip.trimEndMs - 300L).coerceAtLeast(0L).toFloat()),
                valueRange = 0f..(maxDur - 300f).coerceAtLeast(100f),
                accent = ElectricCyan,
                onValueChange = { s ->
                    viewModel.updateSelectedVideoClip { c ->
                        val newS = s.toLong().coerceAtMost(c.trimEndMs - 300L).coerceAtLeast(0L)
                        c.copy(trimStartMs = newS)
                    }
                }
            )
            StudioSliderRow(
                label = "Trim Out: ${String.format(Locale.US, "%.1fs", clip.trimEndMs / 1000f)}",
                value = clip.trimEndMs.toFloat().coerceIn((clip.trimStartMs + 300L).toFloat(), maxDur),
                valueRange = (clip.trimStartMs + 300L).toFloat().coerceAtMost(maxDur)..maxDur,
                accent = CoralRecord,
                onValueChange = { e ->
                    viewModel.updateSelectedVideoClip { c ->
                        val newE = e.toLong().coerceAtLeast(c.trimStartMs + 300L).coerceAtMost(c.sourceDurationMs)
                        c.copy(trimEndMs = newE)
                    }
                }
            )
        }

        // Crop Zoom margin slider & Stabilization switch
        val cropInset = clip.cropLeft
        StudioSliderRow(
            label = "Crop Frame: ${(cropInset * 200).toInt()}%",
            value = cropInset,
            valueRange = 0f..0.32f,
            accent = VioletEffectTrack,
            onValueChange = { inset ->
                viewModel.updateSelectedVideoClip {
                    it.copy(cropLeft = inset, cropTop = inset, cropRight = 1f - inset, cropBottom = 1f - inset)
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(strings.stabilization, style = MaterialTheme.typography.labelLarge, color = Color.White)
            Switch(
                checked = clip.stabilizationEnabled,
                onCheckedChange = { enabled ->
                    viewModel.updateSelectedVideoClip { it.copy(stabilizationEnabled = enabled) }
                }
            )
        }
    }
}

@Composable
fun ColorGradePanel(
    session: EditorSessionState,
    viewModel: StudioViewModel
) {
    val strings = LocalAppStrings.current
    val clip = session.selectedVideoClip
    if (clip == null) {
        EmptySelectionNotice("Select a video or photo clip on the timeline for Color Grading & LUTs.")
        return
    }
    val g = clip.colorGrade

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(strings.lutFilters, style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LutFilterPreset.entries) { lut ->
                FilterChip(
                    selected = g.lutFilter == lut,
                    onClick = {
                        viewModel.updateSelectedVideoClip { it.copy(colorGrade = it.colorGrade.copy(lutFilter = lut)) }
                    },
                    label = { Text(lut.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan,
                        selectedLabelColor = StudioBgDeep
                    )
                )
            }
        }

        StudioSliderRow("${strings.brightness}: ${(g.brightness * 100).toInt()}", g.brightness, -0.5f..0.5f, ElectricCyan) { v ->
            viewModel.updateSelectedVideoClip { it.copy(colorGrade = it.colorGrade.copy(brightness = v)) }
        }
        StudioSliderRow("${strings.contrast}: ${(g.contrast * 100).toInt()}", g.contrast, -0.5f..0.5f, ElectricCyan) { v ->
            viewModel.updateSelectedVideoClip { it.copy(colorGrade = it.colorGrade.copy(contrast = v)) }
        }
        StudioSliderRow("${strings.saturation}: ${(g.saturation * 100).toInt()}", g.saturation, -1f..1f, AmberTextTrack) { v ->
            viewModel.updateSelectedVideoClip { it.copy(colorGrade = it.colorGrade.copy(saturation = v)) }
        }
        StudioSliderRow("${strings.temperature}: ${(g.temperature * 100).toInt()}", g.temperature, -0.5f..0.5f, CoralRecord) { v ->
            viewModel.updateSelectedVideoClip { it.copy(colorGrade = it.colorGrade.copy(temperature = v)) }
        }
        StudioSliderRow("${strings.exposure}: ${(g.exposure * 100).toInt()}", g.exposure, -0.5f..0.5f, ElectricCyan) { v ->
            viewModel.updateSelectedVideoClip { it.copy(colorGrade = it.colorGrade.copy(exposure = v)) }
        }
        StudioSliderRow("${strings.sharpness}: ${(g.sharpness * 100).toInt()}%", g.sharpness, 0f..1f, EmeraldAudioTrack) { v ->
            viewModel.updateSelectedVideoClip { it.copy(colorGrade = it.colorGrade.copy(sharpness = v)) }
        }
        StudioSliderRow("${strings.vignette}: ${(g.vignette * 100).toInt()}%", g.vignette, 0f..1f, VioletEffectTrack) { v ->
            viewModel.updateSelectedVideoClip { it.copy(colorGrade = it.colorGrade.copy(vignette = v)) }
        }
    }
}

@Composable
fun ChromaKeyPanel(
    session: EditorSessionState,
    viewModel: StudioViewModel,
    onPickBackgroundMedia: () -> Unit
) {
    val strings = LocalAppStrings.current
    val clip = session.selectedVideoClip
    if (clip == null) {
        EmptySelectionNotice("Select a video clip on the timeline to enable Green Screen / Chroma Key.")
        return
    }
    val ck = clip.chromaKey
    val keyColors = listOf(
        "Green" to 0xFF00C853L,
        "Pure Green" to 0xFF00FF00L,
        "Blue Screen" to 0xFF0055FFL,
        "Cyan" to 0xFF00E5FFL,
        "Magenta" to 0xFFE91E63L
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(strings.enableChromaKey, style = MaterialTheme.typography.titleSmall, color = Color.White)
            Switch(
                checked = ck.enabled,
                onCheckedChange = { on ->
                    viewModel.updateSelectedVideoClip { it.copy(chromaKey = it.chromaKey.copy(enabled = on)) }
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(strings.aiBackgroundRemoval, style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
            Switch(
                checked = ck.aiBackgroundRemoval,
                onCheckedChange = { on ->
                    viewModel.updateSelectedVideoClip {
                        it.copy(chromaKey = it.chromaKey.copy(aiBackgroundRemoval = on, useBuiltInStudioBg = on || it.chromaKey.useBuiltInStudioBg))
                    }
                }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Key Color:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            keyColors.forEach { (_, hex) ->
                val selected = ck.keyColorHex == hex
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else StudioBorder, CircleShape)
                        .clickable {
                            viewModel.updateSelectedVideoClip {
                                it.copy(chromaKey = it.chromaKey.copy(keyColorHex = hex, enabled = true))
                            }
                        }
                )
            }
        }

        StudioSliderRow("${strings.keyIntensity}: ${(ck.intensity * 100).toInt()}%", ck.intensity, 0.1f..0.95f, EmeraldAudioTrack) { v ->
            viewModel.updateSelectedVideoClip { it.copy(chromaKey = it.chromaKey.copy(intensity = v)) }
        }
        StudioSliderRow("${strings.edgeRefinement}: ${(ck.edgeRefinement * 100).toInt()}%", ck.edgeRefinement, 0.05f..0.9f, ElectricCyan) { v ->
            viewModel.updateSelectedVideoClip { it.copy(chromaKey = it.chromaKey.copy(edgeRefinement = v)) }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    viewModel.updateSelectedVideoClip {
                        it.copy(chromaKey = it.chromaKey.copy(enabled = true, useBuiltInStudioBg = true, backgroundUri = null))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioBgDeep),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(strings.builtInStudioBg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OutlinedButton(
                onClick = onPickBackgroundMedia,
                border = BorderStroke(1.dp, EmeraldAudioTrack),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Image, contentDescription = null, tint = EmeraldAudioTrack, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.pickBackground, fontSize = 11.sp, color = Color.White, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun ActionTileButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        color = StudioSurfaceElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
        }
    }
}

@Composable
internal fun MiniActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
        color = StudioSurfaceElevated,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

@Composable
internal fun SmallIconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = ElectricCyan, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
internal fun StudioSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = Color.White
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = StudioBorder
            ),
            modifier = Modifier.height(28.dp)
        )
    }
}

@Composable
internal fun EmptySelectionNotice(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
