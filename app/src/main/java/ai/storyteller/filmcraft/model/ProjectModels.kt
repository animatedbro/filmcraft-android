package ai.storyteller.filmcraft.model

import ai.storyteller.filmcraft.engine.FrameRate
import ai.storyteller.filmcraft.engine.Tick
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class AspectRatioPreset(val label: String, val ratio: Float, val width: Int, val height: Int) {
    LANDSCAPE_16_9("16:9", 16f / 9f, 1920, 1080),
    PORTRAIT_9_16("9:16", 9f / 16f, 1080, 1920),
    SQUARE_1_1("1:1", 1f, 1080, 1080),
    SOCIAL_4_5("4:5", 4f / 5f, 1080, 1350)
}

@Serializable
enum class MediaKind {
    VIDEO,
    AUDIO,
    IMAGE
}

@Serializable
enum class TrackType(val label: String) {
    VIDEO("V1"),
    OVERLAY("V2"),
    AUDIO("A1")
}

@Serializable
enum class CreativeLook(val label: String) {
    NONE("None"),
    TEAL_ORANGE("Teal & Orange"),
    KODACHROME_64("Kodachrome 64"),
    NOIR_MONO("Noir Mono"),
    GOLDEN_HOUR("Golden Hour"),
    BLEACH_BYPASS("Bleach Bypass"),
    FUJI_VELVIA("Fuji Velvia"),
    VINTAGE_1968("Vintage 1968"),
    CRISP_709("Crisp Rec.709")
}

@Serializable
enum class TransitionType(val label: String) {
    NONE("None"),
    CROSS_DISSOLVE("Cross Dissolve"),
    DIP_TO_BLACK("Dip to Black"),
    DIP_TO_WHITE("Dip to White"),
    FILM_DISSOLVE("Film Dissolve"),
    SLIDE_LEFT("Slide"),
    ZOOM_IN("Zoom")
}

@Serializable
enum class TitleFontStyle(val label: String) {
    INTER("Inter Sans"),
    NOTO_SERIF("Noto Serif"),
    JETBRAINS_MONO("JetBrains Mono")
}

@Immutable
@Serializable
data class ColorGrade(
    val enabled: Boolean = true,
    val temperature: Float = 0f,     // -1f..1f
    val tint: Float = 0f,            // -1f..1f
    val exposure: Float = 0f,        // -2f..2f EV
    val contrast: Float = 1f,        // 0.5f..1.8f
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val saturation: Float = 1f,      // 0f..2f
    val vignette: Float = 0f,        // 0f..1f
    val creativeLook: CreativeLook = CreativeLook.NONE,
    val lookIntensity: Float = 0.75f // 0f..1f
)

@Immutable
@Serializable
data class MotionTransform(
    val scale: Float = 1f,           // 0.25f..3f
    val posX: Float = 0f,            // -1f..1f normalized
    val posY: Float = 0f,            // -1f..1f normalized
    val rotationDeg: Float = 0f,     // -180f..180f
    val opacity: Float = 1f          // 0f..1f
)

@Immutable
@Serializable
data class AudioSettings(
    val volumeDb: Float = 0f,        // -36f..+12f dB
    val pan: Float = 0f,             // -1f..1f
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val muted: Boolean = false,
    val solo: Boolean = false
)

@Immutable
@Serializable
data class TransitionSpec(
    val type: TransitionType = TransitionType.NONE,
    val durationMs: Long = 500L
)

@Immutable
@Serializable
data class MediaAsset(
    val id: String,
    val uriString: String,
    val displayName: String,
    val kind: MediaKind,
    val durationTick: Tick,
    val width: Int = 1920,
    val height: Int = 1080,
    val hasAudio: Boolean = true,
    val isDemoAsset: Boolean = false,
    val accentHex: Long = 0xFF6D28D9
)

@Immutable
@Serializable
data class TimelineClip(
    val id: String,
    val mediaAssetId: String,
    val label: String,
    val trackType: TrackType,
    val startTick: Tick,
    val durationTick: Tick,
    val sourceInTick: Tick = Tick.ZERO,
    val sourceOutTick: Tick = durationTick,
    val speed: Float = 1f,
    val colorGrade: ColorGrade = ColorGrade(),
    val transform: MotionTransform = MotionTransform(),
    val audio: AudioSettings = AudioSettings(),
    val transitionIn: TransitionSpec = TransitionSpec(),
    val transitionOut: TransitionSpec = TransitionSpec(),
    val accentHex: Long = 0xFF7C3AED
) {
    val endTick: Tick get() = startTick + durationTick
}

@Immutable
@Serializable
data class TitleOverlay(
    val id: String,
    val text: String,
    val fontStyle: TitleFontStyle = TitleFontStyle.INTER,
    val fontSizeSp: Float = 26f,
    val colorHex: Long = 0xFFFFFFFF,
    val backgroundHex: Long = 0x800E0E13,
    val posX: Float = 0.5f,          // 0f..1f
    val posY: Float = 0.82f,         // 0f..1f
    val startTick: Tick,
    val durationTick: Tick,
    val shadowEnabled: Boolean = true
) {
    val endTick: Tick get() = startTick + durationTick
}

@Immutable
@Serializable
data class CaptionItem(
    val id: String,
    val text: String,
    val startTick: Tick,
    val endTick: Tick
)

@Immutable
@Serializable
data class TimelineMarker(
    val id: String,
    val label: String,
    val tick: Tick,
    val colorHex: Long = 0xFFF59E0B
)

@Immutable
@Serializable
data class Sequence(
    val id: String,
    val name: String,
    val frameRate: FrameRate = FrameRate.FPS_30,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val videoClips: List<TimelineClip> = emptyList(),
    val overlayClips: List<TimelineClip> = emptyList(),
    val audioClips: List<TimelineClip> = emptyList(),
    val titles: List<TitleOverlay> = emptyList(),
    val captions: List<CaptionItem> = emptyList(),
    val markers: List<TimelineMarker> = emptyList()
) {
    fun allClips(): List<TimelineClip> = videoClips + overlayClips + audioClips

    fun totalDurationTick(): Tick {
        val maxClip = allClips().maxOfOrNull { it.endTick } ?: Tick.ZERO
        val maxTitle = titles.maxOfOrNull { it.endTick } ?: Tick.ZERO
        val maxCaption = captions.maxOfOrNull { it.endTick } ?: Tick.ZERO
        return maxOf(maxClip, maxTitle, maxCaption)
    }

    fun findClip(clipId: String): TimelineClip? =
        videoClips.find { it.id == clipId }
            ?: overlayClips.find { it.id == clipId }
            ?: audioClips.find { it.id == clipId }
}

@Immutable
@Serializable
data class FilmCraftProject(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val mediaPool: List<MediaAsset> = emptyList(),
    val activeSequence: Sequence
)
