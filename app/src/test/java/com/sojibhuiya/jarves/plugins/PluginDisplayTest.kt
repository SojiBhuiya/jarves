package com.sojibhuiya.jarves.plugins

import com.sojibhuiya.jarves.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.2.41 — the Plugins screen is English: short cards, detail on tap. */
class PluginDisplayTest {

    private fun hasNoBengali(text: String): Boolean =
        text.none { it.code in 0x0980..0x09FF }

    @Test
    fun `every plugin card is English and short`() {
        for (manifest in PluginRegistry.allPlugins()) {
            val display = pluginDisplay(manifest)
            assertTrue("name of ${manifest.id} must be English", hasNoBengali(display.name))
            assertTrue("tagline of ${manifest.id} must be English", hasNoBengali(display.tagline))
            assertTrue("tagline of ${manifest.id} must be one short line", display.tagline.length <= 40)
            assertTrue("overview of ${manifest.id} must be English", hasNoBengali(display.overview))
            assertTrue("status of ${manifest.id} must be English", hasNoBengali(display.statusLabel))
            assertTrue("reason of ${manifest.id} must be English", hasNoBengali(display.statusReason))
            for (line in display.permissions + display.needs) {
                assertTrue("detail line of ${manifest.id} must be English", hasNoBengali(line))
            }
        }
    }

    @Test
    fun `status chips are English`() {
        assertEquals("Connected", statusLabel(PluginStatus.CONNECTED))
        assertEquals("Not connected", statusLabel(PluginStatus.NOT_CONNECTED))
        assertEquals("Blocked", statusLabel(PluginStatus.BLOCKED))
    }

    @Test
    fun `statuses are unchanged by the redesign`() {
        assertEquals("Not connected", pluginDisplay(PluginRegistry.facebookManifest).statusLabel)
        assertEquals("Not connected", pluginDisplay(PluginRegistry.messengerManifest).statusLabel)
        assertEquals("Blocked", pluginDisplay(PluginRegistry.shopifyManifest).statusLabel)
        assertEquals("Connected", pluginDisplay(PluginRegistry.builtInManifest).statusLabel)
    }

    @Test
    fun `shopify demo note stays English and says it is not a real order`() {
        val display = pluginDisplay(PluginRegistry.shopifyManifest)
        assertTrue(display.demoNote != null)
        assertTrue(display.demoNote!!.contains("Demo"))
        assertTrue(display.demoNote!!.contains("not a real order"))
        assertTrue(hasNoBengali(display.demoNote!!))
    }

    @Test
    fun `messenger detail says replies are free and need no card`() {
        val display = pluginDisplay(PluginRegistry.messengerManifest)
        assertTrue(display.overview.contains("free"))
        assertTrue(display.overview.contains("no card"))
    }

    @Test
    fun `each plugin has its own brand icon`() {
        val icons = PluginRegistry.allPlugins().associate { it.id to iconResForPlugin(it.id) }
        assertEquals(R.drawable.ic_jarves_logo, icons[PluginRegistry.ID_BUILT_IN])
        assertEquals(R.drawable.ic_whatsapp, icons[PluginRegistry.ID_WHATSAPP])
        assertEquals(R.drawable.ic_facebook, icons[PluginRegistry.ID_FACEBOOK])
        assertEquals(R.drawable.ic_messenger, icons[PluginRegistry.ID_MESSENGER])
        assertEquals(R.drawable.ic_shopify, icons[PluginRegistry.ID_SHOPIFY])
        assertEquals("no two plugins may share an icon", 5, icons.values.toSet().size)
    }

    @Test
    fun `saree seller skill has its own shop icon`() {
        assertEquals(R.drawable.ic_saree_seller, iconResForSkill("saree-seller"))
    }

    @Test
    fun `saree seller skill is shown in English but still talks Bengali`() {
        val skill = SkillRegistry.allSkills().first { it.id == "saree-seller" }
        val display = skillDisplay(skill)
        assertEquals("Saree Seller", display.name)
        assertTrue(hasNoBengali(display.name))
        assertTrue(hasNoBengali(display.tagline))
        assertTrue(display.overview.contains("Bengali"))
        // The skill itself is unchanged: its instructions stay Bengali.
        assertTrue(skill.instructions.contains("শাড়ি"))
        assertFalse(display.overview.contains("___"))
    }
}
