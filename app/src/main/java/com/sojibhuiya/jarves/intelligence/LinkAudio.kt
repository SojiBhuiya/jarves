package com.sojibhuiya.jarves.intelligence

import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stage 2 of link reading: hear what a captionless video says.
 *
 * The page HTML usually carries a direct media URL (og:video, playable_url,
 * contentUrl, <video src>). We download a bounded slice of that media and
 * send it inline to Gemini audio/video understanding with the user's own
 * saved API key — the same key route the Noor Link text reply uses. The
 * model transcribes speech and reports music clues (song/artist/lyrics when
 * recognisable) so a later search step can find the original track.
 *
 * Honesty rules match LinkReader: if no media URL is published, the media
 * is too large, or Gemini fails, the result says so plainly and nothing is
 * invented.
 */
object LinkAudio {

    /** Gemini inline requests cap near 20 MB total; base64 adds ~33%. */
    private const val MAX_MEDIA_BYTES = 12_000_000

    private val PREFERRED_MODELS = listOf(
        "gemini-3.8-flash",
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-flash-latest",
        "gemini-2.5-flash"
    )

    /** Fallback if no context yet to read the platform default UA from. */
    private const val FALLBACK_UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    /**
     * Facebook treats the Android WebView UA as a request to open its native
     * app. In particular, a reel can then bounce to fb://fullscreen_video/
     * instead of rendering its HTML5 player. Use desktop Chrome for the
     * Facebook family only; YouTube, Instagram and general pages keep their
     * existing UA.
     */
    private const val FACEBOOK_WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private fun isFacebookFamilyUrl(url: String): Boolean {
        val host = runCatching { java.net.URI(url.trim()).host?.lowercase() }.getOrNull()
            ?: return false
        return listOf("facebook.com", "fb.watch", "fb.com", "fbcdn.net")
            .any { host == it || host.endsWith(".$it") }
    }

    /** Pure UA choice for a visible WebView or its media request. */
    fun userAgentForUrl(url: String, defaultUa: String): String =
        if (isFacebookFamilyUrl(url)) FACEBOOK_WEB_UA else defaultUa

