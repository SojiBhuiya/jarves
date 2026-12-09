package com.sojibhuiya.jarves.ui.home

import com.sojibhuiya.jarves.chat.ChatMessage
import com.sojibhuiya.jarves.chat.Conversation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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

// ----------------------------------------------------------------------------
// 0.2.48: avatar idle motion, mic handover, home navigation, chat history.
// All pure Kotlin, so it is unit-tested in HomeStateTest.
// ----------------------------------------------------------------------------

/**
 * 0.2.48: avatar idle-motion tuning. The avatar is a still picture, so the
 * motion is a slow drift + breathing scale + glow pulse in graphicsLayer —
 * no layout work, cheap on battery. Slow on purpose: the avatar should feel
 * alive, not busy.
 *
 * 0.2.49 (Stonic-style panel): the motion is much livelier — a slow light
 * sweep travels across the figure, side glows pulse in opposite phase (the
 * hair shimmer), and the border glow brightens while Jarves is speaking.
 * Honest limit, still: the picture is static, so the hair does not move as
 * a separate layer and this is not a live 3D character.
 */
object AvatarMotion {
    /** Vertical drift of the whole avatar card, in dp, either way. */
    const val DRIFT_DP = 6f
    /** One drift up-and-down, in milliseconds. */
    const val DRIFT_MILLIS = 6000
    /** Breathing scale: 1.0 is the resting size, 1.03 the inhale. */
    const val BREATHE_MIN = 1.0f
    const val BREATHE_MAX = 1.03f
    /** One breath in-and-out, in milliseconds. */
    const val BREATHE_MILLIS = 4000
    /** Border glow alpha: dim at rest, brighter at the pulse peak. */
    const val GLOW_MIN = 0.25f
    const val GLOW_MAX = 0.55f
    /** One glow pulse, in milliseconds. */
    const val GLOW_MILLIS = 4000
    /** Hair-sway tilt of the whole avatar card, in degrees, either way. */
    const val SWAY_DEGREES = 0.7f
    /** One sway left-and-right, in milliseconds. */
    const val SWAY_MILLIS = 7000
    /** One light sweep across the avatar panel, in milliseconds. */
    const val SWEEP_MILLIS = 8000
    /** Side-glow alpha: dim at rest, brighter at the pulse peak. */
    const val SIDE_GLOW_MIN = 0.04f
    const val SIDE_GLOW_MAX = 0.18f
    /** One side-glow pulse, in milliseconds. */
    const val SIDE_GLOW_MILLIS = 5000
    /** Extra border-glow alpha while Jarves is speaking (live session). */
    const val SPEAK_GLOW_BOOST = 0.35f
}

/**
 * 0.2.48: who owns the microphone. Android allows only one active
 * SpeechRecognizer: while the chat popup's mic is on, the wake-word
 * listener must be fully off — otherwise the chat recogniser hears nothing
 * (ERROR_NO_MATCH, error 7) and the wake loop steals the mic back. A live
 * voice session owns the mic too, so neither recogniser runs then.
 */
enum class MicOwner {
    WAKE_LISTENER,
    CHAT_STT,
    NONE
}

class MicHandover(initial: MicOwner = MicOwner.WAKE_LISTENER) {

    var owner: MicOwner = initial
        private set

    /** Chat mic tapped: the wake listener must stop first. */
    fun onChatMicStarted() {
        if (owner == MicOwner.WAKE_LISTENER) owner = MicOwner.CHAT_STT
    }

    /** Chat speech-to-text finished (result or error): the wake listener may resume. */
    fun onChatMicEnded() {
        if (owner == MicOwner.CHAT_STT) owner = MicOwner.WAKE_LISTENER
    }

    /** A live voice session started: neither recogniser runs. */
    fun onLiveSessionStarted() {
        owner = MicOwner.NONE
    }

