package com.sojibhuiya.jarves.intelligence

import java.net.HttpURLConnection
import java.net.URL

/**
 * 0.2.97: read a link the user gave — Facebook, Instagram, YouTube, any page.
 *
 * Follows share/redirect links to the real URL, then pulls what the page
 * itself publishes: og:title / og:description (Facebook and Instagram put
 * the post caption there for link previews), the page title, JSON-LD
 * description, visible text, and caption tracks when present (YouTube
 * timedtext). The result text goes to the model, which answers what the
 * post/video says. When a login wall or empty page gives nothing, the
 * result says so plainly — content is never invented.
 */
object LinkReader {

    private const val MAX_CHARS = 6_000
    private const val MAX_BYTES = 4_000_000

    data class Fetched(val finalUrl: String, val status: Int, val html: String)

    val CRAWLER_UA = "Mozilla/5.0 (compatible; JarvesLinkReader/1.0; +https://github.com/SojiBhuiya/jarves) facebookexternalhit/1.1"
    val MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

    /** Network fetch with redirect following. */
    fun fetch(url: String, userAgent: String = CRAWLER_UA): Fetched? {
        var current = url
        repeat(6) {
            val conn = (URL(current).openConnection() as? HttpURLConnection) ?: return null
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            // Link-preview crawler UA: Facebook/Instagram serve og: caption
            // tags to preview crawlers even when the page needs login.
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept-Language", "bn,en;q=0.8")
            // Session cookies from the in-app browser login (values never logged).
            if (userAgent != CRAWLER_UA) runCatching {
                android.webkit.CookieManager.getInstance().getCookie(current)
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { conn.setRequestProperty("Cookie", it) }
            val status = runCatching { conn.responseCode }.getOrDefault(-1)
            if (status in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) return Fetched(current, status, "")
                current = URL(URL(current), location).toString()
                return@repeat
            }
            val body = runCatching {
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                stream?.use { input ->
                    val buffer = ByteArray(MAX_BYTES)
                    var total = 0
                    while (total < MAX_BYTES) {
                        val read = input.read(buffer, total, MAX_BYTES - total)
                        if (read <= 0) break
                        total += read
                    }
                    String(buffer, 0, total, Charsets.UTF_8)
                }.orEmpty()
            }.getOrDefault("")
            conn.disconnect()
            return Fetched(current, status, body)
        }
        return Fetched(current, -1, "")
    }

