package com.cryptink.app.data.repository

import androidx.fragment.app.FragmentActivity
import com.cryptink.app.core.backup.EncryptedBackupManager
import com.cryptink.app.core.crypto.CryptoManager
import com.cryptink.app.core.crypto.KeySessionManager
import com.cryptink.app.core.crypto.VaultSessionState
import com.cryptink.app.core.security.BiometricCryptoManager
import com.cryptink.app.data.local.JournalDao
import com.cryptink.app.data.local.JournalEntity
import com.cryptink.app.data.local.VaultMetadataDao
import com.cryptink.app.data.local.VaultMetadataEntity
import com.cryptink.app.domain.model.JournalEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.crypto.AEADBadTagException
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class JournalRepository @Inject constructor(
    private val journalDao: JournalDao,
    private val vaultMetadataDao: VaultMetadataDao,
    private val cryptoManager: CryptoManager,
    private val biometricCryptoManager: BiometricCryptoManager,
    private val sessionManager: KeySessionManager,
    private val backupManager: EncryptedBackupManager
) {

    companion object {
        private const val REMINDER_INTERVAL_MS = 7L * 24 * 60 * 60 * 1000 // 7 days
        private const val MAX_BIOMETRIC_UNLOCKS_BEFORE_CHECK = 10
    }

    data class BiometricStatus(
        val isHardwareAvailable: Boolean = false,
        val isEnabled: Boolean = false,
        val isPassphraseReminderDue: Boolean = false
    )

    fun observeIsVaultInitialized(): Flow<Boolean> = vaultMetadataDao.observeIsInitialized()

    /**
     * Emits journal entries in either scrambled Base64 form or decrypted plaintext
     * depending on the current in-memory session state.
     */
    fun observeJournalFeed(): Flow<List<JournalEntry>> {
        return combine(
            journalDao.observeAllEntries(),
            sessionManager.sessionState
        ) { entities, session ->
            mapEntitiesToUiModels(entities, session)
        }
    }

    fun observeBiometricStatus(): Flow<BiometricStatus> {
        return vaultMetadataDao.observeMetadata().map { metadata ->
            val hardwareOk = biometricCryptoManager.isBiometricHardwareAvailable()
            if (metadata?.wrappedDekByBiometric == null) {
                BiometricStatus(isHardwareAvailable = hardwareOk, isEnabled = false)
            } else {
                val elapsed = System.currentTimeMillis() - metadata.lastPassphraseVerifiedAt
                val reminderDue = elapsed >= REMINDER_INTERVAL_MS ||
                        metadata.biometricUnlocksSincePassphrase >= MAX_BIOMETRIC_UNLOCKS_BEFORE_CHECK

                BiometricStatus(
                    isHardwareAvailable = hardwareOk,
                    isEnabled = true,
                    isPassphraseReminderDue = reminderDue
                )
            }
        }
    }

    suspend fun enableBiometricUnlock(activity: FragmentActivity): Result<Unit> {
        val dek = sessionManager.sessionState.value.activeDek
            ?: return Result.failure(IllegalStateException("Unlock vault first to enable fingerprint."))
        val metadata = vaultMetadataDao.getMetadata()
            ?: return Result.failure(IllegalStateException("Vault not initialized."))

        return biometricCryptoManager.enrollAndWrapDek(activity, dek).map { (wrappedDek, iv) ->
            vaultMetadataDao.upsertMetadata(
                metadata.copy(
                    wrappedDekByBiometric = wrappedDek,
                    biometricWrapIv = iv,
                    lastPassphraseVerifiedAt = System.currentTimeMillis(),
                    biometricUnlocksSincePassphrase = 0
                )
            )
        }
    }

    suspend fun disableBiometricUnlock() {
        biometricCryptoManager.deleteKeystoreKey()
        val metadata = vaultMetadataDao.getMetadata() ?: return
        vaultMetadataDao.upsertMetadata(
            metadata.copy(
                wrappedDekByBiometric = null,
                biometricWrapIv = null,
                biometricUnlocksSincePassphrase = 0
            )
        )
    }

    suspend fun unlockWithBiometrics(
        activity: FragmentActivity,
        targetEntryId: Long?,
        unlockAll: Boolean
    ): Result<Unit> {
        val metadata = vaultMetadataDao.getMetadata()
            ?: return Result.failure(IllegalStateException("Vault not initialized."))
        val wrappedDek = metadata.wrappedDekByBiometric
        val iv = metadata.biometricWrapIv

        if (wrappedDek == null || iv == null) {
            return Result.failure(IllegalStateException("Fingerprint unlock is not enabled."))
        }

        return biometricCryptoManager.authenticateAndUnwrapDek(activity, wrappedDek, iv).map { dek ->
            vaultMetadataDao.upsertMetadata(
                metadata.copy(
                    biometricUnlocksSincePassphrase = metadata.biometricUnlocksSincePassphrase + 1
                )
            )
            if (unlockAll || targetEntryId == null) {
                sessionManager.unlockAll(dek)
            } else {
                sessionManager.unlockEntry(targetEntryId, dek)
            }
        }
    }

    private suspend fun mapEntitiesToUiModels(
        entities: List<JournalEntity>,
        session: VaultSessionState
    ): List<JournalEntry> = withContext(Dispatchers.Default) {
        val dek = session.activeDek ?: return@withContext entities.map { it.toLockedModel() }

        coroutineScope {
            entities.map { entity ->
                async {
                    if (session.isEntryUnlocked(entity.id)) {
                        decryptEntityOrFallback(entity, dek)
                    } else {
                        entity.toLockedModel()
                    }
                }
            }.awaitAll()
        }
    }

    private fun decryptEntityOrFallback(
        entity: JournalEntity,
        dek: SecretKey
    ): JournalEntry {
        return try {
            val plainTitle = cryptoManager.decrypt(entity.encryptedTitle, entity.titleIv, dek)
            val plainBody = cryptoManager.decrypt(entity.encryptedBody, entity.bodyIv, dek)

            JournalEntry(
                id = entity.id,
                title = plainTitle,
                body = plainBody,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                isDecrypted = true
            )
        } catch (e: Exception) {
            entity.toLockedModel()
        }
    }

    /**
     * First-Time Setup: Generates a 256-bit DEK and a 24-char Recovery Key, wraps the DEK
     * under both KEKs, stores metadata in Room, unlocks the session, and returns the Recovery Key.
     */
    suspend fun initializeVault(password: CharArray): Result<String> = withContext(Dispatchers.Default) {
        try {
            val dek = cryptoManager.generateDataEncryptionKey()
            val recoveryKeyChars = cryptoManager.generateRecoveryKey()

            val passwordSalt = cryptoManager.generateSalt()
            val passwordKek = cryptoManager.deriveKey(password, passwordSalt)
            val wrappedByPassword = cryptoManager.wrapDek(dek, passwordKek, passwordSalt)

            val recoverySalt = cryptoManager.generateSalt()
            val recoveryKek = cryptoManager.deriveKey(recoveryKeyChars, recoverySalt)
            val wrappedByRecovery = cryptoManager.wrapDek(dek, recoveryKek, recoverySalt)

            val metadata = VaultMetadataEntity(
                id = 1,
                passwordSalt = wrappedByPassword.salt,
                passwordWrapIv = wrappedByPassword.iv,
                wrappedDekByPassword = wrappedByPassword.cipherText,
                recoverySalt = wrappedByRecovery.salt,
                recoveryWrapIv = wrappedByRecovery.iv,
                wrappedDekByRecovery = wrappedByRecovery.cipherText
            )

            vaultMetadataDao.upsertMetadata(metadata)
            sessionManager.unlockAll(dek)

            val recoveryString = String(recoveryKeyChars)
            recoveryKeyChars.fill('\u0000')
            Result.success(recoveryString)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Unwraps the DEK using the user's passphrase, resets the passphrase reminder timer,
     * and unlocks either a single entry or the entire feed.
     */
    suspend fun verifyAndUnlock(
        password: CharArray,
        targetEntryId: Long?,
        unlockAll: Boolean
    ): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val metadata = vaultMetadataDao.getMetadata()
                ?: return@withContext Result.failure(IllegalStateException("Vault not initialized"))

            val saltBytes = cryptoManager.decodeBase64(metadata.passwordSalt)
            val passwordKek = cryptoManager.deriveKey(password, saltBytes)
            val dek = cryptoManager.unwrapDek(
                wrappedDekBase64 = metadata.wrappedDekByPassword,
                ivBase64 = metadata.passwordWrapIv,
                kek = passwordKek
            )

            vaultMetadataDao.upsertMetadata(
                metadata.copy(
                    lastPassphraseVerifiedAt = System.currentTimeMillis(),
                    biometricUnlocksSincePassphrase = 0
                )
            )

            if (unlockAll || targetEntryId == null) {
                sessionManager.unlockAll(dek)
            } else {
                sessionManager.unlockEntry(targetEntryId, dek)
            }

            Result.success(Unit)
        } catch (e: AEADBadTagException) {
            Result.failure(IllegalArgumentException("Incorrect passphrase", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Unwraps the DEK using the 24-character Recovery Key, re-wraps it with the new passphrase,
     * updates vault_metadata, resets the reminder timer, and unlocks the session.
     */
    suspend fun recoverAndResetPassphrase(
        recoveryKey: CharArray,
        newPassword: CharArray
    ): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val metadata = vaultMetadataDao.getMetadata()
                ?: return@withContext Result.failure(IllegalStateException("Vault not initialized"))

            val normalizedRecovery = String(recoveryKey)
                .trim()
                .uppercase()
                .toCharArray()

            val recoverySaltBytes = cryptoManager.decodeBase64(metadata.recoverySalt)
            val recoveryKek = cryptoManager.deriveKey(normalizedRecovery, recoverySaltBytes)
            normalizedRecovery.fill('\u0000')

            val dek = cryptoManager.unwrapDek(
                wrappedDekBase64 = metadata.wrappedDekByRecovery,
                ivBase64 = metadata.recoveryWrapIv,
                kek = recoveryKek
            )

            val newPasswordSalt = cryptoManager.generateSalt()
            val newPasswordKek = cryptoManager.deriveKey(newPassword, newPasswordSalt)
            val newWrappedByPassword = cryptoManager.wrapDek(dek, newPasswordKek, newPasswordSalt)

            val updatedMetadata = metadata.copy(
                passwordSalt = newWrappedByPassword.salt,
                passwordWrapIv = newWrappedByPassword.iv,
                wrappedDekByPassword = newWrappedByPassword.cipherText,
                lastPassphraseVerifiedAt = System.currentTimeMillis(),
                biometricUnlocksSincePassphrase = 0
            )

            vaultMetadataDao.upsertMetadata(updatedMetadata)
            sessionManager.unlockAll(dek)
            Result.success(Unit)
        } catch (e: AEADBadTagException) {
            Result.failure(IllegalArgumentException("Invalid recovery key", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Encrypts and inserts a new journal entry using the active session DEK.
     */
    suspend fun createEntry(
        title: String,
        body: String,
        dek: SecretKey
    ): Result<Long> = withContext(Dispatchers.Default) {
        try {
            val now = System.currentTimeMillis()
            val emptySalt = ByteArray(0)

            val encryptedTitlePayload = cryptoManager.encrypt(title, dek, emptySalt)
            val encryptedBodyPayload = cryptoManager.encrypt(body, dek, emptySalt)

            val entity = JournalEntity(
                createdAt = now,
                updatedAt = now,
                salt = "",
                titleIv = encryptedTitlePayload.iv,
                encryptedTitle = encryptedTitlePayload.cipherText,
                bodyIv = encryptedBodyPayload.iv,
                encryptedBody = encryptedBodyPayload.cipherText
            )

            val newId = journalDao.insertEntry(entity)
            sessionManager.revealAdditionalEntry(newId)
            Result.success(newId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Re-encrypts an edited entry with fresh IVs using the active session DEK.
     */
    suspend fun updateEntry(
        entryId: Long,
        newTitle: String,
        newBody: String,
        dek: SecretKey
    ): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val existing = journalDao.getEntryById(entryId)
                ?: return@withContext Result.failure(NoSuchElementException("Entry not found"))

            val emptySalt = ByteArray(0)
            val encryptedTitlePayload = cryptoManager.encrypt(newTitle, dek, emptySalt)
            val encryptedBodyPayload = cryptoManager.encrypt(newBody, dek, emptySalt)

            val updatedEntity = existing.copy(
                updatedAt = System.currentTimeMillis(),
                titleIv = encryptedTitlePayload.iv,
                encryptedTitle = encryptedTitlePayload.cipherText,
                bodyIv = encryptedBodyPayload.iv,
                encryptedBody = encryptedBodyPayload.cipherText
            )

            journalDao.updateEntry(updatedEntity)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDecryptedEntry(entryId: Long): JournalEntry? = withContext(Dispatchers.Default) {
        val entity = journalDao.getEntryById(entryId) ?: return@withContext null
        val dek = sessionManager.sessionState.value.activeDek
        if (dek != null && sessionManager.sessionState.value.isEntryUnlocked(entryId)) {
            decryptEntityOrFallback(entity, dek)
        } else {
            entity.toLockedModel()
        }
    }

    suspend fun exportEncryptedBackupJson(): Result<String> = withContext(Dispatchers.IO) {
        try {
            val entries = journalDao.getAllEntriesSnapshot()
            val json = backupManager.serializeToJson(entries)
            Result.success(json)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importEncryptedBackupJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val parsed = backupManager.parseFromJson(rawJson)
            val existingSignatures = journalDao.getAllEntriesSnapshot()
                .map { it.createdAt to it.titleIv }
                .toSet()

            val newEntries = parsed.filterNot { (it.createdAt to it.titleIv) in existingSignatures }
            if (newEntries.isNotEmpty()) {
                journalDao.insertEntries(newEntries)
            }
            Result.success(newEntries.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteEntry(entryId: Long) {
        val entity = journalDao.getEntryById(entryId) ?: return
        journalDao.deleteEntry(entity)
        sessionManager.lockEntry(entryId)
    }

    private fun JournalEntity.toLockedModel(): JournalEntry {
        return JournalEntry(
            id = id,
            title = encryptedTitle,
            body = encryptedBody,
            createdAt = createdAt,
            updatedAt = updatedAt,
            isDecrypted = false
        )
    }
}