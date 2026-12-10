package ai.storyteller.filmcraft.feature.editor

import ai.storyteller.filmcraft.core.model.*
import ai.storyteller.filmcraft.data.repository.ProjectRepository
import ai.storyteller.filmcraft.data.repository.SettingsRepository
import ai.storyteller.filmcraft.engine.media.MediaProbeAndCache
import ai.storyteller.filmcraft.engine.media.VoiceoverRecorder
import ai.storyteller.filmcraft.feature.editor.state.EditorIntent
import ai.storyteller.filmcraft.feature.editor.state.EditorSheetType
import ai.storyteller.filmcraft.feature.editor.state.EditorState
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import kotlin.math.exp

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val app: Application,
    savedStateHandle: SavedStateHandle,
    private val projectRepo: ProjectRepository,
    private val settingsRepo: SettingsRepository,
    val prober: MediaProbeAndCache,
    private val voiceoverRecorder: VoiceoverRecorder
) : AndroidViewModel(app) {

    private val projectId: String = savedStateHandle["projectId"] ?: ""
    private val history = EdlHistoryManager(maxSteps = 100)

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(app).build().apply {
        repeatMode = Player.REPEAT_MODE_OFF
    }

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private var playbackJob: Job? = null
    private var autosaveJob: Job? = null
    private var loadedUri: String? = null

    init {
        loadInitial()
    }

    private fun loadInitial() {
        viewModelScope.launch {
            val settings = settingsRepo.settings.first()
            val loaded = projectRepo.loadProject(projectId) ?: projectRepo.recoverLatestIfAvailable()
            if (loaded != null) {
                val missing = checkMissingSources(loaded.sources)
                _state.value = _state.value.copy(
                    project = loaded,
                    selectedClipId = loaded.sequence.videoClips.firstOrNull()?.id,
                    showSafeGuides = settings.showSafeGuidesDefault,
                    showCoachMarks = !settings.coachMarksDismissed,
                    hapticsEnabled = settings.hapticsEnabled,
                    missingSourceIds = missing,
                    activeSheet = if (missing.isNotEmpty()) EditorSheetType.RELINK_MEDIA else null
                )
                syncPlayerToPlayhead(forceSeek = true)
            }
        }
    }

    private fun checkMissingSources(sources: List<MediaSourceRef>): Set<String> {
        val missing = mutableSetOf<String>()
        for (src in sources) {
            val ok = runCatching {
                app.contentResolver.openFileDescriptor(Uri.parse(src.uriString), "r")?.use { true } ?: false
            }.getOrDefault(false)
            if (!ok) missing.add(src.id)
        }
        return missing
    }

    fun onIntent(intent: EditorIntent) {
        when (intent) {
            is EditorIntent.Seek -> seekTo(intent.tick, intent.exact)
            EditorIntent.TogglePlay -> togglePlay()
            is EditorIntent.StepFrames -> stepFrames(intent.frames)
            EditorIntent.ToggleLoop -> _state.value = _state.value.copy(isLooping = !_state.value.isLooping)
            EditorIntent.ToggleFullscreen -> _state.value = _state.value.copy(isFullscreen = !_state.value.isFullscreen)
            is EditorIntent.SelectClip -> _state.value = _state.value.copy(selectedClipId = intent.clipId)
            EditorIntent.ToggleMultiSelectMode -> _state.value = _state.value.copy(
                multiSelectMode = !_state.value.multiSelectMode,
                multiSelectedIds = emptySet()
            )
            is EditorIntent.ToggleMultiSelectItem -> {
                val cur = _state.value.multiSelectedIds
                val next = if (intent.clipId in cur) cur - intent.clipId else cur + intent.clipId
                _state.value = _state.value.copy(multiSelectedIds = next)
            }
            EditorIntent.SplitAtPlayhead -> splitAtPlayhead()
            is EditorIntent.TrimClip -> trimClip(intent.clipId, intent.newStart, intent.newDuration)
            EditorIntent.DeleteSelected -> deleteSelected()
            EditorIntent.BulkDeleteSelected -> bulkDeleteSelected()
            EditorIntent.DuplicateSelected -> duplicateSelected()
            is EditorIntent.ReorderClip -> reorderClip(intent.clipId, intent.targetIndex)
            is EditorIntent.SetSpeed -> updateClipEdl("Speed ${intent.speed}x") { seq, id ->
                EdlOperations.setClipSpeed(seq, id, intent.speed)
            }
            EditorIntent.FreezeFrame -> updateClipEdl("Freeze Frame") { seq, id ->
                EdlOperations.createFreezeFrame(seq, id, _state.value.playheadTick)
            }
            EditorIntent.DetachAudio -> updateClipEdl("Detach Audio") { seq, id ->
                EdlOperations.detachAudio(seq, id)
            }
            EditorIntent.FlipHorizontal -> updateSelectedTransform { it.copy(flipHorizontal = !it.flipHorizontal) }
            EditorIntent.Rotate90 -> updateSelectedTransform { it.copy(rotationDeg = (it.rotationDeg + 90f) % 360f) }
            is EditorIntent.UpdateColorGrade -> updateSelectedClip("Color Adjust") { it.copy(colorGrade = intent.grade) }
            is EditorIntent.UpdateTransform -> updateSelectedTransform { intent.transform }
            is EditorIntent.UpdateAudio -> updateSelectedClip("Audio") { it.copy(audio = intent.audio) }
            is EditorIntent.SetTransitionIn -> updateSelectedClip("Transition") { it.copy(transitionIn = intent.spec) }
            is EditorIntent.SetAnimationIn -> updateSelectedClip("Animation") { it.copy(animationIn = intent.anim) }
            is EditorIntent.AddTextOverlay -> addTextOverlay(intent.text, intent.font)
            is EditorIntent.DeleteTextOverlay -> mutateSequence("Delete Text") { seq ->
                seq.copy(textOverlays = seq.textOverlays.filterNot { it.id == intent.id })
            }
            is EditorIntent.AddCaption -> addCaption(intent.text)
            is EditorIntent.DeleteCaption -> mutateSequence("Delete Caption") { seq ->
                seq.copy(captions = seq.captions.filterNot { it.id == intent.id })
            }
            is EditorIntent.AddMarker -> mutateSequence("Marker") { seq ->
                val m = TimelineMarker(UUID.randomUUID().toString(), intent.label, _state.value.playheadTick)
                seq.copy(markers = (seq.markers + m).sortedBy { it.tick })
            }
            is EditorIntent.SetAspectRatio -> mutateSequence("Aspect ${intent.preset.label}") { seq ->
                seq.copy(aspectRatio = intent.preset)
            }
            is EditorIntent.ImportUris -> importUris(intent.uris)
            is EditorIntent.RelinkSource -> relinkSource(intent.sourceId, intent.newUri)
            EditorIntent.ToggleRippleEdit -> _state.value = _state.value.copy(rippleEditEnabled = !_state.value.rippleEditEnabled)
            is EditorIntent.OpenSheet -> {
                val cur = _state.value.activeSheet
                _state.value = _state.value.copy(activeSheet = if (cur == intent.sheet) null else intent.sheet)
            }
            EditorIntent.ToggleSafeGuides -> _state.value = _state.value.copy(showSafeGuides = !_state.value.showSafeGuides)
            EditorIntent.DismissCoachMarks -> {
                _state.value = _state.value.copy(showCoachMarks = false)
                viewModelScope.launch { settingsRepo.dismissCoachMarks() }
            }
            EditorIntent.ToggleVoiceoverRecording -> toggleVoiceover()
            EditorIntent.Undo -> performUndo()
            EditorIntent.Redo -> performRedo()
            EditorIntent.ClearSnackbar -> _state.value = _state.value.copy(snackbarMessage = null, snackbarHasUndo = false)
        }
    }

    private fun seekTo(tick: Tick, exact: Boolean) {
        val total = _state.value.project?.sequence?.totalDurationTick() ?: Tick.ZERO
        val clamped = tick.coerceIn(Tick.ZERO, total.coerceAtLeast(Tick.ZERO))
        _state.value = _state.value.copy(playheadTick = clamped)
        syncPlayerToPlayhead(forceSeek = exact)
    }

    private fun togglePlay() {
        if (_state.value.isPlaying) {
            pause()
        } else {
            val total = _state.value.project?.sequence?.totalDurationTick() ?: Tick.ZERO
            if (total <= Tick.ZERO) return
            if (_state.value.playheadTick >= total) {
                _state.value = _state.value.copy(playheadTick = Tick.ZERO)
            }
            _state.value = _state.value.copy(isPlaying = true)
            syncPlayerToPlayhead(forceSeek = true)
            exoPlayer.playWhenReady = true
            playbackJob?.cancel()
            playbackJob = viewModelScope.launch {
                var lastNs = System.nanoTime()
                while (isActive && _state.value.isPlaying) {
                    delay(16L)
                    val nowNs = System.nanoTime()
                    val dt = ((nowNs - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    lastNs = nowNs
                    val next = _state.value.playheadTick + Tick.fromSeconds(dt)
                    val maxTick = _state.value.project?.sequence?.totalDurationTick() ?: Tick.ZERO
                    if (next >= maxTick) {
                        if (_state.value.isLooping) {
                            _state.value = _state.value.copy(playheadTick = Tick.ZERO)
                            syncPlayerToPlayhead(forceSeek = true)
                        } else {
                            _state.value = _state.value.copy(playheadTick = maxTick)
                            pause()
                        }
                    } else {
                        _state.value = _state.value.copy(playheadTick = next)
                        syncPlayerToPlayhead(forceSeek = false)
                    }
                }
            }
        }
    }

    fun pause() {
        _state.value = _state.value.copy(isPlaying = false)
        playbackJob?.cancel()
        playbackJob = null
        exoPlayer.playWhenReady = false
    }

    fun saveNow() {
        val proj = _state.value.project ?: return
        viewModelScope.launch { projectRepo.saveProject(proj) }
    }

    private fun stepFrames(frames: Int) {
        pause()
        val fps = _state.value.project?.sequence?.frameRate ?: FrameRate.FPS_30
        seekTo(_state.value.playheadTick + Tick(fps.frameDuration().value * frames), exact = true)
    }

    private fun syncPlayerToPlayhead(forceSeek: Boolean) {
        val proj = _state.value.project ?: return
        val tick = _state.value.playheadTick
        val clip = proj.sequence.videoClips.firstOrNull { tick >= it.startTick && tick < it.endTick } ?: return
        val src = proj.sources.find { it.id == clip.sourceId } ?: return
        if (src.isMissing || src.kind == MediaKind.IMAGE) {
            if (loadedUri != null) {
                loadedUri = null
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            return
        }

        val targetUri = src.proxyUriString ?: src.uriString
        if (loadedUri != targetUri) {
            loadedUri = targetUri
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(targetUri)))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = _state.value.isPlaying
            val srcMs = (clip.sourceInTick + Tick(((tick - clip.startTick).value * clip.speed).toLong())).toMillis()
            exoPlayer.seekTo(srcMs.coerceAtLeast(0L))
        } else if (forceSeek) {
            val srcMs = (clip.sourceInTick + Tick(((tick - clip.startTick).value * clip.speed).toLong())).toMillis()
            exoPlayer.seekTo(srcMs.coerceAtLeast(0L))
        }
        exoPlayer.setPlaybackSpeed(clip.speed.coerceIn(0.25f, 4f))
        exoPlayer.volume = if (clip.audio.muted) 0f else exp(clip.audio.volumeDb / 8.6858896f).coerceIn(0f, 1f)
    }

    private fun splitAtPlayhead() {
        val proj = _state.value.project ?: return
        val targetId = _state.value.selectedClipId
            ?: proj.sequence.videoClips.firstOrNull { _state.value.playheadTick >= it.startTick && _state.value.playheadTick < it.endTick }?.id
            ?: return
        val updated = EdlOperations.splitAt(proj.sequence, targetId, _state.value.playheadTick)
        if (updated == null) {
            _state.value = _state.value.copy(snackbarMessage = "Move playhead inside a clip to split")
            return
        }
        commitProject("Split clip", proj.copy(sequence = updated))
    }

    private fun trimClip(clipId: String, newStart: Tick, newDuration: Tick) {
        val proj = _state.value.project ?: return
        val (snappedStart, didSnap) = EdlOperations.snapTick(newStart, proj.sequence, _state.value.playheadTick)
        val updated = EdlOperations.trimClip(proj.sequence, clipId, snappedStart, newDuration) ?: return
        commitProject(
            "Trim clip",
            proj.copy(sequence = updated),
            snapPulse = didSnap
        )
    }

    private fun deleteSelected() {
        val proj = _state.value.project ?: return
        val id = _state.value.selectedClipId ?: return
        val updated = EdlOperations.deleteClip(proj.sequence, id, _state.value.rippleEditEnabled) ?: return
        commitProject(
            "Deleted clip",
            proj.copy(sequence = updated),
            nextSelectedId = updated.videoClips.firstOrNull()?.id,
            showUndoSnackbar = true
        )
    }

    private fun bulkDeleteSelected() {
        val proj = _state.value.project ?: return
        val ids = _state.value.multiSelectedIds
        if (ids.isEmpty()) return
        var seq = proj.sequence
        for (id in ids) {
            seq = EdlOperations.deleteClip(seq, id, _state.value.rippleEditEnabled) ?: seq
        }
        commitProject("Deleted ${ids.size} clips", proj.copy(sequence = seq), showUndoSnackbar = true)
        _state.value = _state.value.copy(multiSelectMode = false, multiSelectedIds = emptySet())
    }

    private fun duplicateSelected() {
        val proj = _state.value.project ?: return
        val id = _state.value.selectedClipId ?: return
        val updated = EdlOperations.duplicateClip(proj.sequence, id) ?: return
        commitProject("Duplicated clip", proj.copy(sequence = updated))
    }

    private fun reorderClip(clipId: String, targetIndex: Int) {
        val proj = _state.value.project ?: return
        val updated = EdlOperations.reorderClip(proj.sequence, clipId, targetIndex) ?: return
        commitProject("Reordered clip", proj.copy(sequence = updated))
    }

    private fun updateClipEdl(label: String, op: (Sequence, String) -> Sequence?) {
        val proj = _state.value.project ?: return
        val id = _state.value.selectedClipId ?: return
        val updated = op(proj.sequence, id) ?: return
        commitProject(label, proj.copy(sequence = updated))
    }

    private fun updateSelectedTransform(transform: (MotionTransform) -> MotionTransform) {
        updateSelectedClip("Transform") { it.copy(transform = transform(it.transform)) }
    }

    private fun updateSelectedClip(label: String, edit: (MediaClip) -> MediaClip) {
        val proj = _state.value.project ?: return
        val id = _state.value.selectedClipId ?: return
        val clip = proj.sequence.findClip(id) ?: return
        val updatedSeq = EdlOperations.replaceTrack(proj.sequence, clip.trackType) { list ->
            list.map { if (it.id == id) edit(it) else it }
        }
        commitProject(label, proj.copy(sequence = updatedSeq))
    }

    private fun mutateSequence(label: String, op: (Sequence) -> Sequence) {
        val proj = _state.value.project ?: return
        commitProject(label, proj.copy(sequence = op(proj.sequence)))
    }

    private fun addTextOverlay(text: String, font: TitleFontStyle) {
        if (text.isBlank()) return
        mutateSequence("Add Text") { seq ->
            val overlay = TextOverlay(
                id = UUID.randomUUID().toString(),
                text = text.trim(),
                fontStyle = font,
                startTick = _state.value.playheadTick,
                durationTick = Tick.fromSeconds(3.0)
            )
            seq.copy(textOverlays = seq.textOverlays + overlay)
        }
    }

    private fun addCaption(text: String) {
        if (text.isBlank()) return
        mutateSequence("Add Caption") { seq ->
            val cap = CaptionSegment(
                id = UUID.randomUUID().toString(),
                text = text.trim(),
                startTick = _state.value.playheadTick,
                endTick = _state.value.playheadTick + Tick.fromSeconds(2.5)
            )
            seq.copy(captions = (seq.captions + cap).sortedBy { it.startTick })
        }
    }

    private fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val proj = _state.value.project ?: return@launch
            val probed = uris.map { prober.probeUri(it) }
            var vCursor = proj.sequence.videoClips.maxOfOrNull { it.endTick } ?: Tick.ZERO
            var aCursor = proj.sequence.audioClips.maxOfOrNull { it.endTick } ?: Tick.ZERO
            val newV = mutableListOf<MediaClip>()
            val newA = mutableListOf<MediaClip>()

            for (src in probed) {
                val dur = src.durationTick.coerceAtLeast(Tick.fromSeconds(1.0))
                if (src.kind == MediaKind.AUDIO) {
                    newA += MediaClip(
                        id = UUID.randomUUID().toString(),
                        sourceId = src.id,
                        label = src.displayName,
                        trackType = TrackType.AUDIO,
                        startTick = aCursor,
                        durationTick = dur,
                        accentHex = src.accentHex
                    )
                    aCursor += dur
                } else {
                    newV += MediaClip(
                        id = UUID.randomUUID().toString(),
                        sourceId = src.id,
                        label = src.displayName,
                        trackType = TrackType.VIDEO,
                        startTick = vCursor,
                        durationTick = dur,
                        accentHex = src.accentHex
                    )
                    vCursor += dur
                }
            }
            val updated = proj.copy(
                sources = proj.sources + probed,
                sequence = proj.sequence.copy(
                    videoClips = proj.sequence.videoClips + newV,
                    audioClips = proj.sequence.audioClips + newA
                )
            )
            commitProject("Import ${probed.size} clip(s)", updated, nextSelectedId = newV.lastOrNull()?.id)
            syncPlayerToPlayhead(forceSeek = true)
        }
    }

    private fun relinkSource(sourceId: String, newUri: Uri) {
        viewModelScope.launch {
            val proj = _state.value.project ?: return@launch
            val probed = prober.probeUri(newUri).copy(id = sourceId)
            val updated = proj.copy(sources = proj.sources.map { if (it.id == sourceId) probed else it })
            val remainingMissing = _state.value.missingSourceIds - sourceId
            _state.value = _state.value.copy(
                missingSourceIds = remainingMissing,
                activeSheet = if (remainingMissing.isEmpty()) null else EditorSheetType.RELINK_MEDIA
            )
            commitProject("Relink Media", updated)
        }
    }

    private fun toggleVoiceover() {
        if (_state.value.isRecordingVoiceover) {
            val uri = voiceoverRecorder.stopRecording()
            _state.value = _state.value.copy(isRecordingVoiceover = false)
            if (uri != null) {
                viewModelScope.launch {
                    val proj = _state.value.project ?: return@launch
                    val src = prober.probeUri(uri)
                    val voClip = MediaClip(
                        id = UUID.randomUUID().toString(),
                        sourceId = src.id,
                        label = "Voiceover",
                        trackType = TrackType.VOICEOVER,
                        startTick = _state.value.playheadTick,
                        durationTick = src.durationTick.coerceAtLeast(Tick.fromSeconds(1.0)),
                        accentHex = 0xFFDB2777
                    )
                    commitProject(
                        "Add Voiceover",
                        proj.copy(
                            sources = proj.sources + src,
                            sequence = proj.sequence.copy(voiceoverClips = proj.sequence.voiceoverClips + voClip)
                        )
                    )
                }
            }
        } else {
            val started = voiceoverRecorder.startRecording()
            _state.value = _state.value.copy(
                isRecordingVoiceover = started,
                snackbarMessage = if (started) "Recording voiceover… tap mic to stop" else "Could not start microphone"
            )
        }
    }

    private fun commitProject(
        label: String,
        nextProject: Project,
        nextSelectedId: String? = _state.value.selectedClipId,
        showUndoSnackbar: Boolean = false,
        snapPulse: Boolean = false
    ) {
        _state.value.project?.let { history.record(label, it) }
        _state.value = _state.value.copy(
            project = nextProject,
            selectedClipId = nextSelectedId,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            snackbarMessage = if (showUndoSnackbar) label else _state.value.snackbarMessage,
            snackbarHasUndo = showUndoSnackbar,
            snapPulseCounter = if (snapPulse) _state.value.snapPulseCounter + 1 else _state.value.snapPulseCounter
        )
        scheduleAutosave(nextProject)
    }

    private fun performUndo() {
        val current = _state.value.project ?: return
        val (label, restored) = history.undo(current) ?: return
        _state.value = _state.value.copy(
            project = restored,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            snackbarMessage = "Undid $label",
            snackbarHasUndo = false
        )
        scheduleAutosave(restored)
    }

    private fun performRedo() {
        val current = _state.value.project ?: return
        val (label, restored) = history.redo(current) ?: return
        _state.value = _state.value.copy(
            project = restored,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            snackbarMessage = "Redid $label",
            snackbarHasUndo = false
        )
        scheduleAutosave(restored)
    }

    private fun scheduleAutosave(project: Project) {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(400L)
            projectRepo.saveProject(project)
        }
    }

    override fun onCleared() {
        super.onCleared()
        saveNow()
        exoPlayer.release()
    }
}
