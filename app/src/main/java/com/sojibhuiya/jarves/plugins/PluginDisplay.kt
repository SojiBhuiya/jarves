package com.sojibhuiya.jarves.plugins

import androidx.annotation.DrawableRes
import com.sojibhuiya.jarves.R

/**
 * 0.2.41 — English display text for the Plugins screen.
 *
 * The Plugins screen is in English (the user asked for it, 2026-12-08).
 * The list shows one short line per plugin; the full overview lives in
 * the detail view, reached by tapping a card.
 *
 * This file is pure data — no Compose, no network — so it is covered by
 * unit tests. It does NOT change any behaviour: the manifests, the
 * registry and the runners are untouched, and a disabled, not-connected
 * or blocked plugin still offers no tools.
 *
 * The Saree Seller skill still talks to customers in Bengali — that is
 * the skill's own wording, not this screen, and it is unchanged.
 */
data class PluginDisplay(
    /** English name on the card, e.g. "Facebook Page". */
    val name: String,
    /** ONE short English line on the list card. */
    val tagline: String,
    /** Full English overview, shown only in the detail view. */
    val overview: String,
    /** Permissions, in English, shown only in the detail view. */
    val permissions: List<String>,
    /** Secrets it needs, in English, shown only in the detail view. */
    val needs: List<String>,
    /** Short status label for the chip, e.g. "Not connected". */
    val statusLabel: String,
    /** Why this status, in English, shown only in the detail view. */
    val statusReason: String,
    /** Extra note, e.g. the Shopify demo warning. Null when there is none. */
    val demoNote: String? = null
)

/** English status label for the chip on the list card. */
fun statusLabel(status: PluginStatus): String = when (status) {
    PluginStatus.CONNECTED -> "Connected"
    PluginStatus.NOT_CONNECTED -> "Not connected"
    PluginStatus.BLOCKED -> "Blocked"
}

/** English display text for one plugin. Unknown ids fall back to the id. */
fun pluginDisplay(manifest: PluginManifest): PluginDisplay {
    val label = statusLabel(manifest.status)
    return when (manifest.id) {
        PluginRegistry.ID_BUILT_IN -> PluginDisplay(
            name = "Jarves Tools",
            tagline = "Search, YouTube and browser.",
            overview = "Jarves built-in tools: search the web, find and play " +
                "YouTube videos, and browse in the app. No account needed.",
            permissions = emptyList(),
            needs = emptyList(),
            statusLabel = label,
            statusReason = "Built into the app. No account needed."
        )
        PluginRegistry.ID_WHATSAPP -> PluginDisplay(
            name = "WhatsApp",
            tagline = "Messages and voice notes, on your say.",
            overview = "Your own WhatsApp, linked with an 8-digit pairing code " +
                "(no QR scan). Maya sends a message or voice note only when you " +
                "tell her to, tells you when someone messages you, and sends a " +
                "reply only in your words. Voice notes use the Cartesia voice " +
                "from API Keys. This is a linked device, not the official " +
                "business API — occasional directed messages keep account risk low, not zero.",
            permissions = listOf("Send messages (only when you say)", "Send voice notes (only when you say)", "Tell you about new messages"),
            needs = listOf("Pairing code in WhatsApp Linked Devices", "Cartesia key in API Keys (voice notes only)"),
            statusLabel = label,
            statusReason = "Not connected yet — tap Connect and enter the pairing code in WhatsApp."
        )
        PluginRegistry.ID_FACEBOOK -> PluginDisplay(
            name = "Facebook Page",
            tagline = "Read and publish Page posts.",
            overview = "Read posts and comments from your Facebook Page, " +
                "and publish posts. Needs a Facebook Page and a Page access token.",
            permissions = listOf("Read Page posts", "Publish posts", "Read comments"),
            needs = listOf("Facebook Page", "Page access token"),
            statusLabel = label,
            statusReason = "No Page or token added yet."
        )
        PluginRegistry.ID_MESSENGER -> PluginDisplay(
            name = "Messenger",
            tagline = "Read and reply to Page messages.",
            overview = "Read messages on your Page and reply. Replies within " +
                "24 hours are free and need no card. After 24 hours, a Utility " +
                "Template is needed. Offers are never sent automatically.",
            permissions = listOf("Read Page messages", "Reply to messages"),
            needs = listOf("Facebook Page", "Page access token"),
            statusLabel = label,
            statusReason = "No Page or token added yet."
        )
        PluginRegistry.ID_SHOPIFY -> PluginDisplay(
            name = "Shopify",
            tagline = "Orders, products and stock.",
            overview = "See orders, products and stock, and update order " +
                "status. Needs a Shopify store, access token, paid plan and a card.",
            permissions = listOf("Read orders", "Read products and stock", "Update order status"),
            needs = listOf("Shopify store URL", "Access token", "Paid Shopify plan", "Card"),
            statusLabel = label,
            statusReason = "No store yet, no card yet.",
            demoNote = "Demo — not a real order. Sample orders only."
        )
        else -> PluginDisplay(
            name = manifest.id,
            tagline = "Plugin",
            overview = "Plugin.",
            permissions = emptyList(),
            needs = emptyList(),
            statusLabel = label,
            statusReason = "Not connected yet."
        )
    }
}

/**
 * 0.2.42 — brand icon for one plugin: its own logo, not a generic shape.
 * Facebook shows the Facebook logo, Messenger the Messenger logo, Shopify
 * the Shopify logo. Jarves Tools shows the app's own logo.
 */
@DrawableRes
fun iconResForPlugin(id: String): Int = when (id) {
    PluginRegistry.ID_BUILT_IN -> R.drawable.ic_jarves_logo
    PluginRegistry.ID_WHATSAPP -> R.drawable.ic_whatsapp
    PluginRegistry.ID_FACEBOOK -> R.drawable.ic_facebook
    PluginRegistry.ID_MESSENGER -> R.drawable.ic_messenger
    PluginRegistry.ID_SHOPIFY -> R.drawable.ic_shopify
    else -> R.drawable.ic_jarves_logo
}

/** 0.2.42 — icon for one skill: its own mark. */
@DrawableRes
fun iconResForSkill(id: String): Int = when (id) {
    "saree-seller" -> R.drawable.ic_saree_seller
    else -> R.drawable.ic_jarves_logo
}

/** English display text for one skill, for the Plugins screen. */
data class SkillDisplay(
    val name: String,
    val tagline: String,
    val overview: String
)

/**
 * English display text for one skill. The skill itself still talks to
 * customers in Bengali — this is only how the skill is shown on screen.
 */
fun skillDisplay(skill: SkillDefinition): SkillDisplay = when (skill.id) {
    "saree-seller" -> SkillDisplay(
        name = "Saree Seller",
        tagline = "Helps sell sarees in Bengali.",
        overview = "Instructions for talking to saree customers in Bengali — " +
            "prices, cash on delivery and order taking. No account needed. " +
            "It never invents a price or stock."
    )
    else -> SkillDisplay(
        name = skill.id,
        tagline = "Skill",
        overview = "Instructions Jarves follows."
    )
}
