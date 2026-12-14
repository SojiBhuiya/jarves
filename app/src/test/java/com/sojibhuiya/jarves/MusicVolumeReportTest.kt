package com.sojibhuiya.jarves

import com.sojibhuiya.jarves.intelligence.MusicVolumeReport
import com.sojibhuiya.jarves.intelligence.MusicVolumeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.86: the visible volume trail, decided by unit test rather than by the
 * next phone test.
 *
 * The 0.2.85 phone test could not tell a failed change from a change that
 * never ran: Home never drew the trail at all (it ignored its status text).
 * The trail now has to carry four facts — the real index before → after,
 * whether it moved, which mechanism ran, and whether the app holds
 * MODIFY_AUDIO_SETTINGS — so the next run is decisive either way.
 */
class MusicVolumeReportTest {

    private fun state(percent: Int, index: Int, max: Int = 15, muted: Boolean = false, writable: Boolean = true) =
        MusicVolumeState(percent = percent, index = index, max = max, muted = muted, writable = writable)

    @Test
    fun aRealStepIsShownWithTheIndexOfBothSides() {
        val line = MusicVolumeReport.format(
            before = state(80, 12),
            after = state(87, 13),
            mechanism = "setStreamVolume+UI",
            permitted = true
        )
        assertEquals("VOLUME 80% (12/15) → 87% (13/15) · setStreamVolume+UI · permission granted", line)
        assertFalse(line.contains("NO CHANGE"))
    }

    @Test
    fun aBlockedWriteIsUnmistakable() {
        // The 0.2.85 phone-test signature: same index, no exception, and (as we
        // now know) no audio-settings permission.
        val line = MusicVolumeReport.format(
            before = state(53, 8),
            after = state(53, 8, writable = false),
            mechanism = "none",
            permitted = false
        )
        assertTrue(line.startsWith("VOLUME 53% (8/15) → 53% (8/15)"))
        assertTrue(line.contains("NO CHANGE"))
        assertTrue(line.contains("none"))
        assertTrue(line.contains("permission MISSING"))
    }

    @Test
    fun theExceptionTextIsKeptInsteadOfSwallowed() {
        val line = MusicVolumeReport.format(
            before = state(60, 9),
            after = state(60, 9, writable = false),
            mechanism = "setStreamVolume+UI + adjust×1",
            permitted = false,
            error = "SecurityException: MODIFY_AUDIO_SETTINGS"
        )
        assertTrue(line.contains("adjust×1"))
        assertTrue(line.contains("SecurityException: MODIFY_AUDIO_SETTINGS"))
    }

    @Test
    fun mutingAndASongAreBothNamed() {
        val line = MusicVolumeReport.format(
            before = state(40, 6),
            after = state(47, 7, muted = true),
            mechanism = "unmute + setStreamVolume+UI",
            permitted = true,
            songPlaying = true
        )
        assertTrue(line.contains("muted"))
        assertTrue(line.contains("song playing"))
        assertTrue(line.contains("permission granted"))
    }

    @Test
    fun anUnknownReadingStillProducesALine() {
        val line = MusicVolumeReport.format(
            before = null,
            after = null,
            mechanism = "no AudioManager",
            permitted = false
        )
        assertEquals("VOLUME unknown → unknown · NO CHANGE · no AudioManager · permission MISSING", line)
    }

