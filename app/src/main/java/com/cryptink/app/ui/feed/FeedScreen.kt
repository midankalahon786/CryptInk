package com.cryptink.app.ui.feed

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cryptink.app.domain.model.JournalEntry
import com.cryptink.app.domain.model.JournalFolder
import com.cryptink.app.ui.components.ChangePassphraseSheet
import com.cryptink.app.ui.components.JournalCard
import com.cryptink.app.ui.components.RecoverPassphraseSheet
import com.cryptink.app.ui.components.RecoveryKeyDisplayDialog
import com.cryptink.app.ui.components.UnlockBottomSheet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FeedScreen(
    onNavigateToEditor: (entryId: Long?, defaultFolderId: Long?) -> Unit,
    viewModel: FeedViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val snackbarHostState = remember { SnackbarHostState() }
    var menuExpanded by remember { mutableStateOf(false) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var entryToMove by remember { mutableStateOf<JournalEntry?>(null) }
    var entryToDelete by remember { mutableStateOf<JournalEntry?>(null) }
    var folderToDelete by remember { mutableStateOf<JournalFolder?>(null) }

    // Collapse search bar automatically when session locks
    LaunchedEffect(state.isSessionAuthenticated) {
        if (!state.isSessionAuthenticated) {
            isSearchExpanded = false
        }
    }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            searchFocusRequester.requestFocus()
        }
    }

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

    val activeNewEntryFolderId = state.selectedFolderId?.takeIf { it > 0L }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Spa,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "CryptInk",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                },
                actions = {
                    if (state.isSessionAuthenticated) {
                        IconButton(
                            onClick = {
                                if (isSearchExpanded) {
                                    viewModel.clearSearch()
                                    isSearchExpanded = false
                                } else {
                                    isSearchExpanded = true
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isSearchExpanded) Icons.Default.Close else Icons.Outlined.Search,
                                contentDescription = if (isSearchExpanded) "Close Search" else "Search Unlocked Notes",
                                tint = if (isSearchExpanded) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        IconButton(onClick = viewModel::onLockAllTapped) {
                            Icon(
                                imageVector = Icons.Outlined.LockOpen,
                                contentDescription = "Lock Vault",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else if (state.entries.isNotEmpty()) {
                        IconButton(onClick = viewModel::onGlobalUnlockTapped) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "Unlock All Entries",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Vault Options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            if (state.isSessionAuthenticated) {
                                DropdownMenuItem(
                                    text = { Text("New Folder") },
                                    onClick = {
                                        menuExpanded = false
                                        newFolderName = ""
                                        showCreateFolderDialog = true
                                    }
                                )
                            }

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
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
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
                                    text = { Text("Change Master Passphrase") },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.openChangePassphraseSheet()
                                    }
                                )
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
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 2.dp,
                    pressedElevation = 4.dp
                ),
                onClick = {
                    viewModel.onNewEntryTapped {
                        onNavigateToEditor(null, activeNewEntryFolderId)
                    }
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Encrypted Entry")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // In-Memory Plaintext Search Bar (Active Session Only)
            AnimatedVisibility(visible = isSearchExpanded && state.isSessionAuthenticated) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .focusRequester(searchFocusRequester),
                    placeholder = {
                        Text(
                            text = "Search unlocked notes & folders...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = if (state.searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = viewModel::clearSearch) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                )
            }

            // Encrypted Folder Filter Strip
            if (state.folders.isNotEmpty() || state.isSessionAuthenticated) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "all") {
                        FilterChip(
                            selected = state.selectedFolderId == null,
                            onClick = { viewModel.selectFolder(null) },
                            label = { Text("All") },
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    if (state.folders.isNotEmpty()) {
                        item(key = "uncategorized") {
                            FilterChip(
                                selected = state.selectedFolderId == -1L,
                                onClick = { viewModel.selectFolder(-1L) },
                                label = { Text("Uncategorized") },
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }

                    items(items = state.folders, key = { it.id }) { folder ->
                        val isSelected = state.selectedFolderId == folder.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.selectFolder(folder.id) },
                            shape = RoundedCornerShape(12.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = if (folder.isDecrypted) Icons.Outlined.Folder else Icons.Outlined.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (folder.isDecrypted) folder.name else folder.name.take(8),
                                    style = if (folder.isDecrypted) {
                                        MaterialTheme.typography.labelLarge
                                    } else {
                                        MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = if (isSelected && folder.isDecrypted) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Delete folder",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { folderToDelete = folder }
                                    )
                                }
                            } else {
                                null
                            }
                        )
                    }

                    if (state.isSessionAuthenticated) {
                        item(key = "new_folder") {
                            AssistChip(
                                onClick = {
                                    newFolderName = ""
                                    showCreateFolderDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CreateNewFolder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("Folder") }
                            )
                        }
                    }
                }
            }

            if (state.entries.isEmpty()) {
                val isSearching = state.searchQuery.isNotBlank()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.size(76.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isSearching) Icons.Outlined.SearchOff else Icons.Outlined.Spa,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = when {
                            isSearching -> "No matching unlocked notes"
                            state.selectedFolderId != null -> "No notes in this folder yet"
                            else -> "A quiet space for your thoughts"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when {
                            isSearching -> "Only decrypted entries in this session are searchable."
                            else -> "Tap + below to write a new encrypted note."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(
                        items = state.entries,
                        key = { it.id }
                    ) { entry ->
                        JournalCard(
                            entry = entry,
                            onCardClick = { tapped ->
                                viewModel.onEntryTapped(tapped) { id ->
                                    onNavigateToEditor(id, tapped.folderId)
                                }
                            },
                            onEditClick = { id -> onNavigateToEditor(id, entry.folderId) },
                            onMoveToFolderClick = { target -> entryToMove = target },
                            onDeleteClick = { target -> entryToDelete = target },
                            onLockEntryClick = viewModel::onLockSingleEntryTapped
                        )
                    }
                }
            }
        }

        // Create Folder Dialog
        if (showCreateFolderDialog) {
            AlertDialog(
                onDismissRequest = { showCreateFolderDialog = false },
                title = { Text("New Encrypted Folder") },
                text = {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("Folder name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (newFolderName.isNotBlank()) {
                                viewModel.createFolder(newFolderName)
                                showCreateFolderDialog = false
                            }
                        }
                    ) {
                        Text("Create")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateFolderDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Move Entry to Folder Dialog
        entryToMove?.let { targetEntry ->
            AlertDialog(
                onDismissRequest = { entryToMove = null },
                title = { Text("Move to Folder") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.moveEntryToFolder(targetEntry.id, null)
                                    entryToMove = null
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = targetEntry.folderId == null,
                                onClick = {
                                    viewModel.moveEntryToFolder(targetEntry.id, null)
                                    entryToMove = null
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Uncategorized")
                        }

                        state.folders.filter { it.isDecrypted }.forEach { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.moveEntryToFolder(targetEntry.id, folder.id)
                                        entryToMove = null
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = targetEntry.folderId == folder.id,
                                    onClick = {
                                        viewModel.moveEntryToFolder(targetEntry.id, folder.id)
                                        entryToMove = null
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(folder.name)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { entryToMove = null }) {
                        Text("Close")
                    }
                }
            )
        }

        // Delete Entry Confirmation Dialog
        entryToDelete?.let { targetEntry ->
            AlertDialog(
                onDismissRequest = { entryToDelete = null },
                title = { Text("Delete Entry?") },
                text = {
                    Text("This encrypted note will be permanently deleted from your device.")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteEntry(targetEntry.id)
                            entryToDelete = null
                        }
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { entryToDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Delete Folder Confirmation Dialog
        folderToDelete?.let { targetFolder ->
            AlertDialog(
                onDismissRequest = { folderToDelete = null },
                title = { Text("Delete \"${targetFolder.name}\"?") },
                text = {
                    Text("Your notes inside this folder will NOT be deleted—they will move to Uncategorized.")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteFolder(targetFolder.id)
                            folderToDelete = null
                        }
                    ) {
                        Text("Delete Folder", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { folderToDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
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
                            activity = activity,
                            unlockAll = unlockAll,
                            onNewEntryAuthorized = { onNavigateToEditor(null, activeNewEntryFolderId) }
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
                        onNewEntryAuthorized = { onNavigateToEditor(null, activeNewEntryFolderId) }
                    )
                }
            )
        }

        state.generatedRecoveryKey?.let { key ->
            RecoveryKeyDisplayDialog(
                recoveryKey = key,
                onConfirmedSaved = {
                    viewModel.onRecoveryKeySavedConfirmed {
                        onNavigateToEditor(null, activeNewEntryFolderId)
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

        if (state.showChangePassphraseSheet) {
            ChangePassphraseSheet(
                isVerifying = state.isVerifying,
                errorMessage = state.changePassphraseError,
                onDismiss = viewModel::dismissChangePassphraseSheet,
                onSubmitChange = viewModel::submitChangePassphrase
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