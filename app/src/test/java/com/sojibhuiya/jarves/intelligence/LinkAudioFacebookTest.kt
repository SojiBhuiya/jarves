package com.sojibhuiya.jarves.intelligence

import org.junit.Assert.assertEquals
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
}
