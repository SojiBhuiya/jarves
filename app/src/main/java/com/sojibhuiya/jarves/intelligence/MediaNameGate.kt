package com.sojibhuiya.jarves.intelligence

/**
 * 0.2.97: the media name gate (Sojeeb's rule, 2026-12-15).
 *
 * Phone test on 0.2.96: voice volume works, but when a song plays loud on
 * the phone speaker he must repeat himself many times whatever he says, and
 * sometimes Jarves does not hear at all. The 0.2.79 ducking dipped the song
 * whenever he talked at all, which spoils casual conversation over music.
 *
 * The agreed rule: while a song/video is playing, casual talk neither dips
 * the song nor is acted on. Only when he calls Jarves by name does the song
 * dip and a short listen window open for the command — both
 * "Jarves, গান বন্ধ করো" in one breath and the name alone, then the
 * command. After the command (turn complete) or a few seconds of silence
 * the song returns to its previous volume. The dip itself is the signal;
 * there is no beep. With no song/video playing there is no gate at all:
 * normal conversation needs no name.
 *
 * Honest limit: detection watches the live session's input-transcription
 * chunks for the name. That is transcript-based gating, not local keyword
 * spotting — the audio has already reached the model before the name is
 * recognised, so the instruction rule in [LiveSessionConfig] is the
 * complement that tells the model to stay silent during media playback
 * unless addressed by name. The old SpeechRecognizer wake loop (beeps) is
 * deliberately not restored.
 *
 * Pure JVM state machine so every transition is unit-tested; all methods
 * are synchronized because transcript chunks arrive on the WebSocket thread
 * while the UI polls [tick].
 */
class MediaNameGate(
    /** How long the gate stays open after the name (or the latest command speech). */
    private val listenWindowMillis: Long = DEFAULT_LISTEN_WINDOW_MILLIS,
    /** Grace after the model's turn completes before the song comes back. */
    private val restoreGraceMillis: Long = DEFAULT_RESTORE_GRACE_MILLIS
) {
    /** Rolling tail of recent transcript text, so a name split across chunks still matches. */
    private val recentText = StringBuilder()

    /** The gate is open (song dipped) while `now < openUntilMillis`. */
    private var openUntilMillis = 0L

    /** When the name last opened the gate; 0 = never on this gate. */
    private var lastNameAtMillis = 0L

    /**
     * One input-transcription chunk from the live session.
     *
     * @return true when the song should be dipped now.
     */
    @Synchronized
    fun onUserTranscript(chunk: String, mediaPlaying: Boolean, nowMillis: Long): Boolean {
        if (!mediaPlaying) {
            // No song/video: no gate, no dip, normal conversation. Forget any
            // half-heard name so it cannot fire when a song starts later.
            recentText.setLength(0)
            openUntilMillis = 0L
            return false
        }
        if (chunk.isNotBlank()) {
            if (recentText.isNotEmpty()) recentText.append(' ')
            recentText.append(chunk.trim())
            if (recentText.length > RECENT_TEXT_LIMIT) {
                recentText.delete(0, recentText.length - RECENT_TEXT_LIMIT)
            }
        }
        // Also check with spaces removed: a name split across transcription
        // chunks ("Jar" + "ves") arrives with a joining space in the buffer.
        val recent = recentText.toString()
        if (containsName(recent) || containsName(recent.replace(" ", ""))) {
            // Consume the name so the same words cannot re-trigger from the
            // rolling buffer; a fresh call re-opens the window.
            recentText.setLength(0)
            lastNameAtMillis = nowMillis
            openUntilMillis = nowMillis + listenWindowMillis
            return true
        }
        if (isOpen(nowMillis) && chunk.isNotBlank()) {
            // Command speech inside the window (name alone, then the
            // command, or a longer command): keep listening until it ends.
            openUntilMillis = nowMillis + listenWindowMillis
            return true
        }
        return isOpen(nowMillis)
    }

    /**
     * The model finished its turn. The command is done, so the song comes
     * back after a short grace (the reply's tail is still audible).
     *
     * @return true when the song should still be dipped now.
     */
    @Synchronized
    fun onTurnComplete(nowMillis: Long): Boolean {
        if (isOpen(nowMillis)) {
            openUntilMillis = minOf(openUntilMillis, nowMillis + restoreGraceMillis)
        }
        return isOpen(nowMillis)
    }

    /**
     * Polled by the UI. Ducking follows the gate only: casual talk and the
     * model's own speech never dip the song by themselves; model speech
     * merely holds an already-open gate so a long reply stays audible.
     *
     * @return true when the song should be dipped now.
     */
    @Synchronized
    fun tick(mediaPlaying: Boolean, jarvesSpeaking: Boolean, nowMillis: Long): Boolean {
        if (!mediaPlaying) {
            openUntilMillis = 0L
            recentText.setLength(0)
            return false
        }
        if (jarvesSpeaking && isOpen(nowMillis)) {
            openUntilMillis = maxOf(openUntilMillis, nowMillis + restoreGraceMillis)
        }
        return isOpen(nowMillis)
    }

    /** Session ended or the player closed: restore the song, forget the name. */
    @Synchronized
    fun reset() {
        openUntilMillis = 0L
        lastNameAtMillis = 0L
        recentText.setLength(0)
    }

    @Synchronized
    fun isOpen(nowMillis: Long): Boolean = nowMillis < openUntilMillis

    /** Diagnostics: when the name last opened the gate, 0 = never. */
    @Synchronized
    fun lastNameAtMillis(): Long = lastNameAtMillis

    companion object {
        const val DEFAULT_LISTEN_WINDOW_MILLIS = 8_000L
        const val DEFAULT_RESTORE_GRACE_MILLIS = 1_500L
        private const val RECENT_TEXT_LIMIT = 80

        /**
         * Latin spellings the transcription produces for the name, as whole
         * words so "jar" or a song lyric fragment cannot open the gate.
         */
        private val LATIN_NAME = Regex("""\bjarv(?:es|is|ish|us)\b""")

        /** Bengali spellings of জার্ভিস as transcribed. */
        private val BENGALI_NAMES = listOf("জার্ভিস", "জার্ভস", "জারভিস", "জারভস", "জার্বিস", "জার্বস")

        /** True when [text] calls Jarves by name, in Latin or Bengali script. */
        fun containsName(text: String): Boolean {
            if (text.isBlank()) return false
            val lower = text.lowercase()
            if (LATIN_NAME.containsMatchIn(lower)) return true
            return BENGALI_NAMES.any { lower.contains(it) }
        }
    }
}
