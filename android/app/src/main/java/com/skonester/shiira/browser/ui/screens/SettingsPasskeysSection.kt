package com.skonester.shiira.browser.ui.screens

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.gecko.PasskeyVaultBridge
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.PasskeyCrypto
import com.skonester.shiira.browser.data.PasskeyEntity
import com.skonester.shiira.browser.data.PasskeyWebAuthnProtocol
import com.skonester.shiira.browser.data.PasswordVaultHelpers
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens

/**
 * Full Passkey management section (Chrome / Bitwarden parity):
 * - Built-in in-browser passkey vault switch (Android 8–16+, works on GitHub immediately)
 * - Android 14+ system Credential Provider launcher & readiness status
 * - Screen-lock check warning when device security is disabled
 * - Searchable passkey vault with detail inspector (algorithm, key health, sign count, copy ID, delete)
 */
@Composable
internal fun SettingsPasskeysSection(
    settings: BrowserSettings,
    savedPasskeys: List<PasskeyEntity>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onDeletePasskey: (PasskeyEntity) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val tokens = ShiiraTokens
    val isDeviceSecure = remember {
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true
    }
    var searchQuery by remember { mutableStateOf("") }
    var inspectingPasskey by remember { mutableStateOf<PasskeyEntity?>(null) }
    var confirmDeletePasskey by remember { mutableStateOf<PasskeyEntity?>(null) }

    val filteredPasskeys = remember(savedPasskeys, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) savedPasskeys
        else savedPasskeys.filter {
            it.rpId.lowercase().contains(q) ||
                it.rpName.lowercase().contains(q) ||
                it.userName.lowercase().contains(q) ||
                it.userDisplayName.lowercase().contains(q)
        }
    }

    val passkeyUnavailableMsg = stringResource(R.string.passkey_provider_row_unavailable)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ExpressiveSettingsSectionTitle(stringResource(R.string.passkey_provider_section_title))

        // Built-in GeckoView passkey vault toggle (works on GitHub & Android 8-16+)
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = "Built-in passkeys in Shiira",
            subtitle = "Create and sign in with passkeys directly on GitHub & websites (Android 8–16+).",
            checked = settings.builtInPasskeysEnabled,
            icon = Icons.Outlined.VpnKey,
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(builtInPasskeysEnabled = enabled) }
                PasskeyVaultBridge.setEnabled(enabled)
            }
        )

        if (!isDeviceSecure) {
            Surface(
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("passkey_screen_lock_warning")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Screen lock required for passkeys",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Tap to set a PIN, pattern, or fingerprint in Security settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // System-wide Android 14+ Credential Provider link
        Surface(
            onClick = {
                if (Build.VERSION.SDK_INT >= 34) {
                    val intent = Intent("android.settings.CREDENTIAL_PROVIDER")
                    runCatching { context.startActivity(intent) }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                    }
                } else {
                    onShowSnackbar(passkeyUnavailableMsg)
                }
            },
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("passkey_provider_settings_row")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.passkey_provider_row_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (Build.VERSION.SDK_INT >= 34) {
                            "Enable Shiira in Android Passwords, passkeys & autofill for all apps."
                        } else {
                            "System-wide mode needs Android 14+. Built-in browser passkeys work above."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (savedPasskeys.size > 2) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search passkeys by site or account") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("passkey_search_input")
            )
        }

        if (savedPasskeys.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No passkeys saved yet",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Create one on GitHub, Google, or webauthn.io and it will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (filteredPasskeys.isEmpty()) {
            Text(
                text = "No passkeys match \"$searchQuery\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
        } else {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    filteredPasskeys.forEachIndexed { idx, pk ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { inspectingPasskey = pk }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("passkey_row_${pk.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = pk.rpId.firstOrNull()?.uppercase() ?: "K",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pk.rpName.ifBlank { pk.rpId },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pk.userName.ifBlank { pk.rpId },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val lastUsed = PasswordVaultHelpers.formatCompactDate(
                                    if (pk.lastUsedAt > 0L) pk.lastUsedAt else pk.createdAt
                                )
                                Text(
                                    text = "${pk.rpId} · Used $lastUsed · #${pk.signCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { confirmDeletePasskey = pk },
                                modifier = Modifier.testTag("passkey_delete_${pk.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        if (idx < filteredPasskeys.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }
        }
    }

    inspectingPasskey?.let { pk ->
        val keyHealthy = remember(pk.keystoreAlias) { PasskeyCrypto.isKeyAvailable(pk.keystoreAlias) }
        AlertDialog(
            onDismissRequest = { inspectingPasskey = null },
            icon = { Icon(Icons.Outlined.Security, contentDescription = null) },
            title = { Text(pk.rpName.ifBlank { pk.rpId }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PasskeyDetailLine("Domain (RP ID)", pk.rpId) {
                        copyText(context, "RP ID", pk.rpId)
                        onShowSnackbar("Domain copied")
                    }
                    PasskeyDetailLine("Account", pk.userName.ifBlank { "—" })
                    if (pk.userDisplayName.isNotBlank() && pk.userDisplayName != pk.userName) {
                        PasskeyDetailLine("Display name", pk.userDisplayName)
                    }
                    PasskeyDetailLine("Algorithm", "ES256 (EC P-256 · Hardware-backed)")
                    PasskeyDetailLine(
                        "Key status",
                        if (keyHealthy) "Active in Android Keystore" else "Needs recreation (key removed)"
                    )
                    PasskeyDetailLine("Sign count", pk.signCount.toString())
                    PasskeyDetailLine("Created", PasswordVaultHelpers.formatCompactDate(pk.createdAt))
                    PasskeyDetailLine("Last used", PasswordVaultHelpers.formatCompactDate(pk.lastUsedAt))
                    PasskeyDetailLine(
                        "Credential ID",
                        PasskeyWebAuthnProtocol.shortCredentialPreview(pk.credentialId),
                        mono = true
                    ) {
                        copyText(context, "Credential ID", pk.credentialId)
                        onShowSnackbar("Credential ID copied")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingPasskey = null }) {
                    Text("Close")
                }
            },
            dismissButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        inspectingPasskey = null
                        confirmDeletePasskey = pk
                    }
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
        )
    }

    confirmDeletePasskey?.let { pk ->
        AlertDialog(
            onDismissRequest = { confirmDeletePasskey = null },
            title = { Text("Delete passkey?") },
            text = {
                Text(
                    "You won't be able to sign in to ${pk.rpId} with this passkey on this phone. Make sure you have another way to sign in."
                )
            },
            confirmButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmDeletePasskey = null
                        onDeletePasskey(pk)
                    }
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePasskey = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun PasskeyDetailLine(
    label: String,
    value: String,
    mono: Boolean = false,
    onCopy: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
            )
        }
        if (onCopy != null) {
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy $label",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
