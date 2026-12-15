package com.sojibhuiya.jarves.intelligence

import com.sojibhuiya.jarves.apiproviders.MiniJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * Guards the exact payload sent to Gemini Live: the Design 4 tool architecture (a `search_web`
 * function, never the built-in `googleSearch` tool), the injected date/time context and the
 * honesty rules.
 */
class LiveSessionConfigTest {

    private val snapshot = TimeContext.snapshot(Instant.parse("2026-11-09T10:15:00Z"), ZoneId.of("Europe/Paris"))

    private fun setup(searchTool: LiveSearchTool): Map<*, *> {
        val json = LiveSessionConfig.setupJson(
            model = "gemini-3.8-live",
            voiceName = "Aoede",
            systemInstruction = LiveSessionConfig.systemInstruction("Jarves", snapshot, searchTool),
            searchTool = searchTool
        )
        return MiniJson.parse(json) as Map<*, *>
    }

    private fun setup(searchEnabled: Boolean): Map<*, *> = setup(
        if (searchEnabled) LiveSearchTool.FUNCTION_NON_BLOCKING else LiveSearchTool.NONE
    )

    @Test
    fun declaresSearchFunctionAndVideoFunctionsAndNeverGoogleSearch() {
        val setup = setup(true)["setup"] as Map<*, *>
        val tools = setup["tools"] as List<*>
        assertEquals("exactly one tool entry", 1, tools.size)
        val tool = tools.single() as Map<*, *>

        // Design 4: the only tool is functions the app answers itself.
        assertEquals(setOf("functionDeclarations"), tool.keys)
        assertFalse("the built-in Live search tool must never be declared", tool.containsKey("googleSearch"))
        assertNull(tool["googleSearch"])
        assertNull(tool["functionCalling"])

        // 0.2.20: search_web plus the three video functions, in one declarations list.
        // 0.2.38: plus the browse function.
        val declarations = (tool["functionDeclarations"] as List<*>).map { it as Map<*, *> }
        assertEquals(
            listOf(
                LiveSessionConfig.FUNCTION_SEARCH_WEB,
                LiveSessionConfig.FUNCTION_SEARCH_VIDEOS,
                LiveSessionConfig.FUNCTION_PLAY_VIDEO,
                LiveSessionConfig.FUNCTION_CONTROL_PLAYBACK,
                LiveSessionConfig.FUNCTION_BROWSE
            ),
            declarations.map { it["name"] }
        )
        val declaration = declarations.single { it["name"] == LiveSessionConfig.FUNCTION_SEARCH_WEB }
        assertEquals("search_web", declaration["name"])
        assertEquals("NON_BLOCKING", declaration["behavior"])

        // The parameter schema the app parses back out of `args`.
        val parameters = declaration["parameters"] as Map<*, *>
        assertEquals("OBJECT", parameters["type"])
        assertEquals(listOf("query"), parameters["required"])
        val query = (parameters["properties"] as Map<*, *>)["query"] as Map<*, *>
        assertEquals("STRING", query["type"])
        assertTrue((query["description"] as String).isNotBlank())

        // The video functions carry the arguments the runner parses.
        val searchVideos = declarations.single { it["name"] == LiveSessionConfig.FUNCTION_SEARCH_VIDEOS }
        assertEquals(
            listOf("query"),
            ((searchVideos["parameters"] as Map<*, *>)["required"] as List<*>)
        )
        val playVideo = declarations.single { it["name"] == LiveSessionConfig.FUNCTION_PLAY_VIDEO }
        assertEquals(
            listOf("videoId"),
            ((playVideo["parameters"] as Map<*, *>)["required"] as List<*>)
        )
        val control = declarations.single { it["name"] == LiveSessionConfig.FUNCTION_CONTROL_PLAYBACK }
        assertEquals(
            listOf("action"),
            ((control["parameters"] as Map<*, *>)["required"] as List<*>)
        )
        // 0.2.37: the model only calls actions the declaration names — mute,
        // unmute and close were missing, so the phone test could not mute.
        // 0.2.39: minimize and maximize were missing the same way — the
        // 0.2.38 phone test could not minimize the browser by voice.
        assertEquals(
            listOf("pause", "resume", "mute", "unmute", "next", "previous", "stop", "close", "close_card", "minimize", "maximize", "volume_up", "volume_down", "volume_set", "volume_get"),
            (((control["parameters"] as Map<*, *>)["properties"] as Map<*, *>)["action"] as Map<*, *>)["enum"]
        )
        // 0.2.38: the browser function — the model only calls actions the
        // declaration names, so scroll, open, search and click are all listed.
        val browse = declarations.single { it["name"] == LiveSessionConfig.FUNCTION_BROWSE }
        assertEquals(
            listOf("action"),
            ((browse["parameters"] as Map<*, *>)["required"] as List<*>)
        )
        assertEquals(
            listOf("scroll_up", "scroll_down", "open_url", "search", "list_links", "click_link"),
            (((browse["parameters"] as Map<*, *>)["properties"] as Map<*, *>)["action"] as Map<*, *>)["enum"]
        )
    }

