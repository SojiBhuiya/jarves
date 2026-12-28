package com.sojibhuiya.jarves.youtube

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

/**
 * 0.2.35: Jarves' own in-app browser player — a real WebView, so YouTube serves
 * the video the way it serves any browser. (The extraction path's player call
 * is what YouTube refuses, not browser playback.) Ads are filtered by
 * [isAdRequestUrl]; video ads from googlevideo.com cannot be told apart from
 * the video itself, so some may still appear.
 *
 * Fullscreen video is supported: the page's fullscreen view is added to the
 * same container the WebView lives in, and removed when the user exits it.
 * The WebView is destroyed when this leaves the tree, so a closed browser
 * keeps no page running.
 *
 * 0.2.36: voice controls reach the page through [controller] (pause, resume,
 * mute, unmute).
 *
 * 0.2.37: the own player is gone, so this IS the player now. The top bar
 * shows the Jarves logo instead of a written name, the window resizes
 * between full screen and a small floating window (the chat stays usable
 * around it), and the page loop ([YouTubeBrowserController.startAdHandling])
 * unmutes the video, mutes during ads and clicks the skip button.
 *
 * 0.2.38: a general web page can open here too ([pageUrl]) — a search, GitHub,
 * any site — so the browser is a browser, not just a video player. When a
 * page is open, [videoId] is null and nothing reloads on recomposition.
 *
 * 0.2.39: the small-window state ([small]) is owned by the activity now —
 * the manual resize button and the voice minimize/maximize commands drive
 * the same state through [onToggleSmall].
 *
 * Resizing only changes this composable's Modifier — the WebView itself is
 * never recreated, so the video keeps playing through the resize.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeBrowserPlayer(
    videoId: String?,
    pageUrl: String? = null,
    controller: YouTubeBrowserController,
    small: Boolean,
    onToggleSmall: () -> Unit,
    onClose: () -> Unit
) {
    // Best-effort autoplay; if the page does not start it, the user taps play.
    val url = pageUrl ?: videoId?.let { officialYouTubeWatchUrl(it)?.let { "$it&autoplay=1" } } ?: return
    // Plain holders, not Compose state: the factory runs while composing, and
    // writing state there would ask for another recomposition.
    val webViewHolder = remember { arrayOfNulls<WebView>(1) }
    val loadedIdHolder = remember { arrayOfNulls<String>(1) }
    val fullscreenHolder = remember { arrayOfNulls<WebChromeClient.CustomViewCallback>(1) }

    BackHandler(onBack = onClose)
    DisposableEffect(Unit) {
        onDispose {
            controller.detach()
            // 0.0.131: keep the browser warm — pause and detach, do not
            // destroy, so the next song starts fast instead of from zero.
            webViewHolder[0]?.let {
                runCatching { it.evaluateJavascript(BROWSER_PAUSE_SCRIPT, null) }
                (it.parent as? ViewGroup)?.removeView(it)
                it.stopLoading()
                controller.warmWebView = it
            }
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Column(
            if (small) {
                Modifier
                    .width(340.dp)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF2A323B), RoundedCornerShape(12.dp))
                    .background(Color.Black)
            } else {
                Modifier.fillMaxSize().background(Color.Black)
            }
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 0.2.37: the logo is the "jarves" wordmark — blue "j",
                // white "arves" — Sojeeb's pick (typography option 2).
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFF1E88E5))) { append("j") }
                        withStyle(SpanStyle(color = Color.White)) { append("arves") }
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onToggleSmall) {
                    Icon(
                        if (small) Icons.Default.Fullscreen else Icons.Default.FullscreenExit,
                        contentDescription = if (small) "বড় করুন" else "ছোট করুন",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "বন্ধ করুন", tint = Color.White)
                }
            }
            AndroidView(
                modifier = if (small) {
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                } else {
                    Modifier.fillMaxSize()
                },
                factory = { ctx ->
                    val container = FrameLayout(ctx)
                    // 0.0.131: reuse the warm WebView when there is one.
                    val warm = controller.warmWebView
                    if (warm != null) {
                        controller.warmWebView = null
                        (warm.parent as? ViewGroup)?.removeView(warm)
                        controller.attach(warm)
                        webViewHolder[0] = warm
                        loadedIdHolder[0] = videoId
                        container.addView(warm, ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT))
                        runCatching { controller.syncUserAgent(warm, url) }
                        warm.loadUrl(url)
                        return@AndroidView container
                    }
                    val wv = WebView(ctx).apply {
                        // 0.0.117: hardware-accelerated visible WebView. A
                        // cleaned Android UA is fine for YouTube/general pages,
                        // but Facebook needs its web-browser identity to avoid
                        // bouncing reel playback to the native fb:// scheme.
                        // No JS interface is ever added to this WebView.
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        runCatching { controller.syncUserAgent(this, url) }
                        val cookieManager = android.webkit.CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)
                        // Let the video start without a tap.
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadsImagesAutomatically = true
                        settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = false
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        if (android.os.Build.VERSION.SDK_INT >= 26) settings.safeBrowsingEnabled = false
                        // Some Facebook responses still ask for the native app
                        // despite the browser UA. Recover once to a real HTTPS
                        // page instead of handing fb:// to WebView (which shows
                        // ERR_UNKNOWN_URL_SCHEME / "Webpage not available").
                        // The set also covers onPageStarted + shouldOverride
                        // reporting the same navigation.
                        val recoveredDeepLinks = mutableSetOf<String>()
                        fun syncUserAgent(view: WebView, raw: String): Boolean =
                            runCatching { controller.syncUserAgent(view, raw) }.getOrDefault(false)
                        fun handleNonHttpUrl(view: WebView, raw: String): Boolean {
                            val scheme = android.net.Uri.parse(raw).scheme?.lowercase()
                            if (scheme == "http" || scheme == "https" ||
                                scheme == "about" || scheme == "data") return false
                            val rebuilt = com.sojibhuiya.jarves.intelligence.LinkAudio
                                .rebuildHttpsUrl(raw)
                            controller.logEvent("swallowed_scheme:$scheme rebuilt=${rebuilt.isNotBlank()}")
                            if (rebuilt.isNotBlank() && recoveredDeepLinks.add(rebuilt)) {
                                syncUserAgent(view, rebuilt)
                                view.loadUrl(rebuilt)
                            }
                            return true
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                if (url != null) {
                                    if (handleNonHttpUrl(view, url)) return
                                    // Server redirects can bypass
                                    // shouldOverrideUrlLoading. If the target
                                    // needs another UA, reload once with it.
                                    if ((url.startsWith("http://") || url.startsWith("https://")) &&
                                        syncUserAgent(view, url)
                                    ) {
                                        view.stopLoading()
                                        view.loadUrl(url)
                                        return
                                    }
                                }
                                controller.logEvent("started:${url?.let { android.net.Uri.parse(it).host + android.net.Uri.parse(it).path }}")
                            }
                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                controller.logEvent("history:${url?.let { android.net.Uri.parse(it).host + android.net.Uri.parse(it).path }} reload=$isReload")
                            }
                            override fun onPageFinished(view: WebView, url: String?) {
                                android.webkit.CookieManager.getInstance().flush()
                                controller.logEvent("finished:${url?.let { android.net.Uri.parse(it).host + android.net.Uri.parse(it).path }}")
                                // Page loop: unmutes, mutes during ads, skips.
                                controller.startAdHandling()
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                                if (request.isForMainFrame) controller.logEvent(
                                    "error:${error.errorCode} ${request.url.host}${request.url.path}")
                            }
                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                if (request.isForMainFrame) controller.logEvent(
                                    "http_error:${response.statusCode} ${request.url.host}${request.url.path}")
                            }
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val raw = request.url.toString()
                                val scheme = request.url.scheme?.lowercase()
                                if (request.isForMainFrame &&
                                    (scheme == "http" || scheme == "https") && syncUserAgent(view, raw)
                                ) {
                                    view.loadUrl(raw)
                                    return true
                                }
                                return handleNonHttpUrl(view, raw)
                            }
                            // shouldInterceptRequest is not guaranteed to see
                            // every media request (cache/range paths differ).
                            // Keep a second capture point for the same CDN URLs.
                            override fun onLoadResource(view: WebView, url: String) {
                                controller.capture(url)
                            }
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                controller.capture(request.url.toString(), request.requestHeaders ?: emptyMap())
                                return if (isAdRequestUrl(request.url.toString()))
                                    WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0))) else null
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                fullscreenHolder[0] = callback
                                container.addView(
                                    view,
                                    ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }

                            override fun onHideCustomView() {
                                // The custom view is the last child added, after the WebView.
                                if (container.childCount > 1) {
                                    container.removeViewAt(container.childCount - 1)
                                }
                                fullscreenHolder[0]?.onCustomViewHidden()
                                fullscreenHolder[0] = null
                            }
                        }
                        loadUrl(url)
                    }
                    controller.attach(wv)
                    webViewHolder[0] = wv
                    loadedIdHolder[0] = videoId
                    container.addView(
                        wv,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    container
                },
                update = {
                    // Next / previous picks a new video while the browser is open.
                    // A general page (videoId null) never reloads from here.
                    if (videoId != null && loadedIdHolder[0] != videoId) {
                        webViewHolder[0]?.loadUrl(url)
                        loadedIdHolder[0] = videoId
                    }
                }
            )
        }
    }
}
