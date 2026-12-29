package com.sojibhuiya.jarves.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.0.136 — his exact 13:13 sequence: Maya kept asking Tamim bhai's number;
 * he said "নাম্বার দেওয়া আছে তুমি হোয়াটসঅ্যাপ চেক করো তাহলেই তো খুইজা পাও".
 * The spoken Bengali name must match how the contact/chat is saved.
 */
class WhatsAppContactsTest {

    @Test
    fun `spoken bengali name produces english variant`() {
        val variants = WhatsAppNameMatching.variants("তামিম ভাই")
        assertTrue("তামিম" in variants)
        assertTrue("tamim" in variants)
    }

    @Test
    fun `english name produces bengali variant`() {
        assertTrue("তামিম" in WhatsAppNameMatching.variants("tamim vai"))
    }

    @Test
    fun `contact saved in english matches spoken bengali`() {
        val queries = WhatsAppNameMatching.variants("তামিম ভাই")
        assertEquals(3, WhatsAppNameMatching.matchScore("Tamim", queries))
        assertEquals(2, WhatsAppNameMatching.matchScore("Tamim Hasan", queries))
        assertEquals(0, WhatsAppNameMatching.matchScore("Rahim Uddin", queries))
    }

    @Test
    fun `follow-up utterances keep pending context signals`() {
        // "tamim vai" is the recipient name again, not a new command.
        assertEquals(
            "tamim",
            WhatsAppNameMatching.normalize("tamim vai")
        )
        assertTrue(
            WhatsAppNameMatching.variants("তামিম ভাই")
                .contains(WhatsAppNameMatching.normalize("tamim vai"))
        )
        // "নাম্বার দেওয়া আছে..." carries the search hint, no phone digits.
        val followUp = "নাম্বার দেওয়া আছে তুমি হোয়াটসঅ্যাপ চেক করো তাহলেই তো খুইজা পাও"
        assertTrue(followUp.contains("চেক"))
        assertEquals(null, WhatsAppCommandParser.extractPhone(followUp))
    }

    @Test
    fun `phone normalisation`() {
        assertEquals("8801712345678", WhatsAppNameMatching.normalizePhone("01712-345678"))
        assertEquals("8801712345678", WhatsAppNameMatching.normalizePhone("+880 1712 345678"))
        assertEquals(null, WhatsAppNameMatching.normalizePhone("12345"))
    }

    @Test
    fun `strong tokens include personal note but exclude command words`() {
        val matches = listOf(
            WhatsAppContactMatch("Personal Note", "8801000000001"),
            WhatsAppContactMatch("Tamim", "8801000000002")
        )
        assertEquals(
            listOf(matches[0]),
            WhatsAppNameMatching.filterStrongMatches(matches, "পার্সোনাল নোট")
        )
        assertTrue(WhatsAppNameMatching.hasStrongMatch("Tamim Hasan", listOf("তামিম ভাই")))
    }

    @Test
    fun `candidate selection requires an explicit numbered choice`() {
        val candidates = listOf(
            WhatsAppContactMatch("Tamim One", "8801000000001"),
            WhatsAppContactMatch("Tamim Two", "8801000000002")
        )
        assertEquals(null, WhatsAppNameMatching.explicitCandidateChoice("Tamim Two", candidates))
        assertEquals(null, WhatsAppNameMatching.explicitCandidateChoice("tamim", candidates))
        assertEquals(candidates[1], WhatsAppNameMatching.explicitCandidateChoice("২", candidates))
        assertEquals(candidates[0], WhatsAppNameMatching.explicitCandidateChoice("1.", candidates))
    }
}
