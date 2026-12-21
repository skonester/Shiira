package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.ShiiraSimpleThemeMode
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeFlowerToolbarButton(
    pastel: ShiiraPastelPair,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    gestureModifier: Modifier? = null,
    testTag: String,
    size: Dp = 44.dp,
    enabled: Boolean = true,
    activeHighlight: Boolean = false,
    content: @Composable (tint: Color) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val fill = when {
        activeHighlight -> MaterialTheme.colorScheme.primaryContainer
        isSimple -> if (isDark) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
        } else {
            Color.White.copy(alpha = 0.92f)
        }
        isDark -> ShiiraTokens.DarkContainerHighest
        else -> pastel.container.copy(alpha = 0.86f)
    }
    val stroke = when {
        activeHighlight -> MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.55f else 0.45f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.72f else 0.88f)
        isDark -> pastel.container.copy(alpha = 0.28f)
        else -> pastel.onContainer.copy(alpha = 0.14f)
    }
    val baseTint = when {
        activeHighlight -> MaterialTheme.colorScheme.onPrimaryContainer
        isSimple -> MaterialTheme.colorScheme.onSurface
        isDark -> pastel.container
        else -> pastel.onContainer
    }
    val tint = if (enabled) baseTint else baseTint.copy(alpha = 0.34f)
    val effectiveFill = if (enabled) fill else fill.copy(alpha = fill.alpha * 0.55f)
    val effectiveStroke = if (enabled) stroke else stroke.copy(alpha = stroke.alpha * 0.45f)
    val buttonShape = if (isSimple) RoundedCornerShape((size.value * 0.34f).dp) else CircleShape

    Box(
        modifier = Modifier
            .size(size)
            .clip(buttonShape)
            .then(
                if (isSimple) {
                    Modifier
                        .background(effectiveFill, buttonShape)
                        .border(0.9.dp, effectiveStroke, buttonShape)
                } else Modifier
            )
            .then(
                if (enabled) Modifier.desktopHoverAndFocus(shape = buttonShape) else Modifier
            )
            .then(
                when {
                    gestureModifier != null -> gestureModifier
                    onClick != null && onLongClick != null -> Modifier.combinedClickable(
                        enabled = enabled,
                        onClick = {
                            ShiiraFeedback.click()
                            onClick()
                        },
                        onLongClick = {
                            ShiiraFeedback.selection()
                            onLongClick()
                        }
                    )
                    onClick != null -> Modifier.clickable(enabled = enabled) {
                        ShiiraFeedback.click()
                        onClick()
                    }
                    else -> Modifier
                }
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (!isSimple) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val flowerPath = buildScallop12Path(this.size)
                drawPath(path = flowerPath, color = effectiveFill)
                drawPath(
                    path = flowerPath,
                    color = effectiveStroke,
                    style = Stroke(width = 1.15.dp.toPx())
                )
            }
        }
        content(tint)
    }
}

/**
 * Paints Shiira's signature pastel atmospheric backdrop behind the webpage address bar
 * without adding a single pixel of extra height.
 */
