package com.sojibhuiya.jarves.youtube

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class YouTubePlaybackTest {
    private val id = "A_BcDeF12xY"
    private val video = "https://example.test/v.mp4?sig=dummy"
    private val audio = "https://example.test/a.m4a?sig=dummy"

    @Test
    fun `a tap reports resolver exceptions without raw request or response contents`() = runBlocking {
        val issue = requestYouTubePlayback(id, resolve = {
            throw IOException("Authorization: bearer secret\nhttps://example.test/?sig=secret")
        }) { error("a failed resolver must not submit media") }
        assertEquals(YouTubePlaybackIssue.Kind.RESOLUTION, issue?.kind)
        assertEquals("resolve [resolver]: NETWORK (IOException)", issue?.diagnostic)
    }

    @Test
    fun `untrusted labels and details cannot become playback diagnostics`() = runBlocking {
        val details = listOf(
            "https://example.test/clip?sig=synthetic-signature",
            "Cookie: SAPISID=synthetic-cookie",
            "Authorization: Bearer synthetic-token",
            "IOException: raw exception message",
            "timeout\r\nAuthorization: Bearer synthetic-token",
            "anonymous HTTP (403); signed-in INTERNAL (Cookie: SID=synthetic-cookie)"
        )
        for (detail in details) {
            val streams = YouTubeStreams(id, failure = YouTubeFailure.NETWORK, detail = detail,
                source = "android] $detail")
            val issue = requestYouTubePlayback(id, resolve = { streams }) { error("must not submit") }
            assertEquals("resolve [resolver]: NETWORK", issue?.diagnostic)
        }
    }

    @Test
    fun `only exact known labels and valid HTTP status codes are displayed`() {
        val streams = YouTubeStreams(id, failure = YouTubeFailure.HTTP, detail = "403", source = "android")
        assertEquals("resolve [android]: HTTP (403)", streams.playbackIssue(id)?.diagnostic)
        for (detail in listOf("403 ", "403: Bearer synthetic-token", "999", "123456")) {
            assertEquals("resolve [android]: HTTP", streams.copy(detail = detail).playbackIssue(id)?.diagnostic)
        }
    }

    private class SyntheticAuthorizationToken : Exception("raw exception message")

    @Test
    fun `submission errors do not expose unrecognized class names or source text`() = runBlocking {
        val streams = YouTubeStreams(id, audioUrl = audio, source = "android; Cookie: SID=synthetic-cookie")
        val issue = requestYouTubePlayback(id, resolve = { streams }) { throw SyntheticAuthorizationToken() }
        assertEquals(YouTubePlaybackIssue.Kind.PLAYER, issue?.kind)
        assertEquals("Media3 [resolver]: Exception", issue?.diagnostic)
    }

    @Test
    fun `a cancelled tap propagates cancellation rather than producing an issue`() = runBlocking {
        val cancelled = CancellationException("test cancellation")
        try {
            requestYouTubePlayback(id, resolve = { throw cancelled }) { error("must not submit") }
            fail("expected cancellation")
        } catch (e: CancellationException) {
            assertSame(cancelled, e)
        }
    }

    @Test
    fun `a tap without a playable URL never submits media`() = runBlocking {
        for ((v, a) in listOf(null to null, " " to "", "file:///secret.mp4" to "relative.m4a")) {
            val streams = YouTubeStreams(id, videoUrl = v, audioUrl = a)
            val issue = requestYouTubePlayback(id, resolve = { streams }) { error("must not submit") }
            assertEquals(YouTubePlaybackIssue.Kind.NO_MEDIA, issue?.kind)
            assertEquals("resolve [visionOS]: EMPTY (no playable streams)", issue?.diagnostic)
        }
    }

    @Test
    fun `a tap with uppercase login required only offers its original ID`() = runBlocking {
        val streams = AndroidPlayerClient.parsePlayerResponse(id,
            """{"playabilityStatus":{"status":"LOGIN_REQUIRED"}}""")
        val issue = requireNotNull(requestYouTubePlayback(id, resolve = { streams }) { error("must not submit") })
        assertEquals(YouTubePlaybackIssue.Kind.REFUSED, issue.kind)
        assertEquals("YouTube এখন আমাকে এই ভিডিও চালাতে দিচ্ছে না", issue.message)
        assertEquals("https://www.youtube.com/watch?v=$id", officialYouTubeWatchUrl(issue.videoId))
    }

    @Test
    fun `different result ID cannot be submitted or used for handoff`() = runBlocking {
        val streams = YouTubeStreams("otherVideo1", videoUrl = video)
        val issue = requestYouTubePlayback(id, resolve = { streams }) { error("must not submit") }
        assertEquals(id, issue?.videoId)
        assertEquals("resolve: response videoId mismatch", issue?.diagnostic)
        assertNull(officialYouTubeWatchUrl("$id&list=extra"))
    }

    @Test
    fun `muxed media does not merge the separate audio choice`() {
        val streams = YouTubeStreams(id, videoUrl = video, audioUrl = audio)
        assertEquals(YouTubePlaybackSource(video), streams.playbackSource())
        assertEquals(YouTubePlaybackSource(audio, audioOnly = true), streams.playbackSource(audioOnly = true))
    }

    @Test
    fun `split media selects one video with its companion audio`() {
        val streams = YouTubeStreams(id, videoUrl = video, audioUrl = audio, videoHasAudio = false)
        assertEquals(YouTubePlaybackSource(video, audio), streams.playbackSource())
    }

    @Test
    fun `video-only media without usable direct audio is not submitted`() = runBlocking {
        for (badAudio in listOf(null, "", "relative.m4a")) {
            val streams = YouTubeStreams(id, videoUrl = video, audioUrl = badAudio, videoHasAudio = false)
            val issue = requestYouTubePlayback(id, resolve = { streams }) { error("must not submit") }
            assertNull(streams.playbackSource())
            assertEquals(YouTubePlaybackIssue.Kind.NO_MEDIA, issue?.kind)
            assertEquals("resolve [visionOS]: EMPTY (no direct audio for video-only stream)", issue?.diagnostic)
        }
    }

    @Test
    fun `audio-only media can be submitted without any video URL`() = runBlocking {
        var submitted = false
        val streams = YouTubeStreams(id, audioUrl = audio)
        val issue = requestYouTubePlayback(id, resolve = { streams }) {
            assertFalse(submitted)
            submitted = true
            assertEquals(YouTubePlaybackSource(audio, audioOnly = true), it.playbackSource())
            null
        }
        assertNull(issue)
        assertEquals(true, submitted)
    }
}
