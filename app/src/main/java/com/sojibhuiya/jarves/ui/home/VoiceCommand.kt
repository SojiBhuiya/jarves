package com.sojibhuiya.jarves.ui.home

import com.sojibhuiya.jarves.plugins.PluginRegistry
import com.sojibhuiya.jarves.plugins.SkillRegistry
import com.sojibhuiya.jarves.update.UpdateCommand

/** In-app destinations which have an existing hand action. No screen is redesigned here. */
enum class VoiceDestination {
    CHAT_BOX,
    SETTINGS,
    PLUGINS,
    SKILLS,
    API_KEYS,
    CHATS,
    PROJECTS,
    MEMORY
}

/**
 * Deterministic voice equivalents for the existing app controls. These commands are handled in
 * code before Gemini gets a chance to refuse them or invent an action.
 */
sealed interface VoiceCommand {
    data class OpenDestination(val destination: VoiceDestination) : VoiceCommand
    data class CloseDestination(val destination: VoiceDestination) : VoiceCommand
    data class SetPluginEnabled(val pluginId: String, val enabled: Boolean) : VoiceCommand
    data class SetSkillEnabled(val skillId: String, val enabled: Boolean) : VoiceCommand
    data object CheckVersion : VoiceCommand
    data object CheckUpdate : VoiceCommand
    data object InstallUpdate : VoiceCommand
    /** API credentials are never editable/deletable through Maya's voice controls. */
    data object ForbiddenApiKeyAction : VoiceCommand
}

/**
 * Parser for direct app-control commands in Bengali, English and Banglish.
 *
 * Subject + verb matching is intentional: an ordinary sentence containing the word "open" is not
 * an app command. API-key edit/delete is recognized only so the activity can reject it without
 * offering a voice action; it is never mapped to a repository operation.
 */
object VoiceCommandParser {

    fun parse(raw: String, assistantName: String = ""): VoiceCommand? {
        var text = normalize(raw)
        if (text.isBlank() || isNegated(text)) return null
        // Preserve a wake-name prefix for UpdateCommand (notably "Jarves
        // update"), then try the fully stripped form for custom names.
        val updateIntent = UpdateCommand.updateIntent(text)
            ?: UpdateCommand.updateIntent(stripDecorations(text, assistantName))
        text = stripDecorations(text, assistantName)
        if (text.isBlank()) return null

        if (isForbiddenApiKeyAction(text)) return VoiceCommand.ForbiddenApiKeyAction

        updateIntent?.let { intent ->
            return when (intent) {
                UpdateCommand.UpdateIntent.CHECK -> VoiceCommand.CheckUpdate
                UpdateCommand.UpdateIntent.INSTALL -> VoiceCommand.InstallUpdate
                UpdateCommand.UpdateIntent.VERSION -> VoiceCommand.CheckVersion
            }
        }
        if (UpdateCommand.isVersionCommand(text)) return VoiceCommand.CheckVersion

        parseNamedToggle(text)?.let { return it }
        parseDestination(text)?.let { return it }
        return null
    }

    /** True for API-key edit/delete requests, which must never become voice controls. */
    fun isForbiddenApiKeyAction(raw: String): Boolean {
        val text = normalize(raw)
        if (!hasApiKeySubject(text)) return false
        return hasAction(text, DELETE_ACTIONS) || hasAction(text, EDIT_ACTIONS)
    }

    private fun parseDestination(text: String): VoiceCommand? {
        val opening = hasAction(text, OPEN_ACTIONS)
        val closing = hasAction(text, CLOSE_ACTIONS)
        if (opening == closing) return null
        val destination = when {
            hasAnyPhrase(text, listOf("chat history", "chat list", "চ্যাটের তালিকা", "চ্যাট লিস্ট")) ->
                VoiceDestination.CHATS
            hasAnyPhrase(text, CHAT_BOX_SUBJECTS) -> VoiceDestination.CHAT_BOX
            hasAnyPhrase(text, SETTINGS_SUBJECTS) -> VoiceDestination.SETTINGS
            hasAnyPhrase(text, PLUGIN_SUBJECTS) -> VoiceDestination.PLUGINS
            hasAnyPhrase(text, SKILL_SUBJECTS) -> VoiceDestination.SKILLS
            hasApiKeySubject(text) -> VoiceDestination.API_KEYS
            hasAnyPhrase(text, PROJECT_SUBJECTS) -> VoiceDestination.PROJECTS
            hasAnyPhrase(text, MEMORY_SUBJECTS) -> VoiceDestination.MEMORY
            hasAnyPhrase(text, CHATS_SUBJECTS) -> VoiceDestination.CHATS
            else -> return null
        }
        // A generic "plugin close" closes the Plugins screen. A named plugin
        // close is handled by parseNamedToggle before this method is called.
        return if (opening) VoiceCommand.OpenDestination(destination)
        else VoiceCommand.CloseDestination(destination)
    }

