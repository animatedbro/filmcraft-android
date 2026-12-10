package ai.storyteller.filmcraft.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AspectRatioPreset(val label: String, val ratio: Float, val width: Int, val height: Int) {
    PORTRAIT_9_16("9:16", 9f / 16f, 1080, 1920),
    LANDSCAPE_16_9("16:9", 16f / 9f, 1920, 1080),
    SQUARE_1_1("1:1", 1f, 1080, 1080),
    SOCIAL_4_5("4:5", 4f / 5f, 1080, 1350)
}

@Serializable
enum class MediaKind { VIDEO, AUDIO, IMAGE }

@Serializable
enum class TrackType(val label: String) {
    VIDEO("V1"),
    OVERLAY("V2"),
    AUDIO("A1"),
    VOICEOVER("VO")
}

@Serializable
enum class CreativeLook(val label: String, val id: Int) {
    NONE("Original", 0),
    TEAL_ORANGE("Teal & Orange", 1),
    KODACHROME_64("Kodachrome 64", 2),
    NOIR_MONO("Noir Mono", 3),
    GOLDEN_HOUR("Golden Hour", 4),
    BLEACH_BYPASS("Bleach Bypass", 5),
    FUJI_VELVIA("Fuji Velvia", 6),
    VINTAGE_1968("Vintage 1968", 7),
    CRISP_709("Crisp Rec.709", 8)
}

@Serializable
enum class TransitionType(val label: String) {
    NONE("None"),
    CROSS_DISSOLVE("Dissolve"),
    DIP_TO_BLACK("Dip Black"),
    DIP_TO_WHITE("Dip White"),
    SLIDE_LEFT("Slide"),
    ZOOM_IN("Zoom")
}

@Serializable
enum class ClipAnimationType(val label: String) {
    NONE("None"),
    FADE_IN("Fade In"),
    SLIDE_UP("Slide Up"),
    ZOOM_POP("Zoom Pop")
}

@Serializable
enum class TitleFontStyle(val label: String) {
    INTER("Inter"),
    NOTO_SERIF("Noto Serif"),
    JETBRAINS_MONO("JetBrains Mono")
}

@Serializable
data class ColorGrade(
    val enabled: Boolean = true,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val saturation: Float = 1f,
    val vignette: Float = 0f,
    val creativeLook: CreativeLook = CreativeLook.NONE,
    val lookIntensity: Float = 0.75f
)

@Serializable
data class MotionTransform(
    val scale: Float = 1f,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 0f,
    val cropBottom: Float = 0f
)

@Serializable
data class AudioConfig(
    val volumeDb: Float = 0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val muted: Boolean = false,
    val solo: Boolean = false
)

@Serializable
data class TransitionSpec(
    val type: TransitionType = TransitionType.NONE,
    val durationMs: Long = 500L
)

@Serializable
data class MediaSourceRef(
    val id: String,
    val uriString: String,
    val proxyUriString: String? = null,
    val displayName: String,
    val kind: MediaKind,
    val durationTick: Tick,
    val width: Int = 1920,
    val height: Int = 1080,
    val rotationDegrees: Int = 0,
    val hasAudio: Boolean = true,
    val isMissing: Boolean = false,
    val accentHex: Long = 0xFF7C3AED
)

@Serializable
data class MediaClip(
    val id: String,
    val sourceId: String,
    val label: String,
    val trackType: TrackType,
    val startTick: Tick,
    val durationTick: Tick,
    val sourceInTick: Tick = Tick.ZERO,
    val sourceOutTick: Tick = durationTick,
    val speed: Float = 1f,
    val isReversed: Boolean = false,
    val isFreezeFrame: Boolean = false,
    val colorGrade: ColorGrade = ColorGrade(),
    val transform: MotionTransform = MotionTransform(),
    val audio: AudioConfig = AudioConfig(),
    val transitionIn: TransitionSpec = TransitionSpec(),
    val animationIn: ClipAnimationType = ClipAnimationType.NONE,
    val accentHex: Long = 0xFF7C3AED
) {
    val endTick: Tick get() = startTick + durationTick
}

