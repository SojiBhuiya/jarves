package com.sojibhuiya.jarves.whatsapp

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.net.URLEncoder

/**
 * 0.0.138 — Sojeeb's chosen interim route (2026-12-29): Maya herself opens
 * his own WhatsApp app, opens the person's chat with the dictated message
 * already typed, and presses send herself. He does not open or type.
 *
 * The chat is opened with WhatsApp's official wa.me intent (text prefilled,
 * nothing sent by the intent itself). The send press uses an
 * AccessibilityService he enables once; without it Maya says plainly what
 * one step is needed instead of silently failing. Success is only reported
 * when the send button click succeeded AND the message box cleared.
 */
object WhatsAppAppIntent {

    /** Digits only, BD local 01… becomes 8801… for wa.me. */
    fun normalizeNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length == 11 && digits.startsWith("01")) "88$digits" else digits
    }

    fun buildUrl(number: String, message: String): String {
        val encoded = URLEncoder.encode(message, "UTF-8").replace("+", "%20")
        return "https://wa.me/${normalizeNumber(number)}?text=$encoded"
    }

    fun buildIntent(number: String, message: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(buildUrl(number, message)))
            .setPackage("com.whatsapp")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Is this accessibility node WhatsApp's send button? */
    fun isSendNode(viewId: String?, contentDescription: String?, clickable: Boolean): Boolean {
        if (!clickable) return false
        val id = viewId?.lowercase().orEmpty()
        if (id.endsWith(":id/send") || id.endsWith("/send")) return true
        val desc = contentDescription?.trim()?.lowercase().orEmpty()
        return desc == "send" || desc == "পাঠান" || desc == "send message"
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val expected = ComponentName(context, JarvesAccessibilityService::class.java)
            .flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any {
            it.equals(expected, ignoreCase = true) ||
                it.endsWith("/.whatsapp.JarvesAccessibilityService") ||
                it.contains("JarvesAccessibilityService")
        }
    }

    fun accessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/**
 * Presses send inside WhatsApp for one explicitly dictated message, then
 * verifies the text box cleared. Inert otherwise: it only acts while a
 * pending send (set by Maya on his command) is waiting, only inside
 * com.whatsapp, and only when the typed text matches what he dictated.
 */
class JarvesAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var pendingMessage: String? = null
        @Volatile var pendingSinceMs: Long = 0L
        @Volatile var onResult: ((Boolean) -> Unit)? = null
        private const val TIMEOUT_MS = 20_000L

        fun arm(message: String, callback: (Boolean) -> Unit) {
            pendingMessage = message
            pendingSinceMs = System.currentTimeMillis()
            onResult = callback
        }

        fun disarm() {
            pendingMessage = null
            onResult = null
        }
    }

    private var clicked = false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val message = pendingMessage ?: return
        if (event?.packageName?.toString() != "com.whatsapp") return
        if (System.currentTimeMillis() - pendingSinceMs > TIMEOUT_MS) {
            finish(false)
            return
        }
        val root = rootInActiveWindow ?: return
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        collect(root, nodes)

        // The dictated text must be sitting in the message box before any
        // press — never send whatever happens to be typed there.
        val boxText = nodes.firstOrNull {
            it.className?.toString()?.contains("EditText") == true
        }?.text?.toString().orEmpty()

        if (!clicked) {
            if (boxText.trim() != message.trim()) return
            val send = nodes.firstOrNull {
                WhatsAppAppIntent.isSendNode(
                    it.viewIdResourceName,
                    it.contentDescription?.toString(),
                    it.isClickable
                )
            } ?: return
            clicked = send.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (!clicked) finish(false)
            return
        }
        // Clicked: success only once the box no longer holds the message.
        if (boxText.trim() != message.trim()) finish(true)
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        out.add(node)
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collect(it, out) }
        }
    }

    private fun finish(success: Boolean) {
        val callback = onResult
        disarm()
        clicked = false
        callback?.invoke(success)
    }

    override fun onInterrupt() = Unit
}
