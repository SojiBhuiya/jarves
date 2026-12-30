package com.sojibhuiya.jarves.whatsapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/**
 * 0.0.136 — recipient resolution without asking Sojeeb first.
 *
 * Phone test 2026-12-29: Maya kept asking for Tamim bhai's number and he
 * said "নাম্বার দেওয়া আছে তুমি হোয়াটসঅ্যাপ চেক করো তাহলেই তো খুইজা পাও" —
 * the number is already in his chats/contacts, Maya should find it herself.
 * Resolution order: saved mapping -> phone contacts -> WhatsApp chats
 * (server /lookup) -> only then ask him. Contacts are searched only on his
 * send command, and a found number goes only to his own WhatsApp server.
 */
object WhatsAppNameMatching {

    private val honorifics = setOf(
        "ভাই", "আপু", "আপা", "bhai", "vai", "apu", "apa", "brother", "sister"
    )

    // Spoken Bengali name <-> how it is usually saved in English contacts.
    private val transliterations = mapOf(
        "তামিম" to "tamim", "রহিম" to "rahim", "করিম" to "karim",
        "আরিফ" to "arif", "সাকিব" to "sakib", "রাকিব" to "rakib",
        "হাসান" to "hasan", "হোসেন" to "hossain", "ইসলাম" to "islam",
        "আহমেদ" to "ahmed", "মাহমুদ" to "mahmud", "সজীব" to "sojeeb",
        "নাঈম" to "naim", "ফাহিম" to "fahim", "শাহীন" to "shahin",
        "রুবেল" to "rubel", "সুমন" to "sumon", "লিটন" to "liton",
        "মামুন" to "mamun", "কামাল" to "kamal", "জামাল" to "jamal",
        "বাবুল" to "babul", "আলম" to "alam", "শরীফ" to "sharif",
        "নাসির" to "nasir", "কবির" to "kabir", "সেলিম" to "selim",
        "হারুন" to "harun", "ইউসুফ" to "yusuf", "ইব্রাহিম" to "ibrahim",
        "মুহাম্মদ" to "muhammad", "মোহাম্মদ" to "mohammad", "আব্দুল" to "abdul",
        "ফাতেমা" to "fatema", "আয়েশা" to "ayesha", "মারিয়া" to "maria",
        "নুসরাত" to "nusrat", "তানিয়া" to "tania", "শারমিন" to "sharmin",
        "রুমা" to "ruma", "সুমি" to "sumi", "লিমা" to "lima",
        // English words he says in Bengali script, saved in English in contacts.
        "পার্সোনাল" to "personal", "পারসোনাল" to "personal", "নোট" to "note",
        "এলিয়াস" to "elias", "ইলিয়াস" to "elias", "এন্টারপ্রাইজ" to "enterprise",
        "আকরাম" to "akram",
        "অফিস" to "office", "হোম" to "home", "মোবাইল" to "mobile",
        "নতুন" to "new", "পুরান" to "old", "সিম" to "sim"
    )
    private val reverseTransliterations =
        transliterations.entries.associate { (bn, en) -> en to bn }

    fun normalize(name: String): String = name.lowercase()
        .replace(Regex("""[^\p{L}\p{M}\p{N}\s]"""), " ")
        .split(Regex("""\s+"""))
        .filter { it.isNotBlank() && it !in honorifics }
        .joinToString(" ")
        .trim()

    /** All spellings worth searching for this spoken name. */
    fun variants(name: String): List<String> {
        val base = normalize(name)
        if (base.isBlank()) return emptyList()
        val out = linkedSetOf(base)
        for (word in base.split(" ")) {
            transliterations[word]?.let { out += it }
            reverseTransliterations[word]?.let { out += it }
        }
        // Whole-name transliteration when every word is known.
        val words = base.split(" ")
        if (words.all { transliterations.containsKey(it) }) {
            out += words.joinToString(" ") { transliterations.getValue(it) }
        }
        if (words.all { reverseTransliterations.containsKey(it) }) {
            out += words.joinToString(" ") { reverseTransliterations.getValue(it) }
        }
        return out.toList()
    }

    private val weakTokens = setOf(
        "নাম", "নম্বর", "নাম্বার", "message", "messages", "msg", "whatsapp", "হোয়াটসঅ্যাপ",
        "the", "to", "ke", "কে", "রে"
    )

