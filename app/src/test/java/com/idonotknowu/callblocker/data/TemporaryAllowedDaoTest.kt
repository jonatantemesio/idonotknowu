package com.idonotknowu.callblocker.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TemporaryAllowedDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: TemporaryAllowedDao

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = db.temporaryAllowedDao()
    }

    @After fun close() = db.close()

    @Test fun upsertsFindsRevokesAndPurges() = runBlocking {
        val entry = TemporaryAllowed(
            normalizedNumber = "11988887777",
            number = "+55 11 98888-7777",
            allowedAt = 1_000,
            expiresAt = 86_401_000,
        )
        dao.upsert(entry)
        assertEquals(entry, dao.find("11988887777"))
        assertEquals(listOf(entry), dao.observeAll().first())

        dao.revoke("11988887777", now = 2_000)
        val revoked = dao.find("11988887777")!!
        assertEquals(2_000, revoked.allowedAt)
        assertEquals(2_000, revoked.expiresAt)

        dao.purgeExpiredBefore(expiredBefore = 2_000)
        assertNull(dao.find("11988887777"))
    }
}
