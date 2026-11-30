package com.sojibhuiya.jarves.youtube

import com.sojibhuiya.jarves.apiproviders.MiniJson
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.localization.Localization

/**
 * 0.2.24: a second Innertube client for stream URLs, used when the visionOS client is
 * bot-checked ("Sign in to confirm you're not a bot").
 *
 * Why a second client: the visionOS request the app sends is correct — it was replayed
 * live and returns playable streams — but YouTube blocks anonymous watching from some
 * IPs (the phone's mobile data is one). The Android client is what YouTube's own app
 * uses, so it is the least likely client to be blanket-blocked, and it needs no PO token
 * for the player response (yt-dlp: PLAYER_PO_TOKEN_POLICY required=false).
 *
 * What it sends (values verified live, 2026-11-24): a `visitor_id` POST for fresh
 * visitorData, then a `player` POST on youtubei.googleapis.com (GAPIS) — both with
 * the Android client context (yt-dlp's current values) and the
 * `X-YouTube-Client-Name/Version` headers.
 * The player response's progressive formats carry direct URLs (itag 18, 360p muxed);
 * adaptive formats are usually `signatureCipher`-only, so they are skipped — the
 * fallback plays at 360p, but it plays.
 *
 * 0.2.27: when the signed-in player request is answered with HTTP 400, the same
 * request is tried once more with no session at all (see [fetch]).
 *
 * 0.2.28: the Android client moved from www.youtube.com to GAPIS, and the anonymous
 * (no-session) attempt is now the PRIMARY one, with the signed-in attempt as the
 * fallback. Why: the phone's 0.2.27 test proved the www signed-in request gets
 * HTTP 400 and the anonymous www retry gets LOGIN_REQUIRED, while GAPIS answers
 * the anonymous Android player request with HTTP 200, playability OK — verified
 * live from the VM 2026-11-28 for dQw4w9WgXcQ, with no cookies and no visitorData.
 * A failed visitor_id no longer blocks the player attempt either: the GAPIS player
 * answers without visitorData, so the attempt goes ahead with none.
 *
 * 0.2.31: the "answers without visitorData" claim only holds for some videos —
 * for most, the player answers LOGIN_REQUIRED without it (verified live
 * 2026-11-30 for "Tum Hi Ho": with visitorData OK, without it LOGIN_REQUIRED
 * "Sign in to confirm you're not a bot"). So the visitor_id now falls back to
 * www.youtube.com when GAPIS gives none, and the failure trace names where the
 * visitorData came from, so the next phone test says which step worked.
 *
 * 0.2.32: the 0.2.31 phone test proved the GAPIS visitor_id works on the phone
 * (visitorData=gapis) yet the player still answers LOGIN_REQUIRED with it, so a
 * refused GAPIS visitorData is retried once with a www-issued one.
 *
 * 0.2.33: the downloader is now any NewPipe [Downloader], not only OkHttp — the
 * Android player client runs on Cronet (see CronetNewPipeDownloader), because the
 * 0.2.32 phone test proved the request content is not the problem and the
 * remaining difference is the connection's TLS fingerprint.
 *
 * 0.2.34: a refused player round is retried ([fetchWith]) — the 0.2.33 phone
 * test played 12 s once and then the next resolve was refused again, so the
 * refusal is intermittent and a fresh visitorData sometimes gets through.
 *
 * Blocking; call on Dispatchers.IO (the resolver does). Playback failures come back as
 * [YouTubeStreams] with `failure` set and `source` "android"; cancellation propagates.
 */
