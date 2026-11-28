package com.idonotknowu.callblocker

import com.idonotknowu.callblocker.data.BlockedCall
import com.idonotknowu.callblocker.data.BlockedCallDao
import com.idonotknowu.callblocker.data.TemporaryAllowed
import com.idonotknowu.callblocker.data.TemporaryAllowedDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CallScreener(
    private val blockedCallDao: BlockedCallDao,
    private val temporaryAllowedDao: TemporaryAllowedDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val mutex: Mutex = Mutex(),
) {
    /**
     * Evaluates an incoming call, updates local persistence (blocked log or 24h temporary release),
     * and returns `true` when the call must be blocked.
     */
    suspend fun screen(
        enabled: Boolean,
        canReadContacts: Boolean,
        repeatBypassEnabled: Boolean,
        number: String?,
        isInContacts: (String) -> Boolean,
    ): Boolean = mutex.withLock {
        val now = clock()
        val normalized = number?.let { BlockPolicy.normalizeNumber(it) }
        var existingAllow: TemporaryAllowed? = null

        val decision = BlockPolicy.evaluate(
            enabled = enabled,
            canReadContacts = canReadContacts,
            number = number,
            isInContacts = isInContacts,
            repeatBypassEnabled = repeatBypassEnabled,
            isTemporarilyAllowed = {
                val entry = temporaryAllowedDao.find(normalized!!)
                existingAllow = entry
                entry != null && entry.expiresAt > now
            },
            recentBlockedCount = {
                val windowStart = now - BlockPolicy.REPEAT_WINDOW_MS
                val since = maxOf(windowStart, existingAllow?.allowedAt ?: 0L)
                blockedCallDao.countSince(normalized!!, since)
            },
        )

        when (decision) {
            BlockPolicy.Decision.ALLOW -> false
            BlockPolicy.Decision.ALLOW_AND_GRANT_TEMPORARY_BYPASS -> {
                if (number != null && normalized != null) {
                    temporaryAllowedDao.upsert(
                        TemporaryAllowed(
                            normalizedNumber = normalized,
                            number = number,
                            allowedAt = now,
                            expiresAt = now + BlockPolicy.TEMPORARY_ALLOW_DURATION_MS,
                        ),
                    )
                    temporaryAllowedDao.purgeExpiredBefore(now - BlockPolicy.REPEAT_WINDOW_MS)
                }
                false
            }
            BlockPolicy.Decision.BLOCK -> {
                blockedCallDao.insert(
                    BlockedCall(
                        number = number ?: "Desconhecido",
                        timestamp = now,
                        normalizedNumber = normalized ?: "",
                    ),
                )
                true
            }
        }
    }
}
