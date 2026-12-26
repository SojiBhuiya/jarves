package com.sojibhuiya.jarves.update

/**
 * Deterministic self-update trigger (0.0.109). Sojeeb asked that Jarves update
 * itself when Noor sends the command and when he says it out loud, instead of
 * him hunting through Settings. Detection is plain code, never the model, so
 * a busy or confused model cannot swallow the command. Android still requires
 * his one tap on the system Install prompt; everything before that is Jarves.
 */
object UpdateCommand {

    /** Noor Link: kind=command with an update text, or a message starting UPDATE_JARVES. */
    fun isNoorUpdateCommand(kind: String?, text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.startsWith("UPDATE_JARVES", ignoreCase = true)) return true
        if (kind.equals("command", ignoreCase = true) && isUpdateCommand(trimmed)) return true
        return false
    }

    /** Voice/text command in Bengali, Banglish or English. */
    fun isUpdateCommand(raw: String): Boolean {
        val text = normalize(raw)
        if (text.isBlank()) return false
        if (text.startsWith("update jarves") || text.startsWith("update_jarves")) return true

        val mentionsUpdate = listOf("update", "আপডেট", "আপডেটটা", "আপডেটের").any { text.contains(it) }
        val mentionsNewVersion = (text.contains("নতুন") || text.contains("new")) &&
            listOf("version", "ভার্সন", "ভারশন").any { text.contains(it) }
        if (!mentionsUpdate && !mentionsNewVersion) return false

        // Casual talk about an update ("update দাও খবরটা") must not install anything:
        // require an action or a check word alongside it.
        val actionWords = listOf(
            "করো", "কর", "করে", "দেখো", "দেখ", "আছে", "আছেনি", "check", "koro", "dekho",
            "ache", "jarves", "জার্ভিস", "জারভিস", "নিজে", "install", "ইনস্টল",
            "version", "ভার্সন", "ভারশন", "নতুন", "new", "latest", "শেষ"
        )
        return actionWords.any { text.contains(it) }
    }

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

    private fun normalize(raw: String): String = raw
        .lowercase()
        .replace(Regex("[\\p{Punct}।?!]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}
