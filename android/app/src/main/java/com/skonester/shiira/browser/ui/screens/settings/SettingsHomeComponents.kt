package com.skonester.shiira.browser.ui.screens.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.buildOrganicFluidBlobPath
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import com.skonester.shiira.browser.ui.components.buildPolarFlowerPath
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import com.skonester.shiira.browser.ui.components.buildWaveRibbonPath
import com.skonester.shiira.browser.ui.theme.ShiiraSimpleThemeMode
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

@Composable
internal fun SettingsHomeHeaderRow(
    appVersion: String,
    isDark: Boolean,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    onBack: () -> Unit,
    onHelpClick: () -> Unit
) {
    val isSimple = LocalIsSimpleTheme.current
    val flowerBackFill = if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.CardPurple.copy(alpha = 0.72f)
    val flowerBackStroke = if (isDark) ShiiraTokens.CardPurple.copy(alpha = 0.28f) else ShiiraTokens.OnCardPurple.copy(alpha = 0.14f)
    val flowerBackIconTint = if (isSimple) onSurface else if (isDark) ShiiraTokens.CardPurple else ShiiraTokens.OnCardPurple

    val flowerHelpFill = if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.CardBlue.copy(alpha = 0.78f)
    val flowerHelpStroke = if (isDark) ShiiraTokens.CardBlue.copy(alpha = 0.28f) else ShiiraTokens.OnCardBlue.copy(alpha = 0.14f)
    val flowerHelpIconTint = if (isSimple) onVariant else if (isDark) ShiiraTokens.CardBlue else ShiiraTokens.OnCardBlue

    val headerPillBorder = if (isDark) ShiiraTokens.CardPurple.copy(alpha = 0.18f) else ShiiraTokens.OnCardPurple.copy(alpha = 0.10f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isSimple) 4.dp else 8.dp)
    ) {
        // Back button
        Box(
            modifier = Modifier
                .size(if (isSimple) 48.dp else 52.dp)
                .clip(CircleShape)
                .clickable {
                    ShiiraFeedback.click()
                    onBack()
                }
                .testTag("settings_back"),
            contentAlignment = Alignment.Center
        ) {
            if (!isSimple) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(size)
                    drawPath(path = flowerPath, color = flowerBackFill)
                    drawPath(
                        path = flowerPath,
                        color = flowerBackStroke,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = flowerBackIconTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(if (isSimple) 48.dp else 52.dp)
                .then(
                    if (isSimple) {
                        Modifier.padding(horizontal = 6.dp)
                    } else {
                        Modifier
                            .clip(ShiiraTokens.FullShape)
                            .background(container, ShiiraTokens.FullShape)
                            .border(1.dp, headerPillBorder, ShiiraTokens.FullShape)
                            .drawBehind {
                                val pillFlowerColor = if (isDark) {
                                    ShiiraTokens.CardPurple.copy(alpha = 0.14f)
                                } else {
                                    ShiiraTokens.CardPurple.copy(alpha = 0.72f)
                                }
                                val pillWaveColor = if (isDark) {
                                    ShiiraTokens.CardBlue.copy(alpha = 0.10f)
                                } else {
                                    ShiiraTokens.CardBlue.copy(alpha = 0.55f)
                                }
                                val pillOutlineColor = if (isDark) {
                                    ShiiraTokens.CardPurple.copy(alpha = 0.22f)
                                } else {
                                    ShiiraTokens.OnCardPurple.copy(alpha = 0.10f)
                                }
                                drawPath(
                                    path = buildWaveRibbonPath(
                                        width = size.width,
                                        height = size.height,
                                        startXRatio = 0.42f,
                                        crestRatio = 0.30f
                                    ),
                                    color = pillWaveColor
                                )
                                val headerFlower = buildPolarFlowerPath(
                                    cx = size.width - 23.dp.toPx(),
                                    cy = size.height * 0.5f,
                                    baseRadius = 14.5.dp.toPx(),
                                    amplitude = 2.6.dp.toPx(),
                                    petals = 12,
                                    phaseRad = 0.2f
                                )
                                drawPath(path = headerFlower, color = pillFlowerColor)
                                drawPath(
                                    path = headerFlower,
                                    color = pillOutlineColor,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                            .padding(start = 20.dp, end = 42.dp)
                    }
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Row {
                Text(
                    text = "Settings",
                    color = onSurface,
                    fontSize = 22.sp,
                    fontWeight = if (isSimple) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = (-0.3).sp,
                    modifier = Modifier.alignByBaseline()
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "v$appVersion",
                    color = onVariant,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.alignByBaseline()
                )
            }
        }

        // Right-side Help button
        Box(
            modifier = Modifier
                .size(if (isSimple) 48.dp else 52.dp)
                .clip(CircleShape)
                .clickable {
                    ShiiraFeedback.click()
                    onHelpClick()
                }
                .testTag("settings_help_button"),
            contentAlignment = Alignment.Center
        ) {
            if (!isSimple) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(size)
                    drawPath(path = flowerPath, color = flowerHelpFill)
                    drawPath(
                        path = flowerPath,
                        color = flowerHelpStroke,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.HelpOutline,
                contentDescription = "Help and feedback",
                tint = flowerHelpIconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun SettingsHomeSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    isDark: Boolean,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    accent: Color
) {
    val isSimple = LocalIsSimpleTheme.current
    val searchBorderColor = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> ShiiraTokens.CardPurple.copy(alpha = 0.22f)
        else -> ShiiraTokens.OnCardPurple.copy(alpha = 0.12f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShiiraTokens.FullShape)
            .background(container, ShiiraTokens.FullShape)
            .border(1.dp, searchBorderColor, ShiiraTokens.FullShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind { drawSearchBarFluidArt(isDark = isDark) }
                }
            )
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = { Text(androidx.compose.ui.res.stringResource(com.skonester.shiira.browser.R.string.settings_search_placeholder), color = onVariant, fontSize = 14.sp) },
            leadingIcon = {
                if (isSimple) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = onVariant,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(20.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawPath(
                                path = buildScallop12Path(size),
                                color = if (isDark) {
                                    ShiiraTokens.CardPurple.copy(alpha = 0.18f)
                                } else {
                                    ShiiraTokens.CardPurple.copy(alpha = 0.85f)
                                }
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = if (isDark) ShiiraTokens.CardPurple else ShiiraTokens.OnCardPurple,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = onVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                null
            },
            shape = ShiiraTokens.FullShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedBorderColor = accent.copy(alpha = 0.45f),
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = onSurface,
                unfocusedTextColor = onSurface,
                cursorColor = accent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_search_input")
        )
    }
}

@Composable
internal fun SettingsRowCard(
    row: SettingsRow,
    rowIndex: Int,
    totalRows: Int,
    sectionPastel: ShiiraPastelPair,
    artSeed: Int,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(
        index = rowIndex,
        totalCount = totalRows,
        containerColor = container,
        pastel = sectionPastel,
        artSeed = artSeed,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    ShiiraFeedback.click()
                    onClick()
                }
                .then(
                    if (row.testTag.isNotEmpty()) {
                        Modifier.testTag(row.testTag)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val isSimpleRow = LocalIsSimpleTheme.current
            if (isSimpleRow) {
                Box(
                    modifier = Modifier.size(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(row.icon, contentDescription = null, tint = onVariant, modifier = Modifier.size(22.dp))
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(row.badge, ShiiraTokens.BadgeShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(row.icon, contentDescription = null, tint = row.onBadge, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    color = onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                if (row.subtitle.isNotBlank()) {
                    Text(text = row.subtitle, color = onVariant, fontSize = 13.sp)
                }
            }
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = onVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Draws fluid wave ribbons and a subtle floral bud inside the Search bar pill
 * for both Light and Dark themes.
 */
internal fun DrawScope.drawSearchBarFluidArt(isDark: Boolean) {
    if (ShiiraSimpleThemeMode.isActive) return
    val w = size.width
    val h = size.height

    val waveTint = if (isDark) {
        ShiiraTokens.CardCyan.copy(alpha = 0.08f)
    } else {
        ShiiraTokens.CardCyan.copy(alpha = 0.56f)
    }
    val blossomTint = if (isDark) {
        ShiiraTokens.CardPurple.copy(alpha = 0.11f)
    } else {
        ShiiraTokens.CardPurple.copy(alpha = 0.64f)
    }
    val blossomOutline = if (isDark) {
        ShiiraTokens.CardPurple.copy(alpha = 0.19f)
    } else {
        ShiiraTokens.OnCardPurple.copy(alpha = 0.10f)
    }

    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                ShiiraTokens.CardPurple.copy(alpha = if (isDark) 0.035f else 0.18f),
                ShiiraTokens.CardCyan.copy(alpha = if (isDark) 0.07f else 0.36f)
            ),
            startX = w * 0.38f,
            endX = w
        )
    )

    drawPath(
        path = buildWaveRibbonPath(
            width = w,
            height = h,
            startXRatio = 0.48f,
            crestRatio = 0.34f
        ),
        color = waveTint
    )

    val flowerCx = w - 26.dp.toPx()
    val flowerCy = h * 0.50f
    val flowerPath = buildPolarFlowerPath(
        cx = flowerCx,
        cy = flowerCy,
        baseRadius = 18.dp.toPx(),
        amplitude = 4.2.dp.toPx(),
        petals = 8,
        phaseRad = 0.25f
    )
    drawPath(path = flowerPath, color = blossomTint)
    drawPath(path = flowerPath, color = blossomOutline, style = Stroke(width = 1.dp.toPx()))

    val droplet = buildOrganicFluidBlobPath(
        cx = w - 70.dp.toPx(),
        cy = h * 0.30f,
        baseRadius = 8.dp.toPx(),
        wobble1 = 2.dp.toPx(),
        wobble2 = 1.2.dp.toPx(),
        phaseRad = 0.7f
    )
    drawPath(path = droplet, color = waveTint)
}