    /** Strong name tokens exclude command words and honorifics. */
    fun strongTokens(name: String): Set<String> = normalize(name)
        .split(" ")
        .filter { it.isNotBlank() && it !in weakTokens && it.length > 1 }
        .toSet()

    /** True only when a real name token matches, not an arbitrary substring. */
    fun hasStrongMatch(contactName: String, queries: List<String>): Boolean {
        val contactTokens = strongTokens(contactName)
        if (contactTokens.isEmpty()) return false
        return queries.any { query ->
            val queryTokens = variants(query).flatMap { strongTokens(it) }.toSet()
            queryTokens.isNotEmpty() && queryTokens.any { it in contactTokens }
        }
    }

    /** Narrow a candidate list by strong tokens without ever choosing for the user. */
    fun filterStrongMatches(
        matches: List<WhatsAppContactMatch>,
        recipient: String
    ): List<WhatsAppContactMatch> {
        return matches.filter { hasStrongMatch(it.name, listOf(recipient)) }
    }

    /** 3 exact, 2 whole-word, 1 substring, 0 no match. */
    fun matchScore(contactName: String, queries: List<String>): Int {
        val norm = normalize(contactName)
        if (norm.isBlank()) return 0
        var best = 0
        for (q in queries) {
            best = maxOf(
                best, when {
                    norm == q -> 3
                    norm.split(" ").contains(q) || q.split(" ").contains(norm) -> 2
                    norm.contains(q) || q.contains(norm) -> 1
                    else -> 0
                }
            )
        }
        return best
    }

    /** Only an explicit numbered choice is accepted while candidates are pending. */
    fun explicitCandidateChoice(
        raw: String,
        candidates: List<WhatsAppContactMatch>
    ): WhatsAppContactMatch? {
        val text = raw.trim()
        val ascii = Regex("""^([1-9])(?:\s*(?:নম্বর|number))?[.)]?$""", RegexOption.IGNORE_CASE)
        val bengali = Regex("""^([১-৯])(?:\s*(?:নম্বর|number))?[.)]?$""", RegexOption.IGNORE_CASE)
        val index = ascii.matchEntire(text)?.groupValues?.get(1)?.toIntOrNull()?.minus(1)
            ?: bengali.matchEntire(text)?.groupValues?.get(1)?.let { digit ->
                "১২৩৪৫৬৭৮৯".indexOf(digit.first()).takeIf { it >= 0 }?.plus(1)
            }?.minus(1)
        return index?.let { candidates.getOrNull(it) }
    }

    fun normalizePhone(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        val normalized = when {
            digits.length == 11 && digits.startsWith("01") -> "88$digits"
            digits.length == 10 && digits.startsWith("1") -> "880$digits"
            else -> digits
        }
        return normalized.takeIf { it.length >= 10 }
    }
}

data class WhatsAppContactMatch(
    val name: String,
    val number: String,
    val source: String = "phone",
    // 0.0.143: Baileys @lid chats may have no phone number yet; keep the
    // jid so the chat is still findable/readable instead of dropped.
    val jid: String = "",
    val isSelf: Boolean = false
)

object WhatsAppPhoneContacts {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Searches the phone's contacts by spoken name. Returns distinct numbers
     * best-match first; empty when permission is missing or nothing matches.
     */
    fun search(context: Context, recipient: String): List<WhatsAppContactMatch> {
        if (!hasPermission(context)) return emptyList()
        val queries = WhatsAppNameMatching.variants(recipient)
        if (queries.isEmpty()) return emptyList()
        val scored = mutableListOf<Pair<Int, WhatsAppContactMatch>>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                )
                val numberIdx = cursor.getColumnIndex(
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx).orEmpty()
                    val score = WhatsAppNameMatching.matchScore(name, queries)
                    if (score == 0) continue
                    val number = WhatsAppNameMatching.normalizePhone(
                        cursor.getString(numberIdx).orEmpty()
                    ) ?: continue
                    scored += score to WhatsAppContactMatch(name, number)
                }
            }
        }
        return scored.filter { WhatsAppNameMatching.hasStrongMatch(it.second.name, queries) }
            .sortedByDescending { it.first }
            .map { it.second.copy(source = "phone") }
            .distinctBy { it.number }
            .take(10)
    }
}
