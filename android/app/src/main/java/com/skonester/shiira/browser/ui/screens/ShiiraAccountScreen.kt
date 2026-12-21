package com.skonester.shiira.browser.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.ui.components.ShiiraAvatar
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.LocalExpressiveSurfacePastel
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.SecureGreen
import com.skonester.shiira.browser.ui.theme.SecureGreenDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiiraAccountScreen(
    accountState: ShiiraAccountState,
    bookmarksCount: Int,
    historyCount: Int,
    openTabsCount: Int,
    shortcutsCount: Int,
    downloadsCount: Int,
    onBack: () -> Unit,
    onSignIn: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onUpdateProfile: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onSignOut: () -> Unit,
    onUpdateSync: ((ShiiraAccountState) -> ShiiraAccountState) -> Unit,
    onSyncNow: () -> Unit,
    hasSyncPassphrase: Boolean = false,
    onSetSyncPassphrase: (String?) -> Unit = {},
    onHelpClick: (() -> Unit)? = null
) {
    BackHandler { onBack() }

    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showPassphraseDialog by remember { mutableStateOf(false) }
    val syncingBadge = stringResource(R.string.account_badge_syncing)
    val syncedBadge = stringResource(R.string.account_badge_synced)
    val pendingBadge = stringResource(R.string.account_badge_pending)
    val notSyncingBadge = stringResource(R.string.account_badge_not_syncing)
    val notSyncedYetLabel = stringResource(R.string.account_not_synced_yet)
    val activeAccent = MaterialTheme.colorScheme.primary

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides ShiiraPastelPalette.Blue) {
        Scaffold(
            containerColor = canvasBg,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .drawBehind {
                        drawAmbientSettingsCanvas(
                            isDark = isDark,
                            primaryPastel = ShiiraPastelPalette.Blue,
                            includeTopGradientWash = true
                        )
                    }
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "account_header") {
                    ExpressivePastelHeroHeader(
                        title = "Shiira account",
                        subtitle = stringResource(R.string.account_sign_in_subtitle),
                        icon = Icons.Outlined.Sync,
                        pastel = ShiiraPastelPalette.Blue,
                        onBack = onBack,
                        backButtonTestTag = "shiira_account_back",
                        inScrollableList = true
                    )
                }
                if (!accountState.isSignedIn) {
                    item(key = "sign_in_card") {
                        ShiiraSignInCard(onSignIn = onSignIn)
                    }
                } else {
                    // Hero Signed-In Profile + Sync Now Card
                    item(key = "signed_in_hero") {
                        val syncedColor = if (LocalIsDarkBrowserTheme.current) SecureGreenDark else SecureGreen
                        ExpressiveGroupedCard(index = 0, totalCount = 1) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ShiiraAvatar(
                                        avatarUrl = accountState.avatarUrl,
                                        avatarUpdatedAt = accountState.avatarUpdatedAt,
                                        initial = accountState.initialLetter,
                                        background = Color(accountState.avatarColorHex),
                                        size = 56.dp,
                                        fontSize = 24.sp
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = accountState.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = accountState.email,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (accountState.activeSyncCategoriesCount > 0) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                                                contentDescription = null,
                                                tint = if (accountState.activeSyncCategoriesCount > 0) syncedColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val syncText = when {
                                                accountState.isSyncing -> stringResource(R.string.account_syncing_with_shiira)
                                                accountState.activeSyncCategoriesCount == 0 -> stringResource(R.string.account_sync_paused_zero)
                                                accountState.lastSyncedAt > 0L -> stringResource(
                                                    R.string.account_synced_time_fmt,
                                                    accountState.activeSyncCategoriesCount,
                                                    UrlUtils.formatSyncTimestamp(accountState.lastSyncedAt)
                                                )
                                                else -> stringResource(
                                                    R.string.account_sync_active_fmt,
                                                    accountState.activeSyncCategoriesCount
                                                )
                                            }
                                            Text(
                                                text = syncText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (accountState.activeSyncCategoriesCount > 0) syncedColor else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(onClick = { showEditProfileDialog = true }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.cd_edit_profile),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = onSyncNow,
                                        enabled = !accountState.isSyncing,
                                        shape = RoundedCornerShape(22.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("shiira_sync_now_button")
                                    ) {
                                        if (accountState.isSyncing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Sync,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(
                                                if (accountState.isSyncing) R.string.account_syncing_button else R.string.account_sync_now
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = onSignOut,
                                        shape = RoundedCornerShape(22.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("shiira_sign_out_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.account_sign_out),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // The browser session exists because of the account, so the
                                // account site is always signed in already.
                                Spacer(modifier = Modifier.height(10.dp))
                                val context = LocalContext.current
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://accounts.bansify.com")
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("shiira_manage_account_button")
                                ) {
                                    Text(stringResource(R.string.account_manage_account_button))
                                }
                            }
                        }
                    }

                    // Manage what syncs
                    item(key = "sync_header") {
                        Spacer(modifier = Modifier.height(14.dp))
                        ExpressiveSettingsSectionTitle(stringResource(R.string.account_manage_sync_section))
                    }

                    item(key = "sync_master") {
                        val masterOn = accountState.effectiveSyncEverything
                        SyncSwitchRow(
                            index = 0,
                            totalCount = 6,
                            title = stringResource(R.string.account_sync_everything_title),
                            subtitle = stringResource(R.string.account_sync_everything_on_subtitle),
                            statusBadge = if (masterOn) {
                                stringResource(R.string.account_badge_all_on)
                            } else {
                                stringResource(R.string.account_badge_count_on_fmt, accountState.activeSyncCategoriesCount)
                            },
                            isActive = masterOn,
                            checked = masterOn,
                            enabled = true,
                            onCheckedChange = { enabled ->
                                onUpdateSync { it.withMasterSync(enabled) }
                            }
                        )
                    }

                    item(key = "sync_shortcuts") {
                        val active = accountState.effectiveShortcutsSync
                        val lastAt = accountState.lastSyncedShortcutsAt
                        val badge = when {
                            !active -> notSyncingBadge
                            accountState.isSyncing -> syncingBadge
                            lastAt > 0L -> syncedBadge
                            else -> pendingBadge
                        }
                        val lastLabel = when {
                            !active -> null
                            accountState.isSyncing -> null
                            lastAt > 0L -> stringResource(R.string.account_last_synced_fmt, UrlUtils.formatSyncTimestamp(lastAt))
                            else -> notSyncedYetLabel
                        }
                        SyncSwitchRow(
                            index = 1,
                            totalCount = 6,
                            title = stringResource(R.string.account_sync_shortcuts_title),
                            subtitle = stringResource(R.string.account_sync_shortcuts_subtitle),
                            statusBadge = badge,
                            isActive = active && lastAt > 0L && !accountState.isSyncing,
                            checked = active,
                            enabled = true,
                            lastSyncedLabel = lastLabel,
                            badgeTintOverride = when {
                                active && accountState.isSyncing -> activeAccent
                                active && lastAt <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> null
                            },
                            onCheckedChange = { enabled ->
                                onUpdateSync { it.withCategorySync(shortcuts = enabled) }
                            }
                        )
                    }

                    item(key = "sync_bookmarks") {
                        val active = accountState.effectiveBookmarksSync
                        val lastAt = accountState.lastSyncedBookmarksAt
                        val badge = when {
                            !active -> notSyncingBadge
                            accountState.isSyncing -> syncingBadge
                            lastAt > 0L -> syncedBadge
                            else -> pendingBadge
                        }
                        val lastLabel = when {
                            !active -> null
                            accountState.isSyncing -> null
                            lastAt > 0L -> stringResource(R.string.account_last_synced_fmt, UrlUtils.formatSyncTimestamp(lastAt))
                            else -> notSyncedYetLabel
                        }
                        SyncSwitchRow(
                            index = 2,
                            totalCount = 6,
                            title = stringResource(R.string.account_sync_bookmarks_title),
                            subtitle = stringResource(R.string.account_sync_bookmarks_subtitle),
                            statusBadge = badge,
                            isActive = active && lastAt > 0L && !accountState.isSyncing,
                            checked = active,
                            enabled = true,
                            lastSyncedLabel = lastLabel,
                            badgeTintOverride = when {
                                active && accountState.isSyncing -> activeAccent
                                active && lastAt <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> null
                            },
                            onCheckedChange = { enabled ->
                                onUpdateSync { it.withCategorySync(bookmarks = enabled) }
                            }
                        )
                    }

                    item(key = "sync_settings") {
                        val active = accountState.effectiveSettingsSync
                        val lastAt = accountState.lastSyncedSettingsAt
                        val badge = when {
                            !active -> notSyncingBadge
                            accountState.isSyncing -> syncingBadge
                            lastAt > 0L -> syncedBadge
                            else -> pendingBadge
                        }
                        val lastLabel = when {
                            !active -> null
                            accountState.isSyncing -> null
                            lastAt > 0L -> stringResource(R.string.account_last_synced_fmt, UrlUtils.formatSyncTimestamp(lastAt))
                            else -> notSyncedYetLabel
                        }
                        SyncSwitchRow(
                            index = 3,
                            totalCount = 6,
                            title = stringResource(R.string.account_sync_settings_title),
                            subtitle = stringResource(R.string.account_sync_settings_subtitle),
                            statusBadge = badge,
                            isActive = active && lastAt > 0L && !accountState.isSyncing,
                            checked = active,
                            enabled = true,
                            lastSyncedLabel = lastLabel,
                            badgeTintOverride = when {
                                active && accountState.isSyncing -> activeAccent
                                active && lastAt <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> null
                            },
                            onCheckedChange = { enabled ->
                                onUpdateSync { it.withCategorySync(settings = enabled) }
                            }
                        )
                    }

                    item(key = "sync_autofill") {
                        val active = accountState.effectiveAutofillSync
                        val lastAt = accountState.lastSyncedAutofillAt
                        val badge = when {
                            !active -> notSyncingBadge
                            !hasSyncPassphrase -> "Passphrase"
                            accountState.isSyncing -> syncingBadge
                            lastAt > 0L -> syncedBadge
                            else -> pendingBadge
                        }
                        val lastLabel = when {
                            !active -> null
                            !hasSyncPassphrase -> "Set a Sync Passphrase below to sync"
                            accountState.isSyncing -> null
                            lastAt > 0L -> stringResource(R.string.account_last_synced_fmt, UrlUtils.formatSyncTimestamp(lastAt))
                            else -> notSyncedYetLabel
                        }
                        SyncSwitchRow(
                            index = 4,
                            totalCount = 6,
                            title = stringResource(R.string.account_sync_autofill_title),
                            subtitle = stringResource(R.string.account_sync_autofill_subtitle),
                            statusBadge = badge,
                            isActive = active && hasSyncPassphrase && lastAt > 0L && !accountState.isSyncing,
                            checked = active,
                            enabled = true,
                            lastSyncedLabel = lastLabel,
                            badgeTintOverride = when {
                                active && !hasSyncPassphrase -> MaterialTheme.colorScheme.tertiary
                                active && accountState.isSyncing -> activeAccent
                                active && lastAt <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> null
                            },
                            onCheckedChange = { enabled ->
                                onUpdateSync { it.withCategorySync(autofill = enabled) }
                            }
                        )
                    }

                    item(key = "sync_passwords") {
                        val active = accountState.effectivePasswordsSync
                        val lastAt = accountState.lastSyncedPasswordsAt
                        val badge = when {
                            !active -> notSyncingBadge
                            accountState.isSyncing -> syncingBadge
                            lastAt > 0L -> syncedBadge
                            else -> pendingBadge
                        }
                        val lastLabel = when {
                            !active -> null
                            accountState.isSyncing -> null
                            lastAt > 0L -> stringResource(R.string.account_last_synced_fmt, UrlUtils.formatSyncTimestamp(lastAt))
                            else -> notSyncedYetLabel
                        }
                        SyncSwitchRow(
                            index = 5,
                            totalCount = 6,
                            title = stringResource(R.string.account_sync_passwords_title),
                            subtitle = stringResource(R.string.account_sync_passwords_subtitle),
                            statusBadge = badge,
                            isActive = active && lastAt > 0L && !accountState.isSyncing,
                            checked = active,
                            enabled = true,
                            lastSyncedLabel = lastLabel,
                            badgeTintOverride = when {
                                active && accountState.isSyncing -> activeAccent
                                active && lastAt <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> null
                            },
                            onCheckedChange = { enabled ->
                                onUpdateSync { it.withCategorySync(passwords = enabled) }
                            }
                        )
                    }

                    item(key = "sync_encryption_header") {
                        Spacer(modifier = Modifier.height(14.dp))
                        ExpressiveSettingsSectionTitle("End-to-end encryption")
                    }

                    item(key = "sync_passphrase_card") {
                        ExpressiveGroupedCard(index = 0, totalCount = 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasSyncPassphrase) {
                                            "Custom sync passphrase active"
                                        } else {
                                            "Sync passphrase (optional)"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (hasSyncPassphrase) {
                                            "Autofills, passwords, and settings are encrypted with your own zero-knowledge passphrase before leaving this device."
                                        } else {
                                            "Required to sync autofills. Add your own passphrase for zero-knowledge protection across devices."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FilledTonalButton(
                                    onClick = { showPassphraseDialog = true },
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.testTag("shiira_sync_passphrase_button")
                                ) {
                                    Text(if (hasSyncPassphrase) "Change" else "Set")
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(28.dp)) }
            }
        }
    }

    if (showEditProfileDialog) {
        EditShiiraProfileDialog(
            accountState = accountState,
            onDismiss = { showEditProfileDialog = false },
            onSave = { name, email, colorHex ->
                onUpdateProfile(name, email, colorHex)
                showEditProfileDialog = false
            }
        )
    }

    if (showPassphraseDialog) {
        var draft by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showPassphraseDialog = false },
            title = { Text("Sync Passphrase") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the same passphrase on all your devices to encrypt and decrypt synced autofills, passwords, and settings. Leave empty or tap Clear to revert to default account encryption (autofill sync requires a passphrase).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("shiira_sync_passphrase_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetSyncPassphrase(draft.trim().takeIf { it.isNotEmpty() })
                        showPassphraseDialog = false
                    },
                    modifier = Modifier.testTag("shiira_sync_passphrase_save")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row {
                    if (hasSyncPassphrase) {
                        TextButton(
                            onClick = {
                                onSetSyncPassphrase(null)
                                showPassphraseDialog = false
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                    TextButton(onClick = { showPassphraseDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        )
    }
}
