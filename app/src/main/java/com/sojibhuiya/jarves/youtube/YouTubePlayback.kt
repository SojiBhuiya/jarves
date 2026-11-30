package com.sojibhuiya.jarves.youtube

import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val YOUTUBE_REFUSAL_BENGALI = "YouTube এখন আমাকে এই ভিডিও চালাতে দিচ্ছে না"

/** A failed attempt to play the selected video. Safe to display; never holds a stream URL. */
@ConsistentCopyVisibility
data class YouTubePlaybackIssue internal constructor(
    val videoId: String,
    val kind: Kind,
    val diagnostic: String
) {
    enum class Kind { RESOLUTION, NO_MEDIA, REFUSED, PLAYER }

    val message: String get() = when (kind) {
        Kind.REFUSED -> YOUTUBE_REFUSAL_BENGALI
        Kind.RESOLUTION -> "ভিডিওর স্ট্রিম খুঁজে পাওয়া যায়নি"
        Kind.NO_MEDIA -> "চালানোর মতো কোনো ভিডিও বা অডিও পাওয়া যায়নি"
        Kind.PLAYER -> "প্লেয়ারে ভিডিও চালানো যায়নি"
    }
}

/** Shared by card/queue taps and the voice tool. Null means the player accepted a submission. */
internal suspend fun requestYouTubePlayback(
    videoId: String,
    resolve: suspend () -> YouTubeStreams,
    submit: suspend (YouTubeStreams) -> YouTubePlaybackIssue?
): YouTubePlaybackIssue? {
    val streams = try {
        resolve()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failedResolution(videoId, "resolver", e)
    }
    currentCoroutineContext().ensureActive()
    streams.playbackIssue(videoId)?.let { return it }
    val issue = try {
        submit(streams)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        YouTubePlaybackIssue(videoId, YouTubePlaybackIssue.Kind.PLAYER,
            "Media3 [${safePlaybackSource(streams.source)}]: ${failureClass(e)}")
    }
    currentCoroutineContext().ensureActive()
    return issue
}

internal fun YouTubeStreams.playbackIssue(requestedId: String): YouTubePlaybackIssue? {
    if (videoId != requestedId.trim()) {
        return YouTubePlaybackIssue(requestedId, YouTubePlaybackIssue.Kind.RESOLUTION,
            "resolve: response videoId mismatch")
    }
    val kind = when (failure) {
        YouTubeFailure.REFUSED -> YouTubePlaybackIssue.Kind.REFUSED
        YouTubeFailure.EMPTY -> YouTubePlaybackIssue.Kind.NO_MEDIA
        null -> if (playbackSource() == null) YouTubePlaybackIssue.Kind.NO_MEDIA else return null
        else -> YouTubePlaybackIssue.Kind.RESOLUTION
    }
    val reason = safeFailureReason()
        ?: if (kind == YouTubePlaybackIssue.Kind.NO_MEDIA) noMediaDetail() else null
    val diagnostic = "resolve [${safePlaybackSource(source)}]: ${failure ?: YouTubeFailure.EMPTY}" +
        (reason?.let { " ($it)" } ?: "")
    return YouTubePlaybackIssue(requestedId, kind, diagnostic)
}

internal fun failedResolution(videoId: String, source: String, e: Exception) = YouTubeStreams(
    videoId = videoId.trim(),
    failure = if (e is IOException) YouTubeFailure.NETWORK else YouTubeFailure.INTERNAL,
    detail = failureClass(e),
    source = source
)

internal fun safePlaybackSource(source: String): String = when (source) {
    "visionOS", "visionOS-retry", "android" -> source
    else -> "resolver"
}

internal fun safeHttpStatus(code: Int): Int? = code.takeIf { it in 100..599 }

private val SAFE_FAILURE_CLASSES = setOf(
    "Exception", "RuntimeException", "IOException", "InterruptedIOException",
    "SocketException", "SocketTimeoutException", "ConnectException", "UnknownHostException",
    "SSLException", "SSLHandshakeException", "IllegalArgumentException", "IllegalStateException",
    "ExtractionException", "ParsingException", "SignInConfirmNotBotException", "StreamExtractException",
    "ContentNotAvailableException", "UnrecognizedInputFormatException", "InvalidResponseCodeException",
    "HttpDataSourceException", "IllegalMergeException", "DecoderInitializationException", "MediaCodecDecoderException"
)

