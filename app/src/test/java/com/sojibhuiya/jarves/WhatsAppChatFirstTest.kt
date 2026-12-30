package com.sojibhuiya.jarves

import com.sojibhuiya.jarves.whatsapp.WhatsAppContactMatch
import com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
import org.junit.Assert.assertEquals
import org.junit.Test

/** 0.0.142: chat list is searched first; narrowing must keep ambiguity. */
class WhatsAppChatFirstTest {
    @Test
    fun chatListNarrowsToNamedPersonOnly() {
        val chats = listOf(
            WhatsAppContactMatch("Tamim vai", "8801000000001", "whatsapp-chat"),
            WhatsAppContactMatch("Rahim", "8801000000002", "whatsapp-chat"),
            WhatsAppContactMatch("Personal Note", "8801000000003", "whatsapp-chat")
        )
        val matches = WhatsAppNameMatching.filterStrongMatches(chats, "তামিম ভাই")
        assertEquals(1, matches.size)
        assertEquals("8801000000001", matches[0].number)
    }

    @Test
    fun twoSameNameChatsStayAmbiguousForHisChoice() {
        val chats = listOf(
            WhatsAppContactMatch("Tamim vai", "8801000000001", "whatsapp-chat"),
            WhatsAppContactMatch("Tamim vai", "8801000000002", "whatsapp-chat")
        )
        val matches = WhatsAppNameMatching.filterStrongMatches(chats, "তামিম ভাই")
        assertEquals(2, matches.size)
    }
}

class WhatsAppReadChatTest {
    @org.junit.Test
    fun eliasReadByNameAndNumber() {
        val cmd = com.sojibhuiya.jarves.whatsapp.WhatsAppCommandParser.parse(
            "Maya, WhatsApp chat list-এ Elias Enterprise বা 01823-837769 নম্বরের chat খুঁজে দেখো। " +
                "ওরা দাম কত বলেছে পড়ে জানাও। নিজে থেকে কোনো message পাঠাবে না।",
            whatsappConnected = true
        )
        org.junit.Assert.assertTrue(cmd is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.ReadChat)
        cmd as com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.ReadChat
        org.junit.Assert.assertEquals("8801823837769", cmd.phone)
    }

    @org.junit.Test
    fun oldMessagesAndNumberNameAndChatBox() {
        val parser = com.sojibhuiya.jarves.whatsapp.WhatsAppCommandParser
        org.junit.Assert.assertTrue(
            parser.parse("পুরাতন যা আছে সেটাই পড়ো।", true)
                is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.ReadChat
        )
        org.junit.Assert.assertTrue(
            parser.parse("WhatsApp এ ঢুইকা দেখো এটার কি নাম লেখা আছে।", true)
                is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.NumberName
        )
        // Plain chat box is Jarves, not WhatsApp.
        org.junit.Assert.assertEquals(null, parser.parse("চ্যাট বক্সটা ওপেন করো।", true))
        val voice = com.sojibhuiya.jarves.ui.home.VoiceCommandParser.parse("চ্যাট বক্সটা ওপেন করো।")
        org.junit.Assert.assertEquals(
            com.sojibhuiya.jarves.ui.home.VoiceCommand.OpenDestination(
                com.sojibhuiya.jarves.ui.home.VoiceDestination.CHAT_BOX
            ), voice
        )
    }
}
