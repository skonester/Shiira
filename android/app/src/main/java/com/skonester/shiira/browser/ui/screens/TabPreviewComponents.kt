package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.IncognitoIcon
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import androidx.compose.material3.MaterialTheme
import com.skonester.shiira.browser.ui.theme.IncognitoBackground
import com.skonester.shiira.browser.ui.theme.IncognitoSurface
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

/**
 * Miniature 12-petal Shiira header badge for New Tab cards in the Tab Switcher header row,
 * avoiding a generic letter "N" avatar on blank tabs.
 */
@Composable
internal fun NewTabHeaderBadge(
    pastel: ShiiraPastelPair,
    isDark: Boolean,
    size: Dp = 24.dp
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
    if (isSimpleTheme) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Home,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.56f)
            )
        }
        return
    }

    val fill = if (isDark) pastel.container.copy(alpha = 0.24f) else pastel.container
    val stroke = if (isDark) pastel.container.copy(alpha = 0.45f) else pastel.onContainer.copy(alpha = 0.22f)
    val iconTint = if (isDark) pastel.container else pastel.onContainer

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = buildScallop12Path(this.size)
            drawPath(path = path, color = fill)
            drawPath(path = path, color = stroke, style = Stroke(width = 1.dp.toPx()))
        }
        Icon(
            imageVector = Icons.Default.Home,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

/**
 * Authentic miniature visual preview of the Shiira New Tab Page (or Incognito New Tab Page)
 * rendered inside a Tab Switcher card when `tab.isNewTab` is true.
 */
@Composable
internal fun NewTabPageCardPreview(
    isIncognito: Boolean,
    isDark: Boolean
) {
    if (isIncognito) {
        IncognitoNewTabCardPreview()
        return
    }

    val isSimpleTheme = LocalIsSimpleTheme.current
    val canvasBg = if (isSimpleTheme) MaterialTheme.colorScheme.background else if (isDark) ShiiraTokens.DarkBackground else ShiiraTokens.LightBackground
    val surfaceBg = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainer else if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val surfaceHigh = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else if (isDark) ShiiraTokens.DarkContainerHigh else ShiiraTokens.LightContainerHigh
    val titleColor = if (isSimpleTheme) MaterialTheme.colorScheme.onSurface else if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val subColor = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val searchBadgeBg = when {
        isSimpleTheme -> surfaceHigh
        isDark -> ShiiraTokens.DarkContainerHighest
        else -> ShiiraTokens.CardPurple
    }
    val searchBadgeIcon = when {
        isSimpleTheme -> subColor
        isDark -> ShiiraTokens.CardPurple
        else -> ShiiraTokens.OnCardPurple
    }

    val bentoColors = listOf(
        ShiiraTokens.CardPurple to ShiiraTokens.OnCardPurple,
        ShiiraTokens.CardMint to ShiiraTokens.OnCardMint,
        ShiiraTokens.CardBlue to ShiiraTokens.OnCardBlue,
        ShiiraTokens.CardPeach to ShiiraTokens.OnCardPeach,
        ShiiraTokens.CardCyan to ShiiraTokens.OnCardCyan,
        ShiiraTokens.CardRose to ShiiraTokens.OnCardRose
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Miniature top bar: avatar dot on left, pill + dots on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSimpleTheme) surfaceHigh
                        else ShiiraTokens.CardPurple.copy(alpha = if (isDark) 0.35f else 0.85f)
                    )
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(10.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(
                        if (isSimpleTheme) surfaceHigh
                        else ShiiraTokens.CardMint.copy(alpha = if (isDark) 0.30f else 0.85f)
                    )
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSimpleTheme) surfaceHigh
                        else ShiiraTokens.CardBlue.copy(alpha = if (isDark) 0.32f else 0.85f)
                    )
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Wordmark header matching ChromeHomeScreen
        Text(
            text = stringResource(R.string.app_name),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Miniature SearchPill with search badge and mic button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(ShiiraTokens.FullShape)
                .background(surfaceBg)
                .border(
                    width = 0.8.dp,
                    color = subColor.copy(alpha = 0.16f),
                    shape = ShiiraTokens.FullShape
                )
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(searchBadgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = searchBadgeIcon,
                    modifier = Modifier.size(9.dp)
                )
            }
            Spacer(modifier = Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(subColor.copy(alpha = 0.25f))
            )
            Spacer(modifier = Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isSimpleTheme -> surfaceHigh
                            isDark -> ShiiraTokens.CardPurple.copy(alpha = 0.24f)
                            else -> ShiiraTokens.CardPurple
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = searchBadgeIcon,
                    modifier = Modifier.size(8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Miniature 2x3 quick-access shortcut grid
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (row in 0 until 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0 until 3) {
                        val (bg, fg) = bentoColors[row * 3 + col]
                        val tileBg = when {
                            isSimpleTheme -> surfaceBg
                            isDark -> bg.copy(alpha = 0.20f)
                            else -> bg
                        }
                        val tileFg = when {
                            isSimpleTheme -> subColor
                            isDark -> bg
                            else -> fg
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(tileBg)
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(tileFg.copy(alpha = if (isSimpleTheme) 0.45f else 0.75f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(3.dp)
                                    .clip(ShiiraTokens.FullShape)
                                    .background(tileFg.copy(alpha = if (isSimpleTheme) 0.35f else 0.65f))
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Miniature Privacy Shield + Most Visited preview strip at bottom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(surfaceHigh)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSimpleTheme) subColor.copy(alpha = 0.40f)
                        else ShiiraTokens.CardMint.copy(alpha = if (isDark) 0.45f else 0.95f)
                    )
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height(3.dp)
                        .clip(ShiiraTokens.FullShape)
                        .background(titleColor.copy(alpha = 0.55f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.42f)
                        .height(2.5.dp)
                        .clip(ShiiraTokens.FullShape)
                        .background(subColor.copy(alpha = 0.40f))
                )
            }
        }
    }
}

