package ai.storyteller.filmcraft.core.model

import java.util.UUID

/**
 * Pure Edit-Decision-List (EDL) operations with magnetic snapping, ripple editing,
 * and bounded undo/redo history (Command Pattern).
 */
data class UndoEntry(
    val label: String,
    val project: Project
)

class EdlHistoryManager(private val maxSteps: Int = 100) {
    private val undoStack = ArrayDeque<UndoEntry>()
    private val redoStack = ArrayDeque<UndoEntry>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(label: String, previousProject: Project) {
        undoStack.addLast(UndoEntry(label, previousProject))
        if (undoStack.size > maxSteps) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo(current: Project): Pair<String, Project>? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(UndoEntry(prev.label, current))
        return prev.label to prev.project
    }

    fun redo(current: Project): Pair<String, Project>? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(UndoEntry(next.label, current))
        return next.label to next.project
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}

object EdlOperations {
    private val MIN_CLIP_DURATION = Tick.fromMillis(250)

    fun splitAt(sequence: Sequence, clipId: String, playhead: Tick): Sequence? {
        val clip = sequence.findClip(clipId) ?: return null
        if (playhead <= clip.startTick + MIN_CLIP_DURATION || playhead >= clip.endTick - MIN_CLIP_DURATION) {
            return null
        }

        val leftDur = playhead - clip.startTick
        val rightDur = clip.durationTick - leftDur
        val sourceDelta = Tick((leftDur.value * clip.speed).toLong())
        val splitSource = clip.sourceInTick + sourceDelta

        val left = clip.copy(
            durationTick = leftDur,
            sourceOutTick = splitSource
        )
        val right = clip.copy(
            id = UUID.randomUUID().toString(),
            startTick = playhead,
            durationTick = rightDur,
            sourceInTick = splitSource,
            transitionIn = TransitionSpec()
        )

        return replaceTrack(sequence, clip.trackType) { list ->
            list.flatMap { if (it.id == clipId) listOf(left, right) else listOf(it) }
                .sortedBy { it.startTick }
        }
    }

    fun trimClip(
        sequence: Sequence,
        clipId: String,
        newStart: Tick,
        newDuration: Tick
    ): Sequence? {
        val clip = sequence.findClip(clipId) ?: return null
        val clampedStart = newStart.coerceAtLeast(Tick.ZERO)
        val clampedDur = newDuration.coerceAtLeast(MIN_CLIP_DURATION)
        val startDelta = clampedStart - clip.startTick
        val newSrcIn = (clip.sourceInTick + Tick((startDelta.value * clip.speed).toLong())).coerceAtLeast(Tick.ZERO)
        val newSrcOut = newSrcIn + Tick((clampedDur.value * clip.speed).toLong())

        val updated = clip.copy(
            startTick = clampedStart,
            durationTick = clampedDur,
            sourceInTick = newSrcIn,
            sourceOutTick = newSrcOut
        )
        return replaceTrack(sequence, clip.trackType) { list ->
            list.map { if (it.id == clipId) updated else it }.sortedBy { it.startTick }
        }
    }

    fun deleteClip(sequence: Sequence, clipId: String, ripple: Boolean): Sequence? {
        val clip = sequence.findClip(clipId) ?: return null
        return replaceTrack(sequence, clip.trackType) { list ->
            val remaining = list.filterNot { it.id == clipId }
            if (!ripple) {
                remaining
            } else {
                remaining.map {
                    if (it.startTick > clip.startTick) {
                        it.copy(startTick = (it.startTick - clip.durationTick).coerceAtLeast(Tick.ZERO))
                    } else it
                }
            }
        }
    }

    fun duplicateClip(sequence: Sequence, clipId: String): Sequence? {
        val clip = sequence.findClip(clipId) ?: return null
        val dup = clip.copy(
            id = UUID.randomUUID().toString(),
            startTick = clip.endTick
        )
        return replaceTrack(sequence, clip.trackType) { list ->
            val shifted = list.map {
                if (it.startTick >= clip.endTick) it.copy(startTick = it.startTick + clip.durationTick) else it
            }
            (shifted + dup).sortedBy { it.startTick }
        }
    }

    fun reorderClip(sequence: Sequence, clipId: String, targetIndex: Int): Sequence? {
        val clip = sequence.findClip(clipId) ?: return null
        val list = trackList(sequence, clip.trackType).sortedBy { it.startTick }
        val fromIndex = list.indexOfFirst { it.id == clipId }
        if (fromIndex < 0) return null
        val boundedTarget = targetIndex.coerceIn(0, list.lastIndex)
        if (fromIndex == boundedTarget) return null

        val mutable = list.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(boundedTarget, moved)

        var cursor = Tick.ZERO
        val repacked = mutable.map { item ->
            val updated = item.copy(startTick = cursor)
            cursor += item.durationTick
            updated
        }
        return replaceTrack(sequence, clip.trackType) { repacked }
    }

