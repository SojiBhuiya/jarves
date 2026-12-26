package com.sojibhuiya.jarves.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.sojibhuiya.jarves.intelligence.LinkAudio

/**
 * 0.0.118 safe link route. Facebook/Instagram login inside Jarves caused a
 * security block for Sojeeb, so Jarves never logs in there again. Instead:
 * public caption/metadata, opening the reel in his own already-logged-in
 * Facebook app with consented playback-audio capture, or a video file he
 * shares to Jarves.
 */
object ShareIntake {
    data class Shared(val text: String = "", val mediaUri: Uri? = null, val mimeType: String = "")

    @Volatile var pending: Shared? = null

    fun capture(intent: Intent?) {
        if (intent == null) return
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (text.isNotBlank() || uri != null) {
            pending = Shared(text, uri, intent.type.orEmpty())
        }
    }

    /** Expire Facebook/Instagram cookies left in Jarves' WebView. */
    fun clearSocialCookies() {
        runCatching {
            val cm = android.webkit.CookieManager.getInstance()
            val domains = listOf(
                "facebook.com", ".facebook.com", "www.facebook.com", "m.facebook.com",
                "instagram.com", ".instagram.com", "www.instagram.com"
            )
            val names = listOf("c_user", "xs", "datr", "sb", "fr", "sessionid", "ds_user_id", "csrftoken", "mid", "ig_did")
            for (domain in domains) for (name in names) {
                cm.setCookie("https://$domain/", "$name=; Max-Age=0; Path=/; Domain=$domain")
            }
            cm.flush()
        }
    }

    fun isSocialUrl(url: String): Boolean {
        val u = url.lowercase()
        return u.contains("facebook.com") || u.contains("fb.watch") ||
            u.contains("instagram.com")
    }

    /** Read a shared video/audio file (bounded) for Gemini transcription. */
    fun readSharedMedia(context: Context, shared: Shared): LinkAudio.Media? {
        val uri = shared.mediaUri ?: return null
        val mime = shared.mimeType.ifBlank {
            runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        }.ifBlank { "video/mp4" }
        val max = 12 * 1024 * 1024
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(max + 1)
                var total = 0
                while (total <= max) {
                    val read = input.read(buffer, total, buffer.size - total)
                    if (read <= 0) break
                    total += read
                }
                if (total == 0 || total > max) null else buffer.copyOf(total)
            }
        }.getOrNull() ?: return null
        return LinkAudio.Media(bytes, mime)
    }
}
