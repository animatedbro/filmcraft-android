package ai.storyteller.filmcraft.engine

import ai.storyteller.filmcraft.model.*
import java.util.UUID

data class HistorySnapshot(
    val id: String = UUID.randomUUID().toString(),
    val actionLabel: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val project: FilmCraftProject
)

/**
 * Pure copy-on-write edit engine modeled after FilmCraft's headless L2/L4 engine.
 * Every mutation returns a new FilmCraftProject and records an immutable undo snapshot.
 */
class EditEngine(initialProject: FilmCraftProject) {
    private val undoStack = ArrayDeque<HistorySnapshot>()
    private val redoStack = ArrayDeque<HistorySnapshot>()

    var current: FilmCraftProject = initialProject
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun historyList(): List<HistorySnapshot> = undoStack.toList().reversed()

    private fun commit(actionLabel: String, nextProject: FilmCraftProject): FilmCraftProject {
        undoStack.addLast(HistorySnapshot(actionLabel = actionLabel, project = current))
        if (undoStack.size > 60) {
            undoStack.removeFirst()
        }
        redoStack.clear()
        current = nextProject.copy(updatedAtMs = System.currentTimeMillis())
        return current
    }

    fun undo(): FilmCraftProject? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(HistorySnapshot(actionLabel = prev.actionLabel, project = current))
        current = prev.project
        return current
    }

    fun redo(): FilmCraftProject? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(HistorySnapshot(actionLabel = next.actionLabel, project = current))
        current = next.project
        return current
    }

    fun loadProject(project: FilmCraftProject) {
        undoStack.clear()
        redoStack.clear()
        current = project
    }

    fun setAspectRatio(preset: AspectRatioPreset): FilmCraftProject {
        val seq = current.activeSequence.copy(aspectRatio = preset)
        return commit("Aspect ${preset.label}", current.copy(activeSequence = seq))
    }

    fun setFrameRate(frameRate: FrameRate): FilmCraftProject {
        val seq = current.activeSequence.copy(frameRate = frameRate)
        return commit("FPS ${frameRate.label}", current.copy(activeSequence = seq))
    }

    fun addMediaAssets(assets: List<MediaAsset>, appendToTimeline: Boolean = true): FilmCraftProject {
        val existingIds = current.mediaPool.map { it.id }.toSet()
        val newAssets = assets.filterNot { it.id in existingIds }
        var seq = current.activeSequence

        if (appendToTimeline) {
            var v1Cursor = seq.videoClips.maxOfOrNull { it.endTick } ?: Tick.ZERO
            var a1Cursor = seq.audioClips.maxOfOrNull { it.endTick } ?: Tick.ZERO
            val addedVideo = mutableListOf<TimelineClip>()
            val addedAudio = mutableListOf<TimelineClip>()

            for (asset in newAssets) {
                when (asset.kind) {
                    MediaKind.VIDEO, MediaKind.IMAGE -> {
                        val dur = if (asset.durationTick > Tick.ZERO) asset.durationTick else Tick.fromSeconds(4.0)
                        addedVideo += TimelineClip(
                            id = UUID.randomUUID().toString(),
                            mediaAssetId = asset.id,
                            label = asset.displayName,
                            trackType = TrackType.VIDEO,
                            startTick = v1Cursor,
                            durationTick = dur,
                            sourceInTick = Tick.ZERO,
                            sourceOutTick = dur,
                            accentHex = asset.accentHex
                        )
                        v1Cursor += dur
                    }
                    MediaKind.AUDIO -> {
                        val dur = if (asset.durationTick > Tick.ZERO) asset.durationTick else Tick.fromSeconds(10.0)
                        addedAudio += TimelineClip(
                            id = UUID.randomUUID().toString(),
                            mediaAssetId = asset.id,
                            label = asset.displayName,
                            trackType = TrackType.AUDIO,
                            startTick = a1Cursor,
                            durationTick = dur,
                            sourceInTick = Tick.ZERO,
                            sourceOutTick = dur,
                            accentHex = 0xFF0D9488
                        )
                        a1Cursor += dur
                    }
                }
            }
            seq = seq.copy(
                videoClips = seq.videoClips + addedVideo,
                audioClips = seq.audioClips + addedAudio
            )
        }

        return commit(
            "Import ${newAssets.size} clip(s)",
            current.copy(mediaPool = current.mediaPool + newAssets, activeSequence = seq)
        )
    }

    fun appendAssetToTrack(asset: MediaAsset, trackType: TrackType): FilmCraftProject {
        val seq = current.activeSequence
        val targetList = when (trackType) {
            TrackType.VIDEO -> seq.videoClips
            TrackType.OVERLAY -> seq.overlayClips
            TrackType.AUDIO -> seq.audioClips
        }
        val cursor = targetList.maxOfOrNull { it.endTick } ?: Tick.ZERO
        val dur = if (asset.durationTick > Tick.ZERO) asset.durationTick else Tick.fromSeconds(4.0)
        val clip = TimelineClip(
            id = UUID.randomUUID().toString(),
            mediaAssetId = asset.id,
            label = asset.displayName,
            trackType = trackType,
            startTick = cursor,
            durationTick = dur,
            sourceInTick = Tick.ZERO,
            sourceOutTick = dur,
            accentHex = if (trackType == TrackType.AUDIO) 0xFF0D9488 else asset.accentHex
        )
        val updatedSeq = when (trackType) {
            TrackType.VIDEO -> seq.copy(videoClips = seq.videoClips + clip)
            TrackType.OVERLAY -> seq.copy(overlayClips = seq.overlayClips + clip)
            TrackType.AUDIO -> seq.copy(audioClips = seq.audioClips + clip)
        }
        return commit("Place ${asset.displayName}", current.copy(activeSequence = updatedSeq))
    }

    /**
     * Razor / Split clip at playhead tick.
     */
    fun splitClipAt(clipId: String, playheadTick: Tick): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val minSlice = Tick.fromMillis(200)
        if (playheadTick <= clip.startTick + minSlice || playheadTick >= clip.endTick - minSlice) {
            return null
        }

        val leftDur = playheadTick - clip.startTick
        val rightDur = clip.durationTick - leftDur
        val sourceDelta = Tick((leftDur.value * clip.speed).toLong())
        val splitSourceTick = clip.sourceInTick + sourceDelta

        val leftClip = clip.copy(
            durationTick = leftDur,
            sourceOutTick = splitSourceTick,
            transitionOut = TransitionSpec()
        )
        val rightClip = clip.copy(
            id = UUID.randomUUID().toString(),
            startTick = playheadTick,
            durationTick = rightDur,
            sourceInTick = splitSourceTick,
            transitionIn = TransitionSpec()
        )

        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.flatMap { if (it.id == clipId) listOf(leftClip, rightClip) else listOf(it) }
                .sortedBy { it.startTick }
        }
        return commit("Split ${clip.label}", current.copy(activeSequence = updatedSeq))
    }

    /**
     * Trim In or Out edge while keeping exact source offsets.
     */
    fun trimClip(clipId: String, newStartTick: Tick, newDurationTick: Tick): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val minDur = Tick.fromMillis(250)
        val clampedDur = newDurationTick.coerceAtLeast(minDur)
        val clampedStart = newStartTick.coerceAtLeast(Tick.ZERO)
        val startDelta = clampedStart - clip.startTick
        val newSourceIn = (clip.sourceInTick + Tick((startDelta.value * clip.speed).toLong())).coerceAtLeast(Tick.ZERO)
        val newSourceOut = newSourceIn + Tick((clampedDur.value * clip.speed).toLong())

        val updated = clip.copy(
            startTick = clampedStart,
            durationTick = clampedDur,
            sourceInTick = newSourceIn,
            sourceOutTick = newSourceOut
        )
        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.map { if (it.id == clipId) updated else it }.sortedBy { it.startTick }
        }
        return commit("Trim ${clip.label}", current.copy(activeSequence = updatedSeq))
    }

    fun rippleDeleteClip(clipId: String): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val removedDur = clip.durationTick
        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.filterNot { it.id == clipId }.map {
                if (it.startTick > clip.startTick) {
                    it.copy(startTick = (it.startTick - removedDur).coerceAtLeast(Tick.ZERO))
                } else it
            }
        }
        return commit("Ripple Delete ${clip.label}", current.copy(activeSequence = updatedSeq))
    }

    fun duplicateClip(clipId: String): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val copyClip = clip.copy(
            id = UUID.randomUUID().toString(),
            startTick = clip.endTick
        )
        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.map {
                if (it.startTick >= clip.endTick) it.copy(startTick = it.startTick + clip.durationTick) else it
            } + copyClip
        }.let { s ->
            replaceClipList(s, clip.trackType) { it.sortedBy { c -> c.startTick } }
        }
        return commit("Duplicate ${clip.label}", current.copy(activeSequence = updatedSeq))
    }

    fun setClipSpeed(clipId: String, speed: Float): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val clampedSpeed = speed.coerceIn(0.25f, 4.0f)
        val sourceSpan = (clip.sourceOutTick - clip.sourceInTick).coerceAtLeast(Tick.fromMillis(250))
        val newDur = Tick((sourceSpan.value / clampedSpeed).toLong()).coerceAtLeast(Tick.fromMillis(250))
        val updated = clip.copy(speed = clampedSpeed, durationTick = newDur)
        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.map { if (it.id == clipId) updated else it }
        }
        return commit("Speed ${clampedSpeed}x", current.copy(activeSequence = updatedSeq))
    }

    fun updateColorGrade(clipId: String, grade: ColorGrade): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.map { if (it.id == clipId) it.copy(colorGrade = grade) else it }
        }
        return commit("Color Grade", current.copy(activeSequence = updatedSeq))
    }

    fun updateTransform(clipId: String, transform: MotionTransform): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.map { if (it.id == clipId) it.copy(transform = transform) else it }
        }
        return commit("Motion Transform", current.copy(activeSequence = updatedSeq))
    }

    fun updateAudio(clipId: String, audio: AudioSettings): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.map { if (it.id == clipId) it.copy(audio = audio) else it }
        }
        return commit("Audio Mix", current.copy(activeSequence = updatedSeq))
    }

    fun setTransitionIn(clipId: String, transition: TransitionSpec): FilmCraftProject? {
        val seq = current.activeSequence
        val clip = seq.findClip(clipId) ?: return null
        val updatedSeq = replaceClipList(seq, clip.trackType) { list ->
            list.map { if (it.id == clipId) it.copy(transitionIn = transition) else it }
        }
        return commit("Transition ${transition.type.label}", current.copy(activeSequence = updatedSeq))
    }

    fun addTitleOverlay(text: String, startTick: Tick, fontStyle: TitleFontStyle): FilmCraftProject {
        val title = TitleOverlay(
            id = UUID.randomUUID().toString(),
            text = text,
            fontStyle = fontStyle,
            startTick = startTick,
            durationTick = Tick.fromSeconds(3.0)
        )
        val seq = current.activeSequence.copy(titles = current.activeSequence.titles + title)
        return commit("Add Title", current.copy(activeSequence = seq))
    }

    fun updateTitleOverlay(title: TitleOverlay): FilmCraftProject {
        val seq = current.activeSequence.copy(
            titles = current.activeSequence.titles.map { if (it.id == title.id) title else it }
        )
        return commit("Edit Title", current.copy(activeSequence = seq))
    }

    fun deleteTitleOverlay(titleId: String): FilmCraftProject {
        val seq = current.activeSequence.copy(
            titles = current.activeSequence.titles.filterNot { it.id == titleId }
        )
        return commit("Delete Title", current.copy(activeSequence = seq))
    }

    fun addCaption(text: String, startTick: Tick, durationSec: Double = 2.5): FilmCraftProject {
        val cap = CaptionItem(
            id = UUID.randomUUID().toString(),
            text = text,
            startTick = startTick,
            endTick = startTick + Tick.fromSeconds(durationSec)
        )
        val seq = current.activeSequence.copy(
            captions = (current.activeSequence.captions + cap).sortedBy { it.startTick }
        )
        return commit("Add Caption", current.copy(activeSequence = seq))
    }

    fun deleteCaption(captionId: String): FilmCraftProject {
        val seq = current.activeSequence.copy(
            captions = current.activeSequence.captions.filterNot { it.id == captionId }
        )
        return commit("Delete Caption", current.copy(activeSequence = seq))
    }

    fun addMarker(label: String, tick: Tick, colorHex: Long = 0xFFF59E0B): FilmCraftProject {
        val marker = TimelineMarker(
            id = UUID.randomUUID().toString(),
            label = label,
            tick = tick,
            colorHex = colorHex
        )
        val seq = current.activeSequence.copy(
            markers = (current.activeSequence.markers + marker).sortedBy { it.tick }
        )
        return commit("Add Marker", current.copy(activeSequence = seq))
    }

    fun exportSrt(): String {
        val captions = current.activeSequence.captions.sortedBy { it.startTick }
        if (captions.isEmpty()) return ""
        return captions.mapIndexed { index, item ->
            "${index + 1}\n${Timecode.formatSrtTime(item.startTick)} --> ${Timecode.formatSrtTime(item.endTick)}\n${item.text}\n"
        }.joinToString("\n")
    }

    private inline fun replaceClipList(
        seq: Sequence,
        trackType: TrackType,
        transform: (List<TimelineClip>) -> List<TimelineClip>
    ): Sequence = when (trackType) {
        TrackType.VIDEO -> seq.copy(videoClips = transform(seq.videoClips))
        TrackType.OVERLAY -> seq.copy(overlayClips = transform(seq.overlayClips))
        TrackType.AUDIO -> seq.copy(audioClips = transform(seq.audioClips))
    }

    companion object {
        fun createBlankProject(name: String, aspectRatio: AspectRatioPreset): FilmCraftProject {
            val now = System.currentTimeMillis()
            return FilmCraftProject(
                id = UUID.randomUUID().toString(),
                name = name,
                createdAtMs = now,
                updatedAtMs = now,
                mediaPool = emptyList(),
                activeSequence = Sequence(
                    id = UUID.randomUUID().toString(),
                    name = "$name — Cut 1",
                    frameRate = FrameRate.FPS_30,
                    aspectRatio = aspectRatio
                )
            )
        }

        fun createDemoProject(): FilmCraftProject {
            val now = System.currentTimeMillis()
            val a1 = MediaAsset(
                id = "demo-launch",
                uriString = "demo://saturn_v_launch",
                displayName = "Saturn V Launch.mp4",
                kind = MediaKind.VIDEO,
                durationTick = Tick.fromSeconds(5.0),
                isDemoAsset = true,
                accentHex = 0xFF7C3AED
            )
            val a2 = MediaAsset(
                id = "demo-orbit",
                uriString = "demo://earth_orbit_iss",
                displayName = "Earth Views ISS.mp4",
                kind = MediaKind.VIDEO,
                durationTick = Tick.fromSeconds(4.5),
                isDemoAsset = true,
                accentHex = 0xFF2563EB
            )
            val a3 = MediaAsset(
                id = "demo-score",
                uriString = "demo://tranquility_score",
                displayName = "Tranquility Score.wav",
                kind = MediaKind.AUDIO,
                durationTick = Tick.fromSeconds(9.5),
                isDemoAsset = true,
                accentHex = 0xFF0D9488
            )
            return FilmCraftProject(
                id = "demo-apollo-11",
                name = "Apollo 11 — Tranquility",
                createdAtMs = now,
                updatedAtMs = now,
                mediaPool = listOf(a1, a2, a3),
                activeSequence = Sequence(
                    id = "seq-demo",
                    name = "Main Edit",
                    frameRate = FrameRate.FPS_23_976,
                    aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
                    videoClips = listOf(
                        TimelineClip(
                            id = "clip-v1-1",
                            mediaAssetId = a1.id,
                            label = "Saturn V Launch",
                            trackType = TrackType.VIDEO,
                            startTick = Tick.ZERO,
                            durationTick = Tick.fromSeconds(5.0),
                            colorGrade = ColorGrade(creativeLook = CreativeLook.KODACHROME_64, contrast = 1.12f),
                            accentHex = 0xFF7C3AED
                        ),
                        TimelineClip(
                            id = "clip-v1-2",
                            mediaAssetId = a2.id,
                            label = "Earth Views ISS",
                            trackType = TrackType.VIDEO,
                            startTick = Tick.fromSeconds(5.0),
                            durationTick = Tick.fromSeconds(4.5),
                            transitionIn = TransitionSpec(TransitionType.CROSS_DISSOLVE, 500L),
                            colorGrade = ColorGrade(creativeLook = CreativeLook.TEAL_ORANGE, saturation = 1.15f),
                            accentHex = 0xFF2563EB
                        )
                    ),
                    audioClips = listOf(
                        TimelineClip(
                            id = "clip-a1-1",
                            mediaAssetId = a3.id,
                            label = "Tranquility Score",
                            trackType = TrackType.AUDIO,
                            startTick = Tick.ZERO,
                            durationTick = Tick.fromSeconds(9.5),
                            audio = AudioSettings(volumeDb = -3.0f, fadeInMs = 400L, fadeOutMs = 800L),
                            accentHex = 0xFF0D9488
                        )
                    ),
                    titles = listOf(
                        TitleOverlay(
                            id = "title-1",
                            text = "LAUNCH COMPLEX 39A",
                            fontStyle = TitleFontStyle.INTER,
                            fontSizeSp = 22f,
                            posX = 0.5f,
                            posY = 0.80f,
                            startTick = Tick.fromSeconds(0.5),
                            durationTick = Tick.fromSeconds(3.5)
                        )
                    ),
                    captions = listOf(
                        CaptionItem(
                            id = "cap-1",
                            text = "T-minus zero, all engines running. Liftoff!",
                            startTick = Tick.fromSeconds(0.4),
                            endTick = Tick.fromSeconds(4.2)
                        ),
                        CaptionItem(
                            id = "cap-2",
                            text = "Tower cleared. Roll program initiated.",
                            startTick = Tick.fromSeconds(5.2),
                            endTick = Tick.fromSeconds(8.8)
                        )
                    ),
                    markers = listOf(
                        TimelineMarker(id = "m-1", label = "Tower Clear", tick = Tick.fromSeconds(3.2), colorHex = 0xFFF59E0B),
                        TimelineMarker(id = "m-2", label = "Orbit Cut", tick = Tick.fromSeconds(5.0), colorHex = 0xFF8B5CF6)
                    )
                )
            )
        }
    }
}
