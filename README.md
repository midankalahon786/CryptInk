# CryptInk 🌸🖋️🔐

**CryptInk** is a zero-knowledge, offline-first personal journal and diary app for Android built with Kotlin and Jetpack Compose, wrapped in a cozy, minimalist Sakura aesthetic.

Every entry is encrypted on-device before touching local storage. When opened normally, the app displays all journal entries in their raw, scrambled Base64 ciphertext form—revealing plaintext only in volatile memory after you authenticate via passphrase or fingerprint.

---

## ✨ Key Features

- **Scrambled by Default:** Opens directly to your journal feed without a blocking login screen, rendering all titles and bodies as unreadable Base64 ciphertext until unlocked.
- **Dual Unlock Modes (Shoulder-Surfing Protection):**
    - **Selective Unlock:** Tap a specific entry and authenticate to decrypt *only* that entry while keeping the rest of your feed scrambled.
    - **Global Session Unlock:** Unlock all entries at once for seamless reading and writing during an active session.
- **Envelope Encryption & 24-Character Recovery Key:**
    - Uses a 256-bit Data Encryption Key (DEK) wrapped independently by your Master Passphrase, a 24-character Recovery Key, and an optional hardware-backed Biometric Key.
    - Reset a forgotten passphrase anytime using your Recovery Key without losing existing journal entries.
- **Hardware-Backed Fingerprint Unlock + Memory Check-In:**
    - Protects the DEK inside **Android Keystore** (`BIOMETRIC_STRONG`), automatically invalidating the biometric key if device fingerprints change.
    - Includes a built-in **Passphrase Memory Check-In** every **7 days** or **10 biometric unlocks** so you never forget your master passphrase.
- **Encrypted JSON Backup & Restore:**
    - Export and import portable, zero-knowledge `.json` backups via Android's Storage Access Framework (SAF) with automatic duplicate detection—all while keeping entries encrypted at rest.
- **True Zero-Knowledge Storage & Session Hardening:**
    - Plaintext is never written to Room, SharedPreferences, logs, or device backups (`android:allowBackup="false"`).
    - Active encryption keys live strictly in volatile RAM (`StateFlow`) and are wiped immediately when locking or backgrounding the app (`ProcessLifecycleOwner`).
    - Screenshots and Recent Apps thumbnail previews are blocked via `WindowManager.LayoutParams.FLAG_SECURE`.
- **Minimalist Sakura Design:**
    - Custom daylight-washi and twilight-plum Material 3 color palettes, rounded stationery cards, an adaptive vector launcher icon (with Material You monochrome support), and an Android 12+ splash screen.

---

## 🛡️ Cryptographic Design

CryptInk relies on standard Java Cryptography Architecture (`javax.crypto`) and **Android Keystore** APIs built into the Android SDK (API 26+):

1. **Envelope Encryption Architecture:**
    - **Data Encryption Key (DEK):** A random 256-bit AES key encrypts all journal titles and bodies.
    - **Passphrase KEK (`PBKDF2WithHmacSHA256`):** Derives a 256-bit Key Encryption Key from your passphrase and a unique 16-byte random salt (`310,000+` iterations) to wrap the DEK.
    - **Recovery KEK (`PBKDF2WithHmacSHA256`):** Derives an independent 256-bit KEK from a 24-character cryptographic Recovery Key to wrap the same DEK.
    - **Biometric KEK (`AndroidKeyStore`):** Hardware-backed AES-256-GCM key requiring user biometric authentication (`setInvalidatedByBiometricEnrollment(true)`) to wrap and unwrap the DEK.
2. **Authenticated Encryption (`AES/GCM/NoPadding`):**
    - Encrypts every entry title and body using a fresh 12-byte random **Initialization Vector (IV)** on every save or edit.
    - Produces a 128-bit authentication tag; tampering with ciphertext or supplying an invalid passphrase/recovery key throws an `AEADBadTagException`.
3. **Storage Format:**
    - Wrapped DEKs, ciphertext, IVs, and salts are encoded as Base64 strings and persisted locally in Room alongside entry timestamps.

---

## 🏗️ Tech Stack & Architecture

- **Language:** Kotlin 2.1+
- **UI:** Jetpack Compose + Material 3 (Custom Sakura theme, Monospace typography for ciphertext states)
- **Architecture:** MVVM + Clean Architecture with unidirectional data flow (`StateFlow` & Kotlin `Flow`)
- **Database:** Room (KSP)
- **Dependency Injection:** Hilt
- **Security & Lifecycle:** `javax.crypto`, Android Keystore, `androidx.biometric`, `androidx.lifecycle.process`, `androidx.core:core-splashscreen`
- **Build & CI/CD:** R8/ProGuard minification, signed release builds, and GitHub Actions automated release workflow

### Project Structure

```text
com.cryptink.app/
├── core/
│   ├── backup/
│   │   └── EncryptedBackupManager.kt    # Zero-knowledge JSON backup serializer & parser
│   ├── crypto/
│   │   ├── CryptoManager.kt             # PBKDF2WithHmacSHA256 + AES-256-GCM + DEK wrapping
│   │   ├── EncryptedPayload.kt          # Data holder for Base64 cipherText, iv, and salt
│   │   └── KeySessionManager.kt         # In-memory StateFlow holding active DEK & unlock scope
│   └── security/
│       ├── AppLockObserver.kt           # Wipes in-memory DEK when app moves to background
│       └── BiometricCryptoManager.kt    # Android Keystore + BiometricPrompt DEK wrapper
├── data/
│   ├── local/
│   │   ├── CryptInkDatabase.kt          # Room database configuration
│   │   ├── JournalDao.kt                # Reactive queries returning Flow<List<JournalEntity>>
│   │   ├── JournalEntity.kt             # Encrypted journal schema (timestamps, iv, cipher fields)
│   │   ├── VaultMetadataDao.kt          # Queries for wrapped DEKs & check-in reminder state
│   │   └── VaultMetadataEntity.kt       # Envelope key metadata & passphrase check-in counters
│   └── repository/
│       └── JournalRepository.kt         # Coordinates encryption, biometrics, recovery & backups
├── domain/
│   └── model/
│       └── JournalEntry.kt              # UI/Domain model representing locked vs. unlocked state
├── di/
│   └── AppModule.kt                     # Hilt dependency bindings
└── ui/
    ├── components/                      # JournalCard, UnlockBottomSheet, Recovery sheets/dialogs
    ├── feed/                            # FeedScreen & FeedViewModel
    ├── editor/                          # EditorScreen & EditorViewModel
    └── theme/                           # Custom Sakura Color, Theme, and Typography