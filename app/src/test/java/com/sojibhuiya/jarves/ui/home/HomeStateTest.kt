package com.sojibhuiya.jarves.ui.home

import android.speech.SpeechRecognizer
import com.sojibhuiya.jarves.chat.ChatMessage
import com.sojibhuiya.jarves.chat.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.47: the home-page state machines are pure Kotlin, so they are tested
 * here — wake-word detection, the silence command, the state machine, the
 * demo feed, and link extraction for the chat popup.
 */
class HomeStateTest {

    // ---- wake word ----------------------------------------------------------

    @Test
    fun `the name Jarves wakes`() {
        assertTrue(WakeWordStateMachine.containsWakeWord("Jarves, what time is it?"))
    }

    @Test
    fun `the name Jarvis wakes too`() {
        assertTrue(WakeWordStateMachine.containsWakeWord("Hey Jarvis"))
    }

    @Test
    fun `the Bengali name wakes`() {
        assertTrue(WakeWordStateMachine.containsWakeWord("জার্ভিস, তুমি কি আছো?"))
    }

    @Test
    fun `an ordinary sentence does not wake`() {
        assertFalse(WakeWordStateMachine.containsWakeWord("What is the weather today?"))
    }

    @Test
    fun `Jarves inside another word does not wake`() {
        assertFalse(WakeWordStateMachine.containsWakeWord("ajarvesque"))
    }

    // ---- silence command ----------------------------------------------------

    @Test
    fun `Bengali silence command is heard`() {
        assertTrue(WakeWordStateMachine.containsSilenceCommand("চুপ থাকো"))
        assertTrue(WakeWordStateMachine.containsSilenceCommand("আরে চুপ করো তো"))
    }

    @Test
    fun `English silence command is heard`() {
        assertTrue(WakeWordStateMachine.containsSilenceCommand("Please be quiet"))
        assertTrue(WakeWordStateMachine.containsSilenceCommand("stop talking"))
    }

    @Test
    fun `an ordinary sentence is not a silence command`() {
        assertFalse(WakeWordStateMachine.containsSilenceCommand("Tell me a story"))
    }

    @Test
    fun `silence wins over the name`() {
        assertEquals(
            WakeWordSpeech.SILENCE_COMMAND,
            WakeWordStateMachine.classifyUserSpeech("Jarves, চুপ থাকো")
        )
    }

    @Test
    fun `blank speech means nothing`() {
        assertEquals(WakeWordSpeech.NOTHING, WakeWordStateMachine.classifyUserSpeech("   "))
    }

    // ---- state machine ------------------------------------------------------

    @Test
    fun `opening the app starts listening`() {
        val machine = WakeWordStateMachine()
        assertEquals(WakeWordState.SLEEPING, machine.state)
        machine.onAppOpened()
        assertEquals(WakeWordState.LISTENING, machine.state)
        assertTrue(machine.shouldListen())
    }

