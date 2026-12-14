package com.sojibhuiya.jarves

import com.sojibhuiya.jarves.intelligence.MusicVolumeMath
import com.sojibhuiya.jarves.intelligence.MusicVolumeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.85: the phone's media-volume scale, on the devices that actually matter.
 *
 * STREAM_MUSIC is not 100 steps. The user's vivo Y17s reports a handful (15 is
 * the common Android scale), so "5 percent" can be less than one step and
 * "55 percent" can be the step the phone is already on. These tests pin the
 * math that used to make a volume command change nothing while the tool result
 * said it had.
 */
class MusicVolumeMathTest {

    @Test
    fun percentComesFromTheRealIndexAndMax() {
        // 15-step scale: index 12 is 80 percent, index 13 is 87.
        assertEquals(80, MusicVolumeMath.percentForIndex(12, 15))
        assertEquals(87, MusicVolumeMath.percentForIndex(13, 15))
        assertEquals(0, MusicVolumeMath.percentForIndex(0, 15))
        assertEquals(100, MusicVolumeMath.percentForIndex(15, 15))
        // A 100-step scale is exact.
        assertEquals(55, MusicVolumeMath.percentForIndex(55, 100))
        // A zero/negative max can never divide by zero.
        assertEquals(100, MusicVolumeMath.percentForIndex(1, 0))
    }

    @Test
    fun aPercentRequestLandsOnTheClosestRealStep() {
        assertEquals(8, MusicVolumeMath.indexForPercent(55, 15))
        assertEquals(15, MusicVolumeMath.indexForPercent(100, 15))
        assertEquals(0, MusicVolumeMath.indexForPercent(0, 15))
        assertEquals(70, MusicVolumeMath.indexForPercent(70, 100))
    }

    @Test
    fun fivePercentAlwaysMovesAtLeastOneRealStep() {
        // This is the 0.2.82 bug in one line: on a 15-step scale, five percent
        // is 0.75 of a step, so rounding down changed nothing at all.
        listOf(15, 16, 25, 100).forEach { max ->
            for (index in 0 until max) {
                assertNotEquals(
                    "up from $index of $max must move",
                    index,
                    MusicVolumeMath.steppedIndex(index, max, +5)
                )
                if (index > 0) {
                    assertNotEquals(
                        "down from $index of $max must move",
                        index,
                        MusicVolumeMath.steppedIndex(index, max, -5)
                    )
                }
            }
        }
        // On a 100-step scale five percent is exactly five steps.
        assertEquals(55, MusicVolumeMath.steppedIndex(50, 100, +5))
        assertEquals(45, MusicVolumeMath.steppedIndex(50, 100, -5))
        // The ends clamp instead of throwing or wrapping.
        assertEquals(15, MusicVolumeMath.steppedIndex(15, 15, +5))
        assertEquals(0, MusicVolumeMath.steppedIndex(0, 15, -5))
    }

    @Test
    fun stepCountNeverReturnsZero() {
        listOf(0, 1, 5, 15, 100).forEach { max ->
            assertTrue(MusicVolumeMath.stepCount(max, +5) >= 1)
            assertTrue(MusicVolumeMath.stepCount(max, -5) >= 1)
        }
        assertEquals(5, MusicVolumeMath.stepCount(100, +5))
    }

    @Test
    fun aPercentOnlyReadingStillWorks() {
        val state = MusicVolumeState.ofPercent(82)
        assertEquals(82, state.percent)
        assertEquals(-1, state.index)
        assertEquals(-1, state.max)
        assertFalse(state.muted)
    }
}
