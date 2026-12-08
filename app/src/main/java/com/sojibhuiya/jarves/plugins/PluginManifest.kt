package com.sojibhuiya.jarves.plugins

import com.sojibhuiya.jarves.apiproviders.MiniJson

/**
 * 0.2.40 — Plugin system, foundation.
 *
 * A plugin is a real account connection (Facebook Page, Messenger, Shopify).
 * Its manifest is its identity card: what it can do, what permission it needs,
 * what secret it needs, and — most importantly — whether it is actually
 * connected. A plugin must NEVER be shown as connected when it is not.
 *
 * User-facing text is Bengali; tool names stay in English because those are
 * the names Gemini Live calls.
 */
enum class PluginStatus {
    /** Installed, but no account/token has been supplied yet. */
    NOT_CONNECTED,

    /** A real account/token was supplied and one small test call succeeded. */
    CONNECTED,

    /** Cannot connect yet — a blocker is in the way (no store, no card, ...). */
    BLOCKED
}

/** One tool a plugin offers to Gemini Live. */
data class PluginTool(
    /** The exact name the model calls, e.g. `facebook_read_posts`. */
    val name: String,
    /** What it does, in Bengali, for the user. */
    val descriptionBn: String,
    /** Argument names the model must supply, e.g. `page_id`. */
    val parameters: List<String> = emptyList()
)

/** The identity card of one plugin. */
data class PluginManifest(
    /** Stable id, lowercase, never changes: `facebook`, `messenger`, `shopify`. */
    val id: String,
    /** Name shown to the user, in Bengali. */
    val nameBn: String,
    /** One Bengali line: what it does and what it needs. */
    val descriptionBn: String,
    val version: Int,
    val tools: List<PluginTool>,
    /** Permissions, in Bengali — only what it really needs. */
    val permissionsBn: List<String>,
    /** Secrets it needs, in Bengali — e.g. "Page access token". */
    val secretsNeededBn: List<String>,
    val status: PluginStatus,
    /** Why this status, in Bengali — shown on the plugin card. */
    val statusReasonBn: String,
    /** True only for Shopify demo mode: sample data, never real orders. */
    val demoMode: Boolean = false
)

/**
 * A manifest is usable only when it has a stable id, a Bengali name and at
 * least one tool. Anything else is rejected — a broken manifest must never
 * silently install a plugin that does nothing.
 */
fun isValidManifest(manifest: PluginManifest): Boolean =
    manifest.id.isNotBlank() &&
        manifest.id == manifest.id.lowercase() &&
        manifest.nameBn.isNotBlank() &&
        manifest.tools.isNotEmpty() &&
        manifest.tools.all { it.name.isNotBlank() }

/**
 * Parses a manifest from JSON (the format stored on the phone). Returns null
 * when anything is missing or wrong — the caller must show "manifest ভুল" and
 * must not install the plugin.
 */
fun parseManifestJson(json: String): PluginManifest? {
    val root = runCatching { MiniJson.parse(json) }.getOrNull() as? Map<*, *> ?: return null
    val id = (root["id"] as? String)?.trim().orEmpty()
    val nameBn = (root["nameBn"] as? String)?.trim().orEmpty()
    val descriptionBn = (root["descriptionBn"] as? String)?.trim().orEmpty()
    val version = when (val raw = root["version"]) {
        is Number -> raw.toInt()
        is String -> raw.toIntOrNull() ?: return null
        else -> return null
    }
    val toolsRaw = root["tools"] as? List<*> ?: return null
    val tools = toolsRaw.mapNotNull { entry ->
        val tool = entry as? Map<*, *> ?: return@mapNotNull null
        val toolName = (tool["name"] as? String)?.trim().orEmpty()
        val toolDescription = (tool["descriptionBn"] as? String)?.trim().orEmpty()
        if (toolName.isEmpty() || toolDescription.isEmpty()) return@mapNotNull null
        PluginTool(name = toolName, descriptionBn = toolDescription)
    }
    val permissionsBn = (root["permissionsBn"] as? List<*>)
        ?.mapNotNull { it as? String } ?: emptyList()
    val secretsNeededBn = (root["secretsNeededBn"] as? List<*>)
        ?.mapNotNull { it as? String } ?: emptyList()
    val status = when ((root["status"] as? String)?.trim()) {
        "CONNECTED" -> PluginStatus.CONNECTED
        "BLOCKED" -> PluginStatus.BLOCKED
        "NOT_CONNECTED" -> PluginStatus.NOT_CONNECTED
        else -> return null
    }
    val statusReasonBn = (root["statusReasonBn"] as? String)?.trim().orEmpty()
    val manifest = PluginManifest(
        id = id,
        nameBn = nameBn,
        descriptionBn = descriptionBn,
        version = version,
        tools = tools,
        permissionsBn = permissionsBn,
        secretsNeededBn = secretsNeededBn,
        status = status,
        statusReasonBn = statusReasonBn,
        demoMode = root["demoMode"] == true
    )
    return if (isValidManifest(manifest)) manifest else null
}
