package com.idonotknowu.callblocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockPolicyTest {
    private val known = setOf("11999990000")
    private val lookup: (String) -> Boolean = { it in known }

    private fun decide(
        enabled: Boolean = true,
        canRead: Boolean = true,
        number: String? = "11888880000",
    ) = BlockPolicy.shouldBlock(enabled, canRead, number, lookup)

    @Test fun blocksUnknownNumber() = assertTrue(decide())

    @Test fun allowsSavedContact() = assertFalse(decide(number = "11999990000"))

    @Test fun blocksHiddenNumber() = assertTrue(decide(number = null))

    @Test fun allowsEverythingWhenDisabled() {
        assertFalse(decide(enabled = false))
        assertFalse(decide(enabled = false, number = null))
    }

    @Test fun failsOpenWithoutContactsPermission() {
        assertFalse(decide(canRead = false))
        assertFalse(decide(canRead = false, number = null))
    }

    @Test fun doesNotQueryContactsForHiddenNumberOrWhenInactive() {
        var calls = 0
        val counting: (String) -> Boolean = { calls++; false }
        BlockPolicy.shouldBlock(true, true, null, counting)
        BlockPolicy.shouldBlock(false, true, "1", counting)
        BlockPolicy.shouldBlock(true, false, "1", counting)
        assertEquals(0, calls)
    }

    @Test fun normalizesPhoneNumbers() {
        assertEquals("5511999990000", BlockPolicy.normalizeNumber("+55 (11) 99999-0000"))
        assertEquals("5511999990000", BlockPolicy.normalizeNumber("+5511999990000"))
        assertEquals("sip:user", BlockPolicy.normalizeNumber("  sip:user  "))
    }

    @Test fun blocksUntilThresholdAndGrantsBypassOnFourthCall() {
        for (count in 0..2) {
            val decision = BlockPolicy.evaluate(
                enabled = true,
                canReadContacts = true,
                number = "11888880000",
                isInContacts = lookup,
                recentBlockedCount = { count },
            )
            assertEquals(BlockPolicy.Decision.BLOCK, decision)
        }

        val fourth = BlockPolicy.evaluate(
            enabled = true,
            canReadContacts = true,
            number = "11888880000",
            isInContacts = lookup,
            recentBlockedCount = { 3 },
        )
        assertEquals(BlockPolicy.Decision.ALLOW_AND_GRANT_TEMPORARY_BYPASS, fourth)
    }

    @Test fun allowsWithoutRegrantingWhenAlreadyTemporarilyAllowed() {
        var recentQueries = 0
        val decision = BlockPolicy.evaluate(
            enabled = true,
            canReadContacts = true,
            number = "11888880000",
            isInContacts = lookup,
            isTemporarilyAllowed = { true },
            recentBlockedCount = { recentQueries++; 10 },
        )
        assertEquals(BlockPolicy.Decision.ALLOW, decision)
        assertEquals(0, recentQueries)
    }

    @Test fun hiddenNumberNeverTriggersRepeatBypass() {
        var bypassQueries = 0
        val decision = BlockPolicy.evaluate(
            enabled = true,
            canReadContacts = true,
            number = null,
            isInContacts = lookup,
            isTemporarilyAllowed = { bypassQueries++; true },
            recentBlockedCount = { bypassQueries++; 99 },
        )
        assertEquals(BlockPolicy.Decision.BLOCK, decision)
        assertEquals(0, bypassQueries)
    }

    @Test fun blocksOnFourthCallWhenRepeatBypassDisabled() {
        var bypassQueries = 0
        val decision = BlockPolicy.evaluate(
            enabled = true,
            canReadContacts = true,
            number = "11888880000",
            isInContacts = lookup,
            repeatBypassEnabled = false,
            isTemporarilyAllowed = { bypassQueries++; true },
            recentBlockedCount = { bypassQueries++; 5 },
        )
        assertEquals(BlockPolicy.Decision.BLOCK, decision)
        assertEquals(0, bypassQueries)
    }
}
