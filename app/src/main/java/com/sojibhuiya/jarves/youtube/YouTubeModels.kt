package com.sojibhuiya.jarves.youtube

/**
 * Why a YouTube search did not produce a result. Never contains anything secret.
 *
 * 0.2.37: the own player is gone — videos play in the in-app browser — so
 * the player-only failure (REFUSED) and the resolved-stream types are gone
 * with it. Search is the only YouTube call the app still makes.
 */
enum class YouTubeFailure {
    /** No API key is saved yet. */
    NO_KEY,

    /** Socket/DNS/TLS problem, or the search timed out. */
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
    INTERNAL
}

/** One video from a search. Durations come from `videos.list`. */
data class YouTubeVideo(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val publishedAt: String = "",
    val thumbnailUrl: String = "",
    /** Seconds, when known. */
    val durationSeconds: Long? = null,
    // 0.0.131: evidence for telling a real official upload from a fake
    // "Official" channel — never the word alone.
    val channelId: String = "",
    val description: String = "",
    val viewCount: Long? = null,
    val subscriberCount: Long? = null
)

data class YouTubeSearchResult(
    val videos: List<YouTubeVideo> = emptyList(),
    val failure: YouTubeFailure? = null,
    val statusCode: Int = 0,
    /** Short, secret-free technical detail for diagnostics only. */
    val detail: String = ""
)
