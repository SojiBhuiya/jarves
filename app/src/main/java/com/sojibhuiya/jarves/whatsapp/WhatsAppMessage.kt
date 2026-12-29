package com.sojibhuiya.jarves.whatsapp

/** Pure text handling for dictated WhatsApp commands and the message actually sent. */
object WhatsAppMessageText {

    private val assistantRecipients = setOf(
        "maya", "মায়া", "মায়া", "মাইয়া", "jarves", "jarvis", "জার্ভিস", "জারভিস"
    )

    /** Maya/মায়া (and Jarves aliases) must never be selected as a recipient. */
    fun isAssistantRecipient(raw: String): Boolean {
        val normalized = raw.lowercase()
            .replace(Regex("""[^\p{L}\p{M}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replace(Regex("""\s+(?:ভাই|আপু|আপা|bhai|vai|apu|apa)$"""), "")
        return normalized in assistantRecipients
    }

    /**
     * Remove only command/dictation filler. The dictated words themselves are retained,
     * including punctuation and Bengali/English mixed text.
     */
    fun cleanDictated(raw: String, stripCommandNoun: Boolean = true): String {
        var text = raw.trim()
        var removedFiller = false
        val filler = listOf(
            Regex("""^(?:সেখানে|এখানে)\s+একটা(?:\s+(?:মেসেজ|বার্তা))?\s*"""),
            Regex("""^একটা\s+(?:মেসেজ\s+|বার্তা\s+)?"""),
            Regex("""^(?:ভয়েস\s+নোট|voice\s+note|voice\s+message)\s*[,;:：\-—–…]?\s*(?:(?:পাঠাও|দাও|করো|বলো|বলতো|জানাও)\s*)?"""),
            Regex("""^(?:মেসেজ|বার্তা)\s*[,;:：\-—–…]?\s*(?:(?:পাঠাও|দাও|করো|বলো|বলতো|জানাও)\s*)?"""),
            Regex("""^(?:বলো|বলতো|জানাও|যে|je)\s+""", RegexOption.IGNORE_CASE),
            Regex("""^[\s।.\-—–…,;:：,،]+""")
        )
        repeat(5) {
            val before = text
            for (pattern in filler) text = pattern.replaceFirst(text, "")
            if (text != before) removedFiller = true
        }
        // In "একটা হাই মেসেজ" / "সেখানে একটা হাই মেসেজ", মেসেজ is the
        // command noun, not part of the dictated greeting.
        if (removedFiller && stripCommandNoun) {
            text = text.replace(Regex("""\s+(?:মেসেজ|বার্তা)$"""), "").trim()
        }
        return text.trim()
    }

    /**
     * Compose the message Sojeeb hears in WhatsApp. It identifies Maya as the speaker and
     * Sojeeb as the person on whose behalf she speaks; it never says that Maya is an AI and
     * never turns Sojeeb's raw instruction into a first-person message from him.
     */
    fun compose(
        raw: String,
        assistantName: String = "Maya",
        senderName: String = "সজীব"
    ): String {
        // A composed message is user content, not a command. Keep a real word
        // ending in মেসেজ/বার্তা; only the command parser may strip a command noun.
        val message = cleanDictated(raw, stripCommandNoun = false)
        if (message.isBlank()) return ""
        val assistant = when (assistantName.trim().lowercase()) {
            "", "maya", "মায়া", "মায়া", "মাইয়া" -> "মায়া"
            else -> assistantName.trim()
        }
        val sender = when (senderName.trim().lowercase()) {
            "", "sojeeb", "sajeeb", "সজীব", "সজিব" -> "সজীব"
            else -> senderName.trim()
        }
        val senderGenitive = if (sender == "সজীব") "সজীবের" else "$sender-এর"
        val prefix = "আমি $assistant বলছি, $senderGenitive তরফ থেকে"
        return if (message.startsWith(prefix) ||
            (message.startsWith("আমি ") && message.contains("তরফ থেকে"))
        ) message else "$prefix: $message"
    }

    /** Voice notes use exactly the same composed transcript as written messages. */
    fun composeVoiceNote(
        raw: String,
        assistantName: String = "Maya",
        senderName: String = "সজীব"
    ): String = compose(raw, assistantName, senderName)
}