    /** A live session ended on its own: back to listening for the name. */
    fun onLiveSessionEnded() {
        if (owner == MicOwner.NONE) owner = MicOwner.WAKE_LISTENER
    }

    /** True while the wake listener should be running. */
    fun wakeListenerShouldRun(): Boolean = owner == MicOwner.WAKE_LISTENER
}

/**
 * 0.2.49: the SYSTEM MODULES box lists these, in this order. Plugins lives
 * inside SKILLS (SKILLS opens the Plugins screen); PROJECTS sits directly
 * below SKILLS. There is no separate nav box — the 0.2.48 HomeNavSection
 * (Home / Plugins / Projects as its own box) was wrong and is gone.
 */
fun systemModuleOrder(): List<String> =
    listOf("MEMORY", "SKILLS", "PROJECTS", "CHAT", "SETTING")

// ----------------------------------------------------------------------------
// 0.2.49: the real 3D avatar — voice state, load state, panel tabs, gestures.
// All pure Kotlin, so it is unit-tested in HomeStateTest.
// ----------------------------------------------------------------------------

/** How far the 3D avatar (WebView + Three.js) got. */
enum class Avatar3dLoadState {
    /** The page is loading, or a model is still downloading. */
    LOADING,
    /** A model rendered its first frame — the 3D figure is on screen. */
    READY,
    /** The page or every model failed — the flat picture stays instead. */
    FAILED
}

/**
 * What the avatar is doing right now, in Stonic's words: idle, listening,
 * thinking, or speaking. The status line under the panel shows it, and the
 * 3D figure's glow follows the same state (bright while speaking, calm
 * while quiet).
 */
enum class AvatarVoiceState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

/**
 * The avatar's voice state, from the live session's timestamps. Pure, so the
 * phone test can be argued from numbers instead of guesses:
 *
 * - SPEAKING: response audio arrived in the last 1.2 s.
 * - LISTENING: the user spoke in the last 1.2 s (and Jarves is not speaking).
 * - THINKING: the user stopped speaking more than 1.2 s ago and no reply
 *   audio has arrived yet for that turn.
 * - IDLE: connected but quiet, or not connected at all (the wake state then
 *   decides between "listening for the name" and "silent").
 * - While connecting, Jarves is getting ready — that reads as THINKING.
 *
 * [nowMillis], [lastUserSpeechMillis] and [lastResponseAudioMillis] are
 * epoch milliseconds from the same clock; 0 means "never yet".
 */
fun avatarVoiceState(
    connected: Boolean,
    connecting: Boolean,
    wakeState: WakeWordState,
    nowMillis: Long,
    lastUserSpeechMillis: Long,
    lastResponseAudioMillis: Long
): AvatarVoiceState {
    if (connected) {
        if (lastResponseAudioMillis > 0L && nowMillis - lastResponseAudioMillis < 1200) {
            return AvatarVoiceState.SPEAKING
        }
        if (lastUserSpeechMillis > 0L && nowMillis - lastUserSpeechMillis < 1200) {
            return AvatarVoiceState.LISTENING
        }
        if (lastUserSpeechMillis > 0L && lastResponseAudioMillis <= lastUserSpeechMillis &&
            nowMillis - lastUserSpeechMillis >= 1200
        ) {
            return AvatarVoiceState.THINKING
        }
        return AvatarVoiceState.IDLE
    }
    if (connecting) return AvatarVoiceState.THINKING
    if (wakeState == WakeWordState.LISTENING) return AvatarVoiceState.LISTENING
    return AvatarVoiceState.IDLE
}

/** Short status text for the line under the avatar panel, Stonic-style. */
fun avatarVoiceStatusText(state: AvatarVoiceState, wakeState: WakeWordState): String =
    when (state) {
        AvatarVoiceState.SPEAKING -> "Jarves is speaking"
        AvatarVoiceState.THINKING -> "Jarves is thinking"
        AvatarVoiceState.LISTENING ->
            if (wakeState == WakeWordState.SILENCED) "Silent — say “Jarves” to wake"
            else "Listening for “Jarves”…"
        AvatarVoiceState.IDLE ->
            if (wakeState == WakeWordState.SILENCED) "Silent — say “Jarves” to wake"
            else "Tap the avatar to talk"
    }

