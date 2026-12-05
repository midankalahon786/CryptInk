package com.cryptink.app.domain.model

data class JournalEntry(
    val id: Long,
    val folderId: Long? = null,
    val folderName: String? = null,
    val title: String,
    val body: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isDecrypted: Boolean
)