package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Performs real on-device Freeze Frame extraction (saving a high-res PNG for timeline insertion)
 * and Reverse Video encoding using MediaMetadataRetriever + hardware MediaCodec Surface encoder + MediaMuxer.
 */
object ReverseAndFreezeProcessor {

    suspend fun createFreezeFrameFile(
        context: Context,
        videoUri: Uri,
        atPositionMs: Long
    ): File? = withContext(Dispatchers.IO) {
        val bitmap = MediaMetadataHelper.extractFrameBitmap(context, videoUri, atPositionMs) ?: return@withContext null
        val dir = File(context.filesDir, "freeze_frames").apply { mkdirs() }
        val file = File(dir, "freeze_${System.currentTimeMillis()}.png")
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bitmap.recycle()
            file
        } catch (_: Exception) {
            bitmap.recycle()
            null
        }
    }

    /**
     * Generates a real reversed MP4 segment from [trimStartMs]..[trimEndMs] using MediaCodec surface encoding.
     * Capped cleanly to protect low-end/mid-range Android devices from OOM or thermal throttling.
     */
    suspend fun createReversedVideoFile(
        context: Context,
        sourceUri: Uri,
        trimStartMs: Long,
        trimEndMs: Long,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            retriever.setDataSource(context, sourceUri)
            val totalDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
            val safeStart = trimStartMs.coerceIn(0L, totalDur)
            val safeEnd = trimEndMs.coerceIn(safeStart + 400L, totalDur).coerceAtMost(safeStart + 12_000L)
            val clipDurMs = (safeEnd - safeStart).coerceAtLeast(400L)

            val firstFrame = retriever.getFrameAtTime(safeEnd * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext Result.failure(IllegalStateException("Unable to decode video frames for reverse."))

            // Normalize encoder dimensions to multiples of 16 and cap at 720p for fast mid-range encoding
            val scale = (720f / maxOf(firstFrame.width, firstFrame.height).coerceAtLeast(1)).coerceAtMost(1f)
            val encWidth = (((firstFrame.width * scale).toInt() / 16) * 16).coerceAtLeast(256)
            val encHeight = (((firstFrame.height * scale).toInt() / 16) * 16).coerceAtLeast(256)
            firstFrame.recycle()

            val fps = 15
            val frameStepMs = 1000L / fps
            val frameCount = (clipDurMs / frameStepMs).toInt().coerceIn(5, 180)

            val outDir = File(context.cacheDir, "reversed").apply { mkdirs() }
            val outFile = File(outDir, "rev_${System.currentTimeMillis()}.mp4")

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encWidth, encHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 3_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encodedData = encoder.getOutputBuffer(outIdx)
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                                }
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            for (i in 0 until frameCount) {
                val sampleTimeMs = (safeEnd - i * frameStepMs).coerceAtLeast(safeStart)
                val frame = retriever.getFrameAtTime(sampleTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                if (frame != null) {
                    val canvas: Canvas = inputSurface.lockCanvas(null)
                    try {
                        val dest = android.graphics.Rect(0, 0, encWidth, encHeight)
                        canvas.drawBitmap(frame, null, dest, null)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                        frame.recycle()
                    }
                    drainEncoder(false)
                }
                onProgress((i + 1).toFloat() / frameCount.toFloat())
            }
            drainEncoder(true)

            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { retriever.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }
}
