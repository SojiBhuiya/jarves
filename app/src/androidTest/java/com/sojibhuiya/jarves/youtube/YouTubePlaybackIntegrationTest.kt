package com.sojibhuiya.jarves.youtube

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Real Media3 playback over small, synthetic MP4/AAC assets. No YouTube traffic or credentials. */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class YouTubePlaybackIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val selected = YouTubeVideo("A_BcDeF12xY", "Fixture", "Test")
    private val expired = AtomicBoolean()
    private val failDecoder = AtomicBoolean()
    private lateinit var fixtureDir: File
    private lateinit var player: ExoPlayer
    private lateinit var controller: YouTubePlayerController
    private lateinit var scope: CoroutineScope

    private fun url(path: String) = "https://example.test/$path?sig=test-secret"

    private fun <T> onMain(block: () -> T): T = runBlocking {
        withContext(Dispatchers.Main.immediate) { block() }
    }

    @Before
    fun setUp() {
        val context = instrumentation.targetContext
        fixtureDir = Files.createTempDirectory(context.cacheDir.toPath(), "media3-test-").toFile()
        // Blue 64x64 H.264 clip, silent AAC, and both tracks muxed without re-encoding.
        for (name in listOf("video.mp4", "audio.m4a", "muxed.mp4")) {
            instrumentation.context.assets.open("youtube/$name").use { input ->
                File(fixtureDir, name).outputStream().use { input.copyTo(it) }
            }
        }
        File(fixtureDir, "invalid.mp4").writeBytes(ByteArray(8192) { 0x7f })
        onMain {
            // Resolve synthetic URLs to the local fixtures or a controlled HTTP open failure.
            // The failure goes through the real Media3 loader/listener, with no network needed.
            val dataSource = ResolvingDataSource.Factory(DefaultDataSource.Factory(context)) { spec ->
                val path = requireNotNull(spec.uri.lastPathSegment)
                val status = when {
                    path == "forbidden.mp4" -> 403
                    path == "expiring.m4a" && expired.get() -> 410
                    else -> null
                }
                if (status != null) {
                    throw HttpDataSource.InvalidResponseCodeException(
                        status, "test-secret", null, mapOf("Cookie" to listOf("test-secret")),
                        spec, "test-secret".toByteArray()
                    )
                }
                val asset = when (path) {
                    "expiring.m4a" -> "audio.m4a"
                    "audio.m4a", "video.mp4", "muxed.mp4", "invalid.mp4" -> path
                    else -> error("unexpected fixture path")
                }
                spec.withUri(Uri.fromFile(File(fixtureDir, asset)))
            }
            val factory = DefaultMediaSourceFactory(dataSource)
                .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(0))
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            val defaultRenderers = DefaultRenderersFactory(context)
            val renderers = RenderersFactory { handler, video, audio, text, metadata ->
                defaultRenderers.createRenderers(handler, video, audio, text, metadata)
                    .mapIndexed { index, renderer ->
                        if (renderer.trackType == C.TRACK_TYPE_AUDIO) {
                            object : Renderer by renderer {
                                override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
                                    if (failDecoder.get()) {
                                        throw ExoPlaybackException.createForRenderer(
                                            IllegalStateException("test-secret"), renderer.name, index,
                                            null, C.FORMAT_HANDLED, false, PlaybackException.ERROR_CODE_DECODING_FAILED
                                        )
                                    }
                                    renderer.render(positionUs, elapsedRealtimeUs)
                                }
                            }
                        } else renderer
                    }.toTypedArray()
            }
            player = ExoPlayer.Builder(context, renderers).setMediaSourceFactory(factory).build()
            controller = YouTubePlayerController(context, scope, player, factory, usePlaybackService = false)
        }
    }

    @After
    fun tearDown() {
        onMain {
            if (::controller.isInitialized) controller.dispose()
            if (::scope.isInitialized) scope.cancel()
            if (::player.isInitialized) player.release()
        }
        if (::fixtureDir.isInitialized) fixtureDir.deleteRecursively()
    }

    private fun submit(streams: YouTubeStreams) = onMain {
        assertNull(controller.play(selected, streams))
        assertEquals(1, player.mediaItemCount)
        assertEquals(selected.videoId, player.currentMediaItem?.mediaId)
    }

    private fun awaitPlayback(): YouTubePlayerState = runBlocking {
        withTimeout(15_000) { controller.state.first { it.isPlaying || it.issue != null } }
            .also { assertNull(it.issue) }
    }

    private fun awaitIssue(): YouTubePlaybackIssue = runBlocking {
        val state = withTimeout(15_000) { controller.state.first { it.issue != null } }
        assertFalse(state.isPlaying)
        assertFalse(state.isBuffering)
        requireNotNull(state.issue).also {
            assertEquals(YouTubePlaybackIssue.Kind.PLAYER, it.kind)
            assertEquals(selected.videoId, it.videoId)
            assertFalse(it.diagnostic.contains("test-secret"))
        }
    }

    private fun assertTracks(audio: Boolean, video: Boolean) = onMain {
        assertEquals(audio, player.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO))
        assertEquals(video, player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO))
    }

    @Test
    fun noSourceDoesNotSubmitAnItemOrShowPlaybackState() = onMain {
        val issue = controller.play(selected, YouTubeStreams(selected.videoId))
        assertEquals(YouTubePlaybackIssue.Kind.NO_MEDIA, issue?.kind)
        assertEquals(0, player.mediaItemCount)
        assertNull(controller.state.value.video)
        assertFalse(controller.state.value.isPlaying)
    }

    @Test
    fun muxedItemCanPlayBothTracks() {
        submit(YouTubeStreams(selected.videoId, videoUrl = url("muxed.mp4")))
        assertFalse(awaitPlayback().audioOnly)
        assertTracks(audio = true, video = true)
    }

    @Test
    fun audioOnlyItemPlaysWithoutVideoOrInvalidToggle() {
        submit(YouTubeStreams(selected.videoId, audioUrl = url("audio.m4a")))
        val state = awaitPlayback()
        assertTrue(state.audioOnly)
        assertFalse(state.canToggleAudioOnly)
        assertTracks(audio = true, video = false)
    }

    @Test
    fun separateVideoAndAudioAreSelectedInOneItem() {
        submit(YouTubeStreams(selected.videoId, videoUrl = url("video.mp4"),
            audioUrl = url("audio.m4a"), videoHasAudio = false))
        assertTrue(awaitPlayback().canToggleAudioOnly)
        assertTracks(audio = true, video = true)
        onMain {
            controller.pause()
            controller.toggleAudioOnly()
            assertTrue(controller.state.value.audioOnly)
            assertFalse(player.playWhenReady)
            controller.toggleAudioOnly()
            assertFalse(controller.state.value.audioOnly)
            assertEquals(1, player.mediaItemCount)
            assertFalse(player.playWhenReady)
        }
    }

    @Test
    fun httpFailureReportsMedia3CodeAndStatusWithoutResponseContents() {
        submit(YouTubeStreams(selected.videoId, videoUrl = url("forbidden.mp4"), source = "android"))
        val issue = awaitIssue()
        assertTrue(issue.diagnostic.startsWith("Media3 [android]: ERROR_CODE_IO_BAD_HTTP_STATUS"))
        assertTrue(issue.diagnostic.contains("HTTP 403"))
    }

    @Test
    fun urlThatPreviouslyPlayedCanFailAfterExpiryWithoutAFalsePlayingState() {
        val streams = YouTubeStreams(
            selected.videoId, audioUrl = url("expiring.m4a"),
            source = "android] Authorization: Bearer test-secret"
        )
        submit(streams)
        awaitPlayback()
        expired.set(true)
        submit(streams)
        val issue = awaitIssue()
        assertTrue(issue.diagnostic.startsWith("Media3 [resolver]: ERROR_CODE_IO_BAD_HTTP_STATUS"))
        assertTrue(issue.diagnostic.contains("HTTP 410"))
        onMain {
            assertEquals(url("expiring.m4a"), player.currentMediaItem?.localConfiguration?.uri.toString())
        }
    }

    @Test
    fun unrecognizedMediaIsAPlayerFailureNotAYouTubeRefusal() {
        submit(YouTubeStreams(selected.videoId, videoUrl = url("invalid.mp4")))
        assertTrue(awaitIssue().diagnostic.contains("UnrecognizedInputFormatException"))
    }

    @Test
    fun decoderFailureIncludesOnlyItsCodeAndCauseClass() {
        failDecoder.set(true)
        submit(YouTubeStreams(selected.videoId, audioUrl = url("audio.m4a")))
        val issue = awaitIssue()
        assertTrue(issue.diagnostic.contains("ERROR_CODE_DECODING_FAILED"))
        assertTrue(issue.diagnostic.contains("IllegalStateException"))
        assertFalse(issue.diagnostic.contains("test-secret"))
    }

    @Test
    fun disposeDoesNotStopSharedPlayback() {
        submit(YouTubeStreams(selected.videoId, audioUrl = url("audio.m4a")))
        awaitPlayback()
        onMain {
            controller.dispose()
            assertTrue(player.isPlaying)
            assertEquals(1, player.mediaItemCount)
        }
    }

}
