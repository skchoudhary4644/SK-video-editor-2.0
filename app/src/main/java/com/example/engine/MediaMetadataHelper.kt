package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.ExportResolution
import com.example.data.model.VideoCodecOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class ProbedMediaInfo(
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val isImage: Boolean
)

data class DeviceExportCapabilities(
    val supports4K: Boolean,
    val supportsH265: Boolean,
    val supports60Fps: Boolean,
    val maxSupportedShortEdge: Int
)

object MediaMetadataHelper {

    suspend fun probeMedia(context: Context, uri: Uri, forceImage: Boolean = false): ProbedMediaInfo =
        withContext(Dispatchers.IO) {
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            val displayName = queryDisplayName(context, uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Media Clip"
            val isImage = forceImage || mimeType.startsWith("image/")

            if (isImage) {
                return@withContext ProbedMediaInfo(
                    displayName = displayName,
                    durationMs = 5000L,
                    width = 1080,
                    height = 1920,
                    isImage = true
                )
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(500L) ?: 5000L
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 1080
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 1920
                ProbedMediaInfo(
                    displayName = displayName,
                    durationMs = duration,
                    width = width,
                    height = height,
                    isImage = false
                )
            } catch (_: Exception) {
                ProbedMediaInfo(
                    displayName = displayName,
                    durationMs = 5000L,
                    width = 1080,
                    height = 1920,
                    isImage = false
                )
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun extractFrameBitmap(context: Context, uri: Uri, timeMs: Long): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun saveProjectThumbnail(context: Context, projectId: String, uri: Uri, isImage: Boolean): String? =
        withContext(Dispatchers.IO) {
            val thumbsDir = File(context.filesDir, "project_thumbs").apply { mkdirs() }
            val outFile = File(thumbsDir, "thumb_$projectId.jpg")
            try {
                val bitmap: Bitmap? = if (isImage) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        android.graphics.BitmapFactory.decodeStream(stream)
                    }
                } else {
                    extractFrameBitmap(context, uri, 500L)
                }
                if (bitmap != null) {
                    val scaled = scaleBitmapDown(bitmap, 480)
                    FileOutputStream(outFile).use { fos ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                    }
                    if (scaled !== bitmap) scaled.recycle()
                    bitmap.recycle()
                    outFile.absolutePath
                } else null
            } catch (_: Exception) {
                null
            }
        }

    private fun scaleBitmapDown(src: Bitmap, maxDim: Int): Bitmap {
        val ratio = max(src.width, src.height).toFloat() / maxDim.toFloat()
        if (ratio <= 1f) return src
        val w = (src.width / ratio).toInt().coerceAtLeast(1)
        val h = (src.height / ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    /**
     * Real PCM waveform peak extractor using Android MediaExtractor + MediaCodec.
     * Samples up to [bucketCount] normalized amplitude peaks [0.05f..1.0f] without loading whole files into RAM.
     */
    suspend fun extractAudioWaveform(context: Context, uri: Uri, bucketCount: Int = 48): List<Float> =
        withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(context, uri, null)
                var audioTrackIndex = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val f = extractor.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        format = f
                        break
                    }
                }
                if (audioTrackIndex < 0 || format == null) {
                    return@withContext defaultWaveform(bucketCount)
                }
                extractor.selectTrack(audioTrackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext defaultWaveform(bucketCount)
                val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(100_000L)
                } else 5_000_000L

                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()

                val peaks = FloatArray(bucketCount) { 0.08f }
                val stepUs = (durationUs / bucketCount).coerceAtLeast(10_000L)
                val bufferInfo = MediaCodec.BufferInfo()

                for (bucket in 0 until bucketCount) {
                    val targetUs = bucket * stepUs
                    extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    codec.flush()

                    var samplePeak = 0.08f
                    var framesRead = 0
                    while (framesRead < 3) {
                        val inIdx = codec.dequeueInputBuffer(8_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val size = extractor.readSampleData(inBuf, 0)
                                if (size < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    break
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 8_000)
                        if (outIdx >= 0) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                var sumSq = 0.0
                                var count = 0
                                while (shortBuf.hasRemaining() && count < 512) {
                                    val s = shortBuf.get().toDouble() / 32768.0
                                    sumSq += s * s
                                    count++
                                }
                                if (count > 0) {
                                    val rms = sqrt(sumSq / count).toFloat()
                                    samplePeak = max(samplePeak, (rms * 2.6f).coerceIn(0.08f, 1f))
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            framesRead++
                        } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                            framesRead++
                        }
                    }
                    peaks[bucket] = samplePeak
                }
                peaks.toList()
            } catch (_: Exception) {
                defaultWaveform(bucketCount)
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }

    fun detectDeviceExportCapabilities(): DeviceExportCapabilities {
        var supports4K = false
        var supportsH265 = false
        var supports60Fps = false
        var maxShortEdge = 1080
        try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (info in codecList.codecInfos) {
                if (!info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type.equals(VideoCodecOption.H265.mimeType, ignoreCase = true)) {
                        supportsH265 = true
                    }
                    if (type.equals(VideoCodecOption.H264.mimeType, ignoreCase = true) ||
                        type.equals(VideoCodecOption.H265.mimeType, ignoreCase = true)
                    ) {
                        val caps = runCatching { info.getCapabilitiesForType(type)?.videoCapabilities }.getOrNull()
                        if (caps != null) {
                            if (caps.isSizeSupported(3840, 2160) || caps.isSizeSupported(2160, 3840)) {
                                supports4K = true
                                maxShortEdge = 2160
                            }
                            if (caps.areSizeAndRateSupported(1920, 1080, 60.0) ||
                                caps.areSizeAndRateSupported(1280, 720, 60.0)
                            ) {
                                supports60Fps = true
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Safe defaults on restricted devices
        }
        return DeviceExportCapabilities(
            supports4K = supports4K,
            supportsH265 = supportsH265,
            supports60Fps = supports60Fps,
            maxSupportedShortEdge = maxShortEdge
        )
    }

    fun resolveOutputDimensions(
        resolution: ExportResolution,
        aspectWidth: Int,
        aspectHeight: Int
    ): Pair<Int, Int> {
        val shortEdge = resolution.shortEdge
        val rawW: Int
        val rawH: Int
        if (aspectWidth <= aspectHeight) {
            rawW = shortEdge
            rawH = ((shortEdge.toFloat() * aspectHeight) / aspectWidth).toInt()
        } else {
            rawH = shortEdge
            rawW = ((shortEdge.toFloat() * aspectWidth) / aspectHeight).toInt()
        }
        // Encoders require even (multiple of 16 or 2) dimensions
        val evenW = (rawW / 2) * 2
        val evenH = (rawH / 2) * 2
        return evenW.coerceAtLeast(240) to evenH.coerceAtLeast(240)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun defaultWaveform(count: Int): List<Float> {
        return List(count) { idx ->
            val wave = abs(kotlin.math.sin(idx * 0.45) * 0.55 + kotlin.math.cos(idx * 1.1) * 0.25).toFloat()
            wave.coerceIn(0.12f, 0.92f)
        }
    }
}
