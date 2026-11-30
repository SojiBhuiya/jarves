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
 * 0.2.38: pause is remembered too (`window.__jarvesPaused`) — the 0.2.37
 * phone test could not pause, because the loop called `v.play()` every
 * 500 ms and undid the pause within half a second. Mute and unmute now go
 * through YouTube's own mute button (`.ytp-mute-button`, or the
 * "Tap to unmute" overlay `.ytp-unmute`) so the player's mute icon stays
 * in sync with the sound — the 0.2.37 phone test showed the crossed
 * speaker icon while sound was playing, because the old scripts set
 * `v.muted` directly behind YouTube's back. The loop runs once a second
 * now (it was 500 ms) so the small floating window has less work to do.
 * Scroll, open-a-page and list/click links are here too, so Jarves can
 * use the browser the way Noor does.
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

    /** Scrolls the page down by most of one screen. */
    fun scrollDown() = runScript(BROWSER_SCROLL_DOWN_SCRIPT)

    /** Scrolls the page up by most of one screen. */
    fun scrollUp() = runScript(BROWSER_SCROLL_UP_SCRIPT)

    /** Opens a web page in the browser, if it is attached. */
    fun loadUrl(url: String) {
        val view = webView ?: return
        view.post {
            if (webView !== view) return@post
            runCatching { view.loadUrl(url) }
        }
    }

    /**
     * Lists the links and buttons on the page, for the model to pick from.
     * The found elements are kept in `window.__jarvesLinks` so [clickLink]
     * can click one by its number. The result arrives through [callback] as
     * the JSON string the WebView returns (a quoted JSON array, or null).
     */
    fun listLinks(callback: (String?) -> Unit) = evaluate(BROWSER_LIST_LINKS_SCRIPT, callback)

    /** Clicks the link or button [listLinks] found at [index], if any. */
    fun clickLink(index: Int) {
        if (index < 0) return
        runScript("var l=window.__jarvesLinks&&window.__jarvesLinks[$index];if(l){l.click();}")
    }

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

    private fun evaluate(script: String, callback: (String?) -> Unit) {
        val view = webView ?: return
        view.post {
            if (webView !== view) return@post
            runCatching { view.evaluateJavascript(script) { result -> callback(result) } }
        }
    }
}

/** JavaScript run in the browser page; pure strings so tests can check them. */
internal const val BROWSER_PAUSE_SCRIPT =
    "var v=document.querySelector('video');if(v){window.__jarvesPaused=true;v.pause();}"
internal const val BROWSER_RESUME_SCRIPT =
    "var v=document.querySelector('video');if(v){window.__jarvesPaused=false;var p=v.play();if(p&&p.catch){p.catch(function(){});}}"
// 0.2.38: mute through YouTube's own mute button when it is there, so the
// player's mute icon follows the sound; direct `v.muted` only as a fallback.
internal const val BROWSER_MUTE_SCRIPT =
    "var v=document.querySelector('video');if(v){window.__jarvesMuted=true;var b=document.querySelector('.ytp-mute-button');if(b&&!v.muted){b.click();}else{v.muted=true;}}"
internal const val BROWSER_UNMUTE_SCRIPT =
    "var v=document.querySelector('video');if(v){window.__jarvesMuted=false;var u=document.querySelector('.ytp-unmute');if(u){u.click();}else{var b=document.querySelector('.ytp-mute-button');if(b&&v.muted){b.click();}else{v.muted=false;}}if(!window.__jarvesPaused){var p=v.play();if(p&&p.catch){p.catch(function(){});}}}"
internal const val BROWSER_SCROLL_DOWN_SCRIPT =
    "window.scrollBy({top:window.innerHeight*0.8,behavior:'smooth'});"
internal const val BROWSER_SCROLL_UP_SCRIPT =
    "window.scrollBy({top:-window.innerHeight*0.8,behavior:'smooth'});"
internal const val BROWSER_LIST_LINKS_SCRIPT =
    "var els=[];var all=document.querySelectorAll('a,button');for(var i=0;i<all.length&&els.length<30;i++){var e=all[i];var t=(e.innerText||'').trim();if(!t)continue;var r=e.getBoundingClientRect();if(r.width<2||r.height<2)continue;els.push(e);}window.__jarvesLinks=els;JSON.stringify(els.map(function(e,i){return {i:i,t:(e.innerText||'').trim().slice(0,60),tag:e.tagName.toLowerCase()};}))"
internal const val BROWSER_AD_LOOP_SCRIPT =
    "setInterval(function(){var v=document.querySelector('video');if(v){" +
        "var s=document.querySelector('.ytp-ad-skip-button,.ytp-skip-ad-button,.ytp-ad-skip-button-modern');" +
        "if(s){s.click();}" +
        "var p=document.querySelector('#movie_player');" +
        "var ad=p&&(p.classList.contains('ad-showing')||p.classList.contains('ad-interrupting'));" +
        "var b=document.querySelector('.ytp-mute-button');" +
        "if(ad){if(!v.muted){if(b){b.click();}else{v.muted=true;}}}" +
        "else if(!window.__jarvesMuted){if(v.muted){var u=document.querySelector('.ytp-unmute');if(u){u.click();}else if(b){b.click();}else{v.muted=false;}}if(!window.__jarvesPaused){var r=v.play();if(r&&r.catch){r.catch(function(){});}}}" +
        "}},1000);"
