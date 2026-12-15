package com.example.data.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class AspectRatioPreset(val label: String, val ratio: Float, val widthWeight: Int, val heightWeight: Int) {
    PORTRAIT_9_16("9:16", 9f / 16f, 9, 16),
    LANDSCAPE_16_9("16:9", 16f / 9f, 16, 9),
    SQUARE_1_1("1:1", 1f, 1, 1),
    SOCIAL_4_5("4:5", 4f / 5f, 4, 5)
}

enum class MediaKind { VIDEO, IMAGE }

enum class LutFilterPreset(val label: String, val redGain: Float, val greenGain: Float, val blueGain: Float, val saturationBoost: Float, val contrastBoost: Float) {
    NONE("Original", 1f, 1f, 1f, 0f, 0f),
    TEAL_ORANGE("Teal & Orange", 1.12f, 1.0f, 0.90f, 0.18f, 0.12f),
    MOODY_NOIR("Moody Noir", 0.92f, 0.92f, 0.96f, -0.75f, 0.28f),
    BOLLYWOOD_WARM("Bollywood Gold", 1.16f, 1.05f, 0.85f, 0.25f, 0.08f),
    VINTAGE_FILM("Vintage 35mm", 1.08f, 1.01f, 0.88f, -0.15f, 0.10f),
    NEON_CYBER("Cyber Cyan", 0.88f, 1.06f, 1.18f, 0.30f, 0.18f),
    VIVID_SHORTS("Vivid Shorts", 1.06f, 1.05f, 1.06f, 0.35f, 0.15f),
    PASTEL_SOFT("Soft Pastel", 1.04f, 1.02f, 1.04f, -0.10f, -0.12f),
    GOLDEN_HOUR("Golden Hour", 1.20f, 1.04f, 0.80f, 0.20f, 0.06f)
}

enum class VideoEffectPreset(val label: String) {
    NONE("None"),
    BLUR("Gaussian Blur"),
    GLITCH("RGB Glitch"),
    ZOOM_IN("Slow Zoom In"),
    ZOOM_OUT("Zoom Out"),
    SHAKE("Camera Shake"),
    CINEMATIC("Cinema Scope"),
    BRIGHTNESS_PULSE("Light Pulse"),
    PIP_FRAME("PIP Frame")
}

enum class TransitionType(val label: String) {
    NONE("Cut"),
    FADE("Fade Black"),
    DISSOLVE("Cross Dissolve"),
    WIPE_LEFT("Wipe Left"),
    ZOOM_CUT("Zoom Punch"),
    SLIDE_UP("Slide Up"),
    GLITCH_CUT("Glitch Cut")
}

enum class AnimationCurve(val label: String) {
    LINEAR("Linear"),
    EASE_IN_OUT("Ease In-Out"),
    SPRING("Smooth Spring")
}

enum class TextAnimationPreset(val label: String) {
    NONE("None"),
    FADE("Fade"),
    SLIDE_UP("Slide Up"),
    POP_SCALE("Pop Scale"),
    TYPEWRITER("Typewriter"),
    GLOW_PULSE("Neon Glow")
}

enum class OverlayType { TEXT, SUBTITLE, STICKER, IMAGE, WATERMARK }

enum class AudioSourceType { MUSIC, VOICEOVER, EXTRACTED, SFX }

enum class ExportResolution(val label: String, val shortEdge: Int) {
    P480("480p SD", 480),
    P720("720p HD", 720),
    P1080("1080p Full HD", 1080),
    UHD4K("4K Ultra HD", 2160)
}

enum class VideoCodecOption(val label: String, val mimeType: String) {
    H264("H.264 (AVC)", "video/avc"),
    H265("H.265 (HEVC)", "video/hevc")
}

@JsonClass(generateAdapter = true)
data class Keyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeOffsetMs: Long = 0L,
    val posX: Float = 0f,       // Normalized -1f..1f
    val posY: Float = 0f,       // Normalized -1f..1f
    val scale: Float = 1f,      // 0.2f..3.0f
    val rotation: Float = 0f,   // Degrees -180..180
    val opacity: Float = 1f,    // 0f..1f
    val curve: AnimationCurve = AnimationCurve.EASE_IN_OUT
)

@JsonClass(generateAdapter = true)
data class ColorGradeConfig(
    val brightness: Float = 0f,     // -0.5..0.5
    val contrast: Float = 0f,       // -0.5..0.5
    val saturation: Float = 0f,     // -1.0..1.0
    val temperature: Float = 0f,    // -0.5..0.5
    val exposure: Float = 0f,       // -0.5..0.5
    val sharpness: Float = 0f,      // 0.0..1.0
    val vignette: Float = 0f,       // 0.0..1.0
    val lutFilter: LutFilterPreset = LutFilterPreset.NONE
)

