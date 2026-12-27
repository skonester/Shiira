package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

@Composable
internal fun MenuTopQuickActionsCard(
    activeTab: BrowserTab,
    isWebPage: Boolean,
    isBookmarked: Boolean,
    @Suppress("UNUSED_PARAMETER") cardContainer: Color,
    tagSuffix: String,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPage: () -> Unit,
    onReloadOrStop: () -> Unit
) {
    val isSimple = LocalIsSimpleTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 7.dp)
            .then(
                if (isSimple) {
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                        .border(
                            0.8.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                } else Modifier
            ),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            CompactMenuFlowerAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                enabled = activeTab.canGoBack || isWebPage,
                pastel = ShiiraPastelPalette.Blue,
                highlighted = false,
                testTag = "menu_back$tagSuffix",
                onClick = {
                    onDismiss()
                    onBack()
                }
            )
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            CompactMenuFlowerAction(
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = stringResource(R.string.cd_forward),
                enabled = activeTab.canGoForward,
                pastel = ShiiraPastelPalette.Cyan,
                highlighted = false,
                testTag = "menu_forward$tagSuffix",
                onClick = {
                    onDismiss()
                    onForward()
                }
            )
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            CompactMenuFlowerAction(
                icon = if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                contentDescription = stringResource(R.string.cd_bookmark),
                enabled = isWebPage,
                pastel = ShiiraPastelPalette.Rose,
                highlighted = isBookmarked && isWebPage,
                testTag = "menu_bookmark_star$tagSuffix",
                onClick = {
                    onDismiss()
                    onToggleBookmark()
                }
            )
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            CompactMenuFlowerAction(
                icon = Icons.Outlined.Download,
                contentDescription = stringResource(R.string.cd_download_page),
                enabled = isWebPage,
                pastel = ShiiraPastelPalette.Mint,
                highlighted = false,
                testTag = "menu_download_page$tagSuffix",
                onClick = {
                    onDismiss()
                    onDownloadPage()
                }
            )
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            CompactMenuFlowerAction(
                icon = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                contentDescription = stringResource(if (activeTab.isLoading) R.string.cd_stop else R.string.cd_reload),
                enabled = isWebPage,
                pastel = ShiiraPastelPalette.Purple,
                highlighted = activeTab.isLoading,
                testTag = "menu_reload$tagSuffix",
                onClick = {
                    onDismiss()
                    onReloadOrStop()
                }
            )
        }
    }
}

@Composable
internal fun CompactMenuFlowerAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    pastel: ShiiraPastelPair,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val fill = when {
        isSimple && !enabled -> Color.Transparent
        isSimple && highlighted -> MaterialTheme.colorScheme.primaryContainer
        isSimple -> if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White.copy(alpha = 0.9f)
        !enabled -> if (isDark) ShiiraTokens.DarkContainerHighest.copy(alpha = 0.40f) else ShiiraTokens.LightContainerHighest.copy(alpha = 0.55f)
        highlighted -> if (isDark) pastel.container.copy(alpha = 0.30f) else pastel.container
        else -> if (isDark) ShiiraTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.78f)
    }
    val stroke = when {
        !enabled -> Color.Transparent
        isSimple && highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.55f else 0.75f)
        highlighted -> if (isDark) pastel.container.copy(alpha = 0.65f) else pastel.onContainer.copy(alpha = 0.32f)
        else -> if (isDark) pastel.container.copy(alpha = 0.26f) else pastel.onContainer.copy(alpha = 0.14f)
    }
    val iconTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
        isSimple && highlighted -> MaterialTheme.colorScheme.primary
        isSimple -> MaterialTheme.colorScheme.onSurface
        else -> if (isDark) pastel.container else pastel.onContainer
    }
    val actionShape = if (isSimple) RoundedCornerShape(10.dp) else CircleShape

    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(actionShape)
            .then(
                if (isSimple) {
                    Modifier
                        .background(fill, actionShape)
                        .border(if (enabled) 0.75.dp else 0.dp, stroke, actionShape)
                } else Modifier
            )
            .clickable(enabled = enabled) {
                ShiiraFeedback.click()
                onClick()
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (!isSimple) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = buildScallop12Path(size)
                drawPath(path = path, color = fill)
                if (stroke != Color.Transparent) {
                    drawPath(path = path, color = stroke, style = Stroke(width = 1.dp.toPx()))
                }
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
internal fun MenuHairlineDivider(color: Color) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        thickness = 0.75.dp,
        color = color
    )
}

