package com.sojibhuiya.jarves.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.38: parsing the model's `browse` calls — action plus the optional
 * url, query and link_index arguments.
 */
class LiveToolProtocolTest {

    @Test
    fun parseYouTubeControlCallsReadsVolumeQueryAndSetPercent() {
        val message = """{"toolCall":{"functionCalls":[
            {"id":"v1","name":"control_playback","args":{"action":"volume_get"}},
            {"id":"v2","name":"control_playback","args":{"action":"volume_set","percent":70}}
        ]}}"""
        val calls = LiveToolProtocol.parseYouTubeControlCalls(message)
        assertEquals(2, calls.size)
        assertEquals(YouTubeControlCall("v1", "volume_get"), calls[0])
        assertEquals(YouTubeControlCall("v2", "volume_set", 70), calls[1])
    }

    @Test
    fun parseYouTubeControlCallsSurvivesTheWaysAModelSendsAPercent() {
        // 0.2.85: the percent can arrive as a number, as a string with a
        // percent sign, as Bengali numerals, or glued onto the action. Every
        // one of them must become a usable volume_set.
        val message = """
            {"toolCall":{"functionCalls":[
              {"id":"p1","name":"control_playback","args":{"action":"volume_set","percent":"70%"}},
              {"id":"p2","name":"control_playback","args":{"action":"volume_set","percent":"৭০"}},
              {"id":"p3","name":"control_playback","args":{"action":"volume_set:55"}},
              {"id":"p4","name":"control_playback","args":{"action":"volume_set"}},
              {"id":"p5","name":"control_playback","args":{"action":"Volume Up"}},
              {"id":"p6","name":"control_playback","args":{"action":"volume_set","percent":140}}
            ]}}
        """.trimIndent()
        val calls = LiveToolProtocol.parseYouTubeControlCalls(message)
        assertEquals(6, calls.size)
        assertEquals(YouTubeControlCall("p1", "volume_set", 70), calls[0])
        assertEquals(YouTubeControlCall("p2", "volume_set", 70), calls[1])
        assertEquals(YouTubeControlCall("p3", "volume_set", 55), calls[2])
        // No percent anywhere: -1, so the runner asks instead of guessing.
        assertEquals(YouTubeControlCall("p4", "volume_set", -1), calls[3])
        // A space instead of an underscore still reaches the right action.
        assertEquals(YouTubeControlCall("p5", "volume_up", -1), calls[4])
        // Out of range is not a percent.
        assertEquals(YouTubeControlCall("p6", "volume_set", -1), calls[5])
    }

    @Test
    fun percentOfReadsNumbersAndBengaliDigits() {
        assertEquals(55, LiveToolProtocol.percentOf(55))
        assertEquals(55, LiveToolProtocol.percentOf("55"))
        assertEquals(55, LiveToolProtocol.percentOf(" 55 % "))
        assertEquals(55, LiveToolProtocol.percentOf("৫৫"))
        assertEquals(100, LiveToolProtocol.percentOf("একশো 100%"))
        assertEquals(-1, LiveToolProtocol.percentOf("জোরে"))
        assertEquals(-1, LiveToolProtocol.percentOf(null))
        assertEquals(-1, LiveToolProtocol.percentOf(101))
    }

    @Test
    fun parseBrowseCallsReadsActionAndArgs() {
        val message = """{"toolCall":{"functionCalls":[
            {"id":"b1","name":"browse","args":{"action":"scroll_down"}},
            {"id":"b2","name":"browse","args":{"action":"click_link","link_index":2}},
            {"id":"b3","name":"browse","args":{"action":"open_url","url":"github.com"}},
            {"id":"b4","name":"browse","args":{"action":"search","query":"bengali songs"}},
            {"id":"b5","name":"search_web","args":{"query":"x"}}
        ]}}"""
        val calls = LiveToolProtocol.parseBrowseCalls(message)
        assertEquals(4, calls.size)
        assertEquals(BrowseCall("b1", "scroll_down"), calls[0])
        assertEquals(2, calls[1].linkIndex)
        assertEquals("github.com", calls[2].url)
        assertEquals("bengali songs", calls[3].query)
        assertEquals(-1, calls[0].linkIndex)
    }

    @Test
    fun parseBrowseCallsDropsCallsWithNoAction() {
        val message = """{"toolCall":{"functionCalls":[
            {"id":"b1","name":"browse","args":{"url":"github.com"}},
            {"id":"b2","name":"browse","args":{"action":"list_links"}}
        ]}}"""
        val calls = LiveToolProtocol.parseBrowseCalls(message)
        assertEquals(listOf(BrowseCall("b2", "list_links")), calls)
    }

    @Test
    fun parseBrowseCallsIgnoresOtherFunctionsAndEmptyMessages() {
        assertTrue(LiveToolProtocol.parseBrowseCalls(null).isEmpty())
        assertTrue(LiveToolProtocol.parseBrowseCalls("").isEmpty())
        assertTrue(
            LiveToolProtocol.parseBrowseCalls(
                """{"toolCall":{"functionCalls":[
                    {"id":"c1","name":"control_playback","args":{"action":"pause"}}
                ]}}"""
            ).isEmpty()
        )
    }
}
