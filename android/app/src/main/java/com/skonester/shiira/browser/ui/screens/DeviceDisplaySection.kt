package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.DeviceFormFactor
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.detectAutoDeviceFormFactor
import com.skonester.shiira.browser.ui.theme.readDeviceDefaultDpi
import com.skonester.shiira.browser.ui.theme.resolveDeviceFormFactor

internal const val MIN_CUSTOM_DPI = 160
internal const val MAX_CUSTOM_DPI = 640
internal const val SAFE_LOW_DPI_THRESHOLD = 240
internal const val SAFE_HIGH_DPI_THRESHOLD = 520

@Composable
fun DeviceDisplaySettingsSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onOpenTvSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val tokens = ShiiraTokens
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) tokens.DarkOnSurface else tokens.LightOnSurface
    val onVariant = if (isDark) tokens.DarkOnSurfaceVariant else tokens.LightOnSurfaceVariant

    val autoDetected = detectAutoDeviceFormFactor(context, config)
    val activeFormFactor = resolveDeviceFormFactor(settings.deviceFormFactor, context, config)

    val deviceDefaultDpi = remember(config.densityDpi) { readDeviceDefaultDpi(context, config) }
    val currentDeviceDpi = config.densityDpi.coerceAtLeast(MIN_CUSTOM_DPI)
    val appActiveDpi = if (settings.followDeviceDpi || settings.customDpi !in MIN_CUSTOM_DPI..MAX_CUSTOM_DPI) {
        currentDeviceDpi
    } else {
        settings.customDpi
    }

    var draftDpi by remember(appActiveDpi) { mutableIntStateOf(appActiveDpi) }
    var manualInput by remember(appActiveDpi) { mutableStateOf(appActiveDpi.toString()) }
    var pendingRiskyDpi by remember { mutableStateOf<Int?>(null) }

    fun applyDpiWithGuard(targetDpi: Int) {
        val clamped = targetDpi.coerceIn(MIN_CUSTOM_DPI, MAX_CUSTOM_DPI)
        if (clamped < SAFE_LOW_DPI_THRESHOLD || clamped > SAFE_HIGH_DPI_THRESHOLD) {
            pendingRiskyDpi = clamped
        } else {
            draftDpi = clamped
            manualInput = clamped.toString()
            onUpdateSettings { it.copy(followDeviceDpi = false, customDpi = clamped) }
        }
    }

    // 1. Device Type Selector
    ExpressiveSettingsSectionTitle("Device type")

    val deviceOptions = listOf(
        Triple(DeviceFormFactor.AUTO, Icons.Outlined.AutoAwesome, ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple)),
        Triple(DeviceFormFactor.PHONE, Icons.Outlined.Smartphone, ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue)),
        Triple(DeviceFormFactor.TABLET, Icons.Outlined.TabletAndroid, ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint)),
        Triple(DeviceFormFactor.DESKTOP, Icons.Outlined.DesktopWindows, ShiiraPastelPair(tokens.CardCyan, tokens.OnCardCyan)),
        Triple(DeviceFormFactor.ANDROID_TV, Icons.Outlined.Tv, ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach))
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        deviceOptions.forEachIndexed { idx, (formFactor, icon, pastel) ->
            val isSelected = settings.deviceFormFactor == formFactor
            val subtitleText = if (formFactor == DeviceFormFactor.AUTO) {
                "Auto-detected: ${autoDetected.displayName} (${config.screenWidthDp}dp wide)"
            } else {
                formFactor.subtitle
            }
            ExpressiveGroupedCard(
                index = idx,
                totalCount = deviceOptions.size,
                artSeed = 1
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onUpdateSettings { it.copy(deviceFormFactor = formFactor) }
                        }
                        .testTag("device_type_${formFactor.name.lowercase()}")
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressivePastelIconBadge(icon = icon, pastel = pastel)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formFactor.displayName,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = onSurface
                            )
                            if (formFactor == activeFormFactor && settings.deviceFormFactor == DeviceFormFactor.AUTO) {
                                Box(
                                    modifier = Modifier
                                        .clip(tokens.FullShape)
                                        .background(pastel.container)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Detected",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pastel.onContainer
                                    )
                                }
                            }
                        }
                        Text(
                            text = subtitleText,
                            fontSize = 13.sp,
                            color = onVariant
                        )
                    }
                    RadioButton(
                        selected = isSelected,
                        onClick = {
                            onUpdateSettings { it.copy(deviceFormFactor = formFactor) }
                        }
                    )
                }
            }
        }
    }

    if (activeFormFactor == DeviceFormFactor.ANDROID_TV ||
        settings.deviceFormFactor == DeviceFormFactor.ANDROID_TV ||
        autoDetected == DeviceFormFactor.ANDROID_TV
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle("Android TV & remote")
        val tvSummary = if (settings.tvPointerEnabled) {
            "Virtual pointer ON • ${settings.tvPointerStyle.label} • ${(settings.tvPointerSpeed * 100).toInt()}% speed"
        } else {
            "D-Pad focus mode • Overscan ${settings.tvOverscanMarginDp}dp"
        }
        ExpressiveGroupedCard(index = 0, totalCount = 1, artSeed = 5) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenTvSettings)
                    .testTag("device_open_tv_settings")
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.Gamepad,
                    pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Android TV & virtual pointer settings",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface
                    )
                    Text(
                        text = tvSummary,
                        fontSize = 13.sp,
                        color = onVariant
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = onVariant
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    // 2. Display DPI Live Status Bento Row (Default DPI, Current Device DPI, App DPI)
    ExpressiveSettingsSectionTitle("Display DPI overview")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DpiStatTile(
            label = "Device default",
            value = "$deviceDefaultDpi",
            caption = "Factory DPI",
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            modifier = Modifier.weight(1f)
        )
        DpiStatTile(
            label = "Device set",
            value = "$currentDeviceDpi",
            caption = "System DPI",
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            modifier = Modifier.weight(1f)
        )
        DpiStatTile(
            label = "Shiira app",
            value = "$appActiveDpi",
            caption = if (settings.followDeviceDpi) "Following" else "Custom",
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint),
            highlighted = !settings.followDeviceDpi,
            modifier = Modifier.weight(1f)
        )
    }

    Spacer(modifier = Modifier.height(14.dp))

    // 3. Follow Device DPI Toggle + Independent Custom DPI Controls
    ExpressiveSettingsSectionTitle("App DPI scaling")

    val totalDpiCards = if (settings.followDeviceDpi) 1 else 2

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ExpressiveGroupedCard(
            index = 0,
            totalCount = totalDpiCards,
            artSeed = 2
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val nextFollow = !settings.followDeviceDpi
                        onUpdateSettings {
                            it.copy(
                                followDeviceDpi = nextFollow,
                                customDpi = if (!nextFollow && it.customDpi !in MIN_CUSTOM_DPI..MAX_CUSTOM_DPI) {
                                    currentDeviceDpi
                                } else {
                                    it.customDpi
                                }
                            )
                        }
                    }
                    .testTag("device_follow_dpi_switch")
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.DisplaySettings,
                    pastel = ShiiraPastelPair(tokens.CardCyan, tokens.OnCardCyan)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Follow device DPI",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = onSurface
                    )
                    Text(
                        text = if (settings.followDeviceDpi) {
                            "Syncs automatically with Android display size ($currentDeviceDpi DPI)"
                        } else {
                            "Independent mode active — Shiira runs at $appActiveDpi DPI"
                        },
                        fontSize = 13.sp,
                        color = onVariant
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                ShiiraPillSwitch(
                    checked = settings.followDeviceDpi,
                    onCheckedChange = { follow ->
                        onUpdateSettings {
                            it.copy(
                                followDeviceDpi = follow,
                                customDpi = if (!follow && it.customDpi !in MIN_CUSTOM_DPI..MAX_CUSTOM_DPI) {
                                    currentDeviceDpi
                                } else {
                                    it.customDpi
                                }
                            )
                        }
                    }
                )
            }
        }

        if (!settings.followDeviceDpi) {
            CustomDpiControlCard(
                totalDpiCards = totalDpiCards,
                draftDpi = draftDpi,
                manualInput = manualInput,
                currentDeviceDpi = currentDeviceDpi,
                deviceDefaultDpi = deviceDefaultDpi,
                onDraftDpiChange = { nextDraft, nextInput ->
                    draftDpi = nextDraft
                    manualInput = nextInput
                },
                onManualInputChange = { nextInput -> manualInput = nextInput },
                onApplyDpi = { applyDpiWithGuard(it) },
                onResetToDeviceDpi = {
                    draftDpi = deviceDefaultDpi
                    manualInput = deviceDefaultDpi.toString()
                    onUpdateSettings {
                        it.copy(followDeviceDpi = true, customDpi = deviceDefaultDpi)
                    }
                }
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // 4. Explicit Safety Warning Banner & Confirmation Dialog
    DpiSafetyWarningAndDialog(
        pendingRiskyDpi = pendingRiskyDpi,
        onDismissRiskyDialog = { pendingRiskyDpi = null },
        onConfirmRiskyDpi = { riskyDpi ->
            draftDpi = riskyDpi
            manualInput = riskyDpi.toString()
            onUpdateSettings { it.copy(followDeviceDpi = false, customDpi = riskyDpi) }
            pendingRiskyDpi = null
        }
    )
}
