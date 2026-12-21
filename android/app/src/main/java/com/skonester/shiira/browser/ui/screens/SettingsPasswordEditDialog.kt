package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.PasswordCrypto
import com.skonester.shiira.browser.data.PasswordVaultHelpers
import com.skonester.shiira.browser.data.PasswordVaultHelpers.PasswordStrength

/**
 * Chrome / Bitwarden-style Add/Edit login dialog with built-in cryptographically strong
 * password generator and live entropy/strength bar.
 */
@Composable
internal fun PasswordEditDialog(
    current: CredentialEntity?,
    onDismiss: () -> Unit,
    onSave: (id: Long, origin: String, username: String, plainPassword: String) -> Unit
) {
    var originDraft by remember(current) { mutableStateOf(current?.origin ?: "https://") }
    var usernameDraft by remember(current) { mutableStateOf(current?.username.orEmpty()) }
    var passwordDraft by remember(current) {
        mutableStateOf(
            if (current != null) {
                PasswordCrypto.decrypt(current.passwordCipher, current.iv).orEmpty()
            } else {
                ""
            }
        )
    }
    var showPlain by remember { mutableStateOf(false) }
    var genLength by remember { mutableIntStateOf(20) }
    var includeSymbols by remember { mutableStateOf(true) }

    val strength = remember(passwordDraft) {
        PasswordVaultHelpers.evaluateStrength(passwordDraft)
    }
    val strengthColor = when (strength) {
        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
        PasswordStrength.FAIR -> MaterialTheme.colorScheme.tertiary
        PasswordStrength.STRONG -> MaterialTheme.colorScheme.primary
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (current == null) R.string.password_manager_add_title else R.string.password_manager_edit_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = originDraft,
                    onValueChange = { originDraft = it },
                    label = { Text(stringResource(R.string.field_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = usernameDraft,
                    onValueChange = { usernameDraft = it },
                    label = { Text(stringResource(R.string.password_manager_username_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passwordDraft,
                    onValueChange = { passwordDraft = it },
                    label = { Text(stringResource(R.string.password_manager_password_label)) },
                    singleLine = true,
                    visualTransformation = if (showPlain) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPlain = !showPlain }) {
                            Icon(
                                imageVector = if (showPlain) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(R.string.password_manager_reveal)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (passwordDraft.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { strength.score },
                            color = strengthColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                        Text(
                            text = "Strength: ${strength.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = strengthColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Built-in Password Generator card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Casino,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Password generator",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    passwordDraft = PasswordVaultHelpers.generateStrongPassword(
                                        length = genLength,
                                        includeDigits = true,
                                        includeSymbols = includeSymbols
                                    )
                                    showPlain = true
                                },
                                modifier = Modifier.testTag("password_generate_button")
                            ) {
                                Text("Generate")
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(16, 20, 24).forEach { len ->
                                FilterChip(
                                    selected = genLength == len,
                                    onClick = { genLength = len },
                                    label = { Text("$len") }
                                )
                            }
                            FilterChip(
                                selected = includeSymbols,
                                onClick = { includeSymbols = !includeSymbols },
                                label = { Text("!@#") }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (originDraft.isNotBlank() && passwordDraft.isNotBlank()) {
                        onSave(
                            current?.id ?: 0L,
                            originDraft.trim(),
                            usernameDraft.trim(),
                            passwordDraft
                        )
                    }
                },
                modifier = Modifier.testTag("password_save_dialog_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
