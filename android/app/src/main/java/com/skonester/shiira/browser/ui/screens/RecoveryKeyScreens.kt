package com.skonester.shiira.browser.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.RecoveryKeyCrypto
import com.skonester.shiira.browser.data.VaultBadge
import com.skonester.shiira.browser.data.VaultSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class RecoveryFlowStep {
    EXPLAINER,
    SHOW_WORDS,
    CONFIRM_WORDS,
    NO_SCREEN_LOCK,
    BIOMETRIC_UNLOCK,
    DONE,
    UNLOCK_NEW_DEVICE,
    LOST_KEY
}

/**
 * Calm entry row card for Settings → Autofill and passwords (Part E1).
 * Uses neutral/tonal styling (never red error styling) for Off/Locked states.
 */
@Composable
internal fun RecoveryKeyEntryRow(
    snapshot: VaultSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeText = when (snapshot.badge) {
        VaultBadge.ON -> stringResource(R.string.recovery_key_badge_on)
        VaultBadge.LOCKED -> stringResource(R.string.recovery_key_badge_locked)
        VaultBadge.OFF -> stringResource(R.string.recovery_key_badge_off)
    }
    val subtitle = when (snapshot.badge) {
        VaultBadge.ON -> stringResource(R.string.recovery_key_subtitle_on)
        VaultBadge.LOCKED -> stringResource(R.string.recovery_key_subtitle_locked)
        VaultBadge.OFF -> stringResource(R.string.recovery_key_subtitle_off)
    }
    val badgeContainer = when (snapshot.badge) {
        VaultBadge.ON -> MaterialTheme.colorScheme.primaryContainer
        VaultBadge.LOCKED -> MaterialTheme.colorScheme.secondaryContainer
        VaultBadge.OFF -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val badgeContent = when (snapshot.badge) {
        VaultBadge.ON -> MaterialTheme.colorScheme.onPrimaryContainer
        VaultBadge.LOCKED -> MaterialTheme.colorScheme.onSecondaryContainer
        VaultBadge.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("recovery_key_entry_row")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.recovery_key_row_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeContainer
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeContent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Full 7-screen Recovery Key flow (Part E):
 * - Enforces `FLAG_SECURE` whenever recovery words are displayed or entered.
 * - Talks back `"word N of 24: ..."` for every grid cell.
 * - Auto-reflows from 4 columns to 2 columns at narrow widths (320dp) or large font scale.
 * - Copies with `EXTRA_IS_SENSITIVE` and clears clipboard automatically after 60 seconds.
 */
@Composable
internal fun RecoveryKeyFlowDialog(
    initialSnapshot: VaultSnapshot,
    onDismiss: () -> Unit,
    onCompleteSetup: (words: List<String>, enableBiometricUnlock: Boolean) -> Unit,
    onUnlockWithKey: (words: List<String>) -> Boolean,
    onKeepDeviceOnly: () -> Unit,
    onResetVault: () -> Unit,
    onRequestExportPlainCsv: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()

    var step by remember {
        mutableStateOf(
            when (initialSnapshot.badge) {
                VaultBadge.LOCKED -> RecoveryFlowStep.UNLOCK_NEW_DEVICE
                VaultBadge.ON -> RecoveryFlowStep.DONE
                VaultBadge.OFF -> RecoveryFlowStep.EXPLAINER
            }
        )
    }

    // Apply FLAG_SECURE while any recovery key screen is open (Part E).
    DisposableEffect(activity) {
        val window = activity?.window
        val hadSecure = window != null && (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (!hadSecure) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    var generatedWords by remember { mutableStateOf(RecoveryKeyCrypto.generateWords()) }
    var confirmIndices by remember { mutableStateOf(RecoveryKeyCrypto.pickConfirmationIndices()) }
    val confirmInputs = remember { mutableStateMapOf<Int, String>() }
    var confirmError by remember { mutableStateOf(false) }
    var biometricEnabled by remember { mutableStateOf(true) }
    var unlockText by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf(false) }
    var resetConfirmText by remember { mutableStateOf("") }

    val fileSavedMsg = stringResource(R.string.recovery_key_file_saved)
    val copiedMsg = stringResource(R.string.recovery_key_copied_toast)

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val content = buildString {
                appendLine("Shiira — Recovery Key")
                appendLine("Keep this file safe and offline. Only your devices can read it.")
                appendLine()
                generatedWords.forEachIndexed { idx, w ->
                    appendLine("${idx + 1}. $w")
                }
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(context, fileSavedMsg, Toast.LENGTH_SHORT).show()
        }
    }

    fun copyWordsWithAutoClear() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val formatted = RecoveryKeyCrypto.formatWords(generatedWords)
        val clip = ClipData.newPlainText("recovery_key", formatted)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        cm.setPrimaryClip(clip)
        Toast.makeText(context, copiedMsg, Toast.LENGTH_LONG).show()
        scope.launch {
            delay(60_000L)
            val current = cm.primaryClip?.getItemAt(0)?.text?.toString()
            if (current == formatted) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    cm.clearPrimaryClip()
                } else {
                    cm.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        }
    }

    BackHandler {
        when (step) {
            RecoveryFlowStep.SHOW_WORDS -> step = RecoveryFlowStep.EXPLAINER
            RecoveryFlowStep.CONFIRM_WORDS -> step = RecoveryFlowStep.SHOW_WORDS
            RecoveryFlowStep.BIOMETRIC_UNLOCK, RecoveryFlowStep.NO_SCREEN_LOCK -> step = RecoveryFlowStep.CONFIRM_WORDS
            RecoveryFlowStep.LOST_KEY -> step = RecoveryFlowStep.UNLOCK_NEW_DEVICE
            RecoveryFlowStep.EXPLAINER, RecoveryFlowStep.DONE, RecoveryFlowStep.UNLOCK_NEW_DEVICE -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("recovery_key_flow_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (step) {
                    RecoveryFlowStep.EXPLAINER -> {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_explainer_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_explainer_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.recovery_key_explainer_note),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Button(
                            onClick = {
                                generatedWords = RecoveryKeyCrypto.generateWords()
                                confirmIndices = RecoveryKeyCrypto.pickConfirmationIndices()
                                confirmInputs.clear()
                                confirmError = false
                                step = RecoveryFlowStep.SHOW_WORDS
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_start_create_button")
                        ) {
                            Text(stringResource(R.string.recovery_key_explainer_start))
                        }
                        OutlinedButton(
                            onClick = {
                                unlockText = ""
                                unlockError = false
                                step = RecoveryFlowStep.UNLOCK_NEW_DEVICE
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_have_key_button")
                        ) {
                            Text(stringResource(R.string.recovery_key_explainer_unlock))
                        }
                        TextButton(
                            onClick = {
                                onKeepDeviceOnly()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_skip_button")
                        ) {
                            Text(stringResource(R.string.recovery_key_explainer_skip))
                        }
                    }

                    RecoveryFlowStep.SHOW_WORDS -> {
                        Text(
                            text = stringResource(R.string.recovery_key_grid_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_grid_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        RecoveryWordGrid(words = generatedWords)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { copyWordsWithAutoClear() },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rk_copy_words_button")
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.recovery_key_copy_action))
                            }
                            OutlinedButton(
                                onClick = { saveFileLauncher.launch("shiira-recovery-key.txt") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rk_save_file_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.recovery_key_save_file_action))
                            }
                        }
                        Button(
                            onClick = { step = RecoveryFlowStep.CONFIRM_WORDS },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_saved_words_next_button")
                        ) {
                            Text(stringResource(R.string.recovery_key_grid_next))
                        }
                    }

                    RecoveryFlowStep.CONFIRM_WORDS -> {
                        Text(
                            text = stringResource(R.string.recovery_key_confirm_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_confirm_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        confirmIndices.forEach { idx ->
                            OutlinedTextField(
                                value = confirmInputs[idx].orEmpty(),
                                onValueChange = {
                                    confirmInputs[idx] = it.trim().lowercase()
                                    confirmError = false
                                },
                                label = { Text(stringResource(R.string.recovery_key_confirm_label_fmt, idx + 1)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("rk_confirm_input_${idx + 1}")
                            )
                        }
                        if (confirmError) {
                            Text(
                                text = stringResource(R.string.recovery_key_confirm_mismatch),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Button(
                            onClick = {
                                val allMatch = confirmIndices.all { idx ->
                                    confirmInputs[idx].orEmpty().trim().equals(generatedWords[idx], ignoreCase = true)
                                }
                                if (!allMatch) {
                                    confirmError = true
                                } else {
                                    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                                    step = if (km?.isDeviceSecure == true) {
                                        RecoveryFlowStep.BIOMETRIC_UNLOCK
                                    } else {
                                        RecoveryFlowStep.NO_SCREEN_LOCK
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_confirm_submit_button")
                        ) {
                            Text(stringResource(R.string.recovery_key_confirm_button))
                        }
                    }

                    RecoveryFlowStep.NO_SCREEN_LOCK -> {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_lock_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_lock_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.recovery_key_lock_open_settings))
                        }
                        OutlinedButton(
                            onClick = {
                                onCompleteSetup(generatedWords, false)
                                step = RecoveryFlowStep.DONE
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.recovery_key_finish_button))
                        }
                    }

                    RecoveryFlowStep.BIOMETRIC_UNLOCK -> {
                        Icon(
                            imageVector = Icons.Outlined.Fingerprint,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_bio_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_bio_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.recovery_key_bio_toggle),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = biometricEnabled,
                                onCheckedChange = { biometricEnabled = it },
                                modifier = Modifier.testTag("rk_biometric_toggle")
                            )
                        }
                        Button(
                            onClick = {
                                onCompleteSetup(generatedWords, biometricEnabled)
                                step = RecoveryFlowStep.DONE
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_finish_setup_button")
                        ) {
                            Text(stringResource(R.string.recovery_key_finish_button))
                        }
                    }

                    RecoveryFlowStep.DONE -> {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_done_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_done_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_done_close_button")
                        ) {
                            Text(stringResource(R.string.dialog_close_button))
                        }
                        TextButton(
                            onClick = { step = RecoveryFlowStep.LOST_KEY },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.recovery_key_lost_action))
                        }
                    }

                    RecoveryFlowStep.UNLOCK_NEW_DEVICE -> {
                        Text(
                            text = stringResource(R.string.recovery_key_unlock_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_unlock_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = unlockText,
                            onValueChange = {
                                unlockText = it
                                unlockError = false
                            },
                            label = { Text(stringResource(R.string.recovery_key_unlock_hint)) },
                            minLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_unlock_input")
                        )
                        if (unlockError) {
                            Text(
                                text = stringResource(R.string.recovery_key_unlock_error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Button(
                            onClick = {
                                val words = RecoveryKeyCrypto.normalizeWords(unlockText)
                                val ok = onUnlockWithKey(words)
                                if (ok) {
                                    step = RecoveryFlowStep.DONE
                                } else {
                                    unlockError = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_unlock_submit_button")
                        ) {
                            Text(stringResource(R.string.recovery_key_unlock_button))
                        }
                        TextButton(
                            onClick = {
                                resetConfirmText = ""
                                step = RecoveryFlowStep.LOST_KEY
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.recovery_key_lost_action))
                        }
                    }

                    RecoveryFlowStep.LOST_KEY -> {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_lost_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.recovery_key_lost_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onRequestExportPlainCsv,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.password_export_plain))
                        }
                        OutlinedButton(
                            onClick = {
                                onKeepDeviceOnly()
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.recovery_key_lost_keep_local))
                        }
                        OutlinedTextField(
                            value = resetConfirmText,
                            onValueChange = { resetConfirmText = it },
                            label = { Text(stringResource(R.string.recovery_key_lost_reset_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_reset_confirm_input")
                        )
                        Button(
                            onClick = {
                                onResetVault()
                                onDismiss()
                            },
                            enabled = resetConfirmText.trim().equals("RESET", ignoreCase = true),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rk_reset_confirm_button")
                        ) {
                            Text(stringResource(R.string.recovery_key_lost_reset_button))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecoveryWordGrid(words: List<String>) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 360.dp || fontScale >= 1.35f) 2 else 4
        val rows = words.chunked(columns)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEachIndexed { rowIdx, rowWords ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowWords.forEachIndexed { colIdx, word ->
                        val number = rowIdx * columns + colIdx + 1
                        val cd = stringResource(R.string.recovery_key_word_cd_fmt, number, word)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = cd }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                                Text(
                                    text = "$number",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = word,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    repeat(columns - rowWords.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
