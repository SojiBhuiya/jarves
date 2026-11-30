package com.sojibhuiya.jarves.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 0.2.37: the own player is gone — the only failure left is an unusable video
 * id, and the only URL the app still builds is the watch page the browser
 * opens. The old resolver/diagnostic tests went with the player.
 */
class YouTubePlaybackTest {

    @Test
    fun validVideoIdsOpenTheWatchPage() {
        assertEquals(
            "https://www.youtube.com/watch?v=A_BcDeF12xY",
            officialYouTubeWatchUrl("A_BcDeF12xY")
        )
    }

    @Test
    fun unusableVideoIdsHaveNoWatchPage() {
        for (id in listOf("", "short", "A_BcDeF12xY-extra", "A_BcDeF12xY!", "A BcDeF12xY")) {
            assertNull("'$id' must not build a watch URL", officialYouTubeWatchUrl(id))
        }
    }

    @Test
    fun theFailureDialogSaysTheVideoCouldNotBeOpened() {
        val issue = YouTubePlaybackIssue("bad", "invalid videoId")
        assertEquals("ভিডিওটি খোলা যায়নি", issue.message)
        assertEquals("invalid videoId", issue.diagnostic)
    }
}
