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
 *
 * 0.2.38: pause is remembered too, mute/unmute go through YouTube's own
 * mute button so the player's mute icon stays in sync, the loop runs once
 * a second, and scroll / list-links scripts are here.
 */
class YouTubeBrowserControllerTest {

    @Test
    fun pauseScriptPausesTheVideoElement() {
        assertTrue(BROWSER_PAUSE_SCRIPT.contains("querySelector('video')"))
        assertTrue(BROWSER_PAUSE_SCRIPT.contains("v.pause()"))
    }

    @Test
    fun pauseScriptRemembersThePause() {
        // 0.2.38: the 0.2.37 phone test could not pause — the loop called
        // v.play() every 500 ms and undid it. The pause flag is what the
        // loop now respects.
        assertTrue(BROWSER_PAUSE_SCRIPT.contains("window.__jarvesPaused=true"))
    }

    @Test
    fun resumeScriptPlaysTheVideoElement() {
        assertTrue(BROWSER_RESUME_SCRIPT.contains("querySelector('video')"))
        assertTrue(BROWSER_RESUME_SCRIPT.contains("v.play()"))
    }

    @Test
    fun resumeScriptForgetsThePause() {
        assertTrue(BROWSER_RESUME_SCRIPT.contains("window.__jarvesPaused=false"))
    }

    @Test
    fun muteScriptMutesAndRemembersIt() {
        assertTrue(BROWSER_MUTE_SCRIPT.contains("v.muted=true"))
        assertTrue(BROWSER_MUTE_SCRIPT.contains("window.__jarvesMuted=true"))
    }

    @Test
    fun muteScriptUsesYouTubesOwnMuteButton() {
        // 0.2.38: clicking YouTube's button keeps the player's mute icon in
        // sync; direct v.muted is only the fallback.
        assertTrue(BROWSER_MUTE_SCRIPT.contains(".ytp-mute-button"))
        assertTrue(BROWSER_MUTE_SCRIPT.contains("b.click()"))
    }

    @Test
    fun unmuteScriptUnmutesAndForgetsTheMute() {
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.muted=false"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("window.__jarvesMuted=false"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.play()"))
    }

    @Test
    fun unmuteScriptUsesTheUnmuteOverlayAndTheMuteButton() {
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains(".ytp-unmute"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains(".ytp-mute-button"))
    }

    @Test
    fun unmuteScriptDoesNotPlayWhenPaused() {
        // Unmuting a paused video must not resume it.
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("!window.__jarvesPaused"))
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
    fun adLoopNeverPlaysWhenPaused() {
        // 0.2.38: the pause fix — the loop must not undo a voice pause.
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("!window.__jarvesPaused"))
    }

    @Test
    fun adLoopRunsOnceASecond() {
        // 0.2.38: lighter on the small floating window (was 500 ms).
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("}},1000);"))
    }

    @Test
    fun scrollScriptsScrollByMostOfOneScreen() {
        assertTrue(BROWSER_SCROLL_DOWN_SCRIPT.contains("window.scrollBy"))
        assertTrue(BROWSER_SCROLL_DOWN_SCRIPT.contains("window.innerHeight*0.8"))
        assertTrue(BROWSER_SCROLL_UP_SCRIPT.contains("window.scrollBy"))
        assertTrue(BROWSER_SCROLL_UP_SCRIPT.contains("-window.innerHeight*0.8"))
    }

    @Test
    fun listLinksScriptCollectsVisibleLinksAndButtons() {
        assertTrue(BROWSER_LIST_LINKS_SCRIPT.contains("querySelectorAll('a,button')"))
        assertTrue(BROWSER_LIST_LINKS_SCRIPT.contains("window.__jarvesLinks"))
        assertTrue(BROWSER_LIST_LINKS_SCRIPT.contains("JSON.stringify"))
        assertTrue(BROWSER_LIST_LINKS_SCRIPT.contains("getBoundingClientRect"))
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
        controller.scrollDown()
        controller.scrollUp()
        controller.loadUrl("https://github.com")
        controller.clickLink(0)
        controller.clickLink(-1)
        controller.listLinks {}
        controller.startAdHandling()
    }
}
