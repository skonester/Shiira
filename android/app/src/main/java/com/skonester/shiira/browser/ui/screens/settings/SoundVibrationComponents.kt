package com.skonester.shiira.browser.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.HapticPattern
import com.skonester.shiira.browser.feedback.SoundEvent
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import androidx.compose.material3.MaterialTheme
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.roundToInt

@Composable
internal fun SoundVibrationHapticsMasterSection(
    settings: BrowserSettings,
    hapticPercent: Int,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val chipBg = if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest
    var lastHapticStep by remember { mutableIntStateOf(hapticPercent / 5) }

    SoundSectionLabel("VIBRATION & HAPTICS INTENSITY", accent)

    ExpressiveGroupedCard(
        index = 0,
        totalCount = 2,
        pastel = ShiiraPastelPalette.Peach,
        artSeed = 33,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val next = !settings.hapticEnabled
                    onUpdateSettings { it.copy(hapticEnabled = next) }
                    if (next) {
                        ShiiraFeedback.previewHaptic(
                            HapticPattern.SUCCESS,
                            settings.copy(hapticEnabled = true)
                        )
                    }
                }
                .testTag("switch_haptic_enabled")
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExpressivePastelIconBadge(
                icon = Icons.Outlined.Vibration,
                pastel = if (settings.hapticEnabled) ShiiraPastelPalette.Peach else ShiiraPastelPalette.Rose
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Vibration & haptic waveforms",
                    color = onSurface,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (settings.hapticEnabled) {
                        "Crisp micro-pulses on taps, switches, pull-to-refresh & alerts"
                    } else {
                        "All browser vibrations are turned off"
                    },
                    color = onVariant,
                    fontSize = 12.5.sp
                )
            }
            ShiiraPillSwitch(
                checked = settings.hapticEnabled,
                onCheckedChange = { next ->
                    onUpdateSettings { it.copy(hapticEnabled = next) }
                    if (next) {
                        ShiiraFeedback.previewHaptic(
                            HapticPattern.SUCCESS,
                            settings.copy(hapticEnabled = true)
                        )
                    }
                }
            )
        }
    }

    ExpressiveGroupedCard(
        index = 1,
        totalCount = 2,
        pastel = ShiiraPastelPalette.Peach,
        artSeed = 33,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vibration strength",
                        color = onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Scale motor amplitude for taps and multi-pulse waveforms (${hapticLevelDescription(hapticPercent)})",
                        color = onVariant,
                        fontSize = 12.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(ShiiraTokens.FullShape)
                        .background(ShiiraPastelPalette.Peach.container)
                        .padding(horizontal = 11.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$hapticPercent%",
                        color = ShiiraPastelPalette.Peach.onContainer,
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StepCircleButton(
                    icon = Icons.Outlined.Remove,
                    contentDescription = "Decrease vibration strength",
                    chipBg = chipBg,
                    tint = onSurface,
                    onClick = {
                        val next = (settings.hapticIntensity - 0.10f).coerceIn(0.15f, 1f)
                        onUpdateSettings { it.copy(hapticIntensity = next, hapticEnabled = true) }
                        ShiiraFeedback.previewHaptic(
                            HapticPattern.SELECTION,
                            settings.copy(hapticIntensity = next, hapticEnabled = true)
                        )
                    }
                )
                Slider(
                    value = settings.hapticIntensity.coerceIn(0.15f, 1f),
                    onValueChange = { raw ->
                        val quantized = (raw * 20f).roundToInt() / 20f
                        val step = (quantized * 20f).roundToInt()
                        onUpdateSettings {
                            it.copy(
                                hapticIntensity = quantized,
                                hapticEnabled = true
                            )
                        }
                        if (step != lastHapticStep) {
                            lastHapticStep = step
                            ShiiraFeedback.previewHaptic(
                                HapticPattern.LIGHT,
                                settings.copy(hapticIntensity = quantized, hapticEnabled = true)
                            )
                        }
                    },
                    valueRange = 0.15f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("slider_haptic_intensity")
                )
                StepCircleButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = "Increase vibration strength",
                    chipBg = chipBg,
                    tint = onSurface,
                    onClick = {
                        val next = (settings.hapticIntensity + 0.10f).coerceIn(0.15f, 1f)
                        onUpdateSettings { it.copy(hapticIntensity = next, hapticEnabled = true) }
                        ShiiraFeedback.previewHaptic(
                            HapticPattern.SELECTION,
                            settings.copy(hapticIntensity = next, hapticEnabled = true)
                        )
                    }
                )
            }

            Text(
                text = "Tap a waveform below to test at $hapticPercent% intensity:",
                color = onVariant,
                fontSize = 11.5.sp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Light (10ms)" to HapticPattern.LIGHT,
                    "Select (16ms)" to HapticPattern.SELECTION,
                    "Success (2x)" to HapticPattern.SUCCESS,
                    "Warning (2x)" to HapticPattern.WARNING,
                    "Error (3x)" to HapticPattern.ERROR
                ).forEach { (label, pattern) ->
                    Box(
                        modifier = Modifier
                            .clip(ShiiraTokens.FullShape)
                            .background(chipBg)
                            .border(
                                width = 1.dp,
                                color = ShiiraPastelPalette.Peach.onContainer.copy(alpha = 0.15f),
                                shape = ShiiraTokens.FullShape
                            )
                            .clickable {
                                ShiiraFeedback.previewHaptic(
                                    pattern = pattern,
                                    settingsOverride = settings.copy(hapticEnabled = true)
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            color = onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SoundSectionLabel(text: String, accent: Color) {
    Text(
        text = text,
        color = accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
internal fun SoundToggleRowContent(
    title: String,
    subtitle: String,
    icon: ImageVector,
    pastel: ShiiraPastelPair,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                ShiiraFeedback.selection()
                onCheckedChange(!checked)
            }
            .testTag(testTag)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExpressivePastelIconBadge(
            icon = icon,
            pastel = pastel
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = onVariant,
                fontSize = 12.2.sp
            )
        }
        ShiiraPillSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
internal fun FlowerPreviewButton(
    pastel: ShiiraPastelPair,
    onClick: () -> Unit,
    testTag: String = ""
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val fill = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else if (isDark) ShiiraTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.85f)
    val stroke = if (isSimpleTheme) MaterialTheme.colorScheme.outlineVariant else if (isDark) pastel.container.copy(alpha = 0.30f) else pastel.onContainer.copy(alpha = 0.16f)
    val tint = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) pastel.container else pastel.onContainer

    Box(
        modifier = Modifier
            .size(36.dp)
            .then(
                if (isSimpleTheme) Modifier.clip(CircleShape).background(fill, CircleShape).border(1.dp, stroke, CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (!isSimpleTheme) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val flower = buildScallop12Path(size)
                drawPath(path = flower, color = fill)
                drawPath(path = flower, color = stroke, style = Stroke(width = 1.1.dp.toPx()))
            }
        }
        Icon(
            imageVector = Icons.Outlined.PlayArrow,
            contentDescription = "Preview sound and vibration",
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun StepCircleButton(
    icon: ImageVector,
    contentDescription: String,
    chipBg: Color,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(chipBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun QuickPercentPill(
    label: String,
    selected: Boolean,
    pastel: ShiiraPastelPair,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val bg = when {
        isSimpleTheme && selected -> MaterialTheme.colorScheme.primary
        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainerHigh
        selected -> pastel.container
        else -> if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest
    }
    val fg = when {
        isSimpleTheme && selected -> MaterialTheme.colorScheme.onPrimary
        isSimpleTheme -> MaterialTheme.colorScheme.onSurfaceVariant
        selected -> pastel.onContainer
        else -> if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

