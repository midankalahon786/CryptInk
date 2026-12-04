package com.cryptink.app.ui.feed

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cryptink.app.ui.components.JournalCard
import com.cryptink.app.ui.components.RecoverPassphraseSheet
import com.cryptink.app.ui.components.RecoveryKeyDisplayDialog
import com.cryptink.app.ui.components.UnlockBottomSheet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    onNavigateToEditor: (Long?) -> Unit,
    viewModel: FeedViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val snackbarHostState = remember { SnackbarHostState() }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbarMessage()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(context.contentResolver, uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(context.contentResolver, uri)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("CryptInk") },
                actions = {
                    if (state.isSessionAuthenticated) {
                        IconButton(onClick = viewModel::onLockAllTapped) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = "Lock Vault",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else if (state.entries.isNotEmpty()) {
                        IconButton(onClick = viewModel::onGlobalUnlockTapped) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Unlock All Entries"
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Vault Options")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (state.biometricStatus.isHardwareAvailable && state.isSessionAuthenticated) {
                                if (state.biometricStatus.isEnabled) {
                                    DropdownMenuItem(
                                        text = { Text("Disable Fingerprint Unlock") },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.disableBiometrics()
                                        }
                                    )
                                } else if (activity != null) {
                                    DropdownMenuItem(
                                        text = { Text("Enable Fingerprint Unlock") },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.enableBiometrics(activity)
                                        }
                                    )
                                }
                                HorizontalDivider()
                            }

                            DropdownMenuItem(
                                text = { Text("Export Encrypted Backup") },
                                enabled = state.entries.isNotEmpty(),
                                onClick = {
                                    menuExpanded = false
                                    val timestamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
                                        .format(Date())
                                    exportLauncher.launch("cryptink_backup_$timestamp.json")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import Encrypted Backup") },
                                onClick = {
                                    menuExpanded = false
                                    importLauncher.launch(arrayOf("application/json"))
                                }
                            )
                            if (state.isVaultInitialized) {
                                DropdownMenuItem(
                                    text = { Text("Recover Passphrase") },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.openRecoverySheet()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    viewModel.onNewEntryTapped { onNavigateToEditor(null) }
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Encrypted Entry")
            }
        }
    ) { innerPadding ->
        if (state.entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No entries yet. Tap + to write your first encrypted note.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = state.entries,
                    key = { it.id }
                ) { entry ->
                    JournalCard(
                        entry = entry,
                        onCardClick = { tapped ->
                            viewModel.onEntryTapped(tapped) { id ->
                                onNavigateToEditor(id)
                            }
                        },
                        onLockEntryClick = viewModel::onLockSingleEntryTapped
                    )
                }
            }
        }

        state.promptTarget?.let { target ->
            val isFirstSetup = (target as? UnlockPromptTarget.NewEntryCreation)?.isFirstTimeSetup == true
            val canUseBiometrics = !isFirstSetup &&
                    state.biometricStatus.isEnabled &&
                    !state.biometricStatus.isPassphraseReminderDue &&
                    activity != null

            val reminderText = if (
                !isFirstSetup &&
                state.biometricStatus.isEnabled &&
                state.biometricStatus.isPassphraseReminderDue
            ) {
                "Memory Check-In: It's been a while since you entered your master passphrase. Enter it once to keep your memory sharp and re-enable fingerprint unlock."
            } else {
                null
            }

            val (sheetTitle, sheetSubtitle, showScope) = when (target) {
                is UnlockPromptTarget.SingleEntry -> Triple(
                    "Decrypt Entry",
                    "Enter your passphrase to reveal this entry or unlock the full journal.",
                    true
                )
                UnlockPromptTarget.GlobalSession -> Triple(
                    "Unlock CryptInk",
                    "Enter your passphrase to reveal all entries for this session.",
                    false
                )
                is UnlockPromptTarget.NewEntryCreation -> if (target.isFirstTimeSetup) {
                    Triple(
                        "Create Master Passphrase",
                        "Set your master passphrase. A 24-character Recovery Key will be generated next in case you ever forget it.",
                        false
                    )
                } else {
                    Triple(
                        "Start Encrypted Session",
                        "Enter your master passphrase to encrypt and save your new entry.",
                        false
                    )
                }
            }

            UnlockBottomSheet(
                title = sheetTitle,
                subtitle = sheetSubtitle,
                showScopeSelector = showScope,
                isFirstTimeSetup = isFirstSetup,
                showBiometricButton = canUseBiometrics,
                passphraseReminderBanner = reminderText,
                isVerifying = state.isVerifying,
                errorMessage = state.promptError,
                onDismiss = viewModel::dismissPrompt,
                onBiometricClick = if (canUseBiometrics) {
                    { unlockAll ->
                        viewModel.unlockWithBiometrics(
                            activity = activity!!,
                            unlockAll = unlockAll,
                            onNewEntryAuthorized = { onNavigateToEditor(null) }
                        )
                    }
                } else {
                    null
                },
                onForgotPassphraseClick = if (!isFirstSetup) viewModel::openRecoverySheet else null,
                onConfirm = { password, unlockAll ->
                    viewModel.submitPassword(
                        password = password,
                        unlockAll = unlockAll,
                        onNewEntryAuthorized = { onNavigateToEditor(null) }
                    )
                }
            )
        }

        state.generatedRecoveryKey?.let { key ->
            RecoveryKeyDisplayDialog(
                recoveryKey = key,
                onConfirmedSaved = {
                    viewModel.onRecoveryKeySavedConfirmed {
                        onNavigateToEditor(null)
                    }
                }
            )
        }

        if (state.showRecoverySheet) {
            RecoverPassphraseSheet(
                isVerifying = state.isVerifying,
                errorMessage = state.recoveryError,
                onDismiss = viewModel::dismissRecoverySheet,
                onSubmitRecovery = viewModel::submitRecoveryReset
            )
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? {
    return when (this) {
        is FragmentActivity -> this
        is ContextWrapper -> baseContext.findFragmentActivity()
        else -> null
    }
}