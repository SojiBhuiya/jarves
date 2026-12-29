package com.sojibhuiya.jarves.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCommandTest {
    @Test fun voiceCommands() {
        assertTrue(UpdateCommand.isUpdateCommand("update করো"))
        assertTrue(UpdateCommand.isUpdateCommand("Jarves update"))
        assertTrue(UpdateCommand.isUpdateCommand("নতুন version আছে কিনা দেখো"))
        assertTrue(UpdateCommand.isUpdateCommand("আপডেট আছে কিনা দেখো"))
        assertTrue(UpdateCommand.isUpdateCommand("check for updates"))
        assertTrue(UpdateCommand.isUpdateCommand("jarves nije update koro"))
    }

    @Test fun casualTalkDoesNotTrigger() {
        assertFalse(UpdateCommand.isUpdateCommand("আজকের খবর update দাও"))
        assertFalse(UpdateCommand.isUpdateCommand("volume বাড়াও"))
        assertFalse(UpdateCommand.isUpdateCommand(""))
    }

    @Test fun yesNoAnswers() {
        assertTrue(UpdateCommand.isYes("হ্যাঁ"))
        assertTrue(UpdateCommand.isYes("yes দাও"))
        assertTrue(UpdateCommand.isNo("না"))
        assertTrue(UpdateCommand.isNo("এখন না"))
        assertFalse(UpdateCommand.isYes("না"))
        assertFalse(UpdateCommand.isNo("হ্যাঁ"))
    }

    @Test fun noorCommands() {
        assertTrue(UpdateCommand.isNoorUpdateCommand("command", "update করো"))
        assertTrue(UpdateCommand.isNoorUpdateCommand("command", "version check"))
        assertTrue(UpdateCommand.isNoorUpdateCommand(null, "UPDATE_JARVES"))
        assertTrue(UpdateCommand.isNoorUpdateCommand("message", "UPDATE_JARVES now"))
        assertFalse(UpdateCommand.isNoorUpdateCommand("message", "update করো"))
        assertFalse(UpdateCommand.isNoorUpdateCommand("command", "volume বাড়াও"))
    }

    @Test fun checkAndInstallAreDifferentVoiceCommands() {
        assertTrue(UpdateCommand.isUpdateCheckCommand("update আসছে কিনা দেখো"))
        assertTrue(UpdateCommand.isUpdateCheckCommand("আপডেট আছে কিনা দেখো"))
        assertTrue(UpdateCommand.isUpdateInstallCommand("update দাও"))
        assertTrue(UpdateCommand.isUpdateInstallCommand("আপডেট দাও"))
        assertTrue(UpdateCommand.isUpdateInstallCommand("update করো"))
        assertFalse(UpdateCommand.isUpdateInstallCommand("update আসছে কিনা দেখো"))
        assertFalse(UpdateCommand.isUpdateCommand("update"))
        assertFalse(UpdateCommand.isUpdateCommand("update আ"))
    }

    @Test fun versionCheckIsNotAnInstall() {
        assertTrue(UpdateCommand.isVersionCommand("version check"))
        assertTrue(UpdateCommand.isVersionCommand("আমার version কত"))
        assertFalse(UpdateCommand.isUpdateCommand("version check"))
    }

    @Test fun unrelatedNewsDoesNotBecomeAnUpdateOrder() {
        assertFalse(UpdateCommand.isUpdateCommand("আজকের খবর update দাও"))
        assertFalse(UpdateCommand.isUpdateCommand("আজকের খবর update আসছে"))
    }
}