private const val NO_PLAYABLE_STREAMS = "no playable streams"
private const val NO_DIRECT_AUDIO = "no direct audio for video-only stream"
private val SAFE_RESOLVER_DETAILS = SAFE_FAILURE_CLASSES + setOf(
    "timeout", NO_PLAYABLE_STREAMS, NO_DIRECT_AUDIO, "no streamingData", "bad player json",
    "empty player response", "response videoId mismatch", "missing playability status",
    "unrecognized playability status", "playability:LOGIN_REQUIRED", "playability:AGE_CHECK_REQUIRED",
    "playability:CONTENT_CHECK_REQUIRED", "playability:UNPLAYABLE", "playability:ERROR",
    "playability:LIVE_STREAM_OFFLINE"
)

// Never emit a raw exception message, stack trace, or unknown subclass name.
internal fun failureClass(e: Throwable): String =
    e.javaClass.simpleName.takeIf { it in SAFE_FAILURE_CLASSES } ?: "Exception"

private fun YouTubeStreams.safeFailureReason(): String? {
    failureTrace?.let { return it.text }
    if (detail in SAFE_RESOLVER_DETAILS) return detail
    if (failure != YouTubeFailure.HTTP || detail.length != 3) return null
    return detail.toIntOrNull()?.let(::safeHttpStatus)?.toString()?.takeIf { it == detail }
}

/** Retains per-attempt diagnostics without treating a caller's composite string as trusted. */
@ConsistentCopyVisibility
data class YouTubeFailureTrace private constructor(internal val text: String) {
    internal companion object {
        fun from(attempts: List<Pair<String, YouTubeStreams>>): YouTubeFailureTrace =
            YouTubeFailureTrace(attempts.joinToString("; ") { (source, streams) ->
                val label = when (source) {
                    "anonymous", "signed-in" -> source
                    else -> safePlaybackSource(source)
                }
                "$label ${streams.failure ?: YouTubeFailure.EMPTY}" +
                    (streams.safeFailureReason()?.let { " ($it)" } ?: "") +
                    // 0.2.31: a leaf attempt (no trace of its own) names where its
                    // visitorData came from, so the phone test says which visitor_id
                    // step worked. Composite attempts already carry it inside.
                    (if (streams.failureTrace == null)
                        streams.visitorDataSource.takeIf { it.isNotEmpty() }
                            ?.let { " [visitorData=$it]" } ?: ""
                    else "") +
                    // 0.2.34: a retried Android attempt names how many rounds
                    // ran, so the phone test says whether the retry fired.
                    (if (streams.failureTrace == null && streams.playerAttempts > 1)
                        " [tried ${streams.playerAttempts}x]"
                    else "")
            })
    }
}

internal fun YouTubeStreams.withFailureTrace(attempts: List<Pair<String, YouTubeStreams>>): YouTubeStreams {
    val trace = YouTubeFailureTrace.from(attempts)
    return copy(detail = trace.text, failureTrace = trace)
}

internal fun YouTubeStreams.noMediaDetail(): String =
    if (!videoHasAudio && playableHttpUrl(videoUrl) != null && playableHttpUrl(audioUrl) == null) {
        NO_DIRECT_AUDIO
    } else {
        NO_PLAYABLE_STREAMS
    }

internal data class YouTubePlaybackSource(
    val url: String,
    val companionAudioUrl: String? = null,
    val audioOnly: Boolean = false
)

internal fun YouTubeStreams.playbackSource(audioOnly: Boolean = false): YouTubePlaybackSource? {
    val audio = playableHttpUrl(audioUrl)
    val video = if (audioOnly) null else playableHttpUrl(videoUrl)
    return when {
        video == null -> audio?.let { YouTubePlaybackSource(it, audioOnly = true) }
        videoHasAudio -> YouTubePlaybackSource(video)
        // A video-only track needs a usable direct audio companion; never submit it silently.
        else -> audio?.let { YouTubePlaybackSource(video, companionAudioUrl = it) }
    }
}

/** Treat null, empty, relative and non-HTTP(S) URLs as absent; never rewrite a signed URL. */
internal fun playableHttpUrl(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val uri = try { URI(url) } catch (_: URISyntaxException) { return null }
    return url.takeIf {
        (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
            !uri.host.isNullOrEmpty() && uri.rawUserInfo == null
    }
}

private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

internal fun officialYouTubeWatchUrl(videoId: String): String? =
    if (VIDEO_ID.matches(videoId)) "https://www.youtube.com/watch?v=$videoId" else null
