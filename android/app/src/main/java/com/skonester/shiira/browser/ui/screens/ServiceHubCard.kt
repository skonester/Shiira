package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.ServiceId
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.buildPolarFlowerPath
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import com.skonester.shiira.browser.ui.components.buildWaveRibbonPath
import com.skonester.shiira.browser.ui.components.companionPastelPair
import androidx.compose.foundation.shape.CircleShape
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

/**
 * Large expressive service entry card rendered inside Settings -> Shiira services.
 * Iterates over [ServiceId.entries] so adding future services requires zero layout wiring.
 */
@Composable
internal fun ShiiraServiceHubCard(
    service: ServiceId,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
    val pastel = service.pastel()
    val companion = companionPastelPair(pastel)
    val cardBg = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainer else if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val border = if (isSimpleTheme) MaterialTheme.colorScheme.outlineVariant else if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.16f)
    val badgeFill = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else if (isDark) ShiiraTokens.DarkContainerHighest else pastel.container
    val badgeTint = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) pastel.container else pastel.onContainer
    val openPillBg = if (isSimpleTheme) MaterialTheme.colorScheme.primary else if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary
    val openPillFg = if (isSimpleTheme) MaterialTheme.colorScheme.onPrimary else if (isDark) ShiiraTokens.DarkOnPrimary else ShiiraTokens.LightOnPrimary
    val shape = RoundedCornerShape(24.dp)

    Surface(
        shape = shape,
        color = cardBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, border, shape)
            .clickable {
                ShiiraFeedback.click()
                onClick()
            }
            .testTag("settings_service_${service.name.lowercase()}_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!isSimpleTheme) {
                        Modifier.drawBehind {
                            drawPath(
                                path = buildWaveRibbonPath(size.width, size.height, startXRatio = 0.30f, crestRatio = 0.28f),
                                color = if (isDark) companion.container.copy(alpha = 0.10f) else companion.container.copy(alpha = 0.44f)
                            )
                            drawPath(
                                path = buildPolarFlowerPath(
                                    cx = size.width - 24.dp.toPx(),
                                    cy = size.height * 0.50f,
                                    baseRadius = 36.dp.toPx(),
                                    amplitude = 6.dp.toPx(),
                                    petals = 12,
                                    phaseRad = 0.18f
                                ),
                                color = if (isDark) pastel.container.copy(alpha = 0.14f) else pastel.container.copy(alpha = 0.65f)
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .then(
                        if (isSimpleTheme) {
                            Modifier
                                .clip(CircleShape)
                                .background(badgeFill, CircleShape)
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!isSimpleTheme) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = buildScallop12Path(size)
                        drawPath(path = path, color = badgeFill)
                        drawPath(path = path, color = border, style = Stroke(width = 1.2.dp.toPx()))
                    }
                }
                Icon(
                    imageVector = service.icon(),
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(25.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(service.labelRes()),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = stringResource(service.subtitleRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Row(
                modifier = Modifier
                    .clip(ShiiraTokens.FullShape)
                    .background(openPillBg)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.service_open_action),
                    color = openPillFg,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = openPillFg,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
