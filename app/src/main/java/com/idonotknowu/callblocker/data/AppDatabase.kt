package com.idonotknowu.callblocker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [BlockedCall::class, TemporaryAllowed::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedCallDao(): BlockedCallDao
    abstract fun temporaryAllowedDao(): TemporaryAllowedDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE blocked_calls ADD COLUMN normalizedNumber TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_blocked_calls_normalizedNumber_timestamp " +
                        "ON blocked_calls(normalizedNumber, timestamp)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS temporary_allowed (" +
                        "normalizedNumber TEXT NOT NULL PRIMARY KEY, " +
                        "number TEXT NOT NULL, " +
                        "allowedAt INTEGER NOT NULL, " +
                        "expiresAt INTEGER NOT NULL)",
                )
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "callblocker.db",
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
