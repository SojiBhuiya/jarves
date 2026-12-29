package com.sojibhuiya.jarves.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandTest {

    @Test
    fun `direct open commands cover chat settings plugins and skills`() {
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.CHAT_BOX),
            VoiceCommandParser.parse("Chat box open করো")
        )
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.SETTINGS),
            VoiceCommandParser.parse("Settings open করো")
        )
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.SETTINGS),
            VoiceCommandParser.parse("Settings খোলো")
        )
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.PLUGINS),
            VoiceCommandParser.parse("plugin open করো")
        )
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.SKILLS),
            VoiceCommandParser.parse("skill open করো")
        )
    }

    @Test
    fun `open and close synonyms work in Banglish and Bengali`() {
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.PLUGINS),
            VoiceCommandParser.parse("plugin kholo")
        )
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.PLUGINS),
            VoiceCommandParser.parse("plugin চালু করো")
        )
        assertEquals(
            VoiceCommand.CloseDestination(VoiceDestination.PLUGINS),
            VoiceCommandParser.parse("plugin বন্ধ করো")
        )
        assertEquals(
            VoiceCommand.CloseDestination(VoiceDestination.SETTINGS),
            VoiceCommandParser.parse("settings close করো")
        )
    }

    @Test
    fun `plugin and skill switches retain their registry ids`() {
        assertEquals(
            VoiceCommand.SetPluginEnabled("whatsapp", true),
            VoiceCommandParser.parse("WhatsApp plugin চালু করো")
        )
        assertEquals(
            VoiceCommand.SetPluginEnabled("whatsapp", false),
            VoiceCommandParser.parse("WhatsApp plugin বন্ধ করো")
        )
        assertEquals(
            VoiceCommand.SetSkillEnabled("saree-seller", true),
            VoiceCommandParser.parse("শাড়ি বিক্রেতা skill চালু করো")
        )
    }

    @Test
    fun `update check install and version are distinct`() {
        assertEquals(VoiceCommand.CheckUpdate, VoiceCommandParser.parse("update আসছে কিনা দেখো"))
        assertEquals(VoiceCommand.InstallUpdate, VoiceCommandParser.parse("update দাও"))
        assertEquals(VoiceCommand.CheckVersion, VoiceCommandParser.parse("version check"))
    }

    @Test
    fun `api key edit and delete never become voice actions`() {
        assertEquals(
            VoiceCommand.ForbiddenApiKeyAction,
            VoiceCommandParser.parse("API key edit করো")
        )
        assertEquals(
            VoiceCommand.ForbiddenApiKeyAction,
            VoiceCommandParser.parse("API key delete করো")
        )
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.API_KEYS),
            VoiceCommandParser.parse("API key open করো")
        )
    }

    @Test
    fun `attached bengali and banglish particles are accepted`() {
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.SETTINGS),
            VoiceCommandParser.parse("সেটিংসকে খোলো")
        )
        assertEquals(
            VoiceCommand.OpenDestination(VoiceDestination.SETTINGS),
            VoiceCommandParser.parse("settingske kholo")
        )
        assertEquals(
            VoiceCommand.SetPluginEnabled("whatsapp", false),
            VoiceCommandParser.parse("WhatsAppকে plugin বন্ধ করো")
        )
    }

    @Test
    fun `banglish negation does not trigger an action`() {
        assertNull(VoiceCommandParser.parse("settings kholo na"))
        assertNull(VoiceCommandParser.parse("plugin bandho koro na"))
    }

    @Test
    fun `ordinary conversation is left alone`() {
        assertNull(VoiceCommandParser.parse("আজকে ভাত কয়টায় দিবে?"))
        assertNull(VoiceCommandParser.parse("WhatsApp টা ভালো অ্যাপ"))
        assertNull(VoiceCommandParser.parse("WhatsApp চালু করো"))
    }
}