    @Test
    fun theEnvironmentLineNamesTheGatesAudioServiceUses() {
        // 0.2.87: fixed volume, DND and another app owning the media stream are
        // the three silent refusals in Android 14's AudioService.
        assertEquals(
            "env fixed:no zen:all players:0 media:no mode:0",
            MusicVolumeReport.formatEnvironment(
                fixedVolume = false,
                interruptionFilter = 1,
                activePlayers = 0,
                mediaPlayerActive = false,
                audioMode = 0
            )
        )
        // 0.2.88: the app-op, user-restriction, output and ROM-level facts the
        // 0.2.87 line was missing, in a fixed order.
        assertEquals(
            "env fixed:no zen:all media:no mode:0 dev:spk op:allow ctl:default res:no sdk:34",
            MusicVolumeReport.formatEnvironment(
                fixedVolume = false,
                interruptionFilter = 1,
                activePlayers = null,
                mediaPlayerActive = false,
                audioMode = 0,
                streamOp = 0,
                controlOp = 3,
                adjustVolumeRestricted = false,
                outputKind = "spk",
                sdkInt = 34
            )
        )
        // 0.2.89: this app's own capture, the one fact that separates Jarves
        // from the working comparison app on the same phone.
        assertEquals(
            "env fixed:no zen:all media:no mode:0 rec:0",
            MusicVolumeReport.formatEnvironment(
                fixedVolume = false, interruptionFilter = 1, activePlayers = null,
                mediaPlayerActive = false, audioMode = 0, recordingCount = 0
            )
        )
        assertTrue(
            MusicVolumeReport.formatEnvironment(
                fixedVolume = false, interruptionFilter = 1, activePlayers = null,
                mediaPlayerActive = false, audioMode = 0,
                recordingCount = 1, recordingSource = "vc"
            ).contains("rec:1/vc")
        )
        val dnd = MusicVolumeReport.formatEnvironment(
            fixedVolume = false,
            interruptionFilter = 2,
            activePlayers = 1,
            mediaPlayerActive = true,
            audioMode = 0
        )
        assertTrue(dnd.contains("zen:priority"))
        assertTrue(dnd.contains("media:yes"))
        assertTrue(
            MusicVolumeReport.formatEnvironment(
                fixedVolume = true, interruptionFilter = 0, activePlayers = null,
                mediaPlayerActive = null, audioMode = null
            ) == "env fixed:YES zen:?"
        )
    }

    @Test
    fun aDeniedAppOpOrVendorHardeningIsNamedAsTheCause() {
        // 0.2.88: the 0.2.87 phone test cleared every Android 14 gate
        // (fixed:no zen:all media:no mode:0) and the write was still dropped,
        // so the refusal is an app-op, a user restriction, or ROM hardening.
        assertNull(MusicVolumeReport.blockReason("env fixed:no zen:all media:no mode:0"))
        assertNull(MusicVolumeReport.blockReason(null))
        assertTrue(
            MusicVolumeReport.blockReason("env op:ignore ctl:allow")!!
                .contains("android:audio_media_volume")
        )
        assertTrue(
            MusicVolumeReport.blockReason("env op:error")!!.contains("android:audio_media_volume")
        )
        assertTrue(
            MusicVolumeReport.blockReason("env op:allow ctl:ignore")!!
                .contains("android:control_audio")
        )
        assertTrue(
            MusicVolumeReport.blockReason("env op:allow ctl:default res:YES")!!
                .contains("no_adjust_volume")
        )
        assertTrue(
            MusicVolumeReport.blockReason("env fixed:YES")!!.contains("fixed volume is ON")
        )
        // The ops are read by name from public API only, so an unknown op must
        // simply vanish instead of inventing a token.
        assertEquals("allow", MusicVolumeReport.opToken(0))
        assertEquals("ignore", MusicVolumeReport.opToken(1))
        assertEquals("error", MusicVolumeReport.opToken(2))
        assertEquals("default", MusicVolumeReport.opToken(3))
        assertEquals("fg", MusicVolumeReport.opToken(4))
        assertEquals("?9", MusicVolumeReport.opToken(9))
        // Worst-of: a denial on either hardening op wins over "default".
        assertEquals(3, MusicVolumeReport.worstOp(null, 3))
        assertNull(MusicVolumeReport.worstOp(null, null))
        assertEquals(1, MusicVolumeReport.worstOp(0, 1))
        assertEquals(2, MusicVolumeReport.worstOp(2, 4))
        assertEquals(4, MusicVolumeReport.worstOp(4, 3))
    }

    @Test
    fun percentOnlyReadingsCompareByPercent() {
        assertTrue(MusicVolumeReport.moved(MusicVolumeState.ofPercent(40), MusicVolumeState.ofPercent(47)))
        assertFalse(MusicVolumeReport.moved(MusicVolumeState.ofPercent(40), MusicVolumeState.ofPercent(40)))
        assertEquals("47%", MusicVolumeReport.cell(MusicVolumeState.ofPercent(47)))
        // A percent-only reading never claims to be blocked by default.
        assertTrue(MusicVolumeState.ofPercent(47).writable)
    }
}
