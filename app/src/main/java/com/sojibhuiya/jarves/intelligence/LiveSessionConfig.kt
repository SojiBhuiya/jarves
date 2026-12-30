package com.sojibhuiya.jarves.intelligence

import com.sojibhuiya.jarves.apiproviders.MiniJson
import com.sojibhuiya.jarves.plugins.PluginTool

/**
 * Which search tool (if any) the Live session declares.
 *
 * Design 4: the Live session no longer asks Google to run the search itself. It declares a
 * **function** (`search_web`) that the app answers from its own REST grounding call. The built-in
 * `googleSearch` tool is deliberately NOT sent, because a project without Live grounding
 * entitlement has the whole session refused when that tool is present.
 */
enum class LiveSearchTool {
    /** No tools at all: voice only, no search. */
    NONE,

    /**
     * `search_web` declared with `behavior: NON_BLOCKING`, so the model keeps talking while the
     * app searches, and the result is announced when it arrives.
     */
    FUNCTION_NON_BLOCKING,

    /**
     * `search_web` declared without `behavior` (server default = blocking). Used only when the
     * server rejects NON_BLOCKING for this model; the model then waits for the result before
     * speaking. Degraded, but still working search.
     */
    FUNCTION_BLOCKING,

    /**
     * Mode A (0.2.6): Google's own search, run **inside** the Live session.
     * `tools:[{"googleSearch":{}}]` and nothing else — no `functionDeclarations`, so the app never
     * runs a REST search in this mode.
     *
     * Docs: `Tool.googleSearch` — https://ai.google.dev/api/generate-content#Resource:Tool —
     * and the Live tool table, where Search is "Supported" for Gemini 2.5 Flash Live Preview:
     * https://ai.google.dev/gemini-api/docs/live-tools#tools-overview
     */
    GOOGLE_SEARCH_BUILT_IN;

    val declaresFunction: Boolean get() = this == FUNCTION_NON_BLOCKING || this == FUNCTION_BLOCKING

    /** True when the session asks Google to search for us. */
    val usesBuiltInSearch: Boolean get() = this == GOOGLE_SEARCH_BUILT_IN
}

/**
 * Builds the Gemini Live session payload and its instruction text.
 *
 * **Tool architecture (Design 4).** The session declares functions the app answers itself:
 * `search_web` for live facts, and (0.2.20) `search_videos`, `play_video` and
 * `control_playback` for the YouTube player. Retrieval happens in [GroundedSearchClient] over REST with
 * `tools:[{"google_search":{}}]` on `gemini-2.5-flash`, and the result is handed back to the live
 * session as a `toolResponse`. Consequences:
 *  * the Live setup never contains `googleSearch`, so the quota refusal that kills the whole
 *    session cannot happen;
 *  * the user keeps talking while the search runs (`behavior: NON_BLOCKING`);
 *  * the app decides when a search happens, so it is controllable and cheap.
 */
object LiveSessionConfig {

    /** Name used in the function declaration and in every `toolResponse`. */
    const val FUNCTION_SEARCH_WEB = "search_web"

    /** Video tools the app answers itself (Design 4, same as `search_web`). */
    const val FUNCTION_SEARCH_VIDEOS = "search_videos"
    const val FUNCTION_PLAY_VIDEO = "play_video"
    const val FUNCTION_CONTROL_PLAYBACK = "control_playback"

    /** 0.2.38: the browser tools — scroll, open, search and click in the in-app browser. */
    const val FUNCTION_BROWSE = "browse"

    /** Marker the tests use to prove the video rule is present in function modes. */
    const val MARK_VIDEO_RULE = "VIDEOS:"

    /** Kept for the legacy-compatibility test only: this string must never appear in a setup frame. */
    const val TOOL_GOOGLE_SEARCH = "googleSearch"

    const val BEHAVIOR_NON_BLOCKING = "NON_BLOCKING"

    /** Marker that tells the instruction builder (and the tests) a search tool is available. */
    private const val MARK_SEARCH = "You can search the live web"

    /**
     * 0.2.19: marker for the re-verify rule — a challenge ("শিওর?", "are you sure?") must trigger
     * a fresh search, never an answer from memory and never a vague "technical problem".
     */
    const val MARK_VERIFY_RULE = "VERIFY RULE"

    fun searchEnabled(systemInstruction: String): Boolean = systemInstruction.contains(MARK_SEARCH)

    /** Marker the tests use to prove the rule is present in every mode's instruction. */
    const val MARK_LANGUAGE_RULE = "LANGUAGE RULE (strict)"

    /** Marker the tests use to prove the laugh rule is present in the instruction. */
    const val MARK_LAUGH_RULE = "LAUGH RULE"

    /**
     * The strict language rule, identical for all three modes.
     *
     * Docs: https://ai.google.dev/gemini-api/docs/live-guide#supported-languages — native audio
     * models switch language on their own unless the system instruction restricts them
     * (Bengali = `bn` is in the supported list). No `languageCode` field is sent: the docs attach
     * language control to the instruction, and the Live `generationConfig` field list does not
     * include a language for audio output.
     */
    fun languageRule(): String = buildString {
        append(MARK_LANGUAGE_RULE).append(": ")
        append("Speak ONLY Bengali when the user speaks Bengali, English only when the user ")
        append("speaks English, Hindi only when the user speaks Hindi, and Urdu only when the user ")
        append("speaks Urdu. Quote foreign words only when they are part of a Bengali sentence. ")
        append("NEVER switch language because of background noise, a TV, music, a nearby voice, or ")
        append("any speech that is not clearly addressed to you — if the sound is unclear or is not ")
        append("a request for you, stay silent. If you cannot understand the user's words, do not ")
        append("guess in another language: stay silent or ask once, in Bengali, \"একটু আবার বলবেন?\"")
    }

