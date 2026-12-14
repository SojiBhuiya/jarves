package com.sojibhuiya.jarves.intelligence

import com.sojibhuiya.jarves.GeminiLiveVoice
import com.sojibhuiya.jarves.apiproviders.MiniJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.28: the Settings voice picker — Aoede (current, breezy) was the default,
 * and the three soft female voices Sojeeb asked for (Achernar, Vindemiatrix,
 * Sulafat) can be picked, persist, and reach both Live sessions.
 * 0.2.59: the default is now Sulafat — the first soft voice he tries (he picked
 * Sulafat first); Aoede stays pickable in Settings.
 * 0.2.69: the default is now Leda — youthful and bright, like the Maya voice
 * Sojeeb heard and liked; Zephyr and Laomedeia join as bright alternatives.
 */
class LiveVoiceTest {

    @Suppress("UNCHECKED_CAST")
    private fun voiceNameInSetupJson(raw: String): String {
        val root = MiniJson.parse(raw) as Map<String, Any?>
        val setup = root["setup"] as Map<String, Any?>
        val generationConfig = setup["generationConfig"] as Map<String, Any?>
        val speechConfig = generationConfig["speechConfig"] as Map<String, Any?>
        val voiceConfig = speechConfig["voiceConfig"] as Map<String, Any?>
        val prebuilt = voiceConfig["prebuiltVoiceConfig"] as Map<String, Any?>
        return prebuilt["voiceName"] as String
    }

    @Test
    fun `default voice is Leda everywhere`() {
        assertEquals(LiveVoice.LEDA, LiveVoice.DEFAULT)
        assertEquals("Leda", LiveVoice.DEFAULT.voiceName)
        // The old single-source constants must not drift from the default.
        assertEquals("Leda", LiveModels.VOICE_NAME)
        assertEquals("Leda", GeminiLiveVoice.VOICE_NAME)
        assertEquals(LiveModels.VOICE_NAME, LiveVoice.DEFAULT.voiceName)
    }

    @Test
    fun `seven voices offered and each has its own name`() {
        assertEquals(7, LiveVoice.entries.size)
        assertEquals(
            listOf("Aoede", "Achernar", "Vindemiatrix", "Sulafat", "Leda", "Zephyr", "Laomedeia"),
            LiveVoice.entries.map { it.voiceName }
        )
    }

    @Test
    fun `unknown or blank stored voice falls back to Leda`() {
        assertEquals(LiveVoice.LEDA, LiveVoice.fromStored(null))
        assertEquals(LiveVoice.LEDA, LiveVoice.fromStored(""))
        assertEquals(LiveVoice.LEDA, LiveVoice.fromStored("   "))
        assertEquals(LiveVoice.LEDA, LiveVoice.fromStored("NotARealVoice"))
        assertEquals(LiveVoice.LEDA, LiveVoiceSettings().current())
    }

    @Test
    fun `each voice name resolves including case differences`() {
        assertEquals(LiveVoice.ACHERNAR, LiveVoice.fromStored("Achernar"))
        assertEquals(LiveVoice.VINDEMIATRIX, LiveVoice.fromStored("Vindemiatrix"))
        assertEquals(LiveVoice.SULAFAT, LiveVoice.fromStored("sulafat"))
        assertEquals(LiveVoice.AOEDE, LiveVoice.fromStored("aoede"))
        assertEquals(LiveVoice.LEDA, LiveVoice.fromStored("Leda"))
        assertEquals(LiveVoice.ZEPHYR, LiveVoice.fromStored("zephyr"))
        assertEquals(LiveVoice.LAOMEDEIA, LiveVoice.fromStored("Laomedeia"))
    }

    @Test
    fun `choice persists and survives a new settings instance`() {
        val store = InMemoryLiveVoiceStore()
        val settings = LiveVoiceSettings(store)
        assertEquals(LiveVoice.LEDA, settings.current())
        settings.save(LiveVoice.AOEDE)
        assertEquals(LiveVoice.AOEDE, settings.current())
        assertEquals(LiveVoice.AOEDE, LiveVoiceSettings(store).current())
        settings.save(LiveVoice.ACHERNAR)
        assertEquals(LiveVoice.ACHERNAR, LiveVoiceSettings(store).current())
    }

    @Test
    fun `each voice reaches the voice session setup frame`() {
        for (voice in LiveVoice.entries) {
            val raw = LiveSessionConfig.setupJson(
                model = LiveModels.VOICE,
                voiceName = voice.voiceName,
                systemInstruction = "test",
                searchTool = LiveSearchTool.NONE
            )
            assertEquals(voice.voiceName, voiceNameInSetupJson(raw))
        }
    }

    @Test
    fun `each voice reaches the search session setup frame`() {
        for (voice in LiveVoice.entries) {
            val raw = LiveSessionConfig.searchSessionSetupJson(
                LiveModels.SEARCH_NATIVE_AUDIO,
                voice.voiceName
            )
            assertEquals(voice.voiceName, voiceNameInSetupJson(raw))
        }
    }

    @Test
    fun `voice details describe the soft voices`() {
        assertTrue(LiveVoice.ACHERNAR.detail.contains("নরম"))
        assertTrue(LiveVoice.VINDEMIATRIX.detail.contains("কোমল"))
        assertTrue(LiveVoice.SULAFAT.detail.contains("মিষ্টি"))
        assertTrue(LiveVoice.LEDA.detail.contains("তরুণ"))
    }
}
