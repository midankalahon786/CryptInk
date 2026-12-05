package com.cryptink.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoverPassphraseSheet(
    isVerifying: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitRecovery: (recoveryKey: CharArray, newPassword: CharArray) -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    var recoveryKeyInput by remember { mutableStateOf("") }
    val newPasswordState = rememberTextFieldState()
    val confirmPasswordState = rememberTextFieldState()
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        sheetState.show()
    }

    fun submitReset() {
        if (recoveryKeyInput.isBlank() || newPasswordState.text.isEmpty() || isVerifying) return

        val p1 = newPasswordState.text
        val p2 = confirmPasswordState.text
        if (p1.length != p2.length || p1.indices.any { p1[it] != p2[it] }) {
            localError = "New passphrases do not match."
            return
        }

        localError = null
        val recChars = recoveryKeyInput.toCharArray()
        val passChars = CharArray(p1.length) { p1[it] }
        recoveryKeyInput = ""
        newPasswordState.clearText()
        confirmPasswordState.clearText()
        onSubmitRecovery(recChars, passChars)
    }

    val activeError = localError ?: errorMessage

    ModalBottomSheet(
        onDismissRequest = {
            if (!isVerifying) {
                newPasswordState.clearText()
                confirmPasswordState.clearText()
                onDismiss()
            }
        },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Recover Vault Access",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Enter your 24-character Recovery Key and choose a new passphrase.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = recoveryKeyInput,
                onValueChange = { recoveryKeyInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Recovery Key (XXXX-XXXX-...)") },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                enabled = !isVerifying
            )

            OutlinedSecureTextField(
                state = newPasswordState,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("New Secret Passphrase") },
                enabled = !isVerifying,
                textObfuscationMode = TextObfuscationMode.RevealLastTyped
            )

            OutlinedSecureTextField(
                state = confirmPasswordState,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Confirm New Passphrase") },
                enabled = !isVerifying,
                textObfuscationMode = TextObfuscationMode.RevealLastTyped,
                onKeyboardAction = { submitReset() }
            )

            if (activeError != null) {
                Text(
                    text = activeError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = { submitReset() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = recoveryKeyInput.isNotBlank() &&
                        newPasswordState.text.isNotEmpty() &&
                        confirmPasswordState.text.isNotEmpty() &&
                        !isVerifying
            ) {
                if (isVerifying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Reset Passphrase & Unlock")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}