package com.sojibhuiya.jarves

import com.sojibhuiya.jarves.noor.capLinkContext
import com.sojibhuiya.jarves.noor.formatModelFailures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoorLinkReplyFormatTest {
    @Test fun linkContextIsCapped() {
        val capped = capLinkContext("x".repeat(20000))
        assertTrue(capped.length <= 6100)
        assertTrue(capped.contains("truncated"))
    }

    @Test fun controlCharsAreStripped() {
        assertEquals("ab\nc", capLinkContext("a\u0001b\nc"))
    }

    @Test fun firstErrorComesFirstWithin500() {
        val failures = listOf(
            "gemini-a: HTTP 400 (Invalid JSON payload received. Unknown name tools)",
            "gemini-b: HTTP 404 (not found)",
            "gemini-c: HTTP 429 (quota)"
        )
        val report = formatModelFailures(failures)
        assertTrue(report.length <= 500)
        assertTrue(report.indexOf("Invalid JSON") < report.indexOf("gemini-b"))
        assertFalse(report.contains("not found"))
    }
}