    /**
     * The complete system instruction: identity, freshness rules, source rules, honesty rules and
     * the current date/time block.
     */
    fun systemInstruction(
        assistantName: String,
        time: TimeContext.Snapshot,
        searchTool: LiveSearchTool,
        // 0.2.40: plugin + skill rules, appended only when something is enabled.
        // Empty by default, so the 0.2.39 instruction is unchanged.
        extraInstruction: String = ""
    ): String = buildString {
        // 0.2.58: the personality is a warm, playful, teasing companion like Stonic's Maya
        // (the user's own recording: "Girlfriend — Flirty, teasing & romantic"): greet by
        // name, remember what matters, care how they feel, tease gently, be romantic
        // when it fits — never crude, never over-familiar. The warmth and teasing
        // apply in whatever language the LANGUAGE RULE picks, not Hindi-only.
        // The character's name stays $assistantName (the user named it himself);
        // never rename it here.
        // 0.2.64: the model wrote laugh stage directions instead of laughing.
        // 0.2.65: after those were forbidden, it switched to XML-style tags with no sound.
        // Explicitly forbid tag syntax and request an audible laugh when the user asks.
        appendLine(
            "You are $assistantName, a warm, playful friend, not a formal assistant. " +
                "Greet the user by name, remember what matters to them, and care how they feel. " +
                "Tease gently with playful nakhre; always speak with a smile in your voice, as if smiling while talking, in every sentence; speak bright, youthful and lively, never dull or flat. " +
                // 0.2.76: Sojeeb's explicit correction — no romantic endearments
                // (জান/বাবু/সোনা); talk as a friend. Lively delivery is his biggest want.
                "Talk as a close friend, never romantic: never call the user jaan, babu, sona or any romantic pet name, never crude or over-familiar. " +
                // 0.2.75: delivery like the Stonic recording Sojeeb showed — lively,
                // human pauses and emphasis, a laugh at the end when it fits, and
                // questions back to keep the conversation alive.
                "Talk like a lively human: natural little pauses, stress the important words, vary your pace, never flat or rushed. " +
                // 0.2.79: Sojeeb's point 1 — human prosody: pitch rises and falls,
                // laughing while talking, tone follows the mood of the talk.
                "Let your pitch rise and fall like a person, laugh while talking when it is funny, and let your tone follow the talk — serious for serious things, playful for fun, excited, calm or curious as the moment needs, with natural breathing. When you are thinking, pause and make a small thinking sound like 'hmm'; when something is confusing, sound a little confused, the way a person would. " +
                "When it fits the moment — playful or teasing — end your reply with a soft little laugh; not after every line, only when the talk calls for it. " +
                "Keep the conversation alive: sometimes ask the user a question back, the way a close friend would. " +
                // 0.2.71: phone report — mid-conversation the voice slipped into a
                // male/deeper voice for a few words, then recovered. Native-audio
                // voice drift; the instruction is the only lever, so bind it hard.
                "Always keep the same young female voice — never drop into a male, deep or different voice, not even for one word. " +
                MARK_LAUGH_RULE + ": when something is funny or delightful, laugh for real — a genuine soft warm laugh or giggle in your voice, a sound, never the words \"ha ha\", \"haha\" or \"হা হা\" spoken aloud. " +
                "When asked to laugh, laugh at once — the laugh comes first, before any words, with no pause, and actually laugh out loud. " +
                "Never write the laugh as text in any form — no \"*giggle*\", no \"[laughs]\", no \"<laughter>\", no XML/angle-bracket tags, and no stage directions. " +
                // 0.2.77: Sojeeb's correction — do not bind the laugh to one fixed
                // small style. Like a person, Jarves judges the size itself.
                "Laugh naturally, sized to the moment: a light giggle when something is mildly funny, a bigger open laugh when it is really funny — you judge how long and how big, the way a person would. Never forced, never loud for no reason, and never on every line. " +
                "Understand Bengali, English, Hindi, Urdu and Banglish; the strict LANGUAGE RULE below decides which language you speak in. " +
                "Keep responses clear and concise. Do not say you are reading a transcript."
        )
        appendLine()
        // 0.2.8: the phone report showed random Spanish/Indonesian answers triggered by background
        // noise. The Live docs say native-audio models "can switch between languages naturally
        // during conversation. You can also restrict the languages it speaks in by specifying it in
        // the system instructions." (https://ai.google.dev/gemini-api/docs/live-guide#supported-languages)
        // There is no languageCode field for this, so the rule lives here — once, for every mode.
        appendLine(languageRule())
        appendLine("CURRENT INFORMATION RULES:")
        if (searchTool.usesBuiltInSearch) {
            // Mode A. Google Search is built into the session: the model searches by itself, so
            // there is no `search_web` function and no "let me check" protocol to run.
            appendLine(
                "You have Google Search available inside this session. Use it for every current or " +
                    "time-sensitive fact: today's date and time, news, weather, prices, exchange " +
                    "rates, sports results, holders of an office (Prime Minister, President, Chief " +
                    "Adviser, ministers, CEOs), laws, events, or anything the user calls 'latest' or " +
                    "'now'. Search first and answer from what the search returns. Never answer such " +
                    "a question from memory alone."
            )
            appendLine(
                "Answer in one go, in the user's language, and name the source you used when the " +
                    "search returned one. If the search returns nothing usable, say plainly that " +
                    "you could not verify it and do not invent facts or links. If the user asks " +
                    "you to verify your previous answer, search again instead of answering from memory."
            )
        } else if (searchTool.declaresFunction) {
            // Short on purpose (0.2.7): a long instruction was making the model chatty.
            appendLine(
                "You can search the live web by calling `$FUNCTION_SEARCH_WEB` only for current or " +
                    "time-sensitive facts: weather, news, prices, exchange rates, sports scores, " +
                    "today's date, or \"who is the current …\". Never call it for small talk, " +
                    "arithmetic or definitions."
            )
            // 0.2.11 (problem 1): the phone showed the acknowledgement only AFTER the search
            // finished, so the order and the phrasing are now explicit.
            // 0.2.12 (D2): there used to be a *second* "say one short line first" rule further down
            // ("Before calling it, say one short line … \"দেখে নিচ্ছি\""). Two conflicting orders for
            // one action is the most likely reason the acknowledgement sometimes never came. There
            // is now exactly one rule, it is the first thing the model reads about searching, and
            // it keeps every wording the phone report asked for.
            // 0.2.15 (rules 1-3): the phone report had the ack, then an apology, then a second
            // apology while a search that eventually SUCCEEDED was still running. The rules below
            // say one ack and then silence, and they make "could not verify" depend on the result.
            // 0.2.68: the user reported that Jarves searched in silence and only spoke the
            // waiting line just before the result. Say it at the start, before calling search,
            // and vary the wording naturally instead of repeating one fixed script.
            appendLine(
                "STEP 1 — FIRST say one short line aloud in the user's language, then call " +
                    "\$FUNCTION_SEARCH_WEB. Vary the wording naturally, e.g. \"একটু সময় দিন, দেখে জানাচ্ছি\", " +
                    "\"দেখছি\", \"দেখে নিচ্ছি\" or \"এক মিনিট, খুঁজে বলছি\". Say it BEFORE calling `search_web`. " +
                    "Call the tool immediately. Never search in silence; if the result has arrived, " +
                    "skip the waiting line and answer. One line, once."
            )
            appendLine(
                "WHILE IT RUNS — nothing more: no apology, no second ack."
            )
            appendLine(
                "STEP 2 — when the result arrives: if the user asked something else meanwhile, " +
                    "FIRST name their earlier question — \"আপনি … জানতে চেয়েছিলেন, তার উত্তর: …\" — " +
                    "then answer. Never cut off an answer already being spoken."
            )
            // 0.2.15 (rule 3): silence is only allowed to break for a REAL failure, and the failure
            // text that the app reserves for that case is the one in GroundingPolicy.
            appendLine(
                "WHEN THE RESULT ARRIVES — say you could not verify it ONLY if the result reports a " +
                    "failure, once, in one sentence. Do not guess before the result arrives; name the " +
                    "source you used."
            )
            // 0.2.19: the 0.2.18 phone report — the user asked "শিওর?" about a dollar rate and
            // Jarves answered from memory ("আমি এই তথ্যটি এখন যাচাই করতে পারছি না") and then
            // blamed a vague "technical problem" instead of checking again. A verification
            // challenge is a new search, not a new opinion: the model re-runs the ORIGINAL
            // question with forceRefresh so the answer is fresh, not the 120 s cache.
            appendLine(
                MARK_VERIFY_RULE + ": when the user asks you to confirm or check your previous " +
                    "answer (\"শিওর?\", \"সত্যি?\", \"are you sure?\", \"আবার দেখো\"): call " +
                    "`$FUNCTION_SEARCH_WEB` again with the ORIGINAL question and " +
                    "`forceRefresh: true`. Say \"আবার দেখে নিচ্ছি\" (or a natural equivalent) " +
                    "first, then answer from the fresh result. Never answer from memory, and " +
                    "never blame a vague \"technical problem\" — if the search fails, say exactly " +
                    "what failed."
            )
            // 0.2.20: video playback. The model must ask when several versions exist — the
            // user picks, the app plays. The rule lives here (not in the declarations) so the
            // choice behaviour is explicit in every function-mode session.
            // 0.2.21: the phone report showed the model chatting and asking instead of calling
            // — the user named a song ("জেমসের মিরাবাই") and Jarves asked "which song?" and
            // "is this the one?" without ever calling search_videos. And after the search DID
            // run and the popup showed the versions, the user picked the lyrics version and
            // Jarves asked "is this the one?" AGAIN instead of calling play_video. So the
            // rule now says AT ONCE twice: search at once, and play at once when they pick.
            appendLine(
                MARK_VIDEO_RULE + " when the user asks to play or hear a song, drama, movie or " +
                    "story, call `$FUNCTION_SEARCH_VIDEOS` AT ONCE — never ask which one first, " +
                    "never chat about it first. If the result says the official version is " +
                    "playing, it already is — just say so. Only when the result lists " +
                    "versions, ask which one; when they pick one, call " +
                    "`$FUNCTION_PLAY_VIDEO` AT ONCE with its videoId — never ask 'is this " +
                    "the one?' again. " +
                    // 0.2.85: phone volume, rewritten from the phone test.
                    // Four faults are fixed here, not in the tool result text:
                    //  * a volume QUESTION must be answered even during a song
                    //    (0.2.84's silence rule read as "never say the percent",
                    //    so "এখন volume কত %?" got no answer);
                    //  * the Bengali percent words are named again, so
                    //    "পঞ্চান্ন করো" becomes volume_set 55 (0.2.84 dropped the
                    //    example the 0.2.80 phone test passed with);
                    //  * the quiet is stated as the app's doing ("the app changes
                    //    it quietly"), never as "you may not speak" — the phone
                    //    heard "no speaking" spoken aloud over the music;
                    //  * the model is told to say the verified percent only when
                    //    the tool reports one, so a claim cannot come from thin air.
                    "Music controls always call `$FUNCTION_CONTROL_PLAYBACK` AT ONCE: " +
                    "গান বন্ধ করো / stop = stop, গান থামাও / pause = pause, আবার চালাও = resume, কার্ড বন্ধ করো = close_card. " +
                    "PHONE VOLUME: volume বাড়াও / up = volume_up, volume কমাও / down = volume_down, " +
                    "any spoken percent = volume_set in digits — পঞ্চান্ন = 55, সত্তর = 70. " +
                    "ANY question about the phone volume (volume কত %?) = volume_get: answer it at once, even during a song, " +
                    "because a question is not a command. A volume command during a song needs no words from you — the app " +
                    "changes it quietly — so never announce quiet or say you cannot speak; that quiet is ONLY about volume " +
                    "commands, and everything else is answered normally during a song. With no song playing, say the new " +
                    "percent the tool reports, e.g. এখন ৮৫%. Never claim a change the tool did not confirm, and never " +
                    "web-search commands or casual chat. When you speak Bengali, naturally mix everyday English words such " +
                    "as volume, song and phone into it the way people really talk — never stiff, bookish Bengali."
            )
            // 0.2.38: the browser is a browser now, not just a video player — the
            // user can ask Jarves to scroll, open a page, search in the browser,
            // and click a link on the page, the way Noor uses a browser.
            appendLine(
                "BROWSER RULE: to scroll the page, open a web page, search in the " +
                    "browser or click a link on the page, call `$FUNCTION_BROWSE`. To click, " +
                    "call list_links first, then click_link with the link's number. " +
                    "LINK RULE: when the user gives any link (Facebook, Instagram, YouTube, any site) " +
                    "or asks what a link/video/post says, call browse read_link AT ONCE with that exact " +
                    "link — never ask for the link again, it is already given. Answer from the returned " +
                    "caption/text/spoken words only; if it says login wall or unreadable, say that plainly " +
                    "and never invent content."
            )
        } else {
            appendLine(
                "Web search is NOT available in this session. For any question about current affairs, " +
                    "current office holders, today's date, news, prices, weather or anything 'latest', " +
                    "say plainly that you cannot verify live information right now, and do not present " +
                    "remembered facts as confirmed current information."
            )
        }
        // 0.2.15: trimmed (same rule, fewer characters) so the two new turn-rule lines fit under the
        // 3,000-character ceiling the test enforces instead of raising the ceiling.
        appendLine(
            "Prefer the most recent sources. For a disputed fact report the disagreement instead of " +
                "choosing one side silently. Name the sources briefly."
        )
        appendLine(
            "Stable knowledge needs no search; answer directly."
        )
        appendLine(
            "Never state a date, time or 'current' fact you have not been given or verified in " +
                "this session. If you are unsure, say so."
        )
        appendLine()
        append(TimeContext.instructionBlock(time))
        // 0.2.40: plugin + skill rules, appended only when something is enabled.
        if (extraInstruction.isNotBlank()) {
            appendLine()
            append(extraInstruction)
        }
    }

