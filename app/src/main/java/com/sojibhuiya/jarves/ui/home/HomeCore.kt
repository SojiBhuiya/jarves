package com.sojibhuiya.jarves.ui.home

/** HOME commands handled deterministically before they reach the model. */
enum class HomeCommand {
    OPEN_CHAT,
    HIDE_CHAT,
    OPEN_SETTINGS,
    CLOSE_SETTINGS,
    SLEEP
}

/** Parser for the HOME voice/text commands. */
object HomeCommandParser {
    /**
     * Returns null for ordinary conversation, preserving the existing command and chat paths.
     * English matching is case-insensitive and punctuation-insensitive; Bengali phrases are
     * matched as phrases because Java's \b regex boundaries do not work for Bengali text.
     */
    fun parse(
        raw: String,
        assistantName: String = "",
        chatOpen: Boolean = false,
        settingsOpen: Boolean = false
    ): HomeCommand? {
        // 0.0.128: judge only the tail of the buffered utterance. Earlier
        // speech in the buffer (e.g. a "না" two sentences ago) used to veto
        // a clear close command, so the model answered "closed" aloud while
        // nothing on screen changed.
        val words = normalize(raw).split(" ").filter { it.isNotBlank() }
        // 0.0.130: trailing particles ("বন্ধ করো তো", "close করো please") must
        // not defeat the command — strip them before matching.
        val trimmed = words.dropLastWhile { it in setOf("তো", "please", "প্লিজ", "pls") }
        val text = trimmed.takeLast(8).joinToString(" ")
        if (text.isBlank() || isNegated(text) || text.startsWith("how ") || text.contains("কীভাবে") || text.contains("কিভাবে")) return null
        // 0.0.128: with chat/Settings already open, a bare "বন্ধ করো" /
        // "close করো" / "এটা বন্ধ করো" clearly means that screen.
        // Named close wins for its own screen ("settings close করো" while
        // chat is open still closes Settings, not the front window).
        if (isCloseSettings(text)) return HomeCommand.CLOSE_SETTINGS
        if (containsAny(text, HIDE_CHAT_PHRASES) || isHideChat(text)) return HomeCommand.HIDE_CHAT
        // Plain "close করো" closes the window in front: Settings is a full
        // screen over Home, so it wins if both flags are somehow set.
        if (settingsOpen && isBareClose(text)) return HomeCommand.CLOSE_SETTINGS
        if (chatOpen && isBareClose(text)) return HomeCommand.HIDE_CHAT
        return when {
            containsAny(text, HIDE_CHAT_PHRASES) || isHideChat(text) -> HomeCommand.HIDE_CHAT
            containsAny(text, OPEN_CHAT_PHRASES) || isOpenChat(text) -> HomeCommand.OPEN_CHAT
            isCloseSettings(text) -> HomeCommand.CLOSE_SETTINGS
            containsAny(text, OPEN_SETTINGS_PHRASES) || isOpenSettings(text) -> HomeCommand.OPEN_SETTINGS
            isSleepCommand(text, assistantName) -> HomeCommand.SLEEP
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

    // 0.0.125: Sojeeb says it mixed, e.g. "chat open করো" / "settings open করো",
    // and plain "চ্যাট খোলো" / "সেটিং খোলো" — token match, not exact phrases.
    private fun isOpenChat(text: String): Boolean {
        val subject = text.contains("chat") || text.contains("চ্যাট")
        val verb = listOf("open", "opin", "ওপেন", "ওপিন", "খোলো", "খুলো", "খুলুন", "kholo", "khulo", "on করো", "চালু")
            .any { text.contains(it) }
        return subject && verb
    }
    private fun isHideChat(text: String): Boolean {
        val subject = text.contains("chat") || text.contains("চ্যাট")
        val verb = listOf("hide", "close", "ক্লোজ", "লুকাও", "লুকান", "বন্ধ", "lukao", "bondho", "সরাও", "অফ করো", "off করো", "বন্ধ করে")
            .any { text.contains(it) }
        return subject && verb
    }

    private fun isBareClose(text: String): Boolean {
        // 0.0.130: his plain forms — "close করো", "ক্লোজ করে দাও",
        // "close করে দাও", "বন্ধ করে ফেলো", "close it" — all mean the
        // front window. 0.0.129 only matched some, so the model answered.
        val verbs = listOf(
            "বন্ধ করো", "বন্ধ করে দাও", "বন্ধ করে ফেলো", "বন্ধ করে", "বন্ধ",
            "close করো", "close করে দাও", "close করে ফেলো", "close it", "close this", "close",
            "ক্লোজ করো", "ক্লোজ করে দাও", "ক্লোজ করে ফেলো", "ক্লোজ",
            "লুকাও", "সরাও", "সরিয়ে দাও", "অফ করো", "off করো", "hide", "back",
            "ফিরে যাও", "বের হও", "বের করে দাও", "হটাও"
        )
        return verbs.any { text == it || text.endsWith(" $it") }
    }
    private fun isOpenSettings(text: String): Boolean {
        val subject = text.contains("settings") || text.contains("setting") ||
            text.contains("সেটিংস") || text.contains("সেটিং")
        val verb = listOf("open", "opin", "ওপেন", "ওপিন", "খোলো", "খুলো", "খুলুন", "kholo", "khulo", "on করো", "চালু", "দেখাও")
            .any { text.contains(it) }
        return subject && verb
    }

    private fun isCloseSettings(text: String): Boolean {
        val subject = text.contains("settings") || text.contains("setting") ||
            text.contains("সেটিংস") || text.contains("সেটিং")
        val verb = listOf("close", "ক্লোজ", "hide", "বন্ধ", "লুকাও", "লুকান", "bondho", "থেকে বের", "back", "ফিরে", "অফ করো", "off করো", "বন্ধ করে")
            .any { text.contains(it) }
        return subject && verb
    }

    private fun isSleepCommand(text: String, assistantName: String = ""): Boolean {
        // 0.0.127: sleep accepts the user-chosen assistant name (e.g. "Bye Maya",
        // "বাই মায়া", "Maya ঘুমাও") as well as the old Jarves/Jarvis forms.
        val name = normalize(assistantName)
        if (name.isNotBlank()) {
            // 0.0.130: "Bye bye Maya" / "বাই বাই মায়া" sometimes slept,
            // sometimes not — cover doubled bye and Bengali sleep verbs,
            // with Maya/মায়া aliases either way the name was typed.
            val aliases = if (name in setOf("maya", "মায়া", "মায়া")) listOf("maya", "মায়া", "মায়া") else listOf(name)
            val named = aliases.flatMap { n -> listOf(
                "bye $n", "bye bye $n", "goodbye $n", "good bye $n", "$n bye", "$n bye bye",
                "sleep $n", "$n sleep", "বাই $n", "বাই বাই $n", "$n বাই",
                "$n ঘুমাও", "ঘুমাও $n", "$n ঘুমিয়ে যাও", "$n ঘুমাতে যাও", "ঘুমিয়ে যাও $n"
            ) }
            if (named.any { text == it || text.endsWith(" $it") || text.startsWith("$it ") }) return true
        }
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
        // 0.0.126: Bengali transcription of bye/sleep + name, and command at the
        // end of a longer buffered utterance ("... bye jarves").
        val byeNames = listOf("bye jarves", "bye jarvis", "বাই জার্ভিস", "বাই জারভিস", "বাই জার্ভেস",
            "বাই জার্ভিস", "goodbye jarves", "goodbye jarvis")
        if (byeNames.any { text == it || text.endsWith(" $it") }) return true
        if (listOf("sleep mode", "স্লিপ মোড", "ঘুমিয়ে যাও", "ঘুমাতে যাও", "ঘুমিয়ে পড়ো").any { text.contains(it) }) return true
        if (listOf("bye bye jarves", "bye bye jarvis", "বাই বাই জার্ভিস", "বাই বাই জারভিস").any { text == it || text.endsWith(" $it") }) return true
        // The Bengali hyphen is removed by normalize(), so both spellings arrive as
        // "sleep mode এ যাও". Also accept the common Banglish transliteration.
        return text.contains("sleep mode এ যাও") ||
            text.contains("sleep mode e jao") || text.contains("sleep mode e jawa") ||
            text.contains("sleep mode-এ যাও")
    }

    /**
     * 0.0.129: waking from in-app sleep by calling the user-chosen name:
     * "Hello Maya", "হ্যালো মায়া", "Hi Maya", or the name alone. The name is
     * dynamic — whatever Sojeeb set — with Maya/মায়া aliases when it is Maya,
     * because the recogniser may transcribe the Bengali name either way.
     */
    fun isWakeCall(raw: String, assistantName: String = ""): Boolean {
        val text = normalize(raw)
        if (text.isBlank() || isNegated(text)) return false
        val name = normalize(assistantName).ifBlank { "maya" }
        val names = mutableSetOf(name)
        if (name == "maya" || name == "মায়া" || name == "মায়া") {
            names += listOf("maya", "মায়া", "মায়া", "মাইয়া")
        }
        val greetings = listOf("hello", "hi", "hey", "হ্যালো", "হেলো", "হাই")
        return names.any { n ->
            text == n || text.endsWith(" $n") &&
                greetings.any { g -> text == "$g $n" || text.endsWith(" $g $n") } ||
                greetings.any { g -> text == "$g $n" }
        }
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
    private fun isNegated(text: String): Boolean {
        if (Regex("""\b(not|dont|do not|don t)\b""").containsMatchIn(text)) return true
        // "বন্ধ করো না" / "ঘুমাও না" negates; a leading "না, বন্ধ করো" does not.
        return text.endsWith(" না") || text.contains(" করো না") || text.contains(" খোলো না")
    }

    private fun normalize(raw: String): String = raw
        .lowercase()
        .replace(Regex("[\\p{Punct}।?!]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/** The three visual states used by the new HOME core. */
enum class HomeCoreVisualState {
    CONNECTING,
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
    val helperText: String,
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
    if (connecting && !connected) return HomeCoreVisualState.CONNECTING
    return HomeCoreVisualState.LISTENING
}

fun homeCoreVisualSpec(state: HomeCoreVisualState, assistantName: String = ""): HomeCoreVisualSpec {
    val displayName = assistantName.trim().ifBlank { "Maya" }
    return when (state) {
    // Techshutter video: mint/teal while connecting and listening.
    HomeCoreVisualState.CONNECTING -> HomeCoreVisualSpec(
        coreColor = 0xFF2EE6C8L, glowColor = 0xFF0FBFA8L,
        pillColor = 0xFF7A5A2EL, pillTextColor = 0xFFE8DCC8L,
        pillText = "CONNECTING", helperText = "সংযোগ হচ্ছে..",
        animatedPulse = true, pulseMillis = 1400
    )
    HomeCoreVisualState.LISTENING -> HomeCoreVisualSpec(
        coreColor = 0xFF2EE6C8L, glowColor = 0xFF0FBFA8L,
        pillColor = 0xFF2EE6C8L, pillTextColor = 0xFFD8FFF6L,
        pillText = "LISTENING",
        helperText = "আমি শুনছি • Bye $displayName বললেই ঘুমিয়ে যাবো",
        animatedPulse = true, pulseMillis = 1800
    )
    // Speaking shifts everything gold/amber/orange, as in the video.
    HomeCoreVisualState.SPEAKING -> HomeCoreVisualSpec(
        coreColor = 0xFFFFB84DL, glowColor = 0xFFFF8A00L,
        pillColor = 0xFFB07A2EL, pillTextColor = 0xFFFFE8C8L,
        pillText = "SPEAKING",
        helperText = "$displayName বলছে - মাঝে বলে থামাতে পারো",
        animatedPulse = true, pulseMillis = 1100
    )
    HomeCoreVisualState.SLEEP_OFF -> HomeCoreVisualSpec(
        coreColor = 0xFF33414DL, glowColor = 0xFF1B252DL,
        pillColor = 0xFF707780L, pillTextColor = 0xFF9AA3ADL,
        pillText = "SLEEP", helperText = "ঘুমিয়ে আছি • Hello $displayName বললেই জাগবো",
        animatedPulse = false, pulseMillis = 1000
    )
}
}
