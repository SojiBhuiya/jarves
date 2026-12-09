package com.sojibhuiya.jarves.ui.home

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * 0.2.47: one-shot speech-to-text for the chat popup's mic button — the user
 * speaks once, the recognised text lands in the input field, nothing is sent
 * automatically. Same platform limits as the wake listener: it needs the
 * microphone, network, and the device's speech recognition service.
 *
 * Must be called on the main thread. Exactly one of [onResult] / [onError]
 * is called, at most once.
 */
object SpeechToText {

    fun recognizeOnce(
        context: Context,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onError("Speech recognition is not available on this device")
            return
        }
        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(appContext) }.getOrNull()
        if (recognizer == null) {
            onError("Could not start speech recognition")
            return
        }
        var finished = false
        fun finish(result: String?, error: String?) {
            if (finished) return
            finished = true
            runCatching { recognizer.cancel() }
            runCatching { recognizer.destroy() }
            if (result != null) onResult(result) else onError(error ?: "Speech recognition failed")
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onError(error: Int) {
                finish(null, "Speech recognition failed (error $error)")
            }

            override fun onResults(results: Bundle?) {
                val heard = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull { it.isNotBlank() }
                finish(heard, "Nothing was heard")
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        runCatching { recognizer.startListening(intent) }.onFailure {
            finish(null, "Could not start speech recognition")
        }
    }
}
