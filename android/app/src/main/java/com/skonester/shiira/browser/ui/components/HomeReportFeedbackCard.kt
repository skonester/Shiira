package com.skonester.shiira.browser.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.CommunityReportApi
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

private data class HomeCommunityAction(
    val id: String,
    val labelRes: Int,
    val icon: ImageVector,
    val pastel: ShiiraPastelPair,
    val showRedDot: Boolean = false,
    val testTagOverride: String? = null,
    val redDotTestTagOverride: String? = null,
    val onClick: () -> Unit
)

/**
 * Compact 6-item Quick Access dock card at the bottom of the Home screen:
 * 1. Report (Bug Report — with red notification dot)
 * 2. Idea (Feature Feedback)
 * 3. Reports (Public Reports tracker — with red notification dot)
 * 4. Community (Creator & Community leaderboard)
 * 5. Help (Help & Support)
 * 6. Settings (Browser Settings)
 */
@Composable
fun HomeReportFeedbackCard(
    onOpenBugReport: () -> Unit,
    onOpenFeatureFeedback: () -> Unit,
    onOpenPublicReports: (String) -> Unit,
    onOpenCommunity: () -> Unit = {},
    onOpenHelpSupport: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.78f else 0.9f)
        isDark -> ShiiraTokens.CardBlue.copy(alpha = 0.20f)
        else -> ShiiraTokens.OnCardBlue.copy(alpha = 0.10f)
    }
    val labelColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }
    val dockShape = RoundedCornerShape(24.dp)

    val actions = listOf(
        HomeCommunityAction(
            id = "bug_report",
            labelRes = R.string.home_quick_report,
            icon = Icons.Outlined.BugReport,
            pastel = ShiiraPastelPalette.Rose,
            showRedDot = true,
            onClick = onOpenBugReport
        ),
        HomeCommunityAction(
            id = "feature_idea",
            labelRes = R.string.home_quick_idea,
            icon = Icons.Outlined.Lightbulb,
            pastel = ShiiraPastelPalette.Peach,
            onClick = onOpenFeatureFeedback
        ),
        HomeCommunityAction(
            id = "public_reports",
            labelRes = R.string.home_quick_reports,
            icon = Icons.Outlined.Forum,
            pastel = ShiiraPastelPalette.Blue,
            showRedDot = true,
            onClick = { onOpenPublicReports(CommunityReportApi.PUBLIC_REPORTS_URL) }
        ),
        HomeCommunityAction(
            id = "community_credits",
            labelRes = R.string.home_quick_community,
            icon = Icons.Outlined.Groups,
            pastel = ShiiraPastelPalette.Mint,
            onClick = onOpenCommunity
        ),
        HomeCommunityAction(
            id = "help_support",
            labelRes = R.string.home_quick_help,
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            pastel = ShiiraPastelPalette.Cyan,
            onClick = onOpenHelpSupport
        ),
        HomeCommunityAction(
            id = "browser_settings",
            labelRes = R.string.home_quick_settings,
            icon = Icons.Outlined.Settings,
            pastel = ShiiraPastelPalette.Purple,
            onClick = onOpenSettings
        )
    )

    Surface(
        shape = dockShape,
        color = cardContainer,
        shadowElevation = if (isSimple && !isDark) 2.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
                        val waveColor = if (isDark) {
                            ShiiraTokens.CardBlue.copy(alpha = 0.07f)
                        } else {
                            ShiiraTokens.CardBlue.copy(alpha = 0.34f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.36f,
                                crestRatio = 0.30f
                            ),
                            color = waveColor
                        )
                    }
                }
            )
            .testTag("home_report_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEach { action ->
                val fill = when {
                    isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.92f else 0.85f)
                    isDark -> ShiiraTokens.DarkContainerHighest
                    else -> action.pastel.container.copy(alpha = 0.85f)
                }
                val stroke = when {
                    isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.58f else 0.78f)
                    isDark -> action.pastel.container.copy(alpha = 0.28f)
                    else -> action.pastel.onContainer.copy(alpha = 0.14f)
                }
                val iconTint = when {
                    isSimple -> MaterialTheme.colorScheme.primary
                    isDark -> action.pastel.container
                    else -> action.pastel.onContainer
                }
                val simpleIconShape = RoundedCornerShape(12.dp)
                val label = stringResource(action.labelRes)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            ShiiraFeedback.click()
                            action.onClick()
                        }
                        .padding(horizontal = 2.dp, vertical = 3.dp)
                        .testTag(action.testTagOverride ?: "ntp_community_${action.id}_tile"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier.size(width = 48.dp, height = 42.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .then(
                                    if (isSimple) {
                                        Modifier
                                            .clip(simpleIconShape)
                                            .background(fill, simpleIconShape)
                                            .border(0.8.dp, stroke, simpleIconShape)
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!isSimple) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val flowerPath = buildScallop12Path(this.size)
                                    drawPath(path = flowerPath, color = fill)
                                    drawPath(
                                        path = flowerPath,
                                        color = stroke,
                                        style = Stroke(width = 1.1.dp.toPx())
                                    )
                                }
                            }
                            Icon(
                                imageVector = action.icon,
                                contentDescription = label,
                                tint = iconTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (action.showRedDot) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 0.dp, end = 1.dp)
                                    .size(8.5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                                    .border(1.5.dp, cardContainer, CircleShape)
                                    .testTag(action.redDotTestTagOverride ?: "ntp_community_${action.id}_red_dot")
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = label,
                        color = labelColor,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