    @Test
    fun theBlockingFallbackKeepsTheFunctionButDropsTheBehaviorField() {
        val blocking = setup(LiveSearchTool.FUNCTION_BLOCKING)["setup"] as Map<*, *>
        val tool = (blocking["tools"] as List<*>).single() as Map<*, *>
        assertFalse(tool.containsKey("googleSearch"))
        val declarations = (tool["functionDeclarations"] as List<*>).map { it as Map<*, *> }
        assertEquals(5, declarations.size)
        val declaration = declarations.single { it["name"] == "search_web" }
        // No `behavior` key at all: the server then applies its blocking default.
        assertFalse("a blocking declaration must not carry behavior", declaration.containsKey("behavior"))
        declarations.forEach {
            assertFalse("no blocking declaration carries behavior", it.containsKey("behavior"))
        }
        // Same schema, so a retry changes nothing the model depends on.
        assertEquals(
            LiveSessionConfig.searchFunctionDeclaration(nonBlocking = true)["parameters"],
            declaration["parameters"]
        )
    }

    @Test
    fun onlyTheBuiltInModeDeclaresGoogleSearchAndTheFunctionModesNeverDo() {
        // 0.2.6 adds a fourth tool value, and the rule it must obey is exact:
        //  * GOOGLE_SEARCH_BUILT_IN sends `googleSearch` and no function,
        //  * the two function modes send `search_web` and no `googleSearch` (Design 4), because a
        //    session that declares the Live grounding tool is refused wholesale when the project
        //    has no Live grounding entitlement,
        //  * NONE sends no tools at all.
        LiveSearchTool.entries.forEach { mode ->
            val setup = setup(mode)["setup"] as Map<*, *>
            val encoded = MiniJson.encode(setup)
            when (mode) {
                LiveSearchTool.NONE -> {
                    assertNull("$mode must send no tools at all", setup["tools"])
                    assertFalse(encoded.contains("googleSearch"))
                }
                LiveSearchTool.GOOGLE_SEARCH_BUILT_IN -> {
                    assertTrue("$mode must declare googleSearch", encoded.contains("googleSearch"))
                    assertFalse("$mode must not declare a function", encoded.contains("functionDeclarations"))
                }
                LiveSearchTool.FUNCTION_NON_BLOCKING,
                LiveSearchTool.FUNCTION_BLOCKING -> {
                    assertNotNull("$mode must declare a function", setup["tools"])
                    assertFalse("$mode must not contain googleSearch", encoded.contains("googleSearch"))
                }
            }
        }
    }

    @Test
    fun payloadKeepsTheExistingModelVoiceAndAudioModality() {
        val setup = setup(true)["setup"] as Map<*, *>
        assertEquals("models/gemini-3.8-live", setup["model"])
        val generationConfig = setup["generationConfig"] as Map<*, *>
        assertEquals(listOf("AUDIO"), generationConfig["responseModalities"])
        val voice = ((generationConfig["speechConfig"] as Map<*, *>)["voiceConfig"] as Map<*, *>)["prebuiltVoiceConfig"] as Map<*, *>
        assertEquals("Aoede", voice["voiceName"])
        assertTrue(setup.containsKey("inputAudioTranscription"))
        assertTrue(setup.containsKey("outputAudioTranscription"))
    }

