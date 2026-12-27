package com.sojibhuiya.jarves.ui.home

/** HOME commands handled deterministically before they reach the model. */
enum class HomeCommand {
    OPEN_CHAT,
    HIDE_CHAT,
    OPEN_SETTINGS,
    SLEEP
}

/** Parser for the HOME voice/text commands. */
object HomeCommandParser {
    /**
     * Returns null for ordinary conversation, preserving the existing command and chat paths.
     * English matching is case-insensitive and punctuation-insensitive; Bengali phrases are
     * matched as phrases because Java's \b regex boundaries do not work for Bengali text.
     */
    fun parse(raw: String): HomeCommand? {
        val text = normalize(raw)
        if (text.isBlank() || isNegated(text)) return null
        return when {
            containsAny(text, HIDE_CHAT_PHRASES) -> HomeCommand.HIDE_CHAT
            containsAny(text, OPEN_CHAT_PHRASES) -> HomeCommand.OPEN_CHAT
            containsAny(text, OPEN_SETTINGS_PHRASES) -> HomeCommand.OPEN_SETTINGS
            isSleepCommand(text) -> HomeCommand.SLEEP
            else -> null
        }
    }

    private val OPEN_CHAT_PHRASES = listOf(
        "chat box খোলো", "chat box খুলুন", "চ্যাট বক্স খোলো", "চ্যাট বক্স খুলুন",
        "chat box kholo", "chat box khulen", "open chat"
    )

    private val HIDE_CHAT_PHRASES = listOf(
        "chat box লুকাও", "chat box লুকান", "চ্যাট বক্স লুকাও", "চ্যাট বক্স লুকান",
        "chat box lukao", "chat box lukan", "hide chat"
    )

    private val OPEN_SETTINGS_PHRASES = listOf(
        "settings খোলো", "settings খুলুন", "সেটিংস খোলো", "সেটিংস খুলুন",
        "settings kholo", "settings khulen", "open settings"
    )

    private fun isSleepCommand(text: String): Boolean {
        val exactSleep = setOf(
            "sleep", "sleep please", "please sleep", "sleep jarves", "sleep jarvis",
            "please sleep jarves", "please sleep jarvis", "jarves sleep", "jarvis sleep",
            "hey jarves sleep", "hey jarvis sleep", "sleep mode", "sleep mode please",
            "sleep mode jarves", "sleep mode jarvis", "ghumao", "ghumao please",
            "bye jarves", "bye jarvis", "jarves bye", "jarvis bye", "hey jarves bye",
            "hey jarvis bye", "goodbye jarves", "goodbye jarvis", "ঘুমাও", "ghumao jarves",
            "ghumao jarvis"
        )
        if (exactSleep.any { phrase ->
            if (phrase.all { it.code < 128 }) matchesEnglishCommand(text, phrase) else text == phrase
        }) return true
        if (text == "ঘুমাও" || text.endsWith(" ঘুমাও") || text.startsWith("ঘুমাও ")) return true
        // The Bengali hyphen is removed by normalize(), so both spellings arrive as
        // "sleep mode এ যাও". Also accept the common Banglish transliteration.
        return text.contains("sleep mode এ যাও") ||
            text.contains("sleep mode e jao") || text.contains("sleep mode e jawa") ||
            text.contains("sleep mode-এ যাও")
    }

    private fun containsAny(text: String, phrases: List<String>): Boolean = phrases.any { phrase ->
        if (phrase.all { it.code < 128 }) matchesEnglishCommand(text, phrase) else text.contains(phrase)
    }

