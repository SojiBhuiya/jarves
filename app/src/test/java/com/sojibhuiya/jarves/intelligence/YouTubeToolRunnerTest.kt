package com.sojibhuiya.jarves.intelligence

import com.sojibhuiya.jarves.youtube.YOUTUBE_REFUSAL_BENGALI
import com.sojibhuiya.jarves.youtube.YouTubeFailure
import com.sojibhuiya.jarves.youtube.YouTubePlaybackIssue
import com.sojibhuiya.jarves.youtube.YouTubeSearchClient
import com.sojibhuiya.jarves.youtube.YouTubeStreamResolver
import com.sojibhuiya.jarves.youtube.YouTubeStreams
import com.sojibhuiya.jarves.youtube.YouTubeVideo
import kotlinx.coroutines.awaitCancellation
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The video runner: search formatting, play wiring, control validation, and the same
 * duplicate/capacity guarantees as [SearchToolRunner]. Nothing here touches a player.
 */
class YouTubeToolRunnerTest {

    private lateinit var server: MockWebServer
    private var runner: YouTubeToolRunner? = null

    private val results = LinkedBlockingQueue<Triple<String, String, String>>()
    private val played = LinkedBlockingQueue<Pair<YouTubeVideo, YouTubeStreams>>()
    private val controlled = LinkedBlockingQueue<String>()
    private val searched = LinkedBlockingQueue<List<YouTubeVideo>>()
    private val failedPlays = LinkedBlockingQueue<YouTubePlaybackIssue>()
    private val playedSources = LinkedBlockingQueue<String>()

    private class FakeResolver(var streams: YouTubeStreams? = null) : YouTubeStreamResolver {
        val resolvedIds = mutableListOf<String>()
        override suspend fun resolve(videoId: String): YouTubeStreams {
            resolvedIds += videoId
            return streams ?: YouTubeStreams(videoId = videoId, failure = YouTubeFailure.EMPTY)
        }
    }

