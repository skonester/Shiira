package com.skonester.shiira.browser.ui.screens.settings

import androidx.compose.material3.MaterialTheme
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.SoundEvent
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

private data class SoundCategoryItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val pastel: ShiiraPastelPair,
    val checked: Boolean,
    val previewEvent: SoundEvent,
    val testTag: String,
    val onToggle: (Boolean) -> Unit
)

@Composable
internal fun SoundVibrationCategoriesAndStudioSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val chipBg = if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest

    // --- Section 4: System & Incognito Behavior ---
    SoundSectionLabel("BEHAVIOR & PRIVACY", accent)

    ExpressiveGroupedCard(
        index = 0,
        totalCount = 2,
        pastel = ShiiraPastelPalette.Cyan,
        artSeed = 34,
        modifier = Modifier.fillMaxWidth()
    ) {
        SoundToggleRowContent(
            title = "Follow system touch sounds",
            subtitle = "Mute browser sounds automatically when Android system Touch Sounds are turned off",
            icon = Icons.Outlined.Tune,
            pastel = ShiiraPastelPalette.Cyan,
            checked = settings.followSystemTouchSounds,
            testTag = "switch_respect_system_sounds",
            onCheckedChange = { next ->
                onUpdateSettings { it.copy(followSystemTouchSounds = next) }
            }
        )
    }

    ExpressiveGroupedCard(
        index = 1,
        totalCount = 2,
        pastel = ShiiraPastelPalette.Cyan,
        artSeed = 34,
        modifier = Modifier.fillMaxWidth()
    ) {
        SoundToggleRowContent(
            title = "Play in Incognito mode",
            subtitle = "Allow UI sounds and haptics while browsing in private Incognito tabs",
            icon = Icons.Outlined.Security,
            pastel = ShiiraPastelPalette.Blue,
            checked = settings.soundInIncognito,
            testTag = "switch_sound_incognito",
            onCheckedChange = { next ->
                onUpdateSettings { it.copy(soundInIncognito = next) }
            }
        )
    }

    // --- Section 5: Per-Category Controls ---
    SoundSectionLabel("INTERACTION & EVENT CATEGORIES", accent)

    val categories = listOf(
        SoundCategoryItem(
            title = "Touch clicks",
            subtitle = "Toolbar buttons, pill switches, menu actions & cards",
            icon = Icons.Outlined.TouchApp,
            pastel = ShiiraPastelPalette.Purple,
            checked = settings.soundClick,
            previewEvent = SoundEvent.CLICK,
            testTag = "switch_cat_click",
            onToggle = { next -> onUpdateSettings { it.copy(soundClick = next) } }
        ),
        SoundCategoryItem(
            title = "Scroll & swipe ticks",
            subtitle = "Soft mechanical tick every 120 dp on web pages, Home, Settings & tabs",
            icon = Icons.Outlined.SwapVert,
            pastel = ShiiraPastelPalette.Cyan,
            checked = settings.soundScroll,
            previewEvent = SoundEvent.SCROLL_PAGE,
            testTag = "switch_cat_scroll",
            onToggle = { next -> onUpdateSettings { it.copy(soundScroll = next) } }
        ),
        SoundCategoryItem(
            title = "Slider & dial ticks",
            subtitle = "Micro-notches when dragging zoom, DPI, or volume sliders",
            icon = Icons.Outlined.Tune,
            pastel = ShiiraPastelPalette.Blue,
            checked = settings.soundDialTick,
            previewEvent = SoundEvent.DIAL_TICK,
            testTag = "switch_cat_dial",
            onToggle = { next -> onUpdateSettings { it.copy(soundDialTick = next) } }
        ),
        SoundCategoryItem(
            title = "Tab open & close",
            subtitle = "Rising two-note whoosh on new tab, falling cue when closing tabs",
            icon = Icons.Outlined.Tab,
            pastel = ShiiraPastelPalette.Mint,
            checked = settings.soundTabEvents,
            previewEvent = SoundEvent.TAB_OPEN,
            testTag = "switch_cat_tabs",
            onToggle = { next -> onUpdateSettings { it.copy(soundTabEvents = next) } }
        ),
        SoundCategoryItem(
            title = "Bookmarks & reading list",
            subtitle = "Bright chime when adding or removing bookmarks and saved pages",
            icon = Icons.Outlined.BookmarkBorder,
            pastel = ShiiraPastelPalette.Peach,
            checked = settings.soundBookmarkEvents,
            previewEvent = SoundEvent.BOOKMARK_ADD,
            testTag = "switch_cat_bookmarks",
            onToggle = { next -> onUpdateSettings { it.copy(soundBookmarkEvents = next) } }
        ),
        SoundCategoryItem(
            title = "Downloads",
            subtitle = "Audio cues when file downloads start, complete, or fail",
            icon = Icons.Outlined.Download,
            pastel = ShiiraPastelPalette.Cyan,
            checked = settings.soundDownloadEvents,
            previewEvent = SoundEvent.DOWNLOAD_END,
            testTag = "switch_cat_downloads",
            onToggle = { next -> onUpdateSettings { it.copy(soundDownloadEvents = next) } }
        ),
        SoundCategoryItem(
            title = "Pull to refresh & reload",
            subtitle = "Tactile pop when arming pull-to-refresh or reloading a page",
            icon = Icons.Outlined.Refresh,
            pastel = ShiiraPastelPalette.Purple,
            checked = settings.soundPullRefresh,
            previewEvent = SoundEvent.PULL_REFRESH,
            testTag = "switch_cat_pull_refresh",
            onToggle = { next -> onUpdateSettings { it.copy(soundPullRefresh = next) } }
        ),
        SoundCategoryItem(
            title = "Page loaded chime",
            subtitle = "Subtle harmonic breath when a webpage finishes loading",
            icon = Icons.Outlined.Language,
            pastel = ShiiraPastelPalette.Rose,
            checked = settings.soundPageLoaded,
            previewEvent = SoundEvent.PAGE_LOADED,
            testTag = "switch_cat_page_loaded",
            onToggle = { next -> onUpdateSettings { it.copy(soundPageLoaded = next) } }
        ),
        SoundCategoryItem(
            title = "Account, sync, prompts & updates",
            subtitle = "Chimes for Shiira sign-in, cloud sync, permission prompts & app updates",
            icon = Icons.Outlined.NotificationsActive,
            pastel = ShiiraPastelPalette.Mint,
            checked = settings.soundAccountUpdates,
            previewEvent = SoundEvent.SIGN_IN_OK,
            testTag = "switch_cat_account_updates",
            onToggle = { next -> onUpdateSettings { it.copy(soundAccountUpdates = next) } }
        )
    )

    categories.forEachIndexed { idx, item ->
        ExpressiveGroupedCard(
            index = idx,
            totalCount = categories.size,
            pastel = ShiiraPastelPalette.Mint,
            artSeed = 35,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = !item.checked
                        item.onToggle(next)
                        if (next) {
                            ShiiraFeedback.preview(item.previewEvent, settings)
                        }
                    }
                    .testTag(item.testTag)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressivePastelIconBadge(
                    icon = item.icon,
                    pastel = item.pastel
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = item.subtitle,
                        color = onVariant,
                        fontSize = 12.2.sp
                    )
                }
                FlowerPreviewButton(
                    pastel = item.pastel,
                    onClick = { ShiiraFeedback.preview(item.previewEvent, settings) }
                )
                ShiiraPillSwitch(
                    checked = item.checked,
                    onCheckedChange = { next ->
                        item.onToggle(next)
                        if (next) {
                            ShiiraFeedback.preview(item.previewEvent, settings)
                        }
                    }
                )
            }
        }
    }

    // --- Section 6: Sound & Haptic Catalogue (All 19 Bundled Cues with Live Preview) ---
    SoundSectionLabel("SOUND & HAPTIC STUDIO (19 BUNDLED CUES)", accent)

    val allEvents = SoundEvent.entries
    allEvents.forEachIndexed { idx, event ->
        val eventPastel = ShiiraPastelPalette[idx % ShiiraPastelPalette.size]
        val isEventActive = settings.soundEnabled && event.isCategoryEnabled(settings)
        ExpressiveGroupedCard(
            index = idx,
            totalCount = allEvents.size,
            pastel = ShiiraPastelPalette.Rose,
            artSeed = 36,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { ShiiraFeedback.preview(event, settings) }
                    .testTag("sound_preview_${event.fileName}")
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressivePastelIconBadge(
                    icon = iconForSoundEvent(event),
                    pastel = eventPastel,
                    size = 38.dp,
                    iconSize = 19.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = event.displayName,
                            color = onSurface,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(ShiiraTokens.FullShape)
                                .background(chipBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (event.defaultHaptic == null) {
                                    "AUDIO ONLY"
                                } else {
                                    "HAPTIC: ${event.defaultHaptic.name}"
                                },
                                color = onVariant,
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = "${event.description} • ${if (isEventActive) "Active" else "Muted"}",
                        color = onVariant,
                        fontSize = 12.sp
                    )
                }
                FlowerPreviewButton(
                    pastel = eventPastel,
                    onClick = { ShiiraFeedback.preview(event, settings) }
                )
            }
        }
    }

    // --- Section 7: Reset to Defaults ---
    Spacer(modifier = Modifier.height(8.dp))
    ExpressiveGroupedCard(
        index = 0,
        totalCount = 1,
        pastel = ShiiraPastelPalette.Blue,
        artSeed = 37,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val defaults = BrowserSettings()
                    onUpdateSettings {
                        it.copy(
                            soundEnabled = defaults.soundEnabled,
                            soundVolume = defaults.soundVolume,
                            hapticEnabled = defaults.hapticEnabled,
                            hapticIntensity = defaults.hapticIntensity,
                            followSystemTouchSounds = defaults.followSystemTouchSounds,
                            soundInIncognito = defaults.soundInIncognito,
                            soundClick = defaults.soundClick,
                            soundScroll = defaults.soundScroll,
                            soundDialTick = defaults.soundDialTick,
                            soundTabEvents = defaults.soundTabEvents,
                            soundBookmarkEvents = defaults.soundBookmarkEvents,
                            soundDownloadEvents = defaults.soundDownloadEvents,
                            soundPullRefresh = defaults.soundPullRefresh,
                            soundPageLoaded = defaults.soundPageLoaded,
                            soundAccountUpdates = defaults.soundAccountUpdates
                        )
                    }
                    ShiiraFeedback.preview(SoundEvent.SIGN_IN_OK, defaults)
                }
                .testTag("reset_sound_vibration_defaults")
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExpressivePastelIconBadge(
                icon = Icons.Outlined.RestartAlt,
                pastel = ShiiraPastelPalette.Blue
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Restore default sound & vibration settings",
                    color = onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Reset volume to 10%, vibration to 80%, and re-enable standard browser cues",
                    color = onVariant,
                    fontSize = 12.2.sp
                )
            }
        }
    }
}

