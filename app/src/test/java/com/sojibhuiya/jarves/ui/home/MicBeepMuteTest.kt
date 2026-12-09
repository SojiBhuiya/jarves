package com.sojibhuiya.jarves.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.51: the mic on/off beep must not repeat — the mute / unmute calls
 * must never go out of balance, or the streams could be left muted (or a
 * stream the user muted themselves could be restored by mistake).
 */
class MicBeepMuteTest {

    @Test
    fun `first mute mutes and second mute does nothing`() {
        val mute = MicBeepMute()
        assertTrue(mute.mute())
        assertTrue(mute.isMuted)
        assertFalse(mute.mute())
        assertTrue(mute.isMuted)
    }

    @Test
    fun `unmute when never muted does nothing`() {
        val mute = MicBeepMute()
        assertFalse(mute.unmute())
        assertFalse(mute.isMuted)
    }

    @Test
    fun `mute then unmute restores and can mute again`() {
        val mute = MicBeepMute()
        assertTrue(mute.mute())
        assertTrue(mute.unmute())
        assertFalse(mute.isMuted)
        assertTrue(mute.mute())
        assertTrue(mute.isMuted)
    }

    @Test
    fun `second unmute does nothing`() {
        val mute = MicBeepMute()
        mute.mute()
        assertTrue(mute.unmute())
        assertFalse(mute.unmute())
    }
}
