package com.sojibhuiya.jarves.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class YouTubePlayerControllerTest {

    @Test
    fun `player issue names where the video stopped`() {
        // 0.2.34: the 0.2.33 phone test played 12 s then stopped, and the
        // diagnostics could not say where — the position rides on the issue.
        val issue = media3PlaybackIssue(
            "abc123", "android", RuntimeException("x"), positionMs = 12_000L
        )
        assertEquals(YouTubePlaybackIssue.Kind.PLAYER, issue.kind)
        assertEquals(
            "Media3 [android]: submission / RuntimeException @ 12s",
            issue.diagnostic
        )
    }

    @Test
    fun `player issue without a position has no suffix`() {
        val issue = media3PlaybackIssue("abc123", "android", RuntimeException("x"))
        assertEquals(
            "Media3 [android]: submission / RuntimeException",
            issue.diagnostic
        )
        assertFalse(issue.diagnostic.contains("@"))
    }
}
