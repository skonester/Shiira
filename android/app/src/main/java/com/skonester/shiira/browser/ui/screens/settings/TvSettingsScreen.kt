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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdsClick
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.tv.drawTvPointerGraphic
import kotlin.math.roundToInt

@Composable
fun TvSettingsSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant

    // 1. Live Split Light/Dark Virtual Pointer Preview
    ExpressiveSettingsSectionTitle("Live pointer preview")
    TvLivePointerPreviewCard(settings = settings, onSurface = onSurface, onVariant = onVariant)

    Spacer(Modifier.height(14.dp))

    // 2. Navigation Mode & TV Behavior Toggles
    ExpressiveSettingsSectionTitle("Remote & TV navigation")
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        TvToggleRowCard(
            index = 0,
            totalCount = 4,
            icon = Icons.Outlined.AdsClick,
            pastel = ShiiraPastelPalette.Purple,
            title = "Virtual pointer (Air-Mouse)",
            subtitle = if (settings.tvPointerEnabled) {
                "D-Pad moves on-screen pointer, OK clicks anywhere"
            } else {
                "Standard Android TV D-Pad focus navigation active"
            },
            checked = settings.tvPointerEnabled,
            testTag = "tv_setting_pointer_enabled",
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(tvPointerEnabled = enabled) } }
        )
        TvToggleRowCard(
            index = 1,
            totalCount = 4,
            icon = Icons.Outlined.Keyboard,
            pastel = ShiiraPastelPalette.Blue,
            title = "Auto-pause pointer on keyboard",
            subtitle = "Yields D-Pad to the TV keyboard while typing URLs or forms",
            checked = settings.tvAutoPausePointerOnKeyboard,
            testTag = "tv_setting_auto_pause_kb",
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(tvAutoPausePointerOnKeyboard = enabled) } }
        )
        TvToggleRowCard(
            index = 2,
            totalCount = 4,
            icon = Icons.Outlined.Gamepad,
            pastel = ShiiraPastelPalette.Mint,
            title = "Show TV quick control bar",
            subtitle = "Floating corner pill for 1-click Pointer/D-Pad switch & scroll",
            checked = settings.tvShowQuickBar,
            testTag = "tv_setting_quick_bar",
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(tvShowQuickBar = enabled) } }
        )
        TvToggleRowCard(
            index = 3,
            totalCount = 4,
            icon = Icons.Outlined.DesktopWindows,
            pastel = ShiiraPastelPalette.Cyan,
            title = "Desktop layout by default on TV",
            subtitle = "Loads full 16:9 widescreen desktop sites automatically",
            checked = settings.tvForceDesktopSite,
            testTag = "tv_setting_desktop_default",
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(tvForceDesktopSite = enabled) } }
        )
    }

    Spacer(Modifier.height(14.dp))

    // 3. Pointer Speed, Acceleration, Edge Scroll & Auto-Hide
    TvPointerSpeedAndFeelSection(settings = settings, onUpdateSettings = onUpdateSettings)

    Spacer(Modifier.height(14.dp))

    // 4. Pointer Style, Size & Color Customization
    TvPointerAppearanceSection(settings = settings, onUpdateSettings = onUpdateSettings)

    Spacer(Modifier.height(14.dp))

    // 5. TV Screen Overscan Safe Margin
    ExpressiveSettingsSectionTitle("TV screen & overscan")
    ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Peach, artSeed = 9) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpressivePastelIconBadge(icon = Icons.Outlined.AspectRatio, pastel = ShiiraPastelPalette.Peach)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Overscan safe margin", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = onSurface)
                    Text(
                        text = if (settings.tvOverscanMarginDp == 0) {
                            "Full edge-to-edge TV screen (recommended for modern TVs)"
                        } else {
                            "Adds ${settings.tvOverscanMarginDp}dp border padding if TV clips edges"
                        },
                        fontSize = 12.5.sp,
                        color = onVariant
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            val marginOptions = listOf(0 to "Full (0dp)", 8 to "8dp", 16 to "16dp", 24 to "24dp")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                marginOptions.forEach { (marginDp, label) ->
                    val selected = settings.tvOverscanMarginDp == marginDp
                    TvChoiceChip(
                        label = label,
                        selected = selected,
                        pastel = ShiiraPastelPalette.Peach,
                        testTag = "tv_overscan_$marginDp",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            ShiiraFeedback.selection()
                            onUpdateSettings { it.copy(tvOverscanMarginDp = marginDp) }
                        }
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(14.dp))

    // 6. Remote Shortcuts Legend
    ExpressiveSettingsSectionTitle("Remote control guide")
    ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Blue, artSeed = 11) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpressivePastelIconBadge(icon = Icons.Outlined.Tv, pastel = ShiiraPastelPalette.Blue)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Supported TV remote keys", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = onSurface)
                    Text("Works with Android TV, Google TV & Bluetooth remotes", fontSize = 12.sp, color = onVariant)
                }
            }
            val bindings = listOf(
                "D-Pad Arrows" to "Move pointer smoothly & edge-scroll pages",
                "OK / Center" to "Click links, buttons & video controls",
                "Hold OK" to "Long-press for context menus & editing",
                "Menu / Info" to "Instant switch between Pointer & D-Pad Focus",
                "Ch+ / Ch-" to "Fast page scroll up & down",
                "Rewind / FF" to "Navigate Back & Forward",
                "Search / Mic" to "Open address bar & search"
            )
            bindings.forEach { (keyName, action) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = keyName,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) ShiiraPastelPalette.Blue.container else ShiiraPastelPalette.Blue.onContainer
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = action,
                        fontSize = 12.5.sp,
                        color = onVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TvLivePointerPreviewCard(
    settings: BrowserSettings,
    onSurface: Color,
    onVariant: Color
) {
    val speedPct = (settings.tvPointerSpeed * 100f).roundToInt()
    val previewShape = RoundedCornerShape(20.dp)
    ExpressiveGroupedCard(index = 0, totalCount = 1, pastel = ShiiraPastelPalette.Purple, artSeed = 3) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(previewShape)
                    .border(1.dp, onVariant.copy(alpha = 0.22f), previewShape)
            ) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxSize().background(Color(0xFFF6F7FB)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTvPointerGraphic(
                            origin = Offset(size.width * 0.44f, size.height * 0.34f),
                            pointerPx = settings.tvPointerSize.sizeDp.dp.toPx(),
                            style = settings.tvPointerStyle,
                            fillColor = settings.tvPointerColor.fillColor,
                            strokeColor = settings.tvPointerColor.strokeColor
                        )
                    }
                    Text(
                        text = "Light Web",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF475569),
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                    )
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxSize().background(Color(0xFF14161D)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTvPointerGraphic(
                            origin = Offset(size.width * 0.44f, size.height * 0.34f),
                            pointerPx = settings.tvPointerSize.sizeDp.dp.toPx(),
                            style = settings.tvPointerStyle,
                            fillColor = settings.tvPointerColor.fillColor,
                            strokeColor = settings.tvPointerColor.strokeColor
                        )
                    }
                    Text(
                        text = "Dark Web",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "${settings.tvPointerStyle.label} • ${settings.tvPointerSize.label} • ${settings.tvPointerColor.label} • ${speedPct}% speed",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = onSurface
            )
        }
    }
}

@Composable
internal fun TvToggleRowCard(
    index: Int,
    totalCount: Int,
    icon: ImageVector,
    pastel: ShiiraPastelPair,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    ExpressiveGroupedCard(index = index, totalCount = totalCount, pastel = pastel, artSeed = index + 2) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    ShiiraFeedback.selection()
                    onCheckedChange(!checked)
                }
                .testTag(testTag)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressivePastelIconBadge(icon = icon, pastel = pastel)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = onSurface)
                Text(subtitle, fontSize = 12.5.sp, color = onVariant)
            }
            Spacer(Modifier.width(10.dp))
            ShiiraPillSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
