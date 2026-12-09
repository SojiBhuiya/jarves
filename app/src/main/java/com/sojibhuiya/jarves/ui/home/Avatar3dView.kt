package com.sojibhuiya.jarves.ui.home

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 0.2.49: the real 3D avatar — a WebView running Three.js (see
 * app/src/main/assets/avatar3d/avatar.html).
 *
 * Why a WebView and not a native 3D engine (SceneView/Filament): no new
 * Gradle dependency, no native libraries, no extra megabytes in the APK.
 * Three.js loads from a CDN and the model from a public URL, so the app
 * itself ships no model file — the GitHub push path carries text only, and
 * a binary model could not be pushed that way. The price is network: the
 * avatar needs internet to load (Jarves voice needs it anyway), and if the
 * page or every model fails, the flat picture stays instead — Home never
 * goes blank.
 *
 * The page reports back through the "JarvesAvatar" bridge: onReady when a
 * model renders its first frame, onError when the page or every model
 * fails. Kotlin feeds the live audio level in through [setTalkLevel] and
 * one-shot gestures through [sendGesture]; both are plain
 * evaluateJavascript calls, so a dead page just ignores them.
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
                // The page is local HTML; Three.js and the model come from
                // CDNs, so the cache is what makes the second open fast.
                settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : WebViewClient() {
                    // The page must never navigate away (no links in it,
                    // but a failed CDN redirect must not take over Home).
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean = true
                }
                addJavascriptInterface(
                    Avatar3dBridge(this, onReady, onError),
                    "JarvesAvatar"
                )
                controller.webView = this
                // A synthetic https origin: the page is local HTML, but
                // with an https base URL its fetches follow normal CORS
                // rules (the CDNs send Access-Control-Allow-Origin: *).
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