@Composable
internal fun UnifiedMenuRow(
    icon: ImageVector? = null,
    isIncognitoIcon: Boolean = false,
    label: String,
    pastel: ShiiraPastelPair,
    expressivePastel: Boolean,
    testTag: String,
    enabled: Boolean = true,
    showChevron: Boolean = false,
    toggleChecked: Boolean? = null,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val onSurface = if (isSimple) MaterialTheme.colorScheme.onSurface else if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val isHighlighted = highlighted || OverflowMenuDragCoordinator.highlightedRowKey == testTag
    val currentOnClick by rememberUpdatedState(onClick)
    val currentEnabled by rememberUpdatedState(enabled)

    DisposableEffect(testTag) {
        onDispose {
            OverflowMenuDragCoordinator.unregisterRow(testTag)
        }
    }

    val badgeBg = when {
        !enabled -> if (isDark) ShiiraTokens.DarkContainerHighest.copy(alpha = 0.40f) else ShiiraTokens.LightContainerHighest.copy(alpha = 0.55f)
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.9f else 0.95f)
        expressivePastel -> if (isDark) pastel.container.copy(alpha = 0.18f) else pastel.container
        else -> if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest
    }
    val badgeFg = when {
        !enabled -> onVariant.copy(alpha = 0.34f)
        isSimple -> if (isHighlighted) MaterialTheme.colorScheme.primary else onSurface.copy(alpha = 0.85f)
        expressivePastel -> if (isDark) pastel.container else pastel.onContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val rowBg = if (isHighlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.42f else 0.65f)
    } else {
        Color.Transparent
    }
    val rowShape = if (isSimple) RoundedCornerShape(11.dp) else RoundedCornerShape(0.dp)
    val badgeShape = if (isSimple) RoundedCornerShape(9.dp) else ShiiraTokens.BadgeShape

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isSimple) Modifier.padding(horizontal = 6.dp) else Modifier)
            .height(44.dp)
            .onGloballyPositioned { coords ->
                OverflowMenuDragCoordinator.registerRow(
                    key = testTag,
                    bounds = coords.boundsInRoot(),
                    enabled = currentEnabled,
                    onAction = { currentOnClick() }
                )
            }
            .clip(rowShape)
            .background(rowBg, rowShape)
            .clickable(enabled = enabled) {
                ShiiraFeedback.click()
                onClick()
            }
            .testTag(testTag)
            .padding(horizontal = if (isSimple) 8.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(badgeShape)
                .background(badgeBg, badgeShape)
                .then(
                    if (isSimple && enabled) {
                        Modifier.border(
                            0.6.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.65f),
                            badgeShape
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isIncognitoIcon) {
                IncognitoIcon(size = 16.dp, tint = badgeFg)
            } else if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
            color = if (enabled) onSurface else onSurface.copy(alpha = 0.38f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (toggleChecked != null) {
            Spacer(modifier = Modifier.width(6.dp))
            CompactMenuPillSwitch(checked = toggleChecked, onCheckedChange = { onClick() })
        } else if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = onVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
internal fun CompactMenuPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val trackColor = when {
        checked -> MaterialTheme.colorScheme.primary
        isDark -> ShiiraTokens.DarkContainerHighest
        else -> ShiiraTokens.LightContainerHighest
    }
    val thumbColor = when {
        checked -> MaterialTheme.colorScheme.onPrimary
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }

    Box(
        modifier = Modifier
            .width(38.dp)
            .height(20.dp)
            .clip(ShiiraTokens.FullShape)
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 2.5.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(modifier = Modifier.size(15.dp).clip(CircleShape).background(thumbColor))
    }
}

@Composable
internal fun UnifiedMenuZoomRow(
    zoomPercent: Int,
    pastel: ShiiraPastelPair,
    expressivePastel: Boolean,
    onZoomChange: (Int) -> Unit
) = UnifiedMenuPercentRow(
    icon = Icons.Outlined.ZoomIn,
    label = "Zoom",
    percent = zoomPercent,
    range = 50..200,
    decreaseLabel = "Zoom out",
    increaseLabel = "Zoom in",
    testTag = "menu_zoom",
    decreaseTag = "menu_zoom_out",
    increaseTag = "menu_zoom_in",
    pastel = pastel,
    expressivePastel = expressivePastel,
    onChange = onZoomChange
)

/** A percentage with a button on each side. Tapping the number sets it back to 100%. */
@Composable
internal fun UnifiedMenuPercentRow(
    icon: ImageVector,
    label: String,
    percent: Int,
    range: IntRange,
    decreaseLabel: String,
    increaseLabel: String,
    testTag: String,
    pastel: ShiiraPastelPair,
    expressivePastel: Boolean,
    decreaseTag: String = "${testTag}_down",
    increaseTag: String = "${testTag}_up",
    onChange: (Int) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val onSurface = if (isSimple) MaterialTheme.colorScheme.onSurface else if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val badgeBg = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
        !expressivePastel -> if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest
        isDark -> pastel.container.copy(alpha = 0.18f)
        else -> pastel.container
    }
    val leadingIconBg = badgeBg
    val badgeFg = when {
        isSimple -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        !expressivePastel -> MaterialTheme.colorScheme.primary
        isDark -> pastel.container
        else -> pastel.onContainer
    }
    val controlBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.65f else 0.85f)
        isDark -> pastel.container.copy(alpha = 0.28f)
        else -> pastel.onContainer.copy(alpha = 0.16f)
    }
    val leadingShape = if (isSimple) RoundedCornerShape(9.dp) else ShiiraTokens.BadgeShape

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .testTag("${testTag}_row")
            .padding(horizontal = if (isSimple) 14.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(leadingShape)
                .background(leadingIconBg, leadingShape)
                .then(
                    if (isSimple) {
                        Modifier.border(
                            0.6.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.65f),
                            leadingShape
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(17.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
            color = onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            ZoomStepButton(
                icon = Icons.Outlined.Remove,
                contentDescription = decreaseLabel,
                enabled = percent > range.first,
                bg = badgeBg,
                fg = badgeFg,
                border = controlBorder,
                testTag = decreaseTag,
                onClick = { onChange((percent - 10).coerceIn(range)) }
            )
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(badgeBg)
                    .border(0.9.dp, controlBorder, ShiiraTokens.FullShape)
                    .clickable { ShiiraFeedback.selection(); onChange(100) }
                    .padding(horizontal = 7.dp)
                    .testTag("${testTag}_reset"),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "$percent%", color = badgeFg, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            ZoomStepButton(
                icon = Icons.Outlined.Add,
                contentDescription = increaseLabel,
                enabled = percent < range.last,
                bg = badgeBg,
                fg = badgeFg,
                border = controlBorder,
                testTag = increaseTag,
                onClick = { onChange((percent + 10).coerceIn(range)) }
            )
        }
    }
}

@Composable
private fun ZoomStepButton(
    icon: ImageVector, contentDescription: String, enabled: Boolean,
    bg: Color, fg: Color, border: Color, testTag: String, onClick: () -> Unit
) {
    Box(
        modifier = Modifier.size(26.dp).clip(CircleShape).background(bg).border(0.9.dp, border, CircleShape)
            .clickable(enabled = enabled) { ShiiraFeedback.dialTick(); onClick() }.testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = if (enabled) fg else fg.copy(alpha = 0.35f), modifier = Modifier.size(13.dp))
    }
}
