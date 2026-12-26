package com.sojibhuiya.jarves.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkAudioFacebookTest {
    @Test fun playableUrlUnescaped() {
        val html = """{"playable_url":"https:\/\/video.xx.fbcdn.net\/v\/abc.mp4?x=1\u0026y=2"}"""
        assertEquals("https://video.xx.fbcdn.net/v/abc.mp4?x=1&y=2", LinkAudio.mediaUrl(html))
    }
    @Test fun browserNativeSdFallback() {
        val html = """{"browser_native_sd_url":"https://video.xx.fbcdn.net/sd.mp4"}"""
        assertTrue(LinkAudio.mediaUrl(html).endsWith("sd.mp4"))
    }
    @Test fun instagramVideoVersions() {
        val html = """{"video_versions":[{"type":101,"url":"https:\/\/scontent.cdninstagram.com\/v\/abc.mp4?x=1\u0026y=2"}]}"""
        assertEquals("https://scontent.cdninstagram.com/v/abc.mp4?x=1&y=2", LinkAudio.mediaUrl(html))
    }
    @Test fun ogOnlyPageHasNoMedia() {
        val html = """<meta property="og:title" content="Sikandar Aur Liza ki World">"""
        assertEquals("", LinkAudio.mediaUrl(html))
    }
    @Test fun facebookVariants() {
        val v = LinkReader.facebookVariants("https://www.facebook.com/reel/123?x=1")
        assertEquals(listOf("https://m.facebook.com/reel/123?x=1", "https://mbasic.facebook.com/reel/123?x=1"), v)
    }
    @Test fun formatReportsAudioRoute() {
        val fetched = LinkReader.Fetched("https://www.facebook.com/reel/123", 200, "<html></html>")
        val out = LinkReader.format("https://www.facebook.com/share/r/abc", fetched,
            LinkReader.Extracted("Sikandar Aur Liza ki World", "caption", ""), "", "",
            "could not retrieve video audio (crawler: no media URL in page).")
        assertTrue(out.contains("Audio route:"))
        assertTrue(out.contains("do not invent"))
    }
    @Test fun facebookCanonicalVariants() {
        val v = LinkAudio.facebookCanonicalVariants("https://www.facebook.com/reel/123456")
        assertTrue(v.contains("https://www.facebook.com/watch/?v=123456"))
        assertTrue(v.contains("https://m.facebook.com/reel/123456"))
        assertEquals(emptyList<String>(), LinkAudio.facebookCanonicalVariants("https://example.com/reel/1"))
    }

    @Test fun embedUrlsAndStrip() {
        assertTrue(LinkAudio.embedUrls("https://www.facebook.com/reel/123")[0].contains("plugins/video.php?href="))
        assertEquals("https://www.instagram.com/reel/ABC123/embed/captioned/",
            LinkAudio.embedUrls("https://www.instagram.com/reel/ABC123/")[0])
        assertEquals("https://x.fbcdn.net/v.mp4?a=1",
            LinkAudio.stripByteRange("https://x.fbcdn.net/v.mp4?bytestart=0&byteend=99&a=1"))
    }
    @Test fun dashManifestBaseUrl() {
        val html = "{\"dash_manifest\":\"<MPD><BaseURL>https://video.fbcdn.net/a.mp4?x=1&amp;y=2</BaseURL></MPD>\"}"
        assertEquals("https://video.fbcdn.net/a.mp4?x=1&y=2", LinkAudio.mediaUrl(html))
    }

    @Test fun cleanUserAgentStripsWebViewMarkers() {
        val raw = "Mozilla/5.0 (Linux; Android 13; SM-S918B Build/TP1A; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0 Mobile Safari/537.36"
        val ua = LinkAudio.cleanUserAgent(raw)
        assertFalse(ua.contains("; wv"))
        assertFalse(ua.contains("Version/4.0"))
        assertTrue(ua.contains("Chrome/120.0"))
    }
    @Test fun reelVisibleUrlsMThenWww() {
        assertEquals(
            listOf("https://m.facebook.com/reel/123", "https://www.facebook.com/reel/123"),
            LinkAudio.reelVisibleUrls("https://www.facebook.com/reel/123"))
        assertEquals(listOf("https://example.com/x"),
            LinkAudio.reelVisibleUrls("https://example.com/x"))
    }
    @Test fun loginCookieFlagsNamesOnly() {
        assertEquals("c_user=yes xs=yes",
            LinkAudio.loginCookieFlags("datr=abc; c_user=123; xs=secret"))
        assertEquals("c_user=no xs=no", LinkAudio.loginCookieFlags("datr=abc"))
        assertEquals("c_user=no xs=no", LinkAudio.loginCookieFlags(null))
    }
    @Test fun cdnMediaCapturePattern() {
        assertTrue(LinkAudio.isCdnMediaUrl("https://video.xx.fbcdn.net/v/a.mp4?x=1"))
        assertTrue(LinkAudio.isCdnMediaUrl("https://scontent.xx.fbcdn.net/v/a.mpd"))
        assertTrue(LinkAudio.isCdnMediaUrl("https://video.fbcdn.net/v/seg.m4s"))
        assertTrue(LinkAudio.isCdnMediaUrl("https://scontent.cdninstagram.com/v/video_mp4/1"))
        assertFalse(LinkAudio.isCdnMediaUrl("https://www.facebook.com/reel/123"))
        assertFalse(LinkAudio.isCdnMediaUrl("https://video.fbcdn.net/pic.jpg"))
    }
    @Test fun loginWallAndRebuildHttps() {
        assertTrue(LinkAudio.isLoginWall("https://m.facebook.com/login/?next=reel"))
        assertTrue(LinkAudio.isLoginWall("https://www.facebook.com/checkpoint/123"))
        assertFalse(LinkAudio.isLoginWall("https://m.facebook.com/reel/123"))
        assertEquals("https://www.facebook.com/watch/123",
            LinkAudio.rebuildHttpsUrl("fb://watch/123"))
        assertEquals("https://www.facebook.com/reel/123",
            LinkAudio.rebuildHttpsUrl("intent://www.facebook.com/reel/123#Intent;scheme=https;end"))
        assertEquals("", LinkAudio.rebuildHttpsUrl("tel:123"))
    }
    @Test fun facebookFullscreenDeepLinkBecomesWatchUrl() {
        assertEquals("https://www.facebook.com/watch/?v=1664635578737523",
            LinkAudio.rebuildHttpsUrl(
                "fb://fullscreen_video/1664635578737523?loop=false&wtsid=wt_test"))
        assertEquals("https://www.facebook.com/watch/?v=123",
            LinkAudio.rebuildHttpsUrl("fbapi://fullscreen_video/123"))
        assertEquals("", LinkAudio.rebuildHttpsUrl("fb://fullscreen_video/not-an-id"))
    }
    @Test fun socialPagesUseBrowserUaWithoutChangingOtherPages() {
        val socialUa = LinkAudio.userAgentForUrl(
            "https://www.facebook.com/reel/1664635578737523", "ordinary-webview-ua")
        assertTrue(socialUa.contains("Windows NT"))
        assertFalse(socialUa.contains("Android"))
        assertFalse(socialUa.contains("Mobile"))
        assertEquals(socialUa, LinkAudio.userAgentForUrl(
            "https://video.xx.fbcdn.net/v/reel.mp4", "ordinary-webview-ua"))
        assertEquals("ordinary-webview-ua",
            LinkAudio.userAgentForUrl("https://www.youtube.com/watch?v=1", "ordinary-webview-ua"))
        assertEquals("ordinary-webview-ua", LinkAudio.userAgentForUrl(
            "https://example.com/?next=facebook.com", "ordinary-webview-ua"))
    }
}