    /**
     * 0.0.116/0.0.117: clean the platform default WebView UA by stripping
     * the WebView markers ("; wv", "Version/4.0 "). This is the default for
     * ordinary pages; Facebook pages use [userAgentForUrl] instead, because
     * an Android WebView identity can make Facebook open its native app.
     * Pure; unit-tested.
     */
    fun cleanUserAgent(raw: String): String = raw
        .replace("; wv", "")
        .replace("Version/4.0 ", "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { FALLBACK_UA }

    @Volatile private var cachedUa: String = ""
    fun browserUa(): String {
        if (cachedUa.isNotBlank()) return cachedUa
        val ctx = appContext
        val ua = if (ctx != null) runCatching {
            cleanUserAgent(android.webkit.WebSettings.getDefaultUserAgent(ctx))
        }.getOrDefault(FALLBACK_UA) else FALLBACK_UA
        if (ctx != null) cachedUa = ua
        return ua
    }

    /** CDN media request worth capturing in shouldInterceptRequest. Pure; tested. */
    fun isCdnMediaUrl(url: String): Boolean {
        val u = url.lowercase()
        val hostOk = u.contains(".fbcdn.net") || u.contains("scontent") ||
            u.contains(".cdninstagram.com")
        if (!hostOk) return false
        val path = u.substringBefore('?')
        return path.endsWith(".mp4") || path.endsWith(".mpd") ||
            path.endsWith(".m4s") || u.contains("video_mp4") || u.contains(".mp4")
    }

    /** Visible-browser reel routes: m.facebook first, then www. Pure; tested. */
    fun reelVisibleUrls(pageUrl: String): List<String> {
        if (!pageUrl.contains("facebook.com")) return listOf(pageUrl)
        val id = Regex("/(?:reel|videos)/(\\d+)").find(pageUrl)?.groupValues?.getOrNull(1)
            ?: Regex("[?&]v=(\\d+)").find(pageUrl)?.groupValues?.getOrNull(1)
            ?: return listOf(pageUrl)
        return listOf(
            "https://m.facebook.com/reel/$id",
            "https://www.facebook.com/reel/$id"
        ).distinct()
    }

    /**
     * Login cookie NAMES present (c_user/xs) — yes/no only, values never
     * read into diagnostics. Pure parse; unit-tested.
     */
    fun loginCookieFlags(cookieHeader: String?): String {
        val names = cookieHeader.orEmpty().split(';')
            .map { it.substringBefore('=').trim() }.toSet()
        return "c_user=${if ("c_user" in names) "yes" else "no"} " +
            "xs=${if ("xs" in names) "yes" else "no"}"
    }
    fun loginCookieFlagsFor(url: String): String = loginCookieFlags(
        runCatching { android.webkit.CookieManager.getInstance().getCookie(url) }.getOrNull()
    )

    /** True when a final URL is a login/checkpoint wall. Pure; tested. */
    fun isLoginWall(url: String): Boolean {
        val u = url.lowercase()
        return u.contains("/login") || u.contains("checkpoint") ||
            u.contains("/recover") || u.contains("two_step")
    }

    /**
     * Rebuild an https URL from a non-http scheme Facebook tries to bounce
     * to (fb://, intent://). "" when nothing plausible. Pure; tested.
     */
    fun rebuildHttpsUrl(raw: String): String {
        val u = raw.trim()
        // Facebook's native-app bounce for a reel/video is not an HTTPS
        // path. Turn it back into the canonical watch URL; loading
        // /fullscreen_video/<id> over HTTPS just produces another error.
        if (u.startsWith("fb://fullscreen_video/", ignoreCase = true) ||
            u.startsWith("fbapi://fullscreen_video/", ignoreCase = true)
        ) {
            val id = Regex("^(?:fb|fbapi)://fullscreen_video/(\\d+)(?:[/?#]|$)", RegexOption.IGNORE_CASE)
                .find(u)?.groupValues?.getOrNull(1)
            return id?.let { "https://www.facebook.com/watch/?v=$it" }.orEmpty()
        }
        if (u.startsWith("intent://")) {
            val rest = u.removePrefix("intent://").substringBefore('#')
            val scheme = Regex("scheme=([a-z]+)").find(u)?.groupValues?.getOrNull(1) ?: "https"
            return if (rest.isNotBlank()) "$scheme://$rest" else ""
        }
        if (u.startsWith("fb://") || u.startsWith("fbapi://")) {
            val rest = u.substringAfter("://").trimStart('/')
            // fb://profile/<id>, fb://watch/<id> style deep links.
            val path = rest.substringBefore('?')
            return if (path.isNotBlank()) "https://www.facebook.com/$path" else ""
        }
        return ""
    }

    private val MEDIA_KEYS = listOf(
        "playable_url_quality_hd",
        "playable_url",
        "browser_native_hd_url",
        "browser_native_sd_url",
        "sd_url",
        "hd_url",
        "video_url",
        "contentUrl",
        "content_url"
    )

    /** First direct media URL the page publishes, or "". Pure; unit-tested. */
    fun mediaUrl(html: String): String {
        fun clean(raw: String): String = LinkReader.decodeEntities(raw)
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .trim()

        // og:video / twitter:player:stream meta tags, either attribute order.
        for (property in listOf("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream")) {
            val patterns = listOf(
                Regex("""<meta[^>]+property=["']$property["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
                Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']$property["']""", RegexOption.IGNORE_CASE),
                Regex("""<meta[^>]+name=["']$property["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            )
            for (pattern in patterns) {
                val found = pattern.find(html)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty()
                if (found.startsWith("http")) return found
            }
        }
        // Instagram embeds "video_versions":[{"type":101,"url":"https://..."}].
        val version = Regex(""""video_versions"\s*:\s*\[.*?"url"\s*:\s*"((?:[^"\\]|\\.)*)"""",
            RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty()
        if (version.startsWith("http")) return version
        // JSON fields Facebook/Instagram/JSON-LD embed in the page.
        for (key in MEDIA_KEYS) {
            val found = Regex(""""$key"\s*:\s*"((?:[^"\\]|\\.)*)"""")
                .find(html)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty()
            if (found.startsWith("http")) return found
        }

        // DASH manifest embedded in GraphQL/script JSON: BaseURL entries.
        val dash = Regex("\"dash_manifest\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            .find(html)?.groupValues?.getOrNull(1).orEmpty()
        if (dash.isNotBlank()) {
            val xml = clean(dash).replace("\\u003C","<").replace("\\u003E",">")
                .replace("&amp;","&").replace("&lt;","<").replace("&gt;",">")
            val base = Regex("<BaseURL>([^<]+)</BaseURL>").findAll(xml)
                .map { it.groupValues[1].trim() }.firstOrNull { it.startsWith("http") }
            if (!base.isNullOrBlank()) return base
        }
        // Plain <video>/<source> tags.
        val tag = Regex("""<(?:video|source)[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty()
        if (tag.startsWith("http")) return tag
        return ""
    }

