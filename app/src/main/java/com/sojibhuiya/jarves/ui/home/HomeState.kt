package com.sojibhuiya.jarves.ui.home

/**
 * 0.2.47: the new home page — state that is pure Kotlin, so it is unit-tested
 * here and the composables only render it.
 *
 * Nothing in this file touches Android: no Context, no views, no recogniser.
 * The wake-word behaviour is a state machine, NOT a hotword engine — there is
 * no on-device hotword detection in this app (see [WakeWordStateMachine]).
 */

/** Which home-page popup is open, if any. Only one popup opens at a time. */
enum class HomePopup {
    NONE,
    YOUR_WORLD,
    CHAT
}

/**
 * One item in the Your World feed. [demo] is true while the feed is a
 * placeholder: the real feed (memory + web search) is not connected yet, so
 * demo items must never be shown as real news.
 */
data class YourWorldItem(
    val title: String,
    val summary: String,
    val url: String? = null,
    val demo: Boolean = true
)

/**
 * 0.2.47: placeholder feed — three clearly-marked demo items. The real feed
 * (three picks from the user's memory/interests, refreshed daily) comes later;
 * until then the dialog labels every item DEMO and no item opens a browser.
 */
fun demoYourWorldItems(): List<YourWorldItem> = listOf(
    YourWorldItem(
        title = "Saree trends (demo)",
        summary = "Demo item — the real feed is not connected yet. " +
            "Example: silk and jamdani sarees trending this week."
    ),
    YourWorldItem(
        title = "Meta ads news (demo)",
        summary = "Demo item — the real feed is not connected yet. " +
            "Example: what changed in Ads Manager this week."
    ),
    YourWorldItem(
        title = "Your World tip (demo)",
        summary = "Demo item — the real feed is not connected yet. " +
            "Example: a short pick from your own memory."
    )
)

/** All http/https links inside a chat message, in order, duplicates removed. */
fun extractLinks(text: String): List<String> {
    val regex = Regex("""https?://[^\s)>\]"]+""")
    return regex.findAll(text).map { it.value.trimEnd('.', ',', ';', '!') }.distinct().toList()
}

/**
 * 0.2.47: the wake-word state machine.
 *
 * Honest limits, read before believing any "always listening" claim:
 * - There is NO on-device hotword engine in this app (no Porcupine, no
 *   system VoiceInteractionService). Listening for the name is done by the
 *   [WakeWordListener], which runs Android's SpeechRecognizer in a loop while
 *   the app is in the foreground — it needs the microphone, network, and the
 *   device's recognition service, and it costs battery while it runs.
 * - SLEEPING means the microphone is off entirely: the app just opened, or
 *   the app left the foreground, or the user left the app. Nothing can wake
 *   Jarves from SLEEPING — the user taps the avatar to talk instead.
 * - LISTENING means the wake listener is running and Jarves is silent.
 * - AWAKE means a live voice session is running.
 * - SILENCED means the user told Jarves to be quiet ("চুপ থাকো" or similar):
 *   the live session is stopped and the listener keeps running, so only the
 *   name wakes Jarves again — it never speaks first.
 */
enum class WakeWordState {
    SLEEPING,
    LISTENING,
    AWAKE,
    SILENCED
}

class WakeWordStateMachine(initial: WakeWordState = WakeWordState.SLEEPING) {

    var state: WakeWordState = initial
        private set

    /** The app opened on Home: start listening for the name. */
    fun onAppOpened() {
        if (state == WakeWordState.SLEEPING) state = WakeWordState.LISTENING
    }

    /** The name was heard while listening (or while silenced): wake up. */
    fun onNameHeard() {
        if (state == WakeWordState.LISTENING || state == WakeWordState.SILENCED) {
            state = WakeWordState.AWAKE
        }
    }

    /** A live session connected, however it started (name, avatar tap): awake. */
    fun onSessionStarted() {
        if (state == WakeWordState.LISTENING || state == WakeWordState.SILENCED) {
            state = WakeWordState.AWAKE
        }
    }

    /** The user told Jarves to be quiet: stop speaking, keep listening for the name. */
    fun onSilenceCommand() {
        if (state == WakeWordState.AWAKE || state == WakeWordState.LISTENING) {
            state = WakeWordState.SILENCED
        }
    }

    /** A live session ended on its own: back to listening for the name. */
    fun onSessionEnded() {
        if (state == WakeWordState.AWAKE) state = WakeWordState.LISTENING
    }

    /** The app left the foreground or was closed: microphone off, nothing listens. */
    fun onAppExited() {
        state = WakeWordState.SLEEPING
    }

    /** True while the wake listener should be running (foreground, no live session). */
    fun shouldListen(): Boolean =
        state == WakeWordState.LISTENING || state == WakeWordState.SILENCED

    companion object {
        private val WAKE_WORDS = listOf("jarves", "jarvis", "জার্ভিস", "জারভিস")

        private val SILENCE_PHRASES = listOf(
            "চুপ থাকো", "চুপ করো", "চুপ থাক", "চুপ কর", "চুপ",
            "থামো", "কথা বলো না", "আর কথা বলো না", "আর বলো না",
            "be quiet", "stay quiet", "stop talking", "quiet please", "please be quiet"
        )

        /**
         * True when the text calls Jarves by name. ASCII words match on word
         * boundaries ("jarves" must not match inside another word); Bengali
         * words use a plain contains, because `\b` is ASCII-only in Java
         * regex and never matches at a Bengali word edge.
         */
        fun containsWakeWord(text: String): Boolean {
            val lower = text.lowercase()
            return WAKE_WORDS.any { word ->
                if (word.all { it.code < 128 }) {
                    Regex("""\b${Regex.escape(word)}\b""").containsMatchIn(lower)
                } else {
                    lower.contains(word)
                }
            }
        }

        /** True when the text tells Jarves to be quiet. */
        fun containsSilenceCommand(text: String): Boolean {
            val lower = text.lowercase()
            return SILENCE_PHRASES.any { phrase -> lower.contains(phrase) }
        }

        /**
         * What one stretch of user speech means for the state machine.
         * A silence command wins over the name: "Jarves, চুপ থাকো" is an
         * order to be quiet, not a wake-up.
         */
        fun classifyUserSpeech(text: String): WakeWordSpeech {
            if (text.isBlank()) return WakeWordSpeech.NOTHING
            if (containsSilenceCommand(text)) return WakeWordSpeech.SILENCE_COMMAND
            if (containsWakeWord(text)) return WakeWordSpeech.NAME_CALLED
            return WakeWordSpeech.NOTHING
        }
    }
}

enum class WakeWordSpeech {
    NOTHING,
    NAME_CALLED,
    SILENCE_COMMAND
}
