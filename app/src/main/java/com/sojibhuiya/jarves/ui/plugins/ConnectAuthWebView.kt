package com.sojibhuiya.jarves.ui.plugins

import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 0.2.42 — the provider's own sign-in page, inside the app.
 *
 * The user signs in to Facebook / Shopify here, in the service's own page —
 * Jarves never sees or asks for the service password. The moment the
 * provider sends the browser back to the redirect address, the reply is
 * caught here and handed back once; the page itself never has to load.
 * Closing the view cancels the sign-in: nothing is saved, nothing is
 * marked connected.
 */
@Composable
fun ConnectAuthWebView(
    title: String,
    authorizeUrl: String,
    redirectPrefix: String,
    onRedirect: (String) -> Unit,
    onClose: () -> Unit
) {
    var finished by remember { mutableStateOf(false) }
    val handleUrl: (String) -> Unit = { url ->
        if (!finished && url.startsWith(redirectPrefix)) {
            finished = true
            onRedirect(url)
        }
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onClose) { Text(text = "Close") }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest
                            ): Boolean {
                                handleUrl(request.url.toString())
                                return false
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                if (url != null) handleUrl(url)
                            }
                        }
                        loadUrl(authorizeUrl)
                    }
                }
            )
        }
    }
}