    private fun parseNamedToggle(text: String): VoiceCommand? {
        val enabling = hasAction(text, ENABLE_ACTIONS)
        val disabling = hasAction(text, DISABLE_ACTIONS)
        if (enabling == disabling) return null
        val enabled = enabling
        val hasPluginWord = hasAnyPhrase(text, PLUGIN_SUBJECTS)
        val hasSkillWord = hasAnyPhrase(text, SKILL_SUBJECTS)

        val plugin = findPlugin(text)
        if (plugin != null) {
            // "WhatsApp চালু করো" is the app-open command, not a plugin switch.
            // With "plugin" in the sentence it is explicitly a switch.
            val explicitSwitch = hasPluginWord || containsEnglishWord(text, "enable") ||
                containsEnglishWord(text, "disable") || containsEnglishWord(text, "on") ||
                containsEnglishWord(text, "off") || plugin != PluginRegistry.ID_WHATSAPP
            if (explicitSwitch && (hasPluginWord || plugin != PluginRegistry.ID_WHATSAPP ||
                    containsEnglishWord(text, "enable") || containsEnglishWord(text, "disable") ||
                    containsEnglishWord(text, "on") || containsEnglishWord(text, "off"))
            ) {
                return VoiceCommand.SetPluginEnabled(plugin, enabled)
            }
        }

        val skill = findSkill(text)
        if (skill != null && (hasSkillWord || enabling || disabling)) {
            return VoiceCommand.SetSkillEnabled(skill, enabled)
        }
        return null
    }

    private fun findPlugin(text: String): String? {
        val aliases = mapOf(
            PluginRegistry.ID_WHATSAPP to listOf("whatsapp", "whats app", "হোয়াটসঅ্যাপ", "হোয়াটসআপ", "ওয়াটসঅ্যাপ"),
            PluginRegistry.ID_FACEBOOK to listOf("facebook", "ফেসবুক", "ফেইসবুক"),
            PluginRegistry.ID_MESSENGER to listOf("messenger", "মেসেঞ্জার"),
            PluginRegistry.ID_SHOPIFY to listOf("shopify", "শপিফাই")
        )
        // Longest phrase first prevents "whats app" being hidden by a partial match.
        return aliases.entries
            .flatMap { (id, names) -> names.map { id to it } }
            .sortedByDescending { it.second.length }
            .firstOrNull { (id, name) -> hasPhrase(text, name) }?.first
    }

    private fun findSkill(text: String): String? {
        val skills = SkillRegistry.allSkills()
        return skills.firstOrNull { skill ->
            val names = listOf(skill.id, skill.nameBn, skill.id.replace('-', ' ')) +
                when (skill.id) {
                    "saree-seller" -> listOf("saree seller", "শাড়ি বিক্রেতা", "শাড়ি", "সারি বিক্রেতা")
                    else -> emptyList()
                }
            names.any { hasPhrase(text, it) }
        }?.id
    }

    private fun hasApiKeySubject(text: String): Boolean = hasAnyPhrase(
        text,
        listOf("api key", "api keys", "api provider", "api providers", "api", "এ পি আই", "এপিআই", "এपीআই")
    )

    private fun hasAction(text: String, actions: List<String>): Boolean =
        actions.any { action -> hasPhrase(text, action) }

    private fun hasAnyPhrase(text: String, phrases: List<String>): Boolean =
        phrases.any { phrase -> hasPhrase(text, phrase) }