    /** Match a command, optionally decorated by a wake name or a polite request prefix/suffix. */
    private fun matchesEnglishCommand(text: String, phrase: String): Boolean {
        // Check the complete phrase first: "bye Jarves" itself is a command, and its
        // wake-name suffix must not be removed before that exact match is considered.
        if (text == phrase) return true
        val prefixes = listOf(
            "please ", "jarves ", "jarvis ", "hey jarves ", "hey jarvis ",
            "can you ", "could you ", "would you "
        )
        val suffixes = listOf(" please", " jarves", " jarvis")
        var candidate = text
        var changed = true
        while (changed) {
            changed = false
            for (prefix in prefixes) {
                if (candidate.startsWith(prefix)) {
                    candidate = candidate.removePrefix(prefix)
                    changed = true
                }
            }
            for (suffix in suffixes) {
                if (candidate.endsWith(suffix)) {
                    candidate = candidate.removeSuffix(suffix)
                    changed = true
                }
            }
        }
        return candidate == phrase
    }

    /** Do not turn a request such as "don't open chat" or "ঘুমাও না" into an action. */
    private fun isNegated(text: String): Boolean =
        text.contains(" না") || text.startsWith("না ") ||
            Regex("""\b(not|no|dont|do not|don t)\b""").containsMatchIn(text)

    private fun normalize(raw: String): String = raw
        .lowercase()
        .replace(Regex("[\\p{Punct}।?!]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/** The three visual states used by the new HOME core. */
enum class HomeCoreVisualState {
    LISTENING,
    SPEAKING,
    SLEEP_OFF
}

/** Colors and pill text are kept here so the state mapping is unit-testable without Android. */
data class HomeCoreVisualSpec(
    val coreColor: Long,
    val glowColor: Long,
    val pillColor: Long,
    val pillTextColor: Long,
    val pillText: String,
    val animatedPulse: Boolean,
    val pulseMillis: Int
)

/**
 * Maps the existing wake/live/voice states to the core. A live but non-speaking session is
 * shown as LISTENING (active/ready), while an explicit sleep request always wins. If the
 * listener is unavailable and there is no live session, the core is shown as SLEEP/OFF rather
 * than claiming that Jarves is listening.
 */
fun homeCoreVisualState(
    wakeState: WakeWordState,
    voiceState: AvatarVoiceState,
    connected: Boolean,
    connecting: Boolean,
    listeningAvailable: Boolean = true,
    sleepRequested: Boolean = false
): HomeCoreVisualState {
    if (sleepRequested) return HomeCoreVisualState.SLEEP_OFF
    val liveActive = connected || connecting || wakeState == WakeWordState.AWAKE
    val listeningActive = listeningAvailable &&
        (wakeState == WakeWordState.LISTENING || wakeState == WakeWordState.SILENCED)
    if (!liveActive && !listeningActive) return HomeCoreVisualState.SLEEP_OFF
    if (connected && voiceState == AvatarVoiceState.SPEAKING) {
        return HomeCoreVisualState.SPEAKING
    }
    return HomeCoreVisualState.LISTENING
}

fun homeCoreVisualSpec(state: HomeCoreVisualState): HomeCoreVisualSpec = when (state) {
    HomeCoreVisualState.LISTENING -> HomeCoreVisualSpec(
        coreColor = 0xFF35D6FFL,
        glowColor = 0xFF159DFFL,
        pillColor = 0xFF55BFFFL,
        pillTextColor = 0xFF55BFFFL,
        pillText = "LISTENING",
        animatedPulse = true,
        pulseMillis = 1800
    )
    HomeCoreVisualState.SPEAKING -> HomeCoreVisualSpec(
        coreColor = 0xFF66F2C2L,
        glowColor = 0xFF00C8A0L,
        pillColor = 0xFF66F2C2L,
        pillTextColor = 0xFF66F2C2L,
        pillText = "SPEAKING",
        animatedPulse = true,
        pulseMillis = 1200
    )
    HomeCoreVisualState.SLEEP_OFF -> HomeCoreVisualSpec(
        coreColor = 0xFF33414DL,
        glowColor = 0xFF1B252DL,
        pillColor = 0xFF707780L,
        pillTextColor = 0xFF707780L,
        pillText = "SLEEP",
        animatedPulse = false,
        pulseMillis = 1000
    )
}
