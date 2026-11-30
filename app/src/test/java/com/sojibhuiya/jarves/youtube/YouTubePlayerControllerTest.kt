package com.sojibhuiya.jarves.youtube

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `playback exception names its stable error code`() {
        // 0.2.34: ERROR_CODE_IO_NETWORK_UNAVAILABLE does not exist in this
        // Media3 version (the 0.2.34 build failed on it) — the connection
        // failure code is the one to use.
        val error = PlaybackException(
            "network",
            null,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        )
        val issue = media3PlaybackIssue(
            "abc123", "android", error, positionMs = 5_000L
        )
        assertTrue(issue.diagnostic.contains("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"))
        assertTrue(issue.diagnostic.endsWith("@ 5s"))
    }
}
