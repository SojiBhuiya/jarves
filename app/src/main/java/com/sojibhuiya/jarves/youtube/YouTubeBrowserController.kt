package com.sojibhuiya.jarves.youtube

import android.webkit.WebView

/**
 * 0.2.36: voice control for Jarves' in-app browser player. The composable
 * attaches the WebView when it is created and detaches it when the browser
 * closes; every method is safe with nothing attached (the runner calls from
 * a background thread, so the script is posted to the WebView's thread).
 *
 * 0.2.37: the page loop also handles ads and the muted start — YouTube
 * starts autoplay muted, and video ads play before the song. The loop clicks
 * the skip button when it appears and mutes while an ad is showing; when no
 * ad is showing it unmutes, unless the user muted by voice (`window.__jarvesMuted`,
 * set by the mute/unmute scripts, so a deliberate mute is never undone).
 *
 * The scripts are plain strings so tests can check them without a WebView.
 */
class YouTubeBrowserController {
    private var webView: WebView? = null

    internal fun attach(webView: WebView) {
        this.webView = webView
    }

    internal fun detach() {
        webView = null
    }

    /** Pauses the video playing in the browser, if any. */
    fun pause() = runScript(BROWSER_PAUSE_SCRIPT)

    /** Resumes the video playing in the browser, if any. */
    fun resume() = runScript(BROWSER_RESUME_SCRIPT)

    /** Mutes or unmutes the video playing in the browser, if any. */
    fun setMuted(muted: Boolean) =
        runScript(if (muted) BROWSER_MUTE_SCRIPT else BROWSER_UNMUTE_SCRIPT)

    /**
     * Starts the page loop once the page has loaded: unmute when the video
     * plays, mute while an ad plays, and click the skip button when it
     * appears. The video element appears after the page does, so the loop
     * polls; it runs for the life of the page (the WebView is destroyed when
     * the browser closes), so mid-video ads are handled too.
     */
    internal fun startAdHandling() = runScript(BROWSER_AD_LOOP_SCRIPT)

    private fun runScript(script: String) {
        val view = webView ?: return
        view.post {
            // The page may have closed between the post and this run.
            if (webView !== view) return@post
            runCatching { view.evaluateJavascript(script, null) }
        }
    }
}

/** JavaScript run in the browser page; pure strings so tests can check them. */
internal const val BROWSER_PAUSE_SCRIPT =
    "var v=document.querySelector('video');if(v){v.pause();}"
internal const val BROWSER_RESUME_SCRIPT =
    "var v=document.querySelector('video');if(v){var p=v.play();if(p&&p.catch){p.catch(function(){});}}"
internal const val BROWSER_MUTE_SCRIPT =
    "var v=document.querySelector('video');if(v){window.__jarvesMuted=true;v.muted=true;}"
internal const val BROWSER_UNMUTE_SCRIPT =
    "var v=document.querySelector('video');if(v){window.__jarvesMuted=false;v.muted=false;var p=v.play();if(p&&p.catch){p.catch(function(){});}}"
internal const val BROWSER_AD_LOOP_SCRIPT =
    "setInterval(function(){var v=document.querySelector('video');if(v){" +
        "var s=document.querySelector('.ytp-ad-skip-button,.ytp-skip-ad-button,.ytp-ad-skip-button-modern');" +
        "if(s){s.click();}" +
        "var p=document.querySelector('#movie_player');" +
        "var ad=p&&(p.classList.contains('ad-showing')||p.classList.contains('ad-interrupting'));" +
        "if(ad){v.muted=true;}" +
        "else if(!window.__jarvesMuted){v.muted=false;var r=v.play();if(r&&r.catch){r.catch(function(){});}}" +
        "}},500);"
