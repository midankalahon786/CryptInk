package com.cryptink.app.core.crypto

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

data class VaultSessionState(
    val activeDek: SecretKey? = null,
    val isGlobalUnlock: Boolean = false,
    val unlockedEntryIds: Set<Long> = emptySet()
) {
    val isSessionAuthenticated: Boolean
        get() = activeDek != null

    fun isEntryUnlocked(entryId: Long): Boolean {
        return isSessionAuthenticated && (isGlobalUnlock || entryId in unlockedEntryIds)
    }
}

@Singleton
class KeySessionManager @Inject constructor() {

    private val _sessionState = MutableStateFlow(VaultSessionState())
    val sessionState: StateFlow<VaultSessionState> = _sessionState.asStateFlow()

    /**
     * Unlocks the entire journal feed for the active session.
     */
    fun unlockAll(dek: SecretKey) {
        _sessionState.value = VaultSessionState(
            activeDek = dek,
            isGlobalUnlock = true,
            unlockedEntryIds = emptySet()
        )
    }

    /**
     * Unlocks only a specific entry ID while keeping all other entries scrambled.
     */
    fun unlockEntry(entryId: Long, dek: SecretKey) {
        _sessionState.update { current ->
            current.copy(
                activeDek = dek,
                unlockedEntryIds = current.unlockedEntryIds + entryId
            )
        }
    }

    /**
     * Reveals an additional entry when the session already holds an active DEK in RAM.
     */
    fun revealAdditionalEntry(entryId: Long) {
        _sessionState.update { current ->
            if (!current.isSessionAuthenticated) return@update current
            current.copy(unlockedEntryIds = current.unlockedEntryIds + entryId)
        }
    }

    /**
     * Hides a single previously unlocked entry without locking the whole session.
     */
    fun lockEntry(entryId: Long) {
        _sessionState.update { current ->
            val remaining = current.unlockedEntryIds - entryId
            if (!current.isGlobalUnlock && remaining.isEmpty()) {
                VaultSessionState()
            } else {
                current.copy(unlockedEntryIds = remaining)
            }
        }
    }

    /**
     * Clears the in-memory DEK reference and resets all unlock states.
     */
    fun lockAll() {
        _sessionState.value = VaultSessionState()
    }
}