/**
 * 0.2.50: one diagnostics line for the 3D avatar (Settings → Advanced →
 * Diagnostics), so a phone test can be argued from facts instead of
 * guesses. The figure is built into the page — there are no downloads —
 * so the line records the load state, which figure is showing, and the
 * exact failure reason when it failed. [model] is the label the page
 * reported on ready (e.g. "girl · WebGL2"); [error] is the exact
 * message the page, the WebView watchdog, or the load timeout reported.
 *
 * 0.2.51: [detail] is the page watchdog's exact position
 * ([avatarPageDetail]) — page started/finished, JS alive, bridge present,
 * which WebGL, how many frames — so a timeout is never again the only
 * signal. The 0.2.50 phone diagnostics proved the timeout fired with no
 * earlier signal at all, which is why this line now carries the detail.
 */
fun avatarDiagnosticsText(
    state: Avatar3dLoadState,
    model: String,
    error: String,
    detail: String = ""
): String {
    val base = when (state) {
        Avatar3dLoadState.READY ->
            "3D avatar: READY ($model) | downloads: none (built-in figure)"
        Avatar3dLoadState.LOADING ->
            "3D avatar: LOADING… | downloads: none (built-in figure)"
        Avatar3dLoadState.FAILED ->
            "3D avatar: FAILED — ${error.ifBlank { "unknown reason" }} | downloads: none (built-in figure)"
    }
    return if (detail.isBlank()) base else "$base | $detail"
}

/**
 * 0.2.52: one reading of the avatar page status probe (see PAGE_STATUS_JS
 * in Avatar3dView.kt). Pure data, so the phone's Diagnostics line and the
 * ready poll argue from the same facts. [bridgeMethod] is whether the
 * JarvesAvatar bridge METHOD (onReady) is a function — different from
 * [bridge], which is only whether the bridge object exists. The 0.2.51
 * phone test proved the object exists while the ready call never lands,
 * so the two must never again be confused.
 */
data class AvatarPageProbe(
    val alive: Boolean = false,
    val bridge: Boolean = false,
    val bridgeMethod: Boolean = false,
    val webgl: String = "none",
    val frames: Int = 0,
    val figure: String = "none"
)

/**
 * 0.2.52: parses the probe's pipe string
 * ("alive|bridge|WebGL2|230|girl|method") into [AvatarPageProbe].
 * evaluateJavascript hands the value back JSON-quoted, so the quotes
 * are stripped first. A null, empty or short result parses to defaults
 * (an old five-field probe reads as bridgeMethod = false).
 */
fun parseAvatarPageProbe(result: String?): AvatarPageProbe {
    val probe = result?.trim()?.removeSurrounding("\"")?.split("|") ?: return AvatarPageProbe()
    return AvatarPageProbe(
        alive = probe.getOrNull(0) == "alive",
        bridge = probe.getOrNull(1) == "bridge",
        webgl = probe.getOrNull(2) ?: "none",
        frames = probe.getOrNull(3)?.toIntOrNull() ?: 0,
        figure = probe.getOrNull(4) ?: "none",
        bridgeMethod = probe.getOrNull(5) == "method"
    )
}

/**
 * 0.2.51: the avatar page watchdog's exact position, for Diagnostics.
 * [alive] is whether the page's script ran, [bridge] whether the
 * JarvesAvatar JS bridge is present, [webgl] which WebGL the page got
 * ("WebGL2", "WebGL", "none"), [frames] how many frames the page drew,
 * [figure] which figure is showing ("girl", "girl-2d", "none").
 * 0.2.52: [bridgeMethod] is whether the bridge METHOD (onReady) is a
 * function — the 0.2.51 phone test proved the object can exist while
 * the ready call never lands.
 */
