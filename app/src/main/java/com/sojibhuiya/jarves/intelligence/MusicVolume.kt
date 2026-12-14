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
    val muted: Boolean,
    /**
     * 0.2.86: false when this app is NOT allowed to write the volume — i.e. it
     * does not hold MODIFY_AUDIO_SETTINGS. Android then drops every
     * setStreamVolume()/adjustStreamVolume() call silently, so the honest
     * read-back below stays unchanged; the tool result can now say *why*.
     * Defaults to true so percent-only readings do not claim a block.
     */
    val writable: Boolean = true
) {
    companion object {
        /** A percent-only reading, for callers that only know the percent. */
        fun ofPercent(percent: Int): MusicVolumeState =
            MusicVolumeState(percent.coerceIn(0, 100), -1, -1, false)
    }
}

/**
 * 0.2.86: the one-line volume trail shown on Home for EVERY volume command.
 *
 * The 0.2.85 phone test never saw the trail, so a failed change and a change
 * that never ran looked identical. This line is deliberate about the four
 * facts that decide the next phone test:
 *  * the real index/max before → after ("53% (8/15) → 60% (9/15)"),
 *  * whether the index moved at all ("NO CHANGE" when it did not),
 *  * which mechanism ran (setStreamVolume / adjustStreamVolume / none),
 *  * whether this app holds the audio-settings permission, plus any exception.
 *
 * Pure JVM (no Android types) so the exact wording is unit-tested.
 */
object MusicVolumeReport {

    /** "53% (8/15)", or "53%" for a percent-only reading, or "unknown". */
    fun cell(state: MusicVolumeState?): String = when {
        state == null -> "unknown"
        state.index >= 0 && state.max > 0 -> "${state.percent}% (${state.index}/${state.max})"
        else -> "${state.percent}%"
    }

    /** True when the read-back proves the index (or, without an index, the percent) moved. */
    fun moved(before: MusicVolumeState?, after: MusicVolumeState?): Boolean = when {
        before == null || after == null -> false
        before.index >= 0 && after.index >= 0 -> before.index != after.index
        else -> before.percent != after.percent
    }

    /**
     * The full English trail, e.g.
     * `VOLUME 53% (8/15) → 60% (9/15) · setStreamVolume · permission granted`
     * or, when the write was dropped,
     * `VOLUME 53% (8/15) → 53% (8/15) · NO CHANGE · none · permission MISSING`.
     */
    fun format(
        before: MusicVolumeState?,
        after: MusicVolumeState?,
        mechanism: String,
        permitted: Boolean,
        error: String? = null,
        songPlaying: Boolean = false
    ): String {
        val parts = mutableListOf("VOLUME " + cell(before) + " → " + cell(after))
        if (!moved(before, after)) parts += "NO CHANGE"
        if (after?.muted == true) parts += "muted"
        parts += mechanism.ifBlank { "none" }
        parts += if (permitted) "permission granted" else "permission MISSING"
        if (!error.isNullOrBlank()) parts += error.take(80)
        if (songPlaying) parts += "song playing"
        return parts.joinToString(" · ")
    }

    /**
     * 0.2.87: the second line — the phone state that decides whether Android
     * will accept a volume write at all.
     *
     * AudioService (Android 14) silently RETURNS from setStreamVolume /
     * adjustStreamVolume when the device is fixed-volume, when the app-op
     * `android:audio_media_volume` is not allowed, or when DND's policy mutes
     * media (`volumeAdjustmentAllowedByDnd`). None of those throw, and the
     * read-back keeps reporting the old index — exactly the 0.2.86 phone test.
     * These four facts tell us which one it is on the next run, and the
     * mechanism name on the first line proves whether it was even reached.
     */
    fun formatEnvironment(
        fixedVolume: Boolean?,
        interruptionFilter: Int,
        activePlayers: Int?,
        mediaPlayerActive: Boolean?,
        audioMode: Int?,
        appOpMode: String? = null
    ): String {
        val parts = mutableListOf<String>()
        parts += "fixed:" + when (fixedVolume) {
            true -> "YES"
            false -> "no"
            null -> "?"
        }
        parts += "zen:" + when (interruptionFilter) {
            1 -> "all"
            2 -> "priority"
            3 -> "none"
            4 -> "alarms"
            else -> "?"
        }
        if (activePlayers != null) parts += "players:$activePlayers"
        if (mediaPlayerActive != null) parts += "media:" + if (mediaPlayerActive) "yes" else "no"
        if (audioMode != null) parts += "mode:$audioMode"
        if (!appOpMode.isNullOrBlank()) parts += "op:$appOpMode"
        return "env " + parts.joinToString(" ")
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
