package com.cryptink.app.ui.feed

import android.content.ContentResolver
import android.net.Uri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cryptink.app.core.crypto.KeySessionManager
import com.cryptink.app.core.crypto.VaultSessionState
import com.cryptink.app.data.repository.JournalRepository
import com.cryptink.app.domain.model.JournalEntry
import com.cryptink.app.domain.model.JournalFolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UnlockPromptTarget {
    data object GlobalSession : UnlockPromptTarget
    data class SingleEntry(val entryId: Long) : UnlockPromptTarget
    data class NewEntryCreation(val isFirstTimeSetup: Boolean) : UnlockPromptTarget
}

data class FeedUiState(
    val entries: List<JournalEntry> = emptyList(),
    val folders: List<JournalFolder> = emptyList(),
    val selectedFolderId: Long? = null, // null = All, -1L = Uncategorized, >0L = Folder ID
    val searchQuery: String = "",
    val isVaultInitialized: Boolean = false,
    val isSessionAuthenticated: Boolean = false,
    val isGlobalUnlock: Boolean = false,
    val biometricStatus: JournalRepository.BiometricStatus = JournalRepository.BiometricStatus(),
    val promptTarget: UnlockPromptTarget? = null,
    val isVerifying: Boolean = false,
    val promptError: String? = null,
    val generatedRecoveryKey: String? = null,
    val showRecoverySheet: Boolean = false,
    val showChangePassphraseSheet: Boolean = false,
    val changePassphraseError: String? = null,
    val recoveryError: String? = null,
    val snackbarMessage: String? = null
)

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val repository: JournalRepository,
    private val sessionManager: KeySessionManager
) : ViewModel() {

    private val _selectedFolderId = MutableStateFlow<Long?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _promptState = MutableStateFlow(PromptInternalState())
    private val _recoveryState = MutableStateFlow(RecoveryInternalState())
    private val _changePassphraseState = MutableStateFlow(ChangePassphraseInternalState())
    private val _snackbarMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<FeedUiState> = combine(
        repository.observeJournalFeed(),
        repository.observeFolders(),
        _selectedFolderId,
        _searchQuery,
        repository.observeIsVaultInitialized(),
        repository.observeBiometricStatus(),
        sessionManager.sessionState,
        _promptState,
        _recoveryState,
        _changePassphraseState,
        _snackbarMessage
    ) { flows ->
        @Suppress("UNCHECKED_CAST")
        val allEntries = flows[0] as List<JournalEntry>
        @Suppress("UNCHECKED_CAST")
        val folders = flows[1] as List<JournalFolder>
        val selectedFolder = flows[2] as Long?
        val rawQuery = flows[3] as String
        val isInitialized = flows[4] as Boolean
        val bioStatus = flows[5] as JournalRepository.BiometricStatus
        val session = flows[6] as VaultSessionState
        val prompt = flows[7] as PromptInternalState
        val recovery = flows[8] as RecoveryInternalState
        val changePass = flows[9] as ChangePassphraseInternalState
        val snackbar = flows[10] as String?

        // Wipe in-memory search query if the vault locks
        val activeQuery = if (session.isSessionAuthenticated) {
            rawQuery
        } else {
            if (rawQuery.isNotEmpty()) _searchQuery.value = ""
            ""
        }

        val validFolderId = when {
            selectedFolder == null || selectedFolder == -1L -> selectedFolder
            folders.any { it.id == selectedFolder } -> selectedFolder
            else -> null
        }

        val folderFiltered = when (validFolderId) {
            null -> allEntries
            -1L -> allEntries.filter { it.folderId == null }
            else -> allEntries.filter { it.folderId == validFolderId }
        }

        val trimmedQuery = activeQuery.trim()
        val finalEntries = if (trimmedQuery.isEmpty()) {
            folderFiltered
        } else {
            folderFiltered.filter { entry ->
                entry.isDecrypted && (
                        entry.title.contains(trimmedQuery, ignoreCase = true) ||
                                entry.body.contains(trimmedQuery, ignoreCase = true) ||
                                (entry.folderName?.contains(trimmedQuery, ignoreCase = true) == true)
                        )
            }
        }

        FeedUiState(
            entries = finalEntries,
            folders = folders,
            selectedFolderId = validFolderId,
            searchQuery = activeQuery,
            isVaultInitialized = isInitialized,
            isSessionAuthenticated = session.isSessionAuthenticated,
            isGlobalUnlock = session.isGlobalUnlock,
            biometricStatus = bioStatus,
            promptTarget = prompt.target,
            isVerifying = prompt.isVerifying || recovery.isVerifying || changePass.isVerifying,
            promptError = prompt.error,
            generatedRecoveryKey = recovery.generatedKey,
            showRecoverySheet = recovery.showSheet,
            showChangePassphraseSheet = changePass.showSheet,
            changePassphraseError = changePass.error,
            recoveryError = recovery.error,
            snackbarMessage = snackbar
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FeedUiState()
    )

    fun onSearchQueryChanged(query: String) {
        if (sessionManager.sessionState.value.isSessionAuthenticated) {
            _searchQuery.value = query
        }
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }

    fun selectFolder(folderId: Long?) {
        _selectedFolderId.value = folderId
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            repository.createFolder(name).fold(
                onSuccess = { newFolderId ->
                    _selectedFolderId.value = newFolderId
                    _snackbarMessage.value = "Folder created."
                },
                onFailure = { e ->
                    _snackbarMessage.value = e.message ?: "Could not create folder."
                }
            )
        }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch {
            repository.deleteFolder(folderId)
            if (_selectedFolderId.value == folderId) {
                _selectedFolderId.value = null
            }
            _snackbarMessage.value = "Folder deleted. Notes moved to Uncategorized."
        }
    }

    fun moveEntryToFolder(entryId: Long, folderId: Long?) {
        viewModelScope.launch {
            repository.moveEntryToFolder(entryId, folderId)
            _snackbarMessage.value = if (folderId == null) {
                "Moved to Uncategorized."
            } else {
                "Moved to folder."
            }
        }
    }

    fun deleteEntry(entryId: Long) {
        viewModelScope.launch {
            repository.deleteEntry(entryId)
            _snackbarMessage.value = "Entry deleted."
        }
    }

    fun onEntryTapped(entry: JournalEntry, onNavigateToEditor: (Long) -> Unit) {
        if (entry.isDecrypted) {
            onNavigateToEditor(entry.id)
            return
        }

        if (sessionManager.sessionState.value.isSessionAuthenticated) {
            sessionManager.revealAdditionalEntry(entry.id)
        } else {
            _promptState.update {
                PromptInternalState(target = UnlockPromptTarget.SingleEntry(entry.id))
            }
        }
    }

    fun onGlobalUnlockTapped() {
        _promptState.update {
            PromptInternalState(target = UnlockPromptTarget.GlobalSession)
        }
    }

    fun onNewEntryTapped(onNavigateToNewEditor: () -> Unit) {
        if (sessionManager.sessionState.value.isSessionAuthenticated) {
            onNavigateToNewEditor()
        } else {
            val needsSetup = !uiState.value.isVaultInitialized
            _promptState.update {
                PromptInternalState(
                    target = UnlockPromptTarget.NewEntryCreation(isFirstTimeSetup = needsSetup)
                )
            }
        }
    }

    fun onLockAllTapped() {
        _searchQuery.value = ""
        sessionManager.lockAll()
    }

    fun onLockSingleEntryTapped(entryId: Long) {
        sessionManager.lockEntry(entryId)
    }

    fun dismissPrompt() {
        _promptState.update { PromptInternalState() }
    }

    fun openRecoverySheet() {
        _promptState.update { PromptInternalState() }
        _recoveryState.update { RecoveryInternalState(showSheet = true) }
    }

    fun dismissRecoverySheet() {
        _recoveryState.update { RecoveryInternalState() }
    }

    fun onRecoveryKeySavedConfirmed(onNavigateToNewEditor: () -> Unit) {
        _recoveryState.update { it.copy(generatedKey = null) }
        onNavigateToNewEditor()
    }

    fun clearSnackbarMessage() {
        _snackbarMessage.value = null
    }

    fun enableBiometrics(activity: FragmentActivity) {
        viewModelScope.launch {
            repository.enableBiometricUnlock(activity).fold(
                onSuccess = {
                    _snackbarMessage.value = "Fingerprint unlock enabled."
                },
                onFailure = { e ->
                    _snackbarMessage.value = e.message ?: "Could not enable fingerprint unlock."
                }
            )
        }
    }

    fun disableBiometrics() {
        viewModelScope.launch {
            repository.disableBiometricUnlock()
            _snackbarMessage.value = "Fingerprint unlock disabled."
        }
    }

    fun unlockWithBiometrics(
        activity: FragmentActivity,
        unlockAll: Boolean,
        onNewEntryAuthorized: () -> Unit
    ) {
        val currentTarget = _promptState.value.target ?: return

        viewModelScope.launch {
            _promptState.update { it.copy(isVerifying = true, error = null) }

            val targetEntryId = (currentTarget as? UnlockPromptTarget.SingleEntry)?.entryId
            val shouldUnlockAll = when (currentTarget) {
                UnlockPromptTarget.GlobalSession -> true
                is UnlockPromptTarget.NewEntryCreation -> false
                is UnlockPromptTarget.SingleEntry -> unlockAll
            }

            repository.unlockWithBiometrics(
                activity = activity,
                targetEntryId = targetEntryId,
                unlockAll = shouldUnlockAll
            ).fold(
                onSuccess = {
                    _promptState.update { PromptInternalState() }
                    if (currentTarget is UnlockPromptTarget.NewEntryCreation) {
                        onNewEntryAuthorized()
                    }
                },
                onFailure = { e ->
                    _promptState.update {
                        it.copy(
                            isVerifying = false,
                            error = e.message ?: "Fingerprint authentication failed."
                        )
                    }
                }
            )
        }
    }

    fun submitPassword(
        password: CharArray,
        unlockAll: Boolean,
        onNewEntryAuthorized: () -> Unit
    ) {
        val currentTarget = _promptState.value.target ?: return

        viewModelScope.launch {
            _promptState.update { it.copy(isVerifying = true, error = null) }

            val isFirstSetup =
                (currentTarget as? UnlockPromptTarget.NewEntryCreation)?.isFirstTimeSetup == true

            if (isFirstSetup) {
                val initResult = repository.initializeVault(password)
                password.fill('\u0000')

                initResult.fold(
                    onSuccess = { recoveryKey ->
                        _promptState.update { PromptInternalState() }
                        _recoveryState.update {
                            RecoveryInternalState(generatedKey = recoveryKey)
                        }
                    },
                    onFailure = { throwable ->
                        _promptState.update {
                            it.copy(
                                isVerifying = false,
                                error = throwable.message ?: "Vault initialization failed"
                            )
                        }
                    }
                )
            } else {
                val targetEntryId = (currentTarget as? UnlockPromptTarget.SingleEntry)?.entryId
                val shouldUnlockAll = when (currentTarget) {
                    UnlockPromptTarget.GlobalSession -> true
                    is UnlockPromptTarget.NewEntryCreation -> false
                    is UnlockPromptTarget.SingleEntry -> unlockAll
                }

                val result = repository.verifyAndUnlock(
                    password = password,
                    targetEntryId = targetEntryId,
                    unlockAll = shouldUnlockAll
                )
                password.fill('\u0000')

                result.fold(
                    onSuccess = {
                        _promptState.update { PromptInternalState() }
                        if (currentTarget is UnlockPromptTarget.NewEntryCreation) {
                            onNewEntryAuthorized()
                        }
                    },
                    onFailure = { throwable ->
                        _promptState.update {
                            it.copy(
                                isVerifying = false,
                                error = throwable.message ?: "Decryption failed"
                            )
                        }
                    }
                )
            }
        }
    }

    fun submitRecoveryReset(recoveryKey: CharArray, newPassword: CharArray) {
        viewModelScope.launch {
            _recoveryState.update { it.copy(isVerifying = true, error = null) }

            val result = repository.recoverAndResetPassphrase(
                recoveryKey = recoveryKey,
                newPassword = newPassword
            )
            recoveryKey.fill('\u0000')
            newPassword.fill('\u0000')

            result.fold(
                onSuccess = {
                    _recoveryState.update { RecoveryInternalState() }
                    _snackbarMessage.value = "Passphrase reset and vault unlocked."
                },
                onFailure = { throwable ->
                    _recoveryState.update {
                        it.copy(
                            isVerifying = false,
                            error = throwable.message ?: "Recovery failed"
                        )
                    }
                }
            )
        }
    }

    fun openChangePassphraseSheet() {
        _promptState.update { PromptInternalState() }
        _changePassphraseState.update { ChangePassphraseInternalState(showSheet = true) }
    }

    fun dismissChangePassphraseSheet() {
        _changePassphraseState.update { ChangePassphraseInternalState() }
    }

    fun submitChangePassphrase(currentPassword: CharArray, newPassword: CharArray) {
        viewModelScope.launch {
            _changePassphraseState.update { it.copy(isVerifying = true, error = null) }

            val result = repository.changeMasterPassphrase(
                currentPassword = currentPassword,
                newPassword = newPassword
            )
            currentPassword.fill('\u0000')
            newPassword.fill('\u0000')

            result.fold(
                onSuccess = {
                    _changePassphraseState.update { ChangePassphraseInternalState() }
                    _snackbarMessage.value = "Master passphrase updated."
                },
                onFailure = { throwable ->
                    _changePassphraseState.update {
                        it.copy(
                            isVerifying = false,
                            error = throwable.message ?: "Could not update passphrase."
                        )
                    }
                }
            )
        }
    }

    fun exportBackupToUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.exportEncryptedBackupJson().fold(
                onSuccess = { json ->
                    try {
                        contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        }
                        _snackbarMessage.value = "Encrypted backup exported successfully."
                    } catch (e: Exception) {
                        _snackbarMessage.value = "Failed to write backup file."
                    }
                },
                onFailure = {
                    _snackbarMessage.value = "Failed to generate backup."
                }
            )
        }
    }

    fun importBackupFromUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val rawJson = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Empty file")

                repository.importEncryptedBackupJson(rawJson).fold(
                    onSuccess = { count ->
                        _snackbarMessage.value = if (count > 0) {
                            "Imported $count encrypted ${if (count == 1) "entry" else "entries"}."
                        } else {
                            "Backup already up to date (0 new entries)."
                        }
                    },
                    onFailure = { e ->
                        _snackbarMessage.value = e.message ?: "Invalid backup file."
                    }
                )
            } catch (e: Exception) {
                _snackbarMessage.value = "Could not read backup file."
            }
        }
    }

    private data class PromptInternalState(
        val target: UnlockPromptTarget? = null,
        val isVerifying: Boolean = false,
        val error: String? = null
    )

    private data class RecoveryInternalState(
        val showSheet: Boolean = false,
        val generatedKey: String? = null,
        val isVerifying: Boolean = false,
        val error: String? = null
    )

    private data class ChangePassphraseInternalState(
        val showSheet: Boolean = false,
        val isVerifying: Boolean = false,
        val error: String? = null
    )
}