fun avatarPageDetail(
    alive: Boolean,
    bridge: Boolean,
    webgl: String,
    frames: Int,
    figure: String,
    bridgeMethod: Boolean = true
): String = "page: finished · JS: ${if (alive) "alive" else "dead"} · " +
    "bridge: ${if (bridge) "yes" else "no"} · " +
    "method: ${if (bridgeMethod) "ok" else "missing"} · WebGL: $webgl · " +
    "figure: $figure · frames: $frames"

/** The two tabs under the avatar panel, like Stonic's Visual Hub / Gesture. */
enum class AvatarTab {
    VISUAL_HUB,
    GESTURE
}

/** One-shot gestures the 3D figure can do, triggered from the Gesture tab. */
fun isAvatarGesture(name: String): Boolean = name == "wave" || name == "nod"

// ----------------------------------------------------------------------------
// 0.2.48: chat history — the popup's New Chat button and the MEMORY list.
// ----------------------------------------------------------------------------

/**
 * Messages the chat popup shows: the active conversation's own turns, in
 * order. Empty when there is no active conversation or the id is unknown —
 * the popup then shows an empty fresh chat instead of crashing.
 */
fun popupMessages(
    conversations: List<Conversation>,
    activeId: String?
): List<ChatMessage> =
    conversations.firstOrNull { it.id == activeId }?.messages.orEmpty()

/**
 * The MEMORY list: every saved chat, newest first. Popup chats are saved
 * into the same conversation store as voice chats (see
 * MainActivity.sendChatText), so they appear here with their messages.
 */
fun historyForMemory(conversations: List<Conversation>): List<Conversation> =
    conversations.sortedByDescending { it.updatedAt }

/**
 * 0.2.48: the chat popup's conversation history, as a pure model of what
 * MainActivity does with the real (DataStore-backed) repository — the
 * repository itself cannot run on the JVM, so the transitions are tested
 * here and the activity mirrors them:
 *
 * - "New chat" inside the popup creates a fresh conversation and makes it
 *   active; the old chats stay in the list, nothing is lost, and new turns
 *   save to the new chat.
 * - Reopening an old chat from MEMORY makes it active again with its own
 *   messages; new turns save to that same chat.
 */
class ChatPopupHistory(
    conversations: List<Conversation>,
    activeId: String?
) {

    var conversations: List<Conversation> = conversations
        private set

    var activeId: String? = activeId
        private set

    /** Messages the popup shows for the active conversation. */
    fun activeMessages(): List<ChatMessage> = popupMessages(conversations, activeId)

    /**
     * A fresh conversation from the popup's New Chat button. Returns false
     * (and changes nothing) when a chat with that id already exists.
     */
    fun newChat(fresh: Conversation): Boolean {
        if (conversations.any { it.id == fresh.id }) return false
        conversations = listOf(fresh) + conversations
        activeId = fresh.id
        return true
    }

    /**
     * Reopen an old chat from MEMORY. Returns false (and changes nothing)
     * when no saved chat has that id.
     */
    fun openChat(id: String): Boolean {
        if (conversations.none { it.id == id }) return false
        activeId = id
        return true
    }

    /** Every saved chat, newest first, as MEMORY shows them. */
    fun historyNewestFirst(): List<Conversation> = historyForMemory(conversations)
}

// ----------------------------------------------------------------------------
// 0.2.53: the girl avatar as pure Kotlin — a simplified twin of the girl
// the page draws (avatar.html: computeGirlState + drawGirl), so the native
// Compose Canvas 2D fallback (HomeScreen.kt) shows a GIRL, not dots, when
// the WebView fails. The user rejected the dotted hologram (0.2.52 phone
// test: "আমি তো এমন চাইনি আমি চাই মেয়ের avatar"), so the fallback must
// also be a girl: oval face, real eyes that blink, lips that open with
// the voice, long hair, shoulders. Pure, so it is unit-tested in
// HomeStateTest; the composable only renders it.
// ----------------------------------------------------------------------------

