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

    fun prompt(site: Site): String =
        "${site.label} login-এর page খুলে দিলাম। তুমি নিজে login করো, " +
            "এরপর থেকে Jarves তোমার login দিয়েই reel-এর ভিডিও শুনতে পারবে।"
}
