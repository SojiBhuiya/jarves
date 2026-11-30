package com.sojibhuiya.jarves.youtube

/**
 * A video that could not be opened in the in-app browser player. Safe to
 * display; never holds a stream URL.
 *
 * 0.2.37: the own player is gone, so the only failure left is an unusable
 * video id — the browser cannot open it, and the failure dialog says so.
 */
data class YouTubePlaybackIssue(
    val videoId: String,
    /** Short, secret-free technical detail for diagnostics only. */
    val diagnostic: String
) {
    val message: String get() = "ভিডিওটি খোলা যায়নি"
}

private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

internal fun officialYouTubeWatchUrl(videoId: String): String? =
    if (VIDEO_ID.matches(videoId)) "https://www.youtube.com/watch?v=$videoId" else null
