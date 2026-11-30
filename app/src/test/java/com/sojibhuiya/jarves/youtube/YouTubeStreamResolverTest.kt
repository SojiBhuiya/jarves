package com.sojibhuiya.jarves.youtube

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.services.youtube.ItagItem
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream

/**
 * 0.2.24: the visionOS retry + Android fallback in [NewPipeStreamResolver]. The
 * visionOS attempt and the Android client are faked, so no test touches the network;
 * the retry pause is 0 here, so these run fast.
 */
class YouTubeStreamResolverTest {

    private fun botFailure(videoId: String = "abc123") = YouTubeStreams(
        videoId = videoId,
        failure = YouTubeFailure.REFUSED,
        detail = "SignInConfirmNotBotException"
    )

    private fun okStreams(videoId: String = "abc123", source: String = "visionOS") =
        YouTubeStreams(
            videoId = videoId, title = "Song",
            videoUrl = "https://example.test/v.mp4",
            audioUrl = "https://example.test/a.m4a",
            source = source
        )

    private class ScriptedResolver(
        private val script: ArrayDeque<YouTubeStreams>,
        androidClient: AndroidPlayerClient? = null
    ) : NewPipeStreamResolver(
        OkHttpNewPipeDownloader(),
        androidClient = androidClient,
        retryDelayMillis = 0
    ) {
        var calls = 0
        override fun tryVisionOs(videoId: String): YouTubeStreams {
            calls++
            return script.removeFirstOrNull()
                ?: YouTubeStreams(videoId, failure = YouTubeFailure.EMPTY)
        }
    }

    private class FakeAndroid(private val result: YouTubeStreams) :
        AndroidPlayerClient(OkHttpNewPipeDownloader()) {
        var calls = 0
        override fun fetch(videoId: String): YouTubeStreams {
            calls++
            return result
        }
    }

    @Test
    fun `bot check then retry succeeds`() = runBlocking {
        val resolver = ScriptedResolver(
            ArrayDeque(listOf(botFailure(), okStreams()))
        )
        val streams = resolver.resolve("abc123")
        assertNull(streams.failure)
        assertEquals("https://example.test/v.mp4", streams.videoUrl)
        assertEquals("visionOS-retry", streams.source)
        assertEquals(2, resolver.calls)
    }

    @Test
    fun `bot check twice then android fallback succeeds`() = runBlocking {
        val android = FakeAndroid(okStreams(source = "android"))
        val resolver = ScriptedResolver(
            ArrayDeque(listOf(botFailure(), botFailure())),
            androidClient = android
        )
        val streams = resolver.resolve("abc123")
        assertNull(streams.failure)
        assertEquals("https://example.test/v.mp4", streams.videoUrl)
        assertEquals("android", streams.source)
        assertEquals(2, resolver.calls)
        assertEquals(1, android.calls)
    }

    @Test
    fun `bot check twice and android fails returns combined failure`() = runBlocking {
        // 0.2.25: the combined detail names what the Android fallback hit too, or the
        // next phone test cannot tell the two failures apart.
        val android = FakeAndroid(botFailure())
        val resolver = ScriptedResolver(
            ArrayDeque(listOf(botFailure(), botFailure())),
            androidClient = android
        )
        val streams = resolver.resolve("abc123")
        assertEquals(YouTubeFailure.REFUSED, streams.failure)
        assertEquals(
            "visionOS REFUSED (SignInConfirmNotBotException); " +
                "visionOS-retry REFUSED (SignInConfirmNotBotException); " +
                "android REFUSED (SignInConfirmNotBotException)",
            streams.detail
        )
        assertEquals(2, resolver.calls)
        assertEquals(1, android.calls)
    }

    @Test
    fun `non-bot failure tries the android fallback`() = runBlocking {
        // 0.2.26: the old rule (only a bot-check ever reached Android) hid the fix —
        // the phone's signed-in 0.2.25 test failed visionOS with a plain
        // ExtractionException and Android was never tried.
        val android = FakeAndroid(okStreams(source = "android"))
        val resolver = ScriptedResolver(
            ArrayDeque(
                listOf(
                    YouTubeStreams(
                        videoId = "abc123",
                        failure = YouTubeFailure.INTERNAL,
                        detail = "ExtractionException"
                    )
                )
            ),
            androidClient = android
        )
        val streams = resolver.resolve("abc123")
        assertNull(streams.failure)
        assertEquals("https://example.test/v.mp4", streams.videoUrl)
        assertEquals("android", streams.source)
        assertEquals(1, resolver.calls)
        assertEquals(1, android.calls)
    }

