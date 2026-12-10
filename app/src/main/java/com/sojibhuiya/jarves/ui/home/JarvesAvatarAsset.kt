package com.sojibhuiya.jarves.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64

/**
 * 0.2.60: the home-page avatar, the subdued cyan hologram portrait approved in chat
 * (media-generation-voice-jarves-memory-skills-ch-0-af92efcc-...webp).
 *
 * The GitHub write path only carries UTF-8 text, so the picture cannot be
 * pushed as a binary drawable — it rides here as base64 and is decoded
 * once, on first use. If the bytes ever fail to decode, [loadAvatarBitmap]
 * returns null and the home screen falls back to the voice orb, so a bad
 * asset can never blank the home page.
 */
object JarvesAvatarAsset {

    private val base64Webp: String =
        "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" +
        "RPNNH8xKNcgsYpZQ46aA1Ql1jgtdEAP4oS8IAAA=="

    @Volatile
    private var cached: Bitmap? = null
    @Volatile
    private var tried: Boolean = false

    /** Decodes the avatar once and caches it; null when the bytes are unusable. */
    fun loadAvatarBitmap(): Bitmap? {
        cached?.let { return it }
        if (tried) return null
        tried = true
        val bytes = runCatching { Base64.decode(base64Webp, Base64.DEFAULT) }.getOrNull()
            ?: return null
        val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
            ?: return null
        cached = bitmap
        return bitmap
    }
}
