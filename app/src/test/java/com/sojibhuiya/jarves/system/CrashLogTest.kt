package com.sojibhuiya.jarves.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {

    @Test
    fun `crash summary keeps the app frame and never the message`() {
        // 0.2.34: only the exception class and the top app frame are kept —
        // never a message, which could carry anything.
        val error = RuntimeException("secret message")
        error.stackTrace = arrayOf(
            StackTraceElement("android.os.Handler", "dispatchMessage", "Handler.java", 100),
            StackTraceElement(
                "com.sojibhuiya.jarves.youtube.YouTubePlayerController",
                "play",
                "YouTubePlayerController.kt",
                42
            )
        )
        val summary = crashSummary("2026-11-30 14:05:22", "main", error)
        assertEquals(
            "2026-11-30 14:05:22 | main | RuntimeException | " +
                "com.sojibhuiya.jarves.youtube.YouTubePlayerController.play",
            summary
        )
        assertFalse(summary.contains("secret"))
    }

    @Test
    fun `crash summary falls back to the first frame without an app frame`() {
        val error = IllegalStateException("x")
        error.stackTrace = arrayOf(
            StackTraceElement("android.os.Looper", "loop", "Looper.java", 200)
        )
        val summary = crashSummary("2026-11-30 14:05:22", "main", error)
        assertEquals(
            "2026-11-30 14:05:22 | main | IllegalStateException | android.os.Looper.loop",
            summary
        )
    }

    @Test
    fun `crash summary with no frames says unknown`() {
        val error = RuntimeException("x")
        error.stackTrace = emptyArray()
        val summary = crashSummary("2026-11-30 14:05:22", "main", error)
        assertTrue(summary.endsWith(" | unknown"))
    }

    @Test
    fun `playback error line is timestamp plus the sanitized diagnostic`() {
        assertEquals(
            "2026-11-30 14:05:22 | Media3 [android]: submission / RuntimeException @ 12s",
            playbackErrorLine(
                "2026-11-30 14:05:22",
                "Media3 [android]: submission / RuntimeException @ 12s"
            )
        )
    }
}
