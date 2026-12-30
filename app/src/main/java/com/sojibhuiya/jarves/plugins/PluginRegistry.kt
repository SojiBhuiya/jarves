package com.sojibhuiya.jarves.plugins

/**
 * 0.2.40 — Plugin registry.
 *
 * The single rule that matters: a plugin tool is offered to Gemini Live
 * ONLY when its plugin is enabled AND connected right now. A plugin that
 * is disabled, not connected, or blocked contributes no tools at all — the
 * model never learns the tool name, so it can never call it by mistake and
 * Jarves can never claim a result it did not earn.
 *
 * The manifest status is the INITIAL state only (Facebook/Messenger start
 * NOT_CONNECTED, Shopify starts BLOCKED). Whether a plugin is connected
 * right now is runtime state, passed in as `connectedIds` — a token and a
 * successful test call move it to CONNECTED. BLOCKED is different: a blocked
 * plugin can never offer tools in this version, even if it is enabled.
 *
 * The 5 built-in tools (search_web, search_videos, play_video,
 * control_playback, browse) stay as the built-in plugin: they are always
 * offered, exactly as in 0.2.39.
 *
 * In 0.2.40 no plugin is connected yet: Facebook and Messenger need a real
 * Facebook Page + Page access token, and Shopify is BLOCKED (no store, no
 * card). That is the honest state, not a failure.
 */
object PluginRegistry {

    const val ID_BUILT_IN = "builtin"
    const val ID_FACEBOOK = "facebook"
    const val ID_MESSENGER = "messenger"
    const val ID_SHOPIFY = "shopify"
    const val ID_WHATSAPP = "whatsapp"

    /** The label every piece of sample data must carry — never a real order. */
    const val DEMO_LABEL = "ডেমো — আসল অর্ডার নয়"

    /** The 5 tools Jarves already had in 0.2.39, now as the built-in plugin. */
    val builtInTools: List<PluginTool> = listOf(
        PluginTool(
            name = "search_web",
            descriptionBn = "ইন্টারনেটে এখনকার তথ্য খোঁজা"
        ),
        PluginTool(
            name = "search_videos",
            descriptionBn = "YouTube-এ ভিডিও খোঁজা"
        ),
        PluginTool(
            name = "play_video",
            descriptionBn = "বাছা ভিডিও চালানো"
        ),
        PluginTool(
            name = "control_playback",
            descriptionBn = "চলমান ভিডিও থামানো, চালানো বা ছোট করা"
        ),
        PluginTool(
            name = "browse",
            descriptionBn = "অ্যাপের ভেতরের ব্রাউজারে পাতা খোলা, স্ক্রল করা, লিংকে ক্লিক করা"
        )
    )

    val builtInManifest: PluginManifest = PluginManifest(
        id = ID_BUILT_IN,
        nameBn = "Jarves-এর নিজের টুল",
        descriptionBn = "খোঁজা, YouTube চালানো আর ব্রাউজার — অ্যাপের নিজের কাজ।",
        version = 1,
        tools = builtInTools,
        permissionsBn = emptyList(),
        secretsNeededBn = emptyList(),
        status = PluginStatus.CONNECTED,
        statusReasonBn = "অ্যাপের ভেতরেই আছে, আলাদা অ্যাকাউন্ট লাগে না।"
    )

    val facebookManifest: PluginManifest = PluginManifest(
        id = ID_FACEBOOK,
        nameBn = "Facebook Page",
        descriptionBn = "পেজের পোস্ট আর কমেন্ট পড়া, পোস্ট করা। Facebook Page আর Page token লাগবে।",
        version = 1,
        tools = listOf(
            PluginTool(
                name = "facebook_read_posts",
                descriptionBn = "পেজের পোস্ট পড়া",
                parameters = listOf("page_id")
            ),
            PluginTool(
                name = "facebook_publish_post",
                descriptionBn = "পেজে পোস্ট করা (অনুমতি নিয়ে)",
                parameters = listOf("page_id", "text")
            ),
            PluginTool(
                name = "facebook_read_comments",
                descriptionBn = "পোস্টের কমেন্ট পড়া",
                parameters = listOf("post_id")
            )
        ),
        permissionsBn = listOf("পেজের পোস্ট পড়া", "পোস্ট করা", "কমেন্ট পড়া"),
        secretsNeededBn = listOf("Facebook Page", "Page access token"),
        status = PluginStatus.NOT_CONNECTED,
        statusReasonBn = "এখনো সংযুক্ত নয় — Facebook Page আর Page token জোড়া দিলে তবেই কাজ করবে।"
    )

