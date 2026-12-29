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
    fun `bare recipient order without whatsapp word routes when connected`() {
        // His exact 2026-12-29 13:46 sentence — no "WhatsApp" word in it.
        val cmd = WhatsAppCommandParser.parse(
            "তামিম ভাইরে মেসেজ করো। বলো ভাত দেন না কেন এখনো?",
            whatsappConnected = true
        )
        assertTrue(cmd is WhatsAppCommand.Send)
        cmd as WhatsAppCommand.Send
        assertEquals("তামিম ভাই", cmd.recipient)
        assertEquals("ভাত দেন না কেন এখনো?", cmd.message)
        // Same words with WhatsApp not connected stay ordinary chat.
        assertNull(WhatsAppCommandParser.parse("তামিম ভাইরে মেসেজ করো। বলো ভাত দেন না কেন এখনো?"))
        // Past-tense talk must never send.
        assertNull(
            WhatsAppCommandParser.parse(
                "রহিমকে বললাম আমি কাল আসবো", whatsappConnected = true
            )
        )
    }

    @Test
    fun `chat list question routes deterministically`() {
        assertEquals(
            WhatsAppCommand.ChatList,
            WhatsAppCommandParser.parse("মেসেজের লিস্টে সবার উপরে কার নাম আছে?")
        )
        assertEquals(
            WhatsAppCommand.ChatList,
            WhatsAppCommandParser.parse("WhatsApp চ্যাট লিস্ট দেখাও")
        )
    }

    @Test
    fun `plain open just opens whatsapp`() {
        assertEquals(
            WhatsAppCommand.OpenApp,
            WhatsAppCommandParser.parse("WhatsApp ওপেন করো তো।")
        )
        assertEquals(
            WhatsAppCommand.OpenApp,
            WhatsAppCommandParser.parse("হোয়াটসঅ্যাপ খোলো")
        )
    }

    @Test
    fun `his garbled hai sentence keeps message pending name`() {
        val cmd = WhatsAppCommandParser.parse(
            "পার্সোনাল নোট WhatsApp এই নাম্বারটা নাম আছে ওই নামে তুমি হাই মেসেজ পাঠাও"
        )
        assertTrue(cmd is WhatsAppCommand.Send)
        cmd as WhatsAppCommand.Send
        assertEquals("পার্সোনাল নোট", cmd.recipient)
        assertEquals("হাই", cmd.message)
    }

    @Test
    fun `name before hai message parses both`() {
        val cmd = WhatsAppCommandParser.parse("WhatsApp এ তামিম ভাইকে হাই মেসেজ পাঠাও")
        assertTrue(cmd is WhatsAppCommand.Send)
        cmd as WhatsAppCommand.Send
        assertEquals("তামিম ভাই", cmd.recipient)
        assertEquals("হাই", cmd.message)
    }

    @Test
    fun `whatsapp prefix and spaced bengali recipient are captured cleanly`() {
        val command = WhatsAppCommandParser.parse(
            "WhatsApp এ তামিম ভাইকে বলো হাই"
        )
        assertTrue(command is WhatsAppCommand.Send)
        command as WhatsAppCommand.Send
        assertEquals("তামিম ভাই", command.recipient)
        assertEquals("হাই", command.message)
    }

    @Test
    fun `spaced recipient particles keep the name intact`() {
        val bengali = WhatsAppCommandParser.parse(
            "WhatsApp এ তামিম ভাই ক ে বলো হাই"
        )
        assertTrue(bengali is WhatsAppCommand.Send)
        bengali as WhatsAppCommand.Send
        assertEquals("তামিম ভাই", bengali.recipient)
        assertEquals("হাই", bengali.message)

        val banglish = WhatsAppCommandParser.parse("whatsapp e Rahim k e bolo ami ashtesi")
        assertTrue(banglish is WhatsAppCommand.Send)
        banglish as WhatsAppCommand.Send
        assertEquals("Rahim", banglish.recipient)
        assertEquals("ami ashtesi", banglish.message)
    }

    @Test
    fun `real message noun is not removed as command filler`() {
        val command = WhatsAppCommandParser.parse(
            "WhatsApp এ তামিম ভাইকে বলো একটা হাই মেসেজ"
        )
        assertTrue(command is WhatsAppCommand.Send)
        command as WhatsAppCommand.Send
        assertEquals("হাই মেসেজ", command.message)
    }

    @Test
    fun `phone follow-up normalises local number`() {
        assertEquals("8801712345678", WhatsAppCommandParser.extractPhone("নম্বর 01712-345678"))
        assertNull(WhatsAppCommandParser.extractPhone("হ্যাঁ পাঠাও"))
    }

    @Test
    fun `dictation filler is not sent as message text`() {
        val command = WhatsAppCommandParser.parse(
            "সেখানে একটা হাই মেসেজ পাঠাও", whatsappConnected = true
        )
        assertTrue(command is WhatsAppCommand.Send)
        command as WhatsAppCommand.Send
        assertEquals("হাই", command.message)

        val one = WhatsAppCommandParser.parse(
            "একটা হাই মেসেজ পাঠাও", whatsappConnected = true
        )
        assertTrue(one is WhatsAppCommand.Send)
        one as WhatsAppCommand.Send
        assertEquals("হাই", one.message)
    }

    @Test
    fun `maya can never be a recipient`() {
        assertEquals(
            WhatsAppCommand.RecipientRejected,
            WhatsAppCommandParser.parse("Maya কে মেসেজ করো, বলো হাই", whatsappConnected = true)
        )
        assertEquals(
            WhatsAppCommand.RecipientRejected,
            WhatsAppCommandParser.parse("মায়া কে মেসেজ করো, বলো হাই", whatsappConnected = true)
        )
    }

    @Test
    fun `contact new chat and call list questions route`() {
        assertEquals(
            WhatsAppCommand.ContactList,
            WhatsAppCommandParser.parse("WhatsApp contact list দেখাও")
        )
        assertEquals(
            WhatsAppCommand.NewChatList,
            WhatsAppCommandParser.parse("WhatsApp new chat list দেখাও")
        )
        assertEquals(
            WhatsAppCommand.CallList,
            WhatsAppCommandParser.parse("WhatsApp call list দেখাও")
        )
    }
}
