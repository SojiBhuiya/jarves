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
 * 0.2.39: none of the 0.2.38 fixes worked on the phone — the scripts still
 * drove the raw `<video>` element behind YouTube's back, and YouTube's own
 * player fought them (it re-played a paused video, and the mute icon never
 * updated). Pause, resume, mute and unmute now go through YouTube's own
 * player API (`#movie_player`: pauseVideo/playVideo/mute/unMute); the raw
 * element is only the fallback when the player object is absent. Scroll
 * now scrolls the real scrollable element — `window.scrollBy` was a no-op
 * on YouTube's page, which scrolls inside a container. [playbackState]
 * reads the real state back from the page, so a pause that did not happen
 * can no longer be reported as done. [setSmallQuality] drops the quality
 * while the window is small — the small window stuttered because it
 * decoded full quality, not because of the loop interval.
 *
 * The scripts are plain strings so tests can check them without a WebView.
 */
class YouTubeBrowserController {
    private var webView: WebView? = null
    // 0.0.131: warm browser — closing the window keeps the WebView alive
    // (paused, detached) so the next song does not start from zero.
    internal var warmWebView: WebView? = null
    // 0.0.115/0.0.116: network capture of CDN media requests
    // (fbcdn/scontent/cdninstagram .mp4/.mpd/.m4s/video_mp4) with the
    // request header NAMES (values, incl. any cookie, never recorded),
    // plus a navigation event log for link-audio diagnostics.
    val capturedMedia = java.util.Collections.synchronizedList(mutableListOf<String>())
    val capturedHeaderNames = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    val navEvents = java.util.Collections.synchronizedList(mutableListOf<String>())
    fun clearCaptured() {
        capturedMedia.clear(); capturedHeaderNames.clear(); navEvents.clear()
    }
    fun logEvent(event: String) {
        synchronized(navEvents) { if (navEvents.size < 40) navEvents.add(event.take(160)) }
    }
    fun capture(url: String, headers: Map<String, String> = emptyMap()) {
        if (com.sojibhuiya.jarves.intelligence.LinkAudio.isCdnMediaUrl(url)) {
            synchronized(capturedMedia) { if (!capturedMedia.contains(url)) capturedMedia.add(url) }
            synchronized(capturedHeaderNames) {
                headers.keys.forEach { capturedHeaderNames.add(it.lowercase()) }
            }
        }
    }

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

    /**
     * Reads the real playback state from the page, as
     * `{"paused":true,"muted":false}`. The result arrives through [callback]
     * as the JSON string the WebView returns (or null).
     */
    fun playbackState(callback: (String?) -> Unit) = evaluate(BROWSER_PLAYBACK_STATE_SCRIPT, callback)

    /**
     * 0.2.39: drops the playback quality while the browser window is small,
     * so the small floating window stops stuttering on a budget phone.
     */
    fun setSmallQuality() = runScript(BROWSER_SMALL_QUALITY_SCRIPT)

    /**
     * 0.2.39: stops forcing a quality when the window is full again —
     * YouTube picks the quality.
     */
    fun restoreQuality() = runScript(BROWSER_RESTORE_QUALITY_SCRIPT)

    /**
     * Applies the UA appropriate for [url]. Returns true when it changed, so
     * the caller can reload once instead of looping on every navigation.
     * Must be called on the WebView's main thread.
     */
    internal fun syncUserAgent(view: WebView, url: String): Boolean {
        val defaultUa = com.sojibhuiya.jarves.intelligence.LinkAudio.cleanUserAgent(
            android.webkit.WebSettings.getDefaultUserAgent(view.context)
        )
        val wanted = com.sojibhuiya.jarves.intelligence.LinkAudio.userAgentForUrl(url, defaultUa)
        if (view.settings.userAgentString == wanted) return false
        view.settings.userAgentString = wanted
        return true
    }

