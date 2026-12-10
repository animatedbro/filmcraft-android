package ai.storyteller.filmcraft.core.model

import org.junit.Assert.*
import org.junit.Test

class EdlCommandsTest {
    private fun sampleSequence(): Sequence {
        val c1 = MediaClip(
            id = "c1",
            sourceId = "s1",
            label = "Clip 1",
            trackType = TrackType.VIDEO,
            startTick = Tick.ZERO,
            durationTick = Tick.fromSeconds(4.0)
        )
        val c2 = MediaClip(
            id = "c2",
            sourceId = "s2",
            label = "Clip 2",
            trackType = TrackType.VIDEO,
            startTick = Tick.fromSeconds(4.0),
            durationTick = Tick.fromSeconds(3.0)
        )
        return Sequence(
            id = "seq1",
            name = "Test Cut",
            videoClips = listOf(c1, c2),
            markers = listOf(TimelineMarker("m1", "Beat", Tick.fromSeconds(2.5)))
        )
    }

    @Test
    fun `exact tick timebase divides broadcast frame rates cleanly`() {
        listOf(24, 25, 30, 50, 60).forEach { fps ->
            assertEquals(0L, Timebase.TICKS_PER_SECOND % fps.toLong())
        }
        assertEquals("00:00:04:00", Timecode.format(Tick.fromSeconds(4.0), FrameRate.FPS_30))
    }

    @Test
    fun `splitAt divides clip and preserves total duration`() {
        val seq = sampleSequence()
        val split = EdlOperations.splitAt(seq, "c1", Tick.fromSeconds(1.5))!!
        assertEquals(3, split.videoClips.size)
        assertEquals(Tick.fromSeconds(1.5), split.videoClips[0].durationTick)
        assertEquals(Tick.fromSeconds(2.5), split.videoClips[1].durationTick)
        assertEquals(Tick.fromSeconds(7.0), split.totalDurationTick())
    }

    @Test
    fun `rippleDelete shifts downstream clips left`() {
        val seq = sampleSequence()
        val updated = EdlOperations.deleteClip(seq, "c1", ripple = true)!!
        assertEquals(1, updated.videoClips.size)
        assertEquals(Tick.ZERO, updated.videoClips[0].startTick)
    }

    @Test
    fun `magnetic snap locks onto nearby marker`() {
        val seq = sampleSequence()
        val (snappedTick, didSnap) = EdlOperations.snapTick(
            candidate = Tick.fromSeconds(2.55),
            sequence = seq,
            playhead = Tick.ZERO
        )
        assertTrue(didSnap)
        assertEquals(Tick.fromSeconds(2.5), snappedTick)
    }

    @Test
    fun `freezeFrame inserts 3s still and mutes audio`() {
        val seq = sampleSequence()
        val updated = EdlOperations.createFreezeFrame(seq, "c1", Tick.fromSeconds(2.0))!!
        assertEquals(3, updated.videoClips.size)
        assertTrue(updated.videoClips[1].isFreezeFrame)
        assertTrue(updated.videoClips[1].audio.muted)
    }

    @Test
    fun `undo history restores previous project snapshot`() {
        val history = EdlHistoryManager()
        val p1 = Project("p1", "Demo", 0L, 0L, emptyList(), sampleSequence())
        val p2 = p1.copy(sequence = EdlOperations.deleteClip(p1.sequence, "c1", ripple = true)!!)
        history.record("Ripple Delete", p1)
        assertTrue(history.canUndo)
        val (_, restored) = history.undo(p2)!!
        assertEquals(2, restored.sequence.videoClips.size)
    }
}
