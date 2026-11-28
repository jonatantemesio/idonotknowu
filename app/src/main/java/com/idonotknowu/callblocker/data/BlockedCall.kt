package com.idonotknowu.callblocker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.idonotknowu.callblocker.BlockPolicy

@Entity(
    tableName = "blocked_calls",
    indices = [Index(value = ["normalizedNumber", "timestamp"])],
)
data class BlockedCall(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: String,
    val timestamp: Long,
    val normalizedNumber: String = BlockPolicy.normalizeNumber(number),
)
