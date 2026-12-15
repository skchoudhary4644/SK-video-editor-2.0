package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.db.AppDatabase
import com.example.data.db.AppPreferences
import com.example.data.db.ProjectEntity
import com.example.data.db.ProjectRepository
import com.example.data.model.AnimationCurve
import com.example.data.model.AspectRatioPreset
import com.example.data.model.AudioSourceType
import com.example.data.model.AudioTrackClip
import com.example.data.model.ExportSettings
import com.example.data.model.Keyframe
import com.example.data.model.MediaKind
import com.example.data.model.OverlayLayer
import com.example.data.model.OverlayType
import com.example.data.model.ProjectTemplate
import com.example.data.model.ProjectTimelineData
import com.example.data.model.TextAnimationPreset
import com.example.data.model.VideoClip
import com.example.data.model.WatermarkConfig
import com.example.engine.AudioProcessingEngine
import com.example.engine.AutoCaptionEngine
import com.example.engine.BuiltInSfxItem
import com.example.engine.CacheMaintenanceWorker
import com.example.engine.CaptionRecognitionState
import com.example.engine.DeviceExportCapabilities
import com.example.engine.ExportUiState
import com.example.engine.MediaMetadataHelper
import com.example.engine.ReverseAndFreezeProcessor
import com.example.engine.VideoExportEngine
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs

enum class SelectedItemKind { NONE, VIDEO, OVERLAY, AUDIO }

enum class EditorToolTab {
    MEDIA, EDIT, COLOR, CHROMA, FX, KEYFRAME, TEXT, AUDIO
}

sealed interface ClipboardItem {
    data class Video(val clip: VideoClip) : ClipboardItem
    data class Overlay(val layer: OverlayLayer) : ClipboardItem
    data class Audio(val clip: AudioTrackClip) : ClipboardItem
}

