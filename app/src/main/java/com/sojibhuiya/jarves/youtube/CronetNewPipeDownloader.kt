package com.sojibhuiya.jarves.youtube

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.chromium.net.CronetEngine
import org.chromium.net.CronetException
import org.chromium.net.UploadDataProviders
import org.chromium.net.UrlRequest
import org.chromium.net.UrlResponseInfo
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response

/**
 * 0.2.33: NewPipe's `Downloader` over Cronet — Chromium's network stack, the same
 * one the real YouTube app uses — instead of OkHttp.
 *
 * Why: the 0.2.32 phone test proved the request content is not the problem. The
 * exact Android player request returns playability OK from the VM over HTTP/1.1
 * and HTTP/2 and with every TLS variation tried (TLS 1.2 only, one cipher,
 * ALPN http/1.1 only), yet the phone is refused with LOGIN_REQUIRED — with a
 * GAPIS-issued visitorData and with a www-issued one. What differs between the
 * VM and the phone is the connection: the source IP and the TLS fingerprint.
 * The IP cannot change from the app, but the TLS fingerprint can — OkHttp's
 * ClientHello is not the real YouTube app's. Cronet's handshake is the app's.
 * QUIC is off for this first test, so the only transport change is the TLS
 * handshake (isolating that one variable).
 *
 * Only the Android player client uses this downloader (see NewPipeStreamResolver);
 * the visionOS extractor path keeps OkHttp. Blocking by design: Cronet's
 * UrlRequest is callback-based, so execute() waits on a latch (60 s cap, same as
 * the OkHttp client) and translates interruption into InterruptedException, so
 * runInterruptible() in the resolver still cancels it.
 *
 * The transport itself cannot be unit-tested on the JVM (Cronet needs Android
 * and its native libraries); [mergeAuthHeaders] is pure and unit-tested, and the
 * phone test verifies the transport.
 */
class CronetNewPipeDownloader(
    private val context: Context,
    private val authCookiesProvider: () -> String? = { null }
) : Downloader() {

    companion object {
        /** 0.2.23's 60 s cap, same as the OkHttp client. */
        const val TIMEOUT_SECONDS = 60L

        private val engineLock = Any()
        private var sharedEngine: CronetEngine? = null

        /** One engine per process — building it is expensive and it is thread-safe. */
        fun engine(context: Context): CronetEngine = synchronized(engineLock) {
            sharedEngine ?: CronetEngine.Builder(context.applicationContext)
                // 0.2.33: QUIC off — keep this first test to the TLS handshake only.
                .enableQuic(false)
                .build()
                .also { sharedEngine = it }
        }
    }

    private val callbackExecutor = Executors.newSingleThreadExecutor()

    override fun execute(request: Request): Response {
        val engine = try {
            engine(context)
        } catch (e: Exception) {
            // Surface clearly: the diagnostics must say Cronet never started.
            throw IOException("Cronet engine failed to start: ${e.message}", e)
        }
        val responseRef = AtomicReference<Response?>()
        val errorRef = AtomicReference<IOException?>()
        val latch = CountDownLatch(1)
        val urlRequest = engine.newUrlRequestBuilder(
            request.url(), Callback(responseRef, errorRef, latch), callbackExecutor
        )
            .setHttpMethod(request.httpMethod())
            .apply {
                mergeAuthHeaders(request.headers(), request.url(), authCookiesProvider)
                    .forEach { (name, values) ->
                        values.forEach { addHeader(name, it) }
                    }
                val data = request.dataToSend()
                if (data != null && request.httpMethod() != "GET" && request.httpMethod() != "HEAD") {
                    setUploadDataProvider(UploadDataProviders.create(data), callbackExecutor)
                }
            }
            .build()
        urlRequest.start()
        try {
            if (!latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                urlRequest.cancel()
                throw IOException("Cronet request timed out after ${TIMEOUT_SECONDS}s: ${request.url()}")
            }
        } catch (e: InterruptedException) {
            urlRequest.cancel()
            throw e
        }
        errorRef.get()?.let { throw it }
        return responseRef.get()
            ?: throw IOException("Cronet request ended with no result: ${request.url()}")
    }

    private class Callback(
        private val responseRef: AtomicReference<Response?>,
        private val errorRef: AtomicReference<IOException?>,
        private val latch: CountDownLatch
    ) : UrlRequest.Callback() {
        private val body = ByteArrayOutputStream()

        override fun onRedirectReceived(
            request: UrlRequest, info: UrlResponseInfo, newLocationUrl: String
        ) {
            request.followRedirect()
        }

        override fun onResponseStarted(request: UrlRequest, info: UrlResponseInfo) {
            request.read(ByteBuffer.allocateDirect(32 * 1024))
        }

        override fun onReadCompleted(
            request: UrlRequest, info: UrlResponseInfo, byteBuffer: ByteBuffer
        ) {
            byteBuffer.flip()
            val bytes = ByteArray(byteBuffer.remaining())
            byteBuffer.get(bytes)
            body.write(bytes)
            byteBuffer.clear()
            request.read(byteBuffer)
        }

        override fun onSucceeded(request: UrlRequest, info: UrlResponseInfo) {
            responseRef.set(
                Response(
                    info.httpStatusCode,
                    info.httpStatusText,
                    info.allHeaders,
                    String(body.toByteArray(), Charsets.UTF_8).takeIf { it.isNotEmpty() },
                    info.url
                )
            )
            latch.countDown()
        }

        override fun onFailed(request: UrlRequest, info: UrlResponseInfo?, error: CronetException) {
            errorRef.set(IOException("Cronet request failed: ${error.message}", error))
            latch.countDown()
        }

        override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
            errorRef.set(IOException("Cronet request canceled"))
            latch.countDown()
        }
    }
}

/**
 * The request's headers plus the signed-in session, if any — the same merge
 * OkHttpNewPipeDownloader.execute does (a bare Cookie is ignored by InnerTube;
 * the SAPISIDHASH + Origin is what makes the session count). Pure, so it is
 * unit-tested without Cronet. If the OkHttp merge ever changes, change this too.
 */
internal fun mergeAuthHeaders(
    requestHeaders: Map<String, List<String>>,
    url: String,
    authCookiesProvider: () -> String?
): Map<String, List<String>> {
    val headers = linkedMapOf<String, MutableList<String>>()
    requestHeaders.forEach { (name, values) ->
        headers.getOrPut(name) { mutableListOf() }.addAll(values)
    }
    val authCookies = runCatching { authCookiesProvider() }.getOrNull()
        ?.takeIf { it.isNotBlank() }
    if (authCookies != null) {
        val auth = YouTubeAuth.authHeaders(
            authCookies, OkHttpNewPipeDownloader.originForUrl(url)
        )
        val existingCookie = headers.entries
            .firstOrNull { it.key.equals("Cookie", ignoreCase = true) }
            ?.value?.firstOrNull()
        headers.keys.removeAll { it.equals("Cookie", ignoreCase = true) }
        val mergedCookie = if (existingCookie.isNullOrBlank()) auth["Cookie"]
        else "$existingCookie; ${auth["Cookie"]}"
        mergedCookie?.let { headers["Cookie"] = mutableListOf(it) }
        auth.forEach { (name, value) ->
            if (!name.equals("Cookie", ignoreCase = true)) headers[name] = mutableListOf(value)
        }
    }
    return headers
}
