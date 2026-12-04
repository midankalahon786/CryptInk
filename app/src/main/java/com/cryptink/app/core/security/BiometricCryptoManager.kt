package com.cryptink.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.KeyStore
import java.util.Arrays
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Singleton
class BiometricCryptoManager @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "cryptink_biometric_dek_wrapper"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }

    fun isBiometricHardwareAvailable(): Boolean {
        val biometricManager = BiometricManager.from(context)
        return biometricManager.canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun deleteKeystoreKey() {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    /**
     * Prompts the user's fingerprint to encrypt (wrap) the active DEK using Android Keystore.
     * Returns Pair(wrappedDekBase64, ivBase64).
     */
    suspend fun enrollAndWrapDek(
        activity: FragmentActivity,
        dek: SecretKey
    ): Result<Pair<String, String>> {
        return try {
            deleteKeystoreKey()
            val keystoreKey = getOrCreateKeystoreKey()
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, keystoreKey)
            }

            val authedCipher = authenticateWithCryptoObject(
                activity = activity,
                title = "Enable Fingerprint Unlock",
                subtitle = "Confirm your fingerprint to protect your vault key",
                cryptoObject = BiometricPrompt.CryptoObject(cipher)
            )

            val dekBytes = dek.encoded
            val wrappedBytes = try {
                authedCipher.doFinal(dekBytes)
            } finally {
                Arrays.fill(dekBytes, 0.toByte())
            }

            val wrappedBase64 = Base64.getEncoder().encodeToString(wrappedBytes)
            val ivBase64 = Base64.getEncoder().encodeToString(authedCipher.iv)
            Result.success(wrappedBase64 to ivBase64)
        } catch (e: Exception) {
            deleteKeystoreKey()
            Result.failure(e)
        }
    }

    /**
     * Prompts the user's fingerprint to decrypt (unwrap) the stored DEK.
     */
    suspend fun authenticateAndUnwrapDek(
        activity: FragmentActivity,
        wrappedDekBase64: String,
        ivBase64: String
    ): Result<SecretKey> {
        return try {
            val keystoreKey = getOrCreateKeystoreKey()
            val iv = Base64.getDecoder().decode(ivBase64)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, keystoreKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            }

            val authedCipher = authenticateWithCryptoObject(
                activity = activity,
                title = "Unlock CryptInk",
                subtitle = "Touch the fingerprint sensor to decrypt your entries",
                cryptoObject = BiometricPrompt.CryptoObject(cipher)
            )

            val wrappedBytes = Base64.getDecoder().decode(wrappedDekBase64)
            val dekBytes = authedCipher.doFinal(wrappedBytes)
            val dek = try {
                SecretKeySpec(dekBytes, "AES")
            } finally {
                Arrays.fill(dekBytes, 0.toByte())
            }

            Result.success(dek)
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteKeystoreKey()
            Result.failure(
                IllegalStateException("Device fingerprints changed. Unlock with your passphrase to re-enable.")
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun authenticateWithCryptoObject(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        cryptoObject: BiometricPrompt.CryptoObject
    ): Cipher = suspendCancellableCoroutine { continuation ->
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val cipher = result.cryptoObject?.cipher
                    if (cipher != null && continuation.isActive) {
                        continuation.resume(cipher)
                    } else if (continuation.isActive) {
                        continuation.resumeWithException(IllegalStateException("Missing cipher from biometric result"))
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(IllegalStateException(errString.toString()))
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Use Passphrase")
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .build()

        prompt.authenticate(promptInfo, cryptoObject)
    }
}