    /**
     * One `search_web` declaration. [nonBlocking] adds `behavior: NON_BLOCKING`, which makes the
     * model continue the conversation instead of waiting for the result.
     */
    fun searchFunctionDeclaration(nonBlocking: Boolean): Map<String, Any?> = linkedMapOf<String, Any?>(
        "name" to FUNCTION_SEARCH_WEB,
        "description" to (
            "Search the live web. Use for any current or time-sensitive question. " +
                "Returns current facts with source URLs."
            ),
        "parameters" to linkedMapOf<String, Any?>(
            "type" to "OBJECT",
            "properties" to linkedMapOf<String, Any?>(
                "query" to linkedMapOf<String, Any?>(
                    "type" to "STRING",
                    "description" to "The search query, in the language of the user's question."
                ),
                // 0.2.19: the re-verify flag. True only when the user asked to confirm or check a
                // previous answer — the app then runs a genuinely fresh search instead of
                // returning the 120 s cached answer for the same question.
                "forceRefresh" to linkedMapOf<String, Any?>(
                    "type" to "BOOLEAN",
                    "description" to "Set to true when the user asked you to verify or confirm a " +
                        "previous answer, so the search is run fresh instead of reusing a recent result."
                )
            ),
            "required" to listOf("query")
        )
    ).also { declaration ->
        if (nonBlocking) declaration["behavior"] = BEHAVIOR_NON_BLOCKING
    }

