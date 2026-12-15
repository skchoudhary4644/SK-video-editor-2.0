package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

data class BuiltInSfxItem(
    val id: String,
    val title: String,
    val titleHi: String,
    val durationMs: Long,
    val category: String
)

/**
 * Real audio engine providing:
 * 1. Live Voiceover recording to standard WAV via AudioRecord + hardware NoiseSuppressor
 * 2. Real audio track extraction from any video file via MediaExtractor + MediaMuxer (.m4a)
 * 3. Built-in DSP synthesized WAV Sound Effects library (Whoosh, Impact Boom, Pop, Rise, Click, Bell)
 */
class AudioProcessingEngine(private val context: Context) {

    companion object {
        val builtInSfxLibrary: List<BuiltInSfxItem> = listOf(
            BuiltInSfxItem("sfx_whoosh", "Cinematic Whoosh", "सिनेमैटिक वूश", 850L, "Transition"),
            BuiltInSfxItem("sfx_boom", "Sub Bass Boom", "सब बास बूम", 1200L, "Impact"),
            BuiltInSfxItem("sfx_pop", "Bubble Pop", "पॉप साउंड", 320L, "UI / Text"),
            BuiltInSfxItem("sfx_riser", "Tension Riser", "राइज़र इफेक्ट", 1800L, "Transition"),
            BuiltInSfxItem("sfx_chime", "Subscribe Bell", "नोटिफिकेशन बेल", 950L, "Creator"),
            BuiltInSfxItem("sfx_glitch", "Digital Glitch", "ग्लिच इफेक्ट", 550L, "FX")
        )
    }

    @Volatile
    private var isRecording = false

    /**
     * Records live microphone voiceover into a clean 44.1kHz mono 16-bit PCM WAV file.
     * Applies Android hardware NoiseSuppressor when [enableNoiseSuppression] is true and supported.
     */
    @SuppressLint("MissingPermission")
    suspend fun recordVoiceoverWav(
        enableNoiseSuppression: Boolean,
        onAmplitude: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val sampleRate = 44100
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat).coerceAtLeast(4096)

        val dir = File(context.filesDir, "voiceovers").apply { mkdirs() }
        val outFile = File(dir, "vo_${System.currentTimeMillis()}.wav")

