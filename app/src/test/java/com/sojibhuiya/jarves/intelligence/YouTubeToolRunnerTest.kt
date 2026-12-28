package com.sojibhuiya.jarves.intelligence

import com.sojibhuiya.jarves.youtube.YouTubePlaybackIssue
import com.sojibhuiya.jarves.youtube.YouTubeSearchClient
import com.sojibhuiya.jarves.youtube.YouTubeVideo
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The video runner: search formatting, browser-first play, control validation,
 * and the same duplicate/capacity guarantees as [SearchToolRunner]. Nothing
 * here touches a player — the browser plays the video.
 *
 * 0.2.37: the own player is gone, so play no longer resolves anything. A
 * picked video opens the browser at once; only an unusable id can fail.
 */
class YouTubeToolRunnerTest {

    private lateinit var server: MockWebServer
    private var runner: YouTubeToolRunner? = null

    private val results = LinkedBlockingQueue<Triple<String, String, String>>()
    // 0.2.85: the scheduling each tool response was sent with — SILENT while a
    // song plays is the whole "stay quiet" mechanism now, so it is asserted.
    private val scheduling = LinkedBlockingQueue<String>()
    private val browserPlayed = LinkedBlockingQueue<YouTubeVideo>()
    private val controlled = LinkedBlockingQueue<String>()
    // 0.2.86: the status trail the runner emits for a volume command.
    private val events = LinkedBlockingQueue<String>()
    private val searched = LinkedBlockingQueue<List<YouTubeVideo>>()
    private val failedPlays = LinkedBlockingQueue<YouTubePlaybackIssue>()
    // 0.2.38: the browser tools.
    private val browsed = LinkedBlockingQueue<String>()
    private val scrolled = LinkedBlockingQueue<String>()
    private val clicked = LinkedBlockingQueue<Int>()
    private var linksJson: String? = null
    // 0.2.39: the playback state the page reads back after pause/resume.
    private var playbackStateJson: String? = null
    private var volumePercent: Int? = 50
    private var musicPlaying: Boolean? = false
    // 0.2.85: the phone's full volume state and whether Jarves itself is talking.
    private var volumeStateValue: MusicVolumeState? = null
    private var assistantSpeaking = false

    private fun runner(
        key: String? = "test-key",
        client: YouTubeSearchClient? = null,
        control: suspend (String) -> Unit = { action -> controlled.add(action) },
        volume: suspend () -> Int? = { volumePercent },
        music: suspend () -> Boolean? = { musicPlaying },
        state: (suspend () -> MusicVolumeState?)? = null,
        environment: (suspend () -> String?)? = null,
        speaking: suspend () -> Boolean = { assistantSpeaking }
    ): YouTubeToolRunner {
        val searchClient = client ?: YouTubeSearchClient(
            baseUrl = server.url("/").toString().dropLast(1)
        )
        return YouTubeToolRunner(
            searchClient = searchClient,
            keyProvider = { key },
            onResult = { callId, functionName, result, scheduled ->
                scheduling.add(scheduled)
                results.add(Triple(callId, functionName, result))
            },
            onBrowserPlay = { video -> browserPlayed.add(video) },
            onControl = control,
            onBrowseOpen = { url -> browsed.add(url) },
            onBrowseScroll = { direction -> scrolled.add(direction) },
            onBrowseClick = { index -> clicked.add(index) },
            onListLinks = { linksJson },
            onPlaybackState = { playbackStateJson },
            onVolumePercent = volume,
            onVolumeState = state,
            onMusicPlaying = music,
            onVolumeEnvironment = environment,
            onAssistantSpeaking = speaking,
            onEvent = { line -> events.add(line) },
            onSearchResults = { videos -> searched.add(videos) },
            onPlayFailure = { cause -> failedPlays.add(cause) }
        ).also { runner = it }
    }

