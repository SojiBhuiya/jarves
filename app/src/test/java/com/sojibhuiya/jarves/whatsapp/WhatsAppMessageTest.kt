package com.sojibhuiya.jarves.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppMessageTest {

    @Test
    fun `filler is removed without removing the dictated greeting`() {
        assertEquals("হাই", WhatsAppMessageText.cleanDictated("সেখানে একটা হাই মেসেজ"))
        assertEquals("হাই", WhatsAppMessageText.cleanDictated("একটা হাই মেসেজ"))
        assertEquals("", WhatsAppMessageText.cleanDictated("সেখানে একটা"))
    }

    @Test
    fun `written message is composed on Sojeeb behalf`() {
        val composed = WhatsAppMessageText.compose("হাই")
        assertTrue(composed.startsWith("আমি মায়া বলছি, সজীবের তরফ থেকে"))
        assertTrue(composed.endsWith(": হাই"))
        assertFalse(composed.contains("AI"))
    }

    @Test
    fun `voice note uses the same composed transcript`() {
        assertEquals(
            WhatsAppMessageText.compose("হাই"),
            WhatsAppMessageText.composeVoiceNote("একটা ভয়েস নোট, বলো হাই")
        )
    }

    @Test
    fun `assistant aliases are rejected as recipients`() {
        assertTrue(WhatsAppMessageText.isAssistantRecipient("Maya"))
        assertTrue(WhatsAppMessageText.isAssistantRecipient("মায়া"))
        assertFalse(WhatsAppMessageText.isAssistantRecipient("তামিম ভাই"))
    }
}
