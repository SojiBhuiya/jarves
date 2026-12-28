package com.sojibhuiya.jarves.ui.home

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * 0.2.47: listens for Jarves' name while the app is on the Home screen.
 *
 * This is NOT always-on hotword detection. Android's SpeechRecognizer runs in
 * a restart loop: it listens for one utterance, reports what it heard, and
 * starts again. It needs the microphone, network, and the device's speech
 * recognition service (usually the Google app); without those it reports
 * itself unavailable and the home page falls back to tap-to-talk. It also
 * costs battery while it runs, which is why it only runs on Home, only while
 * no live voice session is active, and never after the app leaves the
 * foreground.
 *
 * All SpeechRecognizer calls happen on the main thread, as the platform
 * requires. Callbacks run on the main thread too, so the caller can touch
 * Compose state directly.
 *
 * 0.2.48: only one SpeechRecognizer may hold the mic. The listener is
 * stopped synchronously before a live session starts (MainActivity calls
 * stop() first thing in startLive) and while the chat popup's mic is on
 * (MainActivity pauses it via chatMicActive) — otherwise the chat mic hears
 * nothing (ERROR_NO_MATCH) and the live voice comes through choppy.
 *
 * 0.2.51: the mic on/off beep must not repeat. The restart loop creates a
 * new recogniser every few seconds in a quiet room, and each
 * startListening() makes the recognition service play its mic-on beep —
 * so the user hears the beep again and again. The beep streams (MUSIC +
 * SYSTEM) are muted around each start and restored a moment later (see
 * [MicBeepMute]); the mute is always restored on stop(), so the streams
 * can never be left muted. Muting changes nothing about what the
 * recogniser hears — it still hears "Jarves" exactly as before.
 *
 * 0.2.52: the 0.2.51 mute did NOT silence the beep on the user's vivo
 * phone. Two causes are covered now: the beep stream varies by ROM, so
 * NOTIFICATION is muted too (the stream vivo's system sounds use), and
 * the mute window grows to 2 s, because on a slow phone the service can
 * start — and beep — after the old 1 s window had already restored the
 * streams. Deliberately NOT muted: VOICE_CALL (muting it would chop an
 * active phone call's audio, and a UI beep never plays on it) and ALARM
 * (the beep is not an alarm; muting it could silence a real alarm).
 * The restore is also re-armed on every start, so a fast restart can
 * no longer let an older restore fire in the middle of a new start.
 *
 * 0.0.123: in addition to name detection, [onSpeech] exposes each recognised utterance so
 * HOME commands work without requiring the name. A command consumed by the caller suppresses
 * the name-to-live action for that utterance; ordinary name-only speech keeps the old behavior.
 *
 * 0.2.55 (Claude review + the user's own phone test 0): the beep is on
 * the MEDIA (MUSIC) stream — media volume 0 silenced it completely, and
 * the ring volume only rose by itself inside the app when a session
 * started (the service touching volumes, not the beep's stream). So the
 * 2 s fixed window was the failure: the service starts asynchronously
 * and beeped after the window had already restored the streams. Now
 * the mute is HELD until onReadyForSpeech fires (or result/error/
 * timeout), with a 5 s fallback, and each mute attempt logs whether
 * the streams actually muted (isStreamMute) into Diagnostics.
 */
class WakeWordListener(
    context: Context,
    // 0.0.129: the user-chosen assistant name, read fresh each utterance
    // so renaming her changes the wake call ("Hello <name>") at once.
    private val assistantName: () -> String = { "" },
    private val onWakeWord: () -> Unit,
    private val onUnavailable: (String) -> Unit,
    /** Return true when the caller consumed an utterance as a deterministic command. */
    private val onSpeech: (String) -> Boolean = { false }
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val beepMute = MicBeepMute()
    // 0.2.55: how long the mute is HELD — pure decision logic, tested in
    // MicBeepMuteTest. The mute is held from a listen start until the
    // session is actually ready, because the service starts (and beeps)
    // asynchronously: the old fixed 2 s window restored the streams
    // before the beep played on the user's phone.
    private val beepMuteHold = BeepMuteHold()
    // 0.2.55: the pending beep-stream restore, re-armed on every start so
    // a fast restart cannot let an older restore fire mid-start. It is
    // only the FALLBACK now: the mute is released when onReadyForSpeech
    // fires, and this fires after 5 s only if ready never comes.
    private val beepMuteFallbackRunnable = Runnable {
        beepMuteHold.onFallbackTimeout()
        restoreBeepStreams()
    }
    /** Last mute attempt's per-stream result, for Diagnostics. */
    private var lastMuteCheck = "no mute yet"

    /** Diagnostics line (Settings → Advanced): is the mute held now, and
     * did each stream actually mute the last time it was tried. */
    fun beepMuteStatus(): String =
        "beep mute: ${if (beepMute.isMuted) "held" else "released"} | $lastMuteCheck"
    private var recognizer: SpeechRecognizer? = null
    // 0.0.130: ONE continuous mic session in sleep. The old
    // SpeechRecognizer restart loop turned the phone mic on-off-on-off
    // every few seconds in a quiet room. Now a single AudioRecord session
    // stays open and only watches loudness (VAD); recognition runs once,
    // only after actual speech is heard. Quiet room = mic stays steadily
    // on, no flicker, no beep, and the loudness check is a few arithmetic
    // ops per 100 ms, so battery cost is the mic itself, not a model.
    @Volatile private var vadRecord: AudioRecord? = null
    @Volatile private var vadThread: Thread? = null
    private var running = false
    private var reportedUnavailable = false
    private var consecutiveErrors = 0

    /** Starts the listen loop. Safe to call twice; does nothing when already running. */
    fun start() {
        if (running) return
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            reportUnavailableOnce("Speech recognition is not available on this device")
            return
        }
        running = true
        consecutiveErrors = 0
        startVad()
    }

    /** Continuous loudness watch; triggers one recognition on speech. */
    private fun startVad() {
        if (!running || vadThread?.isAlive == true) return
        val thread = Thread {
            val rate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) { mainHandler.post { reportUnavailableOnce("শোনা যাচ্ছে না — core-এ ট্যাপ করে কথা বলো") }; return@Thread }
            val record = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf, rate / 5)
                )
            }.getOrNull()
            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { record?.release() }
                mainHandler.post { if (running) startListening() }
                return@Thread
            }
            vadRecord = record
            runCatching { record.startRecording() }
            val buf = ShortArray(rate / 10) // 100 ms frames
            var noiseFloor = 120.0
            var speechFrames = 0
            while (running && vadRecord === record) {
                val read = runCatching { record.read(buf, 0, buf.size) }.getOrDefault(-1)
                if (read <= 0) break
                var sum = 0.0
                for (i in 0 until read) { val v = buf[i].toDouble(); sum += v * v }
                val rms = kotlin.math.sqrt(sum / read)
                val threshold = maxOf(noiseFloor * 3.0, 450.0)
                if (rms > threshold) {
                    speechFrames++
                    if (speechFrames >= 3) {
                        // Real speech: hand the mic to one recognition pass.
                        vadRecord = null
                        runCatching { record.stop() }
                        runCatching { record.release() }
                        mainHandler.post { if (running) startListening() }
                        return@Thread
                    }
                } else {
                    speechFrames = 0
                    noiseFloor = noiseFloor * 0.95 + rms * 0.05
                }
            }
            runCatching { record.stop() }
            runCatching { record.release() }
            if (vadRecord === record) vadRecord = null
        }
        thread.isDaemon = true
        vadThread = thread
        thread.start()
    }

    private fun stopVad() {
        val record = vadRecord
        vadRecord = null
        runCatching { record?.stop() }
        runCatching { record?.release() }
        vadThread = null
    }

    /** Stops the loop and releases the recogniser. Safe to call when stopped. */
    fun stop() {
        running = false
        stopVad()
        // 0.2.51: the beep streams are always restored here, before the
        // pending unmute callback is removed — otherwise a stop mid-listen
        // could leave them muted.
        beepMuteHold.onStopped()
        releaseBeepMute()
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    fun isRunning(): Boolean = running

    private fun reportUnavailableOnce(message: String) {
        if (!reportedUnavailable) {
            reportedUnavailable = true
            onUnavailable(message)
        }
    }

    private fun startListening() {
        if (!running) return
        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(appContext) }.getOrNull()
        if (recognizer == null) {
            beepMuteHold.onListenEnded()
            releaseBeepMute()
            running = false
            reportUnavailableOnce("Could not start speech recognition")
            return
        }
        this.recognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                // 0.2.55: the session is actually ready — the beep already
                // played (muted). Release the mute now instead of after a
                // fixed window: the old 2 s timer fired before the async
                // start on the user's phone, so the beep played unmuted.
                beepMuteHold.onReadyForSpeech()
                releaseBeepMute()
            }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                // 0.2.55: this listen ended — release the mute (it is
                // re-muted by restartDelayed for the next listen).
                beepMuteHold.onListenEnded()
                releaseBeepMute()
                // 0.2.48: stopped mid-utterance (a live session or the chat
                // mic took the mic) — destroy the recogniser at once so it
                // stops holding the microphone; merely returning would leave
                // it listening until its own timeout and chop the live audio.
                if (!running) {
                    destroyCurrent()
                    return
                }
                // No speech / no match: the room was just quiet — listen again.
                // Other errors: back off briefly, then listen again. Five
                // failures in a row means the service is really down.
                consecutiveErrors++
                val quiet = error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                if (!quiet && consecutiveErrors >= MAX_CONSECUTIVE_ERRORS) {
                    releaseBeepMute()
                    running = false
                    reportUnavailableOnce("শোনা যাচ্ছে না — core-এ ট্যাপ করে কথা বলো")
                    return
                }
                // 0.0.130: back to the continuous loudness watch — no
                // recogniser restart loop, so no mic on-off flicker.
                destroyCurrent()
                startVad()
            }

            override fun onResults(results: Bundle?) {
                // 0.2.55: this listen ended — release the mute (it is
                // re-muted by restartDelayed for the next listen).
                beepMuteHold.onListenEnded()
                releaseBeepMute()
                // 0.2.48: stopped while a result arrived — free the mic at
                // once instead of restarting the loop behind the session.
                if (!running) {
                    destroyCurrent()
                    return
                }
                consecutiveErrors = 0
                checkResults(results)
                if (running) { destroyCurrent(); startVad() }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                checkResults(partialResults)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        // 0.2.51: mute the beep streams around the start — the recognition
        // service plays its mic-on beep as it starts listening, and this
        // loop restarts every few seconds in a quiet room, so without the
        // mute the beep repeats forever. Restored a moment later, so
        // nothing else the user hears is affected for long.
        muteBeepStreams()
        beepMuteHold.onListenStarted()
        runCatching { recognizer.startListening(intent) }.onFailure {
            beepMuteHold.onListenEnded()
            releaseBeepMute()
            running = false
            reportUnavailableOnce("Could not start speech recognition")
        }
        // 0.2.55: re-arm the FALLBACK on every start — it fires only if
        // onReadyForSpeech never comes (5 s), not as the restore itself.
        mainHandler.removeCallbacks(beepMuteFallbackRunnable)
        mainHandler.postDelayed(beepMuteFallbackRunnable, BEEP_MUTE_FALLBACK_MILLIS)
    }

    /**
     * 0.2.51: mute the streams the recognition beep plays on. The beep is
     * played by the recognition service, not by this app — muting the
     * streams is the only way to silence it, and it does not affect what
     * the recogniser hears.
     * 0.2.52: NOTIFICATION joins MUSIC + SYSTEM — the beep stream varies
     * by ROM, and the 0.2.51 pair did not silence it on this vivo phone.
     * VOICE_CALL and ALARM are deliberately NOT muted (see the class
     * comment): one would chop a live call, the other could silence a
     * real alarm, and a UI beep plays on neither.
     */
    private fun muteBeepStreams() {
        if (!beepMute.mute()) return
        // 0.2.92: STREAM_MUSIC is deliberately NOT muted any more.
        // Jarves speaks on the music stream (USAGE_MEDIA since 0.2.92), so
        // muting it silenced Jarves himself — the 0.2.91 phone test heard
        // "phone volume 100% but Jarves is very quiet" — and on a ROM that
        // implements mute by remembering and restoring an index, this pair is
        // a second writer of the very stream the volume command tries to
        // change. The recogniser's beep plays on the system/notification
        // stream, which is what is muted here.
        audioManager?.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
        audioManager?.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0)
        // 0.2.55: record whether each mute actually took effect — the
        // 0.2.51/0.2.52 mute did nothing on the user's vivo phone and
        // nothing logged it, so the failure was invisible. Shown in
        // Diagnostics (Settings → Advanced) via beepMuteStatus().
        lastMuteCheck = audioManager?.let { am ->
            "MUSIC(dial only)=${am.isStreamMute(AudioManager.STREAM_MUSIC)} " +
                "SYSTEM=${am.isStreamMute(AudioManager.STREAM_SYSTEM)} " +
                "NOTIF=${am.isStreamMute(AudioManager.STREAM_NOTIFICATION)}"
        } ?: "(no AudioManager)"
    }

    /**
     * 0.2.55: release the beep mute. Always removes the fallback first,
     * so a stale fallback can never restore a NEW listen's mute early.
     * Idempotent through [MicBeepMute]: a second release is a no-op.
     */
    private fun releaseBeepMute() {
        mainHandler.removeCallbacks(beepMuteFallbackRunnable)
        restoreBeepStreams()
    }

    private fun restoreBeepStreams() {
        if (!beepMute.unmute()) return
        // 0.2.92: nothing to restore on STREAM_MUSIC — it is never muted here.
        audioManager?.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
        audioManager?.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0)
    }

    private fun checkResults(results: Bundle?) {
        if (!running) return
        val heard = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        var commandHandled = false
        // Commands get priority over the name: "Jarves, sleep" must sleep rather than start a
        // live session merely because the name is present. Partial results use the same path.
        for (text in heard) {
            if (!running) return
            if (onSpeech(text)) commandHandled = true
        }
        if (!running || commandHandled) return
        if (heard.any { HomeCommandParser.isWakeCall(it, assistantName()) }) {
            stop()
            onWakeWord()
        }
    }

    /** Cancels and destroys the recogniser in flight, freeing the mic now. */
    private fun destroyCurrent() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }


    companion object {
        private const val MAX_CONSECUTIVE_ERRORS = 5
        /**
         * Fallback: how long the beep streams stay muted if
         * onReadyForSpeech never fires. 0.2.55: the mute is normally
         * released when the session is actually ready — a fixed window
         * restored the streams before the async start on the user's
         * phone, so the beep played unmuted. 5 s only bounds a stuck
         * start; music dips for up to 5 s per restart cycle in that case.
         * There is no public no-beep API for SpeechRecognizer.
         */
        private const val BEEP_MUTE_FALLBACK_MILLIS = 5000L
    }
}