    private fun runner(
        key: String? = "test-key",
        resolver: YouTubeStreamResolver = FakeResolver(),
        client: YouTubeSearchClient? = null,
        submit: suspend (YouTubeVideo, YouTubeStreams) -> YouTubePlaybackIssue? = { _, _ -> null }
    ): YouTubeToolRunner {
        val searchClient = client ?: YouTubeSearchClient(
            baseUrl = server.url("/").toString().dropLast(1)
        )
        return YouTubeToolRunner(
            searchClient = searchClient,
            keyProvider = { key },
            resolver = resolver,
            onResult = { callId, functionName, result, _ ->
                results.add(Triple(callId, functionName, result))
            },
            onPlayVideo = { video, streams ->
                played.add(video to streams)
                submit(video, streams)
            },
            onControl = { action -> controlled.add(action) },
            onSearchResults = { videos -> searched.add(videos) },
            onPlayFailure = { cause -> failedPlays.add(cause) },
            onPlaySource = { source -> playedSources.add(source) }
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
    fun playResolvesStreamsAndStartsPlayback() {
        val streams = YouTubeStreams(
            videoId = "abc123", title = "Old Song",
            videoUrl = "https://example.test/v.mp4", audioUrl = "https://example.test/a.m4a"
        )
        val resolver = FakeResolver(streams)
        runner(resolver = resolver).handlePlay(YouTubePlayCall("c1", "abc123", "Old Song"))
        val (_, name, result) = awaitResult()
        assertEquals(LiveSessionConfig.FUNCTION_PLAY_VIDEO, name)
        assertTrue(result.contains("Starting playback for Old Song."))
        val (video, playedStreams) = played.poll(5, TimeUnit.SECONDS)
            ?: throw AssertionError("onPlayVideo was not called")
        assertEquals("abc123", video.videoId)
        assertEquals("https://example.test/v.mp4", playedStreams.videoUrl)
        assertEquals(listOf("abc123"), resolver.resolvedIds)
    }

    @Test
    fun playWithNoStreamsReportsFailureAndDoesNotStartPlayback() {
        runner().handlePlay(YouTubePlayCall("c1", "gone123", "Gone Song"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("no playable streams"))
        assertNull(played.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun playWithInternalFailureNamesTheCause() {
        // 0.2.22: the spoken failure must name the cause, or the next fix is a guess.
        val resolver = FakeResolver(
            YouTubeStreams(videoId = "bad123", failure = YouTubeFailure.INTERNAL, detail = "ExtractionException")
        )
        runner(resolver = resolver).handlePlay(YouTubePlayCall("c1", "bad123", "Bad Song"))
        val (_, _, result) = awaitResult()
        assertTrue(result.contains("ExtractionException"))
        assertNull(played.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun playFailureReportsTheCauseToTheCallback() {
        // 0.2.23: the spoken reason gets paraphrased away, so the exact cause is also
        // reported here, for the diagnostics.
        val resolver = FakeResolver(
            YouTubeStreams(videoId = "bad123", failure = YouTubeFailure.INTERNAL, detail = "ExtractionException")
        )
        runner(resolver = resolver).handlePlay(YouTubePlayCall("c1", "bad123", "Bad Song"))
        assertEquals("resolve [visionOS]: INTERNAL (ExtractionException)",
            failedPlays.poll(5, TimeUnit.SECONDS)?.diagnostic)
    }

    @Test
    fun refusalSaysTheVideoIsPlayingInTheBrowser() {
        // 0.2.36: the video plays in Jarves' in-app browser now, so the
        // model must not repeat the refusal line while it is playing there
        // (that is what the 0.2.35 phone test showed). The issue itself still
        // carries the refusal line for the diagnostics.
        val id = "A_BcDeF12xY"
        val resolver = FakeResolver(YouTubeStreams(id, failure = YouTubeFailure.REFUSED,
            detail = "playability:LOGIN_REQUIRED", source = "android"))
        runner(resolver = resolver).handlePlay(YouTubePlayCall("c1", id, "Selected Song"))
        val (_, _, result) = awaitResult()
        assertFalse(result.contains(YOUTUBE_REFUSAL_BENGALI))
        assertTrue(result.contains("in-app browser"))
        assertTrue(result.contains("playing there now"))
        val issue = requireNotNull(failedPlays.poll(5, TimeUnit.SECONDS))
        assertEquals(id, issue.videoId)
        assertEquals(YOUTUBE_REFUSAL_BENGALI, issue.message)
        assertNull(played.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun unsuccessfulSubmissionNeverReportsPlaybackStart() {
        val streams = YouTubeStreams("abc123", audioUrl = "https://example.test/a.m4a")
        runner(resolver = FakeResolver(streams), submit = { _, _ ->
            throw IllegalStateException("https://example.test/a?sig=secret")
        }).handlePlay(YouTubePlayCall("c1", "abc123", "Song"))
        val (_, _, result) = awaitResult()
        assertEquals("The player could not start (Media3 [visionOS]: IllegalStateException). " +
            "The video is opening in Jarves' in-app browser instead.", result)
        assertEquals(YouTubePlaybackIssue.Kind.PLAYER, failedPlays.poll(5, TimeUnit.SECONDS)?.kind)
        assertNull(playedSources.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun cancelledResolutionDoesNotStartPlaybackOrReportFailure() {
        val resolving = CountDownLatch(1)
        val resolver = object : YouTubeStreamResolver {
            override suspend fun resolve(videoId: String): YouTubeStreams {
                resolving.countDown()
                awaitCancellation()
            }
        }
        val r = runner(resolver = resolver)
        r.handlePlay(YouTubePlayCall("c1", "abc123", "Song"))
        assertTrue(resolving.await(5, TimeUnit.SECONDS))
        r.cancel(listOf("c1"))
        assertNull(results.poll(200, TimeUnit.MILLISECONDS))
        assertNull(failedPlays.poll())
        assertNull(played.poll())
    }

    @Test
    fun resolverDetailsNeverReachVoiceToolOutputOrDiagnostics() {
        val streams = YouTubeStreams("abc123", failure = YouTubeFailure.INTERNAL,
            detail = "ExtractionException\nAuthorization: Bearer synthetic-token",
            source = "android; Cookie: SID=synthetic-cookie")
        runner(resolver = FakeResolver(streams)).handlePlay(YouTubePlayCall("c1", "abc123", "Song"))
        val (_, _, result) = awaitResult()
        val expected = "resolve [resolver]: INTERNAL"
        assertEquals("The video could not be resolved ($expected). " +
            "It is opening in Jarves' in-app browser instead.", result)
        assertEquals(expected, failedPlays.poll(5, TimeUnit.SECONDS)?.diagnostic)
    }

    @Test
    fun successfulPlayReportsOnlyAKnownSourceLabel() {
        val streams = YouTubeStreams("abc123", audioUrl = "https://example.test/a.m4a",
            source = "https://example.test/v?sig=synthetic-signature")
        runner(resolver = FakeResolver(streams)).handlePlay(YouTubePlayCall("c1", "abc123", "Song"))
        awaitResult()
        assertEquals("resolver", playedSources.poll(5, TimeUnit.SECONDS))
    }

    @Test
    fun successfulPlayReportsItsSource() {
        // 0.2.24: the diagnostics need to say which client resolved the video, so a
        // phone test shows whether visionOS recovered or the Android fallback saved it.
        val streams = YouTubeStreams(
            videoId = "abc123", title = "Old Song",
            videoUrl = "https://example.test/v.mp4", audioUrl = "https://example.test/a.m4a",
            source = "android"
        )
        runner(resolver = FakeResolver(streams))
            .handlePlay(YouTubePlayCall("c1", "abc123", "Old Song"))
        assertEquals("android", playedSources.poll(5, TimeUnit.SECONDS))
    }

    @Test
    fun controlAcceptsKnownActionsAndRefusesUnknownOnes() {
        val r = runner()
        r.handleControl(YouTubeControlCall("c1", "pause"))
        assertEquals("pause", controlled.poll(5, TimeUnit.SECONDS))
        val (_, _, ok) = awaitResult()
        assertTrue(ok.contains("Playback: pause."))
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
}
