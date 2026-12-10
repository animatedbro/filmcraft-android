package ai.storyteller.filmcraft.feature.editor.state

import ai.storyteller.filmcraft.core.model.*
import android.net.Uri

enum class EditorSheetType {
    COLOR_ADJUST,
    FILTERS,
    SPEED,
    AUDIO_MIX,
    TRANSITION,
    ANIMATION,
    TRANSFORM_CROP,
    TEXT_OVERLAY,
    CAPTIONS,
    CANVAS_ASPECT,
    RELINK_MEDIA
}

data class EditorState(
    val project: Project? = null,
    val playheadTick: Tick = Tick.ZERO,
    val isPlaying: Boolean = false,
    val isLooping: Boolean = false,
    val isFullscreen: Boolean = false,
    val selectedClipId: String? = null,
    val multiSelectMode: Boolean = false,
    val multiSelectedIds: Set<String> = emptySet(),
    val rippleEditEnabled: Boolean = true,
    val activeSheet: EditorSheetType? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showSafeGuides: Boolean = false,
    val showCoachMarks: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val isRecordingVoiceover: Boolean = false,
    val snackbarMessage: String? = null,
    val snackbarHasUndo: Boolean = false,
    val missingSourceIds: Set<String> = emptySet(),
    val snapPulseCounter: Int = 0
) {
    val selectedClip: MediaClip?
        get() = selectedClipId?.let { id -> project?.sequence?.findClip(id) }
}

sealed interface EditorIntent {
    data class Seek(val tick: Tick, val exact: Boolean = false) : EditorIntent
    data object TogglePlay : EditorIntent
    data class StepFrames(val frames: Int) : EditorIntent
    data object ToggleLoop : EditorIntent
    data object ToggleFullscreen : EditorIntent
    data class SelectClip(val clipId: String?) : EditorIntent
    data object ToggleMultiSelectMode : EditorIntent
    data class ToggleMultiSelectItem(val clipId: String) : EditorIntent
    data object SplitAtPlayhead : EditorIntent
    data class TrimClip(val clipId: String, val newStart: Tick, val newDuration: Tick) : EditorIntent
    data object DeleteSelected : EditorIntent
    data object BulkDeleteSelected : EditorIntent
    data object DuplicateSelected : EditorIntent
    data class ReorderClip(val clipId: String, val targetIndex: Int) : EditorIntent
    data class SetSpeed(val speed: Float) : EditorIntent
    data object FreezeFrame : EditorIntent
    data object DetachAudio : EditorIntent
    data object FlipHorizontal : EditorIntent
    data object Rotate90 : EditorIntent
    data class UpdateColorGrade(val grade: ColorGrade) : EditorIntent
    data class UpdateTransform(val transform: MotionTransform) : EditorIntent
    data class UpdateAudio(val audio: AudioConfig) : EditorIntent
    data class SetTransitionIn(val spec: TransitionSpec) : EditorIntent
    data class SetAnimationIn(val anim: ClipAnimationType) : EditorIntent
    data class AddTextOverlay(val text: String, val font: TitleFontStyle) : EditorIntent
    data class DeleteTextOverlay(val id: String) : EditorIntent
    data class AddCaption(val text: String) : EditorIntent
    data class DeleteCaption(val id: String) : EditorIntent
    data class AddMarker(val label: String) : EditorIntent
    data class SetAspectRatio(val preset: AspectRatioPreset) : EditorIntent
    data class ImportUris(val uris: List<Uri>) : EditorIntent
    data class RelinkSource(val sourceId: String, val newUri: Uri) : EditorIntent
    data object ToggleRippleEdit : EditorIntent
    data class OpenSheet(val sheet: EditorSheetType?) : EditorIntent
    data object ToggleSafeGuides : EditorIntent
    data object DismissCoachMarks : EditorIntent
    data object ToggleVoiceoverRecording : EditorIntent
    data object Undo : EditorIntent
    data object Redo : EditorIntent
    data object ClearSnackbar : EditorIntent
}