    /** Extract ordinary URLs from a user message, excluding trailing sentence punctuation. */
    fun extractUrls(message: String): List<String> {
        val trailing = ".,!?;:)]}»"
        return Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
            .findAll(message)
            .map { match -> match.value.trimEnd { it in trailing } }
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)
            .toList()
    }

    /** Add fetched page/audio evidence to a user message before it reaches Gemini. */
    fun readMessageWithAudio(message: String, apiKey: String): String {
        val urls = extractUrls(message)
        if (urls.isEmpty()) return message
        val evidence = urls.joinToString("\n\n") { url -> readWithAudio(url, apiKey) }
        return buildString {
            append(message)
            append("\n\n--- LINK CONTENT READ BY JARVES (evidence for this question) ---\n")
            append(evidence)
            append("\n--- END LINK CONTENT ---\n")
            append("Use the extracted caption, transcript, and music/sound clues to answer. ")
            append("Do not claim you cannot open a platform link without using this evidence. ")
            append("If the platform blocks access, state exactly what could and could not be retrieved; never invent speech or song identity.")
        }
    }

    /** Full read: resolve + extract. Returns model-facing text. */
    fun read(url: String): String = readWithAudio(url, "")

    /**
     * Stage 2: like [read], plus — when no caption track exists — download
     * the page's published media and transcribe it with Gemini audio
     * understanding using the user's saved [apiKey]. Captionless Facebook /
     * Instagram reels are the main case. Any audio failure degrades to the
     * stage-1 text with an honest note; speech is never invented.
     */
    /** m.facebook / mbasic variants of a canonical Facebook URL; pure, tested. */
    fun facebookVariants(finalUrl: String): List<String> {
        if (!finalUrl.contains("facebook.com")) return emptyList()
        val path = runCatching { java.net.URL(finalUrl).let { it.path + (it.query?.let { q -> "?$q" } ?: "") } }.getOrDefault("")
        if (path.isBlank()) return emptyList()
        return listOf("https://m.facebook.com$path", "https://mbasic.facebook.com$path")
            .filter { it != finalUrl }
    }

    fun readWithAudio(url: String, apiKey: String): String {
        val fetched = runCatching { fetch(url) }.getOrNull()
            ?: return "LINK READ FAILED: could not reach $url. Tell the user plainly the link did not load; do not invent its content."
        val extracted = extract(fetched.finalUrl, fetched.html)
        val captions = youtubeCaptions(fetched.finalUrl, fetched.html)
        var heard = ""
        var audioNote = ""
        if (captions.isBlank() && apiKey.isNotBlank()) {
            // Crawler UA gets og: caption only; mobile/desktop pages carry
            // playable_url JSON. Try each route and say which failed.
            val attempts = mutableListOf<Pair<String, String>>("crawler" to fetched.html)
            if (LinkAudio.mediaUrl(fetched.html).isBlank()) {
                for ((label, ua) in listOf("mobile" to MOBILE_UA, "desktop" to DESKTOP_UA)) {
                    val page = runCatching { fetch(fetched.finalUrl, ua) }.getOrNull()
                    if (page != null && page.html.isNotBlank()) attempts += label to page.html
                    if (attempts.any { LinkAudio.mediaUrl(it.second).isNotBlank() }) break
                }
            }
            if (attempts.none { LinkAudio.mediaUrl(it.second).isNotBlank() }) {
                for (variant in facebookVariants(fetched.finalUrl)) {
                    val page = runCatching { fetch(variant, MOBILE_UA) }.getOrNull()
                    if (page != null && page.html.isNotBlank()) attempts += "m.facebook" to page.html
                    if (attempts.any { LinkAudio.mediaUrl(it.second).isNotBlank() }) break
                }
            }
            if (attempts.none { LinkAudio.mediaUrl(it.second).isNotBlank() }) {
                for (variant in LinkAudio.facebookCanonicalVariants(fetched.finalUrl)) {
                    val page = runCatching { fetch(variant, MOBILE_UA) }.getOrNull()
                    if (page != null && page.html.isNotBlank())
                        attempts += "canonical:${LinkAudio.hostPath(variant)}" to page.html
                    if (attempts.any { LinkAudio.mediaUrl(it.second).isNotBlank() }) break
                }
            }
            val result = LinkAudio.hearFromPages(apiKey, attempts, fetched.finalUrl)
            heard = result.first
            audioNote = result.second
        }
        return format(url, fetched, extracted, captions, heard, audioNote)
    }

    data class Extracted(val title: String, val description: String, val text: String)

    fun extract(finalUrl: String, html: String): Extracted {
        fun meta(property: String): String {
            val patterns = listOf(
                Regex("""<meta[^>]+property=["']$property["'][^>]+content=["']([^"']*)["']""", RegexOption.IGNORE_CASE),
                Regex("""<meta[^>]+content=["']([^"']*)["'][^>]+property=["']$property["']""", RegexOption.IGNORE_CASE),
                Regex("""<meta[^>]+name=["']$property["'][^>]+content=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
            )
            for (pattern in patterns) {
                val match = pattern.find(html)?.groupValues?.getOrNull(1)
                if (!match.isNullOrBlank()) return decodeEntities(match).trim()
            }
            return ""
        }
        val title = meta("og:title").ifBlank {
            Regex("""<title[^>]*>(.*?)</title>""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.let { decodeEntities(it).trim() }.orEmpty()
        }
        var description = meta("og:description").ifBlank { meta("description") }
        if (description.isBlank()) {
            description = Regex(""""description"\s*:\s*"((?:[^"\\]|\\.)*)"""")
                .find(html)?.groupValues?.getOrNull(1)
                ?.replace("\\n", " ")?.replace("\\\"", "\"")?.trim().orEmpty()
        }
        val text = visibleText(html)
        return Extracted(title, description, text)
    }

    fun visibleText(html: String): String {
        var body = html
            .replace(Regex("""(?is)<script.*?</script>"""), " ")
            .replace(Regex("""(?is)<style.*?</style>"""), " ")
            .replace(Regex("""(?is)<noscript.*?</noscript>"""), " ")
        body = body.replace(Regex("""(?s)<[^>]+>"""), " ")
        return decodeEntities(body).replace(Regex("""\s+"""), " ").trim()
    }

    fun decodeEntities(text: String): String = text
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .replace(Regex("""&#(\d+);""")) { match ->
            match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
        }
        .replace(Regex("""\\u([0-9a-fA-F]{4})""")) { match ->
            match.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: ""
        }

    /** YouTube caption track text when the page lists one; "" otherwise. */
    fun youtubeCaptions(finalUrl: String, html: String): String {
        if (!finalUrl.contains("youtube.com") && !finalUrl.contains("youtu.be")) return ""
        val baseUrl = Regex(""""baseUrl"\s*:\s*"(https://www\.youtube\.com/api/timedtext[^"]*)"""")
            .find(html)?.groupValues?.getOrNull(1)?.replace("\\u0026", "&")
            ?: return ""
        val fetched = runCatching { fetch(baseUrl) }.getOrNull() ?: return ""
        return parseTimedText(fetched.html)
    }

    fun parseTimedText(xml: String): String =
        Regex("""<text[^>]*>(.*?)</text>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml)
            .map { decodeEntities(it.groupValues[1]).trim() }
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun format(originalUrl: String, fetched: Fetched, extracted: Extracted, captions: String, heard: String = "", audioNote: String = ""): String {
        val loginWall = fetched.html.contains("login", ignoreCase = true) &&
            extracted.description.isBlank() && captions.isBlank() &&
            (fetched.finalUrl.contains("facebook.com") || fetched.finalUrl.contains("instagram.com"))
        val parts = mutableListOf<String>()
        parts += "LINK READ: $originalUrl"
        if (fetched.finalUrl != originalUrl) parts += "Real URL after redirects: ${fetched.finalUrl}"
        if (extracted.title.isNotBlank()) parts += "Title: ${extracted.title}"
        if (extracted.description.isNotBlank()) parts += "Caption/description: ${extracted.description}"
        if (captions.isNotBlank()) parts += "Spoken words (captions): ${captions.take(MAX_CHARS)}"
        if (heard.isNotBlank()) parts += "Heard from the video audio (transcribed):\n${heard.take(MAX_CHARS)}"
        if (heard.isBlank() && audioNote.isNotBlank()) parts += "Audio route: $audioNote Tell the user honestly the caption was readable but the video sound could not be retrieved; do not invent speech or song."
        val usefulText = extracted.text
            .takeIf { it.length > 80 && !it.contains("Log in", ignoreCase = true).and(it.length < 400) }
        if (captions.isBlank() && heard.isBlank() && usefulText != null) {
            parts += "Page text: ${usefulText.take(MAX_CHARS)}"
        }
        if (extracted.title.isBlank() && extracted.description.isBlank() && captions.isBlank() && heard.isBlank() && usefulText == null) {
            parts += if (loginWall) {
                "RESULT: the page needs login and gave no caption text. Tell the user plainly: " +
                    "this link is behind a login wall, so its content could not be read. Do not invent what it says."
            } else {
                "RESULT: no readable caption or text was found at this link (status ${fetched.status}). " +
                    "Tell the user plainly it could not be read; do not invent what it says."
            }
        } else {
            parts += "Answer the user from this content only, in their language. " +
                "If spoken words are not in it, say the caption/text is what was readable; do not invent speech. " +
                "If MUSIC names a song or lyric, you may search the web to find the original full track."
        }
        return parts.joinToString("\n").take(MAX_CHARS + 1_000)
    }
}
