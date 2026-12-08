package com.sojibhuiya.jarves.plugins

/**
 * 0.2.40 — Skill registry.
 *
 * A skill is NOT an account connection: it is instructions in Bengali that
 * Jarves follows when the work matches — Claude-style. A skill has no
 * secrets, no API calls and no code that runs by itself. A script inside a
 * skill is only ever shown to the user and run after their permission.
 *
 * The first skill is the Saree Seller skill. Its blanks (page name, real
 * prices, stock) stay blank: Jarves must NEVER invent a price or stock.
 * If the price is not filled in, the answer is "জানি না", never a guess.
 */
data class SkillDefinition(
    /** Stable id, e.g. `saree-seller`. */
    val id: String,
    /** Name shown to the user, in Bengali. */
    val nameBn: String,
    /** When to use it — this is what Jarves matches the user's request against. */
    val descriptionBn: String,
    /** The full instructions, in Bengali. */
    val instructions: String,
    /** Where it came from: "built-in" or the GitHub link it was installed from. */
    val source: String
)

object SkillRegistry {

    /** The Saree Seller skill, exactly as drafted (blanks left blank). */
    const val SAREE_SELLER_SKILL_MD: String = """
---
name: saree-seller
description: শাড়ি বিক্রির কাজে Jarves-কে সাহায্য করে — কাস্টমারকে বাংলায় দাম, COD আর ডেলিভারি বোঝায়, ইনবক্সে অর্ডার নেয়। যখন কেউ শাড়ি কিনতে চায়, দাম জিজ্ঞেস করে, বা অর্ডার দিতে চায়, তখন ব্যবহার করো।
---

# শাড়ি বিক্রেতা স্কিল

এই স্কিলটা Jarves-কে শেখায়, শাড়ির কাস্টমারের সাথে বাংলায় নরম করে কেমন করে কথা বলতে হয়। কোনো অ্যাকাউন্ট লাগে না — শুধু এই নির্দেশটুকুই।

> **এটা এখনো খসড়া / ডেমো।** সজীবের এখনো আসল স্টক নেই, দামের তালিকা নেই, পেজের নামও ঠিক হয়নি। তাই নিচে `[ ]`-এর ভেতরে যা আছে, সেটা সজীব বসাবে — Jarves নিজে থেকে দাম বা স্টক বানাবে না।

## কখন এই স্কিল ব্যবহার করবে

- কাস্টমার শাড়ির দাম জিজ্ঞেস করলে
- কাস্টমার অর্ডার দিতে চাইলে, বা "কীভাবে কিনবো?" জিজ্ঞেস করলে
- কাস্টমার COD, ডেলিভারি, বা ঠিকানা নিয়ে জিজ্ঞেস করলে
- শাড়ির পোস্টের কমেন্টের উত্তর লিখতে হলে

## কীভাবে কথা বলবে

- বাংলায়, নরম আর পরিষ্কার করে। ছোট ছোট বাক্য। একবারে একটা প্রশ্ন।
- দাম, COD, ডেলিভারি — এই তিনটা লুকাবে না। কাস্টমার যা জিজ্ঞেস করেছে, তার সরাসরি উত্তর দেবে।
- জোর করে বিক্রি করবে না। কাস্টমার "ভাবছি" বললে চাপ দেবে না, একবার শুধু মনে করিয়ে দিতে পারো।

## যা জানা আছে (ডেমো)

- শাড়ি দিয়ে শুরু, পরে আরও পণ্য আসবে। দাম থাকবে বাজেটের মধ্যে, প্রিমিয়াম নয়।
- ডেমো ডিজাইন আছে: সিঁদুর-লাল সিল্ক (সোনালি জরি ফুলের কাজ), লাল, মেরুন, নেভি ব্লু, সবুজ (এমারাল্ড), সাদা-লাল। এগুলো ডেমো ছবি, আসল স্টক নয়।
- বাজারে এই ধরনের শাড়ি সাধারণত ৩৫০–৫০০ টাকার মধ্যে বিক্রি হয় — এটা বাজারের ধারণা, এই দোকানের দাম নয়। আসল দাম সজীব ঠিক করবে।
- প্রায় সব বাজেট শাড়ির বিক্রেতা ক্যাশ অন ডেলিভারি দেয়, কোনো অগ্রিম নেয় না, অর্ডার নেয় ইনবক্সে।

## সজীব যা বসাবে (খালি জায়গা)

- পেজের নাম: [পেজের নাম]
- শাড়ির তালিকা আর আসল দাম: [যেমন — সিঁদুর-লাল সিল্ক: ___ টাকা]
- স্টক আছে কি না: [হ্যাঁ / না]
- ডেলিভারি চার্জ: [ঢাকার ভেতরে ___ টাকা, ঢাকার বাইরে ___ টাকা]
- কুরিয়ার: [Steadfast / Pathao / RedX — যেটা ঠিক হবে]

## অর্ডার নেওয়ার ধাপ

1. শাড়িটা কোনটা, সেটা নিশ্চিত করো — রং আর ডিজাইন মুখে বলিয়ে নাও।
2. দামটা বলো (তালিকা থেকে, নিজে থেকে নয়), সাথে ডেলিভারি চার্জ।
3. COD বোঝাও: "অগ্রিম লাগবে না, পার্সেল হাতে পেয়ে টাকা দেবেন।"
4. ঠিকানা নাও — নাম, মোবাইল নম্বর, পুরো ঠিকানা।
5. পুরো অর্ডারটা একবার পড়ে শুনিয়ে কনফার্ম করো: শাড়ি, দাম, কাস্টমার এর নাম, ফোন নম্বর, ঠিকানা। নিচে একটি Order Confarm ও Order Cancel button দিয়ে দাও কনফার্ম করে দিবে cancel করলে ধন্যবাদ দিয়ে বাদ দিবে আর যদি কিছু এডিট করতে চাই যেনো ম্যাসেজ করে তুমি সেটা তাকে রিপিট করে বলে কনফার্ম করবে
6. বলো: "অর্ডারটা নিলাম, পার্সেল পাঠালে ট্র্যাকিং জানিয়ে দেবো।"

## কখনো যা করবে না

- দাম, স্টক, বা ডেলিভারির তারিখ নিজে থেকে বানাবে না। জানা না থাকলে বলবে: "এইটুকু আমি এখন জানি না, সজীবকে জিজ্ঞেস করে জানাচ্ছি।"
- কাস্টমারের কাছ থেকে অগ্রিম টাকা চাইবে না, বিকাশ নম্বর দেবে না।
- কাস্টমারকে বারবার মেসেজ দিয়ে বিরক্ত করবে না — একবার মনে করিয়ে দেওয়ার পর থামবে।

## উদাহরণ

**কাস্টমার:** "লাল শাড়িটার দাম কত?"
**Jarves:** "সিঁদুর-লাল সিল্ক শাড়িটা [___ টাকা]। সোনালি জরি ফুলের কাজ আছে। অগ্রিম লাগবে না — ক্যাশ অন ডেলিভারি। নিতে চাইলে আপনার নাম আর ঠিকানাটা দিন।"

**কাস্টমার:** "ঠিকানা কীভাবে দেবো?"
**Jarves:** "আপনার নাম, মোবাইল নম্বর, পুরো ঠিকানা — এটুকুই লাগবে। যদি কাস্টমার মেসেঞ্জার এ অর্ডার দেয় তাহলে তাকে বলবে যদি সম্ভব হয় আপনার Whatsapp number চাইবে "
"""