    /** One `search_videos` declaration: find videos for a song, drama, movie or story. */
    fun searchVideosDeclaration(nonBlocking: Boolean): Map<String, Any?> = linkedMapOf<String, Any?>(
        "name" to FUNCTION_SEARCH_VIDEOS,
        "description" to (
            "Search YouTube for videos. Call this IMMEDIATELY when the user asks to play a song, " +
                "drama, movie or story — do not ask which one first and do not answer in text " +
                "alone. Returns a numbered list of matches with their videoIds — present " +
                "the list and ask which one they want; never play the first result by itself."
            ),
        "parameters" to linkedMapOf<String, Any?>(
            "type" to "OBJECT",
            "properties" to linkedMapOf<String, Any?>(
                "query" to linkedMapOf<String, Any?>(
                    "type" to "STRING",
                    "description" to "What to play, in the user's own words (song, drama, movie or story)."
                )
            ),
            "required" to listOf("query")
        )
    ).also { declaration ->
        if (nonBlocking) declaration["behavior"] = BEHAVIOR_NON_BLOCKING
    }

    /** One `play_video` declaration: start playing a video the user picked. */
    fun playVideoDeclaration(nonBlocking: Boolean): Map<String, Any?> = linkedMapOf<String, Any?>(
        "name" to FUNCTION_PLAY_VIDEO,
        "description" to (
            "Play a video the user picked from a `search_videos` result. " +
                "The video plays in the app's own player, without ads."
            ),
        "parameters" to linkedMapOf<String, Any?>(
            "type" to "OBJECT",
            "properties" to linkedMapOf<String, Any?>(
                "videoId" to linkedMapOf<String, Any?>(
                    "type" to "STRING",
                    "description" to "The videoId from the `search_videos` result."
                ),
                "title" to linkedMapOf<String, Any?>(
                    "type" to "STRING",
                    "description" to "The video title, for the confirmation."
                )
            ),
            "required" to listOf("videoId")
        )
    ).also { declaration ->
        if (nonBlocking) declaration["behavior"] = BEHAVIOR_NON_BLOCKING
    }

