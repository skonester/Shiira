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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.TvPointerColor
import com.skonester.shiira.browser.data.TvPointerSize
import com.skonester.shiira.browser.data.TvPointerStyle
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.tv.drawTvPointerGraphic
import kotlin.math.roundToInt

@Composable
internal fun TvPointerSpeedAndFeelSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val speedPct = (settings.tvPointerSpeed * 100f).roundToInt()
    val scrollPct = (settings.tvEdgeScrollSpeed * 100f).roundToInt()

    ExpressiveSettingsSectionTitle("Pointer speed & feel")
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ExpressiveGroupedCard(index = 0, totalCount = 4, pastel = ShiiraPastelPalette.Purple, artSeed = 4) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExpressivePastelIconBadge(icon = Icons.Outlined.Speed, pastel = ShiiraPastelPalette.Purple)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Pointer movement speed", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = onSurface)
                        Text("Adjust cursor velocity across large TV screens", fontSize = 12.5.sp, color = onVariant)
                    }
                    Text(
                        text = "$speedPct%",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.tvPointerSpeed,
                    onValueChange = { raw ->
                        val snapped = (raw * 10f).roundToInt() / 10f
                        onUpdateSettings { it.copy(tvPointerSpeed = snapped.coerceIn(0.4f, 2.5f)) }
                    },
                    valueRange = 0.4f..2.5f,
                    modifier = Modifier.fillMaxWidth().testTag("tv_pointer_speed_slider")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.6f to "Slow", 1.0f to "Normal", 1.5f to "Fast", 2.1f to "Turbo").forEach { (v, label) ->
                        TvChoiceChip(
                            label = label,
                            selected = kotlin.math.abs(settings.tvPointerSpeed - v) < 0.08f,
                            pastel = ShiiraPastelPalette.Purple,
                            testTag = "tv_speed_preset_${label.lowercase()}",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                ShiiraFeedback.dialTick()
                                onUpdateSettings { it.copy(tvPointerSpeed = v) }
                            }
                        )
                    }
                }
            }
        }

        TvToggleRowCard(
            index = 1,
            totalCount = 4,
            icon = Icons.Outlined.Speed,
            pastel = ShiiraPastelPalette.Cyan,
            title = "Smooth hold acceleration",
            subtitle = "Starts precise for small links, accelerates when holding D-Pad",
            checked = settings.tvPointerAcceleration,
            testTag = "tv_setting_pointer_accel",
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(tvPointerAcceleration = enabled) } }
        )

        ExpressiveGroupedCard(index = 2, totalCount = 4, pastel = ShiiraPastelPalette.Mint, artSeed = 5) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExpressivePastelIconBadge(icon = Icons.Outlined.SwapVert, pastel = ShiiraPastelPalette.Mint)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Edge auto-scroll speed", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = onSurface)
                        Text("Scrolls web pages & menus when pushing pointer to screen edge", fontSize = 12.5.sp, color = onVariant)
                    }
                    Text(
                        text = "$scrollPct%",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.tvEdgeScrollSpeed,
                    onValueChange = { raw ->
                        val snapped = (raw * 10f).roundToInt() / 10f
                        onUpdateSettings { it.copy(tvEdgeScrollSpeed = snapped.coerceIn(0.5f, 2.0f)) }
                    },
                    valueRange = 0.5f..2.0f,
                    modifier = Modifier.fillMaxWidth().testTag("tv_edge_scroll_slider")
                )
            }
        }

        ExpressiveGroupedCard(index = 3, totalCount = 4, pastel = ShiiraPastelPalette.Blue, artSeed = 6) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExpressivePastelIconBadge(icon = Icons.Outlined.Timer, pastel = ShiiraPastelPalette.Blue)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Auto-hide idle pointer", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = onSurface)
                        Text("Fades pointer out while watching fullscreen TV videos", fontSize = 12.5.sp, color = onVariant)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Never", 5 to "5 sec", 8 to "8 sec", 15 to "15 sec").forEach { (sec, label) ->
                        TvChoiceChip(
                            label = label,
                            selected = settings.tvPointerAutoHideSec == sec,
                            pastel = ShiiraPastelPalette.Blue,
                            testTag = "tv_autohide_$sec",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                ShiiraFeedback.selection()
                                onUpdateSettings { it.copy(tvPointerAutoHideSec = sec) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvPointerAppearanceSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant

    ExpressiveSettingsSectionTitle("Pointer appearance")
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // Style Picker
        ExpressiveGroupedCard(index = 0, totalCount = 3, pastel = ShiiraPastelPalette.Rose, artSeed = 7) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Pointer style", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = onSurface)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvPointerStyle.entries.forEach { style ->
                        val selected = settings.tvPointerStyle == style
                        val pillBg = if (selected) {
                            if (isDark) ShiiraPastelPalette.Rose.container.copy(alpha = 0.28f) else ShiiraPastelPalette.Rose.container
                        } else {
                            if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHigh
                        }
                        val pillBorder = if (selected) MaterialTheme.colorScheme.primary else onVariant.copy(alpha = 0.16f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(pillBg)
                                .border(if (selected) 1.5.dp else 1.dp, pillBorder, RoundedCornerShape(16.dp))
                                .clickable {
                                    ShiiraFeedback.selection()
                                    onUpdateSettings { it.copy(tvPointerStyle = style) }
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .testTag("tv_style_${style.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Canvas(modifier = Modifier.size(28.dp)) {
                                drawTvPointerGraphic(
                                    origin = Offset(size.width * 0.34f, size.height * 0.20f),
                                    pointerPx = 20.dp.toPx(),
                                    style = style,
                                    fillColor = settings.tvPointerColor.fillColor,
                                    strokeColor = settings.tvPointerColor.strokeColor
                                )
                            }
                            Text(
                                text = style.label.substringBefore(" "),
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Size Picker
        ExpressiveGroupedCard(index = 1, totalCount = 3, pastel = ShiiraPastelPalette.Mint, artSeed = 8) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Pointer size", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = onSurface)
                Text("Larger pointers are easier to track on 55\"+ 4K TVs", fontSize = 12.5.sp, color = onVariant)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TvPointerSize.entries.forEach { sz ->
                        TvChoiceChip(
                            label = if (sz == TvPointerSize.EXTRA_LARGE) "XL" else sz.label,
                            selected = settings.tvPointerSize == sz,
                            pastel = ShiiraPastelPalette.Mint,
                            testTag = "tv_size_${sz.name.lowercase()}",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                ShiiraFeedback.selection()
                                onUpdateSettings { it.copy(tvPointerSize = sz) }
                            }
                        )
                    }
                }
            }
        }

        // Color Swatch Picker
        ExpressiveGroupedCard(index = 2, totalCount = 3, pastel = ShiiraPastelPalette.Purple, artSeed = 9) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExpressivePastelIconBadge(icon = Icons.Outlined.Palette, pastel = ShiiraPastelPalette.Purple)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Pointer color", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = onSurface)
                        Text("High-contrast outline stays visible on any webpage", fontSize = 12.5.sp, color = onVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvPointerColor.entries.forEach { pc ->
                        val selected = settings.tvPointerColor == pc
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(pc.fillColor)
                                .border(
                                    width = if (selected) 3.dp else 1.5.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else pc.strokeColor.copy(alpha = 0.7f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    ShiiraFeedback.selection()
                                    onUpdateSettings { it.copy(tvPointerColor = pc) }
                                }
                                .testTag("tv_color_${pc.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = pc.label,
                                    tint = pc.strokeColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvChoiceChip(
    label: String,
    selected: Boolean,
    pastel: ShiiraPastelPair,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val bg = when {
        selected -> if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.container
        isDark -> ShiiraTokens.DarkContainerHighest
        else -> ShiiraTokens.LightContainerHigh
    }
    val fg = when {
        selected -> if (isDark) pastel.container else pastel.onContainer
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }
    val border = if (selected) fg.copy(alpha = 0.55f) else fg.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .height(36.dp)
            .clip(ShiiraTokens.FullShape)
            .background(bg)
            .border(if (selected) 1.3.dp else 0.9.dp, border, ShiiraTokens.FullShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