@Serializable
data class TextOverlay(
    val id: String,
    val text: String,
    val fontStyle: TitleFontStyle = TitleFontStyle.INTER,
    val fontSizeSp: Float = 24f,
    val colorHex: Long = 0xFFFFFFFF,
    val strokeHex: Long = 0xFF000000,
    val backgroundHex: Long = 0x800E0E13,
    val posX: Float = 0.5f,
    val posY: Float = 0.80f,
    val startTick: Tick,
    val durationTick: Tick
) {
    val endTick: Tick get() = startTick + durationTick
}

@Serializable
data class CaptionSegment(
    val id: String,
    val text: String,
    val startTick: Tick,
    val endTick: Tick
)

@Serializable
data class TimelineMarker(
    val id: String,
    val label: String,
    val tick: Tick,
    val colorHex: Long = 0xFFF59E0B
)

@Serializable
data class Sequence(
    val id: String,
    val name: String,
    val frameRate: FrameRate = FrameRate.FPS_30,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val backgroundHex: Long = 0xFF000000,
    val videoClips: List<MediaClip> = emptyList(),
    val overlayClips: List<MediaClip> = emptyList(),
    val audioClips: List<MediaClip> = emptyList(),
    val voiceoverClips: List<MediaClip> = emptyList(),
    val textOverlays: List<TextOverlay> = emptyList(),
    val captions: List<CaptionSegment> = emptyList(),
    val markers: List<TimelineMarker> = emptyList()
) {
    fun allClips(): List<MediaClip> = videoClips + overlayClips + audioClips + voiceoverClips

    fun findClip(clipId: String): MediaClip? = allClips().firstOrNull { it.id == clipId }

    fun totalDurationTick(): Tick {
        val maxClip = allClips().maxOfOrNull { it.endTick } ?: Tick.ZERO
        val maxText = textOverlays.maxOfOrNull { it.endTick } ?: Tick.ZERO
        val maxCap = captions.maxOfOrNull { it.endTick } ?: Tick.ZERO
        return maxOf(maxClip, maxText, maxCap)
    }
}

@Serializable
data class Project(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val sources: List<MediaSourceRef> = emptyList(),
    val sequence: Sequence
)

enum class ExportResolution(val label: String, val shortEdge: Int) {
    SD_480("480p", 480),
    HD_720("720p", 720),
    FHD_1080("1080p", 1080),
    QHD_1440("1440p", 1440),
    UHD_4K("4K", 2160)
}

enum class ExportCodec(val label: String, val mimeType: String) {
    H264("H.264 (Universal)", "video/avc"),
    HEVC("HEVC / H.265", "video/hevc")
}

enum class SocialPreset(
    val label: String,
    val aspectRatio: AspectRatioPreset,
    val resolution: ExportResolution,
    val fps: Int,
    val bitrateMbps: Float
) {
    TIKTOK_REELS("TikTok / Reels / Shorts", AspectRatioPreset.PORTRAIT_9_16, ExportResolution.FHD_1080, 30, 12f),
    YOUTUBE("YouTube 16:9", AspectRatioPreset.LANDSCAPE_16_9, ExportResolution.FHD_1080, 30, 16f),
    INSTAGRAM_FEED("Instagram 4:5", AspectRatioPreset.SOCIAL_4_5, ExportResolution.FHD_1080, 30, 10f),
    WHATSAPP_COMPACT("WhatsApp / Small", AspectRatioPreset.PORTRAIT_9_16, ExportResolution.SD_480, 30, 3.5f)
}

data class ExportConfig(
    val fileName: String,
    val resolution: ExportResolution = ExportResolution.FHD_1080,
    val fps: Int = 30,
    val bitrateMbps: Float = 12f,
    val codec: ExportCodec = ExportCodec.H264,
    val keepHdr: Boolean = false
)

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    AMOLED("AMOLED Black"),
    LIGHT("Light")
}

data class EditorSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val defaultResolution: ExportResolution = ExportResolution.FHD_1080,
    val defaultFps: Int = 30,
    val hapticsEnabled: Boolean = true,
    val showSafeGuidesDefault: Boolean = false,
    val autoSaveIntervalSec: Int = 5,
    val hardwareAcceleration: Boolean = true,
    val coachMarksDismissed: Boolean = false,
    val maxProxyCacheMb: Int = 512
)