    val messengerManifest: PluginManifest = PluginManifest(
        id = ID_MESSENGER,
        nameBn = "Messenger",
        descriptionBn = "পেজের মেসেজ পড়া আর উত্তর দেওয়া। ২৪ ঘণ্টার ভেতরে উত্তর ফ্রি, কার্ড লাগে না।",
        version = 1,
        tools = listOf(
            PluginTool(
                name = "messenger_read_messages",
                descriptionBn = "পেজের মেসেজ পড়া",
                parameters = listOf("page_id")
            ),
            PluginTool(
                name = "messenger_reply",
                descriptionBn = "কাস্টমারের মেসেজের উত্তর দেওয়া (২৪ ঘণ্টার জানালার ভেতরে)",
                parameters = listOf("recipient_id", "text")
            )
        ),
        permissionsBn = listOf("পেজের মেসেজ পড়া", "মেসেজের উত্তর দেওয়া"),
        secretsNeededBn = listOf("Facebook Page", "Page access token"),
        status = PluginStatus.NOT_CONNECTED,
        statusReasonBn = "এখনো সংযুক্ত নয় — Facebook Page আর Page token জোড়া দিলে তবেই কাজ করবে।"
    )

    val shopifyManifest: PluginManifest = PluginManifest(
        id = ID_SHOPIFY,
        nameBn = "Shopify",
        descriptionBn = "দোকানের অর্ডার, পণ্য আর স্টক দেখা, অর্ডারের স্ট্যাটাস বদলানো। দোকান আর কার্ড লাগবে।",
        version = 1,
        tools = listOf(
            PluginTool(
                name = "shopify_read_orders",
                descriptionBn = "দোকানের অর্ডার পড়া",
                parameters = listOf("status")
            ),
            PluginTool(
                name = "shopify_read_products",
                descriptionBn = "পণ্য আর স্টক পড়া"
            ),
            PluginTool(
                name = "shopify_update_order",
                descriptionBn = "অর্ডারের স্ট্যাটাস বদলানো (অনুমতি নিয়ে)",
                parameters = listOf("order_id", "status")
            )
        ),
        permissionsBn = listOf("অর্ডার পড়া", "পণ্য আর স্টক পড়া", "অর্ডারের স্ট্যাটাস বদলানো"),
        secretsNeededBn = listOf("Shopify দোকানের ঠিকানা", "Access token", "পেইড Shopify প্ল্যান", "কার্ড"),
        status = PluginStatus.BLOCKED,
        statusReasonBn = "এখন বন্ধ আছে — দোকান নেই, কার্ড নেই। দোকান আর কার্ডের ব্যবস্থা হলে তবেই সংযোগ করা যাবে।",
        demoMode = true
    )

    val whatsappManifest: PluginManifest = PluginManifest(
        id = ID_WHATSAPP,
        nameBn = "WhatsApp",
        descriptionBn = "তোমার নিজের WhatsApp — তুমি বললেই মেসেজ বা ভয়েস নোট পাঠাবে, কেউ মেসেজ দিলে জানাবে। Pairing code দিয়ে connect, QR লাগে না।",
        version = 1,
        tools = listOf(
            PluginTool(
                name = "whatsapp_send_message",
                descriptionBn = "WhatsApp-এ মেসেজ পাঠানো — শুধু ব্যবহারকারী নিজে পাঠাতে বললেই। to = ফোন নম্বর (দেশের কোডসহ), text = মেসেজ",
                parameters = listOf("to", "text")
            ),
            PluginTool(
                name = "whatsapp_send_voice_note",
                descriptionBn = "WhatsApp-এ ভয়েস নোট পাঠানো — শুধু ব্যবহারকারী নিজে পাঠাতে বললেই। to = ফোন নম্বর (দেশের কোডসহ), text = যা বলতে হবে",
                parameters = listOf("to", "text")
            ),
            PluginTool(
                name = "whatsapp_check_messages",
                descriptionBn = "WhatsApp-এ নতুন মেসেজ এসেছে কিনা দেখা"
            ),
            PluginTool(
                name = "whatsapp_chat_list",
                descriptionBn = "WhatsApp চ্যাট/মেসেজের লিস্টে সবার উপরে কার নাম আছে দেখা"
            ),
            PluginTool(
                name = "whatsapp_contact_list",
                descriptionBn = "Linked WhatsApp contact list দেখা — শুধু server-এ থাকা নাম/নম্বর"
            ),
            PluginTool(
                name = "whatsapp_search_contacts",
                descriptionBn = "WhatsApp contact directory-তে নাম খুঁজে দেখা; parameters = name",
                parameters = listOf("name")
            ),
            PluginTool(
                name = "whatsapp_new_chat_list",
                descriptionBn = "WhatsApp new-chat candidates list দেখা — শুধু linked directory থেকে"
            ),
            PluginTool(
                name = "whatsapp_find_chat",
                descriptionBn = "WhatsApp chat list/contact-এ নাম বা নম্বর (আংশিক হলেও) খুঁজে দেখা; parameters = query",
                parameters = listOf("query")
            ),
            PluginTool(
                name = "whatsapp_read_chat",
                descriptionBn = "WhatsApp-এর existing chat খুলে ভিতরের পুরনো মেসেজ/voice পড়া; parameters = name, number",
                parameters = listOf("name", "number")
            ),
            PluginTool(
                name = "whatsapp_number_name",
                descriptionBn = "নম্বর দিয়ে WhatsApp-এ কি নাম লেখা আছে দেখা (শুধু পড়া, পাঠানো নয়); parameters = number",
                parameters = listOf("number")
            ),
            PluginTool(
                name = "whatsapp_call_list",
                descriptionBn = "WhatsApp call metadata list দেখা — শুধু Baileys call events থেকে"
            )
        ),
        permissionsBn = listOf(
            "মেসেজ পাঠানো (তুমি বললেই)", "ভয়েস নোট পাঠানো (তুমি বললেই)", "নতুন মেসেজ জানানো",
            "contact/chat/new-chat/call lists দেখা"
        ),
        secretsNeededBn = listOf("Pairing code (WhatsApp Linked Devices-এ বসাতে হবে)", "Cartesia key (শুধু ভয়েস নোটের জন্য, API Keys-এ)"),
        status = PluginStatus.NOT_CONNECTED,
        statusReasonBn = "এখনো সংযুক্ত নয় — Connect চেপে pairing code WhatsApp-এ বসালে তবেই কাজ করবে।"
    )

