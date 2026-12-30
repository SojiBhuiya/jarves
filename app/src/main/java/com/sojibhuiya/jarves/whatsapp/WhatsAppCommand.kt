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
    data class Send(
        val recipient: String,
        val message: String,
        val phone: String?,
        val voiceNote: Boolean = false
    ) : WhatsAppCommand
    data object CheckIncoming : WhatsAppCommand
    /** 0.0.137: "মেসেজের লিস্টে সবার উপরে কার নাম আছে?" */
    data object ChatList : WhatsAppCommand
    data object ContactList : WhatsAppCommand
    data object NewChatList : WhatsAppCommand
    data object CallList : WhatsAppCommand
    /** 0.0.139: plain "WhatsApp ওপেন করো তো" — just open his WhatsApp app. */
    data object OpenApp : WhatsAppCommand
    /** Maya/মায়া is the assistant, never a WhatsApp recipient. */
    data object RecipientRejected : WhatsAppCommand
    /** 0.0.143: read inside an existing chat (old messages/voice too).
     *  recipient may be blank = the chat just mentioned / top chat. */
    data class ReadChat(
        val recipient: String, val phone: String?, val voiceOnly: Boolean = false
    ) : WhatsAppCommand
    /** 0.0.143: number -> name, read-only, never a send. */
    data class NumberName(val phone: String) : WhatsAppCommand
    /** 0.0.143: he dictated a number to note; next utterance may ask its name. */
    data class NoteNumber(val phone: String) : WhatsAppCommand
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

        // 0.0.143: plain "চ্যাট বক্স ওপেন করো" is the Jarves chat box,
        // never WhatsApp's top chat. Only an explicit WhatsApp mention
        // makes it a WhatsApp command.
        if (!mentions && (lower.contains("চ্যাট বক্স") || lower.contains("chat box") ||
                lower.contains("chatbox"))
        ) return null

        val spokenPhone = Regex("""\\+?\\d[\\d\\s-]{8,}\\d""").find(text)
            ?.value?.filter { it.isDigit() }?.takeIf { it.length >= 10 }
            ?.let { if (it.length == 11 && it.startsWith("01")) "88$it" else it }
        // Number -> name is a read-only lookup, not a send:
        // "WhatsApp এ ঢুকে দেখো এটার কি নাম লেখা আছে"
        val numberNameHints = listOf(
            "কি নাম লেখা", "কী নাম লেখা", "নাম লেখা আছে", "নামটা কি", "নাম কি",
            "কার নম্বর", "কার নাম্বার", "what name", "whose number", "name written"
        )
        if (numberNameHints.any { lower.contains(it) }) {
            return WhatsAppCommand.NumberName(spokenPhone ?: "")
        }
        // Read inside a chat: old messages / voice / what they wrote.
        val readHints = listOf(
            "পুরাতন", "পুরনো", "কি লিখেছে", "কী লিখেছে", "কি লেখা আছে", "কী লেখা আছে",
            "কি বলেছে", "কী বলেছে", "দাম কত বলেছে", "মেসেজটা পড়ো", "মেসেজ পড়ো",
            "পড়ে শোনাও", "পড়ে জানাও", "শুনতে পারো কিনা", "ভয়েস আছে দেখো",
            "ভয়েসটা শুনো", "ভয়েস শুনো", "chat খুঁজে দেখো", "চ্যাট খুঁজে দেখো",
            "read the chat", "read old", "old message"
        )
        val readVerbHints = listOf(
            "মেসেজটা চেক করো", "মেসেজ চেক করো", "ওইখানে কি লেখা", "ওখানে কি লেখা"
        )
        if ((mentions || whatsappConnected) &&
            (readHints.any { lower.contains(it) } ||
                readVerbHints.any { lower.contains(it) })
        ) {
            // Recipient: words before WhatsApp/chat, or a known-style name
            // before "এর/র chat|মেসেজ"; blank means last/top chat.
            var who = ""
            val beforeWa = Regex(
                """([\\p{L}\\p{M}]+(?:\\s+[\\p{L}\\p{M}]+){0,2})\\s+(?:whatsapp|হোয়াটসঅ্যাপ)""",
                RegexOption.IGNORE_CASE
            ).find(text)?.groupValues?.get(1)?.trim().orEmpty()
            if (beforeWa.isNotBlank() &&
                beforeWa.split(Regex("""\\s+""")).none {
                    it.lowercase() in setOf("maya", "মায়া", "মায়া", "দেখো", "খুঁজে")
                }
            ) who = beforeWa
            if (who.isBlank()) {
                who = Regex(
                    """([\\p{L}\\p{M}]+(?:\\s+[\\p{L}\\p{M}]+){0,2})\\s*(?:এর|র)\\s+(?:chat|চ্যাট|মেসেজ|ভয়েস)"""
                ).find(text)?.groupValues?.get(1)?.trim().orEmpty()
            }
            val voiceOnly = lower.contains("ভয়েস") || lower.contains("voice")
            return WhatsAppCommand.ReadChat(who, spokenPhone, voiceOnly)
        }
        // A bare dictated number: note it, do not ask what to send.
        if (spokenPhone != null &&
            listOf("নম্বর", "নাম্বার", "number", "উঠাও", "নোট করো", "লিখে রাখো")
                .any { lower.contains(it) } &&
            listOf("পাঠাও", "মেসেজ করো", "send").none { lower.contains(it) }
        ) return WhatsAppCommand.NoteNumber(spokenPhone)

        // Specific list types must be checked before the generic chat-list
        // phrase: "new chat list" also contains "chat list".
        val newChatListHints = listOf(
            "new chat list", "new-chat list", "নতুন চ্যাটের লিস্ট", "নতুন চ্যাট লিস্ট"
        )
        if (newChatListHints.any { lower.contains(it) }) return WhatsAppCommand.NewChatList
        // Chat list: "মেসেজের লিস্টে সবার উপরে কার নাম আছে?",
        // "WhatsApp চ্যাট লিস্ট দেখাও" — deterministic, never a model refusal.
        val chatListHints = listOf(
            "মেসেজের লিস্ট", "মেসেজ লিস্ট", "চ্যাট লিস্ট", "চ্যাটের লিস্ট",
            "সবার উপরে কার", "সবার ওপরে কার", "chat list", "message list"
        )
        if (chatListHints.any { lower.contains(it) }) return WhatsAppCommand.ChatList
        val contactListHints = listOf(
            "contact list", "contacts list", "কনট্যাক্ট লিস্ট", "কন্টাক্ট লিস্ট",
            "contactের লিস্ট", "কনট্যাক্টের লিস্ট"
        )
        if (contactListHints.any { lower.contains(it) }) return WhatsAppCommand.ContactList
        val callListHints = listOf("call list", "calls list", "কল লিস্ট", "কॉल লিস্ট")
        if (callListHints.any { lower.contains(it) }) return WhatsAppCommand.CallList

        if (!mentions && !whatsappConnected) return null

        // 0.0.139: plain open — "WhatsApp ওপেন করো তো", "হোয়াটসঅ্যাপ খোলো".
        // No recipient, no message: just open the app, never ask who/what.
        val openHints = listOf(
            "ওপেন", "ওপিন", "খোলো", "খুলো", "খুলুন", "খোলা", "খুলে দাও",
            "open", "opin", "opon", "kholo", "khulo", "khulen", "khulun",
            "chalu", "shuru", "চালু", "শুরু", "start", "launch", "এ যাও", "তে যাও"
        )
        val sendHintsEarly = listOf("পাঠাও", "মেসেজ করো", "মেসেজ দাও", "বলো", "বলতো", "জানাও", "pathao", "send")
        val pluginSwitch = listOf("plugin", "plugins", "প্লাগইন", "প্লাগিন", "skill", "skills", "স্কিল")
            .any { lower.contains(it) }
        if (mentions && !pluginSwitch && openHints.any { lower.contains(it) } &&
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
        val keMatch = Regex("""([\p{L}\p{M}]+(?:\s+[\p{L}\p{M}]+){0,2})\s*(?:ক\s*ে|র\s*ে)(?=\s|।|\.|$)""").find(text)
            ?: Regex("""([\p{L}]+(?:\s+[\p{L}]+){0,2})\s+k\s*e(?=\s|$)""", RegexOption.IGNORE_CASE).find(text)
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
        var commandNounBeforeVerb = false
        if (message.isBlank() || recipient.isBlank() || message.contains("পাঠাও")) {
            val beforeVerb = Regex(
                """([\p{L}\p{M}]+(?:\s+[\p{L}\p{M}]+){0,3})\s+(?:মেসেজ\s+)?(?:পাঠাও|পাঠিয়ে দাও|pathao)"""
            ).find(text)
            if (beforeVerb != null) {
                commandNounBeforeVerb = true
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
                    message = words.joinToString(" ")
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
        // A message after a send verb may legitimately end in মেসেজ/বার্তা.
        // In message-before-verb form, that final noun is command filler.
        message = WhatsAppMessageText.cleanDictated(
            message,
            stripCommandNoun = commandNounBeforeVerb
        )
        if (WhatsAppMessageText.isAssistantRecipient(recipient)) {
            return WhatsAppCommand.RecipientRejected
        }
        if (message.isBlank()) return null
        // Message-before-verb is an explicit send order even when the
        // recipient is not known yet; MainActivity keeps the message pending
        // and asks only for the name. Ordinary chat still returns above when
        // WhatsApp is not connected.
        if (recipient.isBlank() && phone == null && !mentions && !commandNounBeforeVerb) return null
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
        val voiceNote = listOf(
            "voice note", "voice message", "audio note", "ভয়েস নোট", "ভয়েস মেসেজ", "অডিও নোট"
        ).any { lower.contains(it) }
        return WhatsAppCommand.Send(recipient, message, phone, voiceNote)
    }

    /** Digits of a phone number from a follow-up utterance, or null. */
    fun extractPhone(text: String): String? =
        Regex("""\+?\d[\d\s-]{8,}\d""").find(text)
            ?.value?.filter { it.isDigit() }?.takeIf { it.length >= 10 }
            ?.let { if (it.length == 11 && it.startsWith("01")) "88$it" else it }
}
