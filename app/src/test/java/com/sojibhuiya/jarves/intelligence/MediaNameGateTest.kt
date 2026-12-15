package com.sojibhuiya.jarves.intelligence

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.97: the media name gate — Sojeeb's rule from the 0.2.96 phone test.
 * A loud song on the phone speaker drowned his speech; casual talk must not
 * dip the song, only calling "Jarves" opens the listen window.
 */
class MediaNameGateTest {

    private fun gate() = MediaNameGate(listenWindowMillis = 8_000L, restoreGraceMillis = 1_500L)

    @Test
    fun casualTalkDuringSongNeverDips() {
        val gate = gate()
        assertFalse(gate.onUserTranscript("আজকে আবহাওয়া ভালো", mediaPlaying = true, nowMillis = 1_000L))
        assertFalse(gate.onUserTranscript("গানটা সুন্দর লাগছে", mediaPlaying = true, nowMillis = 3_000L))
        assertFalse(gate.tick(mediaPlaying = true, jarvesSpeaking = false, nowMillis = 4_000L))
        // Even Jarves speaking by itself never dips the song any more (the
        // 0.2.79 any-talk ducking is gone).
        assertFalse(gate.tick(mediaPlaying = true, jarvesSpeaking = true, nowMillis = 5_000L))
    }

    @Test
    fun nameAndCommandInOneBreathOpensGate() {
        val gate = gate()
        assertTrue(
            gate.onUserTranscript("Jarves, গান বন্ধ করো", mediaPlaying = true, nowMillis = 1_000L)
        )
        assertTrue(gate.isOpen(2_000L))
        assertTrue(gate.tick(mediaPlaying = true, jarvesSpeaking = false, nowMillis = 5_000L))
    }

    @Test
    fun bengaliNameOpensGate() {
        val gate = gate()
        assertTrue(
            gate.onUserTranscript("জার্ভিস volume কমাও", mediaPlaying = true, nowMillis = 1_000L)
        )
    }

    @Test
    fun nameAloneThenCommandKeepsGateOpen() {
        val gate = gate()
        assertTrue(gate.onUserTranscript("Jarvis", mediaPlaying = true, nowMillis = 1_000L))
        // Four seconds later the command arrives; it extends the window.
        assertTrue(gate.onUserTranscript("volume কমাও", mediaPlaying = true, nowMillis = 5_000L))
        assertTrue(gate.isOpen(12_000L))
        assertFalse(gate.isOpen(13_001L))
    }

    @Test
    fun nameSplitAcrossChunksStillMatches() {
        val gate = gate()
        assertFalse(gate.onUserTranscript("Jar", mediaPlaying = true, nowMillis = 1_000L))
        assertTrue(gate.onUserTranscript("ves গান বন্ধ করো", mediaPlaying = true, nowMillis = 1_400L))
    }

    @Test
    fun silenceAfterNameRestoresSong() {
        val gate = gate()
        assertTrue(gate.onUserTranscript("Jarves", mediaPlaying = true, nowMillis = 1_000L))
        assertTrue(gate.tick(mediaPlaying = true, jarvesSpeaking = false, nowMillis = 8_000L))
        assertFalse(gate.tick(mediaPlaying = true, jarvesSpeaking = false, nowMillis = 9_001L))
    }

    @Test
    fun turnCompleteRestoresAfterGrace() {
        val gate = gate()
        assertTrue(
            gate.onUserTranscript("Jarves, volume কমাও", mediaPlaying = true, nowMillis = 1_000L)
        )
        // The command is done at 3 s: still dipped for the grace, back after.
        assertTrue(gate.onTurnComplete(nowMillis = 3_000L))
        assertTrue(gate.tick(mediaPlaying = true, jarvesSpeaking = false, nowMillis = 4_000L))
        assertFalse(gate.tick(mediaPlaying = true, jarvesSpeaking = false, nowMillis = 4_501L))
    }

    @Test
    fun jarvesReplyHoldsOpenGateButNeverOpensIt() {
        val gate = gate()
        assertTrue(gate.onUserTranscript("Jarves, এখন কয়টা বাজে", mediaPlaying = true, nowMillis = 1_000L))
        // A long reply keeps the song dipped past the original window.
        assertTrue(gate.tick(mediaPlaying = true, jarvesSpeaking = true, nowMillis = 8_500L))
        assertTrue(gate.isOpen(9_500L))
        assertFalse(gate.tick(mediaPlaying = true, jarvesSpeaking = false, nowMillis = 10_001L))
    }

    @Test
    fun noMediaMeansNoGateAndNoDip() {
        val gate = gate()
        assertFalse(gate.onUserTranscript("Jarves, গান বন্ধ করো", mediaPlaying = false, nowMillis = 1_000L))
        assertFalse(gate.isOpen(1_000L))
        // A name heard with no song must not fire when a song starts later.
        assertFalse(gate.tick(mediaPlaying = true, jarvesSpeaking = false, nowMillis = 2_000L))
        assertFalse(gate.onUserTranscript("এমনি কথা", mediaPlaying = true, nowMillis = 2_500L))
    }

    @Test
    fun mediaStoppingRestoresAtOnce() {
        val gate = gate()
        assertTrue(gate.onUserTranscript("Jarves", mediaPlaying = true, nowMillis = 1_000L))
        assertFalse(gate.tick(mediaPlaying = false, jarvesSpeaking = false, nowMillis = 2_000L))
        assertFalse(gate.isOpen(2_000L))
    }

    @Test
    fun consumedNameDoesNotRetriggerFromBuffer() {
        val gate = gate()
        assertTrue(gate.onUserTranscript("Jarves", mediaPlaying = true, nowMillis = 1_000L))
        gate.onTurnComplete(nowMillis = 2_000L)
        // Casual words after the window must not re-open it from the old name.
        assertFalse(gate.onUserTranscript("ভালো গান", mediaPlaying = true, nowMillis = 10_000L))
    }

    @Test
    fun nameMatchingIsWholeWordLatinAndBengaliVariants() {
        assertTrue(MediaNameGate.containsName("Jarves"))
        assertTrue(MediaNameGate.containsName("hey jarvis, stop"))
        assertTrue(MediaNameGate.containsName("জার্ভিস শোনো"))
        assertTrue(MediaNameGate.containsName("জার্ভস"))
        assertFalse(MediaNameGate.containsName("jar"))
        assertFalse(MediaNameGate.containsName("jarv"))
        assertFalse(MediaNameGate.containsName("আজকে গান শুনবো"))
        assertFalse(MediaNameGate.containsName(""))
    }
}
