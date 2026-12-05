package com.cryptink.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePassphraseSheet(
    isVerifying: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitChange: (currentPassword: CharArray, newPassword: CharArray) -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val currentPasswordState = rememberTextFieldState()
    val newPasswordState = rememberTextFieldState()
    val confirmPasswordState = rememberTextFieldState()

    var passwordsVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        sheetState.show()
    }

    fun charSequencesMatch(a: CharSequence, b: CharSequence): Boolean {
        if (a.length != b.length) return false
        for (i in a.indices) {
            if (a[i] != b[i]) return false
        }
        return true
    }

    fun clearAllFields() {
        currentPasswordState.clearText()
        newPasswordState.clearText()
        confirmPasswordState.clearText()
    }

    fun submit() {
        if (isVerifying) return
        val currentText = currentPasswordState.text
        val newText = newPasswordState.text
        val confirmText = confirmPasswordState.text

        if (currentText.isEmpty() || newText.isEmpty()) return

        if (!charSequencesMatch(newText, confirmText)) {
            localError = "New passphrases do not match."
            return
        }

        if (charSequencesMatch(currentText, newText)) {
            localError = "New passphrase must be different from your current one."
            return
        }

        localError = null
        val currentChars = CharArray(currentText.length) { currentText[it] }
        val newChars = CharArray(newText.length) { newText[it] }
        clearAllFields()
        onSubmitChange(currentChars, newChars)
    }

    val activeError = localError ?: errorMessage
    val isSubmitEnabled = currentPasswordState.text.isNotEmpty() &&
            newPasswordState.text.isNotEmpty() &&
            confirmPasswordState.text.isNotEmpty() &&
            !isVerifying

    ModalBottomSheet(
        onDismissRequest = {
            if (!isVerifying) {
                clearAllFields()
                onDismiss()
            }
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Change Master Passphrase",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            Text(
                text = "Your entries, folders, and 24-character Recovery Key remain intact.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedSecureTextField(
                state = currentPasswordState,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                label = { Text("Current Passphrase") },
                enabled = !isVerifying,
                isError = activeError != null,
                textObfuscationMode = if (passwordsVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                },
                trailingIcon = {
                    IconButton(onClick = { passwordsVisible = !passwordsVisible }) {
                        Icon(
                            imageVector = if (passwordsVisible) {
                                Icons.Default.VisibilityOff
                            } else {
                                Icons.Default.Visibility
                            },
                            contentDescription = "Toggle password visibility"
                        )
                    }
                }
            )

            OutlinedSecureTextField(
                state = newPasswordState,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("New Passphrase") },
                enabled = !isVerifying,
                isError = activeError != null,
                textObfuscationMode = if (passwordsVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                }
            )

            OutlinedSecureTextField(
                state = confirmPasswordState,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Confirm New Passphrase") },
                enabled = !isVerifying,
                isError = activeError != null,
                textObfuscationMode = if (passwordsVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                },
                onKeyboardAction = { submit() }
            )

            if (activeError != null) {
                Text(
                    text = activeError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = { submit() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = isSubmitEnabled
            ) {
                if (isVerifying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Update Master Passphrase")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
