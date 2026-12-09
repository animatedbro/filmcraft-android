package ai.storyteller.filmcraft.engine

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * FilmCraft exact integer timebase: 254,016,000,000 ticks per second.
 * Divides evenly by every broadcast frame rate (23.976, 24, 25, 29.97, 30, 48, 50, 59.94, 60, 120)
 * and every common audio sample rate (8 kHz .. 192 kHz including 44.1 kHz).
 * Edits never drift.
 */
object Timebase {
    const val TICKS_PER_SECOND: Long = 254_016_000_000L
    const val TICKS_PER_MILLI: Long = TICKS_PER_SECOND / 1_000L
    const val TICKS_PER_MICRO: Long = TICKS_PER_SECOND / 1_000_000L
}

@Immutable
@Serializable
@JvmInline
value class Tick(val value: Long) : Comparable<Tick> {
    operator fun plus(other: Tick): Tick = Tick(value + other.value)
    operator fun minus(other: Tick): Tick = Tick(value - other.value)
    operator fun times(factor: Double): Tick = Tick((value * factor).roundToLong())
    operator fun div(divisor: Double): Tick = Tick((value / divisor).roundToLong())

    override fun compareTo(other: Tick): Int = value.compareTo(other.value)

    fun coerceAtLeast(min: Tick): Tick = if (value < min.value) min else this
    fun coerceIn(min: Tick, max: Tick): Tick = Tick(value.coerceIn(min.value, max.value))

    fun toMillis(): Long = value / Timebase.TICKS_PER_MILLI
    fun toSeconds(): Double = value.toDouble() / Timebase.TICKS_PER_SECOND.toDouble()

    companion object {
        val ZERO = Tick(0L)
        fun fromMillis(ms: Long): Tick = Tick(ms * Timebase.TICKS_PER_MILLI)
        fun fromSeconds(seconds: Double): Tick = Tick((seconds * Timebase.TICKS_PER_SECOND).roundToLong())
    }
}

@Immutable
@Serializable
data class FrameRate(
    val num: Int,
    val den: Int = 1,
    val label: String = "${num}fps"
) {
    fun frameDuration(): Tick = Tick((Timebase.TICKS_PER_SECOND * den.toLong()) / num.toLong())

    fun tickOf(frame: Long): Tick = Tick(frame * frameDuration().value)

    fun frameAt(tick: Tick): Long {
        val dur = frameDuration().value
        return if (dur <= 0L) 0L else tick.value / dur
    }

    fun snap(tick: Tick): Tick {
        val dur = frameDuration().value
        if (dur <= 0L) return tick
        val frames = (tick.value.toDouble() / dur.toDouble()).roundToLong()
        return Tick(frames * dur)
    }

    fun nominalFps(): Double = num.toDouble() / den.toDouble()

    companion object {
        val FPS_23_976 = FrameRate(24000, 1001, "23.976")
        val FPS_24 = FrameRate(24, 1, "24")
        val FPS_25 = FrameRate(25, 1, "25")
        val FPS_29_97 = FrameRate(30000, 1001, "29.97")
        val FPS_30 = FrameRate(30, 1, "30")
        val FPS_60 = FrameRate(60, 1, "60")

        val PRESETS = listOf(FPS_23_976, FPS_24, FPS_25, FPS_29_97, FPS_30, FPS_60)
    }
}

@Immutable
@Serializable
data class TimeRange(
    val start: Tick,
    val duration: Tick
) {
    val end: Tick get() = start + duration

    fun contains(tick: Tick): Boolean = tick >= start && tick < end

    fun overlaps(other: TimeRange): Boolean = start < other.end && other.start < end
}

object Timecode {
    fun format(tick: Tick, frameRate: FrameRate = FrameRate.FPS_30): String {
        val safeTick = tick.coerceAtLeast(Tick.ZERO)
        val totalFrames = frameRate.frameAt(safeTick)
        val nominalFps = kotlin.math.ceil(frameRate.nominalFps()).toLong().coerceAtLeast(1L)
        val ff = totalFrames % nominalFps
        val totalSeconds = totalFrames / nominalFps
        val ss = totalSeconds % 60L
        val totalMinutes = totalSeconds / 60L
        val mm = totalMinutes % 60L
        val hh = totalMinutes / 60L
        return "%02d:%02d:%02d:%02d".format(hh, mm, ss, ff)
    }

    fun formatCompact(tick: Tick): String {
        val ms = abs(tick.toMillis())
        val totalSec = ms / 1000L
        val sec = totalSec % 60L
        val min = (totalSec / 60L) % 60L
        val hr = totalSec / 3600L
        val tenths = (ms % 1000L) / 100L
        return if (hr > 0) {
            "%d:%02d:%02d.%d".format(hr, min, sec, tenths)
        } else {
            "%02d:%02d.%d".format(min, sec, tenths)
        }
    }

    fun formatSrtTime(tick: Tick): String {
        val ms = tick.coerceAtLeast(Tick.ZERO).toMillis()
        val millis = ms % 1000L
        val totalSec = ms / 1000L
        val sec = totalSec % 60L
        val min = (totalSec / 60L) % 60L
        val hr = totalSec / 3600L
        return "%02d:%02d:%02d,%03d".format(hr, min, sec, millis)
    }
}