    @Test
    fun `hearing the name wakes the assistant`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        assertEquals(WakeWordState.AWAKE, machine.state)
        assertFalse(machine.shouldListen())
    }

    @Test
    fun `a silence command silences but keeps listening for the name`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        machine.onSilenceCommand()
        assertEquals(WakeWordState.SILENCED, machine.state)
        assertTrue(machine.shouldListen())
    }

    @Test
    fun `the name wakes Jarves again after silence`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        machine.onSilenceCommand()
        machine.onNameHeard()
        assertEquals(WakeWordState.AWAKE, machine.state)
    }

    @Test
    fun `a session ending on its own goes back to listening`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        machine.onSessionEnded()
        assertEquals(WakeWordState.LISTENING, machine.state)
    }

    @Test
    fun `leaving the app turns the mic off`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        machine.onAppExited()
        assertEquals(WakeWordState.SLEEPING, machine.state)
        assertFalse(machine.shouldListen())
    }

    @Test
    fun `the name cannot wake Jarves while sleeping`() {
        val machine = WakeWordStateMachine()
        machine.onNameHeard()
        assertEquals(WakeWordState.SLEEPING, machine.state)
    }

    @Test
    fun `a silence command while sleeping changes nothing`() {
        val machine = WakeWordStateMachine()
        machine.onSilenceCommand()
        assertEquals(WakeWordState.SLEEPING, machine.state)
    }

    // ---- Your World demo feed ----------------------------------------------

    @Test
    fun `the demo feed has exactly three items, all marked demo`() {
        val items = demoYourWorldItems()
        assertEquals(3, items.size)
        assertTrue(items.all { it.demo })
        assertTrue(items.all { it.url == null })
    }

    // ---- link extraction ----------------------------------------------------

    @Test
    fun `links are found in a chat message`() {
        val links = extractLinks("Read this https://example.com/saree and http://x.co/a.")
        assertEquals(listOf("https://example.com/saree", "http://x.co/a"), links)
    }

    @Test
    fun `a message without a link has none`() {
        assertTrue(extractLinks("Hello, how are you?").isEmpty())
    }

    @Test
    fun `duplicate links are kept once`() {
        val links = extractLinks("https://a.com/x https://a.com/x")
        assertEquals(listOf("https://a.com/x"), links)
    }

    // ---- 0.2.48: mic handover ----------------------------------------------

    @Test
    fun `chat mic started stops the wake listener`() {
        val handover = MicHandover()
        assertTrue(handover.wakeListenerShouldRun())
        handover.onChatMicStarted()
        assertFalse(handover.wakeListenerShouldRun())
        assertEquals(MicOwner.CHAT_STT, handover.owner)
    }

    @Test
    fun `chat mic ended lets the wake listener run again`() {
        val handover = MicHandover()
        handover.onChatMicStarted()
        handover.onChatMicEnded()
        assertTrue(handover.wakeListenerShouldRun())
        assertEquals(MicOwner.WAKE_LISTENER, handover.owner)
    }

    @Test
    fun `a live session owns the mic and neither recogniser runs`() {
        val handover = MicHandover()
        handover.onLiveSessionStarted()
        assertFalse(handover.wakeListenerShouldRun())
        assertEquals(MicOwner.NONE, handover.owner)
    }

    @Test
    fun `a live session ending goes back to listening for the name`() {
        val handover = MicHandover()
        handover.onLiveSessionStarted()
        handover.onLiveSessionEnded()
        assertTrue(handover.wakeListenerShouldRun())
    }

    @Test
    fun `ending a chat mic that never started changes nothing`() {
        val handover = MicHandover()
        handover.onChatMicEnded()
        assertTrue(handover.wakeListenerShouldRun())
    }

    // ---- 0.2.49: system modules order (no separate nav box) ----------------

    @Test
    fun `system modules order is Memory, Skills, Projects, Chat, Setting`() {
        // PROJECTS sits directly below SKILLS in the SYSTEM MODULES box.
        // Plugins lives inside SKILLS; the 0.2.48 HomeNavSection is gone.
        assertEquals(
            listOf("MEMORY", "SKILLS", "PROJECTS", "CHAT", "SETTING"),
            systemModuleOrder()
        )
    }

    // ---- 0.2.66: explicit Live connection indicator -----------------------
    @Test
    fun `live indicator says LIVE only after connection is ready`() {
        assertEquals(LiveIndicatorState.LIVE, liveIndicatorState(connected = true, connecting = false))
        assertEquals(LiveIndicatorState.LIVE, liveIndicatorState(connected = true, connecting = true))
    }

    @Test
    fun `live indicator says CONNECTING while setup is in progress`() {
        assertEquals(LiveIndicatorState.CONNECTING, liveIndicatorState(connected = false, connecting = true))
    }

    @Test
    fun `live indicator says OFFLINE when no live session exists`() {
        assertEquals(LiveIndicatorState.OFFLINE, liveIndicatorState(connected = false, connecting = false))
    }

    // ---- 0.2.49: the 3D avatar voice state ---------------------------------

    @Test
    fun `speaking wins while response audio is flowing`() {
        val state = avatarVoiceState(
            connected = true, connecting = false, wakeState = WakeWordState.AWAKE,
            nowMillis = 10_000L, lastUserSpeechMillis = 9_500L, lastResponseAudioMillis = 9_900L
        )
        assertEquals(AvatarVoiceState.SPEAKING, state)
    }

    @Test
    fun `listening while the user is speaking and no reply has come yet`() {
        val state = avatarVoiceState(
            connected = true, connecting = false, wakeState = WakeWordState.AWAKE,
            nowMillis = 10_000L, lastUserSpeechMillis = 9_500L, lastResponseAudioMillis = 0L
        )
        assertEquals(AvatarVoiceState.LISTENING, state)
    }

    @Test
    fun `thinking after the user stopped and before any reply audio`() {
        // User stopped 2 s ago, no response audio at all for this turn.
        val state = avatarVoiceState(
            connected = true, connecting = false, wakeState = WakeWordState.AWAKE,
            nowMillis = 10_000L, lastUserSpeechMillis = 8_000L, lastResponseAudioMillis = 0L
        )
        assertEquals(AvatarVoiceState.THINKING, state)
    }

    @Test
    fun `idle when connected but nobody has spoken yet`() {
        val state = avatarVoiceState(
            connected = true, connecting = false, wakeState = WakeWordState.AWAKE,
            nowMillis = 10_000L, lastUserSpeechMillis = 0L, lastResponseAudioMillis = 0L
        )
        assertEquals(AvatarVoiceState.IDLE, state)
    }

    @Test
    fun `connecting reads as thinking, and a silenced app reads as idle`() {
        assertEquals(
            AvatarVoiceState.THINKING,
            avatarVoiceState(
                connected = false, connecting = true, wakeState = WakeWordState.LISTENING,
                nowMillis = 10_000L, lastUserSpeechMillis = 0L, lastResponseAudioMillis = 0L
            )
        )
        assertEquals(
            AvatarVoiceState.LISTENING,
            avatarVoiceState(
                connected = false, connecting = false, wakeState = WakeWordState.LISTENING,
                nowMillis = 10_000L, lastUserSpeechMillis = 0L, lastResponseAudioMillis = 0L
            )
        )
        assertEquals(
            AvatarVoiceState.IDLE,
            avatarVoiceState(
                connected = false, connecting = false, wakeState = WakeWordState.SILENCED,
                nowMillis = 10_000L, lastUserSpeechMillis = 0L, lastResponseAudioMillis = 0L
            )
        )
    }

    @Test
    fun `voice status text matches Stonic's wording`() {
        assertEquals("Jarves is speaking", avatarVoiceStatusText(AvatarVoiceState.SPEAKING, WakeWordState.AWAKE))
        assertEquals("Jarves is thinking", avatarVoiceStatusText(AvatarVoiceState.THINKING, WakeWordState.AWAKE))
        assertEquals("Listening for “Jarves”…", avatarVoiceStatusText(AvatarVoiceState.LISTENING, WakeWordState.LISTENING))
        assertEquals("Silent — say “Jarves” to wake", avatarVoiceStatusText(AvatarVoiceState.IDLE, WakeWordState.SILENCED))
        assertEquals("Tap the avatar to talk", avatarVoiceStatusText(AvatarVoiceState.IDLE, WakeWordState.LISTENING))
    }

    @Test
    fun `only wave and nod are gestures, and the panel has two tabs`() {
        assertTrue(isAvatarGesture("wave"))
        assertTrue(isAvatarGesture("nod"))
        assertFalse(isAvatarGesture("dance"))
        assertFalse(isAvatarGesture(""))
        assertEquals(listOf(AvatarTab.VISUAL_HUB, AvatarTab.GESTURE), AvatarTab.entries.toList())
    }

    // ---- 0.2.48: avatar idle motion ----------------------------------------

    @Test
    fun `avatar motion is slow and gentle`() {
        assertTrue(AvatarMotion.DRIFT_DP <= 8f)
        assertTrue(AvatarMotion.DRIFT_MILLIS >= 3000)
        assertTrue(AvatarMotion.BREATHE_MAX <= 1.05f)
        assertTrue(AvatarMotion.BREATHE_MILLIS >= 3000)
        assertTrue(AvatarMotion.GLOW_MIN >= 0f && AvatarMotion.GLOW_MAX <= 1f)
        assertTrue(AvatarMotion.SWAY_DEGREES <= 1f)
        assertTrue(AvatarMotion.SWAY_MILLIS >= 3000)
    }

    // 0.2.49: the Stonic-style panel — the light sweep is slow, the side
    // glows pulse, and the speaking boost is a real extra glow, not a flash.
    @Test
    fun `avatar sweep and side glows are slow and the speak boost stays inside the glow range`() {
        assertTrue(AvatarMotion.SWEEP_MILLIS >= 6000)
        assertTrue(AvatarMotion.SIDE_GLOW_MILLIS >= 4000)
        assertTrue(AvatarMotion.SIDE_GLOW_MAX > AvatarMotion.SIDE_GLOW_MIN)
        assertTrue(AvatarMotion.SIDE_GLOW_MAX <= 0.25f)
        assertTrue(AvatarMotion.SPEAK_GLOW_BOOST > 0f)
        assertTrue(AvatarMotion.GLOW_MAX + AvatarMotion.SPEAK_GLOW_BOOST <= 1f)
    }

    // ---- 0.2.48: friendly speech errors -------------------------------------

    @Test
    fun `error 7 becomes a friendly Bengali retryable message`() {
        val error = SpeechToText.mapError(SpeechRecognizer.ERROR_NO_MATCH)
        assertEquals(SpeechErrorKind.NO_MATCH, error.kind)
        assertEquals("শুনতে পাইনি, আবার বলো", error.message)
        assertTrue(error.retryable)
        assertFalse(error.message.contains("error 7"))
    }

    @Test
    fun `speech timeout is also a retryable no-match`() {
        val error = SpeechToText.mapError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        assertEquals(SpeechErrorKind.NO_MATCH, error.kind)
        assertTrue(error.retryable)
    }

    @Test
    fun `busy recogniser is unavailable and not retryable`() {
        val error = SpeechToText.mapError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
        assertEquals(SpeechErrorKind.UNAVAILABLE, error.kind)
        assertFalse(error.retryable)
    }

    @Test
    fun `missing mic permission is unavailable`() {
        val error = SpeechToText.mapError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertEquals(SpeechErrorKind.UNAVAILABLE, error.kind)
        assertTrue(error.message.contains("মাইক্রোফোন"))
    }

    @Test
    fun `an unknown error is a plain retry hint`() {
        val error = SpeechToText.mapError(12345)
        assertEquals(SpeechErrorKind.OTHER, error.kind)
        assertFalse(error.retryable)
    }

    // ---- 0.2.48: chat history — New Chat in the popup, MEMORY as history ---

    private fun chat(id: String, title: String, updatedAt: Long, vararg texts: String) =
        Conversation(
            id = id,
            title = title,
            createdAt = updatedAt,
            updatedAt = updatedAt,
            messages = texts.mapIndexed { index, text ->
                ChatMessage(
                    id = "$id-m$index",
                    conversationId = id,
                    text = text,
                    fromUser = index % 2 == 0,
                    timestamp = updatedAt + index
                )
            }
        )

    @Test
    fun `the popup shows the active chats messages`() {
        val chats = listOf(
            chat("a", "First", 100, "hello", "hi there"),
            chat("b", "Second", 200, "other")
        )
        assertEquals(
            listOf("hello", "hi there"),
            popupMessages(chats, "a").map { it.text }
        )
    }

    @Test
    fun `the popup is empty with no active chat`() {
        val chats = listOf(chat("a", "First", 100, "hello"))
        assertTrue(popupMessages(chats, null).isEmpty())
        assertTrue(popupMessages(chats, "missing").isEmpty())
    }

    @Test
    fun `new chat in the popup becomes active and old chats stay saved`() {
        val history = ChatPopupHistory(
            conversations = listOf(chat("a", "First", 100, "hello")),
            activeId = "a"
        )
        val fresh = chat("b", "New Chat", 200)
        assertTrue(history.newChat(fresh))
        assertEquals("b", history.activeId)
        assertTrue(history.activeMessages().isEmpty())
        assertEquals(listOf("a", "b"), history.conversations.map { it.id }.sorted())
        // The old chat kept its message and can be reopened.
        assertTrue(history.openChat("a"))
        assertEquals(listOf("hello"), history.activeMessages().map { it.text })
    }

    @Test
    fun `a new chat with a duplicate id is rejected`() {
        val history = ChatPopupHistory(
            conversations = listOf(chat("a", "First", 100, "hello")),
            activeId = "a"
        )
        assertFalse(history.newChat(chat("a", "Copy", 200)))
        assertEquals("a", history.activeId)
        assertEquals(1, history.conversations.size)
    }

    @Test
    fun `reopening an old chat restores its messages for continuing`() {
        val history = ChatPopupHistory(
            conversations = listOf(
                chat("a", "First", 100, "hello", "hi there"),
                chat("b", "Second", 200, "other")
            ),
            activeId = "b"
        )
        assertTrue(history.openChat("a"))
        assertEquals("a", history.activeId)
        assertEquals(listOf("hello", "hi there"), history.activeMessages().map { it.text })
    }

    @Test
    fun `reopening an unknown chat changes nothing`() {
        val history = ChatPopupHistory(
            conversations = listOf(chat("a", "First", 100, "hello")),
            activeId = "a"
        )
        assertFalse(history.openChat("missing"))
        assertEquals("a", history.activeId)
    }

    @Test
    fun `memory lists every saved chat newest first`() {
        val chats = listOf(
            chat("a", "First", 100, "hello"),
            chat("b", "Second", 300, "other"),
            chat("c", "Third", 200, "more")
        )
        assertEquals(listOf("b", "c", "a"), historyForMemory(chats).map { it.id })
    }

    // 0.2.50: the 3D avatar diagnostics line — a phone test must be
    // arguable from facts, so the line records the state, the figure,
    // and the exact failure reason.
    @Test
    fun `avatar diagnostics says READY with the figure that is showing`() {
        val line = avatarDiagnosticsText(
            Avatar3dLoadState.READY, "face · WebGL2", ""
        )
        assertTrue(line.contains("READY"))
        assertTrue(line.contains("face · WebGL2"))
        assertTrue(line.contains("downloads: none"))
    }

    @Test
    fun `avatar diagnostics says LOADING while the figure starts`() {
        val line = avatarDiagnosticsText(Avatar3dLoadState.LOADING, "", "")
        assertTrue(line.contains("LOADING"))
        assertTrue(line.contains("downloads: none"))
    }

    @Test
    fun `avatar diagnostics keeps the exact failure reason`() {
        val line = avatarDiagnosticsText(
            Avatar3dLoadState.FAILED, "", "WebGL is not available on this device"
        )
        assertTrue(line.contains("FAILED"))
        assertTrue(line.contains("WebGL is not available on this device"))
    }

    @Test
    fun `avatar diagnostics never hides a blank failure reason`() {
        val line = avatarDiagnosticsText(Avatar3dLoadState.FAILED, "", "")
        assertTrue(line.contains("FAILED"))
        assertTrue(line.contains("unknown reason"))
    }

    // 0.2.51: the diagnostics line must carry the page watchdog's exact
    // position — the 0.2.50 phone test proved the timeout was the only
    // signal, which said nothing about where the start stopped.
    @Test
    fun `avatar diagnostics carries the page detail when it failed`() {
        val line = avatarDiagnosticsText(
            Avatar3dLoadState.FAILED, "", "Timed out waiting for the 3D avatar to start",
            "page: finished · JS: alive · bridge: yes · WebGL: none · figure: none · frames: 0"
        )
        assertTrue(line.contains("FAILED"))
        assertTrue(line.contains("Timed out waiting for the 3D avatar to start"))
        assertTrue(line.contains("page: finished"))
        assertTrue(line.contains("JS: alive"))
        assertTrue(line.contains("frames: 0"))
    }

    @Test
    fun `avatar diagnostics with blank detail has no trailing separator`() {
        val line = avatarDiagnosticsText(Avatar3dLoadState.LOADING, "", "")
        assertFalse(line.endsWith("|"))
        assertFalse(line.contains("page:"))
    }

    @Test
    fun `avatar page detail records every fact of the start`() {
        val detail = avatarPageDetail(
            alive = true, bridge = true, webgl = "WebGL2", frames = 12, figure = "face-2d"
        )
        assertTrue(detail.contains("JS: alive"))
        assertTrue(detail.contains("bridge: yes"))
        assertTrue(detail.contains("WebGL: WebGL2"))
        assertTrue(detail.contains("figure: face-2d"))
        assertTrue(detail.contains("frames: 12"))
    }

    @Test
    fun `avatar page detail says dead script and missing bridge plainly`() {
        val detail = avatarPageDetail(
            alive = false, bridge = false, webgl = "none", frames = 0, figure = "none"
        )
        assertTrue(detail.contains("JS: dead"))
        assertTrue(detail.contains("bridge: no"))
    }

    // 0.2.52: the ready signal never arrived on the 0.2.51 phone test even
    // though the page rendered 230 frames — the bridge OBJECT existed
    // while the ready call never landed. Diagnostics must tell the object
    // apart from the METHOD, and the probe parser must read both.
    @Test
    fun `avatar page detail records a missing bridge method`() {
        val detail = avatarPageDetail(
            alive = true, bridge = true, webgl = "WebGL2", frames = 230,
            figure = "face", bridgeMethod = false
        )
        assertTrue(detail.contains("bridge: yes"))
        assertTrue(detail.contains("method: missing"))
        assertTrue(detail.contains("frames: 230"))
    }

    @Test
    fun `avatar page detail records a working bridge method`() {
        val detail = avatarPageDetail(
            alive = true, bridge = true, webgl = "WebGL2", frames = 12,
            figure = "face", bridgeMethod = true
        )
        assertTrue(detail.contains("method: ok"))
    }

    @Test
    fun `avatar page probe parses all six fields`() {
        val probe = parseAvatarPageProbe("\"alive|bridge|WebGL2|230|face|method\"")
        assertTrue(probe.alive)
        assertTrue(probe.bridge)
        assertTrue(probe.bridgeMethod)
        assertEquals("WebGL2", probe.webgl)
        assertEquals(230, probe.frames)
        assertEquals("face", probe.figure)
    }

    @Test
    fun `avatar page probe reads a missing bridge method as false`() {
        val probe = parseAvatarPageProbe("\"alive|bridge|WebGL2|230|face|nomethod\"")
        assertTrue(probe.alive)
        assertTrue(probe.bridge)
        assertFalse(probe.bridgeMethod)
    }

    @Test
    fun `avatar page probe defaults an old five-field result`() {
        val probe = parseAvatarPageProbe("\"alive|bridge|WebGL2|5|face\"")
        assertTrue(probe.alive)
        assertFalse(probe.bridgeMethod)
        assertEquals(5, probe.frames)
    }

    @Test
    fun `avatar page probe defaults a null result`() {
        val probe = parseAvatarPageProbe(null)
        assertFalse(probe.alive)
        assertFalse(probe.bridge)
        assertFalse(probe.bridgeMethod)
        assertEquals("none", probe.webgl)
        assertEquals(0, probe.frames)
        assertEquals("none", probe.figure)
    }

    @Test
    fun `avatar page probe parses a dead script`() {
        val probe = parseAvatarPageProbe("\"dead|nobridge|none|0|none|nomethod\"")
        assertFalse(probe.alive)
        assertFalse(probe.bridge)
        assertEquals(0, probe.frames)
    }

    // 0.2.54: the native face image is pure Kotlin, so its motion is
    // checked here — the composable only renders it. There is no blink
    // and no lip-sync on purpose: the face is a smoke figure, its eyes
    // and lips are faint, so the animation is breathing, sway, glow,
    // hair warped by travelling waves, the scarf swaying gently, and a
    // speaking glow. 0.2.55: the 8 strands were near-straight bars
    // (Claude review) — the mesh replaces them. 0.2.56: the ribbons
    // are gone, the warp is masked to the hair zone, and the scarf
    // sways gently on its own.
    @Test
    fun `face image breathes in range and its hair mesh moves while the face stays put`() {
        val frame = faceImageFrame(tSec = 0f, talkLevel = 0f)
        // Breathing scale stays inside 1.0..1.03.
        assertTrue(frame.scale in 1.0f..1.03f)
        assertTrue(frame.glowPulse in 0f..1f)
        // The hair mesh: (16 + 1) x (24 + 1) vertices, x/y pairs.
        val verts = FloatArray((FaceFigure.HAIR_MESH_W + 1) * (FaceFigure.HAIR_MESH_H + 1) * 2)
        hairMeshVertices(0f, 1f, 740f, 705f, verts)
        // The vertex nearest the face centre does not move: its mask is 0.
        val faceCol = 9 // nearest grid column to FACE_CX (0.59 * 16 = 9.44)
        val faceRow = 9 // nearest grid row to FACE_CY (0.36 * 24 = 8.64)
        val faceIdx = (faceRow * (FaceFigure.HAIR_MESH_W + 1) + faceCol) * 2
        assertEquals(faceCol / FaceFigure.HAIR_MESH_W.toFloat() * 740f, verts[faceIdx], 0.001f)
        assertEquals(faceRow / FaceFigure.HAIR_MESH_H.toFloat() * 705f, verts[faceIdx + 1], 0.001f)
        // A hair vertex in the hair zone (row 10, col 2) moves over time.
        val hairIdx = (10 * (FaceFigure.HAIR_MESH_W + 1) + 2) * 2
        val later = FloatArray(verts.size)
        hairMeshVertices(1f, 1f, 740f, 705f, later)
        assertTrue(verts[hairIdx] != later[hairIdx])
        assertTrue(verts[hairIdx + 1] != later[hairIdx + 1])
    }

    @Test
    fun `face image is centred and untilted at rest`() {
        // At t = 0 with no gesture, the face sits centred: no drift, no tilt.
        val frame = faceImageFrame(tSec = 0f, talkLevel = 0f)
        assertEquals(0f, frame.driftX, 0.0001f)
        assertEquals(0f, frame.driftY, 0.0001f)
        assertEquals(0f, frame.tiltDeg, 0.0001f)
    }

    @Test
    fun `face glow brightens with the voice and is calm when quiet`() {
        val quiet = faceImageFrame(tSec = 0f, talkLevel = 0f)
        assertEquals(0f, quiet.talkGlow, 0.0001f)
        val speaking = faceImageFrame(tSec = 1f, talkLevel = 1f)
        assertTrue(speaking.talkGlow > 0f)
    }

    @Test
    fun `face nod gesture keeps the portrait locked and only boosts hair flow`() {
        val idle = faceImageFrame(tSec = 0f, talkLevel = 0f, gesture = null, gestureProgress = 0f)
        val nod = faceImageFrame(tSec = 0f, talkLevel = 0f, gesture = "nod", gestureProgress = 0.5f)
        assertEquals(idle.driftY, nod.driftY, 0.0001f)
        assertEquals(0f, nod.driftY, 0.0001f)
        assertTrue(nod.hairBoost > idle.hairBoost)
    }

    @Test
    fun `face wave gesture boosts the hair flow`() {
        val idle = faceImageFrame(tSec = 0f, talkLevel = 0f, gesture = null, gestureProgress = 0f)
        val wave = faceImageFrame(tSec = 0f, talkLevel = 0f, gesture = "wave", gestureProgress = 0.5f)
        assertTrue(wave.hairBoost > idle.hairBoost)
    }

    @Test
    fun `face hair mesh does not ripple the body below the shoulder line`() {
        // 0.2.56: the 0.2.55 phone test showed the waves rippling the body
        // like a reflection on water. Below the shoulder line the warp is
        // masked out — the bottom row (v = 1) never moves at all, even at
        // full wave boost.
        val verts = FloatArray((FaceFigure.HAIR_MESH_W + 1) * (FaceFigure.HAIR_MESH_H + 1) * 2)
        val later = FloatArray(verts.size)
        hairMeshVertices(0f, 1f, 740f, 705f, verts)
        hairMeshVertices(2f, 2.5f, 740f, 705f, later)
        for (col in 0..FaceFigure.HAIR_MESH_W) {
            val idx = (FaceFigure.HAIR_MESH_H * (FaceFigure.HAIR_MESH_W + 1) + col) * 2
            assertEquals(col / FaceFigure.HAIR_MESH_W.toFloat() * 740f, verts[idx], 0.001f)
            assertEquals(705f, verts[idx + 1], 0.001f)
            assertEquals(verts[idx], later[idx], 0.001f)
            assertEquals(verts[idx + 1], later[idx + 1], 0.001f)
        }
    }

    @Test
    fun `face scarf sways gently and the hair moves more than the scarf`() {
        // 0.2.61: the chest scarf (v 0.55–0.92) sways gently in both axes,
        // like cloth in a light breeze. Hair movement remains more pronounced.
        val dw = 740f
        val dh = 705f
        val size = (FaceFigure.HAIR_MESH_W + 1) * (FaceFigure.HAIR_MESH_H + 1) * 2
        val scarfIdx = (18 * (FaceFigure.HAIR_MESH_W + 1) + 8) * 2
        val hairIdx = (10 * (FaceFigure.HAIR_MESH_W + 1) + 2) * 2
        var scarfMaxShift = 0f
        var hairMaxShift = 0f
        var scarfFirstX = 0f
        var scarfLaterX = 0f
        for (step in 0..12) {
            val t = step * 0.25f
            val verts = FloatArray(size)
            hairMeshVertices(t, 1f, dw, dh, verts)
            val scarfShift = kotlin.math.abs(verts[scarfIdx] - 8f / 16f * dw)
            val hairShift = kotlin.math.abs(verts[hairIdx] - 2f / 16f * dw)
            scarfMaxShift = maxOf(scarfMaxShift, scarfShift)
            hairMaxShift = maxOf(hairMaxShift, hairShift)
            // The scarf has a very small, separate vertical breeze motion.
            val scarfVerticalShift = kotlin.math.abs(verts[scarfIdx + 1] - 18f / 24f * dh)
            assertTrue(scarfVerticalShift <= 0.003f * dh)
            if (step == 0) scarfFirstX = verts[scarfIdx]
            if (step == 8) scarfLaterX = verts[scarfIdx]
        }
        assertTrue(scarfMaxShift <= 0.009f * dw)
        assertTrue(scarfFirstX != scarfLaterX) // it does sway
        assertTrue(hairMaxShift > scarfMaxShift)
    }

    @Test
    fun `face hair mesh is calm at the top and free at the tips`() {
        // Top row (v = 0, weight = 0): no sideways shift at any time.
        val top = FloatArray((FaceFigure.HAIR_MESH_W + 1) * (FaceFigure.HAIR_MESH_H + 1) * 2)
        hairMeshVertices(1f, 1f, 740f, 705f, top)
        for (col in 0..FaceFigure.HAIR_MESH_W) {
            val idx = col * 2
            assertEquals(col / FaceFigure.HAIR_MESH_W.toFloat() * 740f, top[idx], 0.001f)
        }
        // Speaking boosts the wave: the same hair vertex moves more with amp 2.
        val calm = FloatArray(top.size)
        val loud = FloatArray(top.size)
        hairMeshVertices(1f, 1f, 740f, 705f, calm)
        hairMeshVertices(1f, 2f, 740f, 705f, loud)
        // A hair vertex in the hair zone (row 10, col 2): base x is 92.5.
        val hairIdx = (10 * (FaceFigure.HAIR_MESH_W + 1) + 2) * 2
        val calmShift = kotlin.math.abs(calm[hairIdx] - 2f / 16f * 740f)
        val loudShift = kotlin.math.abs(loud[hairIdx] - 2f / 16f * 740f)
        assertTrue(calmShift > 0f)
        assertTrue(loudShift > calmShift)
    }

    @Test
    fun `gesture envelope is zero outside and one in the middle`() {
        assertEquals(0f, gestureEnvelope(-0.1f, 0.2f, 0.3f), 0.0001f)
        assertEquals(0f, gestureEnvelope(1.5f, 0.2f, 0.3f), 0.0001f)
        assertEquals(1f, gestureEnvelope(0.5f, 0.2f, 0.3f), 0.0001f)
        assertTrue(gestureEnvelope(0.1f, 0.2f, 0.3f) > 0f)
        assertTrue(gestureEnvelope(0.1f, 0.2f, 0.3f) < 1f)
    }

    // ---- 0.2.57: chat-mic language ------------------------------------------

    @Test
    fun `chat mic language round-trips through its tag and falls back to Bengali`() {
        ChatMicLanguage.values().forEach { language ->
            assertEquals(language, ChatMicLanguage.fromTag(language.tag))
        }
        assertEquals(ChatMicLanguage.BENGALI, ChatMicLanguage.fromTag("bn-BD"))
        assertEquals(ChatMicLanguage.HINDI, ChatMicLanguage.fromTag("hi-IN"))
        assertEquals(ChatMicLanguage.URDU, ChatMicLanguage.fromTag("ur-PK"))
        assertEquals(ChatMicLanguage.BENGALI, ChatMicLanguage.fromTag("xx-YY"))
        assertEquals(ChatMicLanguage.BENGALI, ChatMicLanguage.fromTag(null))
        assertEquals(ChatMicLanguage.BENGALI, ChatMicLanguage.fromTag(""))
    }

    // ---- 0.0.123: black Jarvis HOME commands and core visuals -----------------

    @Test
    fun `HOME chat commands open and hide the existing popup`() {
        assertEquals(HomeCommand.OPEN_CHAT, HomeCommandParser.parse("open chat"))
        assertEquals(HomeCommand.OPEN_CHAT, HomeCommandParser.parse("OPEN CHAT!"))
        assertEquals(HomeCommand.OPEN_CHAT, HomeCommandParser.parse("chat box খোলো"))
        assertEquals(HomeCommand.OPEN_CHAT, HomeCommandParser.parse("chat box kholo"))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("hide chat"))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("chat box লুকাও"))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("chat box lukao"))
    }

    @Test
    fun `HOME settings command opens Settings in English and Bengali`() {
        assertEquals(HomeCommand.OPEN_SETTINGS, HomeCommandParser.parse("open settings"))
        assertEquals(HomeCommand.OPEN_SETTINGS, HomeCommandParser.parse("settings খোলো"))
        assertEquals(HomeCommand.OPEN_SETTINGS, HomeCommandParser.parse("settings kholo"))
        // 0.0.127: settings closes by voice too (live stays connected while open).
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("settings বন্ধ করো"))
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("close settings"))
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("সেটিং বন্ধ করো"))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("chat box বন্ধ করো"))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("close chat"))
        // 0.0.128: bare close while the screen is open, and earlier buffer
        // speech must not veto the command.
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("বন্ধ করো", chatOpen = true))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("এটা close করো", chatOpen = true))
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("বন্ধ করে দাও", settingsOpen = true))
        assertEquals(null, HomeCommandParser.parse("বন্ধ করো"))
        assertEquals(
            HomeCommand.HIDE_CHAT,
            HomeCommandParser.parse("না ওটা না chat box বন্ধ করো", chatOpen = true)
        )
        assertEquals(null, HomeCommandParser.parse("chat box বন্ধ করো না", chatOpen = true))
    }

    @Test
    fun `all requested sleep phrases are deterministic commands`() {
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("sleep mode-এ যাও"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("sleep"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("ঘুমাও"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("bye Jarves"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("SLEEP, JARVES"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("Jarves, please sleep"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("sleep mode e jao"))
        assertEquals(HomeCommand.OPEN_SETTINGS, HomeCommandParser.parse("সেটিং ওপেন করো"))
        assertEquals(HomeCommand.OPEN_SETTINGS, HomeCommandParser.parse("settings opin করো"))
        assertEquals(HomeCommand.OPEN_CHAT, HomeCommandParser.parse("চ্যাট ওপেন করো"))
        assertEquals(HomeCommand.OPEN_CHAT, HomeCommandParser.parse("chat opin"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("বাই জার্ভিস"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("আচ্ছা ঠিক আছে bye jarves"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("স্লিপ মোডে যাও"))
        // 0.0.127: sleep by the user-chosen name.
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("bye Maya", "Maya"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("বাই মায়া", "মায়া"))
        assertEquals(HomeCommand.SLEEP, HomeCommandParser.parse("Maya ঘুমাও", "Maya"))
        assertEquals(null, HomeCommandParser.parse("bye Maya"))
    }

    @Test
    fun `ordinary speech and negated HOME commands are not intercepted`() {
        assertEquals(null, HomeCommandParser.parse("What is the weather today?"))
        assertEquals(null, HomeCommandParser.parse("don't sleep"))
        assertEquals(null, HomeCommandParser.parse("ঘুমাও না"))
        assertEquals(null, HomeCommandParser.parse("do not open chat"))
        assertEquals(null, HomeCommandParser.parse("how do I open chat?"))
        assertEquals(HomeCommand.OPEN_CHAT, HomeCommandParser.parse("Jarves, please open chat"))
        assertEquals(null, HomeCommandParser.parse("   "))
    }

    @Test
    fun `core mapping distinguishes listening speaking and explicit sleep`() {
        assertEquals(
            HomeCoreVisualState.LISTENING,
            homeCoreVisualState(
                wakeState = WakeWordState.LISTENING,
                voiceState = AvatarVoiceState.IDLE,
                connected = false,
                connecting = false
            )
        )
        assertEquals(
            HomeCoreVisualState.SPEAKING,
            homeCoreVisualState(
                wakeState = WakeWordState.AWAKE,
                voiceState = AvatarVoiceState.SPEAKING,
                connected = true,
                connecting = false
            )
        )
        assertEquals(
            HomeCoreVisualState.SLEEP_OFF,
            homeCoreVisualState(
                wakeState = WakeWordState.AWAKE,
                voiceState = AvatarVoiceState.SPEAKING,
                connected = true,
                connecting = false,
                sleepRequested = true
            )
        )
    }

    @Test
    fun `core is off when there is no active listener or live session`() {
        assertEquals(
            HomeCoreVisualState.SLEEP_OFF,
            homeCoreVisualState(
                wakeState = WakeWordState.SLEEPING,
                voiceState = AvatarVoiceState.IDLE,
                connected = false,
                connecting = false
            )
        )
        assertEquals(
            HomeCoreVisualState.SLEEP_OFF,
            homeCoreVisualState(
                wakeState = WakeWordState.LISTENING,
                voiceState = AvatarVoiceState.IDLE,
                connected = false,
                connecting = false,
                listeningAvailable = false
            )
        )
    }

    @Test
    fun `core specs have exact distinct colors pill text and pulse behavior`() {
        val listening = homeCoreVisualSpec(HomeCoreVisualState.LISTENING)
        val speaking = homeCoreVisualSpec(HomeCoreVisualState.SPEAKING)
        val sleep = homeCoreVisualSpec(HomeCoreVisualState.SLEEP_OFF)
        assertEquals(0xFF2EE6C8L, listening.coreColor)
        assertEquals(0xFF0FBFA8L, listening.glowColor)
        assertEquals("LISTENING", listening.pillText)
        assertEquals(0xFF2EE6C8L, listening.pillColor)
        assertEquals(0xFFD8FFF6L, listening.pillTextColor)
        assertTrue(listening.animatedPulse)
        assertEquals(0xFFFFB84DL, speaking.coreColor)
        assertEquals(0xFFFF8A00L, speaking.glowColor)
        assertEquals("SPEAKING", speaking.pillText)
        assertEquals(0xFFB07A2EL, speaking.pillColor)
        assertEquals(0xFFFFE8C8L, speaking.pillTextColor)
        assertTrue(speaking.animatedPulse)
        assertEquals(0xFF33414DL, sleep.coreColor)
        assertEquals(0xFF1B252DL, sleep.glowColor)
        assertEquals("SLEEP", sleep.pillText)
        assertEquals(0xFF707780L, sleep.pillColor)
        assertEquals(0xFF9AA3ADL, sleep.pillTextColor)
        assertFalse(sleep.animatedPulse)
        // 0.0.127: helper text shows the chosen name, never a fixed Jarves.
        assertTrue(homeCoreVisualSpec(HomeCoreVisualState.LISTENING, "Maya").helperText.contains("Bye Maya"))
        assertTrue(homeCoreVisualSpec(HomeCoreVisualState.SPEAKING, "মায়া").helperText.startsWith("মায়া"))
        assertFalse(homeCoreVisualSpec(HomeCoreVisualState.LISTENING, "Maya").helperText.contains("Jarves"))
        assertTrue(listening.coreColor != speaking.coreColor)
        assertTrue(speaking.pillText != sleep.pillText)
    }

    @Test
    fun `0 0 129 settings and chat commands parse in his exact words`() {
        // His words: app Settings, not phone Settings — deterministic, no refusal path.
        assertEquals(HomeCommand.OPEN_SETTINGS, HomeCommandParser.parse("সেটিং ওপেন করো"))
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("সেটিং ক্লোজ করো", settingsOpen = true))
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("settings close করো", settingsOpen = true))
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("বন্ধ করো", settingsOpen = true))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("চ্যাটবক্স বন্ধ করো", chatOpen = true))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("চ্যাট ক্লোজ করো", chatOpen = true))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("বন্ধ করো", chatOpen = true))
        assertEquals(HomeCommand.OPEN_CHAT, HomeCommandParser.parse("চ্যাটবক্স ওপেন করো"))
        // Negation never closes.
        assertEquals(null, HomeCommandParser.parse("বন্ধ করো না", chatOpen = true))
        assertEquals(null, HomeCommandParser.parse("বন্ধ করো না", settingsOpen = true))
        assertEquals(null, HomeCommandParser.parse("সেটিং বন্ধ করো না", settingsOpen = true))
    }

    @Test
    fun `0 0 129 wake call uses the chosen name`() {
        assertTrue(HomeCommandParser.isWakeCall("Hello Maya", "Maya"))
        assertTrue(HomeCommandParser.isWakeCall("হ্যালো মায়া", "Maya"))
        assertTrue(HomeCommandParser.isWakeCall("মায়া", "Maya"))
        assertTrue(HomeCommandParser.isWakeCall("Maya", "মায়া"))
        assertTrue(HomeCommandParser.isWakeCall("Hello Riya", "Riya"))
        assertFalse(HomeCommandParser.isWakeCall("Hello Maya", "Riya"))
        assertFalse(HomeCommandParser.isWakeCall("Bye Maya", "Maya"))
        assertFalse(HomeCommandParser.isWakeCall("Maya ঘুমাও", "Maya"))
        assertTrue(homeCoreVisualSpec(HomeCoreVisualState.SLEEP_OFF, "Maya").helperText.contains("Hello Maya"))
    }

    @Test
    fun `0 0 130 plain close closes the front window`() {
        // His rule: plain "close করো" = the window in front; named = named.
        for (phrase in listOf("close করো", "ক্লোজ করে দাও", "close করে দাও", "বন্ধ করো তো", "close it", "বন্ধ করে ফেলো")) {
            assertEquals(phrase, HomeCommand.HIDE_CHAT, HomeCommandParser.parse(phrase, chatOpen = true))
            assertEquals(phrase, HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse(phrase, settingsOpen = true))
            assertEquals(phrase, null, HomeCommandParser.parse(phrase))
        }
        // Settings is the front screen if both flags are set.
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("close করো", chatOpen = true, settingsOpen = true))
        // Named close still wins for its own screen.
        assertEquals(HomeCommand.CLOSE_SETTINGS, HomeCommandParser.parse("settings close করো", chatOpen = true))
        assertEquals(HomeCommand.HIDE_CHAT, HomeCommandParser.parse("চ্যাটবক্স close করো", settingsOpen = true))
        assertEquals(null, HomeCommandParser.parse("close করো না", chatOpen = true))
    }

    @Test
    fun `0 0 130 bye variants sleep every time`() {
        for (phrase in listOf("Bye Maya", "Bye bye Maya", "বাই মায়া", "বাই বাই মায়া", "Maya bye bye", "মায়া ঘুমিয়ে যাও", "sleep mode এ যাও", "স্লিপ মোডে যাও")) {
            assertEquals(phrase, HomeCommand.SLEEP, HomeCommandParser.parse(phrase, "Maya"))
        }
        assertEquals(null, HomeCommandParser.parse("Bye Maya না", "Maya"))
    }
}
