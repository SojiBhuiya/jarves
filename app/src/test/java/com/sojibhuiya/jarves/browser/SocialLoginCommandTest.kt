package com.sojibhuiya.jarves.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SocialLoginCommandTest {
    @Test fun facebookBengali() {
        assertEquals(SocialLoginCommand.Site.FACEBOOK, SocialLoginCommand.detect("Facebook login করো"))
        assertEquals(SocialLoginCommand.Site.FACEBOOK, SocialLoginCommand.detect("ফেসবুকে লগইন করো"))
    }
    @Test fun instagramBengali() {
        assertEquals(SocialLoginCommand.Site.INSTAGRAM, SocialLoginCommand.detect("Instagram login করো"))
        assertEquals(SocialLoginCommand.Site.INSTAGRAM, SocialLoginCommand.detect("ইনস্টাগ্রামে লগ ইন করো"))
    }
    @Test fun casualTalkDoesNotTrigger() {
        assertNull(SocialLoginCommand.detect("Facebook-এ একটা reel দেখলাম"))
        assertNull(SocialLoginCommand.detect("login মানে কী"))
    }
    @Test fun noorCommands() {
        assertEquals(SocialLoginCommand.Site.FACEBOOK, SocialLoginCommand.fromNoor("command", "LOGIN_FACEBOOK"))
        assertEquals(SocialLoginCommand.Site.INSTAGRAM, SocialLoginCommand.fromNoor(null, "LOGIN_INSTAGRAM"))
        assertNull(SocialLoginCommand.fromNoor(null, "Facebook login করো"))
    }
}
