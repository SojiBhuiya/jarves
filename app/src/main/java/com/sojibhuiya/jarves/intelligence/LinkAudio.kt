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

    private val MEDIA_KEYS = listOf(
        "playable_url_quality_hd",
        "playable_url",
        "browser_native_hd_url",
        "browser_native_sd_url",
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
        // JSON fields Facebook/Instagram/JSON-LD embed in the page.
        for (key in MEDIA_KEYS) {
            val found = Regex(""""$key"\s*:\s*"((?:[^"\\]|\\.)*)"""")
                .find(html)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty()
            if (found.startsWith("http")) return found
        }
        // Plain <video>/<source> tags.
        val tag = Regex("""<(?:video|source)[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty()
        if (tag.startsWith("http")) return tag
        return ""
    }

    data class Media(val bytes: ByteArray, val mimeType: String)

    /** Bounded media download following redirects; null when unusable. */
    fun download(url: String): Media? {
        var current = url
        repeat(6) {
            val conn = (URL(current).openConnection() as? HttpURLConnection) ?: return null
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10_000
            conn.readTimeout = 30_000
            conn.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
            )
            val status = runCatching { conn.responseCode }.getOrDefault(-1)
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

    /**
     * Full stage-2 pass for a fetched page: find media, download, transcribe.
     * Returns "" when there is nothing to hear or hearing failed.
     */
    fun hearPage(apiKey: String, html: String): String {
        val url = mediaUrl(html)
        if (url.isBlank()) return ""
        val media = runCatching { download(url) }.getOrNull() ?: return ""
        return transcribe(apiKey, media)
    }
}
