package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.IncognitoIcon
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.components.buildPolarFlowerPath
import com.skonester.shiira.browser.ui.components.buildWaveRibbonPath
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.IncognitoBackground
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

/**
 * Chrome Android-style Tab Group Folder Card living directly in the 2-column tab grid:
 * - Exact same `238.dp` height and 1-column footprint as [TabGridCard].
 * - Header: Colored group dot + group title + 3-dot options menu.
 * - Body: Clean 2×2 folder grid of miniature tab previews (up to 4 tabs, or 3 tabs + `+N` tile).
 * - Tapping opens [TabGroupExpandedModal]; dragging another tab onto this card adds it to the group.
 */
@Composable
internal fun TabGroupFolderCard(
    groupName: String,
    groupColorHex: Long,
    groupTabs: List<BrowserTab>,
    containsActiveTab: Boolean,
    cardBgColor: Color,
    textColor: Color,
    mutedColor: Color,
    activeBorderColor: Color,
    isDropTargetHighlighted: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {},
    onOpenGroup: () -> Unit,
    onRenameClick: () -> Unit,
    onRecolorClick: () -> Unit,
    onUngroupAllClick: () -> Unit,
    onCloseGroupClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val accentColor = Color(groupColorHex)
    var groupMenuExpanded by remember { mutableStateOf(false) }

    val folderBg = when {
        isDropTargetHighlighted -> lerp(cardBgColor, accentColor, if (isDark) 0.30f else 0.34f)
        isSimpleTheme -> cardBgColor
        isDark -> lerp(ShiiraTokens.DarkContainerHigh, accentColor, if (containsActiveTab) 0.22f else 0.14f)
        else -> lerp(ShiiraTokens.LightContainer, accentColor, if (containsActiveTab) 0.34f else 0.22f)
    }

    val borderStroke = when {
        isDropTargetHighlighted -> BorderStroke(3.dp, accentColor)
        containsActiveTab -> BorderStroke(2.2.dp, if (isSimpleTheme) activeBorderColor else accentColor)
        isSimpleTheme -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        else -> BorderStroke(1.25.dp, accentColor.copy(alpha = if (isDark) 0.42f else 0.36f))
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = folderBg),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(
            defaultElevation = when {
                isDropTargetHighlighted -> 8.dp
                containsActiveTab -> 5.dp
                else -> 1.5.dp
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(238.dp)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    onBoundsChanged(coords.boundsInRoot())
                }
            }
            .graphicsLayer {
                val s = if (isDropTargetHighlighted) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                ShiiraFeedback.click()
                onOpenGroup()
            }
            .testTag("tab_group_card_$groupName")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (!isSimpleTheme) {
                            Modifier.drawBehind {
                                drawPath(
                                    path = buildWaveRibbonPath(
                                        width = size.width,
                                        height = 46.dp.toPx(),
                                        startXRatio = 0.28f,
                                        crestRatio = 0.32f
                                    ),
                                    color = accentColor.copy(alpha = if (isDark) 0.12f else 0.20f)
                                )
                                drawPath(
                                    path = buildPolarFlowerPath(
                                        cx = size.width - 20.dp.toPx(),
                                        cy = 21.dp.toPx(),
                                        baseRadius = 15.dp.toPx(),
                                        amplitude = 2.6.dp.toPx(),
                                        petals = 12,
                                        phaseRad = 0.2f
                                    ),
                                    color = accentColor.copy(alpha = if (isDark) 0.14f else 0.24f)
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                // Header: Colored dot + group name + 3-dot menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .padding(start = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                            .testTag("tab_group_color_$groupName")
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = groupName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_group_title_$groupName")
                    )

                    Spacer(modifier = Modifier.width(2.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable {
                                    ShiiraFeedback.click()
                                    groupMenuExpanded = true
                                }
                                .testTag("tab_group_menu_$groupName"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.cd_tab_group_options),
                                tint = mutedColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = groupMenuExpanded,
                            onDismissRequest = { groupMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                text = { Text(stringResource(R.string.tab_group_action_rename)) },
                                onClick = {
                                    groupMenuExpanded = false
                                    onRenameClick()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                                text = { Text(stringResource(R.string.tab_group_action_change_color)) },
                                onClick = {
                                    groupMenuExpanded = false
                                    onRecolorClick()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.FolderOff, contentDescription = null) },
                                text = { Text(stringResource(R.string.tab_group_action_ungroup)) },
                                onClick = {
                                    groupMenuExpanded = false
                                    onUngroupAllClick()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                text = {
                                    Text(
                                        text = stringResource(R.string.tab_group_action_close_group),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    groupMenuExpanded = false
                                    onCloseGroupClick()
                                }
                            )
                        }
                    }
                }

                // Body: Chrome 2x2 miniature tab preview folder grid
                val slotEmptyBg = when {
                    isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                    isDark -> Color.White.copy(alpha = 0.06f)
                    else -> Color.Black.copy(alpha = 0.05f)
                }
                val slotBorder = when {
                    isSimpleTheme -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    isDark -> Color.White.copy(alpha = 0.09f)
                    else -> Color.Black.copy(alpha = 0.08f)
                }
                val overflowCount = (groupTabs.size - 3).coerceAtLeast(0)
                val showOverflowInFourthSlot = groupTabs.size > 4

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        FolderMiniTabTile(
                            tab = groupTabs.getOrNull(0),
                            isDark = isDark,
                            isSimpleTheme = isSimpleTheme,
                            emptyBg = slotEmptyBg,
                            borderColor = slotBorder,
                            textColor = textColor,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                        )
                        FolderMiniTabTile(
                            tab = groupTabs.getOrNull(1),
                            isDark = isDark,
                            isSimpleTheme = isSimpleTheme,
                            emptyBg = slotEmptyBg,
                            borderColor = slotBorder,
                            textColor = textColor,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        FolderMiniTabTile(
                            tab = groupTabs.getOrNull(2),
                            isDark = isDark,
                            isSimpleTheme = isSimpleTheme,
                            emptyBg = slotEmptyBg,
                            borderColor = slotBorder,
                            textColor = textColor,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                        )
                        if (showOverflowInFourthSlot) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh
                                        else accentColor.copy(alpha = if (isDark) 0.24f else 0.28f)
                                    )
                                    .border(0.75.dp, slotBorder, RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+$overflowCount",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor
                                )
                            }
                        } else {
                            FolderMiniTabTile(
                                tab = groupTabs.getOrNull(3),
                                isDark = isDark,
                                isSimpleTheme = isSimpleTheme,
                                emptyBg = slotEmptyBg,
                                borderColor = slotBorder,
                                textColor = textColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }
            }

            if (isDropTargetHighlighted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = groupName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderMiniTabTile(
    tab: BrowserTab?,
    isDark: Boolean,
    isSimpleTheme: Boolean,
    emptyBg: Color,
    borderColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val tileShape = RoundedCornerShape(11.dp)
    if (tab == null) {
        Box(
            modifier = modifier
                .clip(tileShape)
                .background(emptyBg)
        )
        return
    }

    val tileBg = when {
        tab.isIncognito -> IncognitoBackground
        isSimpleTheme && isDark -> MaterialTheme.colorScheme.background
        isDark -> ShiiraTokens.DarkBackground
        else -> Color.White
    }
    val pastel = remember(tab.id, tab.url) {
        com.skonester.shiira.browser.ui.components.shiiraPastelPairForKey(tab.url.ifBlank { tab.id })
    }

    Box(
        modifier = modifier
            .clip(tileShape)
            .background(tileBg)
            .border(0.75.dp, borderColor, tileShape)
    ) {
        if (!tab.isNewTab) {
            TabThumbnailImage(
                tab = tab,
                pastel = pastel,
                isDark = isDark,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                compact = true,
                modifier = Modifier.fillMaxSize()
            )
            // Small favicon pill in top-left corner just like Chrome's folder mini-tiles
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(tileBg.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center
            ) {
                SiteAvatar(
                    title = tab.title,
                    url = tab.url,
                    favicon = tab.favicon,
                    size = 14.dp
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (tab.isIncognito && tab.isNewTab) {
                    IncognitoIcon(size = 18.dp, tint = textColor.copy(alpha = 0.85f))
                } else {
                    SiteAvatar(
                        title = tab.title,
                        url = tab.url,
                        favicon = tab.favicon,
                        size = 20.dp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tab.title.ifBlank { stringResource(R.string.new_tab) },
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
