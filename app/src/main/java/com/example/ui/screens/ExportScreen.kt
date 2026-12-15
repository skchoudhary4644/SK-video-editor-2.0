package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExportResolution
import com.example.data.model.VideoCodecOption
import com.example.engine.ExportUiState
import com.example.engine.MediaMetadataHelper
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberTextTrack
import com.example.ui.theme.CoralRecord
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAudioTrack
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.viewmodel.StudioViewModel
import java.util.Locale

@Composable
fun ExportScreen(
    viewModel: StudioViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val caps = viewModel.deviceCapabilities
    val settings = session.exportSettings

    val (outW, outH) = MediaMetadataHelper.resolveOutputDimensions(
        resolution = settings.resolution,
        aspectWidth = session.timeline.aspectRatio.widthWeight,
        aspectHeight = session.timeline.aspectRatio.heightWeight
    )
    val durationSec = (session.timeline.totalDurationMs / 1000f).coerceAtLeast(1f)
    val estSizeMb = ((settings.bitrateMbps * 1000f / 8f) * durationSec) / 1024f

    BackHandler {
        if (exportState is ExportUiState.Exporting) {
            viewModel.cancelExport()
        }
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            if (exportState !is ExportUiState.Exporting) {
                viewModel.exportEngine.resetState()
            }
        }
    }

    fun launchShare(targetPkg: String?) {
        val done = exportState as? ExportUiState.Completed ?: return
        val intent = viewModel.exportEngine.buildShareIntent(done.outputFile, done.galleryUri, targetPkg)
        val launched = runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Video"))
        }.isSuccess
        if (!launched && targetPkg != null) {
            // Fallback to universal chooser if app is not installed
            val fallback = viewModel.exportEngine.buildShareIntent(done.outputFile, done.galleryUri, null)
            runCatching { context.startActivity(Intent.createChooser(fallback, "Share Video")) }
        }
    }

    Scaffold(
        containerColor = StudioBgDeep,
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(StudioSurface)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (exportState is ExportUiState.Exporting) viewModel.cancelExport()
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(strings.exportSettingsTitle, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "${session.projectName} • ${outW}×${outH} • ${session.timeline.aspectRatio.label}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = ElectricCyan
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Summary Telemetry Banner
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("OUTPUT MASTER", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                            Text(
                                "${outW} × ${outH} MP4",
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                                color = Color.White
                            )
                            Text(
                                "${settings.fps} FPS • ${settings.codec.label} • Est. ~${String.format(Locale.US, "%.1f MB", estSizeMb)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Default.MovieFilter, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(38.dp))
                    }
                }

                // Resolution Selector (with real hardware 4K support detection)
                SectionCard(title = strings.resolution) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportResolution.entries.forEach { res ->
                            val supported = res != ExportResolution.UHD4K || caps.supports4K
                            FilterChip(
                                selected = settings.resolution == res,
                                enabled = supported && exportState !is ExportUiState.Exporting,
                                onClick = { viewModel.updateExportSettings { it.copy(resolution = res) } },
                                label = {
                                    Text(
                                        text = when (res) {
                                            ExportResolution.P480 -> "480p"
                                            ExportResolution.P720 -> "720p"
                                            ExportResolution.P1080 -> "1080p"
                                            ExportResolution.UHD4K -> if (caps.supports4K) "4K" else "4K (N/A)"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan,
                                    selectedLabelColor = StudioBgDeep
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Frame Rate Selector
                SectionCard(title = strings.frameRate) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(24, 30, 60).forEach { fps ->
                            val enabled = (fps < 60 || caps.supports60Fps) && exportState !is ExportUiState.Exporting
                            FilterChip(
                                selected = settings.fps == fps,
                                enabled = enabled,
                                onClick = { viewModel.updateExportSettings { it.copy(fps = fps) } },
                                label = { Text("$fps FPS") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CoralRecord,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                // Codec & Bitrate Controls
                SectionCard(title = "${strings.codec} & ${strings.bitrate}") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        VideoCodecOption.entries.forEach { codec ->
                            val supported = codec == VideoCodecOption.H264 || caps.supportsH265
                            FilterChip(
                                selected = settings.codec == codec,
                                enabled = supported && exportState !is ExportUiState.Exporting,
                                onClick = { viewModel.updateExportSettings { it.copy(codec = codec) } },
                                label = { Text(if (supported) codec.label else "${codec.label} (N/A)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberTextTrack,
                                    selectedLabelColor = StudioBgDeep
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${strings.bitrate}: ${String.format(Locale.US, "%.1f Mbps", settings.bitrateMbps)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = ElectricCyan
                    )
                    Slider(
                        value = settings.bitrateMbps,
                        enabled = exportState !is ExportUiState.Exporting,
                        onValueChange = { mbps -> viewModel.updateExportSettings { it.copy(bitrateMbps = mbps) } },
                        valueRange = 2f..35f,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricCyan,
                            activeTrackColor = ElectricCyan,
                            inactiveTrackColor = StudioBorder
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Preserve Original Aspect Ratio", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        Switch(
                            checked = settings.preserveAspectRatio,
                            enabled = exportState !is ExportUiState.Exporting,
                            onCheckedChange = { v -> viewModel.updateExportSettings { it.copy(preserveAspectRatio = v) } }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Burn-in SK Watermark", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        Switch(
                            checked = settings.includeWatermark,
                            enabled = exportState !is ExportUiState.Exporting,
                            onCheckedChange = { v -> viewModel.updateExportSettings { it.copy(includeWatermark = v) } }
                        )
                    }
                }

                // Live Media3 Transformer Export Progress / Result Panel
                when (val state = exportState) {
                    is ExportUiState.Idle -> {
                        Button(
                            onClick = { viewModel.startExport() },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioBgDeep),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("start_export_button")
                        ) {
                            Text(strings.startExport, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }

                    is ExportUiState.Exporting -> {
                        Surface(
                            color = StudioSurfaceElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, ElectricCyan)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(state.statusMessage, style = MaterialTheme.typography.bodySmall, color = Color.White)
                                    Text(
                                        "${state.progressPercent}%",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                        color = ElectricCyan
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { state.progressPercent / 100f },
                                    color = ElectricCyan,
                                    trackColor = StudioBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                )
                                OutlinedButton(
                                    onClick = { viewModel.cancelExport() },
                                    border = BorderStroke(1.dp, ErrorCrimson),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("cancel_export_button")
                                ) {
                                    Icon(Icons.Default.Cancel, contentDescription = null, tint = ErrorCrimson)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.cancelExport, color = ErrorCrimson, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    is ExportUiState.Completed -> {
                        Surface(
                            color = StudioSurfaceElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, EmeraldAudioTrack)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldAudioTrack, modifier = Modifier.size(28.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(strings.exportComplete, style = MaterialTheme.typography.titleMedium, color = EmeraldAudioTrack)
                                        Text(
                                            "${strings.savedToGallery} • ${String.format(Locale.US, "%.2f MB", state.fileSizeBytes / (1024f * 1024f))}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ShareTargetButton(strings.shareToYouTube, Color(0xFFFF0000), Modifier.weight(1f)) {
                                        launchShare("com.google.android.youtube")
                                    }
                                    ShareTargetButton(strings.shareToInstagram, Color(0xFFE1306C), Modifier.weight(1f)) {
                                        launchShare("com.instagram.android")
                                    }
                                    ShareTargetButton(strings.shareToWhatsApp, Color(0xFF25D366), Modifier.weight(1f)) {
                                        launchShare("com.whatsapp")
                                    }
                                }

                                Button(
                                    onClick = { launchShare(null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioBgDeep),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.shareMore, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    is ExportUiState.Failed -> {
                        Surface(
                            color = StudioSurfaceElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, ErrorCrimson)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Error, contentDescription = null, tint = ErrorCrimson)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(state.errorMessage, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                }
                                Button(
                                    onClick = { viewModel.startExport() },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioBgDeep),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Retry Export", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
            content()
        }
    }
}

@Composable
private fun ShareTargetButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, accent),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.height(44.dp)
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}