open class AndroidPlayerClient(
    private val downloader: Downloader,
    /** Injectable for tests: a MockWebServer URL replaces the real endpoint. */
    private val visitorIdUrl: String = VISITOR_ID_URL,
    /**
     * 0.2.31: the www visitor_id endpoint, tried when GAPIS gives no
     * visitorData. Injectable for tests, like [visitorIdUrl].
     */
    private val visitorIdWwwUrl: String = VISITOR_ID_WWW_URL,
    /** Injectable for tests; `?prettyPrint=false&t=…&id=…` is appended. */
    private val playerUrlBase: String = PLAYER_URL_BASE,
    /**
     * 0.2.27: the downloader for the anonymous retry (no session cookies). When null
     * a plain [OkHttpNewPipeDownloader] is created on first use. Injectable for
     * tests so the retry can be pointed at the same MockWebServer.
     */
    private val anonymousDownloader: Downloader? = null,
    /**
     * 0.2.34: how many player rounds a refusal is retried (see [fetchWith]).
     * Injectable for tests, so the retry pause costs nothing there.
     */
    private val playerAttempts: Int = 2,
    private val playerRetryDelayMillis: Long = 2_000L
) {
    /** Created once, on first use — a plain downloader with no auth provider. */
    private val anonDownloader: Downloader by lazy {
        anonymousDownloader ?: OkHttpNewPipeDownloader()
    }

    /**
     * 0.2.28: the anonymous GAPIS attempt is PRIMARY — it is tried first, with no
     * session at all (no cookies, no SAPISIDHASH/Origin headers). The phone's
     * 0.2.27 test proved the signed-in www request gets HTTP 400 and the anonymous
     * www retry gets LOGIN_REQUIRED, while GAPIS answers the anonymous Android
     * player request with HTTP 200 (verified live 2026-11-28). Only if the
     * anonymous attempt fails is the signed-in attempt tried, as a fallback — and
     * the combined detail names both results, so the next diagnosis is not blind.
     */
    open fun fetch(videoId: String): YouTubeStreams {
        val anon = fetchWith(anonDownloader, videoId)
        if (anon.failure == null) return anon
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        val signedIn = fetchWith(downloader, videoId)
        if (signedIn.failure == null) return signedIn
        return anon.copy(
            failure = if (signedIn.failure == YouTubeFailure.REFUSED) signedIn.failure else anon.failure
        ).withFailureTrace(listOf("anonymous" to anon, "signed-in" to signedIn))
    }

    /**
     * 0.2.34: one visitor_id → player round with the given downloader, retried
     * when the player refuses it — the 0.2.33 phone test played 12 s once and
     * then the next resolve was refused again, so the refusal is intermittent
     * and a fresh visitorData sometimes gets through. Only a refusal is
     * retried (a network error or a 400 would fail the same way again), and
     * the rounds are bounded by [playerAttempts] so a hopeless resolve still
     * ends inside the resolver's 60 s cap. The returned result names how
     * many rounds ran (see [YouTubeStreams.playerAttempts]).
     */
    private fun fetchWith(downloader: Downloader, videoId: String): YouTubeStreams {
        var last = singleAttempt(downloader, videoId)
        var attempts = 1
        while (last.failure == YouTubeFailure.REFUSED && attempts < playerAttempts) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            Thread.sleep(playerRetryDelayMillis)
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            attempts++
            last = singleAttempt(downloader, videoId)
        }
        return last.copy(playerAttempts = attempts)
    }

    /** One visitor_id → player attempt with the given downloader. */
    private fun singleAttempt(downloader: Downloader, videoId: String): YouTubeStreams {
        // 0.2.31: the visitorData source rides on every result, so the failure
        // trace can name it (see YouTubePlayback.YouTubeFailureTrace).
        var vdSource = "missing"
        return try {
            // 0.2.28: a failed visitor_id must not block the player attempt —
            // the GAPIS player answers 200 without visitorData (verified live
            // 2026-11-28 for dQw4w9WgXcQ), so the attempt goes ahead with none.
            // 0.2.31: that only holds for some videos — for most, the player
            // answers LOGIN_REQUIRED without visitorData (verified live
            // 2026-11-30 for "Tum Hi Ho"), so visitorData() now falls back to www.
            val (visitorData, source) = visitorData(downloader)
            vdSource = source
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val body = MiniJson.encode(playerBody(videoId, visitorData))
                .toByteArray(Charsets.UTF_8)
            val response = downloader.postWithContentTypeJson(
                playerUrl(videoId), headers(), body, Localization.DEFAULT
            )
            if (response.responseCode() != 200) {
                return YouTubeStreams(
                    videoId = videoId,
                    failure = YouTubeFailure.HTTP,
                    detail = response.responseCode().toString(),
                    source = "android",
                    visitorDataSource = vdSource
                )
            }
            val text = response.responseBody()
                ?: return YouTubeStreams(
                    videoId = videoId,
                    failure = YouTubeFailure.INTERNAL,
                    detail = "empty player response",
                    source = "android",
                    visitorDataSource = vdSource
                )
            val first = parsePlayerResponse(videoId, text).copy(visitorDataSource = vdSource)
            // 0.2.32: if the GAPIS visitorData was refused, retry once with a
            // www-issued visitorData — the 0.2.31 phone test proved the GAPIS
            // visitor_id works on the phone (visitorData=gapis) yet the player
            // still answers LOGIN_REQUIRED, so the issuing endpoint may matter.
            // A failed retry keeps the first refusal.
            if (first.failure == YouTubeFailure.REFUSED && vdSource == "gapis") {
                retryWithWwwVisitorData(downloader, videoId)?.let { return it }
            }
            first
        } catch (e: CancellationException) {
            throw e
        } catch (e: InterruptedException) {
            throw e
        } catch (e: IOException) {
            YouTubeStreams(
                videoId = videoId,
                failure = YouTubeFailure.NETWORK,
                detail = failureClass(e),
                source = "android",
                visitorDataSource = vdSource
            )
        } catch (e: Exception) {
            YouTubeStreams(
                videoId = videoId,
                failure = YouTubeFailure.INTERNAL,
                detail = failureClass(e),
                source = "android",
                visitorDataSource = vdSource
            )
        }
    }

    /**
     * 0.2.32: one player POST with a fresh www-issued visitorData. Null when
     * anything fails — the caller keeps the first refusal then. Only used as a
     * retry after a GAPIS visitorData was refused.
     */
    private fun retryWithWwwVisitorData(
        downloader: Downloader,
        videoId: String
    ): YouTubeStreams? {
        val wwwData = visitorDataFrom(downloader, visitorIdWwwUrl) ?: return null
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        val body = MiniJson.encode(playerBody(videoId, wwwData))
            .toByteArray(Charsets.UTF_8)
        val response = try {
            downloader.postWithContentTypeJson(
                playerUrl(videoId), headers(), body, Localization.DEFAULT
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        if (response.responseCode() != 200) return null
        val text = response.responseBody() ?: return null
        return parsePlayerResponse(videoId, text).copy(visitorDataSource = "www")
    }

    /**
     * 0.2.31: visitorData is not optional — for most videos the GAPIS player
     * answers LOGIN_REQUIRED without it (verified live 2026-11-30 for "Tum Hi Ho":
     * with visitorData OK, without it LOGIN_REQUIRED "Sign in to confirm you're
     * not a bot"). The 0.2.28 note that GAPIS answers without visitorData was
     * based on dQw4w9WgXcQ only and does not generalize. So when the GAPIS
     * visitor_id gives none, try the www endpoint with the same Android client
     * body — www returns a visitorData for it and the GAPIS player accepts it
     * (verified live 2026-11-30). Returns the visitorData and where it came
     * from ("gapis", "www", or "missing"); the attempt still goes ahead with
     * none when both fail.
     */
    private fun visitorData(downloader: Downloader): Pair<String?, String> {
        visitorDataFrom(downloader, visitorIdUrl)?.let { return it to "gapis" }
        visitorDataFrom(downloader, visitorIdWwwUrl)?.let { return it to "www" }
        return null to "missing"
    }

    /** One visitor_id POST; null when it fails or carries no visitorData. */
    private fun visitorDataFrom(downloader: Downloader, url: String): String? {
        val body = MiniJson.encode(contextJson(null)).toByteArray(Charsets.UTF_8)
        val response = try {
            downloader.postWithContentTypeJson(
                url, headers(), body, Localization.DEFAULT
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        if (response.responseCode() != 200) return null
        val text = response.responseBody() ?: return null
        return parseVisitorData(text)
    }

    private fun playerUrl(videoId: String): String =
        "$playerUrlBase?prettyPrint=false&t=${randomToken(12)}&id=$videoId"

    companion object {
        /** yt-dlp's current Android client (verified 2026-11-24). */
        const val ANDROID_CLIENT_VERSION = "21.26.364"
        const val ANDROID_USER_AGENT =
            "com.google.android.youtube/21.26.364 (Linux; U; Android 11) gzip"

        // 0.2.28: GAPIS (youtubei.googleapis.com) instead of www.youtube.com — the
        // anonymous Android player request answers 200 there (verified live
        // 2026-11-28), while www answers the phone's signed-in request with 400
        // and its anonymous retry with LOGIN_REQUIRED (0.2.27 phone test).
        internal const val VISITOR_ID_URL =
            "https://youtubei.googleapis.com/youtubei/v1/visitor_id?prettyPrint=false"
        /**
         * 0.2.31: the www visitor_id endpoint. www returns a visitorData for the
         * Android client too, and the GAPIS player accepts it (verified live
         * 2026-11-30 for IJq0yyWug1k) — so it is the fallback when GAPIS gives none.
         */
        internal const val VISITOR_ID_WWW_URL =
            "https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false"
        internal const val PLAYER_URL_BASE = "https://youtubei.googleapis.com/youtubei/v1/player"

        private const val TOKEN_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        internal fun headers(): Map<String, List<String>> = mapOf(
            "User-Agent" to listOf(ANDROID_USER_AGENT),
            "X-Goog-Api-Format-Version" to listOf("2"),
            "X-YouTube-Client-Name" to listOf("3"),
            "X-YouTube-Client-Version" to listOf(ANDROID_CLIENT_VERSION)
        )

        internal fun randomToken(length: Int): String =
            (1..length).map { TOKEN_ALPHABET.random() }.joinToString("")

        /** Mirrors NewPipe's `prepareJsonBuilder` for the Android client. */
        internal fun contextJson(visitorData: String?): Map<String, Any?> {
            val client = linkedMapOf<String, Any?>(
                "clientName" to "ANDROID",
                "clientVersion" to ANDROID_CLIENT_VERSION,
                "androidSdkVersion" to 30,
                "osName" to "Android",
                "osVersion" to "11",
                "hl" to "en",
                "gl" to "US",
                "utcOffsetMinutes" to 0
            )
            if (visitorData != null) client["visitorData"] = visitorData
            return mapOf(
                "context" to mapOf(
                    "client" to client,
                    "request" to mapOf(
                        "internalExperimentFlags" to emptyList<Any?>(),
                        "useSsl" to true
                    ),
                    "user" to mapOf("lockedSafetyMode" to false)
                )
            )
        }

        internal fun playerBody(videoId: String, visitorData: String?): Map<String, Any?> {
            val body = contextJson(visitorData).toMutableMap()
            body["videoId"] = videoId
            body["cpn"] = randomToken(16)
            body["contentCheckOk"] = true
            body["racyCheckOk"] = true
            return body
        }

        /** `responseContext.visitorData`, or null when the response is not usable. */
        internal fun parseVisitorData(json: String): String? {
            val root = try {
                MiniJson.parse(json) as? Map<*, *>
            } catch (_: Exception) {
                null
            } ?: return null
            val context = obj(root, "responseContext") ?: return null
            return str(context, "visitorData")?.takeIf { it.isNotBlank() }
        }

        /** Pure, so it is unit-tested without the network. Direct `url`s only: entries
         * that carry only a `signatureCipher` cannot be played without a decipherer. */
        internal fun parsePlayerResponse(videoId: String, json: String): YouTubeStreams {
            val root = try {
                MiniJson.parse(json) as? Map<*, *>
            } catch (_: Exception) {
                null
            } ?: return YouTubeStreams(
                videoId = videoId,
                failure = YouTubeFailure.INTERNAL,
                detail = "bad player json",
                source = "android"
            )
            val playability = obj(root, "playabilityStatus")
            val status = playability?.let { str(it, "status") }?.uppercase(Locale.ROOT)
            if (status != "OK") {
                // The server's reason/status can contain arbitrary text. Only use known codes.
                val detail = when (status) {
                    "LOGIN_REQUIRED", "AGE_CHECK_REQUIRED", "CONTENT_CHECK_REQUIRED",
                    "UNPLAYABLE", "ERROR", "LIVE_STREAM_OFFLINE" -> "playability:$status"
                    null -> "missing playability status"
                    else -> "unrecognized playability status"
                }
                return YouTubeStreams(
                    videoId = videoId,
                    failure = if (status == "LOGIN_REQUIRED") YouTubeFailure.REFUSED else YouTubeFailure.INTERNAL,
                    detail = detail,
                    source = "android"
                )
            }
            val streaming = obj(root, "streamingData")
                ?: return YouTubeStreams(
                    videoId = videoId,
                    failure = YouTubeFailure.EMPTY,
                    detail = "no streamingData",
                    source = "android"
                )
            // 0.2.26: YouTube sometimes replaces the real player response with
            // another video's ("not available on this app") — NewPipe checks for
            // exactly this on the visionOS path, and the phone's signed-in 0.2.25
            // test hit it there. Without the check the app could play the wrong
            // video; a substituted answer is a failure, not a stream.
            val details = obj(root, "videoDetails")
            val responseVideoId = details?.let { str(it, "videoId") }
            if (responseVideoId != videoId) {
                return YouTubeStreams(
                    videoId = videoId,
                    failure = YouTubeFailure.INTERNAL,
                    detail = "response videoId mismatch",
                    source = "android"
                )
            }
            val videos = mutableListOf<StreamCandidate>()
            val audios = mutableListOf<StreamCandidate>()
            // `formats` are progressive (muxed); `adaptiveFormats` are video-only or
            // audio-only, told apart by the mime type.
            for ((key, muxed) in listOf("formats" to true, "adaptiveFormats" to false)) {
                val entries = arr(streaming, key) ?: continue
                for (entry in entries) {
                    val format = entry as? Map<*, *> ?: continue
                    val url = playableHttpUrl(str(format, "url")) ?: continue
                    val mime = str(format, "mimeType").orEmpty()
                    val isAudio = mime.startsWith("audio/")
                    val candidate = StreamCandidate(
                        url = url,
                        height = parseHeight(str(format, "qualityLabel")),
                        bitrate = (num(format, "bitrate") as? Number)?.toInt() ?: 0,
                        hasAudio = muxed || isAudio
                    )
                    if (isAudio) audios += candidate
                    else if (mime.startsWith("video/")) videos += candidate
                }
            }
            val (videoUrl, audioUrl) = pickPlaybackStreams(videos, audios)
            if (videoUrl == null && audioUrl == null) {
                return YouTubeStreams(
                    videoId = videoId,
                    failure = YouTubeFailure.EMPTY,
                    detail = "no playable streams",
                    source = "android"
                )
            }
            return YouTubeStreams(
                videoId = videoId,
                title = details?.let { str(it, "title") }.orEmpty(),
                durationSeconds = details?.let { str(it, "lengthSeconds") }?.toLongOrNull(),
                videoUrl = videoUrl,
                audioUrl = audioUrl,
                videoOptions = videos.filter { it.hasAudio }.sortedByDescending { it.height },
                source = "android",
                videoHasAudio = videos.any { it.url == videoUrl && it.hasAudio }
            )
        }

        private fun obj(map: Map<*, *>, key: String): Map<*, *>? =
            map[key] as? Map<*, *>

        private fun str(map: Map<*, *>, key: String): String? = map[key] as? String

        private fun arr(map: Map<*, *>, key: String): List<*>? = map[key] as? List<*>

        private fun num(map: Map<*, *>, key: String): Any? = map[key]
    }
}
