package com.sojibhuiya.jarves.intelligence

/**
 * 0.2.85: the phone's music-stream volume, exactly as Android reports it.
 *
 * The 0.2.79–0.2.84 phone tests could not tell a real change from a rounding
 * artifact: the app only ever passed a percent around. This carries the raw
 * [index] and the stream [max] as well, so the tool result can say what really
 * happened on this phone's (coarse) volume scale, and whether the stream was
 * muted — a muted stream moves its index while making no sound at all.
 */
data class MusicVolumeState(
    /** Percent the phone shows for this index (always computed from index/max). */
    val percent: Int,
    /** The real STREAM_MUSIC index, or -1 when only a percent was available. */
    val index: Int,
    /** STREAM_MUSIC max index on this device, or -1 when only a percent was available. */
    val max: Int,
    /** True when the media stream is muted on the phone. */
    val muted: Boolean
) {
    companion object {
        /** A percent-only reading, for callers that only know the percent. */
        fun ofPercent(percent: Int): MusicVolumeState =
            MusicVolumeState(percent.coerceIn(0, 100), -1, -1, false)
    }
}

/**
 * 0.2.85: volume-scale math for [MusicVolumeState], kept out of MainActivity
 * and free of Android types so it is covered by real JVM unit tests.
 *
 * Why it matters (phone test, vivo Y17s): STREAM_MUSIC is a handful of steps,
 * not 100. On a 15-step scale one step is 6.7 percent, so
 *  * a "+5 percent" request must still move at least one real step, and
 *  * a "55 percent" request must land on the closest step — and if that step
 *    is the one the phone is already on, nothing can move at all, which the
 *    tool result has to report honestly instead of claiming success.
 */
object MusicVolumeMath {

    /** The percent the phone shows for [index] on a scale of [max]. */
    fun percentForIndex(index: Int, max: Int): Int {
        val safeMax = max.coerceAtLeast(1)
        val safeIndex = index.coerceIn(0, safeMax)
        return ((safeIndex * 100 + safeMax / 2) / safeMax).coerceIn(0, 100)
    }

    /** The index closest to [percent] on a scale of [max]. */
    fun indexForPercent(percent: Int, max: Int): Int {
        val safeMax = max.coerceAtLeast(1)
        return ((percent.coerceIn(0, 100) * safeMax + 50) / 100).coerceIn(0, safeMax)
    }

    /**
     * How many real steps [deltaPercent] is worth on a scale of [max] — never
     * fewer than one, so a +5 percent request cannot round back to no move.
     */
    fun stepCount(max: Int, deltaPercent: Int): Int {
        val safeMax = max.coerceAtLeast(1)
        val magnitude = if (deltaPercent < 0) -deltaPercent else deltaPercent
        return maxOf(1, (safeMax * magnitude + 50) / 100)
    }

    /** The index after moving [deltaPercent] from [current], always ≥ one step. */
    fun steppedIndex(current: Int, max: Int, deltaPercent: Int): Int {
        val safeMax = max.coerceAtLeast(1)
        val steps = stepCount(safeMax, deltaPercent)
        val target = if (deltaPercent >= 0) current + steps else current - steps
        return target.coerceIn(0, safeMax)
    }
}
