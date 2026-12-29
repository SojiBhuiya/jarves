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
    /** 0.0.137: "মেসেজের লিস্টে সবার উপরে কার নাম আছে?" */
    data object ChatList : WhatsAppCommand
    /** 0.0.139: plain "WhatsApp ওপেন করো তো" — just open his WhatsApp app. */
    data object OpenApp : WhatsAppCommand
}

object WhatsAppCommandParser {

    private val whatsAppWords = listOf("whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসআপ", "ওয়াটসঅ্যাপ", "whats app")

    fun mentionsWhatsApp(text: String): Boolean {
        val lower = text.lowercase()
        return whatsAppWords.any { lower.contains(it) }
    }

    /**
     * [whatsappConnected] lets a bare recipient+message order route even
     * without the word WhatsApp: 2026-12-29 he said "তামিম ভাইরে মেসেজ করো।
     * বলো ভাত দেন না কেন এখনো?" and the model asked for the number, then
     * claimed it cannot browse contacts/chats. When WhatsApp is connected
     * that pattern is a WhatsApp send, handled in code.
     */
    fun parse(raw: String, whatsappConnected: Boolean = false): WhatsAppCommand? {
        val text = raw.trim()
        val lower = text.lowercase()
        val mentions = mentionsWhatsApp(text)

        // Chat list: "মেসেজের লিস্টে সবার উপরে কার নাম আছে?",
        // "WhatsApp চ্যাট লিস্ট দেখাও" — deterministic, never a model refusal.
        val chatListHints = listOf(
            "মেসেজের লিস্ট", "মেসেজ লিস্ট", "চ্যাট লিস্ট", "চ্যাটের লিস্ট",
            "সবার উপরে কার", "সবার ওপরে কার", "chat list", "message list"
        )
        if (chatListHints.any { lower.contains(it) }) return WhatsAppCommand.ChatList

        if (!mentions && !whatsappConnected) return null

        // 0.0.139: plain open — "WhatsApp ওপেন করো তো", "হোয়াটসঅ্যাপ খোলো".
        // No recipient, no message: just open the app, never ask who/what.
        val openHints = listOf("ওপেন", "খোলো", "খুলো", "খুলে দাও", "open", "এ যাও", "তে যাও")
        val sendHintsEarly = listOf("পাঠাও", "মেসেজ করো", "মেসেজ দাও", "বলো", "বলতো", "জানাও", "pathao", "send")
        if (mentions && openHints.any { lower.contains(it) } &&
            sendHintsEarly.none { lower.contains(it) }
        ) return WhatsAppCommand.OpenApp

        // Incoming check: "WhatsApp এ কেউ মেসেজ দিছে?"
        val incomingHints = listOf(
            "কেউ মেসেজ", "মেসেজ দিছে", "মেসেজ দিয়েছে", "মেসেজ এসেছে", "নতুন মেসেজ",
            "keu message", "message dise", "message diyeche", "new message", "check"
        )
        val sendVerbs = listOf(
            "বলতো", "বলো", "বল", "জানাও", "মেসেজ দাও", "মেসেজ পাঠাও", "মেসেজ করো",
            "মেসেজ করে", "পাঠাও",
            "bolo", "bolto", "message dao", "message pathao", "message koro", "pathao", "send"
        )
        if (incomingHints.any { lower.contains(it) } && sendVerbs.none { lower.contains(it) }) {
            return WhatsAppCommand.CheckIncoming
        }

        // A phone number spoken/typed in the command wins as the recipient.
        val phone = Regex("""\+?\d[\d\s-]{8,}\d""").find(text)
            ?.value?.filter { it.isDigit() }?.takeIf { it.length >= 10 }

        // Recipient: the words before "কে" ("তামিম ভাইকে"), wherever WhatsApp sits.
        // No \b: Java word boundaries are ASCII-only and Bengali কে+space has none.
        val keMatch = Regex("""([\p{L}\p{M}]+(?:\s+[\p{L}\p{M}]+){0,2})(?:কে|রে)(?=\s|।|\.|$)""").find(text)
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

        // 0.0.139: message before the verb — "হাই মেসেজ পাঠাও",
        // "ওই নামে তুমি হাই মেসেজ পাঠাও" (garbled prefix, unclear name).
        // The word(s) right before "মেসেজ পাঠাও/দাও" are the message;
        // recipient stays blank so Maya asks only for the name, keeping
        // the message pending instead of resetting both.
        if (message.isBlank() || recipient.isBlank()) {
            val beforeVerb = Regex(
                """([\p{L}\p{M}]+(?:\s+[\p{L}\p{M}]+){0,3})\s+(?:মেসেজ\s+)?(?:পাঠাও|পাঠিয়ে দাও|pathao)"""
            ).find(text)
            if (beforeVerb != null) {
                var candidate = beforeVerb.groupValues[1].trim()
                candidate = candidate
                    .replace(Regex("""^(.*?)(ওই নামে|ওই নামটা|এই নামে|নামে)\s+(তুমি\s+)?"""), "")
                    .replace(Regex("""^(whatsapp|হোয়াটসঅ্যাপ|হোয়াটসআপ|ওয়াটসঅ্যাপ)\s*(এ|তে)?\s*""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""^(তুমি|তুই)\s+"""), "")
                    .trim()
                // Drop leftover command words, keep the dictated greeting/text.
                val drop = setOf("মেসেজ", "নাম", "নাম্বারটা", "নম্বরটা", "আছে", "ওই", "এই", "তুমি", "এ", "তে")
                if (recipient.isNotBlank()) {
                    candidate = candidate
                        .replace(recipient + "কে", "").replace(recipient + "রে", "")
                        .replace(recipient, "").trim()
                }
                val words = candidate.split(Regex("""\s+""")).filter { it.isNotBlank() && it !in drop }
                if (words.isNotEmpty()) {
                    if (message.isBlank() || message in listOf("পাঠাও")) message = words.joinToString(" ")
                    // A clear name right before the message ("তামিম ভাইকে হাই মেসেজ পাঠাও")
                    // is already captured by keMatch; anything else stays blank.
                    if (recipient.isNotBlank() && message == recipient) message = words.last()
                }
            }
        }
        // 0.0.139: name before the WhatsApp word — "পার্সোনাল নোট WhatsApp
        // এই নাম্বারটা নাম আছে ওই নামে তুমি হাই মেসেজ পাঠাও": the contact
        // name is what he said first, "ওই নামে" points back to it.
        if (recipient.isBlank() && mentions) {
            val beforeWa = Regex(
                """^([\p{L}\p{M}]+(?:\s+[\p{L}\p{M}]+){0,2})\s+(?:whatsapp|হোয়াটসঅ্যাপ|হোয়াটসআপ|ওয়াটসঅ্যাপ)""",
                RegexOption.IGNORE_CASE
            ).find(text)?.groupValues?.get(1)?.trim().orEmpty()
            val notName = setOf("ওপেন", "খোলো", "মেসেজ", "নাম", "এই", "ওই", "তুমি")
            if (beforeWa.isNotBlank() &&
                beforeWa.split(Regex("""\s+""")).none { it in notName }
            ) recipient = beforeWa
        }
        if (message.isBlank()) return null
        if (recipient.isBlank() && phone == null && !mentions) return null
        if (!mentions) {
            // Bare pattern must be an explicit order, not ordinary chat:
            // "তামিম ভাইরে মেসেজ করো। বলো …" / "রহিমকে বলো …" qualify;
            // past-tense talk ("রহিমকে বললাম …") must not send anything.
            val orderHints = listOf(
                "মেসেজ করো", "মেসেজ দাও", "মেসেজ পাঠাও", "বলো", "বলতো", "জানাও",
                "message koro", "message dao", "message pathao", "bolo", "bolto"
            )
            if (orderHints.none { lower.contains(it) }) return null
            // "মেসেজ করো। বলো X" — message is X, not the "বলো X" tail the
            // first-verb scan may have kept when মেসেজ করো matched first.
            message = message.replace(Regex("""^[।.\s]*(বলো|বলতো|জানাও|bolo|bolto)\s+"""), "").trim()
            if (message.isBlank()) return null
        }
        return WhatsAppCommand.Send(recipient, message, phone)
    }

    /** Digits of a phone number from a follow-up utterance, or null. */
    fun extractPhone(text: String): String? =
        Regex("""\+?\d[\d\s-]{8,}\d""").find(text)
            ?.value?.filter { it.isDigit() }?.takeIf { it.length >= 10 }
            ?.let { if (it.length == 11 && it.startsWith("01")) "88$it" else it }
}
