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

/**
 * 0.2.55: the mute HOLD — the mute is held from a listen start until
 * the session is actually ready, because the service starts (and beeps)
 * asynchronously and the old fixed 2 s window restored the streams
 * before the beep played. Every release path must end the hold, or the
 * streams could stay muted forever.
 */
class BeepMuteHoldTest {

    @Test
    fun `hold starts unheld and a listen holds it`() {
        val hold = BeepMuteHold()
        assertFalse(hold.isHeld)
        hold.onListenStarted()
        assertTrue(hold.isHeld)
    }

    @Test
    fun `ready releases the hold`() {
        val hold = BeepMuteHold()
        hold.onListenStarted()
        hold.onReadyForSpeech()
        assertFalse(hold.isHeld)
    }

    @Test
    fun `result or error releases the hold`() {
        val hold = BeepMuteHold()
        hold.onListenStarted()
        hold.onListenEnded()
        assertFalse(hold.isHeld)
    }

    @Test
    fun `fallback timeout releases the hold`() {
        val hold = BeepMuteHold()
        hold.onListenStarted()
        hold.onFallbackTimeout()
        assertFalse(hold.isHeld)
    }

    @Test
    fun `stop releases the hold`() {
        val hold = BeepMuteHold()
        hold.onListenStarted()
        hold.onStopped()
        assertFalse(hold.isHeld)
    }

    @Test
    fun `a new listen holds again after a release`() {
        val hold = BeepMuteHold()
        hold.onListenStarted()
        hold.onReadyForSpeech()
        assertFalse(hold.isHeld)
        hold.onListenStarted()
        assertTrue(hold.isHeld)
    }
}
