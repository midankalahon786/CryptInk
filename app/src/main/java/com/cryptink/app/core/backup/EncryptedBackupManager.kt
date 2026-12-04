package com.cryptink.app.core.backup

import com.cryptink.app.data.local.JournalEntity
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EncryptedBackupManager @Inject constructor() {

    companion object {
        private const val FORMAT_IDENTIFIER = "cryptink_encrypted_backup"
        private const val SCHEMA_VERSION = 1
    }

    fun serializeToJson(entities: List<JournalEntity>): String {
        val entriesArray = JSONArray()
        for (entity in entities) {
            val item = JSONObject().apply {
                put("createdAt", entity.createdAt)
                put("updatedAt", entity.updatedAt)
                put("salt", entity.salt)
                put("titleIv", entity.titleIv)
                put("encryptedTitle", entity.encryptedTitle)
                put("bodyIv", entity.bodyIv)
                put("encryptedBody", entity.encryptedBody)
            }
            entriesArray.put(item)
        }

        val root = JSONObject().apply {
            put("format", FORMAT_IDENTIFIER)
            put("version", SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("entryCount", entities.size)
            put("entries", entriesArray)
        }

        return root.toString(2)
    }

    fun parseFromJson(rawJson: String): List<JournalEntity> {
        val root = JSONObject(rawJson)
        val format = root.optString("format")
        require(format == FORMAT_IDENTIFIER) { "Invalid CryptInk backup file." }

        val entriesArray = root.getJSONArray("entries")
        val result = ArrayList<JournalEntity>(entriesArray.length())

        for (i in 0 until entriesArray.length()) {
            val item = entriesArray.getJSONObject(i)
            result.add(
                JournalEntity(
                    id = 0L, // Let Room auto-generate IDs to avoid primary-key collisions
                    createdAt = item.getLong("createdAt"),
                    updatedAt = item.getLong("updatedAt"),
                    salt = item.getString("salt"),
                    titleIv = item.getString("titleIv"),
                    encryptedTitle = item.getString("encryptedTitle"),
                    bodyIv = item.getString("bodyIv"),
                    encryptedBody = item.getString("encryptedBody")
                )
            )
        }

        return result
    }
}