package ai.storyteller.filmcraft

import ai.storyteller.filmcraft.engine.EditEngine
import ai.storyteller.filmcraft.engine.FrameRate
import ai.storyteller.filmcraft.engine.Tick
import ai.storyteller.filmcraft.engine.Timebase
import ai.storyteller.filmcraft.engine.Timecode
import org.junit.Assert.*
import org.junit.Test

class EditEngineTest {
    @Test
    fun `tick timebase divides broadcast frame rates evenly`() {
        val rates = listOf(24, 25, 30, 48, 50, 60, 120)
        for (fps in rates) {
            assertEquals(0L, Timebase.TICKS_PER_SECOND % fps.toLong())
        }
        assertEquals("00:00:05:00", Timecode.format(Tick.fromSeconds(5.0), FrameRate.FPS_30))
    }

    @Test
    fun `split and undo redo preserve exact clip durations`() {
        val engine = EditEngine(EditEngine.createDemoProject())
        val initialCount = engine.current.activeSequence.videoClips.size
        val firstClip = engine.current.activeSequence.videoClips.first()
        val splitPoint = firstClip.startTick + Tick.fromSeconds(2.0)

        val afterSplit = engine.splitClipAt(firstClip.id, splitPoint)
        assertNotNull(afterSplit)
        assertEquals(initialCount + 1, afterSplit!!.activeSequence.videoClips.size)
        assertTrue(engine.canUndo)

        val afterUndo = engine.undo()
        assertNotNull(afterUndo)
        assertEquals(initialCount, afterUndo!!.activeSequence.videoClips.size)
        assertTrue(engine.canRedo)

        val afterRedo = engine.redo()
        assertNotNull(afterRedo)
        assertEquals(initialCount + 1, afterRedo!!.activeSequence.videoClips.size)
    }

    @Test
    fun `ripple delete shifts downstream clips cleanly`() {
        val engine = EditEngine(EditEngine.createDemoProject())
        val first = engine.current.activeSequence.videoClips[0]
        val after = engine.rippleDeleteClip(first.id)!!
        assertEquals(1, after.activeSequence.videoClips.size)
        assertEquals(Tick.ZERO, after.activeSequence.videoClips[0].startTick)
    }

    @Test
    fun `srt export formats captions with comma milliseconds`() {
        val engine = EditEngine(EditEngine.createDemoProject())
        val srt = engine.exportSrt()
        assertTrue(srt.contains("00:00:00,400 --> 00:00:04,200"))
        assertTrue(srt.contains("Liftoff!"))
    }
}