    fun setClipSpeed(sequence: Sequence, clipId: String, speed: Float): Sequence? {
        val clip = sequence.findClip(clipId) ?: return null
        val clamped = speed.coerceIn(0.25f, 4.0f)
        val sourceSpan = (clip.sourceOutTick - clip.sourceInTick).coerceAtLeast(MIN_CLIP_DURATION)
        val newDur = Tick((sourceSpan.value / clamped).toLong()).coerceAtLeast(MIN_CLIP_DURATION)
        val updated = clip.copy(speed = clamped, durationTick = newDur)
        return replaceTrack(sequence, clip.trackType) { list ->
            list.map { if (it.id == clipId) updated else it }
        }
    }

    fun createFreezeFrame(sequence: Sequence, clipId: String, playhead: Tick): Sequence? {
        val clip = sequence.findClip(clipId) ?: return null
        val freezeDur = Tick.fromSeconds(3.0)
        val sourceAtPlayhead = (clip.sourceInTick + Tick(((playhead - clip.startTick).coerceAtLeast(Tick.ZERO).value * clip.speed).toLong()))
        val freezeClip = clip.copy(
            id = UUID.randomUUID().toString(),
            label = "${clip.label} (Freeze)",
            startTick = clip.endTick,
            durationTick = freezeDur,
            sourceInTick = sourceAtPlayhead,
            sourceOutTick = sourceAtPlayhead + Tick.fromMillis(100),
            isFreezeFrame = true,
            audio = clip.audio.copy(muted = true)
        )
        return replaceTrack(sequence, clip.trackType) { list ->
            val shifted = list.map {
                if (it.startTick >= clip.endTick) it.copy(startTick = it.startTick + freezeDur) else it
            }
            (shifted + freezeClip).sortedBy { it.startTick }
        }
    }

    fun detachAudio(sequence: Sequence, clipId: String): Sequence? {
        val clip = sequence.findClip(clipId) ?: return null
        if (clip.trackType != TrackType.VIDEO && clip.trackType != TrackType.OVERLAY) return null
        val audioClip = clip.copy(
            id = UUID.randomUUID().toString(),
            label = "${clip.label} (Audio)",
            trackType = TrackType.AUDIO,
            accentHex = 0xFF0D9488
        )
        val mutedVideo = clip.copy(audio = clip.audio.copy(muted = true))
        val withMuted = replaceTrack(sequence, clip.trackType) { list ->
            list.map { if (it.id == clipId) mutedVideo else it }
        }
        return withMuted.copy(audioClips = (withMuted.audioClips + audioClip).sortedBy { it.startTick })
    }

    /**
     * Magnetic snap to playhead, clip edges, and markers within threshold.
     */
    fun snapTick(
        candidate: Tick,
        sequence: Sequence,
        playhead: Tick,
        threshold: Tick = Tick.fromMillis(140)
    ): Pair<Tick, Boolean> {
        val targets = buildList {
            add(Tick.ZERO)
            add(playhead)
            sequence.markers.forEach { add(it.tick) }
            sequence.allClips().forEach {
                add(it.startTick)
                add(it.endTick)
            }
        }
        var best = candidate
        var bestDist = threshold.value + 1L
        var snapped = false
        for (target in targets) {
            val dist = kotlin.math.abs(candidate.value - target.value)
            if (dist <= threshold.value && dist < bestDist) {
                best = target
                bestDist = dist
                snapped = true
            }
        }
        return best to snapped
    }

    fun exportSrt(captions: List<CaptionSegment>): String {
        if (captions.isEmpty()) return ""
        return captions.sortedBy { it.startTick }.mapIndexed { index, seg ->
            "${index + 1}\n${Timecode.formatSrtTime(seg.startTick)} --> ${Timecode.formatSrtTime(seg.endTick)}\n${seg.text}\n"
        }.joinToString("\n")
    }

    private fun trackList(seq: Sequence, trackType: TrackType): List<MediaClip> = when (trackType) {
        TrackType.VIDEO -> seq.videoClips
        TrackType.OVERLAY -> seq.overlayClips
        TrackType.AUDIO -> seq.audioClips
        TrackType.VOICEOVER -> seq.voiceoverClips
    }

    fun replaceTrack(
        seq: Sequence,
        trackType: TrackType,
        transform: (List<MediaClip>) -> List<MediaClip>
    ): Sequence = when (trackType) {
        TrackType.VIDEO -> seq.copy(videoClips = transform(seq.videoClips))
        TrackType.OVERLAY -> seq.copy(overlayClips = transform(seq.overlayClips))
        TrackType.AUDIO -> seq.copy(audioClips = transform(seq.audioClips))
        TrackType.VOICEOVER -> seq.copy(voiceoverClips = transform(seq.voiceoverClips))
    }
}
