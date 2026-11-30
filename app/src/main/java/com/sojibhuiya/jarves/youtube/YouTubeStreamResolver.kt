package com.sojibhuiya.jarves.youtube

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.stream.StreamInfo

/** Resolves a videoId into direct playback URLs (no YouTube player, no ads). */
interface YouTubeStreamResolver {
    suspend fun resolve(videoId: String): YouTubeStreams
}

/**
 * Picks the streams ExoPlayer gets. Pure, so it is unit-tested without the network:
 * Prefer muxed (audio included) video to separate tracks and cap the first choice at
 * 1080p when available. Keep the highest-bitrate audio-only stream independently.
 */
internal fun pickPlaybackStreams(
    videos: List<StreamCandidate>,
    audios: List<StreamCandidate>
): Pair<String?, String?> {
    val available = videos.filter { it.url.isNotBlank() }
    val preferred = available.filter { it.hasAudio }.ifEmpty { available }
    val videoUrl = preferred.filter { it.height in 1..1080 }.maxByOrNull { it.height }?.url
        ?: preferred.maxByOrNull { it.height }?.url
    val audioUrl = audios.filter { it.url.isNotBlank() }.maxByOrNull { it.bitrate }?.url
    return videoUrl to audioUrl
}

/**
 * NewPipe Extractor implementation. The extractor fetches YouTube's own pages and solves
 * the stream URLs itself, so playback never goes through YouTube's player (and its ads).
 *
 * The extractor is synchronous and blocking, so every call runs on Dispatchers.IO inside
 * a timeout. `NewPipe.init` runs once per process.
 *
 * 0.2.24: when YouTube bot-checks the visionOS client ("Sign in to confirm you're not
 * a bot" — what the phone hit on mobile data in 0.2.23), the visionOS attempt is
 * retried once after a short pause (the block is often transient), and then the
 * [AndroidPlayerClient] is tried: its requests look like the official YouTube app's.
 * 0.2.26: the Android attempt now runs on ANY visionOS failure, not only the
 * bot-check — the phone's signed-in 0.2.25 test threw a plain ExtractionException
 * from visionOS and the old code never tried Android at all.
 */
