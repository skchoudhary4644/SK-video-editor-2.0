package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.data.model.ExportSettings
import com.example.data.model.MediaKind
import com.example.data.model.ProjectTimelineData
import com.example.data.model.VideoCodecOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(
        val progressPercent: Int,
        val statusMessage: String
    ) : ExportUiState

    data class Completed(
        val outputFile: File,
        val galleryUri: Uri?,
        val fileSizeBytes: Long,
        val durationMs: Long
    ) : ExportUiState

    data class Failed(val errorMessage: String) : ExportUiState
}

/**
 * Real hardware-accelerated MP4 Export Engine built on Android Media3 Transformer & MediaCodec.
 */
@OptIn(UnstableApi::class)
class VideoExportEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    fun resetState() {
        _exportState.value = ExportUiState.Idle
    }

    fun startExport(
        projectName: String,
        timeline: ProjectTimelineData,
        settings: ExportSettings
    ) {
        val mainVideoClips = timeline.videoClips
            .filter { it.trackIndex == 0 }
            .sortedBy { it.timelineStartMs }

        if (mainVideoClips.isEmpty()) {
            _exportState.value = ExportUiState.Failed("Add at least one video or image clip before exporting.")
            return
        }

        cancelExportInternal()

        val renderDir = File(context.cacheDir, "renders").apply { mkdirs() }
        val safeName = projectName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "SK_Video" }
        val outputFile = File(renderDir, "${safeName}_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val (outW, outH) = MediaMetadataHelper.resolveOutputDimensions(
            resolution = settings.resolution,
            aspectWidth = timeline.aspectRatio.widthWeight,
            aspectHeight = timeline.aspectRatio.heightWeight
        )

        val editedVideoItems = mainVideoClips.map { clip ->
            val uri = Uri.parse(clip.activePlaybackUri)
            val mediaItemBuilder = MediaItem.Builder().setUri(uri)
            if (clip.mediaKind == MediaKind.IMAGE) {
                mediaItemBuilder.setImageDurationMs(clip.effectiveDurationMs.coerceAtLeast(1000L))
            } else {
                mediaItemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 250L))
                        .build()
                )
            }

            val videoEffects = Media3EffectFactory.buildVideoEffectsForClip(context, clip)
            val audioProcessors = Media3EffectFactory.buildAudioProcessorsForClip(clip)

            val editedBuilder = EditedMediaItem.Builder(mediaItemBuilder.build())
                .setRemoveAudio(clip.isMuted || clip.mediaKind == MediaKind.IMAGE)
                .setEffects(Effects(audioProcessors, videoEffects))

            if (clip.mediaKind == MediaKind.IMAGE) {
                editedBuilder.setFrameRate(settings.fps.coerceIn(24, 60))
            }
            editedBuilder.build()
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence.Builder(editedVideoItems).build())

        // Mix background music, voiceovers, extracted audio, and SFX tracks
        val activeAudioClips = timeline.audioClips
            .filter { !it.isMuted }
            .sortedBy { it.timelineStartMs }

        if (activeAudioClips.isNotEmpty()) {
            val audioItems = activeAudioClips.map { aClip ->
                val item = MediaItem.Builder()
                    .setUri(Uri.parse(aClip.uri))
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(aClip.trimStartMs.coerceAtLeast(0L))
                            .setEndPositionMs(aClip.trimEndMs.coerceAtLeast(aClip.trimStartMs + 250L))
                            .build()
                    )
                    .build()
                EditedMediaItem.Builder(item)
                    .setRemoveVideo(true)
                    .setEffects(
                        Effects(
                            Media3EffectFactory.buildAudioProcessorsForAudioTrack(aClip),
                            emptyList()
                        )
                    )
                    .build()
            }
            sequences.add(
                EditedMediaItemSequence.Builder(audioItems)
                    .setIsLooping(false)
                    .build()
            )
        }

        val globalVideoEffects = mutableListOf<Effect>()
        globalVideoEffects.add(
            Presentation.createForWidthAndHeight(
                outW,
                outH,
                if (settings.preserveAspectRatio) Presentation.LAYOUT_SCALE_TO_FIT else Presentation.LAYOUT_STRETCH_TO_FIT
            )
        )

        Media3EffectFactory.buildGlobalOverlaysEffect(
            context = context,
            timeline = timeline,
            includeWatermark = settings.includeWatermark,
            outputWidth = outW,
            outputHeight = outH
        )?.let { globalVideoEffects.add(it) }

        val composition = Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), globalVideoEffects))
            .build()

        val bitrateBps = (settings.bitrateMbps * 1_000_000f).toInt().coerceIn(1_500_000, 60_000_000)
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(bitrateBps)
                    .build()
            )
            .setEnableFallback(true)
            .build()

        val videoMimeType = when (settings.codec) {
            VideoCodecOption.H265 -> MimeTypes.VIDEO_H265
            VideoCodecOption.H264 -> MimeTypes.VIDEO_H264
        }

        _exportState.value = ExportUiState.Exporting(
            progressPercent = 1,
            statusMessage = "Encoding ${outW}x${outH} @ ${settings.fps} FPS (${settings.codec.label})..."
        )

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(videoMimeType)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopProgressPolling()
                    activeTransformer = null
                    val galleryUri = saveMp4ToGallery(outputFile, "${safeName}.mp4")
                    _exportState.value = ExportUiState.Completed(
                        outputFile = outputFile,
                        galleryUri = galleryUri,
                        fileSizeBytes = outputFile.length().coerceAtLeast(exportResult.fileSizeBytes),
                        durationMs = exportResult.durationMs.coerceAtLeast(timeline.totalDurationMs)
                    )
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopProgressPolling()
                    activeTransformer = null
                    val message = exportException.localizedMessage
                        ?: "Hardware encoder error (${exportException.errorCodeName}). Try H.264 or 720p."
                    _exportState.value = ExportUiState.Failed(message)
                }
            })
            .build()

        activeTransformer = transformer
        mainHandler.post {
            try {
                transformer.start(composition, outputFile.absolutePath)
                startProgressPolling(transformer, outW, outH, settings)
            } catch (e: Exception) {
                activeTransformer = null
                _exportState.value = ExportUiState.Failed(
                    e.localizedMessage ?: "Failed to start Media3 Transformer export."
                )
            }
        }
    }

    fun cancelExport() {
        cancelExportInternal()
        _exportState.value = ExportUiState.Idle
    }

    private fun cancelExportInternal() {
        stopProgressPolling()
        mainHandler.post {
            runCatching { activeTransformer?.cancel() }
            activeTransformer = null
        }
    }

    private fun startProgressPolling(
        transformer: Transformer,
        outW: Int,
        outH: Int,
        settings: ExportSettings
    ) {
        val progressHolder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                if (activeTransformer !== transformer) return
                val state = transformer.getProgress(progressHolder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    _exportState.value = ExportUiState.Exporting(
                        progressPercent = progressHolder.progress.coerceIn(1, 99),
                        statusMessage = "Rendering ${outW}x${outH} • ${settings.fps} FPS • ${progressHolder.progress}%"
                    )
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 250L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 250L)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun saveMp4ToGallery(sourceFile: File, displayName: String): Uri? {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SK Video Editor Pro")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sourceFile)
            }
        } catch (_: Exception) {
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sourceFile)
            }.getOrNull()
        }
    }

    fun buildShareIntent(file: File, galleryUri: Uri?, targetPackage: String? = null): Intent {
        val shareUri = galleryUri ?: FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_TEXT, "Edited with SK Video Editor Pro (SK EDUCATION)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
        }
    }
}
