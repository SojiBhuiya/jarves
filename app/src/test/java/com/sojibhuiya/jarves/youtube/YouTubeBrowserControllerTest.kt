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
 *
 * 0.2.39: none of that worked on the phone — the scripts still drove the
 * raw `<video>` element behind YouTube's back. Pause, resume, mute and
 * unmute now go through the player API (`#movie_player`), scroll scrolls
 * the real scrollable element, and the state is read back from the page.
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
    fun pauseScriptUsesThePlayerApiWithVideoFallback() {
        // 0.2.39: the raw element fought the player (it re-played a paused
        // video); pauseVideo() is the real pause, the element is fallback.
        assertTrue(BROWSER_PAUSE_SCRIPT.contains("movie_player"))
        assertTrue(BROWSER_PAUSE_SCRIPT.contains("pauseVideo"))
        assertTrue(BROWSER_PAUSE_SCRIPT.contains("v.pause()"))
    }

    @Test
    fun resumeScriptUsesThePlayerApiWithVideoFallback() {
        assertTrue(BROWSER_RESUME_SCRIPT.contains("movie_player"))
        assertTrue(BROWSER_RESUME_SCRIPT.contains("playVideo"))
        assertTrue(BROWSER_RESUME_SCRIPT.contains("v.play()"))
    }

    @Test
    fun muteScriptUsesThePlayerApiWithVideoFallback() {
        // 0.2.39: the 0.2.38 button click never landed on the phone's
        // mobile player, so the icon stayed crossed; p.mute() is the
        // player's own mute, and the icon follows it.
        assertTrue(BROWSER_MUTE_SCRIPT.contains("movie_player"))
        assertTrue(BROWSER_MUTE_SCRIPT.contains("p.mute()"))
        assertTrue(BROWSER_MUTE_SCRIPT.contains("v.muted=true"))
    }

    @Test
    fun unmuteScriptUnmutesAndForgetsTheMute() {
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.muted=false"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("window.__jarvesMuted=false"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.play()"))
    }

    @Test
    fun unmuteScriptUsesThePlayerApiWithVideoFallback() {
        // 0.2.39: same as mute — the player API, not the button, so the
        // icon follows the sound on the mobile player too.
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("movie_player"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("p.unMute()"))
        assertTrue(BROWSER_UNMUTE_SCRIPT.contains("v.muted=false"))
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
        // 0.2.79: no repeat, ads seeked to end, ducking scripts exist.
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("v.loop=false"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("st2!==0"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("v.currentTime=v.duration-0.1"))
        assertTrue(BROWSER_DUCK_SCRIPT.contains("setVolume(15)"))
        assertTrue(BROWSER_UNDUCK_SCRIPT.contains("__jarvesPrevVol"))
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
        // 0.0.131: 700 ms, single guarded loop, hand pause stays paused.
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("},700);"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("__jarvesLoop"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("addEventListener('pause'"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("__jarvesStartAt<15000"))
        assertTrue(BROWSER_AD_LOOP_SCRIPT.contains("playbackRate=16"))
    }

    @Test
    fun scrollScriptsScrollTheRealScrollableElement() {
        // 0.2.39: the 0.2.38 phone test could not scroll at all —
        // window.scrollBy is a no-op on YouTube's page, which scrolls
        // inside a container. The scripts scroll the document's own
        // scroller, or the element with the most content to scroll, by
        // most of one screen — never the window.
        assertFalse(BROWSER_SCROLL_DOWN_SCRIPT.contains("window.scrollBy"))
        assertFalse(BROWSER_SCROLL_UP_SCRIPT.contains("window.scrollBy"))
        assertTrue(BROWSER_SCROLL_DOWN_SCRIPT.contains("document.scrollingElement"))
        assertTrue(BROWSER_SCROLL_DOWN_SCRIPT.contains("scrollHeight"))
        assertTrue(BROWSER_SCROLL_DOWN_SCRIPT.contains("clientHeight*0.8"))
        assertTrue(BROWSER_SCROLL_UP_SCRIPT.contains("document.scrollingElement"))
        assertTrue(BROWSER_SCROLL_UP_SCRIPT.contains("scrollHeight"))
        assertTrue(BROWSER_SCROLL_UP_SCRIPT.contains("-e.clientHeight*0.8"))
    }

    @Test
    fun smallQualityScriptDropsQualityWhileSmall() {
        // 0.2.39: the small window stuttered because it decoded full
        // quality; the loop interval was never the bottleneck.
        assertTrue(BROWSER_SMALL_QUALITY_SCRIPT.contains("movie_player"))
        assertTrue(BROWSER_SMALL_QUALITY_SCRIPT.contains("setPlaybackQuality"))
        assertTrue(BROWSER_SMALL_QUALITY_SCRIPT.contains("'small'"))
    }

    @Test
    fun restoreQualityScriptLetsYouTubeChooseAgain() {
        assertTrue(BROWSER_RESTORE_QUALITY_SCRIPT.contains("movie_player"))
        assertTrue(BROWSER_RESTORE_QUALITY_SCRIPT.contains("setPlaybackQuality"))
        assertTrue(BROWSER_RESTORE_QUALITY_SCRIPT.contains("'default'"))
    }

    @Test
    fun playbackStateScriptReadsThePlayerFirst() {
        // 0.2.39: the read-back behind the honest pause/resume result —
        // the player API first, the video element as fallback.
        assertTrue(BROWSER_PLAYBACK_STATE_SCRIPT.contains("movie_player"))
        assertTrue(BROWSER_PLAYBACK_STATE_SCRIPT.contains("getPlayerState"))
        assertTrue(BROWSER_PLAYBACK_STATE_SCRIPT.contains("JSON.stringify"))
        assertTrue(BROWSER_PLAYBACK_STATE_SCRIPT.contains("paused"))
        assertTrue(BROWSER_PLAYBACK_STATE_SCRIPT.contains("muted"))
        assertTrue(BROWSER_PLAYBACK_STATE_SCRIPT.contains("querySelector('video')"))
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
        controller.playbackState {}
        controller.setSmallQuality()
        controller.restoreQuality()
        controller.startAdHandling()
    }
}
