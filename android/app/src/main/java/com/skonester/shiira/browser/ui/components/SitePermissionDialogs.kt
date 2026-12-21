package com.skonester.shiira.browser.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.skonester.shiira.browser.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.browser.ExternalAppLinkKind
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.data.SitePermission
import com.skonester.shiira.browser.viewmodel.PendingSitePermission

@Composable
fun SitePermissionDialog(
    pending: PendingSitePermission,
    onAnswer: (grant: Boolean, remember: Boolean) -> Unit
) {
    val permission = pending.permission
    val originDisplay = pending.origin.ifBlank { stringResource(R.string.site_permission_default_origin) }
    val permLabel = when (permission) {
        SitePermission.CAMERA -> stringResource(R.string.site_permission_camera_lower)
        SitePermission.MICROPHONE -> stringResource(R.string.site_permission_microphone_lower)
        SitePermission.LOCATION -> stringResource(R.string.site_permission_location_lower)
        SitePermission.NOTIFICATIONS -> stringResource(R.string.site_permission_notifications_lower)
    }
    val permDesc = when (permission) {
        SitePermission.CAMERA -> stringResource(R.string.site_permission_camera_desc)
        SitePermission.MICROPHONE -> stringResource(R.string.site_permission_microphone_desc)
        SitePermission.LOCATION -> stringResource(R.string.site_permission_location_desc)
        SitePermission.NOTIFICATIONS -> stringResource(R.string.site_permission_notifications_desc)
    }
    AlertDialog(
        onDismissRequest = { onAnswer(false, false) },
        title = {
            Text(stringResource(R.string.site_permission_title_fmt, originDisplay, permLabel))
        },
        text = {
            Text(stringResource(R.string.site_permission_body_fmt, permDesc))
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(true, true) }) {
                Text(stringResource(R.string.allow))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(false, true) }) {
                Text(stringResource(R.string.block))
            }
        }
    )
}

@Composable
fun ExternalAppHandoffDialog(
    pending: GeckoSessionRegistry.PendingExternalAppRequest,
    onAnswer: (openApp: Boolean, alwaysOpen: Boolean, openInBrowserInstead: Boolean) -> Unit
) {
    var alwaysOpenChecked by remember(pending.candidate.uriString) { mutableStateOf(false) }
    val appName = pending.candidate.appLabel.trim()
    val titleText = if (appName.isNotBlank()) {
        stringResource(R.string.external_app_prompt_title_fmt, appName)
    } else {
        stringResource(R.string.external_app_prompt_title_generic)
    }
    val canStayInBrowser = !pending.stayInBrowserUrl.isNullOrBlank() &&
        (pending.candidate.kind == ExternalAppLinkKind.APP_LINK ||
            pending.candidate.kind == ExternalAppLinkKind.INTENT_URI)

    AlertDialog(
        onDismissRequest = { onAnswer(false, false, false) },
        icon = {
            Icon(
                imageVector = Icons.Outlined.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = titleText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(
                        R.string.external_app_prompt_body_fmt,
                        pending.candidate.displayTarget.ifBlank { pending.candidate.uriString }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (pending.isIncognito) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.external_app_prompt_incognito_warning),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { alwaysOpenChecked = !alwaysOpenChecked }
                        .padding(vertical = 4.dp)
                        .testTag("external_app_always_open_checkbox_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = alwaysOpenChecked,
                        onCheckedChange = { alwaysOpenChecked = it },
                        modifier = Modifier.testTag("external_app_always_open_checkbox")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.external_app_prompt_always_open_checkbox),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAnswer(true, alwaysOpenChecked, false) },
                modifier = Modifier.testTag("external_app_prompt_open_button")
            ) {
                Text(stringResource(R.string.external_app_prompt_open_button))
            }
        },
        dismissButton = {
            Row {
                if (canStayInBrowser) {
                    TextButton(
                        onClick = { onAnswer(false, false, true) },
                        modifier = Modifier.testTag("external_app_prompt_stay_button")
                    ) {
                        Text(stringResource(R.string.external_app_prompt_open_in_browser))
                    }
                }
                TextButton(
                    onClick = { onAnswer(false, false, false) },
                    modifier = Modifier.testTag("external_app_prompt_cancel_button")
                ) {
                    Text(stringResource(R.string.external_app_prompt_cancel))
                }
            }
        }
    )
}