@Composable
private fun IncognitoNewTabCardPreview() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IncognitoBackground)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .clip(ShiiraTokens.FullShape)
                .background(IncognitoSurface)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = ShiiraTokens.CardPurple.copy(alpha = 0.85f),
                modifier = Modifier.size(10.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.5.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(Color.White.copy(alpha = 0.28f))
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(IncognitoSurface),
                contentAlignment = Alignment.Center
            ) {
                IncognitoIcon(size = 20.dp, tint = ShiiraTokens.CardPurple)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.incognito_badge),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(IncognitoSurface)
                .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.82f)
                    .height(3.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(Color.White.copy(alpha = 0.35f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.58f)
                    .height(3.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(Color.White.copy(alpha = 0.22f))
            )
        }
    }
}

/**
 * Neutral webpage skeleton placeholder shown only when a non-new-tab webpage has not yet
 * painted a live bitmap thumbnail. Never displays a letter monogram or the app name.
 */
@Composable
internal fun NeutralPagePreviewPlaceholder(
    pastel: ShiiraPastelPair,
    isDark: Boolean
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
    val pageBg = if (isSimpleTheme && isDark) MaterialTheme.colorScheme.background else if (isDark) ShiiraTokens.DarkBackground else Color.White
    val blockPrimary = when {
        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDark -> pastel.container.copy(alpha = 0.16f)
        else -> pastel.container.copy(alpha = 0.55f)
    }
    val blockNeutral = when {
        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> ShiiraTokens.DarkContainerHigh
        else -> ShiiraTokens.LightContainerHigh
    }
    val lineTone = when {
        isSimpleTheme -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
        isDark -> ShiiraTokens.DarkOnSurfaceVariant.copy(alpha = 0.26f)
        else -> ShiiraTokens.LightOnSurfaceVariant.copy(alpha = 0.20f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Top navigation bar skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(blockPrimary)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(blockNeutral)
            )
        }

        // Hero banner skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(blockPrimary)
        )

        // Paragraph lines skeleton
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(5.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(lineTone)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(5.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(lineTone)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.54f)
                    .height(5.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(lineTone)
            )
        }

        // Secondary content card skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(blockNeutral)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(blockNeutral)
            )
        }
    }
}
