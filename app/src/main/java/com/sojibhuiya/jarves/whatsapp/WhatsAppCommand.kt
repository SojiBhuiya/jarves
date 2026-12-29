package com.sojibhuiya.jarves.whatsapp

/**
 * 0.0.135 — deterministic WhatsApp command routing.
 *
 * Phone test 2026-12-29: WhatsApp was linked and the toggle ON, but Maya
 * replied "আমি সরাসরি হোয়াটসঅ্যাপে কোনো মেসেজ পাঠাতে পারি না" because the
 * model had no number for "তামিম ভাই" and refused instead of asking. These
 * commands are now parsed in code before the model answers: recipient and
 * message are extracted, the number comes from the saved name->number map,
 * and an unknown name asks him once and saves it for next time.
 */
sealed interface WhatsAppCommand {
    data class Send(val recipient: String, val message: String, val phone: String?) : WhatsAppCommand
    data object CheckIncoming : WhatsAppCommand
}

object WhatsAppCommandParser {

    private val whatsAppWords = listOf("whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসআপ", "ওয়াটসঅ্যাপ", "whats app")

    fun mentionsWhatsApp(text: String): Boolean {
        val lower = text.lowercase()
        return whatsAppWords.any { lower.contains(it) }
    }

    fun parse(raw: String): WhatsAppCommand? {
        val text = raw.trim()
        if (!mentionsWhatsApp(text)) return null
        val lower = text.lowercase()

        // Incoming check: "WhatsApp এ কেউ মেসেজ দিছে?"
        val incomingHints = listOf(
            "কেউ মেসেজ", "মেসেজ দিছে", "মেসেজ দিয়েছে", "মেসেজ এসেছে", "নতুন মেসেজ",
            "keu message", "message dise", "message diyeche", "new message", "check"
        )
        val sendVerbs = listOf(
            "বলতো", "বলো", "বল", "জানাও", "মেসেজ দাও", "মেসেজ পাঠাও", "পাঠাও",
            "bolo", "bolto", "message dao", "message pathao", "pathao", "send"
        )
        if (incomingHints.any { lower.contains(it) } && sendVerbs.none { lower.contains(it) }) {
            return WhatsAppCommand.CheckIncoming
        }

        // A phone number spoken/typed in the command wins as the recipient.
        val phone = Regex("""\+?\d[\d\s-]{8,}\d""").find(text)
            ?.value?.filter { it.isDigit() }?.takeIf { it.length >= 10 }

        // Recipient: the words before "কে" ("তামিম ভাইকে"), wherever WhatsApp sits.
        // No \b: Java word boundaries are ASCII-only and Bengali কে+space has none.
        val keMatch = Regex("""([\p{L}\p{M}]+(?:\s+[\p{L}\p{M}]+){0,2})কে(?=\s|$)""").find(text)
            ?: Regex("""([\p{L}]+(?:\s+[\p{L}]+){0,2})\s+ke(?=\s|$)""", RegexOption.IGNORE_CASE).find(text)
        var recipient = keMatch?.groupValues?.get(1)?.trim().orEmpty()
        // Strip leading command words that are not part of the name.
        recipient = recipient
            .replace(Regex("""^(whatsapp|হোয়াটসঅ্যাপ|হোয়াটসআপ|ওয়াটসঅ্যাপ)\s*(এ|তে|e|te)?\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(এ|তে)\s+"""), "")
            .trim()

        // Message: everything after the send verb.
        var message = ""
        for (verb in sendVerbs.sortedByDescending { it.length }) {
            val idx = lower.indexOf(verb)
            if (idx >= 0) {
                message = text.substring(idx + verb.length).trim()
                break
            }
        }
        if (message.isEmpty() && keMatch != null) {
            message = text.substring(keMatch.range.last + 1).trim()
        }
        message = message
            .replace(Regex("""^(যে|je)\s+"""), "")
            .replace(Regex("""^[:：,،-]\s*"""), "")
            .trim()
        // A dictated second phrasing ("...দিবে? যে আজকে ভাত কয়টায় দিবেন?")
        // keeps only the final, cleanest version he settled on.
        val jeSplit = message.split(Regex("""\?\s*(যে|je)\s+"""))
        if (jeSplit.size > 1) message = jeSplit.last().trim()

        if (recipient.isBlank() && phone == null) return null
        if (message.isBlank()) return null
        return WhatsAppCommand.Send(recipient, message, phone)
    }

    /** Digits of a phone number from a follow-up utterance, or null. */
    fun extractPhone(text: String): String? =
        Regex("""\+?\d[\d\s-]{8,}\d""").find(text)
            ?.value?.filter { it.isDigit() }?.takeIf { it.length >= 10 }
            ?.let { if (it.length == 11 && it.startsWith("01")) "88$it" else it }
}
