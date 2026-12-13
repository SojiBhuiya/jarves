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
