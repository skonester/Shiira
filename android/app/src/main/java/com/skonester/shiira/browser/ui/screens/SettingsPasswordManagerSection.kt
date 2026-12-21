package com.skonester.shiira.browser.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.PasswordCrypto
import com.skonester.shiira.browser.data.PasswordVaultHelpers
import com.skonester.shiira.browser.data.PasswordVaultHelpers.PasswordStrength

private enum class VaultAuthAction { REVEAL, EDIT, COPY_PASSWORD }

@Composable
internal fun PasswordManagerSection(
    credentials: List<CredentialEntity>,
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit,
    onDeleteCredential: (Long) -> Unit,
    onDeleteAllCredentials: () -> Unit
) {
    val context = LocalContext.current
    val revealedPasswords = remember { mutableStateMapOf<Long, String>() }
    var searchQuery by remember { mutableStateOf("") }
    var showOnlyIssues by remember { mutableStateOf(false) }

    var pendingVaultAction by remember { mutableStateOf<Pair<VaultAuthAction, CredentialEntity>?>(null) }
    var editingCredential by remember { mutableStateOf<CredentialEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { revealedPasswords.clear() }
    }

    val health = remember(credentials) {
        val plainMap = credentials.mapNotNull { cred ->
            PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)?.let { cred.id to it }
        }.toMap()
        val reused = PasswordVaultHelpers.findReusedCredentialIds(plainMap)
        val weak = plainMap.filterValues {
            PasswordVaultHelpers.evaluateStrength(it) == PasswordStrength.WEAK
        }.keys
        weak to reused
    }
    val weakIds = health.first
    val reusedIds = health.second
    val totalIssueIds = remember(weakIds, reusedIds) { weakIds + reusedIds }

    val filtered = remember(credentials, searchQuery, showOnlyIssues, totalIssueIds) {
        val q = searchQuery.trim().lowercase()
        credentials.filter { cred ->
            val matchIssue = !showOnlyIssues || cred.id in totalIssueIds
            val matchQuery = q.isBlank() ||
                cred.origin.lowercase().contains(q) ||
                cred.username.lowercase().contains(q)
            matchIssue && matchQuery
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.origin } }

    val authTitle = stringResource(R.string.password_manager_auth_title)
    val authSubtitle = stringResource(R.string.password_manager_auth_subtitle)
    val copiedToast = stringResource(R.string.password_manager_username_copied)

    fun copySensitivePassword(secret: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText("password", secret).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
        }
        cm.setPrimaryClip(clip)
        Toast.makeText(context, "Password copied (clears in 60s)", Toast.LENGTH_SHORT).show()
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching {
                if (cm.primaryClipDescription?.label == "password") {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        cm.clearPrimaryClip()
                    } else {
                        cm.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            }
        }, 60_000L)
    }

    fun applyAuthorizedAction(action: VaultAuthAction, cred: CredentialEntity) {
        when (action) {
            VaultAuthAction.EDIT -> editingCredential = cred
            VaultAuthAction.REVEAL -> {
                PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)?.let { revealedPasswords[cred.id] = it }
            }
            VaultAuthAction.COPY_PASSWORD -> {
                PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)?.let(::copySensitivePassword)
            }
        }
    }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val action = pendingVaultAction
        pendingVaultAction = null
        if (result.resultCode == Activity.RESULT_OK && action != null) {
            applyAuthorizedAction(action = action.first, cred = action.second)
        }
    }

    fun requestAuthenticatedAccess(cred: CredentialEntity, action: VaultAuthAction) {
        if (action == VaultAuthAction.REVEAL && revealedPasswords.containsKey(cred.id)) {
            revealedPasswords.remove(cred.id)
            return
        }
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguardManager?.isDeviceSecure != true) {
            applyAuthorizedAction(action = action, cred = cred)
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = keyguardManager.createConfirmDeviceCredentialIntent(authTitle, authSubtitle)
        if (confirmIntent == null) {
            Toast.makeText(context, authSubtitle, Toast.LENGTH_SHORT).show()
            return
        }
        pendingVaultAction = action to cred
        runCatching { deviceCredentialLauncher.launch(confirmIntent) }.onFailure {
            pendingVaultAction = null
            Toast.makeText(context, authSubtitle, Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ExpressiveSettingsSectionTitle(stringResource(R.string.password_manager_section_title))
            }
            OutlinedButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("password_manager_add_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.password_manager_add_action))
            }
            if (credentials.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = { showDeleteAllConfirm = true },
                    modifier = Modifier.testTag("password_manager_delete_all_button")
                ) {
                    Text(
                        text = stringResource(R.string.clear_all),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (credentials.isNotEmpty() && totalIssueIds.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                onClick = { showOnlyIssues = !showOnlyIssues },
                shape = RoundedCornerShape(18.dp),
                color = if (showOnlyIssues) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("password_health_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Password health: ${totalIssueIds.size} to review",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${weakIds.size} weak · ${reusedIds.size} reused · ${if (showOnlyIssues) "Showing issues (tap to show all)" else "Tap to filter"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (credentials.size > 2) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search logins by site or username") },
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
                    .testTag("password_search_input")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (credentials.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.password_manager_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.password_manager_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (grouped.isEmpty()) {
            Text(
                text = "No logins match your filter.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
            )
        } else {
            grouped.entries.forEach { (origin, siteCreds) ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = origin.removePrefix("https://").removePrefix("http://"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        siteCreds.forEachIndexed { idx, cred ->
                            val isRevealed = revealedPasswords.containsKey(cred.id)
                            val passwordText = revealedPasswords[cred.id] ?: "••••••••••••"
                            val issueLabel = when {
                                cred.id in weakIds && cred.id in reusedIds -> "Weak & reused"
                                cred.id in weakIds -> "Weak password"
                                cred.id in reusedIds -> "Reused password"
                                else -> null
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("credential_item_${cred.id}")
                                    .padding(vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cred.username.ifBlank {
                                                stringResource(R.string.password_manager_no_username)
                                            },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = passwordText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isRevealed) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (issueLabel != null) {
                                            Text(
                                                text = issueLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("username", cred.username))
                                            Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("credential_copy_user_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = stringResource(R.string.password_manager_copy_username),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { requestAuthenticatedAccess(cred, VaultAuthAction.COPY_PASSWORD) },
                                        modifier = Modifier.testTag("credential_copy_password_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = "Copy password",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { requestAuthenticatedAccess(cred, VaultAuthAction.REVEAL) },
                                        modifier = Modifier.testTag("credential_reveal_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = stringResource(R.string.password_manager_reveal),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { requestAuthenticatedAccess(cred, VaultAuthAction.EDIT) },
                                        modifier = Modifier.testTag("credential_edit_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.edit),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            revealedPasswords.remove(cred.id)
                                            onDeleteCredential(cred.id)
                                        },
                                        modifier = Modifier.testTag("credential_delete_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.delete),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < siteCreds.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingCredential != null) {
        val current = editingCredential
        PasswordEditDialog(
            current = current,
            onDismiss = {
                showAddDialog = false
                editingCredential = null
            },
            onSave = { id, origin, username, plainPassword ->
                onSaveCredential(id, origin, username, plainPassword)
                if (current != null) revealedPasswords.remove(current.id)
                showAddDialog = false
                editingCredential = null
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text(stringResource(R.string.password_manager_delete_all_title)) },
            text = { Text(stringResource(R.string.password_manager_delete_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        revealedPasswords.clear()
                        onDeleteAllCredentials()
                        showDeleteAllConfirm = false
                    }
                ) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
