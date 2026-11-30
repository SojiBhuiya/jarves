package com.sojibhuiya.jarves.youtube

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.36: the browser player's voice-control scripts. Only the pure scripts
 * are tested — the WebView itself cannot run on the JVM.
 *
 * 0.2.37: the page loop also handles ads and the muted start, and a voice
 * mute is remembered so the loop never undoes it.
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
    fun muteScriptMutesAndRemembersIt() {
        assertTrue(BROWSER_MUTE_SCRIPT.contains("v.muted=true"))
        assertTrue(BROWSER_MUTE_SCRIPT.contains("window.__jarvesMuted=true"))
    }

    @Test
    fun unmuteScriptUnmutesAndForgetsTheMute() {
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.muted=false"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("window.__jarvesMuted=false"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.play()"))
    }

    @Test
    fun adLoopSkipsAdsAndMutesOnlyWhileAnAdPlays() {
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("setInterval"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains(".ytp-ad-skip-button"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains(".ytp-skip-ad-button"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains(".ytp-ad-skip-button-modern"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("s.click()"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("ad-showing"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("ad-interrupting"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("v.muted=true"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("v.muted=false"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("v.play()"))
        // A deliberate voice mute must survive the loop.
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("!window.__jarvesMuted"))
        // The loop runs for the life of the page (mid-video ads too), so it
        // never stops itself.
        assertFalse(BROWSER_AD_LOOP_SCRIPT.contains("clearInterval"))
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
        controller.startAdHandling()
    }
}
