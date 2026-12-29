package com.sojibhuiya.jarves.update

/**
 * Deterministic self-update triggers (0.0.109). Sojeeb asked that Jarves update
 * itself when Noor sends the command and when he says it out loud, instead of
 * him hunting through Settings. Detection is plain code, never the model, so
 * a busy or confused model cannot swallow the command. Android still requires
 * his one tap on the system Install prompt; everything before that is Jarves.
 */
object UpdateCommand {

    /** A voice update request is deliberately split into check and install. */
    enum class UpdateIntent { CHECK, INSTALL, VERSION }

    /** Noor Link: kind=command with an update text, or a message starting UPDATE_JARVES. */
    fun isNoorUpdateCommand(kind: String?, text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.startsWith("UPDATE_JARVES", ignoreCase = true)) return true
        if (kind.equals("command", ignoreCase = true) &&
            (isUpdateCommand(trimmed) || isVersionCommand(trimmed))
        ) return true
        return false
    }

    /**
     * Voice/text command in Bengali, Banglish or English. A check only checks;
     * an install request continues through the existing in-app update flow.
     */
    fun updateIntent(raw: String): UpdateIntent? {
        if (raw.trim().startsWith("UPDATE_JARVES", ignoreCase = true)) return UpdateIntent.INSTALL
        var text = normalize(raw)
        val hadJarvesPrefix = text.startsWith("jarves ") || text.startsWith("jarvis ") ||
            text.startsWith("hey jarves ") || text.startsWith("hey jarvis ")
        if (text.isBlank() || isNegated(text)) return null
        text = stripDecorations(text)
        if (text.isBlank()) return null
        if (text.startsWith("update jarves") || text.startsWith("update_jarves")) {
            return UpdateIntent.INSTALL
        }

        // English check phrases are complete commands, not arbitrary uses of
        // the word "update" in a sentence about someone else's news.
        if (containsEnglishPhrase(text, "check for updates") ||
            containsEnglishPhrase(text, "check update") ||
            containsEnglishPhrase(text, "update check") ||
            containsEnglishPhrase(text, "check the update")
        ) return UpdateIntent.CHECK

        val updateAt = indexOfAny(
            text,
            listOf("update", "আপডেট", "আপডেটটা", "আপডেটের")
        )
        val hasNewVersion = (containsWord(text, "নতুন") || containsEnglishPhrase(text, "new")) &&
            containsAnyWord(text, listOf("version", "ভার্সন", "ভারশন", "ভার্শন"))
        val hasVersion = containsAnyWord(
            text, listOf("version", "ভার্সন", "ভারশন", "ভার্শন", "সংস্করণ")
        )
        val checkAction = containsAnyWord(
            text,
            listOf("দেখো", "দেখ", "check", "আছে", "আছেনি", "আসছে", "ache", "dekho")
        ) || text.contains("আছে কিনা") || text.contains("আছে কি") ||
            text.contains("আসছে কিনা") || text.contains("আসছে কি")
        val installAction = containsAnyWord(
            text,
            listOf(
                "দাও", "dao", "করো", "কর", "করে", "koro", "install", "download",
                "ইনস্টল", "নামাও", "নামিয়ে", "নিয়ে", "নিয়ে"
            )
        ) || containsEnglishPhrase(text, "install update") ||
            containsEnglishPhrase(text, "download update")

        if (updateAt >= 0) {
            // Do not turn "today's news update daw" into an install order.
            // Commands may have a wake name or a short Jarves prefix, but not
            // an unrelated clause before the update word.
            val prefix = text.substring(0, updateAt).trim()
            if (prefix.isNotEmpty() && prefix !in allowedPrefixes) return null
            return when {
                checkAction && !installAction -> UpdateIntent.CHECK
                installAction -> UpdateIntent.INSTALL
                // A bare "update" can be the first incremental speech chunk.
                // Wait for "দাও"/"করো" instead of installing prematurely.
                hadJarvesPrefix -> UpdateIntent.INSTALL
                else -> null
            }
        }
        if (hasNewVersion && checkAction) return UpdateIntent.CHECK
        if (hasVersion && (
                containsAnyWord(text, listOf("check", "দেখো", "দেখ", "কত", "what", "current", "আমার", "এখন")) ||
                    text == "version" || text == "ভার্সন" || text == "ভারশন" || text == "ভার্শন"
                )
        ) return UpdateIntent.VERSION
        return null
    }

    /** Voice/text update command, including both check and install forms. */
    fun isUpdateCommand(raw: String): Boolean =
        updateIntent(raw) == UpdateIntent.CHECK || updateIntent(raw) == UpdateIntent.INSTALL

    fun isUpdateCheckCommand(raw: String): Boolean = updateIntent(raw) == UpdateIntent.CHECK
    fun isUpdateInstallCommand(raw: String): Boolean = updateIntent(raw) == UpdateIntent.INSTALL
    fun isVersionCommand(raw: String): Boolean = updateIntent(raw) == UpdateIntent.VERSION

    /** Answer to "একটি update এসেছে, দিতে চাও কি না?" */
    fun isYes(raw: String): Boolean {
        val text = normalize(raw)
        return listOf("হ্যাঁ", "হা", "yes", "yeah", "দাও", "দে", "করো", "ok", "ঠিক আছে", "chao", "dao")
            .any { text == it || text.startsWith("$it ") || text.endsWith(" $it") }
    }

    fun isNo(raw: String): Boolean {
        val text = normalize(raw)
        return listOf("না", "no", "nope", "থাক", "পরে", "এখন না", "lagbe na", "chai na")
            .any { text == it || text.startsWith("$it ") || text.endsWith(" $it") }
    }

    private val allowedPrefixes = setOf(
        "", "jarves", "jarvis", "maya", "মায়া", "মায়া", "জার্ভিস", "জারভিস",
        "jarves nije", "jarvis nije", "nije", "নিজে", "sojeeb", "সজীব"
    )

    private fun stripDecorations(raw: String): String {
        var text = raw
        val prefixes = listOf(
            "please ", "pls ", "pliz ", "প্লিজ ", "hey jarves ", "hey jarvis ",
            "jarves ", "jarvis ", "maya ", "মায়া ", "মায়া ", "jarves, ",
            "can you ", "could you ", "would you "
        )
        val suffixes = listOf(" please", " pls", " pliz", " প্লিজ", " তো", " তো।")
        var changed = true
        while (changed) {
            changed = false
            for (prefix in prefixes) {
                if (text.startsWith(prefix)) {
                    text = text.removePrefix(prefix).trim()
                    changed = true
                }
            }
            for (suffix in suffixes) {
                if (text.endsWith(suffix)) {
                    text = text.removeSuffix(suffix).trim()
                    changed = true
                }
            }
        }
        return text
    }

    private fun isNegated(text: String): Boolean =
        Regex("""\b(not|dont|do not|don t)\b""").containsMatchIn(text) ||
            text.endsWith(" না") || text.contains(" করো না") || text.contains(" খোলো না")

    private fun indexOfAny(text: String, needles: List<String>): Int =
        needles.mapNotNull { needle ->
            val index = text.indexOf(needle)
            if (index >= 0 && (needle.all { it.code < 128 } || isPhraseBoundary(text, index, needle.length))) {
                index
            } else null
        }.minOrNull() ?: -1

    private fun containsAnyWord(text: String, words: List<String>): Boolean =
        words.any { word ->
            val index = text.indexOf(word)
            index >= 0 && (word.all { it.code < 128 } || isPhraseBoundary(text, index, word.length))
        }

    private fun containsWord(text: String, word: String): Boolean = containsAnyWord(text, listOf(word))

    private fun containsEnglishPhrase(text: String, phrase: String): Boolean {
        if (!phrase.all { it.code < 128 }) return text.contains(phrase)
        return Regex("""(?:^|\s)${Regex.escape(phrase)}(?:\s|$)""").containsMatchIn(text)
    }

    private fun isPhraseBoundary(text: String, index: Int, length: Int): Boolean {
        val before = if (index == 0) ' ' else text[index - 1]
        val afterIndex = index + length
        val after = if (afterIndex >= text.length) ' ' else text[afterIndex]
        return (before == ' ' || before == '\n') && (after == ' ' || after == '\n')
    }

    private fun normalize(raw: String): String = raw
        .lowercase()
        .replace(Regex("[\\p{Punct}।?!]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}
