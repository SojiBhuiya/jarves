package com.sojibhuiya.jarves.ui.home

/**
 * 0.2.51: the mic on/off beep must not repeat forever.
 *
 * Why the beep repeats (proven in WakeWordListener.kt, not guessed): the
 * wake-word listener runs Android's SpeechRecognizer in a restart loop —
 * every quiet timeout (ERROR_NO_MATCH / ERROR_SPEECH_TIMEOUT) and every
 * result restarts it at once, so a new recogniser is created every few
 * seconds in a quiet room. Each startListening() makes the recognition
 * service play its mic-on beep, so the user hears the beep again and
 * again, every little while, for as long as the app listens.
 *
 * The fix: mute the streams the beep plays on (MUSIC + SYSTEM, and
 * NOTIFICATION since 0.2.52 — the beep stream varies by ROM, and the
 * 0.2.51 pair did not silence it on the user's vivo phone) around each
 * startListening(), and restore them a moment later. This class is only
 * the bookkeeping — pure Kotlin, unit-tested in MicBeepMuteTest — so
 * the mute / unmute calls can never go out of balance:
 * - mute() returns true only the first time: a second mute while already
 *   muted does nothing, so the stream is never muted twice.
 * - unmute() returns true only when this class muted the stream: it never
 *   unmutes a stream the user muted themselves.
 * - stop() unmutes: the streams are always restored when listening ends,
 *   even if the app is closed mid-listen.
 */
class MicBeepMute {

    /** True while this class is holding the beep streams muted. */
    var isMuted: Boolean = false
        private set

    /**
     * Mute the beep streams. Returns true when the caller must actually
     * mute them now; false when they are already muted by this class.
     */
    fun mute(): Boolean {
        if (isMuted) return false
        isMuted = true
        return true
    }

    /**
     * Restore the beep streams. Returns true when the caller must
     * actually restore them now; false when they were not muted by this
     * class (for example the user muted them, or they were never muted).
     */
    fun unmute(): Boolean {
        if (!isMuted) return false
        isMuted = false
        return true
    }
}

/**
 * 0.2.55: how long the beep streams stay muted around one listen — pure
 * decision logic, unit-tested in MicBeepMuteTest. The mute is HELD from
 * the moment a listen starts until the recognition session is actually
 * ready (onReadyForSpeech): the service starts — and beeps —
 * asynchronously, so the old fixed 2 s window restored the streams
 * before the beep played on the user's phone. A restart releases the
 * finished listen's hold and immediately holds a new one for the next
 * listen (WakeWordListener.restartDelayed), so the mute never leaks
 * across a restart unheld.
 */
class BeepMuteHold {

    /** True while a listen's beep mute is being held. */
    var isHeld: Boolean = false
        private set

    /** A listen started: hold the mute. */
    fun onListenStarted() {
        isHeld = true
    }

    /** The session is actually ready: the beep already played — release. */
    fun onReadyForSpeech() {
        isHeld = false
    }

    /** A listen ended (result or error): release; the next listen holds again. */
    fun onListenEnded() {
        isHeld = false
    }

    /** The 5 s fallback fired without a ready: release. */
    fun onFallbackTimeout() {
        isHeld = false
    }

    /** Listening stopped entirely: release. */
    fun onStopped() {
        isHeld = false
    }
}
