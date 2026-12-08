package com.sojibhuiya.jarves.intelligence

import com.sojibhuiya.jarves.apiproviders.MiniJson
import com.sojibhuiya.jarves.plugins.PluginRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * 0.2.40 — Wiring tests: the Plugins screen and the live session are actually
 * connected. A plugin tool is declared in the setup ONLY when it is passed
 * in as an enabled+connected tool; with no plugin tools the setup is exactly
 * the 0.2.39 one. No network, no phone, pure logic only.
 */
class PluginWiringTest {

    private val snapshot = TimeContext.snapshot(Instant.parse("2026-11-09T10:15:00Z"), ZoneId.of("Europe/Paris"))

    private fun declarationNames(setupJson: String): List<String> {
        val setup = (MiniJson.parse(setupJson) as Map<*, *>)["setup"] as Map<*, *>
        val tools = setup["tools"] as List<*>
        val tool = tools.single() as Map<*, *>
        return ((tool["functionDeclarations"] as List<*>).map { (it as Map<*, *>)["name"] as String })
    }

    @Test
    fun `no plugin tools means the 0-2-39 setup is unchanged`() {
        val json = LiveSessionConfig.setupJson(
            model = "gemini-3.8-live",
            voiceName = "Aoede",
            systemInstruction = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.FUNCTION_NON_BLOCKING),
            searchTool = LiveSearchTool.FUNCTION_NON_BLOCKING
        )
        assertEquals(
            listOf(
                LiveSessionConfig.FUNCTION_SEARCH_WEB,
                LiveSessionConfig.FUNCTION_SEARCH_VIDEOS,
                LiveSessionConfig.FUNCTION_PLAY_VIDEO,
                LiveSessionConfig.FUNCTION_CONTROL_PLAYBACK,
                LiveSessionConfig.FUNCTION_BROWSE
            ),
            declarationNames(json)
        )
    }

    @Test
    fun `a connected plugin tool is declared alongside the built-ins`() {
        val pluginTools = PluginRegistry.facebookManifest.tools
        val json = LiveSessionConfig.setupJson(
            model = "gemini-3.8-live",
            voiceName = "Aoede",
            systemInstruction = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.FUNCTION_NON_BLOCKING),
            searchTool = LiveSearchTool.FUNCTION_NON_BLOCKING,
            enabledPluginTools = pluginTools
        )
        val names = declarationNames(json)
        assertTrue("facebook_read_posts must be declared", names.contains("facebook_read_posts"))
        assertTrue("facebook_publish_post must be declared", names.contains("facebook_publish_post"))
        assertTrue("search_web must stay declared", names.contains(LiveSessionConfig.FUNCTION_SEARCH_WEB))
        assertFalse("googleSearch must never be declared", json.contains("googleSearch"))
    }

    @Test
    fun `voice-only mode with a plugin tool declares only the plugin functions`() {
        val pluginTools = PluginRegistry.messengerManifest.tools
        val json = LiveSessionConfig.setupJson(
            model = "gemini-3.8-live",
            voiceName = "Aoede",
            systemInstruction = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.NONE),
            searchTool = LiveSearchTool.NONE,
            enabledPluginTools = pluginTools
        )
        assertEquals(
            listOf("messenger_read_messages", "messenger_reply"),
            declarationNames(json)
        )
    }

    @Test
    fun `extra instruction is appended only when given`() {
        val plain = LiveSessionConfig.systemInstruction("Jarves", snapshot, LiveSearchTool.NONE)
        assertFalse(plain.contains("PLUGINS:"))
        val withPlugins = LiveSessionConfig.systemInstruction(
            "Jarves", snapshot, LiveSearchTool.NONE,
            extraInstruction = LiveSessionConfig.pluginInstructionSection(listOf("Messenger"))
        )
        assertTrue(withPlugins.contains("PLUGINS:"))
        assertTrue(withPlugins.contains("Messenger"))
    }

    @Test
    fun `a blocked plugin never reaches the setup through enabledTools`() {
        // Shopify is enabled by the user but BLOCKED and not connected:
        // enabledTools gives back only the built-ins, so after filtering
        // them out (as MainActivity does) nothing is declared.
        val tools = PluginRegistry.enabledTools(
            enabledIds = setOf("shopify"),
            connectedIds = emptySet()
        ).filter { it.name !in PluginRegistry.builtInTools.map { t -> t.name } }
        assertTrue("blocked Shopify must contribute no tools", tools.isEmpty())
    }
}
