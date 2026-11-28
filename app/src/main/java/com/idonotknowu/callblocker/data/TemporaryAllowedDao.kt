package com.idonotknowu.callblocker.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TemporaryAllowedDao {
    @Upsert
    suspend fun upsert(entry: TemporaryAllowed)

    @Query("SELECT * FROM temporary_allowed WHERE normalizedNumber = :normalizedNumber LIMIT 1")
    suspend fun find(normalizedNumber: String): TemporaryAllowed?

    @Query("SELECT * FROM temporary_allowed ORDER BY expiresAt DESC")
    fun observeAll(): Flow<List<TemporaryAllowed>>

    @Query(
        "UPDATE temporary_allowed SET allowedAt = :now, expiresAt = :now " +
            "WHERE normalizedNumber = :normalizedNumber",
    )
    suspend fun revoke(normalizedNumber: String, now: Long)

    @Query("DELETE FROM temporary_allowed WHERE expiresAt <= :expiredBefore")
    suspend fun purgeExpiredBefore(expiredBefore: Long)
}
