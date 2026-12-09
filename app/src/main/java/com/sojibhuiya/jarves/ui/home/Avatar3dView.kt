package com.sojibhuiya.jarves.ui.home

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 0.2.50: the real 3D avatar — a WebView running the procedural hologram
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
 */
class Avatar3dController {

    internal var webView: WebView? = null

    /**
     * The live voice level, 0 (silent) to 1 (loud), ~10x a second while
     * Jarves speaks. The page smooths it and drives the glow, the mouth
     * and the head bob. 0 when Jarves is quiet — the figure goes idle.
     */
    fun setTalkLevel(level: Float) {
        val view = webView ?: return
        val safe = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        view.post {
            view.evaluateJavascript("window.__jarvesSetTalkLevel($safe)", null)
        }
    }

    /** One-shot gesture from the Gesture tab: "wave" or "nod". */
    fun sendGesture(name: String) {
        if (!isAvatarGesture(name)) return
        val view = webView ?: return
        view.post {
            view.evaluateJavascript("window.__jarvesGesture('$name')", null)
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
                settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                // Only the first report wins: onReady, onError, the page
                // watchdog and console errors all funnel through these.
                val reported = AtomicBoolean(false)
                fun reportReadyOnce(model: String) {
                    if (reported.compareAndSet(false, true)) onReady(model)
                }
                fun reportErrorOnce(message: String) {
                    if (reported.compareAndSet(false, true)) onError(message)
                }
                webViewClient = object : WebViewClient() {
                    // The page must never navigate away (no links in it,
                    // but a failed redirect must not take over Home).
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean = true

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
                        // The page's script sets __jarvesAvatarAlive as
                        // its very first statement. If it is still false
                        // a few seconds after the page finished, the
                        // script never ran — the silent death of 0.2.49.
                        view.postDelayed({
                            view.evaluateJavascript(
                                "(window.__jarvesAvatarAlive === true) ? 'alive' : 'dead'"
                            ) { result ->
                                if (result != "\"alive\"") {
                                    reportErrorOnce("Avatar page did not start")
                                }
                            }
                        }, 4000)
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            reportErrorOnce("Avatar error: ${message.message()}")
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
                    "https://jarves-avatar.local/",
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
