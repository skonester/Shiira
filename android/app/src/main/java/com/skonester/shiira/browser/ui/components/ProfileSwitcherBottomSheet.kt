package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.data.BrowserProfile
import com.skonester.shiira.browser.data.BrowserProfileStore
import com.skonester.shiira.browser.feedback.ShiiraFeedback

/**
 * Chrome-desktop-style unified Profile & Shiira Account sheet:
 * - Top card shows the active profile with its Shiira Account photo/name/email (if signed in)
 *   or custom local name + inline rename (if signed out), plus direct Account/Sign-in action.
 * - Middle list shows other completely isolated profiles (each with its own tabs, bookmarks,
 *   cookies, and independent Shiira Account session).
 * - Bottom "+ Add profile" lets the user either sign in with any Shiira Account (same or
 *   different) to create a new profile, or create a local profile with a custom name.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSwitcherBottomSheet(
    profiles: List<BrowserProfile>,
    activeProfile: BrowserProfile,
    profileAccounts: Map<String, ShiiraAccountState> = emptyMap(),
    onDismiss: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onCreateProfile: (name: String, colorHex: Long) -> Unit,
    onCreateProfileAndSignIn: (colorHex: Long) -> Unit,
    onRenameProfile: (profileId: String, newName: String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSignInActiveProfile: () -> Unit,
    onOpenAccountSettings: () -> Unit
) {
    var showCreateForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableLongStateOf(BrowserProfileStore.AVATAR_COLOR_OPTIONS.first()) }
    var isRenamingActive by remember(activeProfile.id) { mutableStateOf(false) }
    var renameDraft by remember(activeProfile.id, activeProfile.name) { mutableStateOf(activeProfile.name) }

    val activeAccount = profileAccounts[activeProfile.id] ?: ShiiraAccountState()
    val activeDisplayName = if (activeAccount.isSignedIn && activeAccount.displayName.isNotBlank()) {
        activeAccount.displayName
    } else {
        activeProfile.name
    }
    val otherProfiles = remember(profiles, activeProfile.id) {
        profiles.filterNot { it.id == activeProfile.id }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("profile_switcher_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Active Profile & Shiira Account Hero Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        RoundedCornerShape(24.dp)
                    )
                    .testTag("profile_active_hero_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileAvatarCircle(
                        profile = activeProfile,
                        account = activeAccount,
                        size = 60.dp,
                        fontSize = 22.sp
                    )

                    if (isRenamingActive && !activeAccount.isSignedIn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = renameDraft,
                                onValueChange = { renameDraft = it.take(28) },
                                label = { Text("Profile name") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_rename_input")
                            )
                            Button(
                                onClick = {
                                    val clean = renameDraft.trim()
                                    if (clean.isNotBlank()) {
                                        onRenameProfile(activeProfile.id, clean)
                                    }
                                    isRenamingActive = false
                                },
                                enabled = renameDraft.trim().isNotBlank(),
                                modifier = Modifier.testTag("profile_rename_save_button")
                            ) {
                                Text("Save")
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = activeDisplayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!activeAccount.isSignedIn) {
                                    IconButton(
                                        onClick = {
                                            renameDraft = activeProfile.name
                                            isRenamingActive = true
                                        },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("profile_rename_active_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Rename profile",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            if (activeAccount.isSignedIn) {
                                Text(
                                    text = activeAccount.email.ifBlank { "Signed in with Shiira Account" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.padding(top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudDone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Sync & Shiira Account active for this profile",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            } else {
                                Text(
                                    text = "Local profile · Not signed in",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (activeAccount.isSignedIn) {
                        FilledTonalButton(
                            onClick = {
                                ShiiraFeedback.click()
                                onDismiss()
                                onOpenAccountSettings()
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_sheet_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ManageAccounts,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Manage devices", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Button(
                            onClick = {
                                ShiiraFeedback.click()
                                onDismiss()
                                onSignInActiveProfile()
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_sheet_signin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pair devices", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 2. Other Profiles List (each fully isolated with its own Shiira account & data)
            if (otherProfiles.isNotEmpty()) {
                Text(
                    text = "Other profiles",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                )

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        otherProfiles.forEachIndexed { idx, profile ->
                            val account = profileAccounts[profile.id] ?: ShiiraAccountState()
                            val rowName = if (account.isSignedIn && account.displayName.isNotBlank()) {
                                account.displayName
                            } else {
                                profile.name
                            }
                            val rowSubtitle = if (account.isSignedIn) {
                                account.email.ifBlank { "Shiira Account" }
                            } else {
                                "Local profile"
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        ShiiraFeedback.selection()
                                        onSelectProfile(profile.id)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("profile_item_${profile.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProfileAvatarCircle(
                                    profile = profile,
                                    account = account,
                                    size = 40.dp,
                                    fontSize = 15.sp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rowName,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = rowSubtitle,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!profile.isDefault) {
                                    IconButton(
                                        onClick = {
                                            ShiiraFeedback.click()
                                            onDeleteProfile(profile.id)
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("profile_delete_${profile.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete profile",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < otherProfiles.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Add New Profile (Chrome-desktop style: Sign in with Shiira OR Create without account)
            if (showCreateForm) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Add a new profile",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Each profile keeps separate tabs, bookmarks and cookies.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Color swatch picker
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BrowserProfileStore.AVATAR_COLOR_OPTIONS.forEach { colorHex ->
                                val chosen = selectedColor == colorHex
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorHex))
                                        .then(
                                            if (chosen) {
                                                Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            ShiiraFeedback.selection()
                                            selectedColor = colorHex
                                        }
                                )
                            }
                        }

                        // Primary Chrome-style path: Sign in with a Shiira account (same or different)
                        Button(
                            onClick = {
                                ShiiraFeedback.click()
                                onDismiss()
                                onCreateProfileAndSignIn(selectedColor)
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_profile_with_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pair devices", fontWeight = FontWeight.SemiBold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f), thickness = 0.6.dp)
                            Text(
                                text = "or continue without an account",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(modifier = Modifier.weight(1f), thickness = 0.6.dp)
                        }

                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it.take(28) },
                            label = { Text("Enter profile name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_profile_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showCreateForm = false }) {
                                Text("Cancel")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    ShiiraFeedback.click()
                                    val clean = newName.trim().ifBlank { "Profile ${profiles.size + 1}" }
                                    onCreateProfile(clean, selectedColor)
                                    newName = ""
                                    showCreateForm = false
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("create_profile_confirm_button")
                            ) {
                                Text("Create profile", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            ShiiraFeedback.click()
                            showCreateForm = true
                        }
                        .testTag("add_new_profile_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Add profile",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ProfileAvatarCircle(
    profile: BrowserProfile,
    account: ShiiraAccountState,
    size: androidx.compose.ui.unit.Dp,
    fontSize: androidx.compose.ui.unit.TextUnit
) {
    if (account.isSignedIn) {
        ShiiraAvatar(
            avatarUrl = account.avatarUrl,
            avatarUpdatedAt = account.avatarUpdatedAt,
            initial = account.initialLetter,
            background = Color(account.avatarColorHex),
            size = size,
            fontSize = fontSize
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(profile.avatarColorHex)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = profile.initial,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize
            )
        }
    }
}
