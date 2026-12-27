package com.sojibhuiya.jarves.ui.home

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * 0.2.48: what went wrong with one-shot speech-to-text, in words the user
 * can act on. The raw platform error ("Speech recognition failed (error 7)")
 * never reaches the screen any more.
 */
enum class SpeechErrorKind {
    /** Nothing was heard (ERROR_NO_MATCH / ERROR_SPEECH_TIMEOUT) — worth one retry. */
    NO_MATCH,
    /** The recognition service is busy, offline, or missing. */
    UNAVAILABLE,
    /** Anything else — a plain retry is the only sensible advice. */
    OTHER
}

data class SpeechError(
    val kind: SpeechErrorKind,
    /** Friendly Bengali message for the screen. */
    val message: String
) {
    /** True when hearing nothing — the caller retries once, then shows [message]. */
    val retryable: Boolean get() = kind == SpeechErrorKind.NO_MATCH
}

/**
 * 0.2.47: one-shot speech-to-text for the chat popup's mic button — the user
 * speaks once, the recognised text lands in the input field, nothing is sent
 * automatically. Same platform limits as the wake listener: it needs the
 * microphone, network, and the device's speech recognition service.
 *
 * 0.2.48: the caller must stop the wake-word listener BEFORE calling this
 * (MainActivity does it in onChatMicStart) — two SpeechRecognizers cannot
 * share the mic, and the second one hears nothing (ERROR_NO_MATCH).
 *
 * 0.2.57: [languageTag] is the BCP-47 language the recogniser listens in
 * (default "bn-BD"). With no EXTRA_LANGUAGE the recogniser defaulted to
 * English, so Bengali speech came back as English words ("Toledo Escape key
 * Corbin"). The caller passes the user's chosen chat-mic language.
 *
 * Must be called on the main thread. Exactly one of [onResult] / [onError]
 * is called, at most once.
 */
object SpeechToText {

    private var cancelCurrent: (() -> Unit)? = null

    /** Cancels the active one-shot recognizer, if any. Call on the main thread; safe to repeat. */
    fun cancelAll() {
        val cancellation = cancelCurrent
        cancelCurrent = null
        cancellation?.invoke()
    }

    fun recognizeOnce(
        context: Context,
        languageTag: String = "bn-BD",
        onResult: (String) -> Unit,
        onError: (SpeechError) -> Unit
    ) {
        val appContext = context.applicationContext
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onError(
                SpeechError(
                    SpeechErrorKind.UNAVAILABLE,
                    "শোনার ব্যবস্থা এই ফোনে নেই — লিখে পাঠাও"
                )
            )
            return
        }
        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(appContext) }.getOrNull()
        if (recognizer == null) {
            onError(
                SpeechError(
                    SpeechErrorKind.UNAVAILABLE,
                    "মাইক চালু করা যায়নি — আবার চেষ্টা করো"
                )
            )
            return
        }
        var finished = false
        val cancellation: () -> Unit = {
            if (!finished) {
                finished = true
                runCatching { recognizer.cancel() }
                runCatching { recognizer.destroy() }
            }
        }
        cancelCurrent = cancellation
        fun finish(result: String?, error: SpeechError?) {
            if (finished) return
            finished = true
            if (cancelCurrent === cancellation) cancelCurrent = null
            runCatching { recognizer.cancel() }
            runCatching { recognizer.destroy() }
            if (result != null) {
                onResult(result)
            } else {
                onError(error ?: SpeechError(SpeechErrorKind.OTHER, "আবার চেষ্টা করো"))
            }
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onError(error: Int) {
                finish(null, mapError(error))
            }

            override fun onResults(results: Bundle?) {
                val heard = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull { it.isNotBlank() }
                finish(
                    heard,
                    SpeechError(
                        SpeechErrorKind.NO_MATCH,
                        "শুনতে পাইনি, আবার বলো"
                    )
                )
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        runCatching { recognizer.startListening(intent) }.onFailure {
            finish(
                null,
                SpeechError(
                    SpeechErrorKind.UNAVAILABLE,
                    "মাইক চালু করা যায়নি — আবার চেষ্টা করো"
                )
            )
        }
    }

    /**
     * Platform error codes become friendly Bengali. ERROR_NO_MATCH (7) and
     * ERROR_SPEECH_TIMEOUT (6) mean "nothing was heard" — the chat popup
     * retries those once before showing the message.
     */
    fun mapError(error: Int): SpeechError = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechError(
            SpeechErrorKind.NO_MATCH,
            "শুনতে পাইনি, আবার বলো"
        )
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER -> SpeechError(
            SpeechErrorKind.UNAVAILABLE,
            "শোনার সার্ভিসে সমস্যা — একটু পরে আবার চেষ্টা করো"
        )
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechError(
            SpeechErrorKind.UNAVAILABLE,
            "মাইক্রোফোনের অনুমতি দিন, তারপর আবার চেষ্টা করো"
        )
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SpeechError(
            SpeechErrorKind.UNAVAILABLE,
            "মাইক এখন ব্যস্ত — একটু পরে আবার চেষ্টা করো"
        )
        else -> SpeechError(
            SpeechErrorKind.OTHER,
            "আবার চেষ্টা করো"
        )
    }
}
