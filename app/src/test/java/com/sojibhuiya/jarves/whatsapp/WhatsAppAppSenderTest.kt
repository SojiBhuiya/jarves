package com.sojibhuiya.jarves.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppAppSenderTest {

    @Test
    fun `bd local number becomes international for wa me`() {
        assertEquals("8801712345678", WhatsAppAppIntent.normalizeNumber("01712-345678"))
        assertEquals("8801712345678", WhatsAppAppIntent.normalizeNumber("+880 1712 345678"))
    }

    @Test
    fun `url carries encoded dictated message`() {
        val url = WhatsAppAppIntent.buildUrl("01712345678", "ভাত দেন না কেন এখনো?")
        assertTrue(url.startsWith("https://wa.me/8801712345678?text="))
        assertFalse(url.contains(" "))
        assertTrue(url.contains("%20"))
    }

    @Test
    fun `send node recognised by id or description only when clickable`() {
        assertTrue(WhatsAppAppIntent.isSendNode("com.whatsapp:id/send", null, true))
        assertTrue(WhatsAppAppIntent.isSendNode(null, "Send", true))
        assertTrue(WhatsAppAppIntent.isSendNode(null, "পাঠান", true))
        assertFalse(WhatsAppAppIntent.isSendNode("com.whatsapp:id/send", null, false))
        assertFalse(WhatsAppAppIntent.isSendNode("com.whatsapp:id/entry", "Message", true))
    }

    @Test
    fun `bare recipient order routes without whatsapp word`() {
        val command = WhatsAppCommandParser.parse(
            "তামিম ভাইরে মেসেজ করো। বলো ভাত দেন না কেন এখনো?",
            whatsappConnected = true
        )
        assertTrue(command is WhatsAppCommand.Send)
        command as WhatsAppCommand.Send
        assertTrue(command.recipient.contains("তামিম"))
        assertEquals("ভাত দেন না কেন এখনো?", command.message)
    }
}
