package com.sojibhuiya.jarves.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.2.40 — Plugin system tests. No network, no phone, pure logic only. */
class PluginRegistryTest {

    @Test
    fun `all five plugins are known`() {
        val ids = PluginRegistry.allPlugins().map { it.id }
        assertEquals(
            listOf("builtin", "whatsapp", "facebook", "messenger", "shopify"),
            ids
        )
    }

    @Test
    fun `every manifest is valid`() {
        for (manifest in PluginRegistry.allPlugins()) {
            assertTrue("manifest ${manifest.id} must be valid", isValidManifest(manifest))
        }
    }

    @Test
    fun `no new plugin is connected by default`() {
        assertEquals(PluginStatus.NOT_CONNECTED, PluginRegistry.whatsappManifest.status)
        assertEquals(PluginStatus.NOT_CONNECTED, PluginRegistry.facebookManifest.status)
        assertEquals(PluginStatus.NOT_CONNECTED, PluginRegistry.messengerManifest.status)
        assertEquals(PluginStatus.BLOCKED, PluginRegistry.shopifyManifest.status)
    }

    @Test
    fun `disabled plugins offer no tools`() {
        val tools = PluginRegistry.enabledTools(enabledIds = emptySet(), connectedIds = emptySet())
        assertEquals(PluginRegistry.builtInTools.map { it.name }, tools.map { it.name })
    }

    @Test
    fun `enabled but not connected plugins offer no tools`() {
        // Facebook is enabled by the user, but no Page token exists yet.
        val tools = PluginRegistry.enabledTools(
            enabledIds = setOf("facebook", "messenger", "shopify"),
            connectedIds = emptySet()
        )
        assertEquals(PluginRegistry.builtInTools.map { it.name }, tools.map { it.name })
    }

    @Test
    fun `connected and enabled plugins offer their tools`() {
        val tools = PluginRegistry.enabledTools(
            enabledIds = setOf("facebook"),
            connectedIds = setOf("facebook")
        )
        // Built-in tools stay, and Facebook tools join them — but only because
        // this test pretends the manifest is CONNECTED; see the next test.
        assertTrue(tools.map { it.name }.contains("facebook_read_posts"))
    }

    @Test
    fun `blocked shopify never offers tools even when enabled`() {
        val tools = PluginRegistry.enabledTools(
            enabledIds = setOf("shopify"),
            connectedIds = setOf("shopify")
        )
        assertFalse(tools.map { it.name }.contains("shopify_read_orders"))
    }

    @Test
    fun `shopify demo orders always carry the demo label`() {
        val orders = PluginRegistry.shopifyDemoOrders()
        assertTrue(orders.isNotEmpty())
        for (order in orders) {
            assertEquals(PluginRegistry.DEMO_LABEL, order.label)
            assertTrue(PluginRegistry.carriesDemoLabel(order.label))
            assertTrue(order.statusBn.contains("আসল অর্ডার নয়"))
        }
    }

    @Test
    fun `manifest json parses and bad json is rejected`() {
        val json = """{"id":"facebook","nameBn":"Facebook Page","descriptionBn":"পেজ","version":1,"tools":[{"name":"facebook_read_posts","descriptionBn":"পোস্ট পড়া"}],"permissionsBn":[],"secretsNeededBn":[],"status":"NOT_CONNECTED","statusReasonBn":"এখনো সংযুক্ত নয়"}"""
        val manifest = parseManifestJson(json)
        assertNotNull(manifest)
        assertEquals("facebook", manifest?.id)
        assertNull(parseManifestJson("{\"id\":\"\",\"nameBn\":\"\",\"version\":1,\"tools\":[]}"))
        assertNull(parseManifestJson("not json at all"))
        assertNull(parseManifestJson("{\"id\":\"x\",\"nameBn\":\"X\",\"version\":1,\"tools\":[],\"status\":\"WRONG\"}"))
    }

    @Test
    fun `facebook runner is honest when not connected`() {
        val state = PluginRunners.PluginState(enabledIds = setOf("facebook"))
        val answer = PluginRunners.runPluginTool("facebook_read_posts", state)
        assertTrue(answer.contains("এখনো সংযুক্ত নয়"))
        assertTrue(answer.contains("Page token"))
    }