@Composable
internal fun ProfilePresetChip(
    label: String,
    selected: Boolean,
    pastel: ShiiraPastelPair,
    testTag: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val bg = if (selected) {
        pastel.container
    } else {
        if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest
    }
    val fg = if (selected) {
        pastel.onContainer
    } else {
        if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    }
    val borderColor = if (selected) {
        pastel.onContainer.copy(alpha = 0.25f)
    } else {
        Color.Transparent
    }

    Box(
        modifier = Modifier
            .clip(ShiiraTokens.FullShape)
            .background(bg)
            .border(1.dp, borderColor, ShiiraTokens.FullShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 14.dp, vertical = 8.dp),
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

internal fun soundLevelDescription(percent: Int): String = when {
    percent == 0 -> "Muted"
    percent <= 35 -> "Subtle"
    percent <= 75 -> "Balanced"
    else -> "Crisp & Clear"
}

internal fun hapticLevelDescription(percent: Int): String = when {
    percent <= 35 -> "Gentle pulse"
    percent <= 75 -> "Balanced"
    else -> "Strong tactile"
}

internal fun iconForSoundEvent(event: SoundEvent): ImageVector = when (event) {
    SoundEvent.CLICK -> Icons.Outlined.TouchApp
    SoundEvent.SCROLL_PAGE, SoundEvent.SCROLL_HORIZONTAL -> Icons.Outlined.SwapVert
    SoundEvent.DIAL_TICK -> Icons.Outlined.Tune
    SoundEvent.TAB_OPEN, SoundEvent.TAB_CLOSE -> Icons.Outlined.Tab
    SoundEvent.BOOKMARK_ADD, SoundEvent.BOOKMARK_REMOVE -> Icons.Outlined.BookmarkBorder
    SoundEvent.DOWNLOAD_START, SoundEvent.DOWNLOAD_END, SoundEvent.DOWNLOAD_FAIL -> Icons.Outlined.Download
    SoundEvent.PULL_ARMED, SoundEvent.PULL_REFRESH -> Icons.Outlined.Refresh
    SoundEvent.PAGE_LOADED -> Icons.Outlined.Language
    SoundEvent.SIGN_IN_OK, SoundEvent.SIGN_IN_FAIL -> Icons.Outlined.AccountCircle
    SoundEvent.UPDATE_AVAILABLE, SoundEvent.UPDATE_READY -> Icons.Outlined.CheckCircle
    SoundEvent.PROMPT -> Icons.Outlined.NotificationsActive
}

