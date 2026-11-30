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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeBrowserPlayer(videoId: String, onClose: () -> Unit) {
    // Best-effort autoplay; if the page does not start it, the user taps play.
    val url = officialYouTubeWatchUrl(videoId)?.let { "$it&autoplay=1" } ?: return
    // Plain holders, not Compose state: the factory runs while composing, and
    // writing state there would ask for another recomposition.
    val webViewHolder = remember { arrayOfNulls<WebView>(1) }
    val loadedIdHolder = remember { arrayOfNulls<String>(1) }
    val fullscreenHolder = remember { arrayOfNulls<WebChromeClient.CustomViewCallback>(1) }

    DisposableEffect(Unit) {
        onDispose {
            webViewHolder[0]?.let {
                (it.parent as? ViewGroup)?.removeView(it)
                it.stopLoading()
                it.destroy()
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("জার্ভিস ব্রাউজার", color = Color.White)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("বন্ধ করুন", color = Color.White) }
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val container = FrameLayout(ctx)
                    val wv = WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        // Let the video start without a tap.
                        settings.mediaPlaybackRequiresUserGesture = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest
                            ): WebResourceResponse? {
                                return if (isAdRequestUrl(request.url.toString())) {
                                    WebResourceResponse(
                                        "text/plain", "UTF-8",
                                        ByteArrayInputStream(ByteArray(0))
                                    )
                                } else {
                                    null
                                }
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
                    if (loadedIdHolder[0] != videoId) {
                        webViewHolder[0]?.loadUrl(url)
                        loadedIdHolder[0] = videoId
                    }
                }
            )
        }
    }
}