internal fun DrawScope.drawWebToolbarExpressiveBackdrop(
    isDark: Boolean,
    isIncognito: Boolean
) {
    if (ShiiraSimpleThemeMode.isActive) return
    val leftAccent = ShiiraPastelPalette.Purple.container
    val midAccent = if (isIncognito) ShiiraPastelPalette.Blue.container else ShiiraPastelPalette.Mint.container
    val rightAccent = if (isIncognito) ShiiraPastelPalette.Purple.container else ShiiraPastelPalette.Cyan.container
    val edgeAlpha = when {
        isIncognito -> 0.16f
        isDark -> 0.13f
        else -> 0.34f
    }
    val midAlpha = when {
        isIncognito -> 0.06f
        isDark -> 0.05f
        else -> 0.16f
    }

    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                leftAccent.copy(alpha = edgeAlpha),
                midAccent.copy(alpha = midAlpha),
                rightAccent.copy(alpha = edgeAlpha)
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )

    val ribbonColor = when {
        isIncognito -> ShiiraPastelPalette.Purple.container.copy(alpha = 0.09f)
        isDark -> ShiiraPastelPalette.Cyan.container.copy(alpha = 0.07f)
        else -> ShiiraPastelPalette.Peach.container.copy(alpha = 0.38f)
    }
    drawPath(
        path = buildWaveRibbonPath(
            width = size.width,
            height = size.height,
            startXRatio = 0.24f,
            crestRatio = 0.36f
        ),
        color = ribbonColor
    )

    val bloomColor = when {
        isIncognito -> ShiiraPastelPalette.Blue.container.copy(alpha = 0.10f)
        isDark -> ShiiraPastelPalette.Purple.container.copy(alpha = 0.08f)
        else -> ShiiraPastelPalette.Purple.container.copy(alpha = 0.42f)
    }
    drawPath(
        path = buildPolarFlowerPath(
            cx = 16.dp.toPx(),
            cy = size.height * 0.28f,
            baseRadius = 32.dp.toPx(),
            amplitude = 4.5.dp.toPx(),
            petals = 12,
            phaseRad = 0.15f
        ),
        color = bloomColor
    )

    val rightBloomColor = when {
        isIncognito -> ShiiraPastelPalette.Purple.container.copy(alpha = 0.10f)
        isDark -> ShiiraPastelPalette.Peach.container.copy(alpha = 0.07f)
        else -> ShiiraPastelPalette.Cyan.container.copy(alpha = 0.36f)
    }
    drawPath(
        path = buildPolarFlowerPath(
            cx = size.width - 14.dp.toPx(),
            cy = size.height * 0.78f,
            baseRadius = 30.dp.toPx(),
            amplitude = 4.dp.toPx(),
            petals = 12,
            phaseRad = 0.42f
        ),
        color = rightBloomColor
    )
}

@Composable
internal fun ScallopSecurityBadge(
    isIncognito: Boolean,
    isSecure: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val isSimple = LocalIsSimpleTheme.current
    val fill = when {
        isIncognito -> if (isDark) ShiiraPastelPalette.Purple.container.copy(alpha = 0.24f) else ShiiraPastelPalette.Purple.container
        !isSecure -> MaterialTheme.colorScheme.errorContainer
        else -> if (isDark) ShiiraPastelPalette.Mint.container.copy(alpha = 0.22f) else ShiiraPastelPalette.Mint.container
    }
    val stroke = when {
        isIncognito -> if (isDark) ShiiraPastelPalette.Purple.container.copy(alpha = 0.36f) else ShiiraPastelPalette.Purple.onContainer.copy(alpha = 0.18f)
        !isSecure -> MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
        else -> if (isDark) ShiiraPastelPalette.Mint.container.copy(alpha = 0.32f) else ShiiraPastelPalette.Mint.onContainer.copy(alpha = 0.16f)
    }
    val simpleFill = when {
        isIncognito -> Color(0xFF3A3550)
        !isSecure -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.72f)
    }
    val tint = when {
        isSimple && !isSecure -> MaterialTheme.colorScheme.error
        isSimple -> MaterialTheme.colorScheme.primary
        isIncognito -> if (isDark) ShiiraPastelPalette.Purple.container else ShiiraPastelPalette.Purple.onContainer
        !isSecure -> MaterialTheme.colorScheme.error
        else -> if (isDark) ShiiraPastelPalette.Mint.container else ShiiraPastelPalette.Mint.onContainer
    }

    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .then(if (isSimple) Modifier.background(simpleFill, CircleShape) else Modifier)
            .clickable {
                ShiiraFeedback.click()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (!isSimple) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = buildScallop12Path(size)
                drawPath(path = path, color = fill)
                drawPath(path = path, color = stroke, style = Stroke(width = 0.9.dp.toPx()))
            }
        }
        when {
            isIncognito -> IncognitoIcon(size = 14.dp, tint = tint)
            !isSecure -> Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = stringResource(R.string.cd_page_info),
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            else -> Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = stringResource(R.string.cd_page_info),
                tint = tint,
                modifier = Modifier.size(13.5.dp)
            )
        }
    }
}
