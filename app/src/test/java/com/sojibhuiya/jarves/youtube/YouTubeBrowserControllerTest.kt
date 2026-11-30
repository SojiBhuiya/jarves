package com.sojibhuiya.jarves.youtube

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.36: the browser player's voice-control scripts. Only the pure scripts
 * are tested — the WebView itself cannot run on the JVM.
 */
class YouTubeBrowserControllerTest {

    @Test
    fun pauseScriptPausesTheVideoElement() {
        assertTrue(BROWSER_PAUSE_SCRIPT.contains("querySelector('video')"))
        assertTrue(BROWSER_PAUSE_SCRIPT.contains("v.pause()"))
    }

    @Test
    fun resumeScriptPlaysTheVideoElement() {
        assertTrue(BROWSER_RESUME_SCRIPT.contains("querySelector('video')"))
        assertTrue(BROWSER_RESUME_SCRIPT.contains("v.play()"))
    }

    @Test
    fun muteScriptMutesAndUnmuteScriptUnmutes() {
        assertTrue(BROWSER_MUTE_SCRIPT.contains("v.muted=true"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.muted=false"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.play()"))
    }

    @Test
    fun unmuteOnLoadWaitsForTheVideoThenUnmutesAndPlays() {
        assertTrue(BROWSER_UNMUTE_ON_LOAD_SCRIPT.contains("setInterval"))
        assertTrue(BROWSER_UNMUTE_ON_LOAD_SCRIPT.contains("v.muted=false"))
        assertTrue(BROWSER_UNMUTE_ON_LOAD_SCRIPT.contains("v.play()"))
        assertTrue(BROWSER_UNMUTE_ON_LOAD_SCRIPT.contains("clearInterval"))
    }

    @Test
    fun controllerMethodsAreSafeWithNoPageAttached() {
        // The runner calls these from a background thread; with no WebView
        // attached they must do nothing, not throw.
        val controller = YouTubeBrowserController()
        controller.pause()
        controller.resume()
        controller.setMuted(true)
        controller.setMuted(false)
        controller.unmuteOnLoad()
    }
}
