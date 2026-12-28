package com.sojibhuiya.jarves.plugins

/**
 * 0.2.40 — Plugin runners.
 *
 * A runner is the code that does a plugin tool's real work. In 0.2.40 the
 * runners do NOT call any network yet: no plugin is connected, so there is
 * nothing real to call. Every runner answers honestly in Bengali instead:
 * "not connected yet, here is what is needed". A runner must never invent
 * a post, a message or an order.
 *
 * Real API calls (Facebook Graph API, Messenger Send API, Shopify Admin
 * API) are the next step, after a real Page token / store token exists.
 * They will live here, behind the same status checks.
 */
object PluginRunners {

    /** Which plugins the user has switched on, and which are really connected. */
    data class PluginState(
        val enabledIds: Set<String> = emptySet(),
        val connectedIds: Set<String> = emptySet(),
        /** True when the user asked to see Shopify sample data. */
        val shopifyDemoWanted: Boolean = false
    )

    /**
     * Runs one plugin tool by name and returns a Bengali answer for the user.
     * Unknown tool names are refused, never guessed at.
     */
    fun runPluginTool(toolName: String, state: PluginState): String {
        val manifest = PluginRegistry.allPlugins()
            .find { manifest -> manifest.tools.any { it.name == toolName } }
            ?: return "এই টুলটা আমি চিনি না, তাই কিছু করিনি।"
        if (manifest.id == PluginRegistry.ID_BUILT_IN) {
            return "এই টুলটা প্লাগইনের নয়, Jarves-এর নিজের কাজ — প্লাগইনের রানার দিয়ে চালানো যাবে না।"
        }
        if (manifest.id !in state.enabledIds) {
            return "${manifest.nameBn} প্লাগইন এখন বন্ধ আছে। চালু করলে তবেই কাজ করবে।"
        }
        return when (manifest.id) {
            PluginRegistry.ID_FACEBOOK -> runFacebookTool(toolName)
            PluginRegistry.ID_MESSENGER -> runMessengerTool(toolName)
            PluginRegistry.ID_WHATSAPP ->
                "WhatsApp এখনো সংযুক্ত নয়। Plugins থেকে Connect চেপে pairing code WhatsApp-এর Linked Devices-এ বসালে তবেই মেসেজ পাঠানো যাবে।"
            PluginRegistry.ID_SHOPIFY -> runShopifyTool(toolName, state)
            else -> "এই প্লাগইনটা এখনো বানানো হয়নি।"
        }
    }

    private fun runFacebookTool(toolName: String): String =
        when (toolName) {
            "facebook_read_posts" ->
                "Facebook প্লাগইন এখনো সংযুক্ত নয়। পেজের পোস্ট পড়তে হলে Facebook Page আর Page token জোড়া দিতে হবে।"
            "facebook_publish_post" ->
                "Facebook প্লাগইন এখনো সংযুক্ত নয়। পোস্ট করার আগে Facebook Page আর Page token জোড়া দিতে হবে, আর পোস্টটা তোমাকে দেখিয়ে অনুমতি নিতে হবে।"
            "facebook_read_comments" ->
                "Facebook প্লাগইন এখনো সংযুক্ত নয়। কমেন্ট পড়তে হলে Facebook Page আর Page token জোড়া দিতে হবে।"
            else -> "এই Facebook টুলটা আমি চিনি না।"
        }

    private fun runMessengerTool(toolName: String): String =
        when (toolName) {
            "messenger_read_messages" ->
                "Messenger প্লাগইন এখনো সংযুক্ত নয়। মেসেজ পড়তে হলে Facebook Page আর Page token জোড়া দিতে হবে।"
            "messenger_reply" ->
                "Messenger প্লাগইন এখনো সংযুক্ত নয়। উত্তর দেওয়ার আগে Facebook Page আর Page token জোড়া দিতে হবে। মনে রেখো: কাস্টমারের মেসেজের ২৪ ঘণ্টার ভেতরে উত্তর ফ্রি, কার্ড লাগে না; জানালার বাইরে গেলে Utility Template লাগে, আর অফার নিজে থেকে পাঠানো যাবে না।"
            else -> "এই Messenger টুলটা আমি চিনি না।"
        }

    private fun runShopifyTool(toolName: String, state: PluginState): String {
        if (!state.shopifyDemoWanted) {
            return "Shopify এখন বন্ধ আছে — দোকান নেই, কার্ড নেই। তাই আসল অর্ডার দেখানো যাবে না। ডেমো ডেটা দেখতে চাইলে ডেমো মোড চালু করো।"
        }
        val demo = PluginRegistry.shopifyDemoOrders()
        val lines = demo.joinToString("\n") { order ->
            "${order.label} | ${order.orderId} | ${order.productBn} | ${order.priceText} | ${order.statusBn}"
        }
        return when (toolName) {
            "shopify_read_orders" -> "Shopify ডেমো অর্ডার (আসল নয়):\n$lines"
            "shopify_read_products" -> "Shopify ডেমো পণ্য (আসল নয়):\n$lines"
            "shopify_update_order" -> "ডেমো অর্ডারের স্ট্যাটাস বদলানো যাবে না — এটা আসল অর্ডার নয়।"
            else -> "এই Shopify টুলটা আমি চিনি না।"
        }
    }
}
