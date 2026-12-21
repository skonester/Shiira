package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.data.ServiceId
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.LocalExpressiveSurfacePastel
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.theme.BrandBlue
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.SecureGreen
import com.skonester.shiira.browser.ui.theme.SecureGreenDark

private val ShiiraAvatarColors = listOf(
    0xFF1A73E8L,
    0xFF188038L,
    0xFF8430CEL,
    0xFFD93025L,
    0xFFE37400L,
    0xFF007B83L
)

@Composable
internal fun ShiiraSignInCard(
    onSignIn: (displayName: String, email: String, avatarColorHex: Long) -> Unit
) {
    ExpressiveGroupedCard(index = 0, totalCount = 1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(BrandBlue),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "B",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.account_sign_in_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.account_sign_in_card_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))

            // One action only: the Accounts consent page opens inside this browser.
            Button(
                onClick = { onSignIn("", "", 0xFF1A73E8L) },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("shiira_continue_button")
            ) {
                Text(stringResource(R.string.account_continue_with_shiira))
            }
        }
    }
}

@Composable
internal fun SyncSwitchRow(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    statusBadge: String,
    isActive: Boolean,
    checked: Boolean,
    enabled: Boolean,
    lastSyncedLabel: String? = null,
    badgeTintOverride: Color? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val activeGreen = if (LocalIsDarkBrowserTheme.current) SecureGreenDark else SecureGreen
    val badgeFg = badgeTintOverride ?: if (isActive) activeGreen else MaterialTheme.colorScheme.onSurfaceVariant
    val badgeBg = when {
        badgeTintOverride != null -> badgeTintOverride.copy(alpha = 0.14f)
        isActive -> activeGreen.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = statusBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!lastSyncedLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = lastSyncedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) activeGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            ShiiraPillSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiiraServicesScreen(
    accountState: ShiiraAccountState,
    onBack: () -> Unit,
    onUpdateSync: ((ShiiraAccountState) -> ShiiraAccountState) -> Unit,
    onOpenService: (ServiceId) -> Unit = {},
    onHelpClick: (() -> Unit)? = null
) {
    BackHandler { onBack() }
    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides ShiiraPastelPalette.Cyan) {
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
                            primaryPastel = ShiiraPastelPalette.Cyan,
                            includeTopGradientWash = true
                        )
                    }
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "services_header") {
                    ExpressivePastelHeroHeader(
                        title = "Shiira services",
                        subtitle = "Shiira apps, cloud sync & search",
                        icon = Icons.Outlined.CloudDone,
                        pastel = ShiiraPastelPalette.Cyan,
                        onBack = onBack,
                        inScrollableList = true
                    )
                }
                item(key = "services_apps_section") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.service_apps_section))
                }
                ServiceId.entries.forEach { service ->
                    item(key = "service_card_${service.name}") {
                        ShiiraServiceHubCard(
                            service = service,
                            isDark = isDark,
                            onClick = { onOpenService(service) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                item {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.services_cloud_search_section))
                }
                item {
                    ShiiraServiceSwitchCard(
                        index = 0,
                        totalCount = 3,
                        title = stringResource(R.string.services_autocomplete_title),
                        subtitle = stringResource(R.string.services_autocomplete_subtitle),
                        checked = accountState.autocompleteSearches,
                        onCheckedChange = { v -> onUpdateSync { it.copy(autocompleteSearches = v) } }
                    )
                }
                item {
                    ShiiraServiceSwitchCard(
                        index = 1,
                        totalCount = 3,
                        title = stringResource(R.string.services_improve_suggestions_title),
                        subtitle = stringResource(R.string.services_improve_suggestions_subtitle),
                        checked = accountState.improveSearchSuggestions,
                        onCheckedChange = { v -> onUpdateSync { it.copy(improveSearchSuggestions = v) } }
                    )
                }
                item {
                    ShiiraServiceSwitchCard(
                        index = 2,
                        totalCount = 3,
                        title = stringResource(R.string.services_usage_reports_title),
                        subtitle = stringResource(R.string.services_usage_reports_subtitle),
                        checked = accountState.usageReportsEnabled,
                        onCheckedChange = { v -> onUpdateSync { it.copy(usageReportsEnabled = v) } }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ShiiraServiceSwitchCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 20.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            ShiiraPillSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
internal fun EditShiiraProfileDialog(
    accountState: ShiiraAccountState,
    onDismiss: () -> Unit,
    onSave: (displayName: String, email: String, avatarColorHex: Long) -> Unit
) {
    var name by remember(accountState) { mutableStateOf(accountState.displayName) }
    var email by remember(accountState) { mutableStateOf(accountState.email) }
    var colorHex by remember(accountState) { mutableLongStateOf(accountState.avatarColorHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_edit_profile_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.account_email_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ShiiraAvatarColors.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (colorHex == hex) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, email, colorHex) }) {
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
