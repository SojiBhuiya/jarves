package com.sojibhuiya.jarves.youtube

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.35: the browser player's ad filter. Only the pure [isAdRequestUrl] is
 * tested — the WebView itself cannot run on the JVM.
 */
class YouTubeAdBlockerTest {

    @Test
    fun blocksKnownAdHosts() {
        assertTrue(isAdRequestUrl("https://googleads.g.doubleclick.net/pagead/id"))
        assertTrue(isAdRequestUrl("https://www.doubleclick.net/adi/test"))
        assertTrue(isAdRequestUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(isAdRequestUrl("https://www.googleadservices.com/pagead/conversion/123"))
        assertTrue(isAdRequestUrl("https://imasdk.googleapis.com/js/sdkloader/ima3.js"))
        assertTrue(isAdRequestUrl("https://www.google-analytics.com/collect?v=1"))
        assertTrue(isAdRequestUrl("https://www.googletagmanager.com/gtag/js?id=G-1"))
    }

    @Test
    fun blocksYouTubeAdBeacons() {
        assertTrue(isAdRequestUrl("https://www.youtube.com/api/stats/ads?ad=1"))
        assertTrue(isAdRequestUrl("https://www.youtube.com/ptracking?video_id=abc"))
    }

    @Test
    fun hostMatchIsCaseInsensitive() {
        assertTrue(isAdRequestUrl("https://PAGEAD2.GOOGLESYNDICATION.COM/pagead/js/adsbygoogle.js"))
    }

    @Test
    fun neverBlocksPlaybackUrls() {
        assertFalse(isAdRequestUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(isAdRequestUrl("https://www.youtube.com/youtubei/v1/player?prettyPrint=false"))
        assertFalse(isAdRequestUrl("https://www.youtube.com/embed/dQw4w9WgXcQ"))
        assertFalse(isAdRequestUrl("https://rr1---sn-abc123.googlevideo.com/videoplayback?expire=1"))
        assertFalse(isAdRequestUrl("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"))
        // Playback telemetry, not an ad.
        assertFalse(isAdRequestUrl("https://www.youtube.com/api/stats/watchtime?v=dQw4w9WgXcQ"))
    }

    @Test
    fun emptyOrMalformedUrlsAreNotBlocked() {
        assertFalse(isAdRequestUrl(""))
        assertFalse(isAdRequestUrl("not a url"))
    }
}