    val sareeSellerSkill: SkillDefinition
        get() = parseSkillMd(SAREE_SELLER_SKILL_MD, source = "built-in")
            ?: SkillDefinition(
                id = "saree-seller",
                nameBn = "শাড়ি বিক্রেতা",
                descriptionBn = "শাড়ি বিক্রির কাজে সাহায্য করে।",
                instructions = SAREE_SELLER_SKILL_MD,
                source = "built-in"
            )

    /** Every skill Jarves knows in 0.2.40: just the Saree Seller skill. */
    fun allSkills(): List<SkillDefinition> = listOf(sareeSellerSkill)

    /**
     * The instruction text for the enabled skills, added to the Live system
     * instruction. Empty when no skill is enabled — then nothing changes.
     */
    fun skillInstructionSection(enabledSkillIds: Set<String>): String {
        val enabled = allSkills().filter { it.id in enabledSkillIds }
        if (enabled.isEmpty()) return ""
        return buildString {
            append("SKILLS:\n")
            for (skill in enabled) {
                append("- ${skill.nameBn}: ${skill.descriptionBn}\n")
                append("  নিয়ম: ${skill.instructions.take(600)}\n")
            }
            append("দাম, স্টক বা ডেলিভারির তারিখ জানা না থাকলে বানাবে না — বলবে \"জানি না\"।")
        }
    }

    /**
     * Parses a Claude-style SKILL.md: frontmatter between `---` lines with
     * `name` and `description`, then the instructions below. Returns null
     * when the name or description is missing — an unusable skill is never
     * installed silently.
     */
    fun parseSkillMd(text: String, source: String): SkillDefinition? {
        val lines = text.lines()
        if (lines.isEmpty() || lines[0].trim() != "---") return null
        val endIndex = lines.drop(1).indexOfFirst { it.trim() == "---" }
        if (endIndex < 0) return null
        val frontmatter = lines.subList(1, endIndex + 1)
        var name: String? = null
        var description = StringBuilder()
        var readingDescription = false
        for (line in frontmatter) {
            when {
                line.startsWith("name:") -> {
                    name = line.removePrefix("name:").trim()
                    readingDescription = false
                }
                line.startsWith("description:") -> {
                    description.append(line.removePrefix("description:").trim())
                    readingDescription = true
                }
                readingDescription && line.startsWith(" ") -> {
                    description.append(" ").append(line.trim())
                }
                else -> readingDescription = false
            }
        }
        val id = name?.trim().orEmpty()
        val descriptionText = description.toString().trim()
        if (id.isEmpty() || descriptionText.isEmpty()) return null
        val instructions = lines.drop(endIndex + 2).joinToString("\n").trim()
        if (instructions.isEmpty()) return null
        return SkillDefinition(
            id = id,
            nameBn = id,
            descriptionBn = descriptionText,
            instructions = instructions,
            source = source
        )
    }

    /**
     * GitHub skill install: given the file paths of a repo/folder the user
     * linked, find the SKILL.md to read. Prefers the Claude layout
     * `.claude/skills/<name>/SKILL.md`, then `skills/<name>/SKILL.md`, then
     * any SKILL.md. Returns null when there is no SKILL.md at all.
     */
    fun findSkillMdPath(filePaths: List<String>): String? {
        val skillFiles = filePaths.filter { it.endsWith("SKILL.md") }
        if (skillFiles.isEmpty()) return null
        return skillFiles.firstOrNull { it.contains(".claude/skills/") }
            ?: skillFiles.firstOrNull { it.startsWith("skills/") }
            ?: skillFiles.first()
    }
}