open class NewPipeStreamResolver(
    private val downloader: OkHttpNewPipeDownloader,
    // 0.2.22: raised from 30 s to match the runner's cap (see YouTubeToolRunner) — the
    // phone's connection is slow even on Wi-Fi, and the YouTube page is large.
    private val timeoutMillis: Long = 60_000L,
    /** Injectable for tests: the Android fallback (a fake can stand in for the network). */
    private val androidClient: AndroidPlayerClient? = null,
    /** Injectable for tests, so the retry pause costs nothing there. */
    private val retryDelayMillis: Long = 3_000L,
    /**
     * 0.2.33: the Android player client's transport. When set, the Android attempt
     * uses it (Cronet) instead of the OkHttp [downloader]; the visionOS extractor
     * path always keeps OkHttp. Null keeps the old behaviour (OkHttp for both).
     */
    private val androidDownloader: Downloader? = null,
    private val androidAnonymousDownloader: Downloader? = null
) : YouTubeStreamResolver {

    override suspend fun resolve(videoId: String): YouTubeStreams {
        val id = videoId.trim()
        if (id.isEmpty()) return YouTubeStreams(videoId = id, failure = YouTubeFailure.EMPTY)
        return withContext(Dispatchers.IO) {
            val fetched = withTimeoutOrNull(timeoutMillis) { fetch(id) }
            fetched ?: YouTubeStreams(
                videoId = id,
                failure = YouTubeFailure.NETWORK,
                detail = "timeout",
                source = "resolver"
            )
        }
    }

    private suspend fun fetch(videoId: String): YouTubeStreams {
        val first = attempt(videoId, "visionOS") { tryVisionOs(videoId) }
        if (first.failure == null) return first
        val retry = if (first.failure == YouTubeFailure.REFUSED && first.detail == BOT_CHECK) {
            delay(retryDelayMillis)
            attempt(videoId, "visionOS-retry") { tryVisionOs(videoId) }
        } else null
        if (retry != null && retry.failure == null) return retry
        val android = attempt(videoId, "android") {
            (androidClient ?: AndroidPlayerClient(
                androidDownloader ?: downloader,
                anonymousDownloader = androidAnonymousDownloader
            )).fetch(videoId)
        }
        if (android.failure == null) return android
        val failures = listOfNotNull(first, retry, android)
        val primary = failures.firstOrNull { it.failure == YouTubeFailure.REFUSED } ?: first
        return primary.withFailureTrace(failures.map { it.source to it })
    }

    private suspend fun attempt(videoId: String, source: String, fetch: () -> YouTubeStreams): YouTubeStreams =
        try {
            val streams = runInterruptible { fetch() }.copy(source = source)
            if (streams.failure == null && streams.playbackSource() == null) {
                // A direct video-only URL (even alongside a DASH manifest) is not a
                // successful in-app resolution if it has no usable direct audio.
                streams.copy(failure = YouTubeFailure.EMPTY, detail = streams.noMediaDetail(), failureTrace = null)
            } else {
                streams
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is SignInConfirmNotBotException) {
                YouTubeStreams(videoId, failure = YouTubeFailure.REFUSED, detail = BOT_CHECK, source = source)
            } else {
                failedResolution(videoId, source, e)
            }
        }

    /** One visionOS attempt (the extractor's `StreamInfo` path). Overridden in tests. */
    protected open fun tryVisionOs(videoId: String): YouTubeStreams {
        val info = loadStreamInfo(videoId)
        val videos = (info.videoStreams + info.videoOnlyStreams).mapNotNull {
            StreamCandidate(
                url = playableHttpUrl(it.url) ?: return@mapNotNull null,
                height = parseHeight(it.resolution),
                bitrate = it.bitrate,
                hasAudio = !it.isVideoOnly
            )
        }
        val audios = info.audioStreams.mapNotNull {
            StreamCandidate(
                url = playableHttpUrl(it.url) ?: return@mapNotNull null,
                bitrate = it.averageBitrate,
                hasAudio = true
            )
        }
        val (videoUrl, audioUrl) = pickPlaybackStreams(videos, audios)
        if (videoUrl == null && audioUrl == null) {
            return YouTubeStreams(videoId, failure = YouTubeFailure.EMPTY, detail = "no playable streams")
        }
        return YouTubeStreams(
            videoId = videoId,
            title = info.name.orEmpty(),
            durationSeconds = if (info.duration > 0) info.duration else null,
            videoUrl = videoUrl,
            audioUrl = audioUrl,
            videoOptions = videos.filter { it.hasAudio }.sortedByDescending { it.height },
            videoHasAudio = videos.any { it.url == videoUrl && it.hasAudio }
        )
    }

    /** Provides extractor output; tests supply a StreamInfo fixture without making requests. */
    protected open fun loadStreamInfo(videoId: String): StreamInfo {
        ensureInit()
        return StreamInfo.getInfo(NewPipe.getService(0), "https://www.youtube.com/watch?v=$videoId")
    }

    private fun ensureInit() {
        synchronized(initLock) {
            if (!initialized) {
                NewPipe.init(downloader)
                initialized = true
            }
        }
    }

    private companion object {
        private val initLock = Any()
        private var initialized = false
        /** The extractor's detail when YouTube answers the player request with the
         * "confirm you're not a bot" challenge (see `SignInConfirmNotBotException`). */
        private const val BOT_CHECK = "SignInConfirmNotBotException"
    }
}

/** "720p", "720p60" → 720. Anything else → 0 (sorts last). */
internal fun parseHeight(resolution: String?): Int {
    if (resolution.isNullOrBlank()) return 0
    return Regex("""^(\d+)""").find(resolution.trim())?.groupValues?.getOrNull(1)
        ?.toIntOrNull() ?: 0
}
