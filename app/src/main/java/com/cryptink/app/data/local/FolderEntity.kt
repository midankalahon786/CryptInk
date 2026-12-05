package com.cryptink.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nameIv: String,
    val encryptedName: String,
    val createdAt: Long
)