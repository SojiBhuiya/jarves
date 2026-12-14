package com.sojibhuiya.jarves.intelligence

import com.sojibhuiya.jarves.intelligence.FreshnessClassifier.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Scenarios 1–5: current-info detection, dates, Bangladesh current affairs, and a historical
 * question that must NOT trigger a search.
 */
class FreshnessClassifierTest {

    @Test
    fun scenario1_currentPrimeMinisterNeedsLiveSources() {
        val result = FreshnessClassifier.classify("Who is the current Prime Minister of Bangladesh?")
        assertEquals(Kind.CURRENT_INFO, result.kind)
        assertTrue(result.reason.contains("prime minister"))
    }

    @Test
    fun scenario2_todaysDateIsATimeQuestion() {
        assertEquals(Kind.TIME, FreshnessClassifier.classify("What is today's date?").kind)
        assertEquals(Kind.TIME, FreshnessClassifier.classify("what time is it now").kind)
        assertEquals(Kind.TIME, FreshnessClassifier.classify("আজকের তারিখ কী?").kind)
        assertEquals(Kind.TIME, FreshnessClassifier.classify("ঢাকায় এখন কয়টা বাজে?").kind)
    }

    @Test
    fun scenario3_latestNewsNeedsLiveSources() {
        assertEquals(
            Kind.CURRENT_INFO,
            FreshnessClassifier.classify("What is the latest news in Bangladesh?").kind
        )
        assertEquals(
            Kind.CURRENT_INFO,
            FreshnessClassifier.classify("বাংলাদেশের সর্বশেষ খবর কী?").kind
        )
    }

    @Test
    fun scenario4_currentPresidentNeedsLiveSources() {
        assertEquals(
            Kind.CURRENT_INFO,
            FreshnessClassifier.classify("Who is the current President of Bangladesh?").kind
        )
    }

    @Test
    fun scenario5_historicalQuestionDoesNotTriggerSearch() {
        assertEquals(
            Kind.STABLE,
            FreshnessClassifier.classify("Who was the first President of Bangladesh?").kind
        )
        assertEquals(
            Kind.STABLE,
            FreshnessClassifier.classify("What happened in 1971 in Bangladesh?").kind
        )
        assertEquals(
            Kind.STABLE,
            FreshnessClassifier.classify("What is the capital of Bangladesh?").kind
        )
        assertEquals(
            Kind.STABLE,
            FreshnessClassifier.classify("মুক্তিযুদ্ধ কত সালে হয়েছিল?").kind
        )
        assertFalse(FreshnessClassifier.needsLiveSources("Who was the first President of Bangladesh?"))
    }

    @Test
    fun otherCurrentTopicsAreDetected() {
        listOf(
            "What's the weather in Dhaka today?",
            "What is the dollar exchange rate now?",
            "What is the price of rice?",
            "Who won the match today?",
            "আজ আবহাওয়া কেমন?",
            "ডলারের দাম কত?"
        ).forEach { question ->
            assertEquals(question, Kind.CURRENT_INFO, FreshnessClassifier.classify(question).kind)
        }
    }

    @Test
    fun emptyAndNeutralTextIsStable() {
        assertEquals(Kind.STABLE, FreshnessClassifier.classify("").kind)
        assertEquals(Kind.STABLE, FreshnessClassifier.classify("Tell me a poem about rain").kind)
        assertFalse(FreshnessClassifier.needsLiveSources(""))
    }

    @Test
    fun casualChatIsNotCurrentInfo() {
        // 0.2.73: phone screenshot 2026-12-13 — casual chat drew a false
        // "could not verify against live sources" apology.
        assertEquals(Kind.STABLE, FreshnessClassifier.classify("কি বিষয়ে আড্ডা দিতে চাও?").kind)
        assertEquals(Kind.STABLE, FreshnessClassifier.classify("আজ আড্ডা দিবো").kind)
        assertEquals(Kind.STABLE, FreshnessClassifier.classify("এখন গল্প বলো").kind)
        assertEquals(Kind.STABLE, FreshnessClassifier.classify("I know this song").kind)
        assertEquals(Kind.STABLE, FreshnessClassifier.classify("Tell me a separate story").kind)
        // Topic words still trigger even with the weak words gone.
        assertEquals(Kind.CURRENT_INFO, FreshnessClassifier.classify("আজ আবহাওয়া কেমন?").kind)
        assertEquals(Kind.CURRENT_INFO, FreshnessClassifier.classify("ডলারের দাম কত?").kind)
    }

    @Test
    fun scenario6_ajkeKiBarIsATimeQuestion() {
        assertEquals(Kind.TIME, FreshnessClassifier.classify("বলতো আজকে কি বার?").kind)
        assertEquals(Kind.TIME, FreshnessClassifier.classify("আজকে কী বার?").kind)
        assertFalse(FreshnessClassifier.needsLiveSources("বলতো আজকে কি বার?"))
    }
}
