package com.sojibhuiya.jarves.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.0.135 — his exact phone-test sentence must route to a send, not a refusal. */
class WhatsAppCommandTest {

    @Test
    fun `his exact sentence parses recipient and final message`() {
        val cmd = WhatsAppCommandParser.parse(
            "WhatsApp এ তামিম ভাইকে বলতো খাওন আজকে কয়টায় দিবে? যে আজকে ভাত কয়টায় দিবেন?"
        )
        assertTrue(cmd is WhatsAppCommand.Send)
        cmd as WhatsAppCommand.Send
        assertEquals("তামিম ভাই", cmd.recipient)
        assertEquals("আজকে ভাত কয়টায় দিবেন?", cmd.message)
        assertNull(cmd.phone)
    }

    @Test
    fun `banglish send parses`() {
        val cmd = WhatsAppCommandParser.parse("whatsapp e Rahim ke bolo ami ashtesi")
        assertTrue(cmd is WhatsAppCommand.Send)
        cmd as WhatsAppCommand.Send
        assertEquals("Rahim", cmd.recipient)
        assertEquals("ami ashtesi", cmd.message)
    }

    @Test
    fun `incoming check parses`() {
        assertEquals(
            WhatsAppCommand.CheckIncoming,
            WhatsAppCommandParser.parse("WhatsApp এ কেউ মেসেজ দিছে?")
        )
    }

    @Test
    fun `ordinary chat is not a whatsapp command`() {
        assertNull(WhatsAppCommandParser.parse("আজকে ভাত কয়টায় দিবে?"))
        assertNull(WhatsAppCommandParser.parse("WhatsApp টা ভালো অ্যাপ"))
    }

    @Test
    fun `phone follow-up normalises local number`() {
        assertEquals("8801712345678", WhatsAppCommandParser.extractPhone("নম্বর 01712-345678"))
        assertNull(WhatsAppCommandParser.extractPhone("হ্যাঁ পাঠাও"))
    }
}