@JsonClass(generateAdapter = true)
data class ChromaKeyConfig(
    val enabled: Boolean = false,
    val aiBackgroundRemoval: Boolean = false,
    val keyColorHex: Long = 0xFF00C853,
    val intensity: Float = 0.45f,
    val edgeRefinement: Float = 0.25f,
    val backgroundUri: String? = null,
    val useBuiltInStudioBg: Boolean = false
)

@JsonClass(generateAdapter = true)
data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val displayName: String,
    val mediaKind: MediaKind = MediaKind.VIDEO,
    val trackIndex: Int = 0, // 0 = Main Video Track, 1+ = PIP / Overlay Video Layers
    val timelineStartMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5000L,
    val sourceDurationMs: Long = 5000L,
    val speed: Float = 1.0f, // 0.25f .. 4.0f
    val isReversed: Boolean = false,
    val reversedCacheUri: String? = null,
    val isFreezeFrame: Boolean = false,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val stabilizationEnabled: Boolean = false,
    val colorGrade: ColorGradeConfig = ColorGradeConfig(),
    val chromaKey: ChromaKeyConfig = ChromaKeyConfig(),
    val effectPreset: VideoEffectPreset = VideoEffectPreset.NONE,
    val effectIntensity: Float = 0.6f,
    val transitionIn: TransitionType = TransitionType.NONE,
    val transitionDurationMs: Long = 600L,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val pipScale: Float = 0.45f,
    val pipOffsetX: Float = 0.22f,
    val pipOffsetY: Float = -0.22f,
    val keyframes: List<Keyframe> = emptyList()
) {
    val effectiveDurationMs: Long
        get() = (((trimEndMs - trimStartMs).coerceAtLeast(250L)) / speed.coerceIn(0.25f, 4.0f)).toLong().coerceAtLeast(250L)

    val timelineEndMs: Long
        get() = timelineStartMs + effectiveDurationMs

    val activePlaybackUri: String
        get() = if (isReversed && !reversedCacheUri.isNullOrBlank()) reversedCacheUri else uri
}

@JsonClass(generateAdapter = true)
data class OverlayLayer(
    val id: String = UUID.randomUUID().toString(),
    val type: OverlayType = OverlayType.TEXT,
    val trackIndex: Int = 0,
    val startMs: Long = 0L,
    val endMs: Long = 4000L,
    val text: String = "SK VIDEO EDITOR PRO",
    val fontId: String = "devanagari",
    val textColorHex: Long = 0xFFFFFFFF,
    val outlineColorHex: Long = 0xFF000000,
    val outlineWidth: Float = 3f,
    val shadowEnabled: Boolean = true,
    val backgroundColorHex: Long = 0x660B0E14,
    val fontSizeSp: Float = 26f,
    val posX: Float = 0f,     // Normalized -0.45..0.45 from center
    val posY: Float = 0.25f,  // Normalized -0.45..0.45 from center
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val entranceAnimation: TextAnimationPreset = TextAnimationPreset.FADE,
    val exitAnimation: TextAnimationPreset = TextAnimationPreset.FADE,
    val imageUri: String? = null,
    val stickerEmoji: String? = null,
    val keyframes: List<Keyframe> = emptyList()
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(300L)
}

@JsonClass(generateAdapter = true)
data class AudioTrackClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val displayName: String,
    val sourceType: AudioSourceType = AudioSourceType.MUSIC,
    val trackIndex: Int = 0,
    val timelineStartMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5000L,
    val sourceDurationMs: Long = 5000L,
    val volume: Float = 0.85f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val noiseReductionEnabled: Boolean = false,
    val isMuted: Boolean = false,
    val waveformPeaks: List<Float> = emptyList()
) {
    val effectiveDurationMs: Long get() = (trimEndMs - trimStartMs).coerceAtLeast(250L)
    val timelineEndMs: Long get() = timelineStartMs + effectiveDurationMs
}

@JsonClass(generateAdapter = true)
data class WatermarkConfig(
    val enabled: Boolean = false,
    val text: String = "SK VIDEO EDITOR PRO • SK EDUCATION",
    val opacity: Float = 0.65f,
    val position: String = "BOTTOM_RIGHT" // TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
)