/** The head's rotation, from the clock, the voice level and the gesture. */
data class GirlHeadAngles(val pitch: Float, val yaw: Float, val roll: Float, val hairBoost: Float)

/**
 * The figure's constants — identical to avatar.html, so the page and the
 * native fallback draw the same girl.
 */
object GirlFigure {
    /** Head rotation pivot (figure units, y up; head top ~+0.55, chest ~-0.52). */
    const val NECK_Y = 0.22f
    /** Front hair strands, points per strand. */
    const val HAIR_STRANDS = 6
    const val HAIR_POINTS = 8
}

/** One frame of the girl avatar: face state + front hair polylines. */
data class GirlFaceFrame(
    val angles: GirlHeadAngles,
    /** 0 = eyes open, 1 = eyes shut. */
    val blink: Float,
    /** 0 = lips closed, 1 = fully open. */
    val mouthOpen: Float,
    /** -1..1, shoulders rise on the inhale. */
    val breath: Float,
    /** 0..1, the glow's slow pulse. */
    val glowPulse: Float,
    val talkLevel: Float,
    /** Front hair strands, each a polyline of (x, y) figure units,
     * already rotated with the head — the composable just strokes them. */
    val frontHair: List<List<Pair<Float, Float>>>
)

/**
 * Rotate a point around the neck pivot: yaw (Y), then pitch (X), then
 * roll (Z). Same order as the page's head-group transform, so the hair
 * moves with the head in both renderers.
 */
fun rotateGirlPoint(
    x: Float, y: Float, z: Float,
    pitch: Float, yaw: Float, roll: Float
): FloatArray {
    val dx = x
    val dy = y - GirlFigure.NECK_Y
    val dz = z
    val cy = cos(yaw); val sy = sin(yaw)
    val x1 = dx * cy + dz * sy; val z1 = -dx * sy + dz * cy; val y1 = dy
    val cx = cos(pitch); val sx = sin(pitch)
    val y2 = y1 * cx - z1 * sx; val z2 = y1 * sx + z1 * cx; val x2 = x1
    val cz = cos(roll); val sz = sin(roll)
    val x3 = x2 * cz - y2 * sz; val y3 = x2 * sz + y2 * cz; val z3 = z2
    return floatArrayOf(x3, y3 + GirlFigure.NECK_Y, z3)
}

/**
 * The 0.2.51 nod-as-one-dip and wave-as-swaying-hair envelope: ramps up
 * from 0 to 1 over [rise], holds, then ramps back to 0 over the last
 * [fall]. The nod/wave call sites use rise = fall = 0.5 (up over the
 * first half, down over the second).
 */
fun gestureEnvelope(progress: Float, rise: Float, fall: Float): Float =
    when {
        progress <= 0f -> 0f
        progress >= 1f -> 0f
        progress <= rise -> progress / rise
        progress >= 1f - fall -> (1f - progress) / fall
        else -> 1f
    }

/**
 * The head's tilt from the clock, the voice level and the gesture, in the
 * same numbers as the page's computeGirlState: slow breathing sway, a
 * slow nod while speaking, and the nod gesture as one dip peaking
 * mid-gesture. Wave shakes the head slightly and makes the hair flow.
 */
fun girlHeadAngles(
    tSec: Float,
    talkLevel: Float,
    gesture: String? = null,
    gestureProgress: Float = 0f
): GirlHeadAngles {
    val w = (Math.PI.toFloat() * 2f) / 6f
    val yaw = 0.08f * sin(w * tSec)
    val basePitch = 0.02f * sin(w * tSec * 0.5f) + talkLevel * 0.08f * sin(tSec * 6f)
    val roll = 0.015f * sin(w * 0.8f * tSec)
    var pitch = basePitch
    var hairBoost = 1f
    when (gesture) {
        "nod" -> pitch += 0.18f * sin(gestureProgress * Math.PI.toFloat()) *
            gestureEnvelope(gestureProgress, 0.5f, 0.5f)
        "wave" -> {
            val env = gestureEnvelope(gestureProgress, 0.5f, 0.5f)
            pitch += 0.12f * sin(gestureProgress * Math.PI.toFloat()) * env
            hairBoost = 1f + 1.5f * env
        }
    }
    return GirlHeadAngles(pitch, yaw, roll, hairBoost)
}

