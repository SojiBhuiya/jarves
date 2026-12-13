package com.sojibhuiya.jarves.ui.home

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 0.2.50: the real 3D avatar — a WebView running the approved face image
 * in app/src/main/assets/avatar3d/avatar.html (plain hand-written WebGL:
 * NO Three.js, NO CDN, NO model download — see that file for why 0.2.49
 * failed silently on the phone).
 *
 * Why a WebView and not a native 3D engine (SceneView/Filament): no new
 * Gradle dependency, no native libraries, no extra megabytes in the APK.
 * The page reports back through the "JarvesAvatar" bridge: onReady when
 * the first 3D frame is painted, onError when the page cannot start.
 * Kotlin feeds the live audio level in through [setTalkLevel] and
 * one-shot gestures through [sendGesture]; both are plain
 * evaluateJavascript calls, so a dead page just ignores them.
 *
 * 0.2.50: a failure can no longer be silent. The old page could die
 * without a word (a failed CDN import meant the module — and its error
 * handler — never ran, and this view had no page-error handling at
 * all). Now three watchdogs report it:
 * - [WebViewClient.onReceivedError] / [WebViewClient.onReceivedHttpError]:
 *   the page itself failed to load.
 * - [WebViewClient.onPageFinished] + a delayed check of
 *   `window.__jarvesAvatarAlive`: the page loaded but its script never
 *   started.
 * - [WebChromeClient.onConsoleMessage]: an uncaught JS error in the page.
 * Only the first report wins (see [reported]), so the load state flips
 * exactly once, to READY or to FAILED with the reason kept.
 *
 * 0.2.51: the 0.2.50 page still timed out on the phone ("Timed out
 * waiting for the 3D avatar to start") — and the diagnostics proved the
 * timeout fired with NO earlier signal at all. Two silent paths can do
 * that, and both are closed here:
 * - shouldOverrideUrlLoading returned true for EVERY url, including the
 *   initial loadDataWithBaseURL navigation (https://jarves-avatar.local/).
 *   On older Chromium WebViews returning true cancels the main-frame
 *   navigation: no page load, no onPageFinished, no onReceivedError, the
 *   script never runs, the 4 s alive check never schedules. Now the
 *   avatar's own base URL is always allowed through; only other urls are
 *   blocked. (A guess — the phone's WebView cannot be reproduced here —
 *   so the other watchdogs below make every remaining silent path speak.)
 * - The load itself could hang without finishing: [WebViewClient.onPageStarted]
 *   now arms an 8 s watchdog that reports "Avatar page did not finish
 *   loading" if onPageFinished never arrives.
 * - The 4 s alive check now probes the JS bridge and the page status too
 *   (alive? bridge present? which WebGL? how many frames?), and the
 *   result is kept in [Avatar3dController.pageDetail] so Diagnostics can
 *   say exactly where the start stopped instead of only "timed out".
 *
 * 0.2.52: the 0.2.51 phone test proved the page can render (230 frames,
 * WebGL2, bridge present) yet never call back — the JS -> Kotlin bridge
 * call is the one link that never lands, and the page's try/catch
 * swallows the failure, so the 30 s timeout fired with the figure
 * already drawing. Kotlin no longer waits only for the bridge: after
 * the page finishes it polls the page status it can already read, and
 * a page that is drawing frames IS ready ([pollReady] below). The
 * bridge call stays as the fast path. The probe also records whether
 * the bridge METHOD (onReady) is a function, not just whether the
 * bridge object exists, so the next Diagnostics can tell those two
 * apart ([parseAvatarPageProbe]).
 */
class Avatar3dController {

    internal var webView: WebView? = null

    /**
     * 0.2.51: where the avatar start got to, in plain words — updated by
     * the watchdogs as the page loads ("page: loading" → "page: started" →
     * "page: finished · JS: alive · bridge: yes · WebGL: WebGL2 · frames:
     * 12"). MainActivity puts it on the Diagnostics line, so a phone
     * test can be argued from facts instead of guesses.
     */
    @Volatile
    var pageDetail: String = "page: loading"
        internal set

    /**
     * The live voice level, 0 (silent) to 1 (loud), ~10x a second while
     * Jarves speaks. The page smooths it and drives the glow and the face
     * motion. 0 when Jarves is quiet — the figure goes idle.
     */
    fun setTalkLevel(level: Float) {
        val view = webView ?: return
        val safe = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        view.post {
            // 0.2.78: guard the call — talk-level updates can arrive before the
            // page script has defined the function, and the resulting
            // TypeError was reported as a fatal avatar failure (phone
            // screenshot 2026-12-13) even though the avatar was drawing.
            view.evaluateJavascript(
                "window.__jarvesSetTalkLevel && window.__jarvesSetTalkLevel($safe)", null
            )
        }
    }

    /** One-shot gesture from the Gesture tab: "wave" or "nod". */
    fun sendGesture(name: String) {
        if (!isAvatarGesture(name)) return
        val view = webView ?: return
        view.post {
            view.evaluateJavascript(
                "window.__jarvesGesture && window.__jarvesGesture('$name')", null
            )
        }
    }
}

private class Avatar3dBridge(
    private val webView: WebView,
    private val onReady: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    // JavascriptInterface methods run on a background thread — post back to
    // the main thread before touching Compose state.
    @JavascriptInterface
    fun onReady(model: String) {
        webView.post { onReady(model) }
    }

    @JavascriptInterface
    fun onError(message: String) {
        webView.post { onError(message) }
    }
}

/** The page's own origin — the only url the avatar is ever allowed to load. */
private const val AVATAR_BASE_URL = "https://jarves-avatar.local/"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Avatar3dView(
    controller: Avatar3dController,
    onReady: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                // The page is local HTML with no downloads at all (0.2.50:
                // the figure is built into the page), so the cache only
                // matters for the second open.
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                // Only the first report wins: onReady, onError, the page
                // watchdog and console errors all funnel through these.
                val reported = AtomicBoolean(false)
                var pageFinished = false
                fun reportReadyOnce(model: String) {
                    if (reported.compareAndSet(false, true)) onReady(model)
                }
                fun reportErrorOnce(message: String) {
                    if (reported.compareAndSet(false, true)) onError(message)
                }
                webViewClient = object : WebViewClient() {
                    // 0.2.51: the page must never navigate away (no links
                    // in it, but a failed redirect must not take over
                    // Home) — EXCEPT its own initial load. Returning true
                    // for the base url cancels the loadDataWithBaseURL
                    // navigation on older WebViews: no page, no
                    // onPageFinished, no error, total silence until the
                    // 30 s timeout. That was the 0.2.50 phone failure.
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean = request.url.toString() != AVATAR_BASE_URL

                    override fun onPageStarted(
                        view: WebView,
                        url: String?,
                        favicon: android.graphics.Bitmap?
                    ) {
                        controller.pageDetail = "page: started"
                        // 0.2.51: a load that never finishes must not be
                        // silent either — the 0.2.50 timeout was the only
                        // signal, and it said nothing about where the
                        // start stopped.
                        view.postDelayed({
                            if (!pageFinished) {
                                reportErrorOnce("Avatar page did not finish loading")
                            }
                        }, PAGE_LOAD_TIMEOUT_MILLIS)
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError
                    ) {
                        if (request.isForMainFrame) {
                            reportErrorOnce(
                                "Avatar page failed to load (${error.description})"
                            )
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onReceivedError(
                        view: WebView,
                        errorCode: Int,
                        description: String?,
                        failingUrl: String?
                    ) {
                        reportErrorOnce(
                            "Avatar page failed to load (${description ?: "error $errorCode"})"
                        )
                    }

                    override fun onReceivedHttpError(
                        view: WebView,
                        request: WebResourceRequest,
                        errorResponse: WebResourceResponse
                    ) {
                        if (request.isForMainFrame) {
                            reportErrorOnce(
                                "Avatar page failed to load (HTTP ${errorResponse.statusCode})"
                            )
                        }
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        pageFinished = true
                        controller.pageDetail = "page: finished"
                        // 0.2.51: the page's script sets
                        // __jarvesAvatarAlive as its very first statement.
                        // If it is still false a few seconds after the
                        // page finished, the script never ran — the silent
                        // death of 0.2.49. The probe also reads the bridge
                        // and the page status, so Diagnostics can say
                        // exactly where the start stopped: script dead,
                        // bridge missing, WebGL missing, or frames stuck
                        // at zero.
                        view.postDelayed({
                            view.evaluateJavascript(PAGE_STATUS_JS) { result ->
                                val probe = parseAvatarPageProbe(result)
                                controller.pageDetail = avatarPageDetail(
                                    probe.alive, probe.bridge, probe.webgl,
                                    probe.frames, probe.figure, probe.bridgeMethod
                                )
                                if (!probe.alive) {
                                    reportErrorOnce(
                                        "Avatar page did not start (JS: ${if (probe.alive) "alive" else "dead"}, " +
                                            "bridge: ${if (probe.bridge) "yes" else "no"})"
                                    )
                                }
                            }
                        }, ALIVE_CHECK_DELAY_MILLIS)
                        // 0.2.52: the ready poll — see the file header.
                        // A page that is drawing frames is ready, even
                        // when its bridge call never lands. The poll stops
                        // as soon as anything reports, when the view is
                        // released, or after 10 s (the 30 s timeout in
                        // MainActivity then owns the failure).
                        fun pollReady(roundsLeft: Int) {
                            if (reported.get() || controller.webView !== view || roundsLeft <= 0) return
                            view.evaluateJavascript(PAGE_STATUS_JS) { result ->
                                if (reported.get() || controller.webView !== view) return@evaluateJavascript
                                val probe = parseAvatarPageProbe(result)
                                controller.pageDetail = avatarPageDetail(
                                    probe.alive, probe.bridge, probe.webgl,
                                    probe.frames, probe.figure, probe.bridgeMethod
                                )
                                if (probe.frames >= READY_MIN_FRAMES) {
                                    val model = if (probe.figure == "face-2d") {
                                        "face · Canvas 2D"
                                    } else {
                                        "face · ${probe.webgl}"
                                    }
                                    reportReadyOnce(model)
                                } else if (roundsLeft > 1) {
                                    view.postDelayed(
                                        { pollReady(roundsLeft - 1) },
                                        READY_POLL_MILLIS
                                    )
                                }
                            }
                        }
                        view.postDelayed({ pollReady(READY_POLL_ROUNDS) }, READY_POLL_MILLIS)
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            val text = message.message()
                            // 0.2.78: a not-yet-defined bridge function is a
                            // startup race, not a dead avatar — never fail
                            // the avatar for it (the calls are guarded now;
                            // this is the second line of defence).
                            val bridgeRace = text.contains("__jarves") &&
                                text.contains("is not a function")
                            if (!bridgeRace) {
                                reportErrorOnce("Avatar error: $text")
                            }
                        }
                        return true
                    }
                }
                addJavascriptInterface(
                    Avatar3dBridge(
                        this,
                        onReady = ::reportReadyOnce,
                        onError = ::reportErrorOnce
                    ),
                    "JarvesAvatar"
                )
                controller.webView = this
                // A synthetic https origin: the page is local HTML, and
                // with an https base URL its (zero) fetches would follow
                // normal CORS rules.
                val html = context.assets.open("avatar3d/avatar.html")
                    .bufferedReader().use { it.readText() }
                loadDataWithBaseURL(
                    AVATAR_BASE_URL,
                    html,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        onRelease = { view ->
            if (controller.webView === view) controller.webView = null
            view.stopLoading()
            view.destroy()
        },
        modifier = modifier.fillMaxSize()
    )
}

private const val PAGE_LOAD_TIMEOUT_MILLIS = 8_000L
private const val ALIVE_CHECK_DELAY_MILLIS = 4_000L
/** 0.2.52: how often Kotlin asks the page whether it is drawing. */
private const val READY_POLL_MILLIS = 500L
/** 0.2.52: how many poll rounds run before giving up (10 s). */
private const val READY_POLL_ROUNDS = 20
/** 0.2.52: frames drawn means the page is rendering — that IS ready. */
private const val READY_MIN_FRAMES = 2

/**
 * 0.2.52: the page status probe, shared by the 4 s alive check and the
 * ready poll. Returns "alive|bridge|WebGL2|230|face|method" — the
 * last field is whether the JarvesAvatar bridge METHOD (onReady) is a
 * function, not just whether the bridge object exists. The 0.2.51 phone
 * test proved the object exists while the ready call never lands, so
 * Diagnostics must tell those two apart.
 */
private const val PAGE_STATUS_JS =
    "(function(){ var a = (window.__jarvesAvatarAlive === true) ? 'alive' : 'dead'; " +
        "var b = (typeof window.JarvesAvatar !== 'undefined') ? 'bridge' : 'nobridge'; " +
        "var m = (window.JarvesAvatar && typeof window.JarvesAvatar.onReady === 'function') ? 'method' : 'nomethod'; " +
        "var w = 'none'; var f = 0; var fig = 'none'; " +
        "try { var s = window.__jarvesAvatarStatus ? JSON.parse(window.__jarvesAvatarStatus()) : null; " +
        "if (s) { w = s.webgl || 'none'; f = s.frames || 0; fig = s.figure || 'none'; } } catch (e) {} " +
        "return a + '|' + b + '|' + w + '|' + f + '|' + fig + '|' + m; })()"