    @Test
    fun instructionCarriesTheCurrentDateAndDhakaTime() {
        val setup = setup(true)["setup"] as Map<*, *>
        val parts = (setup["systemInstruction"] as Map<*, *>)["parts"] as List<*>
        val text = (parts.single() as Map<*, *>)["text"] as String

        assertTrue(text.contains("9 November 2026"))
        assertTrue(text.contains("Asia/Dhaka"))
        assertTrue(text.contains("16:15"))              // Dhaka time for 10:15Z
        assertTrue(text.contains("Never state a date"))
        assertTrue(text.contains("Jarves"))
    }

    @Test
    fun searchInstructionRequiresCheckingFirstAndSayingSo() {
        val text = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.FUNCTION_NON_BLOCKING)
        assertTrue(LiveSessionConfig.searchEnabled(text))
        // 0.2.7: the function is named once, and only for current/time-sensitive facts.
        assertTrue(text.contains("`search_web` only for current or time-sensitive facts", ignoreCase = true))
        // The user must hear that a check is happening, not silence and not a guess.
        assertTrue(text.contains("দেখে নিচ্ছি"))
        assertTrue(text.contains("Do not guess before the result arrives", ignoreCase = true))
        assertTrue(text.contains("most recent sources", ignoreCase = true))
        assertTrue(text.contains("name the source you used", ignoreCase = true))
        // ...and small talk / arithmetic / definitions must be excluded in so many words.
        assertTrue(text.contains("Never call it for small talk, arithmetic or definitions", ignoreCase = true))
    }

    @Test
    fun instructionWithoutTheFunctionIsHonestAboutBeingUnableToVerify() {
        val text = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.NONE)
        assertFalse(LiveSessionConfig.searchEnabled(text))
        assertTrue(text.contains("Web search is NOT available", ignoreCase = true))
        assertTrue(text.contains("cannot verify live information", ignoreCase = true))
    }

    @Test
    fun withoutTheFunctionNoToolsKeyIsSent() {
        val setup = setup(false)["setup"] as Map<*, *>
        assertNull(setup["tools"])
    }

    @Test
    fun fallbackPayloadDiffersOnlyInToolsAndInstruction() {
        val grounded = setup(true)["setup"] as Map<*, *>
        val fallback = setup(false)["setup"] as Map<*, *>

        // The recovery must change nothing else: same model, same voice, same modalities, same
        // transcription flags.
        assertEquals(
            grounded.keys - setOf("tools", "systemInstruction"),
            fallback.keys - setOf("tools", "systemInstruction")
        )
        assertEquals(grounded["model"], fallback["model"])
        assertEquals(grounded["generationConfig"], fallback["generationConfig"])
        assertEquals(grounded["inputAudioTranscription"], fallback["inputAudioTranscription"])
        assertEquals(grounded["outputAudioTranscription"], fallback["outputAudioTranscription"])
        assertNotNull(grounded["tools"])
        assertNull(fallback["tools"])
    }

    // ---- 0.2.19: the re-verify rule ------------------------------------------------------

    @Test
    fun verifyRuleRequiresAFreshSearchInsteadOfAnAnswerFromMemory() {
        // The 0.2.18 phone report: "শিওর?" about a dollar rate got "আমি এই তথ্যটি এখন যাচাই
        // করতে পারছি না" and then a vague "technical problem" — both from memory, no re-check.
        val text = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.FUNCTION_NON_BLOCKING)
        assertTrue(text.contains(LiveSessionConfig.MARK_VERIFY_RULE))
        assertTrue("the Bengali challenge must be named", text.contains("শিওর?"))
        assertTrue("the English challenge must be named", text.contains("are you sure?"))
        assertTrue("the re-check must name the original question", text.contains("ORIGINAL question"))
        assertTrue("the re-check must be a fresh search", text.contains("forceRefresh: true"))
        assertTrue("the user must hear a re-check is happening", text.contains("আবার দেখে নিচ্ছি"))
        assertTrue("no answer from memory", text.contains("Never answer from memory"))
        assertTrue("no vague technical excuse", text.contains("technical problem"))
    }

    @Test
    fun searchWebDeclaresTheForceRefreshFlagButDoesNotRequireIt() {
        val declaration = LiveSessionConfig.searchFunctionDeclaration(nonBlocking = true)
        val parameters = declaration["parameters"] as Map<*, *>
        // Only the query is required: a normal search must not have to say anything about refresh.
        assertEquals(listOf("query"), parameters["required"])
        val properties = parameters["properties"] as Map<*, *>
        val forceRefresh = properties["forceRefresh"] as Map<*, *>
        assertEquals("BOOLEAN", forceRefresh["type"])
        assertTrue((forceRefresh["description"] as String).contains("verify", ignoreCase = true))
    }

    @Test
    fun builtInSearchModeAlsoReVerifiesInsteadOfAnsweringFromMemory() {
        val text = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.GOOGLE_SEARCH_BUILT_IN)
        assertTrue(text.contains("verify your previous answer", ignoreCase = true))
        assertTrue(text.contains("search again instead of answering from memory", ignoreCase = true))
    }

    // ---- 0.2.12 (B1): injected text must finish the turn ---------------------------------

    @Test
    fun injectedTextCompletesTheTurnSoTheServerActuallyGenerates() {
        // API reference (https://ai.google.dev/api/live): "If true, indicates that the server
        // content generation should start with the currently accumulated prompt. Otherwise, the
        // server awaits additional messages before starting generation."
        val json = LiveSessionConfig.turnCompletingClientContentJson(
            GroundingPolicy.fallbackNotice(groundingAvailable = true)
        )
        val clientContent = (MiniJson.parse(json) as Map<*, *>)["clientContent"] as Map<*, *>
        assertEquals("the injected text must start a generation", true, clientContent["turnComplete"])
        assertEquals(setOf("role", "parts"), ((clientContent["turns"] as List<*>).single() as Map<*, *>).keys)
    }

    @Test
    fun bothInjectedMessagesUseTheTurnCompletingHelper() {
        // The two paths that inject text into a running session: the "could not verify" notice and
        // the date/time refresh. Both are built through the same helper, so neither can silently
        // fall back to turnComplete = false again.
        val notice = LiveSessionConfig.turnCompletingClientContentJson(
            GroundingPolicy.fallbackNotice(groundingAvailable = false)
        )
        val timeSync = LiveSessionConfig.turnCompletingClientContentJson(
            TimeContext.refreshMessage(snapshot)
        )
        for (json in listOf(notice, timeSync)) {
            val clientContent = (MiniJson.parse(json) as Map<*, *>)["clientContent"] as Map<*, *>
            assertEquals(true, clientContent["turnComplete"])
            val text = (((clientContent["turns"] as List<*>).single() as Map<*, *>)["parts"] as List<*>)
                .single().let { (it as Map<*, *>)["text"] as String }
            assertTrue(text.isNotBlank())
        }
    }

    // ---- 0.2.12 (D1): transcription language hints ---------------------------------------

    @Test
    fun inputTranscriptionCarriesBengaliEnglishHindiAndUrduHints() {
        // API reference, AudioTranscriptionConfig (https://ai.google.dev/api/live):
        // "`languageCodes[]` — Optional. BCP-47 language codes providing hints about the languages
        //  present in the audio. If omitted or empty, defaults to automatic language detection."
        // 0.2.57: Hindi and Urdu join Bengali and English — the user requires all four to be
        // transcribed correctly, so the hint list grows to four.
        val setup = setup(true)["setup"] as Map<*, *>
        val transcription = setup["inputAudioTranscription"] as Map<*, *>
        assertEquals(listOf("bn-BD", "en-US", "hi-IN", "ur-PK"), transcription["languageCodes"])
        assertEquals(LiveSessionConfig.TRANSCRIPTION_LANGUAGE_CODES, transcription["languageCodes"])
        assertEquals(setOf("languageCodes"), transcription.keys)
    }

    @Test
    fun outputTranscriptionStaysUntouchedBecauseOnlyTheInstructionControlsSpeech() {
        val setup = setup(true)["setup"] as Map<*, *>
        // No languageCodes here: the docs offer no field that changes the *spoken* language, so the
        // LANGUAGE RULE in the system instruction remains the only lever. Adding a hint here would
        // only claim something the app cannot prove.
        assertEquals(emptyMap<String, Any?>(), setup["outputAudioTranscription"])
    }

    @Test
    fun theFallbackToNoSearchKeepsTheSameTranscriptionHints() {
        val grounded = setup(true)["setup"] as Map<*, *>
        val fallback = setup(false)["setup"] as Map<*, *>
        assertEquals(grounded["inputAudioTranscription"], fallback["inputAudioTranscription"])
    }

    // ---- 0.2.12 (D2): exactly one "say it first" rule ------------------------------------

    @Test
    fun thereIsExactlyOneRuleThatAsksForTheSpokenAcknowledgement() {
        val text = LiveSessionConfig.systemInstruction(
            "Jarves", snapshot, LiveSearchTool.FUNCTION_NON_BLOCKING
        )
        assertEquals("one acknowledgement rule, not two", 1, countOf(text, "STEP 1 — FIRST"))
        assertFalse(
            "the second, contradictory 'Before calling it, say one short line' rule is gone",
            text.contains("Before calling it, say one short line")
        )
        // ...and the wording the phone asked for is still offered.
        assertTrue(text.contains("দেখছি"))
        assertTrue(text.contains("দেখে নিচ্ছি"))
        // 0.2.68: the waiting line must come before the search, never after,
        // and the wording is varied naturally, not one fixed line.
        assertTrue(text.contains("Say it BEFORE calling"))
        assertTrue(text.contains("Vary the wording naturally"))
    }

    @Test
    fun theSearchInstructionIsShorterThanTheTwoRuleVersion() {
        val text = LiveSessionConfig.systemInstruction(
            "Jarves", snapshot, LiveSearchTool.FUNCTION_NON_BLOCKING
        )
        // The duplicate paragraph was ~230 characters of the instruction; the one-rule version must
        // stay below a ceiling so it cannot grow back by accident. 0.2.20 raised the ceiling
        // from 3,000 to 3,300: the VIDEOS rule adds ~280 characters and the instruction is
        // ~3,220. 0.2.21 raised it from 3,300 to 3,400: the strengthened VIDEOS rule adds
        // ~120 more characters (search AT ONCE, play AT ONCE when they pick) and the
        // instruction is ~3,340. 0.2.38 raised it from 3,400 to 3,700: the BROWSER rule
        // adds ~200 characters and the instruction is ~3,540. 0.2.39 keeps the ceiling
        // at 3,700: minimize/maximize in the VIDEOS rule adds ~20 characters and the
        // instruction is ~3,560. The guard still catches accidental growth.
        // 0.2.57 raised it from 3,700 to 3,900: the Hindi/Urdu language rule adds
        // ~90 characters and the instruction is now ~3,700-3,790.
        // 0.2.58 raised it from 3,900 to 4,000: the warm companion personality adds
        // ~160 characters and the instruction is now ~3,890. The guard still
        // catches accidental growth.
        // 0.2.59 raised it from 4,000 to 4,300: the LAUGH RULE adds ~275
        // characters and the instruction is now ~4,165. The guard still
        // catches accidental growth.
        // 0.2.64 raised it from 4,300 to 4,500: the LAUGH RULE now also forbids
        // writing the laugh as text, which adds ~126 characters and the
        // instruction is now ~4,293. The guard still catches accidental growth.
        // 0.2.75: raised to 5,600 for the Stonic-like delivery rules.
        // 0.2.74: raised to 5,200 for the smiling-voice and consistent-laugh rules.
        // 0.2.72: raised from 4,800 to 5,000 — the 0.2.71 voice-consistency rule
        // (never slip into a male/deeper voice) pushed the instruction just past
        // 4,800 and the length test failed both workflows. The guard still
        // catches accidental growth.
        // 0.2.81: raised to 6,600 — human-prosody rules (0.2.79) plus the
        // Bengali music/volume command mapping (0.2.80/0.2.81) pushed the
        // instruction past 6,000 and the length test failed the build.
        // 0.2.83: raised to 6,800 — the volume-silence rules (0.2.82/0.2.83:
        // silent only about volume, only while a song plays, percent
        // confirmed otherwise) pushed the instruction to ~6,623 and the
        // length test failed both workflows. The guard still catches
        // accidental growth.
        // 0.2.85: raised to 7,000 — the volume block was rewritten (+~200)
        // to say that a volume QUESTION is answered even during a song, to
        // name the Bengali percent words again (পঞ্চান্ন = 55, সত্তর = 70),
        // and to stop phrasing the quiet as an order the model might read
        // aloud ("no speaking" was spoken over the music in the 0.2.84
        // phone test). The guard still catches accidental growth.
        // 0.2.97: raised to 7,300 — the MEDIA NAME RULE (+~270) tells the
        // model to stay silent for casual talk during a song/video and act
        // only when called by name (Sojeeb's rule, 2026-12-15). The guard
        // still catches accidental growth.
        assertTrue("instruction length ${text.length}", text.length < 7_300)
    }

    @Test
    fun personalityIsAWarmPlayfulCompanionNotAFormalAssistant() {
        // 0.2.58: the user wants Jarves to talk like Stonic's Maya — warm, playful,
        // teasing, romantic companion ("Girlfriend — Flirty, teasing & romantic"),
        // not a formal assistant. The warmth and teasing apply in whatever language
        // the LANGUAGE RULE picks, so the instruction states them without naming
        // any one language.
        val text = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.FUNCTION_NON_BLOCKING)
        assertTrue(text.contains("warm, playful friend"))
        assertTrue(text.contains("not a formal assistant"))
        assertTrue(text.contains("Greet the user by name"))
        assertTrue(text.contains("care how they feel"))
        assertTrue(text.contains("Tease gently"))
        // 0.2.69: bright, youthful, lively delivery with playful nakhre (Maya-like).
        assertTrue(text.contains("bright, youthful and lively"))
        assertTrue(text.contains("playful nakhre"))
        // 0.2.71: voice must never slip into a male/deeper voice mid-talk.
        assertTrue(text.contains("never drop into a male, deep or different voice"))
        assertTrue(text.contains("never crude or over-familiar"))
        // 0.2.76: friend, not romantic — no jaan/babu/sona endearments.
        assertTrue(text.contains("never call the user jaan, babu, sona"))
        // The old wording is gone, and the character is never renamed: the name
        // comes from $assistantName (the user named it himself), never "Maya".
        assertFalse(text.contains("warm and capable personal voice assistant"))
        assertFalse(text.contains("Maya"))
        // The language list and the strict rule still stand.
        assertTrue(text.contains("Understand Bengali, English, Hindi, Urdu and Banglish"))
    }

    @Test
    fun laughRuleRequiresARealLaughSoundNeverTheWordsHaHa() {
        // 0.2.59: the 0.2.58 phone test showed Jarves speaking the words "ha ha"
        // flatly as text when told to laugh. Soni laughs as a real sound in her
        // voice, so the rule must say the laugh is a sound, never the words.
        val text = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.FUNCTION_NON_BLOCKING)
        assertTrue(text.contains(LiveSessionConfig.MARK_LAUGH_RULE))
        // 0.2.68: back to the soft laugh the user loved — the fuller, lively
        // 0.2.66/0.2.67 laugh was too big and he did not like it.
        assertTrue(text.contains("a genuine soft warm laugh or giggle in your voice"))
        assertTrue(text.contains("actually laugh out loud"))
        // 0.2.73: laugh must come at once, not after a long pause.
        assertTrue(text.contains("laugh at once"))
        // 0.2.74: smiling voice throughout; one consistent laugh style.
        assertTrue(text.contains("smile in your voice"))
        // 0.2.75: Stonic-like delivery — pauses, emphasis, end laugh, questions back.
        assertTrue(text.contains("natural little pauses"))
        // 0.2.79: human prosody — pitch movement, mood tone, thinking sounds.
        assertTrue(text.contains("pitch rise and fall"))
        assertTrue(text.contains("laugh while talking"))
        assertTrue(text.contains("thinking sound"))
        // 0.2.80: Bengali music/volume command mapping.
        assertTrue(text.contains("volume_up"))
        assertTrue(text.contains("volume_set"))
        assertTrue(text.contains("volume_get"))
        assertTrue(text.contains("ONLY about volume"))
        assertTrue(text.contains("naturally mix"))
        // 0.2.85: a volume QUESTION is answered even during a song (the 0.2.84
        // phone test asked "এখন volume কত %?" over music and got nothing), and
        // the Bengali percent words are named so "পঞ্চান্ন করো" is 55.
        assertTrue(text.contains("a question is not a command"))
        assertTrue(text.contains("পঞ্চান্ন = 55"))
        assertTrue(text.contains("সত্তর = 70"))
        // The quiet must never be phrased as a ban on speaking: the phone
        // heard "no speaking" spoken aloud over the music.
        assertTrue(text.contains("never announce quiet or say you cannot speak"))
        // The tool's own description must name the phone volume, or a volume
        // command with nothing playing reads as a function it cannot serve.
        val controls = LiveSessionConfig.controlPlaybackDeclaration(nonBlocking = true)
        assertTrue((controls["description"] as String).contains("PHONE"))
        assertTrue(text.contains("end your reply with a soft little laugh"))
        assertTrue(text.contains("ask the user a question back"))
        // 0.2.77: laugh sized to the moment, judged by Jarves itself.
        assertTrue(text.contains("sized to the moment"))
        assertTrue(text.contains("you judge how long and how big"))
        assertTrue(text.contains("never loud for no reason"))
        assertTrue(text.contains("never on every line"))
        assertTrue(text.contains("Never write the laugh as text"))
        assertTrue(text.contains("stage directions"))
        // 0.2.65: XML-style tags must be explicitly forbidden and an audible laugh requested.
        assertTrue(text.contains("<laughter>"))
        assertTrue(text.contains("Never write the laugh as text in any form"))
        // The rule names the forbidden words only to forbid them — it never
        // tells the model to say them. The 0.2.58 personality still stands.
        assertTrue(text.contains("warm, playful friend"))
        assertTrue(text.contains("Tease gently"))
        // 0.2.69: bright, youthful, lively delivery with playful nakhre (Maya-like).
        assertTrue(text.contains("bright, youthful and lively"))
        assertTrue(text.contains("playful nakhre"))
        // 0.2.71: voice must never slip into a male/deeper voice mid-talk.
        assertTrue(text.contains("never drop into a male, deep or different voice"))
    }

    @Test
    fun mediaNameRulePresentInEveryMode() {
        // 0.2.97: Sojeeb's rule — while a song/video plays, casual talk gets
        // no reaction; only being called by name opens the gate. The app
        // dips the song in code (MediaNameGate); this is the model complement.
        LiveSearchTool.entries.forEach { mode ->
            val text = LiveSessionConfig.systemInstruction("Jarves", snapshot, mode)
            assertTrue("$mode must carry the media name rule", text.contains(LiveSessionConfig.MARK_MEDIA_NAME_RULE))
            assertTrue(text.contains("stay silent and do nothing for casual talk"))
            assertTrue(text.contains("only when the user calls you by name, Jarves"))
            assertTrue(text.contains("your name is not needed"))
        }
    }

    @Test
    fun videoRulePresentOnlyInFunctionModes() {
        LiveSearchTool.entries.forEach { mode ->
            val text = LiveSessionConfig.systemInstruction("Jarves", snapshot, mode)
            if (mode.declaresFunction) {
                assertTrue("$mode must carry the video rule", text.contains(LiveSessionConfig.MARK_VIDEO_RULE))
                assertTrue("$mode must name search_videos", text.contains(LiveSessionConfig.FUNCTION_SEARCH_VIDEOS))
                assertTrue("$mode must name play_video", text.contains(LiveSessionConfig.FUNCTION_PLAY_VIDEO))
                // 0.2.21: the model must search at once, not ask first.
                assertTrue("$mode must say to search at once", text.contains("AT ONCE"))
            } else {
                assertFalse("$mode must not name an undeclared video function", text.contains(LiveSessionConfig.FUNCTION_SEARCH_VIDEOS))
            }
        }
    }

    private fun countOf(haystack: String, needle: String): Int {
        var count = 0
        var index = haystack.indexOf(needle)
        while (index >= 0) {
            count++
            index = haystack.indexOf(needle, index + needle.length)
        }
        return count
    }

    @Test
    fun clientContentMessagesAreWellFormed() {
        val json = LiveSessionConfig.clientContentJson(TimeContext.refreshMessage(snapshot))
        val root = MiniJson.parse(json) as Map<*, *>
        val clientContent = root["clientContent"] as Map<*, *>
        assertNotNull(clientContent)
        assertEquals(false, clientContent["turnComplete"])
        val turn = (clientContent["turns"] as List<*>).single() as Map<*, *>
        assertEquals("user", turn["role"])
        assertNotNull(turn["parts"])
    }
}

