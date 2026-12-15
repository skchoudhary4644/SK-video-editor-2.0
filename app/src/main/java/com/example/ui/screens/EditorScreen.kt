package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AspectRatioPreset
import com.example.ui.components.AudioStudioPanel
import com.example.ui.components.ChromaKeyPanel
import com.example.ui.components.ClipEditPanel
import com.example.ui.components.ColorGradePanel
import com.example.ui.components.EffectsAndTransitionsPanel
import com.example.ui.components.KeyframeAnimationPanel
import com.example.ui.components.MediaImportPanel
import com.example.ui.components.MultiLayerTimeline
import com.example.ui.components.TextAndCaptionsPanel
import com.example.ui.components.VideoPreviewStage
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
import com.example.ui.viewmodel.EditorToolTab
import com.example.ui.viewmodel.StudioViewModel
import java.util.Locale

@Composable
fun EditorScreen(
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onOpenExport: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val proxyPreview by viewModel.proxyPreviewEnabled.collectAsStateWithLifecycle()
    val captionState by viewModel.captionState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var aspectMenuOpen by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(session.statusToast) {
        session.statusToast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusToast()
        }
    }

    BackHandler {
        viewModel.setPlaying(false)
        viewModel.flushSaveNow()
        onBack()
    }

    // Zero-Permission Android Photo Picker for multiple Videos & Photos
    val mainVisualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importVisualMedia(uris, asOverlayPip = false)
    }

    val pipVisualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importVisualMedia(listOf(uri), asOverlayPip = true)
    }

    val imageOverlayPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importImageOverlay(uri)
    }

    val chromaBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateSelectedVideoClip {
                it.copy(
                    chromaKey = it.chromaKey.copy(
                        enabled = true,
                        useBuiltInStudioBg = false,
                        backgroundUri = uri.toString()
                    )
                )
            }
        }
    }

    // Storage Access Framework (SAF) for Audio / Music Files
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importAudioMedia(uris)
    }

    // Runtime RECORD_AUDIO permission launcher for Voiceover & Speech Auto-Captions
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingMicAction?.invoke()
        } else {
            viewModel.postToast("Microphone permission is required for voiceover and auto-captions.")
        }
        pendingMicAction = null
    }

    fun runWithMicPermission(action: () -> Unit) {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            action()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        containerColor = StudioBgDeep,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Top Studio Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .background(StudioSurface)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            viewModel.setPlaying(false)
                            viewModel.flushSaveNow()
                            onBack()
                        },
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }

                    Text(
                        text = session.projectName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = session.canUndo,
                        modifier = Modifier.testTag("undo_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = strings.undo,
                            tint = if (session.canUndo) Color.White else Color.White.copy(alpha = 0.28f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = session.canRedo,
                        modifier = Modifier.testTag("redo_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = strings.redo,
                            tint = if (session.canRedo) Color.White else Color.White.copy(alpha = 0.28f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioSurfaceElevated,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier
                                .testTag("aspect_ratio_button")
                                .clickable { aspectMenuOpen = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AspectRatio, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(session.timeline.aspectRatio.label, style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                        DropdownMenu(expanded = aspectMenuOpen, onDismissRequest = { aspectMenuOpen = false }) {
                            AspectRatioPreset.entries.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text("${preset.label} Canvas") },
                                    onClick = {
                                        viewModel.setProjectAspectRatio(preset)
                                        aspectMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ElectricCyan,
                        modifier = Modifier
                            .testTag("open_export_button")
                            .clickable {
                                viewModel.setPlaying(false)
                                viewModel.flushSaveNow()
                                onOpenExport()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Download, contentDescription = strings.export, tint = StudioBgDeep, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.export, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = StudioBgDeep)
                        }
                    }
                }

                // 2. Real Video Preview Stage (34% height)
                VideoPreviewStage(
                    session = session,
                    proxyPreview = proxyPreview,
                    onPlayheadAdvance = { viewModel.setPlayhead(it) },
                    onPlaybackEnded = { viewModel.setPlaying(false) },
                    onSelectOverlay = { viewModel.selectOverlayLayer(it) },
                    onDragOverlay = { id, dx, dy ->
                        viewModel.selectOverlayLayer(id)
                        viewModel.updateSelectedOverlay {
                            it.copy(
                                posX = (it.posX + dx).coerceIn(-0.46f, 0.46f),
                                posY = (it.posY + dy).coerceIn(-0.46f, 0.46f)
                            )
                        }
                    },
                    modifier = Modifier.weight(0.35f)
                )

                // 3. Precision Transport, Frame-by-Frame & Timeline Zoom Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(StudioSurface)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${formatTimecode(session.playheadMs)} / ${formatTimecode(session.timeline.totalDurationMs)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = ElectricCyan
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = { viewModel.stepFrame(-1) },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("frame_prev_button")
                        ) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous Frame", tint = Color.White, modifier = Modifier.size(20.dp))
                        }

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ElectricCyan)
                                .testTag("play_pause_button")
                                .clickable { viewModel.togglePlaying() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (session.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (session.isPlaying) "Pause" else "Play",
                                tint = StudioBgDeep,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = { viewModel.stepFrame(1) },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("frame_next_button")
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next Frame", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.toggleMagneticSnapping() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.GridOn,
                                contentDescription = strings.snap,
                                tint = if (session.magneticSnapping) AmberTextTrack else Color.Gray,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { viewModel.zoomTimeline(0.8f) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { viewModel.zoomTimeline(1.25f) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // 4. Multi-Layer Interactive Timeline (28% height)
                MultiLayerTimeline(
                    session = session,
                    onSeek = { ms ->
                        viewModel.setPlaying(false)
                        viewModel.setPlayhead(ms)
                    },
                    onSelectVideo = { viewModel.selectVideoClip(it) },
                    onSelectOverlay = { viewModel.selectOverlayLayer(it) },
                    onSelectAudio = { viewModel.selectAudioClip(it) },
                    onDragItemStart = { kind, id, startMs -> viewModel.dragClipTimelinePosition(kind, id, startMs) },
                    modifier = Modifier.weight(0.28f)
                )

                // 5. Active Pro Tool Inspector Panel (28% height)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.29f)
                        .background(Color(0xFF0F141E))
                ) {
                    when (session.activeToolTab) {
                        EditorToolTab.MEDIA -> MediaImportPanel(
                            onPickMainVisuals = {
                                mainVisualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onPickPipVisual = {
                                pipVisualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onPickImageOverlay = {
                                imageOverlayPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onPickAudio = {
                                audioPicker.launch(arrayOf("audio/*"))
                            },
                            onAddBuiltInBackdrop = { viewModel.addBuiltInStudioMediaClip() }
                        )

                        EditorToolTab.EDIT -> ClipEditPanel(session = session, viewModel = viewModel)
                        EditorToolTab.COLOR -> ColorGradePanel(session = session, viewModel = viewModel)
                        EditorToolTab.CHROMA -> ChromaKeyPanel(
                            session = session,
                            viewModel = viewModel,
                            onPickBackgroundMedia = {
                                chromaBgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            }
                        )
                        EditorToolTab.FX -> EffectsAndTransitionsPanel(session = session, viewModel = viewModel)
                        EditorToolTab.KEYFRAME -> KeyframeAnimationPanel(session = session, viewModel = viewModel)
                        EditorToolTab.TEXT -> TextAndCaptionsPanel(
                            session = session,
                            captionState = captionState,
                            language = language,
                            viewModel = viewModel,
                            onRequestAutoCaption = { isHindi ->
                                runWithMicPermission { viewModel.startAutoCaptionListening(isHindi) }
                            }
                        )
                        EditorToolTab.AUDIO -> AudioStudioPanel(
                            session = session,
                            language = language,
                            viewModel = viewModel,
                            onPickMusic = { audioPicker.launch(arrayOf("audio/*")) },
                            onRequestVoiceoverRecord = {
                                runWithMicPermission { viewModel.startVoiceoverRecording() }
                            }
                        )
                    }
                }

                // 6. Bottom 8-Tab Pro Tool Dock
                EditorToolDock(
                    activeTab = session.activeToolTab,
                    onSelectTab = { viewModel.setToolTab(it) }
                )
            }

            // Busy / Processing Overlay (Reverse Video / Audio Extract / Media Import)
            if (session.isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, ElectricCyan)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = ElectricCyan)
                            Text(
                                text = session.busyMessage ?: "Processing...",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class DockTabSpec(
    val tab: EditorToolTab,
    val label: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
private fun EditorToolDock(
    activeTab: EditorToolTab,
    onSelectTab: (EditorToolTab) -> Unit
) {
    val strings = LocalAppStrings.current
    val items = listOf(
        DockTabSpec(EditorToolTab.MEDIA, strings.importMedia, Icons.Default.AddCircle, ElectricCyan),
        DockTabSpec(EditorToolTab.EDIT, strings.split, Icons.Default.ContentCut, ElectricCyan),
        DockTabSpec(EditorToolTab.COLOR, strings.colorGrade, Icons.Default.Palette, AmberTextTrack),
        DockTabSpec(EditorToolTab.CHROMA, strings.chromaKey, Icons.Default.FilterBAndW, EmeraldAudioTrack),
        DockTabSpec(EditorToolTab.FX, strings.effects, Icons.Default.AutoFixHigh, VioletEffectTrack),
        DockTabSpec(EditorToolTab.KEYFRAME, strings.keyframes, Icons.Default.Diamond, AmberTextTrack),
        DockTabSpec(EditorToolTab.TEXT, strings.textStickers, Icons.Default.TextFields, AmberTextTrack),
        DockTabSpec(EditorToolTab.AUDIO, strings.audioTools, Icons.Default.Audiotrack, EmeraldAudioTrack)
    )

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .background(StudioSurface)
            .border(width = 0.5.dp, color = StudioBorder)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(items, key = { it.tab.name }) { spec ->
            val selected = activeTab == spec.tab
            Column(
                modifier = Modifier
                    .width(66.dp)
                    .height(48.dp)
                    .testTag("dock_tab_${spec.tab.name.lowercase()}")
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) spec.accent.copy(alpha = 0.18f) else Color.Transparent)
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) spec.accent else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectTab(spec.tab) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    spec.icon,
                    contentDescription = spec.label,
                    tint = if (selected) spec.accent else Color(0xFF94A3B8),
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = spec.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) Color.White else Color(0xFF94A3B8),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val mins = (safe / 60000L)
    val secs = (safe % 60000L) / 1000L
    val centis = (safe % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", mins, secs, centis)
}