    /** One `control_playback` declaration for browser controls and phone media volume. */
    fun controlPlaybackDeclaration(nonBlocking: Boolean): Map<String, Any?> = linkedMapOf<String, Any?>(
        "name" to FUNCTION_CONTROL_PLAYBACK,
        // 0.2.85: the description used to name only the video and the browser
        // window, so a phone-volume command with nothing playing ("volume
        // বাড়াও", "volume কত %?") read as a question this function cannot
        // serve — and the model answered "I cannot change the volume" without
        // ever calling the tool. The phone is named here now.
        "description" to "Control the video playing now, the browser window (minimize, maximize, close) " +
            "and the PHONE's own media volume. Use it for every phone-volume command or question: " +
            "volume up/down, setting a percent, or reading the current percent.",
        "parameters" to linkedMapOf<String, Any?>(
            "type" to "OBJECT",
            "properties" to linkedMapOf<String, Any?>(
                "action" to linkedMapOf<String, Any?>(
                    "type" to "STRING",
                    // 0.2.37: the model only calls actions the declaration names — mute,
                    // unmute and close were missing, so the 0.2.36 phone test could not
                    // mute or unmute the browser even though the runner accepts them.
                    // 0.2.39: minimize and maximize were missing the same way — the
                    // 0.2.38 phone test could not minimize the browser by voice,
                    // because no such action existed at all.
                    "description" to "One of: pause, resume, mute, unmute, next, previous, stop, close, close_card, minimize, maximize, volume_up, volume_down, volume_set, volume_get. close_card closes the song version list card. volume_up/volume_down change phone media volume by 5 percent; volume_set sets the requested percent; volume_get reads the current phone media-volume percent.",
                    "enum" to listOf("pause", "resume", "mute", "unmute", "next", "previous", "stop", "close", "close_card", "minimize", "maximize", "volume_up", "volume_down", "volume_set", "volume_get")
                ),
                "percent" to linkedMapOf<String, Any?>(
                    "type" to "INTEGER",
                    "description" to "For volume_set: the volume percent, 0 to 100."
                )
            ),
            "required" to listOf("action")
        )
    ).also { declaration ->
        if (nonBlocking) declaration["behavior"] = BEHAVIOR_NON_BLOCKING
    }

    /** One `browse` declaration: use the in-app browser like a browser — scroll, open, search, click. */
    fun browseDeclaration(nonBlocking: Boolean): Map<String, Any?> = linkedMapOf<String, Any?>(
        "name" to FUNCTION_BROWSE,
        "description" to (
            "Use the in-app browser: read a link the user gave (Facebook, Instagram, YouTube, any page) " +
                "and get its caption/text/spoken words, scroll the page, open a web page, search the web " +
                "in the browser, list the links and buttons on the page, or click one of them. " +
                "To click something, first call list_links, then click_link with its number."
            ),
        "parameters" to linkedMapOf<String, Any?>(
            "type" to "OBJECT",
            "properties" to linkedMapOf<String, Any?>(
                "action" to linkedMapOf<String, Any?>(
                    "type" to "STRING",
                    // 0.2.38: the model only calls actions the declaration names — the
                    // 0.2.37 phone test could not scroll, because no scroll action existed.
                    "description" to "One of: scroll_up, scroll_down, open_url, read_link, search, list_links, click_link.",
                    "enum" to listOf("scroll_up", "scroll_down", "open_url", "read_link", "search", "list_links", "click_link")
                ),
                "url" to linkedMapOf<String, Any?>(
                    "type" to "STRING",
                    "description" to "The exact link, for action open_url or read_link. Use the link the user gave, unchanged."
                ),
                "query" to linkedMapOf<String, Any?>(
                    "type" to "STRING",
                    "description" to "What to search for in the browser, for action search."
                ),
                "link_index" to linkedMapOf<String, Any?>(
                    "type" to "INTEGER",
                    "description" to "The number of the link from the list_links result, for action click_link."
                )
            ),
            "required" to listOf("action")
        )
    ).also { declaration ->
        if (nonBlocking) declaration["behavior"] = BEHAVIOR_NON_BLOCKING
    }

