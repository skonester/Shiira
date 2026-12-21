package com.skonester.shiira.browser.ui.screens.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.HapticPattern
import com.skonester.shiira.browser.feedback.SoundEvent
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full-featured "Sound & vibration" sub-screen rendered inside SettingsSubScreenContent.
 * Provides master toggles, "how much" volume & vibration intensity sliders with live dial ticks,
 * quick profile presets, waveform haptic testers, per-category toggles, and a 19-event interactive
 * Sound & Haptic Studio with live preview buttons.
 */
@Composable
fun SoundVibrationSettingsSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val chipBg = if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest

    val soundPercent = (settings.soundVolume.coerceIn(0f, 1f) * 100f).roundToInt()
    val hapticPercent = (settings.hapticIntensity.coerceIn(0.15f, 1f) * 100f).roundToInt()

    var lastSoundStep by remember { mutableIntStateOf(soundPercent / 5) }

    val enabledCategoriesCount = remember(settings) {
        listOf(
            settings.soundClick,
            settings.soundScroll,
            settings.soundDialTick,
            settings.soundTabEvents,
            settings.soundBookmarkEvents,
            settings.soundDownloadEvents,
            settings.soundPullRefresh,
            settings.soundPageLoaded,
            settings.soundAccountUpdates
        ).count { it }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // --- Section 1: Quick Profiles & Live Status ---
        SoundSectionLabel("QUICK PROFILES", accent)

        ExpressiveGroupedCard(
            index = 0,
            totalCount = 1,
            pastel = ShiiraPastelPalette.Purple,
            artSeed = 31,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExpressivePastelIconBadge(
                        icon = Icons.Outlined.GraphicEq,
                        pastel = ShiiraPastelPalette.Purple
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tactile feedback profile",
                            color = onSurface,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$enabledCategoriesCount of 9 categories active • ${if (settings.soundEnabled) "Sound $soundPercent%" else "Sound Muted"} • ${if (settings.hapticEnabled) "Haptics $hapticPercent%" else "Haptics Off"}",
                            color = onVariant,
                            fontSize = 12.5.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfilePresetChip(
                        label = "Balanced (Default)",
                        selected = settings.soundEnabled && settings.hapticEnabled &&
                            abs(settings.soundVolume - 0.10f) < 0.04f &&
                            abs(settings.hapticIntensity - 0.80f) < 0.04f &&
                            !settings.soundPageLoaded,
                        pastel = ShiiraPastelPalette.Purple,
                        testTag = "sound_preset_balanced",
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    soundEnabled = true,
                                    soundVolume = 0.10f,
                                    hapticEnabled = true,
                                    hapticIntensity = 0.80f,
                                    soundClick = true,
                                    soundScroll = true,
                                    soundDialTick = true,
                                    soundTabEvents = true,
                                    soundBookmarkEvents = true,
                                    soundDownloadEvents = true,
                                    soundPullRefresh = true,
                                    soundPageLoaded = false,
                                    soundAccountUpdates = true
                                )
                            }
                            ShiiraFeedback.preview(SoundEvent.SIGN_IN_OK, settings.copy(soundVolume = 0.10f, hapticIntensity = 0.80f))
                        }
                    )
                    ProfilePresetChip(
                        label = "Gentle & Quiet",
                        selected = settings.soundEnabled &&
                            settings.soundVolume <= 0.40f &&
                            !settings.soundScroll,
                        pastel = ShiiraPastelPalette.Mint,
                        testTag = "sound_preset_gentle",
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    soundEnabled = true,
                                    soundVolume = 0.35f,
                                    hapticEnabled = true,
                                    hapticIntensity = 0.45f,
                                    soundClick = true,
                                    soundScroll = false,
                                    soundDialTick = true,
                                    soundTabEvents = true,
                                    soundBookmarkEvents = true,
                                    soundDownloadEvents = true,
                                    soundPullRefresh = true,
                                    soundPageLoaded = false,
                                    soundAccountUpdates = true
                                )
                            }
                            ShiiraFeedback.preview(SoundEvent.CLICK, settings.copy(soundVolume = 0.35f, hapticIntensity = 0.45f))
                        }
                    )
                    ProfilePresetChip(
                        label = "Full Tactile (100%)",
                        selected = settings.soundEnabled && settings.hapticEnabled &&
                            settings.soundVolume >= 0.95f &&
                            settings.hapticIntensity >= 0.95f &&
                            settings.soundPageLoaded,
                        pastel = ShiiraPastelPalette.Peach,
                        testTag = "sound_preset_full",
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    soundEnabled = true,
                                    soundVolume = 1.0f,
                                    hapticEnabled = true,
                                    hapticIntensity = 1.0f,
                                    soundClick = true,
                                    soundScroll = true,
                                    soundDialTick = true,
                                    soundTabEvents = true,
                                    soundBookmarkEvents = true,
                                    soundDownloadEvents = true,
                                    soundPullRefresh = true,
                                    soundPageLoaded = true,
                                    soundAccountUpdates = true
                                )
                            }
                            ShiiraFeedback.preview(SoundEvent.BOOKMARK_ADD, settings.copy(soundVolume = 1.0f, hapticIntensity = 1.0f))
                        }
                    )
                    ProfilePresetChip(
                        label = "Haptics Only",
                        selected = !settings.soundEnabled && settings.hapticEnabled,
                        pastel = ShiiraPastelPalette.Cyan,
                        testTag = "sound_preset_haptics_only",
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    soundEnabled = false,
                                    hapticEnabled = true,
                                    hapticIntensity = 0.85f
                                )
                            }
                            ShiiraFeedback.previewHaptic(HapticPattern.SUCCESS, settings.copy(hapticEnabled = true, hapticIntensity = 0.85f))
                        }
                    )
                }
            }
        }

        // --- Section 2: Master Sound & Volume ("How much") ---
        SoundSectionLabel("SOUND EFFECTS & VOLUME", accent)

        ExpressiveGroupedCard(
            index = 0,
            totalCount = 2,
            pastel = ShiiraPastelPalette.Purple,
            artSeed = 32,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = !settings.soundEnabled
                        onUpdateSettings { it.copy(soundEnabled = next) }
                        if (next) {
                            ShiiraFeedback.preview(SoundEvent.CLICK, settings.copy(soundEnabled = true))
                        } else {
                            ShiiraFeedback.previewHaptic(HapticPattern.SELECTION, settings)
                        }
                    }
                    .testTag("switch_sound_enabled")
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressivePastelIconBadge(
                    icon = if (settings.soundEnabled) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                    pastel = if (settings.soundEnabled) ShiiraPastelPalette.Purple else ShiiraPastelPalette.Rose
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Browser sound effects",
                        color = onSurface,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (settings.soundEnabled) {
                            "Playing synthesized UI clicks, scroll ticks & event cues"
                        } else {
                            "All browser UI sounds are muted"
                        },
                        color = onVariant,
                        fontSize = 12.5.sp
                    )
                }
                ShiiraPillSwitch(
                    checked = settings.soundEnabled,
                    onCheckedChange = { next ->
                        onUpdateSettings { it.copy(soundEnabled = next) }
                        if (next) {
                            ShiiraFeedback.preview(SoundEvent.CLICK, settings.copy(soundEnabled = true))
                        }
                    }
                )
            }
        }

        ExpressiveGroupedCard(
            index = 1,
            totalCount = 2,
            pastel = ShiiraPastelPalette.Purple,
            artSeed = 32,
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
                            text = "Sound volume level",
                            color = onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Adjust how loud clicks, ticks, and chimes play (${soundLevelDescription(soundPercent)})",
                            color = onVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(ShiiraTokens.FullShape)
                                .background(ShiiraPastelPalette.Purple.container)
                                .padding(horizontal = 11.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "$soundPercent%",
                                color = ShiiraPastelPalette.Purple.onContainer,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FlowerPreviewButton(
                            pastel = ShiiraPastelPalette.Purple,
                            testTag = "test_sound_volume_button",
                            onClick = {
                                ShiiraFeedback.preview(SoundEvent.BOOKMARK_ADD, settings)
                            }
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
                        contentDescription = "Decrease sound volume",
                        chipBg = chipBg,
                        tint = onSurface,
                        onClick = {
                            val next = (settings.soundVolume - 0.10f).coerceIn(0f, 1f)
                            onUpdateSettings { it.copy(soundVolume = next, soundEnabled = next > 0f) }
                            ShiiraFeedback.preview(SoundEvent.DIAL_TICK, settings.copy(soundVolume = next))
                        }
                    )
                    Slider(
                        value = settings.soundVolume.coerceIn(0f, 1f),
                        onValueChange = { raw ->
                            val quantized = (raw * 20f).roundToInt() / 20f
                            val step = (quantized * 20f).roundToInt()
                            onUpdateSettings {
                                it.copy(
                                    soundVolume = quantized,
                                    soundEnabled = if (quantized > 0f) true else it.soundEnabled
                                )
                            }
                            if (step != lastSoundStep) {
                                lastSoundStep = step
                                ShiiraFeedback.dialTick(settings.copy(soundVolume = quantized, soundEnabled = true))
                            }
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slider_sound_volume")
                    )
                    StepCircleButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = "Increase sound volume",
                        chipBg = chipBg,
                        tint = onSurface,
                        onClick = {
                            val next = (settings.soundVolume + 0.10f).coerceIn(0f, 1f)
                            onUpdateSettings { it.copy(soundVolume = next, soundEnabled = true) }
                            ShiiraFeedback.preview(SoundEvent.DIAL_TICK, settings.copy(soundVolume = next, soundEnabled = true))
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(25 to 0.25f, 50 to 0.50f, 70 to 0.70f, 100 to 1.00f).forEach { (pct, value) ->
                        val isSelected = settings.soundEnabled && abs(settings.soundVolume - value) < 0.03f
                        QuickPercentPill(
                            label = "$pct%",
                            selected = isSelected,
                            pastel = ShiiraPastelPalette.Purple,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onUpdateSettings { it.copy(soundEnabled = true, soundVolume = value) }
                                ShiiraFeedback.preview(SoundEvent.CLICK, settings.copy(soundEnabled = true, soundVolume = value))
                            }
                        )
                    }
                }
            }
        }

        // --- Section 3: Master Vibration & Intensity ("How much") ---
        SoundVibrationHapticsMasterSection(
            settings = settings,
            hapticPercent = hapticPercent,
            onUpdateSettings = onUpdateSettings
        )

        SoundVibrationCategoriesAndStudioSection(
            settings = settings,
            onUpdateSettings = onUpdateSettings
        )
    }
}