    /** Opens a web page in the browser, if it is attached. */
    fun loadUrl(url: String) {
        val view = webView ?: return
        view.post {
            if (webView !== view) return@post
            // loadUrl is also used to navigate an already-open page. Set the
            // Facebook-browser UA on that path too, not only at creation.
            runCatching { syncUserAgent(view, url) }
            // Never let a UA failure prevent the navigation itself.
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
    /**
     * 0.2.79: audio ducking — while Jarves or the user is talking, the
     * music drops to a low volume so nobody has to shout over it; when the
     * talk ends, the previous volume comes back.
     */
    fun setDucked(ducked: Boolean) =
        runScript(if (ducked) BROWSER_DUCK_SCRIPT else BROWSER_UNDUCK_SCRIPT)

    internal fun startAdHandling() = runScript(BROWSER_AD_LOOP_SCRIPT)

    /** Evaluate JS in the visible browser; callback gets JSON-encoded result or null. */
    fun evaluateScript(script: String, callback: (String?) -> Unit) = evaluate(script, callback)
    fun currentUrl(callback: (String?) -> Unit) {
        val view = webView
        if (view == null) { callback(null); return }
        view.post { callback(runCatching { view.url }.getOrNull()) }
    }
    private fun runScript(script: String) {
        val view = webView ?: return
        view.post {
            // The page may have closed between the post and this run.
            if (webView !== view) return@post
            runCatching { view.evaluateJavascript(script, null) }
        }
    }

    private fun evaluate(script: String, callback: (String?) -> Unit) {
        val view = webView ?: run { callback(null); return }
        view.post {
            if (webView !== view) return@post
            runCatching { view.evaluateJavascript(script) { result -> callback(result) } }
        }
    }
}

/** JavaScript run in the browser page; pure strings so tests can check them. */
// 0.2.39: pause, resume, mute and unmute go through YouTube's own player
// API (#movie_player) — the 0.2.38 phone test showed the raw <video>
// element fighting the player (it re-played a paused video, and the mute
// icon never updated). The raw element is only the fallback when the
// player object is absent.
internal const val BROWSER_PAUSE_SCRIPT =
    "var p=document.getElementById('movie_player');if(p&&p.pauseVideo){window.__jarvesPaused=true;p.pauseVideo();}else{var v=document.querySelector('video');if(v){window.__jarvesPaused=true;v.pause();}}"
internal const val BROWSER_RESUME_SCRIPT =
    "var p=document.getElementById('movie_player');if(p&&p.playVideo){window.__jarvesPaused=false;p.playVideo();}else{var v=document.querySelector('video');if(v){window.__jarvesPaused=false;var r=v.play();if(r&&r.catch){r.catch(function(){});}}}"
internal const val BROWSER_MUTE_SCRIPT =
    "var p=document.getElementById('movie_player');if(p&&p.mute){window.__jarvesMuted=true;p.mute();}else{var v=document.querySelector('video');if(v){window.__jarvesMuted=true;v.muted=true;}}"
internal const val BROWSER_UNMUTE_SCRIPT =
    "var p=document.getElementById('movie_player');if(p&&p.unMute){window.__jarvesMuted=false;p.unMute();if(!window.__jarvesPaused){p.playVideo();}}else{var v=document.querySelector('video');if(v){window.__jarvesMuted=false;v.muted=false;if(!window.__jarvesPaused){var r=v.play();if(r&&r.catch){r.catch(function(){});}}}}"
// 0.2.39: scroll the real scrollable element. The 0.2.38 phone test could
// not scroll at all — window.scrollBy is a no-op on YouTube's page, which
// scrolls inside a container. The document's own scroller comes first;
// otherwise the element with the most content to scroll wins.
internal const val BROWSER_SCROLL_DOWN_SCRIPT =
    "var e=document.scrollingElement;if(!e||e.scrollHeight<=e.clientHeight){var all=document.querySelectorAll('*');var best=null;for(var i=0;i<all.length;i++){var el=all[i];if(el.scrollHeight>el.clientHeight+4&&(!best||el.scrollHeight>best.scrollHeight)){best=el;}}e=best;}if(e){e.scrollBy({top:e.clientHeight*0.8,behavior:'smooth'});}"
internal const val BROWSER_SCROLL_UP_SCRIPT =
    "var e=document.scrollingElement;if(!e||e.scrollHeight<=e.clientHeight){var all=document.querySelectorAll('*');var best=null;for(var i=0;i<all.length;i++){var el=all[i];if(el.scrollHeight>el.clientHeight+4&&(!best||el.scrollHeight>best.scrollHeight)){best=el;}}e=best;}if(e){e.scrollBy({top:-e.clientHeight*0.8,behavior:'smooth'});}"
// 0.2.39: the real playback state, from the player API when it is there
// (getPlayerState: 1 playing, 3 buffering, 2 paused, 0 ended, 5 cued),
// else the video element. Nulls when there is no player at all.
internal const val BROWSER_PLAYBACK_STATE_SCRIPT =
    "(function(){var p=document.getElementById('movie_player');if(p&&p.getPlayerState){var s=-1;try{s=p.getPlayerState();}catch(e){}var m=false;try{m=!!p.isMuted();}catch(e){}return JSON.stringify({paused:(s!==1&&s!==3),muted:m});}var v=document.querySelector('video');if(v){return JSON.stringify({paused:!!v.paused,muted:!!v.muted});}return JSON.stringify({paused:null,muted:null});})()"
// 0.2.39: 'small' while the window is small, 'default' (YouTube's choice)
// when it is full again.
internal const val BROWSER_SMALL_QUALITY_SCRIPT =
    "var p=document.getElementById('movie_player');if(p&&p.setPlaybackQuality){p.setPlaybackQuality('small');}"
internal const val BROWSER_RESTORE_QUALITY_SCRIPT =
    "var p=document.getElementById('movie_player');if(p&&p.setPlaybackQuality){p.setPlaybackQuality('default');}"
internal const val BROWSER_LIST_LINKS_SCRIPT =
    "var els=[];var all=document.querySelectorAll('a,button');for(var i=0;i<all.length&&els.length<30;i++){var e=all[i];var t=(e.innerText||'').trim();if(!t)continue;var r=e.getBoundingClientRect();if(r.width<2||r.height<2)continue;els.push(e);}window.__jarvesLinks=els;JSON.stringify(els.map(function(e,i){return {i:i,t:(e.innerText||'').trim().slice(0,60),tag:e.tagName.toLowerCase()};}))"
// 0.2.79: ducking scripts — remember the volume, drop to 15, restore.
internal const val BROWSER_DUCK_SCRIPT =
    "var p=document.getElementById('movie_player');if(p&&p.getVolume&&p.setVolume&&window.__jarvesPrevVol===undefined){window.__jarvesPrevVol=p.getVolume();p.setVolume(15);}"
internal const val BROWSER_UNDUCK_SCRIPT =
    "var p=document.getElementById('movie_player');if(p&&p.setVolume&&window.__jarvesPrevVol!==undefined){p.setVolume(window.__jarvesPrevVol);window.__jarvesPrevVol=undefined;}"
internal const val BROWSER_AD_LOOP_SCRIPT =
    "(function(){if(window.__jarvesLoop){return;}window.__jarvesStartAt=Date.now();" +
        // 0.0.131: light page — hide comments/related/merch so the phone
        // only renders the player.
        "try{var st=document.createElement('style');st.textContent=" +
        "'#comments,#related,ytm-item-section-renderer,ytd-comments,ytd-watch-next-secondary-results-renderer,.ytp-endscreen-content{display:none!important}';" +
        "document.head.appendChild(st);}catch(e){}" +
        "window.__jarvesLoop=setInterval(function(){var v=document.querySelector('video');if(!v){return;}" +
        "v.loop=false;" +
        // 0.0.131: a hand pause must stay paused. Watch the element itself:
        // any pause (tap included) sets the flag, any play clears it, so the
        // loop never undoes the user's tap.
        "if(!v.__jarvesWatched){v.__jarvesWatched=true;" +
        "v.addEventListener('pause',function(){if(!v.ended){window.__jarvesPaused=true;}});" +
        "v.addEventListener('play',function(){window.__jarvesPaused=false;});}" +
        "var p=document.getElementById('movie_player');" +
        "var ad=p&&(p.classList.contains('ad-showing')||p.classList.contains('ad-interrupting'));" +
        // 0.0.131: ads are skipped/ended, not just muted while they play.
        "var s=document.querySelector('.ytp-ad-skip-button,.ytp-skip-ad-button,.ytp-ad-skip-button-modern,.ytp-ad-skip-button-text,button.ytp-ad-skip-button-modern');" +
        "if(s){s.click();}" +
        "if(ad){try{v.muted=true;}catch(e){}" +
        "if(isFinite(v.duration)&&v.duration>0&&v.currentTime<v.duration-0.2){try{v.currentTime=v.duration-0.1;}catch(e){}}" +
        "try{v.playbackRate=16;}catch(e){}" +
        "var ov=document.querySelectorAll('.ytp-ad-overlay-container,.ytp-ad-image-overlay');" +
        "for(var i=0;i<ov.length;i++){ov[i].style.display='none';}return;}" +
        "try{v.playbackRate=1;}catch(e){}" +
        // quality cap on a narrow window so playback does not stutter
        "if(p&&p.setPlaybackQuality&&!window.__jarvesQualitySet){window.__jarvesQualitySet=true;" +
        "try{p.setPlaybackQuality(window.innerWidth<600?'medium':'large');}catch(e){}}" +
        "if(!window.__jarvesMuted){if(p&&p.isMuted&&p.unMute){if(p.isMuted()){var u=document.querySelector('.ytp-unmute');if(u){u.click();}else{p.unMute();}}}else if(v.muted){v.muted=false;}}" +
        // only force-start in the first seconds; after that the user's
        // pause/play is final
        "if(!window.__jarvesPaused&&Date.now()-window.__jarvesStartAt<15000){" +
        "if(p&&p.playVideo){var st2=-1;try{st2=p.getPlayerState();}catch(e){}if(st2!==1&&st2!==3&&st2!==0){p.playVideo();}}" +
        "else{var r=v.play();if(r&&r.catch){r.catch(function(){});}}}" +
        "},700);})();"