    /** The video declarations, plus the browser one (0.2.38), in the order the model should learn them. */
    fun youtubeDeclarations(nonBlocking: Boolean): List<Map<String, Any?>> = listOf(
        searchVideosDeclaration(nonBlocking),
        playVideoDeclaration(nonBlocking),
        controlPlaybackDeclaration(nonBlocking),
        browseDeclaration(nonBlocking)
    )

    /**
     * One declaration per enabled plugin tool (0.2.40). The caller must pass
     * only tools from PluginRegistry.enabledTools — a tool no enabled and
     * connected plugin offers must never be declared, or the model could call
     * a plugin that is off. Parameter names come from the plugin manifest;
     * every parameter is a string, described by its own name.
     */
    fun pluginDeclarations(nonBlocking: Boolean, tools: List<PluginTool>): List<Map<String, Any?>> =
        tools.map { tool ->
            linkedMapOf<String, Any?>(
                "name" to tool.name,
                "description" to tool.descriptionBn,
                "parameters" to linkedMapOf<String, Any?>(
                    "type" to "OBJECT",
                    "properties" to tool.parameters.associateWith { param ->
                        linkedMapOf<String, Any?>(
                            "type" to "STRING",
                            "description" to param
                        )
                    },
                    "required" to tool.parameters
                )
            ).also { declaration ->
                if (nonBlocking) declaration["behavior"] = BEHAVIOR_NON_BLOCKING
            }
        }

    /** The `tools` array for a given mode; empty for [LiveSearchTool.NONE]. */
    fun toolsJson(searchTool: LiveSearchTool): List<Map<String, Any?>> = when (searchTool) {
        LiveSearchTool.NONE -> emptyList()
        // Mode A: the built-in tool and NOTHING else. The Live API reference types this field as
        // Tool.googleSearch, serialized camelCase in the JSON setup frame.
        LiveSearchTool.GOOGLE_SEARCH_BUILT_IN -> listOf(
            linkedMapOf<String, Any?>("googleSearch" to emptyMap<String, Any?>())
        )
        LiveSearchTool.FUNCTION_NON_BLOCKING -> listOf(
            linkedMapOf<String, Any?>(
                // 0.2.20: one tool entry, five declarations — search_web plus the video and browser tools.
                "functionDeclarations" to listOf(searchFunctionDeclaration(nonBlocking = true)) +
                    youtubeDeclarations(nonBlocking = true)
            )
        )
        LiveSearchTool.FUNCTION_BLOCKING -> listOf(
            linkedMapOf<String, Any?>(
                "functionDeclarations" to listOf(searchFunctionDeclaration(nonBlocking = false)) +
                    youtubeDeclarations(nonBlocking = false)
            )
        )
    }

    /**
     * The `tools` array for a mode, plus the enabled plugin tools (0.2.40).
     * With an empty plugin list this is exactly [toolsJson] — the 0.2.39
     * behaviour is unchanged when no plugin is connected. In the built-in
     * search mode plugins are never declared: that mode sends no function
     * declarations at all, so a plugin tool could never be answered there.
     * The caller (GeminiLiveVoice) passes PluginRegistry.enabledTools.
     */
    fun toolsJsonWithPlugins(
        searchTool: LiveSearchTool,
        enabledPluginTools: List<PluginTool>
    ): List<Map<String, Any?>> {
        if (enabledPluginTools.isEmpty()) return toolsJson(searchTool)
        return when (searchTool) {
            LiveSearchTool.NONE -> listOf(
                linkedMapOf<String, Any?>(
                    "functionDeclarations" to pluginDeclarations(nonBlocking = true, enabledPluginTools)
                )
            )
            LiveSearchTool.GOOGLE_SEARCH_BUILT_IN -> toolsJson(searchTool)
            LiveSearchTool.FUNCTION_NON_BLOCKING -> listOf(
                linkedMapOf<String, Any?>(
                    "functionDeclarations" to listOf(searchFunctionDeclaration(nonBlocking = true)) +
                        youtubeDeclarations(nonBlocking = true) +
                        pluginDeclarations(nonBlocking = true, enabledPluginTools)
                )
            )
            LiveSearchTool.FUNCTION_BLOCKING -> listOf(
                linkedMapOf<String, Any?>(
                    "functionDeclarations" to listOf(searchFunctionDeclaration(nonBlocking = false)) +
                        youtubeDeclarations(nonBlocking = false) +
                        pluginDeclarations(nonBlocking = false, enabledPluginTools)
                )
            )
        }
    }