data class EditorSessionState(
    val projectId: String = "",
    val projectName: String = "Untitled Edit",
    val thumbnailPath: String? = null,
    val timeline: ProjectTimelineData = ProjectTimelineData(),
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val zoomDpPerSecond: Float = 56f,
    val magneticSnapping: Boolean = true,
    val selectedKind: SelectedItemKind = SelectedItemKind.NONE,
    val selectedId: String? = null,
    val activeToolTab: EditorToolTab = EditorToolTab.MEDIA,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasClipboard: Boolean = false,
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val statusToast: String? = null,
    val isRecordingVoiceover: Boolean = false,
    val voiceoverAmplitude: Float = 0f,
    val voiceoverNoiseSuppression: Boolean = true,
    val exportSettings: ExportSettings = ExportSettings()
) {
    val selectedVideoClip: VideoClip?
        get() = if (selectedKind == SelectedItemKind.VIDEO) timeline.videoClips.firstOrNull { it.id == selectedId } else null

    val selectedOverlayLayer: OverlayLayer?
        get() = if (selectedKind == SelectedItemKind.OVERLAY) timeline.overlayLayers.firstOrNull { it.id == selectedId } else null

    val selectedAudioClip: AudioTrackClip?
        get() = if (selectedKind == SelectedItemKind.AUDIO) timeline.audioClips.firstOrNull { it.id == selectedId } else null

    val activeMainClipAtPlayhead: VideoClip?
        get() = timeline.videoClips
            .filter { it.trackIndex == 0 }
            .sortedBy { it.timelineStartMs }
            .firstOrNull { playheadMs in it.timelineStartMs..it.timelineEndMs }
            ?: timeline.videoClips.filter { it.trackIndex == 0 }.minByOrNull { it.timelineStartMs }
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    private val repository = ProjectRepository(database.projectDao(), appContext)
    private val preferences = AppPreferences(appContext)
    private val audioEngine = AudioProcessingEngine(appContext)
    private val captionEngine = AutoCaptionEngine(appContext)
    val exportEngine = VideoExportEngine(appContext)

    val deviceCapabilities: DeviceExportCapabilities = MediaMetadataHelper.detectDeviceExportCapabilities()

    val projects: StateFlow<List<ProjectEntity>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val language: StateFlow<AppLanguage> = preferences.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppLanguage.ENGLISH)

    val lastProjectId: StateFlow<String?> = preferences.lastProjectIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val proxyPreviewEnabled: StateFlow<Boolean> = preferences.proxyPreviewEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val exportState: StateFlow<ExportUiState> = exportEngine.exportState
    val captionState: StateFlow<CaptionRecognitionState> = captionEngine.state

    private val _session = MutableStateFlow(EditorSessionState())
    val session: StateFlow<EditorSessionState> = _session.asStateFlow()

    private val undoStack = ArrayDeque<ProjectTimelineData>()
    private val redoStack = ArrayDeque<ProjectTimelineData>()
    private var clipboard: ClipboardItem? = null
    private var autoSaveJob: Job? = null
    private var voiceoverJob: Job? = null

    init {
        CacheMaintenanceWorker.schedule(appContext)
    }

    fun toggleLanguage() {
        val next = if (language.value == AppLanguage.ENGLISH) AppLanguage.HINDI else AppLanguage.ENGLISH
        viewModelScope.launch { preferences.setLanguage(next) }
    }

    fun setProxyPreview(enabled: Boolean) {
        viewModelScope.launch { preferences.setProxyPreviewEnabled(enabled) }
    }

    fun clearStatusToast() {
        _session.update { it.copy(statusToast = null) }
    }

    fun postToast(msg: String) {
        _session.update { it.copy(statusToast = msg) }
    }

    fun createAndOpenProject(
        name: String,
        aspectRatio: AspectRatioPreset,
        fps: Int = 30,
        template: ProjectTemplate? = null,
        onReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            val entity = repository.createProject(name, aspectRatio, fps, template)
            loadProjectIntoSession(entity)
            onReady(entity.id)
        }
    }

    fun openProjectById(projectId: String, onReady: () -> Unit) {
        viewModelScope.launch {
            val entity = repository.getProject(projectId) ?: return@launch
            loadProjectIntoSession(entity)
            onReady()
        }
    }

    private suspend fun loadProjectIntoSession(entity: ProjectEntity) {
        val timeline = repository.deserializeTimeline(entity.timelineJson)
        undoStack.clear()
        redoStack.clear()
        preferences.setLastProjectId(entity.id)
        _session.value = EditorSessionState(
            projectId = entity.id,
            projectName = entity.name,
            thumbnailPath = entity.thumbnailPath,
            timeline = timeline,
            playheadMs = 0L,
            isPlaying = false,
            selectedKind = if (timeline.videoClips.isNotEmpty()) SelectedItemKind.VIDEO else SelectedItemKind.NONE,
            selectedId = timeline.videoClips.firstOrNull()?.id,
            hasClipboard = clipboard != null,
            exportSettings = ExportSettings(fps = timeline.targetFps)
        )
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            repository.renameProject(projectId, newName)
            if (_session.value.projectId == projectId) {
                _session.update { it.copy(projectName = newName.trim()) }
            }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            repository.duplicateProject(projectId)
            postToast("Project duplicated")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            if (lastProjectId.value == projectId) {
                preferences.setLastProjectId(null)
            }
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val bytes = repository.clearTempCache()
            val mb = String.format("%.1f MB", bytes / (1024f * 1024f))
            postToast("Render cache cleared ($mb freed)")
        }
    }

    // --- Timeline Mutation & Undo/Redo + Auto-Save ---

    private fun commitTimelineMutation(
        pushUndo: Boolean = true,
        transform: (ProjectTimelineData) -> ProjectTimelineData
    ) {
        val current = _session.value
        val updated = transform(current.timeline)
        if (updated == current.timeline) return

        if (pushUndo) {
            undoStack.addLast(current.timeline)
            if (undoStack.size > 40) undoStack.removeFirst()
            redoStack.clear()
        }

        val maxDur = updated.totalDurationMs.coerceAtLeast(0L)
        _session.update {
            it.copy(
                timeline = updated,
                playheadMs = it.playheadMs.coerceIn(0L, maxDur.coerceAtLeast(1L)),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _session.value.timeline
        val previous = undoStack.removeLast()
        redoStack.addLast(current)
        _session.update {
            it.copy(
                timeline = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _session.value.timeline
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _session.update {
            it.copy(
                timeline = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    private fun scheduleAutoSave() {
        val id = _session.value.projectId
        if (id.isBlank()) return
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(450L)
            val snap = _session.value
            repository.saveProjectState(
                projectId = snap.projectId,
                name = snap.projectName,
                timeline = snap.timeline,
                thumbnailPath = snap.thumbnailPath
            )
        }
    }

    fun flushSaveNow() {
        val snap = _session.value
        if (snap.projectId.isBlank()) return
        viewModelScope.launch {
            repository.saveProjectState(
                projectId = snap.projectId,
                name = snap.projectName,
                timeline = snap.timeline,
                thumbnailPath = snap.thumbnailPath
            )
        }
    }

    // --- Playback & Navigation Controls ---

    fun setPlayhead(ms: Long) {
        val maxDur = _session.value.timeline.totalDurationMs.coerceAtLeast(1000L)
        _session.update { it.copy(playheadMs = ms.coerceIn(0L, maxDur)) }
    }

    fun setPlaying(playing: Boolean) {
        _session.update { it.copy(isPlaying = playing) }
    }

    fun togglePlaying() {
        _session.update { state ->
            val maxDur = state.timeline.totalDurationMs.coerceAtLeast(1L)
            val restart = !state.isPlaying && state.playheadMs >= maxDur - 60L
            state.copy(
                isPlaying = !state.isPlaying,
                playheadMs = if (restart) 0L else state.playheadMs
            )
        }
    }

    fun stepFrame(deltaFrames: Int) {
        val fps = _session.value.timeline.targetFps.coerceIn(24, 60)
        val frameMs = (1000L / fps).coerceAtLeast(16L)
        setPlaying(false)
        setPlayhead(_session.value.playheadMs + deltaFrames * frameMs)
    }

    fun zoomTimeline(multiplier: Float) {
        _session.update {
            it.copy(zoomDpPerSecond = (it.zoomDpPerSecond * multiplier).coerceIn(22f, 180f))
        }
    }

    fun toggleMagneticSnapping() {
        _session.update { it.copy(magneticSnapping = !it.magneticSnapping) }
    }

    fun setToolTab(tab: EditorToolTab) {
        _session.update { it.copy(activeToolTab = tab) }
    }

    fun selectVideoClip(id: String) {
        _session.update { it.copy(selectedKind = SelectedItemKind.VIDEO, selectedId = id) }
    }

    fun selectOverlayLayer(id: String) {
        _session.update { it.copy(selectedKind = SelectedItemKind.OVERLAY, selectedId = id) }
    }

    fun selectAudioClip(id: String) {
        _session.update { it.copy(selectedKind = SelectedItemKind.AUDIO, selectedId = id) }
    }

    fun setProjectAspectRatio(ratio: AspectRatioPreset) {
        commitTimelineMutation { it.copy(aspectRatio = ratio) }
    }

    // --- Media Import (Photo Picker & SAF) ---

    fun importVisualMedia(uris: List<Uri>, asOverlayPip: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _session.update { it.copy(isBusy = true, busyMessage = "Importing media...") }
            val newClips = mutableListOf<VideoClip>()
            val existingTrack0End = _session.value.timeline.videoClips
                .filter { it.trackIndex == 0 }
                .maxOfOrNull { it.timelineEndMs } ?: 0L
            var cursorMs = if (asOverlayPip) _session.value.playheadMs else existingTrack0End

            var generatedThumbPath = _session.value.thumbnailPath

            for (uri in uris) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val info = MediaMetadataHelper.probeMedia(appContext, uri)
                if (generatedThumbPath == null && _session.value.projectId.isNotBlank()) {
                    generatedThumbPath = MediaMetadataHelper.saveProjectThumbnail(
                        appContext,
                        _session.value.projectId,
                        uri,
                        info.isImage
                    )
                }
                val clip = VideoClip(
                    uri = uri.toString(),
                    displayName = info.displayName,
                    mediaKind = if (info.isImage) MediaKind.IMAGE else MediaKind.VIDEO,
                    trackIndex = if (asOverlayPip) 1 else 0,
                    timelineStartMs = cursorMs,
                    trimStartMs = 0L,
                    trimEndMs = info.durationMs,
                    sourceDurationMs = info.durationMs
                )
                newClips.add(clip)
                if (!asOverlayPip) cursorMs += clip.effectiveDurationMs
            }

            if (generatedThumbPath != null) {
                _session.update { it.copy(thumbnailPath = generatedThumbPath) }
            }

            commitTimelineMutation { tl ->
                tl.copy(videoClips = tl.videoClips + newClips)
            }

            newClips.firstOrNull()?.let { first ->
                _session.update {
                    it.copy(
                        selectedKind = SelectedItemKind.VIDEO,
                        selectedId = first.id,
                        isBusy = false,
                        busyMessage = null,
                        statusToast = "Imported ${newClips.size} clip(s)"
                    )
                }
            } ?: _session.update { it.copy(isBusy = false, busyMessage = null) }
        }
    }

    fun importImageOverlay(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val start = _session.value.playheadMs
            val layer = OverlayLayer(
                type = OverlayType.IMAGE,
                startMs = start,
                endMs = start + 4000L,
                text = "Image Overlay",
                imageUri = uri.toString(),
                posX = 0f,
                posY = 0f,
                scale = 0.75f
            )
            commitTimelineMutation { it.copy(overlayLayers = it.overlayLayers + layer) }
            selectOverlayLayer(layer.id)
            postToast("Image overlay added")
        }
    }

    fun importAudioMedia(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _session.update { it.copy(isBusy = true, busyMessage = "Analyzing audio waveforms...") }
            val added = mutableListOf<AudioTrackClip>()
            val startAt = _session.value.playheadMs

            for (uri in uris) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val info = MediaMetadataHelper.probeMedia(appContext, uri)
                val peaks = MediaMetadataHelper.extractAudioWaveform(appContext, uri, 48)
                added.add(
                    AudioTrackClip(
                        uri = uri.toString(),
                        displayName = info.displayName,
                        sourceType = AudioSourceType.MUSIC,
                        trackIndex = 0,
                        timelineStartMs = startAt,
                        trimStartMs = 0L,
                        trimEndMs = info.durationMs,
                        sourceDurationMs = info.durationMs,
                        waveformPeaks = peaks
                    )
                )
            }

            commitTimelineMutation { tl ->
                tl.copy(audioClips = tl.audioClips + added)
            }
            added.firstOrNull()?.let { selectAudioClip(it.id) }
            _session.update {
                it.copy(
                    isBusy = false,
                    busyMessage = null,
                    statusToast = "Added ${added.size} audio track(s)"
                )
            }
        }
    }

    fun addBuiltInSfx(sfx: BuiltInSfxItem) {
        viewModelScope.launch {
            _session.update { it.copy(isBusy = true, busyMessage = "Synthesizing ${sfx.title}...") }
            val file = audioEngine.getOrGenerateSfxFile(sfx)
            val uri = Uri.fromFile(file)
            val peaks = MediaMetadataHelper.extractAudioWaveform(appContext, uri, 32)
            val clip = AudioTrackClip(
                uri = uri.toString(),
                displayName = sfx.title,
                sourceType = AudioSourceType.SFX,
                trackIndex = 1,
                timelineStartMs = _session.value.playheadMs,
                trimStartMs = 0L,
                trimEndMs = sfx.durationMs,
                sourceDurationMs = sfx.durationMs,
                volume = 0.9f,
                waveformPeaks = peaks
            )
            commitTimelineMutation { it.copy(audioClips = it.audioClips + clip) }
            selectAudioClip(clip.id)
            _session.update {
                it.copy(isBusy = false, busyMessage = null, statusToast = "SFX '${sfx.title}' added")
            }
        }
    }

    fun addBuiltInStudioMediaClip() {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                val dir = File(appContext.filesDir, "builtin_assets").apply { mkdirs() }
                val target = File(dir, "studio_backdrop_pro.jpg")
                if (!target.exists()) {
                    val bmp = BitmapFactory.decodeResource(appContext.resources, R.drawable.img_chroma_sample_bg_1797329057673)
                    FileOutputStream(target).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    bmp.recycle()
                }
                target
            }
            importVisualMedia(listOf(Uri.fromFile(file)), asOverlayPip = false)
        }
    }

    // --- Core Video Editing Operations ---

    fun updateSelectedVideoClip(transform: (VideoClip) -> VideoClip) {
        val targetId = _session.value.selectedVideoClip?.id ?: return
        commitTimelineMutation { tl ->
            val updatedList = tl.videoClips.map { if (it.id == targetId) transform(it) else it }
            tl.copy(videoClips = relayoutMainTrack(updatedList))
        }
    }

    fun splitSelectedAtPlayhead() {
        val state = _session.value
        val playhead = state.playheadMs

        when (state.selectedKind) {
            SelectedItemKind.VIDEO -> {
                val clip = state.selectedVideoClip ?: state.activeMainClipAtPlayhead ?: return
                if (playhead <= clip.timelineStartMs + 250L || playhead >= clip.timelineEndMs - 250L) {
                    postToast("Move playhead inside the clip to split")
                    return
                }
                val offsetTimelineMs = playhead - clip.timelineStartMs
                val splitSourceMs = (clip.trimStartMs + (offsetTimelineMs * clip.speed).toLong())
                    .coerceIn(clip.trimStartMs + 200L, clip.trimEndMs - 200L)

                val leftClip = clip.copy(trimEndMs = splitSourceMs)
                val rightClip = clip.copy(
                    id = UUID.randomUUID().toString(),
                    timelineStartMs = leftClip.timelineEndMs,
                    trimStartMs = splitSourceMs,
                    keyframes = emptyList()
                )
                commitTimelineMutation { tl ->
                    val newList = tl.videoClips.flatMap { if (it.id == clip.id) listOf(leftClip, rightClip) else listOf(it) }
                    tl.copy(videoClips = relayoutMainTrack(newList))
                }
                selectVideoClip(rightClip.id)
                postToast("Clip split cleanly")
            }

            SelectedItemKind.AUDIO -> {
                val clip = state.selectedAudioClip ?: return
                if (playhead <= clip.timelineStartMs + 250L || playhead >= clip.timelineEndMs - 250L) {
                    postToast("Move playhead inside the audio clip to split")
                    return
                }
                val offset = playhead - clip.timelineStartMs
                val splitAt = (clip.trimStartMs + offset).coerceIn(clip.trimStartMs + 200L, clip.trimEndMs - 200L)
                val left = clip.copy(trimEndMs = splitAt)
                val right = clip.copy(
                    id = UUID.randomUUID().toString(),
                    timelineStartMs = playhead,
                    trimStartMs = splitAt
                )
                commitTimelineMutation { tl ->
                    tl.copy(audioClips = tl.audioClips.flatMap { if (it.id == clip.id) listOf(left, right) else listOf(it) })
                }
                selectAudioClip(right.id)
                postToast("Audio split")
            }

            else -> postToast("Select a video or audio clip to split")
        }
    }

    fun deleteSelectedItem() {
        val state = _session.value
        val id = state.selectedId ?: return
        when (state.selectedKind) {
            SelectedItemKind.VIDEO -> {
                commitTimelineMutation { tl ->
                    tl.copy(videoClips = relayoutMainTrack(tl.videoClips.filterNot { it.id == id }))
                }
                _session.update { it.copy(selectedKind = SelectedItemKind.NONE, selectedId = null) }
            }
            SelectedItemKind.OVERLAY -> {
                commitTimelineMutation { tl ->
                    tl.copy(overlayLayers = tl.overlayLayers.filterNot { it.id == id })
                }
                _session.update { it.copy(selectedKind = SelectedItemKind.NONE, selectedId = null) }
            }
            SelectedItemKind.AUDIO -> {
                commitTimelineMutation { tl ->
                    tl.copy(audioClips = tl.audioClips.filterNot { it.id == id })
                }
                _session.update { it.copy(selectedKind = SelectedItemKind.NONE, selectedId = null) }
            }
            SelectedItemKind.NONE -> Unit
        }
    }

    fun duplicateSelectedItem() {
        val state = _session.value
        when (state.selectedKind) {
            SelectedItemKind.VIDEO -> {
                val clip = state.selectedVideoClip ?: return
                val copy = clip.copy(
                    id = UUID.randomUUID().toString(),
                    timelineStartMs = clip.timelineEndMs
                )
                commitTimelineMutation { tl ->
                    val list = tl.videoClips.toMutableList()
                    val idx = list.indexOfFirst { it.id == clip.id }
                    if (idx >= 0) list.add(idx + 1, copy) else list.add(copy)
                    tl.copy(videoClips = relayoutMainTrack(list))
                }
                selectVideoClip(copy.id)
                postToast("Clip duplicated")
            }
            SelectedItemKind.OVERLAY -> {
                val layer = state.selectedOverlayLayer ?: return
                val copy = layer.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = layer.endMs,
                    endMs = layer.endMs + layer.durationMs
                )
                commitTimelineMutation { it.copy(overlayLayers = it.overlayLayers + copy) }
                selectOverlayLayer(copy.id)
                postToast("Layer duplicated")
            }
            SelectedItemKind.AUDIO -> {
                val audio = state.selectedAudioClip ?: return
                val copy = audio.copy(
                    id = UUID.randomUUID().toString(),
                    timelineStartMs = audio.timelineEndMs
                )
                commitTimelineMutation { it.copy(audioClips = it.audioClips + copy) }
                selectAudioClip(copy.id)
                postToast("Audio duplicated")
            }
            SelectedItemKind.NONE -> Unit
        }
    }

    fun copySelectedItem() {
        val state = _session.value
        clipboard = when (state.selectedKind) {
            SelectedItemKind.VIDEO -> state.selectedVideoClip?.let { ClipboardItem.Video(it) }
            SelectedItemKind.OVERLAY -> state.selectedOverlayLayer?.let { ClipboardItem.Overlay(it) }
            SelectedItemKind.AUDIO -> state.selectedAudioClip?.let { ClipboardItem.Audio(it) }
            SelectedItemKind.NONE -> null
        }
        if (clipboard != null) {
            _session.update { it.copy(hasClipboard = true, statusToast = "Copied to clipboard") }
        }
    }

    fun pasteAtPlayhead() {
        val item = clipboard ?: return
        val playhead = _session.value.playheadMs
        when (item) {
            is ClipboardItem.Video -> {
                val pasted = item.clip.copy(
                    id = UUID.randomUUID().toString(),
                    timelineStartMs = playhead
                )
                commitTimelineMutation { tl ->
                    tl.copy(videoClips = relayoutMainTrack(tl.videoClips + pasted))
                }
                selectVideoClip(pasted.id)
            }
            is ClipboardItem.Overlay -> {
                val pasted = item.layer.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = playhead,
                    endMs = playhead + item.layer.durationMs
                )
                commitTimelineMutation { it.copy(overlayLayers = it.overlayLayers + pasted) }
                selectOverlayLayer(pasted.id)
            }
            is ClipboardItem.Audio -> {
                val pasted = item.clip.copy(
                    id = UUID.randomUUID().toString(),
                    timelineStartMs = playhead
                )
                commitTimelineMutation { it.copy(audioClips = it.audioClips + pasted) }
                selectAudioClip(pasted.id)
            }
        }
        postToast("Pasted at playhead")
    }

    fun moveSelectedVideoOrder(delta: Int) {
        val clip = _session.value.selectedVideoClip ?: return
        if (clip.trackIndex != 0) return
        commitTimelineMutation { tl ->
            val main = tl.videoClips.filter { it.trackIndex == 0 }.sortedBy { it.timelineStartMs }.toMutableList()
            val others = tl.videoClips.filter { it.trackIndex != 0 }
            val idx = main.indexOfFirst { it.id == clip.id }
            val target = (idx + delta).coerceIn(0, main.lastIndex)
            if (idx >= 0 && idx != target) {
                val moved = main.removeAt(idx)
                main.add(target, moved)
            }
            tl.copy(videoClips = relayoutMainTrack(main + others))
        }
    }

    fun dragClipTimelinePosition(kind: SelectedItemKind, id: String, proposedStartMs: Long) {
        val snappedStart = applyMagneticSnap(proposedStartMs.coerceAtLeast(0L), excludeId = id)
        when (kind) {
            SelectedItemKind.VIDEO -> {
                commitTimelineMutation(pushUndo = false) { tl ->
                    val target = tl.videoClips.firstOrNull { it.id == id } ?: return@commitTimelineMutation tl
                    if (target.trackIndex == 0) {
                        // Main track magnetic reorder based on drag center
                        val main = tl.videoClips.filter { it.trackIndex == 0 }
                            .map { if (it.id == id) it.copy(timelineStartMs = snappedStart) else it }
                            .sortedBy { it.timelineStartMs }
                        val others = tl.videoClips.filter { it.trackIndex != 0 }
                        tl.copy(videoClips = relayoutMainTrack(main + others))
                    } else {
                        tl.copy(videoClips = tl.videoClips.map {
                            if (it.id == id) it.copy(timelineStartMs = snappedStart) else it
                        })
                    }
                }
            }
            SelectedItemKind.OVERLAY -> {
                commitTimelineMutation(pushUndo = false) { tl ->
                    tl.copy(overlayLayers = tl.overlayLayers.map { layer ->
                        if (layer.id == id) {
                            val dur = layer.durationMs
                            layer.copy(startMs = snappedStart, endMs = snappedStart + dur)
                        } else layer
                    })
                }
            }
            SelectedItemKind.AUDIO -> {
                commitTimelineMutation(pushUndo = false) { tl ->
                    tl.copy(audioClips = tl.audioClips.map { a ->
                        if (a.id == id) a.copy(timelineStartMs = snappedStart) else a
                    })
                }
            }
            SelectedItemKind.NONE -> Unit
        }
    }

    private fun applyMagneticSnap(rawMs: Long, excludeId: String): Long {
        if (!_session.value.magneticSnapping) return rawMs
        val thresholdMs = 220L
        val anchors = mutableListOf(0L, _session.value.playheadMs)
        _session.value.timeline.videoClips.filter { it.id != excludeId }.forEach {
            anchors.add(it.timelineStartMs)
            anchors.add(it.timelineEndMs)
        }
        _session.value.timeline.overlayLayers.filter { it.id != excludeId }.forEach {
            anchors.add(it.startMs)
            anchors.add(it.endMs)
        }
        val nearest = anchors.minByOrNull { abs(it - rawMs) }
        return if (nearest != null && abs(nearest - rawMs) <= thresholdMs) nearest else rawMs
    }

    private fun relayoutMainTrack(clips: List<VideoClip>): List<VideoClip> {
        val main = clips.filter { it.trackIndex == 0 }
        val others = clips.filter { it.trackIndex != 0 }
        var cursor = 0L
        val packedMain = main.map { c ->
            val positioned = c.copy(timelineStartMs = cursor)
            cursor += positioned.effectiveDurationMs
            positioned
        }
        return packedMain + others
    }

    // --- Freeze Frame, Reverse Video, & Audio Extraction ---

    fun createFreezeFrameAtPlayhead() {
        val clip = _session.value.selectedVideoClip ?: _session.value.activeMainClipAtPlayhead
        if (clip == null) {
            postToast("Select a video clip first")
            return
        }
        viewModelScope.launch {
            _session.update { it.copy(isBusy = true, busyMessage = "Capturing freeze frame...") }
            val localMs = ((_session.value.playheadMs - clip.timelineStartMs).coerceAtLeast(0L) * clip.speed).toLong()
            val framePos = (clip.trimStartMs + localMs).coerceIn(0L, clip.sourceDurationMs)
            val file = ReverseAndFreezeProcessor.createFreezeFrameFile(
                appContext,
                Uri.parse(clip.activePlaybackUri),
                framePos
            )
            if (file != null) {
                val freezeClip = VideoClip(
                    uri = Uri.fromFile(file).toString(),
                    displayName = "Freeze (${clip.displayName})",
                    mediaKind = MediaKind.IMAGE,
                    trackIndex = 0,
                    timelineStartMs = clip.timelineEndMs,
                    trimStartMs = 0L,
                    trimEndMs = 3000L,
                    sourceDurationMs = 3000L,
                    isFreezeFrame = true
                )
                commitTimelineMutation { tl ->
                    val list = tl.videoClips.toMutableList()
                    val idx = list.indexOfFirst { it.id == clip.id }
                    if (idx >= 0) list.add(idx + 1, freezeClip) else list.add(freezeClip)
                    tl.copy(videoClips = relayoutMainTrack(list))
                }
                selectVideoClip(freezeClip.id)
                _session.update { it.copy(isBusy = false, busyMessage = null, statusToast = "3s Freeze Frame inserted") }
            } else {
                _session.update { it.copy(isBusy = false, busyMessage = null, statusToast = "Could not extract frame") }
            }
        }
    }

    fun toggleReverseSelectedVideo() {
        val clip = _session.value.selectedVideoClip ?: return
        if (clip.mediaKind != MediaKind.VIDEO) {
            postToast("Reverse applies to video clips")
            return
        }
        if (clip.isReversed) {
            updateSelectedVideoClip { it.copy(isReversed = false) }
            postToast("Restored forward playback")
            return
        }
        if (!clip.reversedCacheUri.isNullOrBlank() && File(Uri.parse(clip.reversedCacheUri).path.orEmpty()).exists()) {
            updateSelectedVideoClip { it.copy(isReversed = true) }
            postToast("Reversed playback enabled")
            return
        }

        viewModelScope.launch {
            _session.update { it.copy(isBusy = true, busyMessage = "Encoding reversed video (0%)...") }
            val result = ReverseAndFreezeProcessor.createReversedVideoFile(
                context = appContext,
                sourceUri = Uri.parse(clip.uri),
                trimStartMs = clip.trimStartMs,
                trimEndMs = clip.trimEndMs
            ) { progress ->
                val pct = (progress * 100).toInt().coerceIn(0, 100)
                _session.update { it.copy(busyMessage = "Encoding reversed video ($pct%)...") }
            }
            result.onSuccess { revFile ->
                updateSelectedVideoClip {
                    it.copy(
                        isReversed = true,
                        reversedCacheUri = Uri.fromFile(revFile).toString()
                    )
                }
                _session.update { it.copy(isBusy = false, busyMessage = null, statusToast = "Video reversed successfully") }
            }.onFailure { err ->
                _session.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusToast = err.localizedMessage ?: "Reverse encoding failed"
                    )
                }
            }
        }
    }

    fun extractAudioFromSelectedVideo() {
        val clip = _session.value.selectedVideoClip ?: return
        if (clip.mediaKind != MediaKind.VIDEO) {
            postToast("Select a video clip with audio")
            return
        }
        viewModelScope.launch {
            _session.update { it.copy(isBusy = true, busyMessage = "Extracting audio track...") }
            val result = audioEngine.extractAudioFromVideo(
                sourceVideoUri = Uri.parse(clip.uri),
                trimStartMs = clip.trimStartMs,
                trimEndMs = clip.trimEndMs
            )
            result.onSuccess { outFile ->
                val outUri = Uri.fromFile(outFile)
                val info = MediaMetadataHelper.probeMedia(appContext, outUri)
                val peaks = MediaMetadataHelper.extractAudioWaveform(appContext, outUri, 44)
                val extracted = AudioTrackClip(
                    uri = outUri.toString(),
                    displayName = "Audio • ${clip.displayName}",
                    sourceType = AudioSourceType.EXTRACTED,
                    trackIndex = 0,
                    timelineStartMs = clip.timelineStartMs,
                    trimStartMs = 0L,
                    trimEndMs = info.durationMs,
                    sourceDurationMs = info.durationMs,
                    waveformPeaks = peaks
                )
                commitTimelineMutation { tl ->
                    tl.copy(
                        videoClips = tl.videoClips.map { if (it.id == clip.id) it.copy(isMuted = true) else it },
                        audioClips = tl.audioClips + extracted
                    )
                }
                selectAudioClip(extracted.id)
                _session.update { it.copy(isBusy = false, busyMessage = null, statusToast = "Audio extracted to audio track") }
            }.onFailure { err ->
                _session.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusToast = err.localizedMessage ?: "Audio extraction failed"
                    )
                }
            }
        }
    }

    // --- Voiceover Recording & Audio Editing ---

    fun startVoiceoverRecording() {
        if (_session.value.isRecordingVoiceover) return
        val startMs = _session.value.playheadMs
        val useNs = _session.value.voiceoverNoiseSuppression
        _session.update { it.copy(isRecordingVoiceover = true, voiceoverAmplitude = 0f, isPlaying = false) }
        voiceoverJob = viewModelScope.launch {
            val result = audioEngine.recordVoiceoverWav(enableNoiseSuppression = useNs) { amp ->
                _session.update { it.copy(voiceoverAmplitude = amp) }
            }
            _session.update { it.copy(isRecordingVoiceover = false, voiceoverAmplitude = 0f) }
            result.onSuccess { wavFile ->
                val uri = Uri.fromFile(wavFile)
                val info = MediaMetadataHelper.probeMedia(appContext, uri)
                val peaks = MediaMetadataHelper.extractAudioWaveform(appContext, uri, 40)
                val clip = AudioTrackClip(
                    uri = uri.toString(),
                    displayName = "Voiceover (${info.durationMs / 1000}s)",
                    sourceType = AudioSourceType.VOICEOVER,
                    trackIndex = 1,
                    timelineStartMs = startMs,
                    trimStartMs = 0L,
                    trimEndMs = info.durationMs,
                    sourceDurationMs = info.durationMs,
                    noiseReductionEnabled = useNs,
                    waveformPeaks = peaks
                )
                commitTimelineMutation { it.copy(audioClips = it.audioClips + clip) }
                selectAudioClip(clip.id)
                postToast("Voiceover saved to timeline")
            }.onFailure { err ->
                postToast(err.localizedMessage ?: "Voiceover recording failed")
            }
        }
    }

    fun stopVoiceoverRecording() {
        audioEngine.stopVoiceoverRecording()
    }

    fun setVoiceoverNoiseSuppression(enabled: Boolean) {
        _session.update { it.copy(voiceoverNoiseSuppression = enabled) }
    }

    fun updateSelectedAudioClip(transform: (AudioTrackClip) -> AudioTrackClip) {
        val id = _session.value.selectedAudioClip?.id ?: return
        commitTimelineMutation { tl ->
            tl.copy(audioClips = tl.audioClips.map { if (it.id == id) transform(it) else it })
        }
    }

    // --- Text, Subtitles, Stickers, Watermark & Auto Captions ---

    fun addTextOverlay(
        text: String = if (language.value == AppLanguage.HINDI) "नया टाइटल टेक्स्ट" else "NEW TITLE TEXT",
        type: OverlayType = OverlayType.TEXT
    ) {
        val start = _session.value.playheadMs
        val layer = OverlayLayer(
            type = type,
            startMs = start,
            endMs = start + 3500L,
            text = text,
            fontId = if (language.value == AppLanguage.HINDI) "devanagari" else "bebas",
            fontSizeSp = if (type == OverlayType.SUBTITLE) 19f else 28f,
            posY = if (type == OverlayType.SUBTITLE) 0.34f else 0f,
            entranceAnimation = TextAnimationPreset.POP_SCALE,
            exitAnimation = TextAnimationPreset.FADE
        )
        commitTimelineMutation { it.copy(overlayLayers = it.overlayLayers + layer) }
        selectOverlayLayer(layer.id)
    }

    fun addStickerOverlay(emoji: String) {
        val start = _session.value.playheadMs
        val layer = OverlayLayer(
            type = OverlayType.STICKER,
            startMs = start,
            endMs = start + 3000L,
            text = emoji,
            stickerEmoji = emoji,
            fontSizeSp = 44f,
            posX = 0f,
            posY = -0.1f,
            backgroundColorHex = 0x00000000,
            outlineWidth = 0f,
            entranceAnimation = TextAnimationPreset.POP_SCALE
        )
        commitTimelineMutation { it.copy(overlayLayers = it.overlayLayers + layer) }
        selectOverlayLayer(layer.id)
    }

    fun updateSelectedOverlay(transform: (OverlayLayer) -> OverlayLayer) {
        val id = _session.value.selectedOverlayLayer?.id ?: return
        commitTimelineMutation { tl ->
            tl.copy(overlayLayers = tl.overlayLayers.map { if (it.id == id) transform(it) else it })
        }
    }

    fun updateWatermark(transform: (WatermarkConfig) -> WatermarkConfig) {
        commitTimelineMutation { tl -> tl.copy(watermark = transform(tl.watermark)) }
    }

    fun startAutoCaptionListening(hindiMode: Boolean) {
        val langTag = if (hindiMode) "hi-IN" else "en-IN"
        val startMs = _session.value.playheadMs
        captionEngine.startListening(langTag) { spokenText ->
            val durationMs = (spokenText.length * 95L).coerceIn(2200L, 6500L)
            val subtitle = OverlayLayer(
                type = OverlayType.SUBTITLE,
                startMs = startMs,
                endMs = startMs + durationMs,
                text = spokenText,
                fontId = "devanagari",
                fontSizeSp = 19f,
                posX = 0f,
                posY = 0.36f,
                textColorHex = 0xFFFFEB3B,
                outlineColorHex = 0xFF000000,
                backgroundColorHex = 0xB30B0E14,
                entranceAnimation = TextAnimationPreset.FADE,
                exitAnimation = TextAnimationPreset.FADE
            )
            commitTimelineMutation { it.copy(overlayLayers = it.overlayLayers + subtitle) }
            selectOverlayLayer(subtitle.id)
            setPlayhead(startMs + durationMs)
            postToast("Caption added: $spokenText")
        }
    }

    fun stopAutoCaptionListening() {
        captionEngine.stopListening()
    }

    // --- Keyframe Editing (VideoClip & OverlayLayer) ---

    fun upsertKeyframeAtPlayhead(
        posX: Float,
        posY: Float,
        scale: Float,
        rotation: Float,
        opacity: Float,
        curve: AnimationCurve
    ) {
        val state = _session.value
        val playhead = state.playheadMs
        when (state.selectedKind) {
            SelectedItemKind.VIDEO -> {
                val clip = state.selectedVideoClip ?: return
                val offset = (playhead - clip.timelineStartMs).coerceIn(0L, clip.effectiveDurationMs)
                val updatedKfs = mergeKeyframe(
                    clip.keyframes,
                    Keyframe(timeOffsetMs = offset, posX = posX, posY = posY, scale = scale, rotation = rotation, opacity = opacity, curve = curve)
                )
                updateSelectedVideoClip { it.copy(keyframes = updatedKfs) }
                postToast("Keyframe set at ${offset}ms")
            }
            SelectedItemKind.OVERLAY -> {
                val layer = state.selectedOverlayLayer ?: return
                val offset = (playhead - layer.startMs).coerceIn(0L, layer.durationMs)
                val updatedKfs = mergeKeyframe(
                    layer.keyframes,
                    Keyframe(timeOffsetMs = offset, posX = posX, posY = posY, scale = scale, rotation = rotation, opacity = opacity, curve = curve)
                )
                updateSelectedOverlay { it.copy(keyframes = updatedKfs) }
                postToast("Layer keyframe set")
            }
            else -> postToast("Select a video or text layer to keyframe")
        }
    }

    fun removeKeyframeNearPlayhead() {
        val state = _session.value
        val playhead = state.playheadMs
        when (state.selectedKind) {
            SelectedItemKind.VIDEO -> {
                val clip = state.selectedVideoClip ?: return
                val offset = (playhead - clip.timelineStartMs).coerceAtLeast(0L)
                updateSelectedVideoClip { c -> c.copy(keyframes = c.keyframes.filterNot { abs(it.timeOffsetMs - offset) < 250L }) }
            }
            SelectedItemKind.OVERLAY -> {
                val layer = state.selectedOverlayLayer ?: return
                val offset = (playhead - layer.startMs).coerceAtLeast(0L)
                updateSelectedOverlay { l -> l.copy(keyframes = l.keyframes.filterNot { abs(it.timeOffsetMs - offset) < 250L }) }
            }
            else -> Unit
        }
    }

    private fun mergeKeyframe(existing: List<Keyframe>, kf: Keyframe): List<Keyframe> {
        val filtered = existing.filterNot { abs(it.timeOffsetMs - kf.timeOffsetMs) < 160L }
        return (filtered + kf).sortedBy { it.timeOffsetMs }
    }

    // --- Export Controls ---

    fun updateExportSettings(transform: (ExportSettings) -> ExportSettings) {
        _session.update { it.copy(exportSettings = transform(it.exportSettings)) }
    }

    fun startExport() {
        val snap = _session.value
        flushSaveNow()
        exportEngine.startExport(
            projectName = snap.projectName,
            timeline = snap.timeline,
            settings = snap.exportSettings
        )
    }

    fun cancelExport() {
        exportEngine.cancelExport()
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.stopVoiceoverRecording()
        captionEngine.stopListening()
        exportEngine.cancelExport()
    }
}
