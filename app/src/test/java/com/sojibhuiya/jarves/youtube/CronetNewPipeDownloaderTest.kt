package com.sojibhuiya.jarves.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.localization.Localization

class CronetNewPipeDownloaderTest {

    private fun postRequest(url: String, headers: Map<String, List<String>> = emptyMap()): Request =
        Request(
            "POST",
            url,
            headers,
            "{}".toByteArray(Charsets.UTF_8),
            Localization.DEFAULT,
            false
        )

    @Test
    fun `no session leaves the request headers unchanged`() {
        val headers = mergeAuthHeaders(
            mapOf("Content-Type" to listOf("application/json")),
            "https://youtubei.googleapis.com/youtubei/v1/player",
            { null }
        )
        assertEquals(listOf("application/json"), headers["Content-Type"])
        assertFalse(headers.containsKey("Cookie"))
        assertFalse(headers.containsKey("Authorization"))
        assertFalse(headers.containsKey("Origin"))
    }

    @Test
    fun `signed-in GAPIS request carries the GAPIS origin and SAPISIDHASH`() {
        // 0.2.33: the same merge OkHttpNewPipeDownloader.execute does — a bare
        // Cookie is ignored by InnerTube, the hash + origin is what counts.
        val headers = mergeAuthHeaders(
            mapOf("Content-Type" to listOf("application/json")),
            "https://youtubei.googleapis.com/youtubei/v1/player",
            { "SID=dummySid; SAPISID=AbC123xYz" }
        )
        assertTrue(headers["Cookie"]!!.single().contains("SID=dummySid"))
        assertTrue(headers["Cookie"]!!.single().contains("SAPISID=AbC123xYz"))
        assertTrue(headers["Authorization"]!!.single().startsWith("SAPISIDHASH "))
        assertEquals(listOf("https://youtubei.googleapis.com"), headers["Origin"])
        assertEquals(listOf("https://youtubei.googleapis.com"), headers["X-Origin"])
        assertEquals(listOf("0"), headers["X-Goog-AuthUser"])
    }

    @Test
    fun `signed-in www request carries the www origin`() {
        val headers = mergeAuthHeaders(
            emptyMap(),
            "https://www.youtube.com/youtubei/v1/player",
            { "SID=dummySid; SAPISID=AbC123xYz" }
        )
        assertEquals(listOf("https://www.youtube.com"), headers["Origin"])
        assertEquals(listOf("https://www.youtube.com"), headers["X-Origin"])
    }

    @Test
    fun `an existing Cookie header is kept and the session cookies are appended`() {
        val headers = mergeAuthHeaders(
            mapOf("Cookie" to listOf("CONSENT=YES+1")),
            "https://youtubei.googleapis.com/youtubei/v1/player",
            { "SID=dummySid; SAPISID=AbC123xYz" }
        )
        val cookie = headers["Cookie"]!!.single()
        assertTrue(cookie.contains("CONSENT=YES+1"))
        assertTrue(cookie.contains("SID=dummySid"))
        assertEquals(1, headers["Cookie"]!!.size)
    }
}
