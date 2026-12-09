package com.sojibhuiya.jarves.ui.home

import android.content.Context
import android.content.Intent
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
 */
class WakeWordListener(
    context: Context,
    private val onWakeWord: () -> Unit,
    private val onUnavailable: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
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
        startListening()
    }

    /** Stops the loop and releases the recogniser. Safe to call when stopped. */
    fun stop() {
        running = false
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
            running = false
            reportUnavailableOnce("Could not start speech recognition")
            return
        }
        this.recognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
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
                    running = false
                    reportUnavailableOnce("শোনা যাচ্ছে না — avatar-এ ট্যাপ করে কথা বলো")
                    return
                }
                restartDelayed(if (quiet) 0L else RESTART_DELAY_MILLIS)
            }

            override fun onResults(results: Bundle?) {
                // 0.2.48: stopped while a result arrived — free the mic at
                // once instead of restarting the loop behind the session.
                if (!running) {
                    destroyCurrent()
                    return
                }
                consecutiveErrors = 0
                checkResults(results)
                if (running) restartDelayed(0L)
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
        runCatching { recognizer.startListening(intent) }.onFailure {
            running = false
            reportUnavailableOnce("Could not start speech recognition")
        }
    }

    private fun checkResults(results: Bundle?) {
        if (!running) return
        val heard = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        if (heard.any { WakeWordStateMachine.containsWakeWord(it) }) {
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

    private fun restartDelayed(delayMillis: Long) {
        destroyCurrent()
        if (!running) return
        mainHandler.postDelayed({ if (running) startListening() }, delayMillis)
    }

    companion object {
        private const val RESTART_DELAY_MILLIS = 500L
        private const val MAX_CONSECUTIVE_ERRORS = 5
    }
}