    /** Every plugin Jarves knows, built-in first. */
    fun allPlugins(): List<PluginManifest> =
        listOf(builtInManifest, whatsappManifest, facebookManifest, messengerManifest, shopifyManifest)

    fun pluginById(id: String): PluginManifest? = allPlugins().find { it.id == id }

    /**
     * The tools Gemini Live may be told about.
     *
     * @param enabledIds plugin ids the user switched on in the Plugins screen.
     * @param connectedIds plugin ids that are CONNECTED right now (a token was
     *   supplied and a test call succeeded). The manifest status is only the
     *   initial state, so it is NOT checked here — except BLOCKED: a blocked
     *   plugin can never be connected in this version.
     *
     * Built-in tools are always included. A new plugin contributes its tools
     * only when it is BOTH enabled and connected. Disabled, not-connected and
     * blocked plugins contribute nothing — including Shopify, even in demo mode.
     */
    fun enabledTools(enabledIds: Set<String>, connectedIds: Set<String>): List<PluginTool> {
        val tools = builtInTools.toMutableList()
        for (manifest in listOf(whatsappManifest, facebookManifest, messengerManifest, shopifyManifest)) {
            if (manifest.id in enabledIds && manifest.id in connectedIds &&
                manifest.status != PluginStatus.BLOCKED
            ) {
                tools += manifest.tools
            }
        }
        return tools
    }

    /** True when every tool name in [tools] belongs to an enabled plugin. */
    fun toolsAreFromEnabledPlugins(
        tools: List<PluginTool>,
        enabledIds: Set<String>
    ): Boolean {
        val allowed = enabledTools(enabledIds, enabledIds).map { it.name }.toSet()
        return tools.all { it.name in allowed }
    }

    /** One clearly-labelled sample order. The label is part of the data, not the UI. */
    data class DemoOrder(
        val label: String,
        val orderId: String,
        val productBn: String,
        val priceText: String,
        val statusBn: String
    )

    /**
     * Shopify demo data — sample orders only. Every order carries [DEMO_LABEL],
     * so sample data can never be mistaken for a real order, and a demo order
     * can never become a real one.
     */
    fun shopifyDemoOrders(): List<DemoOrder> = listOf(
        DemoOrder(
            label = DEMO_LABEL,
            orderId = "ডেমো-১০০১",
            productBn = "সিঁদুর-লাল সিল্ক শাড়ি (নমুনা)",
            priceText = "দাম: ঠিক হয়নি",
            statusBn = "অবস্থা: নমুনা — আসল অর্ডার নয়"
        ),
        DemoOrder(
            label = DEMO_LABEL,
            orderId = "ডেমো-১০০২",
            productBn = "নেভি ব্লু শাড়ি (নমুনা)",
            priceText = "দাম: ঠিক হয়নি",
            statusBn = "অবস্থা: নমুনা — আসল অর্ডার নয়"
        )
    )

    /** True only when the text carries the demo label — a demo must say so. */
    fun carriesDemoLabel(text: String): Boolean = text.contains(DEMO_LABEL)
}
