package com.cryptink.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vault_metadata")
data class VaultMetadataEntity(
    @PrimaryKey val id: Int = 1,
    val passwordSalt: String,
    val passwordWrapIv: String,
    val wrappedDekByPassword: String,
    val recoverySalt: String,
    val recoveryWrapIv: String,
    val wrappedDekByRecovery: String,
    // Biometric DEK wrapper (null when fingerprint unlock is disabled)
    val biometricWrapIv: String? = null,
    val wrappedDekByBiometric: String? = null,
    // Passphrase retention reminder tracking
    val lastPassphraseVerifiedAt: Long = System.currentTimeMillis(),
    val biometricUnlocksSincePassphrase: Int = 0
)