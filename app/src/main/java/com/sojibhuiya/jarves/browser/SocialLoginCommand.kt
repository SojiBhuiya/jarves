package com.sojibhuiya.jarves.browser

/**
 * Deterministic social-login trigger (0.0.112). Facebook/Instagram only serve
 * reel media URLs to a logged-in session, so Sojeeb signs in once inside
 * Jarves' own browser; CookieManager keeps that session for later link reads.
 * Detection is plain code, never the model.
 */
object SocialLoginCommand {

    enum class Site(val label: String, val loginUrl: String) {
        FACEBOOK("Facebook", "https://m.facebook.com/login/"),
        INSTAGRAM("Instagram", "https://www.instagram.com/accounts/login/")
    }

    /** Noor Link: kind=command, or message starting LOGIN_FACEBOOK / LOGIN_INSTAGRAM. */
    fun fromNoor(kind: String?, text: String): Site? {
        val trimmed = text.trim()
        if (trimmed.startsWith("LOGIN_FACEBOOK", ignoreCase = true)) return Site.FACEBOOK
        if (trimmed.startsWith("LOGIN_INSTAGRAM", ignoreCase = true)) return Site.INSTAGRAM
        if (kind.equals("command", ignoreCase = true)) return detect(trimmed)
        return null
    }

    /** Voice/text: "Facebook login করো", "Instagram-এ login করো", "log in to facebook". */
    fun detect(raw: String): Site? {
        val text = raw.lowercase()
            .replace(Regex("[\\p{Punct}।?!]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isBlank()) return null
        val wantsLogin = listOf(
            "login", "log in", "লগইন", "লগ ইন", "sign in", "সাইন ইন"
        ).any { text.contains(it) }
        if (!wantsLogin) return null
        return when {
            text.contains("facebook") || text.contains("ফেসবুক") || text.contains("fb ") ||
                text.startsWith("fb") -> Site.FACEBOOK
            text.contains("instagram") || text.contains("ইনস্টাগ্রাম") || text.contains("insta") ->
                Site.INSTAGRAM
            else -> null
        }
    }

    // 0.0.118: Jarves never opens a Facebook/Instagram login again — it
    // triggered a security block for Sojeeb. Detection stays only so the
    // command gets this safe explanation instead of reaching the model.
    fun prompt(site: Site): String =
        "সজীব, Jarves-এর ভিতরে ${site.label} login আর করবো না — ওতে তোমার account-এ security block এসেছিল। " +
            "তুমি reel link দিলে আমি তোমার নিজের ${site.label} app-এ খুলে, তোমার অনুমতি নিয়ে শব্দ শুনে বলবো। " +
            "চাইলে video-টা Facebook/Instagram থেকে Share করে Jarves-এ পাঠালেও আমি শুনে বলতে পারবো।"
}
