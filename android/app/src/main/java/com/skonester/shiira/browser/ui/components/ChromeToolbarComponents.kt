package com.skonester.shiira.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.FindInPageState
import com.skonester.shiira.browser.data.ToolbarShortcut
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.SecureGreen
import com.skonester.shiira.browser.ui.theme.SecureGreenDark

@Composable
internal fun TabQuickDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onCloseActiveTabClick: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.new_tab)) },
            onClick = {
                onDismiss()
                onNewTabClick()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.new_incognito_tab)) },
            onClick = {
                onDismiss()
                onNewIncognitoTabClick()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.close_tab)) },
            onClick = {
                onDismiss()
                onCloseActiveTabClick()
            }
        )
    }
}

@Composable
internal fun ToolbarDownloadChip(
    state: ToolbarDownloadChipState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val greenColor = if (isDark) SecureGreenDark else SecureGreen

    when (state) {
        ToolbarDownloadChipState.Hidden -> Unit
        is ToolbarDownloadChipState.Active -> {
            val pct = (state.progress.coerceIn(0f, 1f) * 100).toInt()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onClick)
                    .testTag("toolbar_download_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { state.progress.coerceIn(0.05f, 1f) },
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                        )
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = stringResource(R.string.cd_download_progress),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                }
            }
        }
        ToolbarDownloadChipState.Saved -> {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = greenColor.copy(alpha = 0.16f),
                modifier = modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onClick)
                    .testTag("toolbar_download_chip_saved")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = stringResource(R.string.download_chip_saved),
                        tint = greenColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.download_chip_saved),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = greenColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProgressOrDivider(activeTab: BrowserTab) {
    if (activeTab.isLoading && activeTab.progress in 1..99 && !activeTab.isNewTab) {
        LinearProgressIndicator(
            progress = { activeTab.progress / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    } else if (!activeTab.isNewTab) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
        )
    }
}

@Composable
internal fun FindInPageBar(
    state: FindInPageState,
    onQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
                .clip(RoundedCornerShape(21.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = state.query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onFindNext(true) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("find_in_page_input"),
                decorationBox = { inner ->
                    if (state.query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.find_in_page),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inner()
                }
            )
        }

        AnimatedVisibility(visible = state.query.isNotEmpty()) {
            Text(
                text = "${state.activeMatchOrdinal}/${state.numberOfMatches}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        IconButton(
            onClick = { onFindNext(false) },
            enabled = state.numberOfMatches > 0
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = stringResource(R.string.cd_previous_match),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        IconButton(
            onClick = { onFindNext(true) },
            enabled = state.numberOfMatches > 0
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_next_match),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("find_in_page_close")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.cd_close),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun ToolbarShortcutButton(
    shortcut: ToolbarShortcut,
    isBookmarked: Boolean,
    isIncognito: Boolean,
    onNewTabClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleBookmarkClick: () -> Unit
) {
    when (shortcut) {
        ToolbarShortcut.NEW_TAB -> {
            HomeFlowerToolbarButton(
                pastel = if (isIncognito) ShiiraPastelPalette.Purple else ShiiraPastelPalette.Mint,
                onClick = onNewTabClick,
                testTag = "toolbar_shortcut_new_tab",
                size = 38.dp
            ) { tint ->
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.new_tab),
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        ToolbarShortcut.SHARE -> {
            HomeFlowerToolbarButton(
                pastel = if (isIncognito) ShiiraPastelPalette.Purple else ShiiraPastelPalette.Blue,
                onClick = onShareClick,
                testTag = "toolbar_shortcut_share",
                size = 38.dp
            ) { tint ->
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.share),
                    tint = tint,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        ToolbarShortcut.BOOKMARK -> {
            HomeFlowerToolbarButton(
                pastel = if (isBookmarked) ShiiraPastelPalette.Rose else ShiiraPastelPalette.Peach,
                onClick = onToggleBookmarkClick,
                testTag = "toolbar_shortcut_bookmark",
                size = 38.dp
            ) { tint ->
                Icon(
                    imageVector = if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                    contentDescription = stringResource(R.string.cd_bookmark),
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        ToolbarShortcut.NONE -> Unit
    }
}