    /** Phrase matching with explicit boundaries; Java \b is not reliable for Bengali. */
    private fun hasPhrase(text: String, phrase: String): Boolean {
        val normalizedPhrase = normalize(phrase)
        if (normalizedPhrase.isBlank()) return false
        if (normalizedPhrase.all { it.code < 128 }) {
            return Regex("""(?:^|\s)${Regex.escape(normalizedPhrase)}(?:\s|$)""")
                .containsMatchIn(text)
        }
        var from = 0
        while (true) {
            val index = text.indexOf(normalizedPhrase, from)
            if (index < 0) return false
            val beforeOk = index == 0 || text[index - 1].isWhitespace()
            val end = index + normalizedPhrase.length
            val afterOk = end == text.length || text[end].isWhitespace() ||
                hasAttachedParticleAfter(text, end)
            if (beforeOk && afterOk) return true
            from = index + 1
        }
    }

    private fun containsEnglishWord(text: String, word: String): Boolean = hasPhrase(text, word)

    /**
     * Bengali and Banglish particles are often spoken/written directly after
     * the subject (সেটিংসকে, WhatsAppকে, settingske). They are boundaries for
     * a phrase, but only when the complete particle ends at a word boundary.
     */
    private fun hasAttachedParticleAfter(text: String, end: Int): Boolean {
        val particles = listOf("কে", "রে", "এর", "এ", "তে", "ke", "re", "er")
        return particles.any { particle ->
            text.startsWith(particle, end, ignoreCase = true) &&
                (end + particle.length == text.length ||
                    text[end + particle.length].isWhitespace())
        }
    }

    private fun stripDecorations(raw: String, assistantName: String): String {
        var text = raw
        val names = mutableListOf("jarves", "jarvis", "maya", "মায়া", "মায়া", "জার্ভিস", "জারভিস")
        if (assistantName.isNotBlank()) names += normalize(assistantName)
        val prefixes = mutableListOf(
            "please ", "pls ", "pliz ", "প্লিজ ", "hey ", "can you ", "could you ", "would you "
        )
        names.forEach { name -> prefixes += "$name " }
        val suffixes = mutableListOf(" please", " pls", " pliz", " প্লিজ", " তো")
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
            text == "na" || text.endsWith(" না") || text.endsWith(" na") ||
            text.contains(" করো না") || text.contains(" খোলো না") ||
            text.contains(" koro na") || text.contains(" kholo na") ||
            text.contains(" bandho koro na")

    private fun normalize(raw: String): String = raw
        .lowercase()
        .replace(Regex("[\\p{Punct}।?!]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private val OPEN_ACTIONS = listOf(
        "open", "opin", "ওপেন", "ওপিন", "খোলো", "খুলো", "খুলুন", "খোলা",
        "kholo", "khulo", "khulen", "khulun", "opon", "chalu", "shuru",
        "চালু", "শুরু", "start", "launch"
    )
    private val CLOSE_ACTIONS = listOf(
        "close", "ক্লোজ", "বন্ধ", "লুকাও", "লুকান", "সরাও", "সরিয়ে", "hide",
        "bondho", "bandho", "lukao", "lukun", "sorao", "sarao", "off",
        "বের হও", "ফিরে যাও"
    )
    private val ENABLE_ACTIONS = listOf(
        "enable", "on", "চালু", "শুরু", "অন", "start", "turn on", "chalu", "shuru"
    )
    private val DISABLE_ACTIONS = listOf(
        "disable", "off", "বন্ধ", "অফ", "close", "লুকাও", "সরাও", "turn off",
        "bondho", "bandho", "lukao", "sorao"
    )
    private val DELETE_ACTIONS = listOf("delete", "ডিলিট", "মুছে", "মুছ")
    private val EDIT_ACTIONS = listOf("edit", "এডিট", "সম্পাদনা", "পরিবর্তন")

    private val CHAT_BOX_SUBJECTS = listOf(
        "chat box", "chatbox", "চ্যাট বক্স", "চ্যাটবক্স", "chat", "চ্যাট"
    )
    private val SETTINGS_SUBJECTS = listOf("settings", "setting", "সেটিংস", "সেটিং")
    private val PLUGIN_SUBJECTS = listOf("plugin", "plugins", "প্লাগইন", "প্লাগইনস", "প্লাগিন")
    private val SKILL_SUBJECTS = listOf("skill", "skills", "স্কিল", "স্কিলস")
    private val CHATS_SUBJECTS = listOf("chats", "chat history", "চ্যাটের তালিকা", "চ্যাট লিস্ট")
    private val PROJECT_SUBJECTS = listOf("projects", "project", "প্রজেক্ট", "প্রজেক্টস")
    private val MEMORY_SUBJECTS = listOf("memory", "মেমোরি", "স্মৃতি")
}
