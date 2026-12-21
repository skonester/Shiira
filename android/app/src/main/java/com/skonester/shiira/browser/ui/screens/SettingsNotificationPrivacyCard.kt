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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard

/**
 * Reusable privacy disclosure explaining why Shiira omits Firebase Cloud Messaging (FCM)
 * and closed-app background push tokens.
 */
@Composable
fun NotificationPrivacyNoticeCard(
    title: String,
    body: String,
    footnote: String? = null,
    testTag: String = "notification_privacy_notice_card",
    modifier: Modifier = Modifier
) {
    val pastel = ShiiraPastelPalette.Mint
    ExpressiveGroupedCard(
        index = 0,
        totalCount = 1,
        pastel = pastel,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.Start
        ) {
            Icon(
                imageVector = Icons.Outlined.Shield,
                contentDescription = stringResource(R.string.notifications_privacy_icon_desc),
                tint = pastel.onContainer,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!footnote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = footnote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun BackgroundReportChecksSwitchCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ExpressiveSwitchCard(
        index = 0,
        totalCount = 1,
        title = stringResource(R.string.notifications_bg_report_checks_title),
        subtitle = stringResource(R.string.notifications_bg_report_checks_subtitle),
        checked = checked,
        icon = Icons.Outlined.Shield,
        pastel = ShiiraPastelPalette.Blue,
        testTag = "settings_notifications_bg_report_checks_switch",
        onCheckedChange = onCheckedChange
    )
}