    private val searchJson = """
        {"items": [
          {"id": {"videoId": "abc123"}, "snippet": {
            "title": "Old Song", "channelTitle": "Music Channel",
            "publishedAt": "1991-01-01T00:00:00Z",
            "thumbnails": {"medium": {"url": "https://i.ytimg.com/vi/abc123/mqdefault.jpg"}}
          }},
          {"id": {"videoId": "def456"}, "snippet": {
            "title": "New Song", "channelTitle": "Covers",
            "publishedAt": "2022-05-01T00:00:00Z",
            "thumbnails": {"default": {"url": "https://i.ytimg.com/vi/def456/default.jpg"}}
          }}
        ]}
    """.trimIndent()

    private val durationsJson = """
        {"items": [
          {"id": "abc123", "contentDetails": {"duration": "PT4M12S"}},
          {"id": "def456", "contentDetails": {"duration": "PT3M5S"}}
        ]}
    """.trimIndent()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        playbackStateJson = null
        volumePercent = 50
        musicPlaying = false
        volumeStateValue = null
        assistantSpeaking = false
    }

    @After
    fun tearDown() {
        runner?.shutdown()
        server.shutdown()
    }

    private fun awaitResult(): Triple<String, String, String> =
        results.poll(5, TimeUnit.SECONDS)
            ?: throw AssertionError("no tool result arrived within 5 s")

    @Test
    fun searchFormatsANumberedListWithIdsAndDurations() {
        server.enqueue(MockResponse().setBody(searchJson))
        server.enqueue(MockResponse().setBody(durationsJson))
        runner().handleSearch(YouTubeSearchCall("c1", "old song"))
        val (_, name, result) = awaitResult()
        assertEquals(LiveSessionConfig.FUNCTION_SEARCH_VIDEOS, name)
        assertTrue(result.contains("1. Old Song — Music Channel (4:12) [videoId: abc123]"))
        assertTrue(result.contains("2. New Song — Covers (3:05) [videoId: def456]"))
        assertTrue(result.contains("Do not play the first one by itself"))
    }

    @Test
    fun searchWithoutAKeySaysSoPlainly() {
        runner(key = null).handleSearch(YouTubeSearchCall("c1", "old song"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("No YouTube API key is saved"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun playOpensTheBrowserAtOnceWithThePickedVideo() {
        // 0.2.37: browser-first — no resolving, no waiting. The picked video
        // opens the browser, and the model is told it is playing there now.
        runner().handlePlay(YouTubePlayCall("c1", "A_BcDeF12xY", "Selected Song"))
        val (_, name, result) = awaitResult()
        assertEquals(LiveSessionConfig.FUNCTION_PLAY_VIDEO, name)
        assertTrue(result.contains("in-app browser"))
        assertTrue(result.contains("playing there now"))
        val video = browserPlayed.poll(5, TimeUnit.SECONDS)
            ?: throw AssertionError("onBrowserPlay was not called")
        assertEquals("A_BcDeF12xY", video.videoId)
        assertEquals("Selected Song", video.title)
        assertNull(failedPlays.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun playWithAnUnusableIdReportsFailureAndOpensNothing() {
        runner().handlePlay(YouTubePlayCall("c1", "bad", "Bad Song"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("could not be opened"))
        assertTrue(result.contains("invalid videoId"))
        val issue = requireNotNull(failedPlays.poll(5, TimeUnit.SECONDS))
        assertEquals("bad", issue.videoId)
        assertEquals("ভিডিওটি খোলা যায়নি", issue.message)
        assertNull(browserPlayed.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun controlAcceptsKnownActionsAndRefusesUnknownOnes() {
        val r = runner()
        // 0.2.39: pause now reports the state read back from the page.
        playbackStateJson = "\"{\\\"paused\\\":true,\\\"muted\\\":false}\""
        r.handleControl(YouTubeControlCall("c1", "pause"))
        assertEquals("pause", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, ok) = awaitResult()
        assertTrue(ok.contains("Paused. Checked: the video is paused."))
        r.handleControl(YouTubeControlCall("c2", "dance"))
        val (_, _, refused) = awaitResult()
        assertTrue(refused.contains("Unknown playback action"))
        assertNull(controlled.poll(200, TimeUnit.MILLISECONDS))
        // 0.2.36: browser voice controls — mute, unmute and close.
        r.handleControl(YouTubeControlCall("c3", "mute"))
        assertEquals("mute", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, muteOk) = awaitResult()
        assertTrue(muteOk.contains("Playback: mute."))
        r.handleControl(YouTubeControlCall("c4", "unmute"))
        assertEquals("unmute", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, unmuteOk) = awaitResult()
        assertTrue(unmuteOk.contains("Playback: unmute."))
        r.handleControl(YouTubeControlCall("c5", "close"))
        assertEquals("close", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, closeOk) = awaitResult()
        assertTrue(closeOk.contains("Playback: close."))
    }

    @Test
    fun volumeGetReturnsTheCurrentPhoneMediaPercentWithoutChangingIt() {
        val r = runner(volume = { 82 })
        r.handleControl(YouTubeControlCall("v1", "volume_get"))
        val (_, name, result) = awaitResult()
        assertEquals(LiveSessionConfig.FUNCTION_CONTROL_PLAYBACK, name)
        assertTrue(result.contains("82 percent"))
        assertNull(controlled.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun volumeChangeWaitsForThePhoneOperationBeforeReadingBack() {
        var actualPercent = 40
        val r = runner(
            control = { action ->
                controlled.add(action)
                kotlinx.coroutines.delay(60)
                actualPercent = 47
            },
            volume = { actualPercent },
            music = { false }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        assertEquals("volume_up", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("47 percent"))
        assertTrue(result.contains("Tell the user"))
    }

    @Test
    fun volumeCommandWhileASongPlaysReportsTheFactAndIsSentSilent() {
        // 0.2.85: silence during a song is the RESPONSE's scheduling, not an
        // order written into the result text. 0.2.82–0.2.84 wrote "Do not say
        // anything about the volume" into the result and the phone test heard
        // Jarves say "no speaking" over the music.
        var actualPercent = 55
        val r = runner(
            control = { action ->
                controlled.add(action)
                actualPercent = 60
            },
            volume = { actualPercent },
            music = { true }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        assertEquals("volume_up", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        assertEquals(LiveToolProtocol.SCHEDULING_SILENT, scheduling.poll(5, TimeUnit.SECONDS))
        // The fact is still there for the conversation context…
        assertTrue(result.contains("60 percent"))
        // …but there is no sentence the model could read out as an instruction.
        assertFalse(result.contains("Do not say anything"))
        assertFalse(result.lowercase().contains("no speaking"))
        assertFalse(result.contains("Tell the user"))
    }

    @Test
    fun volumeCommandWithNoSongSpeaksTheVerifiedPercent() {
        var actualPercent = 55
        val r = runner(
            control = { action ->
                controlled.add(action)
                actualPercent = 60
            },
            volume = { actualPercent },
            music = { false }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        val (_, _, result) = awaitResult()
        assertEquals(LiveToolProtocol.SCHEDULING_WHEN_IDLE, scheduling.poll(5, TimeUnit.SECONDS))
        assertTrue(result.contains("60 percent"))
        assertTrue(result.contains("out loud"))
    }

    @Test
    fun theBrowserPageDecidesWhetherASongIsPlayingBeforeTheStreamFlag() {
        // 0.2.85: the page says the song is PAUSED, so the percent is spoken
        // even though the music stream is still marked active (Jarves' own
        // voice, or a lingering track, would keep that flag true).
        var actualPercent = 70
        playbackStateJson = "{\"paused\":true,\"muted\":false}"
        val r = runner(
            control = { action ->
                controlled.add(action)
                actualPercent = 75
            },
            volume = { actualPercent },
            music = { true }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        val (_, _, result) = awaitResult()
        assertEquals(LiveToolProtocol.SCHEDULING_WHEN_IDLE, scheduling.poll(5, TimeUnit.SECONDS))
        assertTrue(result.contains("75 percent"))

        // The page says the song is PLAYING: silent, even with no stream flag.
        playbackStateJson = "{\"paused\":false,\"muted\":false}"
        val playing = runner(
            control = { action -> controlled.add(action) },
            volume = { 80 },
            music = { false }
        )
        playing.handleControl(YouTubeControlCall("v2", "volume_up"))
        awaitResult()
        assertEquals(LiveToolProtocol.SCHEDULING_SILENT, scheduling.poll(5, TimeUnit.SECONDS))
    }

    @Test
    fun jarvesOwnVoiceIsNotASongSoThePercentIsStillSpoken() {
        // 0.2.85: isMusicActive() is true while Jarves itself speaks, because
        // the voice is played as USAGE_ASSISTANT on the music stream. Counting
        // that as "a song is playing" made Jarves silent exactly when it had to
        // announce the new percent.
        val r = runner(
            control = { action -> controlled.add(action) },
            volume = { 65 },
            music = { true },
            speaking = { true }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        val (_, _, result) = awaitResult()
        assertEquals(LiveToolProtocol.SCHEDULING_WHEN_IDLE, scheduling.poll(5, TimeUnit.SECONDS))
        assertTrue(result.contains("65 percent"))

        // The same command with Jarves silent is a song playing → silent.
        val quiet = runner(
            control = { action -> controlled.add(action) },
            volume = { 65 },
            music = { true },
            speaking = { false }
        )
        quiet.handleControl(YouTubeControlCall("v2", "volume_up"))
        awaitResult()
        assertEquals(LiveToolProtocol.SCHEDULING_SILENT, scheduling.poll(5, TimeUnit.SECONDS))
    }

    @Test
    fun volumeQuestionIsAnsweredEvenWhileASongPlays() {
        // A question is not a command: "এখন volume কত %?" must be spoken even
        // over music, which is the 0.2.84 phone-test failure.
        playbackStateJson = "{\"paused\":false,\"muted\":false}"
        val r = runner(volume = { 80 }, music = { true })
        r.handleControl(YouTubeControlCall("v1", "volume_get"))
        val (_, _, result) = awaitResult()
        assertEquals(LiveToolProtocol.SCHEDULING_WHEN_IDLE, scheduling.poll(5, TimeUnit.SECONDS))
        assertTrue(result.contains("80 percent"))
        assertNull(controlled.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun volumeStateReportsTheRealIndexSoAChangeIsProven() {
        // The phone is on a 15-step scale: the percent alone cannot prove a
        // step. Index 12 → 13 is a real change (80% → 87%).
        volumeStateValue = MusicVolumeState(percent = 80, index = 12, max = 15, muted = false)
        val r = runner(
            control = { action ->
                controlled.add(action)
                volumeStateValue = MusicVolumeState(percent = 87, index = 13, max = 15, muted = false)
            },
            state = { volumeStateValue }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("87 percent"))
        assertTrue(result.contains("out loud"))
    }

    @Test
    fun aVolumeCommandThatMovesNothingIsReportedHonestly() {
        // Same index before and after: the model must not claim a change.
        volumeStateValue = MusicVolumeState(percent = 53, index = 8, max = 15, muted = false)
        val r = runner(
            control = { action -> controlled.add(action) },
            state = { volumeStateValue }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_set", 55))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("did not move"))
        assertTrue(result.contains("53 percent"))
    }

    @Test
    fun aBlockedVolumeWriteNamesTheMissingPermission() {
        // 0.2.86: the 0.2.85 phone test — the index never moved and nothing
        // said why. Without MODIFY_AUDIO_SETTINGS AudioService drops the write
        // silently, so the result must name the block instead of only saying
        // "did not move".
        volumeStateValue = MusicVolumeState(
            percent = 53, index = 8, max = 15, muted = false, writable = false
        )
        val r = runner(control = { action -> controlled.add(action) }, state = { volumeStateValue })
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("not allowed"))
        assertTrue(result.contains("audio-settings permission"))
        assertTrue(result.contains("53 percent"))
        assertFalse(result.contains("out loud"))
        val trail = generateSequence { events.poll(200, TimeUnit.MILLISECONDS) }
            .firstOrNull { it.startsWith("volume ") }
        assertTrue(trail != null && trail.contains("BLOCKED"))
    }

    @Test
    fun aChangeThatLandsAfterTheSettleDelayIsStillSeen() {
        // 0.2.87: the read-back waits VOLUME_SETTLE_MILLIS, so a write applied
        // on AudioService's own thread is not reported as "did not move".
        var reads = 0
        val r = runner(
            control = { action -> controlled.add(action) },
            state = {
                reads++
                if (reads <= 1) MusicVolumeState(percent = 33, index = 5, max = 15, muted = false)
                else MusicVolumeState(percent = 40, index = 6, max = 15, muted = false)
            }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("40 percent"))
        assertTrue(result.contains("out loud"))
        assertFalse(result.contains("did not move"))
    }

    @Test
    fun aRefusedChangeCarriesThePhoneStateForAnHonestAnswer() {
        // 0.2.87: the 0.2.86 phone test refused the write with no exception at
        // all, so a refusal must carry the phone state that explains it.
        volumeStateValue = MusicVolumeState(percent = 33, index = 5, max = 15, muted = false)
        val r = runner(
            control = { action -> controlled.add(action) },
            state = { volumeStateValue },
            environment = { "env fixed:no zen:priority players:0 media:no mode:0" }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("did not move"))
        assertTrue(result.contains("zen:priority"))
    }

    @Test
    fun aFixedVolumePhoneIsNamedInsteadOfBlamingTheUser() {
        volumeStateValue = MusicVolumeState(percent = 33, index = 5, max = 15, muted = false)
        val r = runner(
            control = { action -> controlled.add(action) },
            state = { volumeStateValue },
            environment = { "env fixed:YES zen:all players:0 media:no mode:0" }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_up"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("fixes its own volume"))
    }

    @Test
    fun aMutedStreamIsVisibleToTheModel() {
        val r = runner(
            volume = { 40 },
            state = { MusicVolumeState(percent = 40, index = 6, max = 15, muted = true) }
        )
        r.handleControl(YouTubeControlCall("v1", "volume_get"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("40 percent"))
        assertTrue(result.contains("muted"))
    }

    @Test
    fun volumeSetRejectsMissingPercentAndForwardsValidPercent() {
        val r = runner()
        r.handleControl(YouTubeControlCall("v1", "volume_set"))
        val (_, _, missing) = awaitResult()
        assertTrue(missing.contains("No valid volume percent"))
        assertNull(controlled.poll(200, TimeUnit.MILLISECONDS))

        r.handleControl(YouTubeControlCall("v2", "volume_set", 70))
        assertEquals("volume_set:70", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, valid) = awaitResult()
        assertTrue(valid.contains("50 percent"))
    }

    @Test
    fun duplicateCallIdIsAnsweredOnce() {
        server.enqueue(MockResponse().setBody(searchJson))
        server.enqueue(MockResponse().setBody(durationsJson))
        val r = runner()
        r.handleSearch(YouTubeSearchCall("c1", "old song"))
        r.handleSearch(YouTubeSearchCall("c1", "old song"))
        awaitResult()
        assertNull(results.poll(300, TimeUnit.MILLISECONDS))
        // One search = search.list + videos.list; the duplicate must not add more.
        assertEquals(2, server.requestCount)
    }

    @Test
    fun searchHandsTheVideoListToTheUiForTappableCards() {
        server.enqueue(MockResponse().setBody(searchJson))
        server.enqueue(MockResponse().setBody(durationsJson))
        runner().handleSearch(YouTubeSearchCall("c1", "old song"))
        awaitResult()
        val videos = searched.poll(5, TimeUnit.SECONDS)
            ?: throw AssertionError("onSearchResults was not called")
        assertEquals(listOf("abc123", "def456"), videos.map { it.videoId })
    }

    @Test
    fun durationsFormatAsMinutesAndSeconds() {
        assertEquals("4:12", YouTubeToolRunner.formatDuration(252))
        assertEquals("0:05", YouTubeToolRunner.formatDuration(5))
        assertEquals("62:03", YouTubeToolRunner.formatDuration(3723))
    }

    // ---- 0.2.38: the browser tools ------------------------------------------

    @Test
    fun browseScrollCallsTheScrollCallback() {
        val r = runner()
        r.handleBrowse(BrowseCall("c1", "scroll_down"))
        assertEquals("down", scrolled.poll(5, TimeUnit.SECONDS))
        val (_, name, down) = awaitResult()
        assertEquals(LiveSessionConfig.FUNCTION_BROWSE, name)
        assertTrue(down.contains("Scrolled down"))
        r.handleBrowse(BrowseCall("c2", "scroll_up"))
        assertEquals("up", scrolled.poll(5, TimeUnit.SECONDS))
        val (_, _, up) = awaitResult()
        assertTrue(up.contains("Scrolled up"))
    }

    @Test
    fun browseOpenUrlNormalizesABareHost() {
        runner().handleBrowse(BrowseCall("c1", "open_url", url = "github.com"))
        assertEquals("https://github.com", browsed.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("Opened https://github.com"))
    }

    @Test
    fun browseOpenUrlWithNoDotSearchesInstead() {
        runner().handleBrowse(BrowseCall("c1", "open_url", url = "something"))
        assertEquals("https://www.google.com/search?q=something", browsed.poll(5, TimeUnit.SECONDS))
    }

    @Test
    fun browseSearchOpensAGoogleSearch() {
        runner().handleBrowse(BrowseCall("c1", "search", query = "bengali songs"))
        assertEquals("https://www.google.com/search?q=bengali+songs", browsed.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("Searching the browser for \"bengali songs\""))
    }

    @Test
    fun browseSearchWithNoQueryAsksForOne() {
        runner().handleBrowse(BrowseCall("c1", "search", query = "  "))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("No search was given"))
        assertNull(browsed.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun browseListLinksFormatsThePageLinks() {
        // The WebView returns the JSON array as a JSON-encoded string.
        linksJson = "\"[{\\\"i\\\":0,\\\"t\\\":\\\"Subscribe\\\",\\\"tag\\\":\\\"button\\\"}," +
            "{\\\"i\\\":1,\\\"t\\\":\\\"KING OVERVIEW\\\",\\\"tag\\\":\\\"a\\\"}]\""
        runner().handleBrowse(BrowseCall("c1", "list_links"))
        val (_, name, result) = awaitResult()
        assertEquals(LiveSessionConfig.FUNCTION_BROWSE, name)
        assertTrue(result.contains("1. Subscribe (button)"))
        assertTrue(result.contains("2. KING OVERVIEW (a)"))
        assertTrue(result.contains("click_link"))
    }

    @Test
    fun browseListLinksWithNoLinksSaysSo() {
        linksJson = null
        runner().handleBrowse(BrowseCall("c1", "list_links"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("No clickable links"))
    }

    @Test
    fun browseClickLinkClicksTheNumberedLink() {
        runner().handleBrowse(BrowseCall("c1", "click_link", linkIndex = 1))
        assertEquals(1, clicked.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        // The model sees 1-based numbers, so link 1 is "link 2" to it.
        assertTrue(result.contains("Clicked link 2"))
    }

    @Test
    fun browseClickLinkWithNoNumberAsksForTheList() {
        runner().handleBrowse(BrowseCall("c1", "click_link", linkIndex = -1))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("No link number was given"))
        assertNull(clicked.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun browseUnknownActionIsRefused() {
        runner().handleBrowse(BrowseCall("c1", "dance"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("Unknown browser action"))
        assertNull(browsed.poll(200, TimeUnit.MILLISECONDS))
        assertNull(scrolled.poll(200, TimeUnit.MILLISECONDS))
    }

    // ---- 0.2.39: pause/resume read back the real state ----------------------

    @Test
    fun pauseReadBackStillPlayingSaysSoHonestly() {
        // The 0.2.38 phone test: Jarves said "I paused it" while the video
        // kept playing. The result must now say the pause did not work.
        playbackStateJson = "\"{\\\"paused\\\":false,\\\"muted\\\":false}\""
        runner().handleControl(YouTubeControlCall("c1", "pause"))
        assertEquals("pause", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("still playing"))
        assertTrue(result.contains("did not work"))
        assertTrue(result.contains("do not claim it paused"))
    }

    @Test
    fun resumeReadBackPlayingConfirmsIt() {
        playbackStateJson = "\"{\\\"paused\\\":false,\\\"muted\\\":false}\""
        runner().handleControl(YouTubeControlCall("c1", "resume"))
        assertEquals("resume", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("Resumed. Checked: the video is playing."))
    }

    @Test
    fun resumeReadBackStillPausedSaysSoHonestly() {
        playbackStateJson = "\"{\\\"paused\\\":true,\\\"muted\\\":false}\""
        runner().handleControl(YouTubeControlCall("c1", "resume"))
        assertEquals("resume", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("still paused"))
        assertTrue(result.contains("did not work"))
        assertTrue(result.contains("do not claim it resumed"))
    }

    @Test
    fun pauseReadBackUnknownSaysItCouldNotConfirm() {
        playbackStateJson = null
        runner().handleControl(YouTubeControlCall("c1", "pause"))
        assertEquals("pause", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("could not be checked"))
        assertTrue(result.contains("could not confirm"))
    }

    @Test
    fun controlAcceptsMinimizeAndMaximize() {
        // 0.2.39: voice minimize/maximize — no such action existed in
        // 0.2.38, so the phone test could not shrink the browser by voice.
        val r = runner()
        r.handleControl(YouTubeControlCall("c1", "minimize"))
        assertEquals("minimize", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, min) = awaitResult()
        assertTrue(min.contains("minimized"))
        r.handleControl(YouTubeControlCall("c2", "maximize"))
        assertEquals("maximize", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, max) = awaitResult()
        assertTrue(max.contains("maximized"))
    }

    @Test
    fun officialVersionIsPickedAndPlaysWithoutAsking() {
        // 0.2.79: official first — no version list, no asking.
        val cover = YouTubeVideo("cov1", "Song (Cover)", "Covers")
        val official = YouTubeVideo("off1", "Song", "Singer Official")
        assertEquals(official, YouTubeToolRunner.officialPick(listOf(cover, official)))
        assertEquals(null, YouTubeToolRunner.officialPick(listOf(cover)))
        val text = YouTubeToolRunner.formatSearchResult(
            "song",
            com.sojibhuiya.jarves.youtube.YouTubeSearchResult(videos = listOf(cover, official))
        )
        assertTrue(text.contains("official version is playing"))
        assertTrue(text.contains("Do not ask which version"))
    }

    @Test
    fun fakeOfficialChannelLosesToTopicChannel() {
        // 0.0.131: "Official" in the name is not proof.
        val fake = YouTubeVideo("fake1", "Song Official", "Song Official",
            subscriberCount = 300, viewCount = 800, durationSeconds = 240)
        val topic = YouTubeVideo("top1", "Song", "Singer - Topic",
            subscriberCount = 2_000_000, viewCount = 5_000_000, durationSeconds = 245)
        assertEquals(topic, YouTubeToolRunner.officialPick(listOf(fake, topic)))
        assertEquals(topic, YouTubeToolRunner.bestPick(listOf(fake, topic), "song"))
        val cover = YouTubeVideo("cov2", "Song (Cover)", "Covers", durationSeconds = 240)
        assertEquals(topic, YouTubeToolRunner.bestPick(listOf(cover, topic), "song"))
    }

    @Test
    fun quotaMessageIsClearBengali() {
        val text = YouTubeToolRunner.formatSearchResult("song",
            com.sojibhuiya.jarves.youtube.YouTubeSearchResult(
                failure = com.sojibhuiya.jarves.youtube.YouTubeFailure.QUOTA))
        assertTrue(text.contains("আজকের YouTube search শেষ"))
    }

    @Test
    fun parsePlaybackStateDecodesTheWebViewJson() {
        // The WebView returns the JSON object as a JSON-encoded string.
        assertEquals(
            true to false,
            YouTubeToolRunner.parsePlaybackState("\"{\\\"paused\\\":true,\\\"muted\\\":false}\"")
        )
        assertEquals(
            false to true,
            YouTubeToolRunner.parsePlaybackState("\"{\\\"paused\\\":false,\\\"muted\\\":true}\"")
        )
        // A plain (not double-encoded) object parses too.
        assertEquals(
            false to false,
            YouTubeToolRunner.parsePlaybackState("{\"paused\":false,\"muted\":false}")
        )
        // No answer, or nulls in the state, mean unknown.
        assertEquals(null to null, YouTubeToolRunner.parsePlaybackState(null))
        assertEquals(
            null to null,
            YouTubeToolRunner.parsePlaybackState("\"{\\\"paused\\\":null,\\\"muted\\\":null}\"")
        )
    }
}