        var recorder: AudioRecord? = null
        var suppressor: NoiseSuppressor? = null

        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                channelConfig,
                audioFormat,
                minBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext Result.failure(IllegalStateException("Microphone initialization failed."))
            }

            if (enableNoiseSuppression && NoiseSuppressor.isAvailable()) {
                suppressor = runCatching {
                    NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }

            isRecording = true
            recorder.startRecording()

            val pcmBuffer = ShortArray(minBuf / 2)
            var totalDataBytes = 0L

            FileOutputStream(outFile).use { fos ->
                // Write placeholder 44-byte WAV header
                fos.write(ByteArray(44))
                val byteBuf = ByteArray(pcmBuffer.size * 2)

                while (isRecording && isActive) {
                    val read = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = pcmBuffer[i]
                            sumSq += (s / 32768.0) * (s / 32768.0)
                            byteBuf[i * 2] = (s.toInt() and 0xFF).toByte()
                            byteBuf[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                        }
                        fos.write(byteBuf, 0, read * 2)
                        totalDataBytes += read * 2
                        val rms = sqrt(sumSq / read).toFloat()
                        onAmplitude((rms * 3.5f).coerceIn(0f, 1f))
                    }
                }
            }

            // Patch real WAV header lengths
            writeWavHeader(outFile, totalDataBytes, sampleRate, 1, 16)
            Result.success(outFile)
        } catch (e: Exception) {
            outFile.delete()
            Result.failure(e)
        } finally {
            isRecording = false
            runCatching { suppressor?.release() }
            runCatching {
                if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            }
            runCatching { recorder?.release() }
        }
    }

    fun stopVoiceoverRecording() {
        isRecording = false
    }

    /**
     * Real lossless audio track extraction from any video Uri into an M4A file using MediaExtractor + MediaMuxer.
     */
    suspend fun extractAudioFromVideo(
        sourceVideoUri: Uri,
        trimStartMs: Long = 0L,
        trimEndMs: Long = Long.MAX_VALUE
    ): Result<File> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            extractor.setDataSource(context, sourceVideoUri, null)
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    audioFormat = fmt
                    break
                }
            }

            if (audioTrackIdx < 0 || audioFormat == null) {
                return@withContext Result.failure(IllegalStateException("This video has no audio track to extract."))
            }

            extractor.selectTrack(audioTrackIdx)
            val dir = File(context.filesDir, "extracted_audio").apply { mkdirs() }
            val outFile = File(dir, "extracted_${System.currentTimeMillis()}.m4a")

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrack = muxer.addTrack(audioFormat)
            muxer.start()
            muxerStarted = true

            val startUs = trimStartMs.coerceAtLeast(0L) * 1000L
            val endUs = if (trimEndMs == Long.MAX_VALUE) Long.MAX_VALUE else trimEndMs * 1000L
            if (startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTime = extractor.sampleTime
                if (sampleTime > endUs) break

                if (sampleTime >= startUs) {
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(muxTrack, buffer, info)
                }
                extractor.advance()
            }

            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { extractor.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    /**
     * Synthesizes real playable & exportable 44.1kHz PCM WAV sound effects for the built-in SFX library.
     */
    suspend fun getOrGenerateSfxFile(sfx: BuiltInSfxItem): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "sfx_library").apply { mkdirs() }
        val file = File(dir, "${sfx.id}.wav")
        if (file.exists() && file.length() > 1024L) return@withContext file

        val sampleRate = 44100
        val sampleCount = ((sfx.durationMs / 1000.0) * sampleRate).toInt().coerceAtLeast(4410)
        val baos = ByteArrayOutputStream(sampleCount * 2)
        var rng = 1337L

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate.toDouble()
            val norm = i.toDouble() / sampleCount.toDouble()

            val sample: Double = when (sfx.id) {
                "sfx_whoosh" -> {
                    rng = (rng * 1103515245L + 12345L) and 0x7FFFFFFFL
                    val noise = (rng.toDouble() / 0x7FFFFFFF.toDouble()) * 2.0 - 1.0
                    val env = sin(PI * norm) * exp(-abs(norm - 0.45) * 2.5)
                    val sweep = sin(2.0 * PI * (180.0 + 700.0 * norm) * t)
                    (noise * 0.55 + sweep * 0.45) * env
                }
                "sfx_boom" -> {
                    val freq = 115.0 * exp(-3.8 * t) + 32.0
                    val env = exp(-3.0 * t)
                    sin(2.0 * PI * freq * t) * env * 0.92
                }
                "sfx_pop" -> {
                    val freq = 260.0 + 620.0 * norm
                    val env = exp(-12.0 * t) * sin(PI * norm)
                    sin(2.0 * PI * freq * t) * env * 0.9
                }
                "sfx_riser" -> {
                    val freq = 140.0 + 1100.0 * (norm * norm)
                    val env = (norm * norm) * (1.0 - if (norm > 0.95) (norm - 0.95) * 20.0 else 0.0)
                    (sin(2.0 * PI * freq * t) * 0.65 + sin(2.0 * PI * freq * 1.5 * t) * 0.35) * env
                }
                "sfx_chime" -> {
                    val env = exp(-4.5 * t)
                    val tone1 = sin(2.0 * PI * 880.0 * t)
                    val tone2 = sin(2.0 * PI * 1318.5 * t) * 0.6
                    val tone3 = sin(2.0 * PI * 1760.0 * t) * 0.3
                    (tone1 + tone2 + tone3) * 0.45 * env
                }
                else -> { // sfx_glitch
                    rng = (rng * 1103515245L + 12345L) and 0x7FFFFFFFL
                    val step = if ((i / 900) % 2 == 0) 1.0 else -1.0
                    val noise = (rng.toDouble() / 0x7FFFFFFF.toDouble()) * 2.0 - 1.0
                    val env = exp(-3.5 * norm)
                    ((sin(2.0 * PI * (400.0 + (i % 6) * 250.0) * t) * 0.6 + noise * 0.4) * step) * env * 0.7
                }
            }

            val pcm = (sample.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
            baos.write(pcm.toInt() and 0xFF)
            baos.write((pcm.toInt() shr 8) and 0xFF)
        }

        val pcmBytes = baos.toByteArray()
        FileOutputStream(file).use { fos ->
            fos.write(ByteArray(44))
            fos.write(pcmBytes)
        }
        writeWavHeader(file, pcmBytes.size.toLong(), sampleRate, 1, 16)
        file
    }

    private fun writeWavHeader(
        file: File,
        totalAudioLen: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val totalDataLen = totalAudioLen + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(totalDataLen.toInt())
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(totalAudioLen.toInt())
        }.array()

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }
}
