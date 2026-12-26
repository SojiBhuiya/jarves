package com.sojibhuiya.jarves.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseAtomTest {

    private val feed = """
        <?xml version="1.0" encoding="UTF-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom">
          <entry>
            <id>tag:github.com,2008:Repository/1/v0.0.113</id>
            <updated>2026-12-26T14:20:04Z</updated>
            <link rel="alternate" type="text/html" href="https://github.com/SojiBhuiya/jarves/releases/tag/v0.0.113"/>
            <title>Jarves 0.0.113</title>
            <content type="html">&lt;p&gt;Jarves 0.0.113 (versionCode 117)&lt;/p&gt;
            &lt;p&gt;Stale bullet. Release versionCode: 110.&lt;/p&gt;</content>
          </entry>
          <entry>
            <updated>2026-12-26T10:00:00Z</updated>
            <link rel="alternate" type="text/html" href="https://github.com/SojiBhuiya/jarves/releases/tag/v0.0.112"/>
            <title>Jarves 0.0.112</title>
            <content type="html">&lt;p&gt;Jarves 0.0.112 (versionCode 116)&lt;/p&gt;</content>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun parsesTagVersionAndVersionCode() {
        val releases = ReleaseAtom.parse(feed)
        assertEquals(2, releases.size)
        val latest = ReleaseJson.latest(releases)!!
        assertEquals("v0.0.113", latest.tagName)
        assertEquals("0.0.113", latest.versionName)
        // Largest stated code wins over the stale bullet.
        assertEquals(117L, latest.versionCode)
    }

    @Test
    fun buildsDirectAssetUrls() {
        val latest = ReleaseAtom.parse(feed).first()
        assertEquals(
            "https://github.com/SojiBhuiya/jarves/releases/download/v0.0.113/jarves-0.0.113.apk",
            latest.apkUrl
        )
        assertEquals(latest.apkUrl + ".sha256", latest.checksumUrl)
        assertEquals("jarves-0.0.113.apk", latest.apkName)
    }

    @Test
    fun emptyOrGarbageFeedParsesToNothing() {
        assertTrue(ReleaseAtom.parse("").isEmpty())
        assertTrue(ReleaseAtom.parse("<feed></feed>").isEmpty())
        assertTrue(ReleaseAtom.parse("not xml at all").isEmpty())
    }
}
