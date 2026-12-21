package com.skonester.shiira.browser.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhonelinkSetup
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.CredentialCsvCodec
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.PasskeyCrypto
import com.skonester.shiira.browser.data.PasskeyEntity
import com.skonester.shiira.browser.data.PasswordCrypto
import com.skonester.shiira.browser.data.RecoveryKeyCrypto
import com.skonester.shiira.browser.data.RecoveryKeyDeviceStore
import com.skonester.shiira.browser.data.RoomPasskeyStore
import com.skonester.shiira.browser.data.VaultEvent
import com.skonester.shiira.browser.data.VaultStateMachine
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Houses Parts B, C1, C2 (never-save list), C4, C5, and E1 inside Settings → Autofill and passwords.
 */
@Composable
internal fun AutofillHardeningAndRecoverySection(
    settings: BrowserSettings,
    credentials: List<CredentialEntity>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = ShiiraTokens

    var vaultSnapshot by remember { mutableStateOf(RecoveryKeyDeviceStore.loadSnapshot(context)) }
    var showRecoveryFlow by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }
    var showPlainExportWarning by remember { mutableStateOf(false) }
    var plainExportConfirmText by remember { mutableStateOf("") }
    var savedPasskeys by remember { mutableStateOf<List<PasskeyEntity>>(emptyList()) }

    LaunchedEffect(context) {
        withContext(Dispatchers.IO) {
            val db = BrowserDatabase.getInstance(context.applicationContext)
            savedPasskeys = runCatching { db.browserDao().getAllPasskeys().first() }.getOrDefault(emptyList())
        }
    }

    val exportDoneMsg = stringResource(R.string.password_export_done)
    val exportFailMsg = stringResource(R.string.password_export_failed)
    val exportNeedsRkMsg = stringResource(R.string.password_export_needs_rk)
    val importFailMsg = stringResource(R.string.password_import_failed)
    val importSummaryFmt = stringResource(R.string.password_import_summary_fmt)
    val passkeyUnavailableMsg = stringResource(R.string.passkey_provider_row_unavailable)
    val passkeyDeletedMsg = stringResource(R.string.passkey_deleted)
    val recoveryKeyResetDoneMsg = stringResource(R.string.recovery_key_reset_done)

    val plainCsvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val rows = credentials.mapNotNull { c ->
                        val plain = PasswordCrypto.decrypt(c.passwordCipher, c.iv) ?: return@mapNotNull null
                        CredentialCsvCodec.PlainCredentialRow(
                            origin = c.origin,
                            username = c.username,
                            password = plain,
                            updatedAtMs = c.createdAt
                        )
                    }
                    val csv = CredentialCsvCodec.exportPlainCsv(rows)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            onShowSnackbar(if (ok) exportDoneMsg else exportFailMsg)
        }
    }

    val encryptedCsvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val words = withContext(Dispatchers.IO) {
                RecoveryKeyDeviceStore.loadUnwrappedWords(context)
            }
            if (words == null) {
                onShowSnackbar(exportNeedsRkMsg)
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val rows = credentials.mapNotNull { c ->
                        val plain = PasswordCrypto.decrypt(c.passwordCipher, c.iv) ?: return@mapNotNull null
                        CredentialCsvCodec.PlainCredentialRow(
                            origin = c.origin,
                            username = c.username,
                            password = plain,
                            updatedAtMs = c.createdAt
                        )
                    }
                    val blob = CredentialCsvCodec.exportEncryptedCsv(rows, words)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(blob.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            onShowSnackbar(if (ok) exportDoneMsg else exportFailMsg)
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImporting = true
        scope.launch {
            val summary = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    }.orEmpty()
                    if (raw.isBlank()) return@runCatching null

                    val existingKeys = credentials.associate { c ->
                        CredentialCsvCodec.dedupeKey(c.origin, c.username) to c.createdAt
                    }
                    val parsed = if (raw.trimStart().startsWith(RecoveryKeyCrypto.VAULT_BLOB_PREFIX)) {
                        val words = RecoveryKeyDeviceStore.loadUnwrappedWords(context) ?: return@runCatching null
                        CredentialCsvCodec.importEncryptedCsv(raw, words)
                    } else {
                        CredentialCsvCodec.importCsv(raw, existingKeysToTimestamp = existingKeys)
                    }
                    parsed
                }.getOrNull()
            }
            if (summary == null) {
                isImporting = false
                onShowSnackbar(importFailMsg)
            } else {
                withContext(Dispatchers.IO) {
                    val dao = BrowserDatabase.getInstance(context.applicationContext).browserDao()
                    summary.rows.forEach { row ->
                        val cleanOrigin = PasswordCrypto.extractOrigin(row.origin)
                        if (cleanOrigin.isBlank() || row.password.isBlank()) return@forEach
                        val encrypted = runCatching { PasswordCrypto.encrypt(row.password) }.getOrNull() ?: return@forEach
                        val existing = dao.getCredentialByOriginAndUsername(cleanOrigin, row.username)
                        if (existing != null) {
                            dao.updateCredential(
                                existing.copy(
                                    passwordCipher = encrypted.cipherBase64,
                                    iv = encrypted.ivBase64,
                                    createdAt = row.updatedAtMs
                                )
                            )
                        } else {
                            dao.insertCredential(
                                CredentialEntity(
                                    origin = cleanOrigin,
                                    username = row.username,
                                    passwordCipher = encrypted.cipherBase64,
                                    iv = encrypted.ivBase64,
                                    createdAt = row.updatedAtMs
                                )
                            )
                        }
                    }
                }
                isImporting = false
                onShowSnackbar(
                    String.format(
                        java.util.Locale.getDefault(),
                        importSummaryFmt,
                        summary.importedCount,
                        summary.updatedCount,
                        summary.skippedCount
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // E1: Sync & recovery key entry row (Off / On / Locked)
        RecoveryKeyEntryRow(
            snapshot = vaultSnapshot,
            onClick = { showRecoveryFlow = true }
        )

        // C1: Auto-save toggle (default OFF everywhere)
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.password_autosave_title),
            subtitle = stringResource(R.string.password_autosave_subtitle),
            checked = settings.autoSavePasswords,
            icon = Icons.Outlined.AutoMode,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoSavePasswords = enabled) } }
        )

        // C4: System-wide Android AutofillService chooser (independent of default browser role)
        Surface(
            onClick = {
                val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                }
            },
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("password_system_autofill_button")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhonelinkSetup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.password_system_autofill_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.password_system_autofill_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Part B + built-in GeckoView passkeys manager
        SettingsPasskeysSection(
            settings = settings,
            savedPasskeys = savedPasskeys,
            onUpdateSettings = onUpdateSettings,
            onDeletePasskey = { pk ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        PasskeyCrypto.deleteKey(pk.keystoreAlias)
                        val dao = BrowserDatabase.getInstance(context.applicationContext).browserDao()
                        RoomPasskeyStore(dao).delete(pk.id)
                    }
                    savedPasskeys = savedPasskeys.filterNot { it.id == pk.id }
                    onShowSnackbar(passkeyDeletedMsg)
                }
            },
            onShowSnackbar = onShowSnackbar
        )

        // C5: CSV Import / Export card
        ExpressiveSettingsSectionTitle(stringResource(R.string.password_import_export_title))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isImporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.password_import_progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { importCsvLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_import_csv_button")
                ) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.password_import_csv))
                }
                OutlinedButton(
                    onClick = {
                        if (vaultSnapshot.hasDeviceWrappedKey) {
                            encryptedCsvExportLauncher.launch("shiira-logins.csv.enc")
                        } else {
                            onShowSnackbar(exportNeedsRkMsg)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_export_encrypted_button")
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.password_export_encrypted))
                }
                TextButton(
                    onClick = {
                        plainExportConfirmText = ""
                        showPlainExportWarning = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_export_plain_button")
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.password_export_plain))
                }
            }
        }

        // C2: Never-save origins list
        if (settings.neverSavePasswordOrigins.isNotEmpty()) {
            ExpressiveSettingsSectionTitle(stringResource(R.string.password_never_save_section))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    settings.neverSavePasswordOrigins.sorted().forEach { origin ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = origin.removePrefix("https://").removePrefix("http://"),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onUpdateSettings { s ->
                                        s.copy(neverSavePasswordOrigins = s.neverSavePasswordOrigins - origin)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.delete)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPlainExportWarning) {
        AlertDialog(
            onDismissRequest = { showPlainExportWarning = false },
            title = { Text(stringResource(R.string.password_export_plain_warning_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.password_export_plain_warning_body))
                    OutlinedTextField(
                        value = plainExportConfirmText,
                        onValueChange = { plainExportConfirmText = it },
                        label = { Text(stringResource(R.string.password_export_plain_confirm_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = plainExportConfirmText.trim().equals("EXPORT", ignoreCase = true),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showPlainExportWarning = false
                        plainCsvExportLauncher.launch("shiira-logins.csv")
                    }
                ) {
                    Text(stringResource(R.string.password_export_plain))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPlainExportWarning = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showRecoveryFlow) {
        RecoveryKeyFlowDialog(
            initialSnapshot = vaultSnapshot,
            onDismiss = { showRecoveryFlow = false },
            onCompleteSetup = { words, enableBio ->
                scope.launch(Dispatchers.IO) {
                    val verifier = RecoveryKeyCrypto.createVerifier(words)
                    val next = VaultStateMachine.reduce(
                        vaultSnapshot,
                        VaultEvent.ConfirmKeyCreated(verifier = verifier, wrapOnThisDevice = enableBio)
                    )
                    RecoveryKeyDeviceStore.saveSnapshot(
                        context,
                        next,
                        wordsToWrap = if (enableBio) words else null
                    )
                    vaultSnapshot = next
                }
            },
            onUnlockWithKey = { words ->
                val verifier = vaultSnapshot.verifier
                val ok = if (verifier != null) {
                    RecoveryKeyCrypto.verifyWords(words, verifier)
                } else {
                    RecoveryKeyCrypto.validateWords(words)
                }
                if (ok) {
                    val next = VaultStateMachine.reduce(
                        vaultSnapshot,
                        VaultEvent.UnlockWithKey(keyVerified = true, wrapOnThisDevice = true)
                    ).let {
                        if (it.verifier == null) it.copy(verifier = RecoveryKeyCrypto.createVerifier(words)) else it
                    }
                    RecoveryKeyDeviceStore.saveSnapshot(context, next, wordsToWrap = words)
                    vaultSnapshot = next
                }
                ok
            },
            onKeepDeviceOnly = {
                val next = VaultStateMachine.reduce(vaultSnapshot, VaultEvent.KeepDeviceOnly)
                RecoveryKeyDeviceStore.saveSnapshot(context, next, wordsToWrap = null)
                vaultSnapshot = next
            },
            onResetVault = {
                val next = VaultStateMachine.reduce(vaultSnapshot, VaultEvent.ResetVault)
                RecoveryKeyDeviceStore.clearAll(context)
                RecoveryKeyDeviceStore.saveSnapshot(context, next, wordsToWrap = null)
                vaultSnapshot = next
                onShowSnackbar(recoveryKeyResetDoneMsg)
            },
            onRequestExportPlainCsv = {
                showRecoveryFlow = false
                plainExportConfirmText = ""
                showPlainExportWarning = true
            }
        )
    }
}
