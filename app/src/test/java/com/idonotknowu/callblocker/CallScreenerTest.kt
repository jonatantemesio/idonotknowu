package com.idonotknowu.callblocker

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.idonotknowu.callblocker.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CallScreenerTest {
    private lateinit var db: AppDatabase
    private var now = 1_000_000L
    private lateinit var screener: CallScreener

    private val savedContacts = setOf("+5511999990000")
    private val minute = 60_000L
    private val hour = 60L * minute

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        screener = CallScreener(
            blockedCallDao = db.blockedCallDao(),
            temporaryAllowedDao = db.temporaryAllowedDao(),
            clock = { now },
        )
    }

    @After fun tearDown() = db.close()

    private suspend fun incoming(
        number: String? = "+5511888887777",
        repeatBypassEnabled: Boolean = true,
    ): Boolean = screener.screen(
        enabled = true,
        canReadContacts = true,
        repeatBypassEnabled = repeatBypassEnabled,
        number = number,
        isInContacts = { it in savedContacts },
    )

    @Test fun allowsFourthCallWithin15MinutesAndReturnsToBlockingAfter24Hours() = runBlocking {
        // 1st, 2nd, 3rd calls within 15 minutes are blocked
        assertTrue(incoming())
        now += 4 * minute
        assertTrue(incoming())
        now += 4 * minute
        assertTrue(incoming())
        assertEquals(3, db.blockedCallDao().observeAll().first().size)

        // 4th call within 15 minutes is allowed and grants 24h temporary release
        now += 2 * minute
        val unlockedAt = now
        assertFalse(incoming())
        assertEquals(3, db.blockedCallDao().observeAll().first().size)

        val temp = db.temporaryAllowedDao().find("5511888887777")
        assertNotNull(temp)
        assertEquals(unlockedAt + 24 * hour, temp!!.expiresAt)

        // Subsequent call 10 hours later is allowed and does NOT extend the 24h deadline
        now = unlockedAt + 10 * hour
        assertFalse(incoming())
        assertEquals(unlockedAt + 24 * hour, db.temporaryAllowedDao().find("5511888887777")!!.expiresAt)

        // 1 ms before 24h expires -> still allowed
        now = unlockedAt + 24 * hour - 1
        assertFalse(incoming())

        // After 24h -> returns to normal state (blocked again if still not saved in contacts)
        now = unlockedAt + 24 * hour
        assertTrue(incoming())
        assertEquals(4, db.blockedCallDao().observeAll().first().size)
    }

    @Test fun slidingWindowRequiresThreeBlockedCallsWithinLast15Minutes() = runBlocking {
        // Call 1 at t=0
        assertTrue(incoming())
        // Call 2 at t=10m
        now += 10 * minute
        assertTrue(incoming())
        // Call 3 at t=14m
        now += 4 * minute
        assertTrue(incoming())
        // Call 4 at t=16m -> Call 1 (t=0) fell outside the 15-minute window, only 2 recent calls
        now += 2 * minute
        assertTrue(incoming())
        // Call 5 at t=20m -> Calls at 10m, 14m, 16m are all within [5m, 20m] -> allowed!
        now += 4 * minute
        assertFalse(incoming())
    }

    @Test fun matchesSameNumberAcrossDifferentFormatting() = runBlocking {
        assertTrue(incoming("+55 (11) 88888-7777"))
        now += minute
        assertTrue(incoming("+5511888887777"))
        now += minute
        assertTrue(incoming("55 11 88888 7777"))
        now += minute
        assertFalse(incoming("+55-11-88888-7777"))
    }

    @Test fun hiddenNumbersAlwaysStayBlocked() = runBlocking {
        repeat(5) {
            assertTrue(incoming(number = null))
            now += minute
        }
        assertEquals(5, db.blockedCallDao().observeAll().first().size)
    }

    @Test fun manualRevokeImmediatelyBlocksAgainWithoutReunlockingFromOldAttempts() = runBlocking {
        assertTrue(incoming())
        now += minute
        assertTrue(incoming())
        now += minute
        assertTrue(incoming())
        now += minute
        // 4th call unlocks
        assertFalse(incoming())

        // User revokes early 1 minute later
        now += minute
        db.temporaryAllowedDao().revoke("5511888887777", now)

        // Calling again 1 minute after revocation must be blocked (count reset from revoke time)
        now += minute
        assertTrue(incoming())
    }

    @Test fun blocksFourthCallWhenRepeatBypassIsDisabled() = runBlocking {
        repeat(4) {
            assertTrue(incoming(repeatBypassEnabled = false))
            now += minute
        }
        assertEquals(4, db.blockedCallDao().observeAll().first().size)
    }

    @Test fun allowsSavedContactWithoutRecordingBlockedCall() = runBlocking {
        assertFalse(incoming(number = "+5511999990000"))
        assertTrue(db.blockedCallDao().observeAll().first().isEmpty())
    }
}
