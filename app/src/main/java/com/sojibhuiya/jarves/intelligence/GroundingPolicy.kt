package com.sojibhuiya.jarves.intelligence

/** How well the returned sources support an answer. */
enum class SourceConfidence {
    /** No web sources were returned for this turn. */
    NONE,

    /** Sources exist but all come from one host — reported, not corroborated. */
    SINGLE_DOMAIN,

    /** Two or more independent hosts — corroborated. */
    MULTI_DOMAIN
}

data class GroundingAssessment(
    val confidence: SourceConfidence,
    val hostCount: Int,
    val sources: List<GroundedSource>
) {
    val isVerified: Boolean get() = confidence == SourceConfidence.MULTI_DOMAIN
}

/**
 * Turns raw grounding metadata into (a) an honest confidence level and (b) the extra
 * instruction that keeps the spoken answer truthful.
 *
 * The model compares sources; this layer only reports how much independent support exists and
 * makes sure the user is told when verification was impossible.
 */
object GroundingPolicy {

    /**
     * Spoken when a current-affairs answer had no sources behind it.
     * Bangla first because the assistant defaults to Bangla, with English for clarity.
     */
    const val NO_SOURCES_NOTICE =
        "[verification notice] Your previous answer used no live web sources. Briefly tell the " +
            "user, in the language they are speaking, that you could not verify this against live " +
            "sources just now and that they should double-check it. Do not repeat the whole answer. " +
            "Say this ONLY if the user's very next message is still about that same answer. If their " +
            "next message is about anything else — chat, a greeting, 'বুঝতে পারছি', 'আচ্ছা', 'ঠিক আছে' — " +
            "never mention this notice at all; just answer their message normally."

    /** Spoken when Google Search grounding is not available in this session at all. */
    const val GROUNDING_UNAVAILABLE_NOTICE =
        "[verification notice] Web search is NOT available in this session. Briefly tell the user, " +
            "in their language, that you cannot verify live information right now, and do not " +
            "present remembered facts as confirmed current information. Only say this while the " +
            "user is asking about live information — never bring it up later as a reply to a " +
            "different message, a greeting, or a simple acknowledgement such as 'বুঝতে পারছি', " +
            "'আচ্ছা' or 'ঠিক আছে'."

    fun assess(report: GroundingReport): GroundingAssessment {
        val hosts = report.sources.map { it.host }.filter { it.isNotEmpty() }.distinct()
        val confidence = when {
            report.sources.isEmpty() -> SourceConfidence.NONE
            hosts.size >= 2 -> SourceConfidence.MULTI_DOMAIN
            else -> SourceConfidence.SINGLE_DOMAIN
        }
        return GroundingAssessment(confidence, hosts.size, report.sources)
    }

    /**
     * "Sources: The Daily Star, Wikipedia" — the spoken citation and the stored chat line.
     *
     * 0.2.14 (task D): the **site name from the grounding metadata** is shown when there is one,
     * because the URL is frequently a Google redirect wrapper; that case is marked
     * `(redirect link)` instead of printing `google.com` as if it were the publisher.
     * Corroboration counting still uses [GroundedSource.host], so confidence is unchanged.
     */
    fun sourceSummary(assessment: GroundingAssessment): String? {
        if (assessment.sources.isEmpty()) return null
        val names = assessment.sources.map { it.label }.filter { it.isNotEmpty() }.distinct()
        if (names.isEmpty()) return null
        return "Sources: " + names.joinToString(", ")
    }

    /** Task D: true when *every* source is only a redirect wrapper. */
    fun onlyRedirectLinks(assessment: GroundingAssessment): Boolean =
        assessment.sources.isNotEmpty() && assessment.sources.all { it.isRedirect }

    /** Guidance handed to the model for this turn, or null when nothing needs saying. */
    fun guidanceFor(assessment: GroundingAssessment): String? = when (assessment.confidence) {
        SourceConfidence.NONE -> null
        SourceConfidence.SINGLE_DOMAIN ->
            "Only one source (${
                assessment.sources.first().host
            }) was found. Present the answer as reported by that source and say it is not independently confirmed."
        SourceConfidence.MULTI_DOMAIN ->
            "The answer is supported by ${assessment.hostCount} independent sources. Name them briefly, " +
                "and if they disagree, say clearly that the sources conflict instead of picking one."
    }

    /** Text injected when the model answered a current-affairs question without any sources. */
    fun fallbackNotice(groundingAvailable: Boolean): String =
        if (groundingAvailable) NO_SOURCES_NOTICE else GROUNDING_UNAVAILABLE_NOTICE
}
