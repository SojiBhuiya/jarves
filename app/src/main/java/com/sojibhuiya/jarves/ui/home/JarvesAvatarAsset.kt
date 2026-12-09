package com.sojibhuiya.jarves.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64

/**
 * 0.2.47: the home-page avatar, cropped from the approved mockup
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
        "AA=="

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
