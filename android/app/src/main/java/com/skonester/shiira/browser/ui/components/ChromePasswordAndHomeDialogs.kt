package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.PasswordCrypto
import com.skonester.shiira.browser.data.PendingPasswordCapture
import com.skonester.shiira.browser.data.WebAppManifestInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavePasswordBottomSheet(
    capture: PendingPasswordCapture,
    onDismiss: () -> Unit,
    onConfirmSave: (username: String, plainPassword: String) -> Unit,
    onNeverSave: () -> Unit = onDismiss
) {
    var username by remember(capture) { mutableStateOf(capture.username) }
    var password by remember(capture) { mutableStateOf(capture.plainPassword) }
    var showPassword by remember { mutableStateOf(false) }
    val displayHost = remember(capture.origin) {
        capture.origin.removePrefix("https://").removePrefix("http://")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("save_password_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (capture.isUpdate) {
                            stringResource(R.string.password_sheet_update_title_fmt, displayHost)
                        } else {
                            stringResource(R.string.password_sheet_save_title_fmt, displayHost)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.password_sheet_encrypted_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(stringResource(R.string.password_manager_username_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_password_username_input")
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.password_manager_password_label)) },
                singleLine = true,
                visualTransformation = if (showPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = stringResource(R.string.password_manager_reveal)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_password_password_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onNeverSave,
                    modifier = Modifier.testTag("save_password_never_site_button")
                ) {
                    Text(stringResource(R.string.password_sheet_never_site))
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("save_password_never_button")
                ) {
                    Text(stringResource(R.string.password_sheet_never))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (password.isNotBlank()) {
                            onConfirmSave(username.trim(), password)
                        }
                    },
                    modifier = Modifier.testTag("save_password_confirm_button")
                ) {
                    Text(
                        stringResource(
                            if (capture.isUpdate) R.string.password_sheet_update_action else R.string.save
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun PasswordFillSuggestionBar(
    credentials: List<CredentialEntity>,
    onSelectCredential: (username: String, plainPassword: String) -> Unit,
    onDismiss: () -> Unit,
    onOpenPasswordManager: (() -> Unit)? = null,
    onUseAnotherPassword: (() -> Unit)? = onOpenPasswordManager,
    modifier: Modifier = Modifier
) {
    if (credentials.isEmpty()) return
    val visibleSuggestions = remember(credentials) { credentials.take(3) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("password_fill_suggestion_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.password_fill_sheet_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("password_fill_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                visibleSuggestions.forEach { cred ->
                    val originHost = cred.origin.removePrefix("https://").removePrefix("http://")
                    val accountLabel = cred.username.ifBlank { originHost }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
                                if (plain != null) {
                                    onSelectCredential(cred.username, plain)
                                }
                            }
                            .testTag("password_fill_chip_${cred.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = accountLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = originHost,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = stringResource(R.string.password_fill_action_fill),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (onUseAnotherPassword != null || onOpenPasswordManager != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onUseAnotherPassword != null) {
                        TextButton(
                            onClick = onUseAnotherPassword,
                            modifier = Modifier.testTag("password_fill_use_another_button")
                        ) {
                            Text(stringResource(R.string.password_fill_use_another))
                        }
                    }
                    if (onOpenPasswordManager != null) {
                        TextButton(
                            onClick = onOpenPasswordManager,
                            modifier = Modifier.testTag("password_fill_open_manager_button")
                        ) {
                            Text(stringResource(R.string.password_fill_open_manager))
                        }
                    }
                }
            }
        }
    }
}

enum class HomeScreenPinMode {
    INSTALL_WEB_APP,
    CREATE_SHORTCUT
}

@Composable
fun AddToHomeScreenDialog(
    manifestInfo: WebAppManifestInfo,
    onDismiss: () -> Unit,
    onConfirmAdd: (label: String, startUrl: String, mode: HomeScreenPinMode) -> Unit
) {
    var shortcutLabel by remember(manifestInfo) {
        mutableStateOf(
            manifestInfo.shortName.ifBlank { manifestInfo.name }.take(30)
        )
    }
    var selectedMode by remember(manifestInfo) {
        mutableStateOf(
            if (manifestInfo.hasManifest) HomeScreenPinMode.INSTALL_WEB_APP else HomeScreenPinMode.CREATE_SHORTCUT
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AddToHomeScreen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(stringResource(R.string.add_to_home_screen))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SiteAvatar(
                        title = shortcutLabel.ifBlank { manifestInfo.name },
                        url = manifestInfo.startUrl,
                        size = 44.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = manifestInfo.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = manifestInfo.startUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (manifestInfo.hasManifest) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.add_to_home_manifest_detected),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = shortcutLabel,
                    onValueChange = { shortcutLabel = it.take(30) },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_to_home_name_input")
                )

                Text(
                    text = "Choose how to add",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                // Option 1: Install Web App (Standalone PWA mode)
                HomeScreenOptionCard(
                    title = "Install App",
                    subtitle = "Standalone fullscreen web app without browser bar",
                    selected = selectedMode == HomeScreenPinMode.INSTALL_WEB_APP,
                    badgeText = "APP",
                    pastel = ShiiraPastelPalette.Purple,
                    testTag = "add_to_home_option_install_app",
                    onClick = { selectedMode = HomeScreenPinMode.INSTALL_WEB_APP }
                )

                // Option 2: Create Shortcut (Standard browser tab link)
                HomeScreenOptionCard(
                    title = "Create Shortcut",
                    subtitle = "Quick link on Home screen & Quick Access",
                    selected = selectedMode == HomeScreenPinMode.CREATE_SHORTCUT,
                    badgeText = "LINK",
                    pastel = ShiiraPastelPalette.Mint,
                    testTag = "add_to_home_option_shortcut",
                    onClick = { selectedMode = HomeScreenPinMode.CREATE_SHORTCUT }
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        val cleanLabel = shortcutLabel.trim().ifBlank { manifestInfo.name }
                        onConfirmAdd(cleanLabel, manifestInfo.startUrl, HomeScreenPinMode.CREATE_SHORTCUT)
                    },
                    modifier = Modifier.testTag("add_to_home_shortcut_button")
                ) {
                    Text("Shortcut")
                }
                Button(
                    onClick = {
                        val cleanLabel = shortcutLabel.trim().ifBlank { manifestInfo.name }
                        onConfirmAdd(cleanLabel, manifestInfo.startUrl, selectedMode)
                    },
                    modifier = Modifier.testTag("add_to_home_confirm_button")
                ) {
                    Text(
                        if (selectedMode == HomeScreenPinMode.INSTALL_WEB_APP) "Install App" else "Add Shortcut"
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun HomeScreenOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    badgeText: String,
    pastel: ShiiraPastelPair,
    testTag: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        shape = shape,
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = pastel.container
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = pastel.onContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

