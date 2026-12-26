package com.sojibhuiya.jarves.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkReaderTest {

    @Test
    fun extractsOgCaptionFromFacebookStyleHtml() {
        val html = """
            <html><head>
            <meta property="og:title" content="Reel by Someone">
            <meta property="og:description" content="এই ভিডিওতে যা বলা হয়েছে &amp; আরও">
            </head><body>Log in</body></html>
        """.trimIndent()
        val extracted = LinkReader.extract("https://www.facebook.com/reel/1", html)
        assertEquals("Reel by Someone", extracted.title)
        assertEquals("এই ভিডিওতে যা বলা হয়েছে & আরও", extracted.description)
    }

    @Test
    fun extractsMultipleUrlsAndStripsTrailingPunctuation() {
        assertEquals(
            listOf("https://facebook.com/reel/123", "https://youtu.be/abc"),
            LinkReader.extractUrls("Check this https://facebook.com/reel/123, and https://youtu.be/abc.")
        )
    }

    @Test
    fun leavesMessagesWithoutUrlsUnchanged() {
        assertEquals("hello there", LinkReader.readMessageWithAudio("hello there", ""))
    }

    @Test
    fun parsesTimedTextCaptions() {
        val xml = """<transcript><text start="0">হ্যালো &amp; স্বাগতম</text><text start="2">আজকের ভিডিও</text></transcript>"""
        assertEquals("হ্যালো & স্বাগতম আজকের ভিডিও", LinkReader.parseTimedText(xml))
    }

    @Test
    fun loginWallIsReportedHonestly() {
        val fetched = LinkReader.Fetched("https://www.facebook.com/login", 200, "<html>login</html>")
        val text = LinkReader.format(
            "https://www.facebook.com/share/r/abc/",
            fetched,
            LinkReader.Extracted("", "", "login"),
            ""
        )
        assertTrue(text.contains("login wall"))
        assertTrue(text.contains("Do not invent"))
    }

    @Test
    fun findsOgVideoMediaUrl() {
        val html = """<meta property="og:video" content="https://video.example/reel.mp4?a=1&amp;b=2">"""
        assertEquals("https://video.example/reel.mp4?a=1&b=2", LinkAudio.mediaUrl(html))
    }

    @Test
    fun findsFacebookPlayableUrl() {
        val html = """{"playable_url":"https:\/\/video.example\/x.mp4\u0026sig=1"}"""
        assertEquals("https://video.example/x.mp4&sig=1", LinkAudio.mediaUrl(html))
    }

    @Test
    fun noMediaUrlIsEmpty() {
        assertEquals("", LinkAudio.mediaUrl("<html><body>text only</body></html>"))
    }

    @Test
    fun heardTranscriptIsIncludedInFormat() {
        val fetched = LinkReader.Fetched("https://www.facebook.com/reel/1", 200, "<html></html>")
        val text = LinkReader.format(
            "https://www.facebook.com/reel/1", fetched,
            LinkReader.Extracted("Reel", "", ""), "",
            "TRANSCRIPT: হ্যালো\nMUSIC: no music\nSOUNDS: none"
        )
        assertTrue(text.contains("Heard from the video audio"))
        assertTrue(text.contains("হ্যালো"))
    }
}
