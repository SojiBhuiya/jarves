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