    data class Media(val bytes: ByteArray, val mimeType: String)

    @Volatile var lastDownloadStatus: Int = -1
    @Volatile var lastDownloadBytes: Int = 0
    /** Bounded media download following redirects; null when unusable. */
    fun download(url: String, referer: String = ""): Media? {
        var current = url
        repeat(6) {
            val conn = (URL(current).openConnection() as? HttpURLConnection) ?: return null
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10_000
            conn.readTimeout = 30_000
            // Use the same browser identity as the page that supplied this
            // media URL, so Facebook does not classify the download as an
            // native-app request either.
            conn.setRequestProperty("User-Agent", userAgentForUrl(referer.ifBlank { current }, browserUa()))
            if (referer.isNotBlank()) conn.setRequestProperty("Referer", referer)
            // 0.0.118: never send session cookies anywhere.
            val status = runCatching { conn.responseCode }.getOrDefault(-1)
            lastDownloadStatus = status
            if (status in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) return null
                current = URL(URL(current), location).toString()
                return@repeat
            }
            if (status !in 200..299) {
                conn.disconnect()
                return null
            }
            val declared = conn.contentLengthLong
            if (declared > MAX_MEDIA_BYTES) {
                conn.disconnect()
                return null
            }
            val mime = conn.contentType?.substringBefore(';')?.trim().orEmpty()
                .takeIf { it.startsWith("video/") || it.startsWith("audio/") }
                ?: if (current.contains(".mp3") || current.contains(".m4a")) "audio/mpeg" else "video/mp4"
            val bytes = runCatching {
                conn.inputStream.use { input ->
                    val buffer = ByteArray(MAX_MEDIA_BYTES + 1)
                    var total = 0
                    while (total <= MAX_MEDIA_BYTES) {
                        val read = input.read(buffer, total, buffer.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    if (total == 0 || total > MAX_MEDIA_BYTES) null else buffer.copyOf(total)
                }
            }.getOrNull()
            conn.disconnect()
            lastDownloadBytes = bytes?.size ?: 0
            return bytes?.let { Media(it, mime) }
        }
        return null
    }

    /**
     * Transcribe + music clues for [media] via Gemini. Returns model text,
     * or "" on any failure (caller reports honestly, never invents).
     */
    fun transcribe(apiKey: String, media: Media): String {
        if (apiKey.isBlank()) return ""
        val prompt = """
            Listen to this media carefully.
            1) TRANSCRIPT: write exactly what is spoken, in the spoken language. If nobody speaks, write "no speech".
            2) MUSIC: if music plays, name the song and artist if you recognise them; quote any clear lyric line; otherwise describe the music briefly. If no music, write "no music".
            3) SOUNDS: one short line for other notable sounds, or "none".
            Use exactly those three labelled lines. Do not invent words you cannot hear.
        """.trimIndent()
        val payload = JSONObject()
            .put(
                "contents", JSONArray().put(
                    JSONObject().put("role", "user").put(
                        "parts", JSONArray()
                            .put(JSONObject().put("text", prompt))
                            .put(
                                JSONObject().put(
                                    "inlineData", JSONObject()
                                        .put("mimeType", media.mimeType)
                                        .put("data", Base64.getEncoder().encodeToString(media.bytes))
                                )
                            )
                    )
                )
            )
            .put("generationConfig", JSONObject().put("temperature", 0.2).put("maxOutputTokens", 2000))
            .toString()

        for (model in PREFERRED_MODELS) {
            val answer = runCatching {
                val conn = URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
                ).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 15_000
                conn.readTimeout = 60_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", apiKey)
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val status = conn.responseCode
                val raw = (if (status in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText().orEmpty()
                conn.disconnect()
                if (status !in 200..299) return@runCatching ""
                val parts = JSONObject(raw).optJSONArray("candidates")
                    ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                buildString {
                    if (parts != null) for (i in 0 until parts.length()) {
                        append(parts.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }.trim()
            }.getOrDefault("")
            if (answer.isNotBlank()) return answer
        }
        return ""
    }


    /** Pure prompt for the organised Bengali answer; unit-testable. */
    fun explainPrompt(question: String, captionEvidence: String, heard: String): String = """
        তুমি Jarves, সজীবের বন্ধুর মতো সহকারী। নিচের reel/video সম্পর্কে প্রমাণ দেওয়া আছে:
        caption/পেজের তথ্য আর ভিডিওর শব্দ শুনে পাওয়া কথা/গানের সূত্র।
        সজীবের প্রশ্ন: ${question.ifBlank { "এই reel-টা কী, ভেতরে কী বলছে বা কোন গান বাজছে?" }}

        Caption evidence:
        ${captionEvidence.take(2500)}

        Heard from audio:
        ${heard.take(2500)}

        Google Search ব্যবহার করে যাচাই করো: এটা কোন নাটক/সিরিজ/সিনেমার দৃশ্য, কারা অভিনয় করেছে,
        গান থাকলে original গানের নাম ও শিল্পী কী। Caption-এর hashtag/নামকে অন্ধভাবে সত্য ধরো না;
        শোনা কথা, caption আর search ফল মিলিয়ে বিচার করো।

        উত্তর দাও সুন্দর গোছানো বাংলায়, বন্ধুর মতো করে — কাঁচা TRANSCRIPT/MUSIC/SOUNDS তালিকা নয়।
        সাজাও এভাবে: প্রথমে এক লাইনে এটা কী (নাটক/গান/দৃশ্য), তারপর ভেতরে কী শোনা গেল,
        তারপর গান থাকলে original গান কোনটা। নিশ্চিত না হলে স্পষ্ট বলো "নিশ্চিত নই" এবং কেন।
        প্রমাণে নেই এমন নাম/কথা বানিও না।
    """.trimIndent()

    /**
     * 0.0.119: turn raw heard clues + caption into an organised Bengali
     * answer, identifying drama/song via Google Search grounding (same
     * tool NoorLink text replies use). Falls back to ungrounded, then to
     * a plain Bengali wrapper — never returns the raw labelled list.
     */
    fun explainReel(apiKey: String, question: String, captionEvidence: String, heard: String): String {
        if (heard.isBlank()) return ""
        val fallback = "সজীব, reel-টা শুনলাম। ভেতরে যা শুনেছি: " +
            heard.replace(Regex("""(?im)^\s*\d?\)?\s*(TRANSCRIPT|MUSIC|SOUNDS)\s*:\s*"""), "")
                .replace("\n", " ").trim() +
            " — তবে এটা কোন নাটক বা কোন original গান, সেটা নিশ্চিতভাবে বের করতে পারলাম না।"
        if (apiKey.isBlank()) return fallback
        val prompt = explainPrompt(question, captionEvidence, heard)
        for (model in PREFERRED_MODELS) {
            for (grounded in listOf(true, false)) {
                val answer = runCatching {
                    val payload = JSONObject()
                        .put("contents", JSONArray().put(
                            JSONObject().put("role", "user")
                                .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                        ))
                        .put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 1500))
                        .apply { if (grounded) put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject()))) }
                        .toString()
                    val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                        .openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"; conn.connectTimeout = 15_000; conn.readTimeout = 60_000
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("x-goog-api-key", apiKey)
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val status = conn.responseCode
                    val raw = (if (status in 200..299) conn.inputStream else conn.errorStream)
                        ?.bufferedReader()?.readText().orEmpty()
                    conn.disconnect()
                    if (status !in 200..299) return@runCatching ""
                    val parts = JSONObject(raw).optJSONArray("candidates")
                        ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                    buildString {
                        if (parts != null) for (i in 0 until parts.length()) {
                            append(parts.optJSONObject(i)?.optString("text").orEmpty())
                        }
                    }.trim()
                }.getOrDefault("")
                if (answer.isNotBlank()) return answer
            }
        }
        return fallback
    }

    /**
     * Full stage-2 pass for a fetched page: find media, download, transcribe.
     * Returns "" when there is nothing to hear or hearing failed.
     */
    fun hearPage(apiKey: String, html: String, pageUrl: String = ""): String {
        val url = mediaUrl(html)
        if (url.isBlank()) return ""
        val media = runCatching { download(url, pageUrl) }.getOrNull() ?: return ""
        return transcribe(apiKey, media)
    }

    /** Metadata-only diagnostics sink (kind=diagnostics to Noor); never cookie values/transcripts. */
    @Volatile var diagnosticsSink: ((String) -> Unit)? = null
    data class VisibleResult(val mediaUrl: String, val finalUrl: String, val htmlLength: Int, val videoCount: Int, val diagnostics: String = "", val candidates: List<String> = emptyList(), val loginWall: Boolean = false)
    /** Visible in-app browser extraction, wired by MainActivity. Blocking; call off main thread. */
    @Volatile var visibleExtractor: ((String) -> VisibleResult?)? = null
    fun cookiePresent(url: String): Boolean = runCatching {
        !android.webkit.CookieManager.getInstance().getCookie(url).isNullOrBlank()
    }.getOrDefault(false)
    fun hostPath(url: String): String = runCatching { val u=URL(url); u.host+u.path }.getOrDefault("unknown")
    /** Canonical FB variants from reel/watch/video ids; pure, tested. */
    fun facebookCanonicalVariants(finalUrl: String): List<String> {
        if (!finalUrl.contains("facebook.com")) return emptyList()
        val id = Regex("/(?:reel|videos)/(\\d+)").find(finalUrl)?.groupValues?.getOrNull(1)
            ?: Regex("[?&]v=(\\d+)").find(finalUrl)?.groupValues?.getOrNull(1) ?: return emptyList()
        return listOf(
            "https://www.facebook.com/watch/?v=$id",
            "https://www.facebook.com/reel/$id",
            "https://m.facebook.com/watch/?v=$id",
            "https://m.facebook.com/reel/$id"
        ).filter { it != finalUrl }.distinct()
    }

    /** App context for the WebView fallback; set once from MainActivity. */
    @Volatile var appContext: android.content.Context? = null


    /** Public embed routes (no login needed for public reels). Pure; tested. */
    fun embedUrls(pageUrl: String): List<String> {
        val enc = java.net.URLEncoder.encode(pageUrl, "UTF-8")
        val out = mutableListOf<String>()
        if (pageUrl.contains("facebook.com")) out += "https://www.facebook.com/plugins/video.php?href=$enc&show_text=false"
        Regex("instagram\\.com/(?:reel|p)/([A-Za-z0-9_-]+)").find(pageUrl)?.let {
            out += "https://www.instagram.com/reel/${it.groupValues[1]}/embed/captioned/"
        }
        return out
    }
    /** Tokenless oEmbed for public FB video -> iframe embed src, or "". */
    fun oEmbedIframeUrl(pageUrl: String): String {
        if (!pageUrl.contains("facebook.com")) return ""
        return runCatching {
            val enc = java.net.URLEncoder.encode(pageUrl, "UTF-8")
            val conn = URL("https://www.facebook.com/plugins/video/oembed.json/?url=$enc").openConnection() as HttpURLConnection
            conn.connectTimeout = 10000; conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", userAgentForUrl(pageUrl, browserUa()))
            if (conn.responseCode !in 200..299) return@runCatching ""
            val raw = conn.inputStream.bufferedReader().readText(); conn.disconnect()
            val html = JSONObject(raw).optString("html")
            Regex("src=[\"']([^\"']+)[\"']").find(html)?.groupValues?.getOrNull(1)
                ?.replace("&amp;","&").orEmpty()
        }.getOrDefault("")
    }
    /** Strip DASH byte-range params so the full file downloads. Pure; tested. */
    fun stripByteRange(url: String): String {
        val q = url.indexOf('?')
        if (q < 0) return url
        val base = url.substring(0, q)
        val kept = url.substring(q + 1).split('&').filter {
            it.isNotEmpty() && !it.startsWith("bytestart=") && !it.startsWith("byteend=")
        }
        return if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")
    }
    /** True when downloaded media has an audio track (MediaExtractor). */
    fun hasAudioTrack(media: Media): Boolean = runCatching {
        val f = java.io.File.createTempFile("jarves-media", ".mp4")
        try {
            f.writeBytes(media.bytes)
            val ex = android.media.MediaExtractor(); ex.setDataSource(f.absolutePath)
            var found = false
            for (i in 0 until ex.trackCount) {
                val mime = ex.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) found = true
            }
            ex.release(); found
        } finally { f.delete() }
    }.getOrDefault(false)

    /**
     * Try each fetched page variant, then an in-app WebView that lets the
     * page's own player resolve <video> src. Returns heard text + an honest
     * route note naming what failed.
     */
    fun hearFromPages(apiKey: String, pages: List<Pair<String, String>>, pageUrl: String): Pair<String, String> {
        val tried = mutableListOf<String>()
        val diag = mutableListOf<String>()
        diag += "canonical=${hostPath(pageUrl)} cookie=${if (cookiePresent(pageUrl)) "yes" else "no"} login_cookies[${loginCookieFlagsFor("https://www.facebook.com/")}] m_login_cookies[${loginCookieFlagsFor("https://m.facebook.com/")}] ua=${browserUa().take(60)}"
        fun attempt(label: String, url: String): String? {
            if (url.isBlank()) { tried += "$label: no media URL in page"; diag += "$label media=no"; return null }
            diag += "$label media=yes host=${hostPath(url).substringBefore('/')}"
            val media = runCatching { download(url, pageUrl) }.getOrNull()
            diag += "$label download_status=$lastDownloadStatus bytes=$lastDownloadBytes"
            if (media == null) { tried += "$label: media download failed/too large"; return null }
            val heard = transcribe(apiKey, media)
            diag += "$label transcription=${if (heard.isNotBlank()) "ok" else "failed"}"
            if (heard.isNotBlank()) return heard
            tried += "$label: transcription failed"; return null
        }
        for ((label, html) in pages) {
            diag += "$label html_len=${html.length}"
            attempt(label, mediaUrl(html))?.let {
                diagnosticsSink?.invoke("link_audio " + diag.joinToString(" | "))
                return it to "heard via $label page."
            }
        }
        // Primary: SAME visible in-app browser/session as login, network
        // capture of fbcdn/cdninstagram mp4 requests + DOM polling.
        var loginWallSeen = false
        fun tryVisible(label: String, url: String): String? {
            val visible: VisibleResult? = null // 0.0.118: logged-in WebView extraction disabled for safety
            if (visible == null) { diag += "$label unavailable"; return null }
            if (visible.loginWall || isLoginWall(visible.finalUrl)) { loginWallSeen = true; diag += "$label login_wall=yes" }
            diag += "$label final=${hostPath(visible.finalUrl)} html_len=${visible.htmlLength} videos=${visible.videoCount} ${visible.diagnostics}".trim()
            val cands = (listOf(visible.mediaUrl) + visible.candidates)
                .map { stripByteRange(it) }.filter { it.startsWith("http") }.distinct()
            diag += "$label candidates=${cands.size}"
            var fallback: Media? = null
            // The deep-link recovery may have moved the player from /reel/
            // to /watch/. Use that actual HTTPS page as the CDN Referer;
            // Facebook's media host can reject a stale/original referer.
            val mediaReferer = visible.finalUrl.takeIf { it.startsWith("http") }
                ?.ifBlank { pageUrl } ?: pageUrl
            for (cand in cands.take(6)) {
                val media = runCatching { download(cand, mediaReferer) }.getOrNull() ?: continue
                val audio = hasAudioTrack(media)
                diag += "$label cand host=${hostPath(cand).substringBefore('/')} bytes=${media.bytes.size} audio=$audio"
                if (audio) {
                    val heard = transcribe(apiKey, media)
                    if (heard.isNotBlank()) return heard
                } else if (fallback == null) fallback = media
            }
            fallback?.let { val heard = transcribe(apiKey, it); if (heard.isNotBlank()) return heard }
            tried += "$label: no usable media candidate"; return null
        }
        // m.facebook.com/reel/<id> first, then www — inside the visible
        // WebView session only (no cookie-bearing HTTP fetches).
        for ((i, route) in reelVisibleUrls(pageUrl).withIndex()) {
            tryVisible("visible$i:${hostPath(route)}", route)?.let {
                diagnosticsSink?.invoke("link_audio " + diag.joinToString(" | "))
                return it to "heard via visible in-app browser."
            }
            if (loginWallSeen) {
                diagnosticsSink?.invoke("link_audio " + diag.joinToString(" | "))
                return "" to "Facebook is showing a login/checkpoint page in Jarves' " +
                    "browser, so the reel could not be heard. The browser has been " +
                    "left open on that page: tell the user in Bengali to log in " +
                    "there (Jarves-এর browser-এ Facebook login করো), then ask again. " +
                    "Do not invent speech or song."
            }
        }
        val embeds = (listOf(oEmbedIframeUrl(pageUrl)) + embedUrls(pageUrl)).filter { it.isNotBlank() }.distinct()
        for ((i, embed) in embeds.withIndex()) {
            tryVisible("embed$i", embed)?.let {
                diagnosticsSink?.invoke("link_audio " + diag.joinToString(" | "))
                return it to "heard via public embed."
            }
        }
        diagnosticsSink?.invoke("link_audio " + diag.joinToString(" | "))
        return "" to "could not retrieve video audio (${tried.joinToString("; ")})."
    }

    /**
     * Load [pageUrl] in a hidden WebView sharing the visible browser's
     * CookieManager + UA, so Sojeeb's in-app Facebook/Instagram login applies.
     * Polls while the player resolves: scrolls, clicks play, reads <video> src
     * and the full page HTML (chunked) and parses playable_url /
     * video_versions from that logged-in HTML. Bounded at ~45 s.
     */
    @Volatile var lastWebViewFinalUrl: String = ""
    @Volatile var lastWebViewHtmlLength: Int = 0
    @Volatile var lastWebViewVideoCount: Int = 0
    fun webViewMediaUrl(pageUrl: String): String {
        val ctx = appContext ?: return ""
        val latch = java.util.concurrent.CountDownLatch(1)
        val result = java.util.concurrent.atomic.AtomicReference("")
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching {
                val cookies = android.webkit.CookieManager.getInstance()
                cookies.setAcceptCookie(true)
                val web = android.webkit.WebView(ctx)
                cookies.setAcceptThirdPartyCookies(web, true)
                web.settings.javaScriptEnabled = true
                web.settings.domStorageEnabled = true
                web.settings.mediaPlaybackRequiresUserGesture = false
                web.settings.userAgentString = userAgentForUrl(pageUrl, browserUa())
                var finished = false
                fun finish(url: String) {
                    if (finished) return
                    finished = true
                    if (url.startsWith("http")) result.set(url)
                    runCatching { cookies.flush() }
                    latch.countDown()
                    runCatching { web.destroy() }
                }
                fun poll(attempt: Int) {
                    if (finished) return
                    if (attempt > 5) { finish(""); return }
                    // Nudge the player: scroll the reel into view and press play.
                    web.evaluateJavascript(
                        "(function(){window.scrollTo(0,300);" +
                            "var v=document.querySelector('video');" +
                            "if(v){try{v.muted=true;v.play();}catch(e){}}" +
                            "var b=document.querySelector('[aria-label*=Play],[aria-label*=play]');" +
                            "if(b){try{b.click();}catch(e){}}" +
                            "return v?(v.currentSrc||v.src||''):'';})()"
                    ) { value ->
                        val clean = value?.trim()?.trim('"')
                            ?.replace("\\u0026", "&")?.replace("\\/", "/").orEmpty()
                        if (clean.startsWith("http") && !clean.startsWith("blob:")) {
                            finish(clean); return@evaluateJavascript
                        }
                        // Logged-in page HTML, chunked (evaluateJavascript results
                        // are unreliable for multi-MB strings in one shot).
                        web.evaluateJavascript(
                            "document.documentElement?document.documentElement.outerHTML.length:0"
                        ) { lenValue ->
                            val total = lenValue?.trim()?.toIntOrNull() ?: 0
                            lastWebViewHtmlLength = total
                            lastWebViewFinalUrl = web.url ?: lastWebViewFinalUrl
                            web.evaluateJavascript("document.querySelectorAll('video').length") { n -> lastWebViewVideoCount = n?.trim()?.toIntOrNull() ?: 0 }
                            if (total <= 0) {
                                web.postDelayed({ poll(attempt + 1) }, 2500)
                                return@evaluateJavascript
                            }
                            val cap = minOf(total, 4_000_000)
                            val html = StringBuilder()
                            fun chunk(from: Int) {
                                if (finished) return
                                if (from >= cap) {
                                    val found = mediaUrl(html.toString())
                                    if (found.isNotBlank()) finish(found)
                                    else web.postDelayed({ poll(attempt + 1) }, 2500)
                                    return
                                }
                                val to = minOf(from + 150_000, cap)
                                web.evaluateJavascript(
                                    "document.documentElement.outerHTML.substring($from,$to)"
                                ) { part ->
                                    val text = runCatching {
                                        org.json.JSONArray("[" + (part ?: "\"\"") + "]")
                                            .optString(0)
                                    }.getOrDefault("")
                                    html.append(text)
                                    chunk(to)
                                }
                            }
                            chunk(0)
                        }
                    }
                }
                web.webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: android.webkit.WebView, url: String) {
                        lastWebViewFinalUrl = url
                        runCatching { cookies.flush() }
                        view.postDelayed({ poll(0) }, 3000)
                    }
                }
                web.loadUrl(pageUrl)
            }.onFailure { latch.countDown() }
        }
        latch.await(50, java.util.concurrent.TimeUnit.SECONDS)
        return result.get()
    }
}