    @Test
    fun `disabled plugin runner refuses to run`() {
        val answer = PluginRunners.runPluginTool(
            "messenger_reply",
            PluginRunners.PluginState(enabledIds = emptySet())
        )
        assertTrue(answer.contains("বন্ধ আছে"))
    }

    @Test
    fun `shopify runner never shows real orders`() {
        val noDemo = PluginRunners.runPluginTool(
            "shopify_read_orders",
            PluginRunners.PluginState(enabledIds = setOf("shopify"))
        )
        assertTrue(noDemo.contains("বন্ধ আছে"))
        assertFalse(noDemo.contains("ডেমো-১০০১"))
        val demo = PluginRunners.runPluginTool(
            "shopify_read_orders",
            PluginRunners.PluginState(enabledIds = setOf("shopify"), shopifyDemoWanted = true)
        )
        assertTrue(demo.contains(PluginRegistry.DEMO_LABEL))
        assertTrue(demo.contains("আসল নয়"))
    }

    @Test
    fun `unknown tool names are refused`() {
        val answer = PluginRunners.runPluginTool(
            "telegram_send_message",
            PluginRunners.PluginState(enabledIds = setOf("telegram"))
        )
        assertTrue(answer.contains("চিনি না"))
    }

    @Test
    fun `whatsapp tools only when enabled and connected`() {
        val off = PluginRegistry.enabledTools(setOf("whatsapp"), emptySet())
        assertFalse(off.map { it.name }.contains("whatsapp_send_message"))
        val on = PluginRegistry.enabledTools(setOf("whatsapp"), setOf("whatsapp"))
        assertTrue(on.map { it.name }.contains("whatsapp_send_message"))
        assertTrue(on.map { it.name }.contains("whatsapp_send_voice_note"))
        val answer = PluginRunners.runPluginTool(
            "whatsapp_send_message",
            PluginRunners.PluginState(enabledIds = setOf("whatsapp"))
        )
        assertTrue(answer.contains("সংযুক্ত নয়"))
    }

    @Test
    fun `saree seller skill parses and its blanks stay blank`() {
        val skill = SkillRegistry.sareeSellerSkill
        assertEquals("saree-seller", skill.id)
        assertTrue(skill.descriptionBn.contains("শাড়ি"))
        // The blanks are still blanks: no price and no page name invented.
        assertTrue(skill.instructions.contains("[পেজের নাম]"))
        assertTrue(skill.instructions.contains("___ টাকা"))
        assertFalse(skill.instructions.contains("সিঁদুর-লাল সিল্ক: ৫০০ টাকা"))
    }

    @Test
    fun `skill instruction section is empty when no skill is enabled`() {
        assertEquals("", SkillRegistry.skillInstructionSection(emptySet()))
        val section = SkillRegistry.skillInstructionSection(setOf("saree-seller"))
        assertTrue(section.contains("শাড়ি বিক্রেতা"))
        assertTrue(section.contains("জানি না"))
    }

    @Test
    fun `github skill md parsing rejects missing name or description`() {
        assertNull(SkillRegistry.parseSkillMd("no frontmatter here", "github"))
        assertNull(
            SkillRegistry.parseSkillMd(
                "---\nname: x\n---\nDo things.",
                "github"
            )
        )
        val skill = SkillRegistry.parseSkillMd(
            "---\nname: my-skill\ndescription: Does X. Use when Y.\n---\nStep one. Step two.",
            "https://github.com/example/skills"
        )
        assertNotNull(skill)
        assertEquals("my-skill", skill?.id)
        assertTrue(skill?.instructions?.contains("Step one") == true)
    }

    @Test
    fun `github skill md path prefers claude layout`() {
        assertEquals(
            ".claude/skills/code-review/SKILL.md",
            SkillRegistry.findSkillMdPath(
                listOf("README.md", "skills/other/SKILL.md", ".claude/skills/code-review/SKILL.md")
            )
        )
        assertNull(SkillRegistry.findSkillMdPath(listOf("README.md", "src/Main.kt")))
    }
}