/** Eyes shut briefly every ~3.8 s: 0 = open, 1 = shut. Same as the page. */
fun blinkAmount(tSec: Float): Float {
    val c = tSec % 3.8f
    if (c < 0.16f) { val u = c / 0.16f; return sin(u * PI.toFloat()) }
    return 0f
}

/** Mouth opening 0..1 from the voice level. Same as the page. */
fun girlMouthOpen(tSec: Float, talkLevel: Float): Float =
    (talkLevel * (0.7f + 0.3f * sin(tSec * 11f))).coerceIn(0f, 1f)

/**
 * One frame of the girl avatar — the Kotlin twin of the page's
 * computeGirlState + drawGirl: head angles, blink, mouth, breath, glow,
 * and six front hair strands framing the face and falling to mid-chest,
 * swaying on sine waves. [tSec] is seconds since the figure started;
 * [talkLevel] is 0..1; [gesture] is "wave" / "nod" / null with
 * [gestureProgress] 0..1.
 */
fun girlFaceFrame(
    tSec: Float,
    talkLevel: Float,
    gesture: String? = null,
    gestureProgress: Float = 0f
): GirlFaceFrame {
    val angles = girlHeadAngles(tSec, talkLevel, gesture, gestureProgress)
    val pitch = angles.pitch; val yaw = angles.yaw; val roll = angles.roll
    val hairBoost = angles.hairBoost
    val blink = blinkAmount(tSec)
    val mouthOpen = girlMouthOpen(tSec, talkLevel)
    val breath = sin(tSec * (PI.toFloat() * 2f / 4.5f))
    val glowPulse = 0.5f + 0.5f * sin(tSec * (PI.toFloat() * 2f / 4f))

    // Front hair: six strands, roots on the hairline, tips at mid-chest,
    // bowed outward, swaying — the same numbers as the page.
    val strands = ArrayList<List<Pair<Float, Float>>>(GirlFigure.HAIR_STRANDS)
    for (side in listOf(-1f, 1f)) {
        for (i in 0 until 3) {
            val rootX = side * (0.075f + i * 0.02f)
            val rootY = 0.48f - i * 0.02f
            val tipX = side * (0.17f + i * 0.05f)
            val tipY = -0.32f - i * 0.05f
            val phase = (side * 3f + i) * 0.9f
            val midX = (rootX + tipX) / 2f + side * 0.03f +
                sin(tSec * 1.4f + phase) * 0.02f * hairBoost
            val midY = (rootY + tipY) / 2f
            val endX = tipX + sin(tSec * 1.4f + phase + 0.8f) * 0.028f * hairBoost
            val pts = ArrayList<Pair<Float, Float>>(GirlFigure.HAIR_POINTS)
            for (k in 0 until GirlFigure.HAIR_POINTS) {
                val u = k.toFloat() / (GirlFigure.HAIR_POINTS - 1)
                val iu = 1f - u
                val qx = iu * iu * rootX + 2f * iu * u * midX + u * u * endX
                val qy = iu * iu * rootY + 2f * iu * u * midY + u * u * tipY
                val rp = rotateGirlPoint(qx, qy, 0.05f, pitch, yaw, roll)
                pts.add(rp[0] to rp[1])
            }
            strands.add(pts)
        }
    }
    return GirlFaceFrame(angles, blink, mouthOpen, breath, glowPulse, talkLevel, strands)
}
