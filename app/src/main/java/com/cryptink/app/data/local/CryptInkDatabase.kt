package com.cryptink.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [JournalEntity::class, VaultMetadataEntity::class],
    version = 3,
    exportSchema = false
)
abstract class CryptInkDatabase : RoomDatabase() {
    abstract fun journalDao(): JournalDao
    abstract fun vaultMetadataDao(): VaultMetadataDao
}