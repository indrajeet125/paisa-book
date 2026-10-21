package com.example.expensetracker.data.db

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File

/**
 * Before the one-time v1 → v2 migration, keeps an untouched copy of the old database next to it
 * (`<name>.v1.bak`) so the user's data can be recovered if anything goes wrong.
 */
internal object LegacyDatabaseBackup {

    private const val TAG = "LegacyDatabaseBackup"

    fun backupFileFor(dbFile: File): File = File(dbFile.parentFile, "${dbFile.name}.v1.bak")

    fun preserveV1Copy(dbFile: File) {
        if (!dbFile.exists()) return
        val backup = backupFileFor(dbFile)
        if (backup.exists()) return
        try {
            val version = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                // Fold any write-ahead log into the main file so a plain file copy is complete.
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                db.version
            }
            if (version == 1) dbFile.copyTo(backup)
        } catch (e: Exception) {
            // The migration itself is transactional; a missing safety copy must not block startup.
            Log.w(TAG, "Could not copy v1 database before migration", e)
        }
    }
}
