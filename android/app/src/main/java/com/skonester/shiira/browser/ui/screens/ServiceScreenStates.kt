package com.skonester.shiira.browser.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.buildPolarFlowerPath
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import com.skonester.shiira.browser.ui.components.buildWaveRibbonPath
import com.skonester.shiira.browser.ui.components.companionPastelPair
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import androidx.compose.material3.MaterialTheme
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

@Composable
internal fun ServiceScallopActionButton(
    icon: ImageVector,
    contentDescription: String,
    fill: Color,
    stroke: Color,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .then(
                if (isSimpleTheme) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                else Modifier
            )
            .clickable {
                ShiiraFeedback.click()
                onClick()
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (!isSimpleTheme) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = buildScallop12Path(size)
                drawPath(path = path, color = fill)
                drawPath(path = path, color = stroke, style = Stroke(width = 1.15.dp.toPx()))
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun ServiceLoadingSkeleton(
    canvasBg: Color,
    isDark: Boolean,
    pastel: ShiiraPastelPair
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
    val transition = rememberInfiniteTransition(label = "service_skeleton_pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val cardColor = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainer else if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val barColor = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHighest else if (isDark) ShiiraTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.65f)
    val subBarColor = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else if (isDark) ShiiraTokens.DarkContainerHigh else ShiiraTokens.LightContainerHighest

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("service_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(ShiiraTokens.FullShape)
                .background(cardColor.copy(alpha = pulseAlpha))
        )

        Spacer(Modifier.height(2.dp))

        repeat(6) { index ->
            val topRadius = if (index == 0) 22.dp else 6.dp
            val bottomRadius = if (index == 5) 22.dp else 6.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            topStart = topRadius,
                            topEnd = topRadius,
                            bottomStart = bottomRadius,
                            bottomEnd = bottomRadius
                        )
                    )
                    .background(cardColor)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(barColor.copy(alpha = pulseAlpha))
                )
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.58f else 0.72f)
                            .height(13.dp)
                            .clip(ShiiraTokens.FullShape)
                            .background(barColor.copy(alpha = pulseAlpha))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.90f)
                            .height(10.dp)
                            .clip(ShiiraTokens.FullShape)
                            .background(subBarColor.copy(alpha = pulseAlpha))
                    )
                }
            }
        }
    }
}

@Composable
internal fun ServiceErrorCard(
    serviceTitle: String,
    canvasBg: Color,
    isDark: Boolean,
    pastel: ShiiraPastelPair,
    onRetry: () -> Unit
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
    val companion = companionPastelPair(pastel)
    val cardBg = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainer else if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val onSurface = if (isSimpleTheme) MaterialTheme.colorScheme.onSurface else if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val accent = if (isSimpleTheme) MaterialTheme.colorScheme.primary else if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary
    val onAccent = if (isSimpleTheme) MaterialTheme.colorScheme.onPrimary else if (isDark) ShiiraTokens.DarkOnPrimary else ShiiraTokens.LightOnPrimary
    val border = if (isSimpleTheme) MaterialTheme.colorScheme.outlineVariant else if (isDark) pastel.container.copy(alpha = 0.24f) else pastel.onContainer.copy(alpha = 0.14f)
    val badgeFill = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else if (isDark) ShiiraTokens.DarkContainerHighest else pastel.container
    val badgeTint = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) pastel.container else pastel.onContainer

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .drawBehind {
                drawAmbientSettingsCanvas(
                    isDark = isDark,
                    primaryPastel = pastel,
                    includeTopGradientWash = false
                )
            }
            .padding(24.dp)
            .testTag("service_error_card"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = ShiiraTokens.CardShape,
            color = cardBg,
            modifier = Modifier
                .fillMaxWidth()
                .clip(ShiiraTokens.CardShape)
                .border(1.dp, border, ShiiraTokens.CardShape)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!isSimpleTheme) {
                            Modifier.drawBehind {
                                drawPath(
                                    path = buildWaveRibbonPath(size.width, size.height, startXRatio = 0.25f, crestRatio = 0.30f),
                                    color = if (isDark) companion.container.copy(alpha = 0.09f) else companion.container.copy(alpha = 0.42f)
                                )
                                drawPath(
                                    path = buildPolarFlowerPath(
                                        cx = size.width - 26.dp.toPx(),
                                        cy = 28.dp.toPx(),
                                        baseRadius = 38.dp.toPx(),
                                        amplitude = 6.dp.toPx(),
                                        petals = 12,
                                        phaseRad = 0.22f
                                    ),
                                    color = if (isDark) pastel.container.copy(alpha = 0.12f) else pastel.container.copy(alpha = 0.62f)
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .then(
                            if (isSimpleTheme) Modifier.clip(CircleShape).background(badgeFill, CircleShape)
                            else Modifier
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
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.service_cant_reach_fmt, serviceTitle),
                    color = onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.service_error_body),
                    color = onVariant,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(22.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(ShiiraTokens.FullShape)
                        .background(accent)
                        .clickable { onRetry() }
                        .testTag("service_error_retry"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.service_retry),
                            color = onAccent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