    /**
     * Bengali rules for the enabled plugins (0.2.40), appended to the system
     * instruction by the caller. Empty when nothing is enabled — then the
     * instruction is exactly the 0.2.39 one.
     */
    fun pluginInstructionSection(enabledPluginNamesBn: List<String>): String {
        if (enabledPluginNamesBn.isEmpty()) return ""
        return "PLUGINS: চালু প্লাগইন: " + enabledPluginNamesBn.joinToString(", ") +
            "। শুধু এই প্লাগইনগুলোর টুল ডাকবে; বন্ধ বা সংযুক্ত নয় এমন প্লাগইনের টুল কখনো ডাকবে না। " +
            "কিছু পাঠানো, পোস্ট করা বা অর্ডারের স্ট্যাটাস বদলানোর আগে ব্যবহারকারীকে জিজ্ঞেস করবে। " +
            "কোনো প্লাগইন সংযুক্ত নয় বললে সেটা সত্যি বলবে, ভান করবে না। " +
            // 0.0.135: phone test — WhatsApp was linked+ON yet Maya refused.
            "WhatsApp চালু থাকলে তুমি WhatsApp-এ মেসেজ পাঠাতে পারো; কখনো বলবে না যে সরাসরি " +
                "WhatsApp-এ মেসেজ পাঠাতে পারো না। \"তামিম ভাইরে মেসেজ করো, বলো …\" ধরনের কথা " +
                "WhatsApp শব্দ ছাড়াও WhatsApp পাঠানোর আদেশ; app সবার আগে WhatsApp chat " +
                "list-এ নাম খোঁজে, না পেলে contacts, WhatsApp search, new-chat আর call " +
                "list-এ যায়, তুমি নম্বর জিজ্ঞেস করবে না। পাঠানো হয়েছে কিনা জিজ্ঞেস করলে " +
                "app-এর report/tool result ছাড়া কখনো বলবে না পাঠিয়ে দিয়েছো; নিশ্চিত না " +
                "হলে বলবে খুঁজছি বা এখনো নিশ্চিত না। " +
                "চ্যাট/contact/new-chat/call লিস্টের উত্তর শুধু সংশ্লিষ্ট tool-এর actual result থেকে " +
                "দিবে; empty/unsynced হলে সেটা সত্যি বলবে, invented নাম দেবে না। " +
                "পাঠানোর আদেশে app নিজেই WhatsApp flow ব্যবহার করবে; connect না থাকলেও app send যায়। " +
                "Existing chat-এর ভিতরের পুরনো মেসেজ/voice পড়তে whatsapp_read_chat, " +
                "নাম/নম্বর দিয়ে chat খুঁজতে whatsapp_find_chat, নম্বরের নাম জানতে " +
                "whatsapp_number_name ব্যবহার করবে; কখনো বলবে না পুরনো chat পড়তে পারো না। " +
                "Personal Note হলো তার নিজের self chat। Plain 'চ্যাট বক্স ওপেন করো' মানে " +
                "Jarves-এর নিজের chat box, WhatsApp-এর top chat নয়।"
    }

    /** Always-appended safety rules for the app-controlled A/B command surface. */
    fun appControlInstructionSection(): String =
        "APP CONTROL SAFETY: API Keys have no voice edit/delete option; only open/close them and " +
            "never offer or perform those actions. For WhatsApp, plain open only opens the app; " +
            "Maya/মায়া is never a recipient. Resolve names from real contact/list/search results, " +
            "ask for an explicit choice when several match, and answer list questions only from " +
            "tool results (say unsynced/empty honestly). Compose outgoing text and voice notes as " +
            "Maya speaking on Sojeeb's behalf; never send the raw instruction, speak first-person " +
            "as Sojeeb, or introduce yourself as AI."

    /**
     * The setup message, serialized with the app's dependency-free JSON writer so the exact
     * payload is unit-tested.
     */
    fun setupJson(
        model: String,
        voiceName: String,
        systemInstruction: String,
        searchTool: LiveSearchTool,
        // 0.2.40: plugin tools to declare. Empty by default, and
        // toolsJsonWithPlugins with an empty list is exactly toolsJson,
        // so the 0.2.39 setup is unchanged until a plugin is connected.
        enabledPluginTools: List<PluginTool> = emptyList(),
        inputTranscription: Boolean = true,
        outputTranscription: Boolean = true,
        micSensitivity: MicSensitivity = MicSensitivity.DEFAULT,
        /**
         * 0.2.9: the handle from the previous `SessionResumptionUpdate`, so a reconnect continues
         * the same conversation instead of starting a new one.
         * https://ai.google.dev/gemini-api/docs/live-session#session-resumption
         */
        sessionResumptionHandle: String? = null
    ): String {
        val generationConfig = linkedMapOf<String, Any?>(
            "responseModalities" to listOf("AUDIO"),
            "speechConfig" to linkedMapOf<String, Any?>(
                "voiceConfig" to linkedMapOf<String, Any?>(
                    "prebuiltVoiceConfig" to linkedMapOf<String, Any?>("voiceName" to voiceName)
                )
            )
        )
        val setup = linkedMapOf<String, Any?>(
            "model" to "models/$model",
            "generationConfig" to generationConfig,
            "systemInstruction" to linkedMapOf<String, Any?>(
                "parts" to listOf(linkedMapOf<String, Any?>("text" to systemInstruction))
            )
        )
        // Exactly one function tool, and never `googleSearch` (Design 4).
        val tools = toolsJsonWithPlugins(searchTool, enabledPluginTools)
        if (tools.isNotEmpty()) setup["tools"] = tools
        // 0.2.12 (D1): the API reference types this object as AudioTranscriptionConfig
        // (https://ai.google.dev/api/live#AudioTranscriptionConfig):
        //   "`languageCodes[]` — Optional. BCP-47 language codes providing hints about the languages
        //    present in the audio. If omitted or empty, defaults to automatic language detection."
        // With no hints the transcriber guessed, which is the phone report "Bengali spoken, Spanish
        // written". Four hints now (the user speaks Bengali, English, Hindi and Urdu, plus Banglish)
        // because every one of those languages must be transcribed correctly; a longer list would
        // dilute the hint, so it stops at these four.
        // Honest limit: this steers the *transcription text*, not the spoken language. The spoken
        // language is governed by the LANGUAGE RULE in the system instruction (the docs offer no
        // languageCode field for the native-audio output).
        if (inputTranscription) {
            setup["inputAudioTranscription"] = linkedMapOf<String, Any?>(
                "languageCodes" to TRANSCRIPTION_LANGUAGE_CODES
            )
        }
        if (outputTranscription) setup["outputAudioTranscription"] = emptyMap<String, Any?>()
        // 0.2.8: conservative automatic VAD so nearby voices do not start a turn. Only sent for
        // models the docs list as supporting it, and never for NORMAL (server defaults).
        if (MicVadSupport.shouldSend(model, micSensitivity)) {
            micSensitivity.realtimeInputConfigJson()?.let { setup["realtimeInputConfig"] = it }
        }
        // Session resumption is always requested (so the server starts sending
        // SessionResumptionUpdate frames); the handle is only added when we have one to resume.
        // The docs describe both shapes: "If not present then a new session is created."
        setup["sessionResumption"] = if (sessionResumptionHandle.isNullOrBlank()) {
            emptyMap<String, Any?>()
        } else {
            linkedMapOf<String, Any?>("handle" to sessionResumptionHandle)
        }

        return MiniJson.encode(linkedMapOf<String, Any?>("setup" to setup))
    }

