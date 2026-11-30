package com.sojibhuiya.jarves.youtube

/** Why a YouTube search or stream lookup did not produce a result. Never contains anything secret. */
enum class YouTubeFailure {
    /** No API key is saved yet. */
    NO_KEY,

    /** Socket/DNS/TLS problem, or the extractor timed out. */
    NETWORK,

    /** The key or project was not accepted. */
    AUTH,

    /** The daily search quota (100 searches) is used up. */
    QUOTA,

    /** The search ran but nothing matched. */
    EMPTY,

    /** Any other non-2xx response. */
    HTTP,

    /** The app failed to read a response it should have understood. */
    INTERNAL,

    /** The player endpoint explicitly requires sign-in or returned a bot check. */
    REFUSED
}

/** One video from a search. Durations come from `videos.list` (or the stream resolver). */
data class YouTubeVideo(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val publishedAt: String = "",
    val thumbnailUrl: String = "",
    /** Seconds, when known. */
    val durationSeconds: Long? = null
)

data class YouTubeSearchResult(
    val videos: List<YouTubeVideo> = emptyList(),
    val failure: YouTubeFailure? = null,
    val statusCode: Int = 0,
    /** Short, secret-free technical detail for diagnostics only. */
    val detail: String = ""
)

/** Resolved playback URLs for one video. */
data class YouTubeStreams(
    val videoId: String,
    val title: String = "",
    val durationSeconds: Long? = null,
    /** Best video stream; it can be muxed or video-only. */
    val videoUrl: String? = null,
    /** Best audio-only stream, also used with a separate video track. */
    val audioUrl: String? = null,
    /** Every muxed (audio included) video option, best first — used for quality stepping. */
    val videoOptions: List<StreamCandidate> = emptyList(),
    val failure: YouTubeFailure? = null,
    /** Candidate diagnostic code; never display this string without checking the allowlist. */
    val detail: String = "",
    /** Which attempt produced this result (e.g. "visionOS", "visionOS-retry", "android"). */
    val source: String = "visionOS",
    /**
     * 0.2.31: where the Android attempt's visitorData came from — "gapis",
     * "www", or "missing". Empty for non-Android attempts. The failure trace
     * names it, so the next phone test says exactly which visitor_id step worked.
     */
    val visitorDataSource: String = "",
    /**
     * 0.2.34: how many player rounds the Android client tried for this
     * result (1 when the first round played, or when the failure was not a
     * refusal). The failure trace names it, so the phone test says whether
     * the retry ran.
     */
    val playerAttempts: Int = 1,
    /** Whether the selected [videoUrl] already contains an audio track. */
    val videoHasAudio: Boolean = true,
    /** Combined attempt summary built by the diagnostic allowlist, not supplied as raw text. */
    internal val failureTrace: YouTubeFailureTrace? = null
)

/**
 * One stream candidate, in the app's own terms, so picking is pure and unit-testable
 * without NewPipe types.
 */
data class StreamCandidate(
    val url: String,
    /** Video height in pixels (0 for audio-only). */
    val height: Int = 0,
    val bitrate: Int = 0,
    val hasAudio: Boolean = false
)
