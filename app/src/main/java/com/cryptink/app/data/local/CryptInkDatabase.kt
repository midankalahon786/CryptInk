package com.cryptink.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [JournalEntity::class, VaultMetadataEntity::class, FolderEntity::class],
    version = 4,
    exportSchema = false
)
abstract class CryptInkDatabase : RoomDatabase() {
    abstract fun journalDao(): JournalDao
    abstract fun vaultMetadataDao(): VaultMetadataDao

    abstract fun folderDao(): FolderDao
}