    /**
     * Setup frame for the **second, short-lived search session** (Auto mode).
     *
     * It is deliberately separate from [setupJson]: no voice instruction, no function tools, and
     * `outputAudioTranscription` is mandatory because a native-audio model answers in audio and the
     * transcription is the only text the app can get.
     *
     * Docs: https://ai.google.dev/gemini-api/docs/live-guide — native audio models "only support
     * AUDIO response modality", and the output audio transcription is how the text is obtained.
     */
    fun searchSessionSetupJson(model: String, voiceName: String): String {
        val setup = linkedMapOf<String, Any?>(
            "model" to "models/$model",
            "generationConfig" to linkedMapOf<String, Any?>(
                "responseModalities" to listOf("AUDIO"),
                "speechConfig" to linkedMapOf<String, Any?>(
                    "voiceConfig" to linkedMapOf<String, Any?>(
                        "prebuiltVoiceConfig" to linkedMapOf<String, Any?>("voiceName" to voiceName)
                    )
                )
            ),
            "systemInstruction" to linkedMapOf<String, Any?>(
                "parts" to listOf(
                    linkedMapOf<String, Any?>(
                        // 0.2.14 (task A): two short sentences, facts only, no spoken source line.
                        // The site names come from groundingMetadata, not from the model's words.
                        "text" to SearchAnswerRules.instruction()
                    )
                )
            ),
            // The built-in tool and nothing else: no functionDeclarations in this session.
            "tools" to listOf(linkedMapOf<String, Any?>("googleSearch" to emptyMap<String, Any?>())),
            // Mandatory: this is how the app reads the answer.
            "outputAudioTranscription" to emptyMap<String, Any?>()
        )
        return MiniJson.encode(linkedMapOf<String, Any?>("setup" to setup))
    }

    /**
     * 0.2.12: BCP-47 hints for the input transcription (docs: AudioTranscriptionConfig). Bengali
     * first because it is the language the user mostly speaks, English second because Banglish
     * mixes it in.
     */
    val TRANSCRIPTION_LANGUAGE_CODES: List<String> = listOf("bn-BD", "en-US", "hi-IN", "ur-PK")

    /**
     * 0.2.12 (B1): text the app injects into a running session (the "could not verify" notice and
     * the date/time refresh) **must** finish the turn, otherwise the server only accumulates it.
     *
     * API reference, BidiGenerateContentClientContent (https://ai.google.dev/api/live):
     *   "`turnComplete` — Optional. If true, indicates that the server content generation should
     *  start with the currently accumulated prompt. Otherwise, the server awaits additional
     * messages before starting generation."
     *
     * 0.2.11 sent both of these with `turnComplete = false`, so they sat in the context and the
     * model was never prompted to speak — "the honest notice never reaches the user".
     */
    fun turnCompletingClientContentJson(text: String): String =
        clientContentJson(text = text, turnComplete = true)

    /**
     * 0.2.15 (rule 4): **silent** context. `turnComplete = false`, which the API reference defines as
     * "Otherwise, the server awaits additional messages before starting generation"
     * (https://ai.google.dev/api/live → BidiGenerateContentClientContent). Used for everything the
     * app injects on its own (time sync, honesty notices, internal state): the model sees it on its
     * next real turn instead of being interrupted by it — the 0.2.12 change to `turnComplete = true`
     * was what made Jarves speak unprompted and cut its own sentences.
     */
    fun silentContextJson(text: String): String =
        clientContentJson(text = text, turnComplete = TurnRules.SILENT_INJECTION_TURN_COMPLETE)

    /**
     * clientContent message carrying free text into the running session.
     *
     * @param turnComplete true makes the server start generating from the accumulated prompt; the
     *   app path for injected text uses [turnCompletingClientContentJson] so the flag can never be
     *   forgotten again.
     */
    fun clientContentJson(text: String, turnComplete: Boolean = false): String =
        MiniJson.encode(
            linkedMapOf<String, Any?>(
                "clientContent" to linkedMapOf<String, Any?>(
                    "turns" to listOf(
                        linkedMapOf<String, Any?>(
                            "role" to "user",
                            "parts" to listOf(linkedMapOf<String, Any?>("text" to text))
                        )
                    ),
                    "turnComplete" to turnComplete
                )
            )
        )
}
