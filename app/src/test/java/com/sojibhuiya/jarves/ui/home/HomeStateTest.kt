package com.sojibhuiya.jarves.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.47: the home-page state machines are pure Kotlin, so they are tested
 * here — wake-word detection, the silence command, the state machine, the
 * demo feed, and link extraction for the chat popup.
 */
class HomeStateTest {

    // ---- wake word ----------------------------------------------------------

    @Test
    fun `the name Jarves wakes`() {
        assertTrue(WakeWordStateMachine.containsWakeWord("Jarves, what time is it?"))
    }

    @Test
    fun `the name Jarvis wakes too`() {
        assertTrue(WakeWordStateMachine.containsWakeWord("Hey Jarvis"))
    }

    @Test
    fun `the Bengali name wakes`() {
        assertTrue(WakeWordStateMachine.containsWakeWord("জার্ভিস, তুমি কি আছো?"))
    }

    @Test
    fun `an ordinary sentence does not wake`() {
        assertFalse(WakeWordStateMachine.containsWakeWord("What is the weather today?"))
    }

    @Test
    fun `Jarves inside another word does not wake`() {
        assertFalse(WakeWordStateMachine.containsWakeWord("ajarvesque"))
    }

    // ---- silence command ----------------------------------------------------

    @Test
    fun `Bengali silence command is heard`() {
        assertTrue(WakeWordStateMachine.containsSilenceCommand("চুপ থাকো"))
        assertTrue(WakeWordStateMachine.containsSilenceCommand("আরে চুপ করো তো"))
    }

    @Test
    fun `English silence command is heard`() {
        assertTrue(WakeWordStateMachine.containsSilenceCommand("Please be quiet"))
        assertTrue(WakeWordStateMachine.containsSilenceCommand("stop talking"))
    }

    @Test
    fun `an ordinary sentence is not a silence command`() {
        assertFalse(WakeWordStateMachine.containsSilenceCommand("Tell me a story"))
    }

    @Test
    fun `silence wins over the name`() {
        assertEquals(
            WakeWordSpeech.SILENCE_COMMAND,
            WakeWordStateMachine.classifyUserSpeech("Jarves, চুপ থাকো")
        )
    }

    @Test
    fun `blank speech means nothing`() {
        assertEquals(WakeWordSpeech.NOTHING, WakeWordStateMachine.classifyUserSpeech("   "))
    }

    // ---- state machine ------------------------------------------------------

    @Test
    fun `opening the app starts listening`() {
        val machine = WakeWordStateMachine()
        assertEquals(WakeWordState.SLEEPING, machine.state)
        machine.onAppOpened()
        assertEquals(WakeWordState.LISTENING, machine.state)
        assertTrue(machine.shouldListen())
    }

    @Test
    fun `hearing the name wakes the assistant`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        assertEquals(WakeWordState.AWAKE, machine.state)
        assertFalse(machine.shouldListen())
    }

    @Test
    fun `a silence command silences but keeps listening for the name`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        machine.onSilenceCommand()
        assertEquals(WakeWordState.SILENCED, machine.state)
        assertTrue(machine.shouldListen())
    }

    @Test
    fun `the name wakes Jarves again after silence`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        machine.onSilenceCommand()
        machine.onNameHeard()
        assertEquals(WakeWordState.AWAKE, machine.state)
    }

    @Test
    fun `a session ending on its own goes back to listening`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        machine.onSessionEnded()
        assertEquals(WakeWordState.LISTENING, machine.state)
    }

    @Test
    fun `leaving the app turns the mic off`() {
        val machine = WakeWordStateMachine()
        machine.onAppOpened()
        machine.onNameHeard()
        machine.onAppExited()
        assertEquals(WakeWordState.SLEEPING, machine.state)
        assertFalse(machine.shouldListen())
    }

    @Test
    fun `the name cannot wake Jarves while sleeping`() {
        val machine = WakeWordStateMachine()
        machine.onNameHeard()
        assertEquals(WakeWordState.SLEEPING, machine.state)
    }

    @Test
    fun `a silence command while sleeping changes nothing`() {
        val machine = WakeWordStateMachine()
        machine.onSilenceCommand()
        assertEquals(WakeWordState.SLEEPING, machine.state)
    }

    // ---- Your World demo feed ----------------------------------------------

    @Test
    fun `the demo feed has exactly three items, all marked demo`() {
        val items = demoYourWorldItems()
        assertEquals(3, items.size)
        assertTrue(items.all { it.demo })
        assertTrue(items.all { it.url == null })
    }

    // ---- link extraction ----------------------------------------------------

    @Test
    fun `links are found in a chat message`() {
        val links = extractLinks("Read this https://example.com/saree and http://x.co/a.")
        assertEquals(listOf("https://example.com/saree", "http://x.co/a"), links)
    }

    @Test
    fun `a message without a link has none`() {
        assertTrue(extractLinks("Hello, how are you?").isEmpty())
    }

    @Test
    fun `duplicate links are kept once`() {
        val links = extractLinks("https://a.com/x https://a.com/x")
        assertEquals(listOf("https://a.com/x"), links)
    }
}
