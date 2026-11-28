package com.idonotknowu.callblocker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "temporary_allowed")
data class TemporaryAllowed(
    @PrimaryKey val normalizedNumber: String,
    val number: String,
    val allowedAt: Long,
    val expiresAt: Long,
)