    @Test
    fun `non-bot failure and android fails returns combined failure`() = runBlocking {
        val android = FakeAndroid(botFailure())
        val resolver = ScriptedResolver(
            ArrayDeque(
                listOf(
                    YouTubeStreams(
                        videoId = "abc123",
                        failure = YouTubeFailure.INTERNAL,
                        detail = "ExtractionException"
                    )
                )
            ),
            androidClient = android
        )
        val streams = resolver.resolve("abc123")
        assertEquals(YouTubeFailure.REFUSED, streams.failure)
        assertEquals(
            "visionOS INTERNAL (ExtractionException); android REFUSED (SignInConfirmNotBotException)",
            streams.detail
        )
        assertEquals(1, resolver.calls)
        assertEquals(1, android.calls)
    }

    @Test
    fun `exception messages are not exposed but their classes are reported`() = runBlocking {
        val android = FakeAndroid(YouTubeStreams("abc123", failure = YouTubeFailure.NETWORK, detail = "timeout"))
        val resolver = object : NewPipeStreamResolver(OkHttpNewPipeDownloader(), androidClient = android) {
            override fun tryVisionOs(videoId: String): YouTubeStreams =
                throw IllegalStateException("Cookie: SID=secret; https://example.test/v?sig=secret")
        }
        val streams = resolver.resolve("abc123")
        assertEquals(YouTubeFailure.INTERNAL, streams.failure)
        assertEquals("visionOS INTERNAL (IllegalStateException); android NETWORK (timeout)", streams.detail)
    }

