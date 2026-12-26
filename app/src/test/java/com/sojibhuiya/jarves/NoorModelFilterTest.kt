package com.sojibhuiya.jarves

import com.sojibhuiya.jarves.noor.isUsableTextModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoorModelFilterTest {
    @Test fun textFlashModelsAreUsable() {
        assertTrue(isUsableTextModel("gemini-2.5-flash"))
        assertTrue(isUsableTextModel("gemini-flash-latest"))
        assertTrue(isUsableTextModel("gemini-3.1-flash-lite"))
    }

    @Test fun nonTextModelsAreExcluded() {
        assertFalse(isUsableTextModel("gemini-2.5-flash-image"))
        assertFalse(isUsableTextModel("gemini-2.5-flash-preview-tts"))
        assertFalse(isUsableTextModel("gemini-embedding-001"))
        assertFalse(isUsableTextModel("gemini-2.5-flash-native-audio-preview"))
        assertFalse(isUsableTextModel(""))
    }
}
