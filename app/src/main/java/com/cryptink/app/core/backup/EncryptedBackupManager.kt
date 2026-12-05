package com.cryptink.app.core.backup

import com.cryptink.app.data.local.FolderEntity
import com.cryptink.app.data.local.JournalEntity
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EncryptedBackupManager @Inject constructor() {

    data class ParsedBackup(
        val folders: List<FolderEntity>,
        val entries: List<JournalEntity>
    )

    companion object {
        private const val SCHEMA_VERSION = 2
        private const val APP_IDENTIFIER = "CryptInk"
    }

    fun serializeToJson(
        folders: List<FolderEntity>,
        entries: List<JournalEntity>
    ): String {
        val root = JSONObject().apply {
            put("app", APP_IDENTIFIER)
            put("version", SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("folderCount", folders.size)
            put("entryCount", entries.size)
        }

        val foldersArray = JSONArray()
        folders.forEach { folder ->
            val obj = JSONObject().apply {
                put("id", folder.id)
                put("nameIv", folder.nameIv)
                put("encryptedName", folder.encryptedName)
                put("createdAt", folder.createdAt)
            }
            foldersArray.put(obj)
        }
        root.put("folders", foldersArray)

        val entriesArray = JSONArray()
        entries.forEach { entry ->
            val obj = JSONObject().apply {
                if (entry.folderId != null) {
                    put("folderId", entry.folderId)
                }
                put("createdAt", entry.createdAt)
                put("updatedAt", entry.updatedAt)
                put("salt", entry.salt)
                put("titleIv", entry.titleIv)
                put("encryptedTitle", entry.encryptedTitle)
                put("bodyIv", entry.bodyIv)
                put("encryptedBody", entry.encryptedBody)
            }
            entriesArray.put(obj)
        }
        root.put("entries", entriesArray)

        return root.toString(2)
    }

    fun parseFromJson(rawJson: String): ParsedBackup {
        val root = JSONObject(rawJson)
        val app = root.optString("app")
        require(app == APP_IDENTIFIER) { "Invalid backup file: unrecognized app header." }

        val version = root.optInt("version", 1)
        require(version in 1..SCHEMA_VERSION) { "Unsupported backup version: $version" }

        val folders = mutableListOf<FolderEntity>()
        val foldersArray = root.optJSONArray("folders")
        if (foldersArray != null) {
            for (i in 0 until foldersArray.length()) {
                val obj = foldersArray.getJSONObject(i)
                val nameIv = obj.getString("nameIv")
                val encryptedName = obj.getString("encryptedName")
                require(nameIv.isNotBlank() && encryptedName.isNotBlank()) {
                    "Corrupted encrypted folder at index $i"
                }
                folders.add(
                    FolderEntity(
                        id = obj.optLong("id", 0L),
                        nameIv = nameIv,
                        encryptedName = encryptedName,
                        createdAt = obj.getLong("createdAt")
                    )
                )
            }
        }

        val entriesArray = root.optJSONArray("entries")
            ?: throw IllegalArgumentException("Invalid backup file: missing entries array.")

        val entries = mutableListOf<JournalEntity>()
        for (i in 0 until entriesArray.length()) {
            val obj = entriesArray.getJSONObject(i)
            val titleIv = obj.getString("titleIv")
            val encryptedTitle = obj.getString("encryptedTitle")
            val bodyIv = obj.getString("bodyIv")
            val encryptedBody = obj.getString("encryptedBody")

            require(titleIv.isNotBlank() && encryptedTitle.isNotBlank()) {
                "Corrupted entry title at index $i"
            }
            require(bodyIv.isNotBlank() && encryptedBody.isNotBlank()) {
                "Corrupted entry body at index $i"
            }

            val rawFolderId = if (obj.has("folderId") && !obj.isNull("folderId")) {
                obj.getLong("folderId")
            } else {
                null
            }

            entries.add(
                JournalEntity(
                    id = 0,
                    folderId = rawFolderId,
                    createdAt = obj.getLong("createdAt"),
                    updatedAt = obj.optLong("updatedAt", obj.getLong("createdAt")),
                    salt = obj.optString("salt", ""),
                    titleIv = titleIv,
                    encryptedTitle = encryptedTitle,
                    bodyIv = bodyIv,
                    encryptedBody = encryptedBody
                )
            )
        }

        return ParsedBackup(folders = folders, entries = entries)
    }
}