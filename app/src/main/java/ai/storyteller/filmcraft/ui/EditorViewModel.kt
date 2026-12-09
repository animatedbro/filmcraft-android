package ai.storyteller.filmcraft.ui

import ai.storyteller.filmcraft.engine.EditEngine
import ai.storyteller.filmcraft.engine.FrameRate
import ai.storyteller.filmcraft.engine.HistorySnapshot
import ai.storyteller.filmcraft.engine.Tick
import ai.storyteller.filmcraft.media.ExportState
import ai.storyteller.filmcraft.media.MediaProber
import ai.storyteller.filmcraft.media.ProjectRepository
import ai.storyteller.filmcraft.media.VideoExporter
import ai.storyteller.filmcraft.model.*
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class EditorToolTab(val label: String) {
    EDIT("Edit"),
    COLOR("Color"),
    EFFECTS("Effects"),
    AUDIO("Audio"),
    TEXT("Text"),
    MEDIA("Bins")
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(application)
    val prober = MediaProber(application)
    private val exporter = VideoExporter(application)

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(application).build()

    private val engine = EditEngine(EditEngine.createDemoProject())

    private val _projects = MutableStateFlow<List<FilmCraftProject>>(emptyList())
    val projects: StateFlow<List<FilmCraftProject>> = _projects.asStateFlow()

    private val _project = MutableStateFlow(engine.current)
    val project: StateFlow<FilmCraftProject> = _project.asStateFlow()

    private val _playheadTick = MutableStateFlow(Tick.ZERO)
    val playheadTick: StateFlow<Tick> = _playheadTick.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _shuttleSpeed = MutableStateFlow(1f)
    val shuttleSpeed: StateFlow<Float> = _shuttleSpeed.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>("clip-v1-1")
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _activeToolTab = MutableStateFlow<EditorToolTab?>(null)
    val activeToolTab: StateFlow<EditorToolTab?> = _activeToolTab.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _showSafeGuides = MutableStateFlow(false)
    val showSafeGuides: StateFlow<Boolean> = _showSafeGuides.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val exportState: StateFlow<ExportState> = exporter.state

    private var playbackJob: Job? = null
    private var saveJob: Job? = null
    private var loadedMediaUri: String? = null

    init {
        refreshProjects()
    }

    fun refreshProjects() {
        viewModelScope.launch {
            val list = repository.listProjects()
            _projects.value = list
            if (list.isNotEmpty() && _project.value.id == "demo-apollo-11") {
                openProject(list.first())
            }
        }
    }

    fun openProject(proj: FilmCraftProject) {
        pause()
        engine.loadProject(proj)
        _project.value = proj
        _playheadTick.value = Tick.ZERO
        _selectedClipId.value = proj.activeSequence.videoClips.firstOrNull()?.id
        syncHistoryFlags()
        syncPlayerToPlayhead(forceSeek = true)
    }

    fun createNewProject(name: String, aspectRatio: AspectRatioPreset): FilmCraftProject {
        val created = EditEngine.createBlankProject(name.ifBlank { "Untitled Cut" }, aspectRatio)
        viewModelScope.launch {
            repository.saveProject(created)
            _projects.value = repository.listProjects()
        }
        openProject(created)
        return created
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            _projects.value = repository.listProjects()
        }
    }

    fun importMediaUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val probed = uris.map { prober.probeUri(it) }
            val updated = engine.addMediaAssets(probed, appendToTimeline = true)
            applyProjectUpdate(updated)
            _selectedClipId.value = updated.activeSequence.videoClips.lastOrNull()?.id
            syncPlayerToPlayhead(forceSeek = true)
            showToast("Imported ${probed.size} clip(s)")
        }
    }

    fun placeAssetOnTimeline(asset: MediaAsset, trackType: TrackType) {
        applyProjectUpdate(engine.appendAssetToTrack(asset, trackType))
        showToast("Placed ${asset.displayName}")
    }

    fun selectClip(clipId: String?) {
        _selectedClipId.value = clipId
    }

    fun setToolTab(tab: EditorToolTab?) {
        _activeToolTab.value = if (_activeToolTab.value == tab) null else tab
    }

    fun toggleSafeGuides() {
        _showSafeGuides.value = !_showSafeGuides.value
    }

    fun togglePlayPause() {
        if (_isPlaying.value) pause() else play(1f)
    }

    fun play(speed: Float = 1f) {
        _shuttleSpeed.value = speed
        val total = _project.value.activeSequence.totalDurationTick()
        if (total <= Tick.ZERO) return
        if (_playheadTick.value >= total && speed > 0f) {
            _playheadTick.value = Tick.ZERO
        }
        _isPlaying.value = true
        syncPlayerToPlayhead(forceSeek = true)
        if (loadedMediaUri != null) {
            exoPlayer.setPlaybackSpeed(kotlin.math.abs(speed).coerceIn(0.25f, 4f))
            exoPlayer.playWhenReady = speed > 0f
        }

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var lastNs = System.nanoTime()
            while (isActive && _isPlaying.value) {
                delay(16L) // ~60fps smooth UI playhead
                val nowNs = System.nanoTime()
                val dtSec = ((nowNs - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                lastNs = nowNs

                val next = _playheadTick.value + Tick.fromSeconds(dtSec * _shuttleSpeed.value)
                val maxTick = _project.value.activeSequence.totalDurationTick()
                if (next >= maxTick) {
                    _playheadTick.value = maxTick
                    pause()
                } else if (next <= Tick.ZERO) {
                    _playheadTick.value = Tick.ZERO
                    pause()
                } else {
                    _playheadTick.value = next
                    syncPlayerToPlayhead(forceSeek = false)
                }
            }
        }
    }

    fun pause() {
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        exoPlayer.playWhenReady = false
    }

    fun seekTo(tick: Tick) {
        val maxTick = _project.value.activeSequence.totalDurationTick()
        _playheadTick.value = tick.coerceIn(Tick.ZERO, maxTick.coerceAtLeast(Tick.ZERO))
        syncPlayerToPlayhead(forceSeek = true)
    }

    fun stepFrames(frames: Int) {
        pause()
        val frameDur = _project.value.activeSequence.frameRate.frameDuration()
        val delta = Tick(frameDur.value * frames)
        seekTo(_playheadTick.value + delta)
    }

    private fun syncPlayerToPlayhead(forceSeek: Boolean) {
        val seq = _project.value.activeSequence
        val tick = _playheadTick.value
        val activeClip = seq.videoClips.firstOrNull { tick >= it.startTick && tick < it.endTick }
        val asset = activeClip?.let { c -> _project.value.mediaPool.find { it.id == c.mediaAssetId } }

        if (asset == null || asset.isDemoAsset || asset.kind == MediaKind.IMAGE) {
            if (loadedMediaUri != null) {
                loadedMediaUri = null
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            return
        }

        if (loadedMediaUri != asset.uriString) {
            loadedMediaUri = asset.uriString
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(asset.uriString)))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = _isPlaying.value && _shuttleSpeed.value > 0f
            val sourceMs = (activeClip.sourceInTick + Tick(((tick - activeClip.startTick).value * activeClip.speed).toLong())).toMillis()
            exoPlayer.seekTo(sourceMs.coerceAtLeast(0L))
        } else if (forceSeek) {
            val sourceMs = (activeClip.sourceInTick + Tick(((tick - activeClip.startTick).value * activeClip.speed).toLong())).toMillis()
            exoPlayer.seekTo(sourceMs.coerceAtLeast(0L))
        }

        val vol = if (activeClip.audio.muted) 0f else {
            kotlin.math.exp(activeClip.audio.volumeDb / 8.6858896f).coerceIn(0f, 1.5f)
        }
        exoPlayer.volume = vol.coerceIn(0f, 1f)
    }

    // --- Edit Commands ---
    fun splitSelectedAtPlayhead() {
        val targetId = _selectedClipId.value ?: findClipAtPlayhead()?.id ?: return
        val next = engine.splitClipAt(targetId, _playheadTick.value)
        if (next != null) {
            applyProjectUpdate(next)
            showToast("Split clip at ${ai.storyteller.filmcraft.engine.Timecode.format(_playheadTick.value, next.activeSequence.frameRate)}")
        } else {
            showToast("Move playhead inside a clip to split")
        }
    }

    fun rippleDeleteSelected() {
        val id = _selectedClipId.value ?: return
        engine.rippleDeleteClip(id)?.let {
            _selectedClipId.value = it.activeSequence.videoClips.firstOrNull()?.id
            applyProjectUpdate(it)
            showToast("Ripple deleted clip")
        }
    }

    fun duplicateSelected() {
        val id = _selectedClipId.value ?: return
        engine.duplicateClip(id)?.let {
            applyProjectUpdate(it)
            showToast("Duplicated clip")
        }
    }

    fun trimClip(clipId: String, newStart: Tick, newDuration: Tick) {
        engine.trimClip(clipId, newStart, newDuration)?.let { applyProjectUpdate(it) }
    }

    fun setSelectedSpeed(speed: Float) {
        val id = _selectedClipId.value ?: return
        engine.setClipSpeed(id, speed)?.let { applyProjectUpdate(it) }
    }

    fun updateSelectedColorGrade(grade: ColorGrade) {
        val id = _selectedClipId.value ?: return
        engine.updateColorGrade(id, grade)?.let { applyProjectUpdate(it) }
    }

    fun updateSelectedTransform(transform: MotionTransform) {
        val id = _selectedClipId.value ?: return
        engine.updateTransform(id, transform)?.let { applyProjectUpdate(it) }
    }

    fun updateSelectedAudio(audio: AudioSettings) {
        val id = _selectedClipId.value ?: return
        engine.updateAudio(id, audio)?.let { applyProjectUpdate(it) }
    }

    fun setSelectedTransitionIn(spec: TransitionSpec) {
        val id = _selectedClipId.value ?: return
        engine.setTransitionIn(id, spec)?.let { applyProjectUpdate(it) }
    }

    fun setAspectRatio(preset: AspectRatioPreset) {
        applyProjectUpdate(engine.setAspectRatio(preset))
    }

    fun setFrameRate(fps: FrameRate) {
        applyProjectUpdate(engine.setFrameRate(fps))
    }

    fun addTitle(text: String, fontStyle: TitleFontStyle) {
        if (text.isBlank()) return
        applyProjectUpdate(engine.addTitleOverlay(text.trim(), _playheadTick.value, fontStyle))
        showToast("Added title overlay")
    }

    fun deleteTitle(id: String) {
        applyProjectUpdate(engine.deleteTitleOverlay(id))
    }

    fun addCaption(text: String) {
        if (text.isBlank()) return
        applyProjectUpdate(engine.addCaption(text.trim(), _playheadTick.value))
        showToast("Added caption")
    }

    fun deleteCaption(id: String) {
        applyProjectUpdate(engine.deleteCaption(id))
    }

    fun addMarkerAtPlayhead(label: String = "Marker") {
        applyProjectUpdate(engine.addMarker(label, _playheadTick.value))
        showToast("Marker added")
    }

    fun exportSrtText(): String = engine.exportSrt()

    fun undo() {
        engine.undo()?.let {
            applyProjectUpdate(it, scheduleSave = true)
            showToast("Undo")
        }
    }

    fun redo() {
        engine.redo()?.let {
            applyProjectUpdate(it, scheduleSave = true)
            showToast("Redo")
        }
    }

    fun historyList(): List<HistorySnapshot> = engine.historyList()

    fun startExport(outputName: String) {
        pause()
        val uriMap = _project.value.mediaPool.associate { it.id to it.uriString }
        exporter.startExport(_project.value.activeSequence, uriMap, outputName)
    }

    fun cancelExport() = exporter.cancel()
    fun resetExport() = exporter.resetState()

    fun selectedClip(): TimelineClip? {
        val id = _selectedClipId.value ?: return findClipAtPlayhead()
        return _project.value.activeSequence.findClip(id) ?: findClipAtPlayhead()
    }

    private fun findClipAtPlayhead(): TimelineClip? {
        val tick = _playheadTick.value
        return _project.value.activeSequence.videoClips.firstOrNull { tick >= it.startTick && tick < it.endTick }
    }

    private fun applyProjectUpdate(updated: FilmCraftProject, scheduleSave: Boolean = true) {
        _project.value = updated
        syncHistoryFlags()
        if (scheduleSave) {
            saveJob?.cancel()
            saveJob = viewModelScope.launch {
                delay(350L)
                repository.saveProject(updated)
                _projects.value = repository.listProjects()
            }
        }
    }

    private fun syncHistoryFlags() {
        _canUndo.value = engine.canUndo
        _canRedo.value = engine.canRedo
    }

    private fun showToast(msg: String) {
        _statusBanner.value = msg
        viewModelScope.launch {
            delay(2000L)
            if (_statusBanner.value == msg) _statusBanner.value = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        exoPlayer.release()
    }
}
