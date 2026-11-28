package com.idonotknowu.callblocker

object BlockPolicy {
    /** Number of blocked attempts within [REPEAT_WINDOW_MS] before the next call is allowed. */
    const val REPEAT_CALL_THRESHOLD = 3

    /** Sliding window (15 minutes) to count repeated blocked calls from the same number. */
    const val REPEAT_WINDOW_MS = 15L * 60L * 1000L

    /** Duration (24 hours) during which a temporarily released number can ring. */
    const val TEMPORARY_ALLOW_DURATION_MS = 24L * 60L * 60L * 1000L

    enum class Decision {
        ALLOW,
        ALLOW_AND_GRANT_TEMPORARY_BYPASS,
        BLOCK,
    }

    /** Strips formatting characters so repeated calls with different punctuation match. */
    fun normalizeNumber(number: String): String {
        val digits = number.filter { it.isDigit() }
        return digits.ifEmpty { number.trim() }
    }

    /**
     * Evaluates an incoming call.
     *
     * - Fail-open: inactive or unable to read contacts -> [Decision.ALLOW].
     * - Hidden (null) number is never in contacts and cannot trigger repeated-call bypass -> [Decision.BLOCK].
     * - Saved contact -> [Decision.ALLOW].
     * - Unknown number with [repeatBypassEnabled]:
     *   - If currently within a 24h temporary release -> [Decision.ALLOW].
     *   - If it already has at least [repeatThreshold] blocked calls in the window ->
     *     [Decision.ALLOW_AND_GRANT_TEMPORARY_BYPASS] (4th call rings and grants 24h release).
     *   - Otherwise -> [Decision.BLOCK].
     */
    inline fun evaluate(
        enabled: Boolean,
        canReadContacts: Boolean,
        number: String?,
        isInContacts: (String) -> Boolean,
        repeatBypassEnabled: Boolean = true,
        isTemporarilyAllowed: (String) -> Boolean = { false },
        recentBlockedCount: (String) -> Int = { 0 },
        repeatThreshold: Int = REPEAT_CALL_THRESHOLD,
    ): Decision {
        if (!enabled || !canReadContacts) return Decision.ALLOW
        if (number == null) return Decision.BLOCK
        if (isInContacts(number)) return Decision.ALLOW
        if (repeatBypassEnabled) {
            if (isTemporarilyAllowed(number)) return Decision.ALLOW
            if (recentBlockedCount(number) >= repeatThreshold) {
                return Decision.ALLOW_AND_GRANT_TEMPORARY_BYPASS
            }
        }
        return Decision.BLOCK
    }

    /**
     * Fail-open: inactive or unable to read contacts -> allow. A hidden (null) number is not
     * in the contacts, so it is blocked.
     */
    fun shouldBlock(
        enabled: Boolean,
        canReadContacts: Boolean,
        number: String?,
        isInContacts: (String) -> Boolean,
    ): Boolean = evaluate(
        enabled = enabled,
        canReadContacts = canReadContacts,
        number = number,
        isInContacts = isInContacts,
        repeatBypassEnabled = false,
    ) == Decision.BLOCK
}
