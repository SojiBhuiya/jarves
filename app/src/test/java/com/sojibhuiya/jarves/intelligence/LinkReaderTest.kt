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
}