    @Test
    fun `cancelling active extraction does not fall back`() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val android = FakeAndroid(okStreams(source = "android"))
        val resolver = object : NewPipeStreamResolver(OkHttpNewPipeDownloader(), androidClient = android) {
            override fun tryVisionOs(videoId: String): YouTubeStreams {
                entered.complete(Unit)
                Thread.sleep(30_000)
                return okStreams()
            }
        }
        val job = launch { resolver.resolve("abc123") }
        withTimeout(5_000) {
            entered.await()
            job.cancelAndJoin()
        }
        assertTrue(job.isCancelled)
        assertEquals(0, android.calls)
    }

    @Test
    fun `named upstream refusal follows the existing retry and reports no raw text`() = runBlocking {
        var attempts = 0
        val android = FakeAndroid(YouTubeStreams("abc123", failure = YouTubeFailure.EMPTY))
        val resolver = object : NewPipeStreamResolver(
            OkHttpNewPipeDownloader(), androidClient = android, retryDelayMillis = 0
        ) {
            override fun tryVisionOs(videoId: String): YouTubeStreams {
                attempts++
                throw SignInConfirmNotBotException("test-secret")
            }
        }
        val streams = resolver.resolve("abc123")
        assertEquals(YouTubeFailure.REFUSED, streams.failure)
        assertEquals(2, attempts)
        assertEquals(1, android.calls)
        assertTrue(!streams.detail.contains("test-secret"))
    }

    @Test
    fun `resolver's own timeout is a network failure rather than a player error`() = runBlocking {
        val android = FakeAndroid(okStreams(source = "android"))
        val resolver = object : NewPipeStreamResolver(
            OkHttpNewPipeDownloader(), androidClient = android, timeoutMillis = 100
        ) {
            override fun tryVisionOs(videoId: String): YouTubeStreams {
                Thread.sleep(30_000)
                return okStreams()
            }
        }
        val streams = resolver.resolve("abc123")
        assertEquals(YouTubeFailure.NETWORK, streams.failure)
        assertEquals("timeout", streams.detail)
        assertEquals(0, android.calls)
    }

    @Test
    fun `direct video-only plus DASH manifest falls back to Android muxed media`() = runBlocking {
        val id = "A_BcDeF12xY"
        val watchUrl = "https://www.youtube.com/watch?v=$id"
        // Validation fixture: the manifest allows NewPipe's StreamInfo to exist even
        // when its only direct URL is video-only. Jarves does not play the manifest.
        val videoOnly = VideoStream.Builder()
            .setId("136")
            .setContent("https://example.test/video-only.mp4", true)
            .setIsVideoOnly(true)
            .setResolution("720p")
            .setItagItem(ItagItem.getItag(136).apply { bitrate = 1_000 })
            .build()
        val primary = StreamInfo(0, watchUrl, watchUrl, StreamType.VIDEO_STREAM, id, "fixture", 0).apply {
            duration = 2L
            dashMpdUrl = "https://example.test/manifest.mpd"
            videoStreams = emptyList()
            audioStreams = emptyList()
            videoOnlyStreams = listOf(videoOnly)
        }
        val muxedUrl = "https://example.test/muxed.mp4"
        val fallback = YouTubeStreams(
            id, videoUrl = muxedUrl, audioUrl = "https://example.test/audio.m4a", source = "android"
        )
        val android = FakeAndroid(fallback)
        val resolver = object : NewPipeStreamResolver(
            OkHttpNewPipeDownloader(), androidClient = android, retryDelayMillis = 0
        ) {
            override fun loadStreamInfo(videoId: String): StreamInfo {
                assertEquals(id, videoId)
                return primary
            }
        }
        val streams = resolver.resolve(id)
        assertEquals(1, android.calls)
        assertEquals(fallback, streams)
        assertEquals(YouTubePlaybackSource(muxedUrl), streams.playbackSource())
    }

    @Test
    fun `neither resolver can return an unpaired video as playable`() = runBlocking {
        val silent = YouTubeStreams("abc123", videoUrl = "https://example.test/video-only.mp4", videoHasAudio = false)
        val android = FakeAndroid(silent)
        val streams = ScriptedResolver(ArrayDeque(listOf(silent)), android).resolve("abc123")
        assertEquals(1, android.calls)
        assertEquals(YouTubeFailure.EMPTY, streams.failure)
        assertNull(streams.playbackSource())
        assertEquals(YouTubePlaybackIssue.Kind.NO_MEDIA, streams.playbackIssue("abc123")?.kind)
    }

    @Test
    fun `attempt summaries keep known codes without embedding unchecked details`() = runBlocking {
        val first = YouTubeStreams("abc123", failure = YouTubeFailure.INTERNAL,
            detail = "ExtractionException: Cookie: SID=synthetic-token")
        val fallback = YouTubeStreams("abc123", failure = YouTubeFailure.HTTP, detail = "403")
        val streams = ScriptedResolver(ArrayDeque(listOf(first)), FakeAndroid(fallback)).resolve("abc123")
        assertEquals("resolve [visionOS]: INTERNAL (visionOS INTERNAL; android HTTP (403))",
            streams.playbackIssue("abc123")?.diagnostic)
    }

    @Test
    fun `visionOS split and audio-only plans still succeed without fallback`() = runBlocking {
        val audio = "https://example.test/audio.m4a"
        val video = "https://example.test/video-only.mp4"
        val id = "A_BcDeF12xY"
        val cases = listOf(
            YouTubeStreams(id, videoUrl = video, audioUrl = audio, videoHasAudio = false) to
                YouTubePlaybackSource(video, companionAudioUrl = audio),
            YouTubeStreams(id, audioUrl = audio, videoHasAudio = false) to
                YouTubePlaybackSource(audio, audioOnly = true)
        )
        for ((streams, plan) in cases) {
            val android = FakeAndroid(okStreams(id, source = "android"))
            val resolver = ScriptedResolver(ArrayDeque(listOf(streams)), android)
            val resolved = resolver.resolve(id)
            assertNull(resolved.failure)
            assertEquals(plan, resolved.playbackSource())
            assertEquals(1, resolver.calls)
            assertEquals(0, android.calls)
        }
    }

    @Test
    fun `visionOS success first time does not retry`() = runBlocking {
        val android = FakeAndroid(okStreams(source = "android"))
        val resolver = ScriptedResolver(
            ArrayDeque(listOf(okStreams())),
            androidClient = android
        )
        val streams = resolver.resolve("abc123")
        assertNull(streams.failure)
        assertEquals("visionOS", streams.source)
        assertEquals(1, resolver.calls)
        assertEquals(0, android.calls)
    }
}
