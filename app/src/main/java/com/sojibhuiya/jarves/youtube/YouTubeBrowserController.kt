package com.sojibhuiya.jarves.youtube

import android.webkit.WebView

/**
 * 0.2.36: voice control for Jarves' in-app browser player. The composable
 * attaches the WebView when it is created and detaches it when the browser
 * closes; every method is safe with nothing attached (the runner calls from
 * a background thread, so the script is posted to the WebView's thread).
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
     * Unmutes the video once the page has loaded — YouTube starts autoplay
     * muted, and the user asked for sound as soon as it plays. Polls for the
     * video element because the player appears after the page does.
     */
    internal fun unmuteOnLoad() = runScript(BROWSER_UNMUTE_ON_LOAD_SCRIPT)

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
    "var v=document.querySelector('video');if(v){v.muted=true;}"
internal const val BROWSER_UNMUTE_SCRIPT =
    "var v=document.querySelector('video');if(v){v.muted=false;var p=v.play();if(p&&p.catch){p.catch(function(){});}}"
internal const val BROWSER_UNMUTE_ON_LOAD_SCRIPT =
    "(function(){var t=setInterval(function(){var v=document.querySelector('video');" +
        "if(v){v.muted=false;var p=v.play();if(p&&p.catch){p.catch(function(){});}" +
        "clearInterval(t);}},500);setTimeout(function(){clearInterval(t);},10000);})();"