@JsonClass(generateAdapter = true)
data class ProjectTimelineData(
    val videoClips: List<VideoClip> = emptyList(),
    val overlayLayers: List<OverlayLayer> = emptyList(),
    val audioClips: List<AudioTrackClip> = emptyList(),
    val watermark: WatermarkConfig = WatermarkConfig(),
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val targetFps: Int = 30
) {
    val totalDurationMs: Long
        get() {
            val maxVideo = videoClips.maxOfOrNull { it.timelineEndMs } ?: 0L
            val maxOverlay = overlayLayers.maxOfOrNull { it.endMs } ?: 0L
            val maxAudio = audioClips.maxOfOrNull { it.timelineEndMs } ?: 0L
            return maxOf(maxVideo, maxOverlay, maxAudio)
        }
}

@JsonClass(generateAdapter = true)
data class ExportSettings(
    val resolution: ExportResolution = ExportResolution.P1080,
    val fps: Int = 30,
    val codec: VideoCodecOption = VideoCodecOption.H264,
    val bitrateMbps: Float = 10f,
    val preserveAspectRatio: Boolean = true,
    val includeWatermark: Boolean = false
)

data class ProjectTemplate(
    val id: String,
    val title: String,
    val titleHi: String,
    val subtitle: String,
    val aspectRatio: AspectRatioPreset,
    val fps: Int,
    val defaultLut: LutFilterPreset,
    val starterHeadline: String,
    val starterSubtitle: String,
    val accentHex: Long
)

object BuiltInTemplates {
    val all: List<ProjectTemplate> = listOf(
        ProjectTemplate(
            id = "yt_shorts",
            title = "YouTube Shorts Pro",
            titleHi = "YouTube Shorts प्रो",
            subtitle = "9:16 • 60 FPS • Vivid Punch & Captions",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            fps = 60,
            defaultLut = LutFilterPreset.VIVID_SHORTS,
            starterHeadline = "WATCH TILL THE END!",
            starterSubtitle = "Subscribe • SK EDUCATION",
            accentHex = 0xFFFF5722
        ),
        ProjectTemplate(
            id = "cinema_vlog",
            title = "Cinematic 16:9 Vlog",
            titleHi = "सिनेमैटिक 16:9 व्लॉग",
            subtitle = "16:9 • 30 FPS • Teal & Orange Grade",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            fps = 30,
            defaultLut = LutFilterPreset.TEAL_ORANGE,
            starterHeadline = "EPISODE 01",
            starterSubtitle = "Shot & Edited on SK Video Editor Pro",
            accentHex = 0xFF00E5FF
        ),
        ProjectTemplate(
            id = "hindi_edu",
            title = "Hindi Study / Explainer",
            titleHi = "हिंदी एजुकेशन वीडियो",
            subtitle = "16:9 • 30 FPS • Crisp Devanagari Titles",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            fps = 30,
            defaultLut = LutFilterPreset.NONE,
            starterHeadline = "SK EDUCATION प्रस्तुत करता है",
            starterSubtitle = "आज का मुख्य विषय • पूरा वीडियो देखें",
            accentHex = 0xFFFFB300
        ),
        ProjectTemplate(
            id = "insta_reel",
            title = "Instagram Reel Pulse",
            titleHi = "Instagram Reel पल्स",
            subtitle = "9:16 • 30 FPS • Neon Cyber Look",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            fps = 30,
            defaultLut = LutFilterPreset.NEON_CYBER,
            starterHeadline = "NEW DROP 🔥",
            starterSubtitle = "Follow for daily edits",
            accentHex = 0xFF9C6DFF
        ),
        ProjectTemplate(
            id = "square_promo",
            title = "Square Promo 1:1",
            titleHi = "स्क्वायर प्रोमो 1:1",
            subtitle = "1:1 • 30 FPS • Golden Hour Look",
            aspectRatio = AspectRatioPreset.SQUARE_1_1,
            fps = 30,
            defaultLut = LutFilterPreset.GOLDEN_HOUR,
            starterHeadline = "SPECIAL ANNOUNCEMENT",
            starterSubtitle = "SK VIDEO EDITOR PRO",
            accentHex = 0xFF00E676
        ),
        ProjectTemplate(
            id = "portrait_4_5",
            title = "Feed Showcase 4:5",
            titleHi = "फीड शोकेस 4:5",
            subtitle = "4:5 • 30 FPS • Vintage 35mm Grade",
            aspectRatio = AspectRatioPreset.SOCIAL_4_5,
            fps = 30,
            defaultLut = LutFilterPreset.VINTAGE_FILM,
            starterHeadline = "STORYTELLING",
            starterSubtitle = "Crafted in Mobile Studio",
            accentHex = 0xFF38BDF8
        )
    )
}
