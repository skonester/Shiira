package com.skonester.shiira.browser.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.AddressBarPosition
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.SearchEngine
import com.skonester.shiira.browser.data.ThemeMode
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch

@Composable
internal fun OnboardingStepContent(
    step: OnboardingStep,
    defaultBrowserHeld: Boolean,
    settings: BrowserSettings,
    isDark: Boolean,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val visual = onboardingVisualSpec(step = step, isDark = isDark)

    val eyebrow = when (step) {
        OnboardingStep.WELCOME -> stringResource(R.string.onboarding_eyebrow_welcome)
        OnboardingStep.CUSTOMIZE -> stringResource(R.string.onboarding_eyebrow_customize)
        OnboardingStep.PRIVACY -> stringResource(R.string.onboarding_eyebrow_privacy)
        OnboardingStep.DEFAULT_BROWSER -> stringResource(R.string.onboarding_eyebrow_default)
        OnboardingStep.ACCOUNT -> stringResource(R.string.onboarding_eyebrow_ready)
    }
    val headline = when (step) {
        OnboardingStep.WELCOME -> stringResource(R.string.onboarding_welcome_title)
        OnboardingStep.CUSTOMIZE -> stringResource(R.string.onboarding_customize_title)
        OnboardingStep.PRIVACY -> stringResource(R.string.onboarding_privacy_title)
        OnboardingStep.DEFAULT_BROWSER -> stringResource(R.string.onboarding_default_title)
        OnboardingStep.ACCOUNT -> stringResource(R.string.onboarding_account_ready_title)
    }
    val subtitle = when (step) {
        OnboardingStep.WELCOME -> stringResource(R.string.onboarding_welcome_body)
        OnboardingStep.CUSTOMIZE -> stringResource(R.string.onboarding_customize_body)
        OnboardingStep.PRIVACY -> stringResource(R.string.onboarding_privacy_body)
        OnboardingStep.DEFAULT_BROWSER -> stringResource(R.string.onboarding_default_body)
        OnboardingStep.ACCOUNT -> stringResource(R.string.onboarding_account_body)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingScallopEmblem(
            spec = visual,
            showBrandLogo = step == OnboardingStep.WELCOME
        )

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = eyebrow,
            color = visual.accentTint,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = headline,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 27.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.5.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(26.dp))

        when (step) {
            OnboardingStep.WELCOME -> {
                OnboardingStatusPill(text = stringResource(R.string.onboarding_welcome_badge))
            }

            OnboardingStep.CUSTOMIZE -> {
                OnboardingCustomizeStep(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
            }

            OnboardingStep.PRIVACY -> {
                OnboardingPrivacyStep(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
            }

            OnboardingStep.DEFAULT_BROWSER -> {
                OnboardingStatusPill(
                    text = if (defaultBrowserHeld) {
                        stringResource(R.string.onboarding_default_already_set)
                    } else {
                        stringResource(R.string.onboarding_default_badge)
                    }
                )
            }

            OnboardingStep.ACCOUNT -> {
                OnboardingStatusPill(text = stringResource(R.string.onboarding_account_badge))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingCustomizeStep(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val searchOptions = listOf(
        SearchEngine.GOOGLE,
        SearchEngine.DUCKDUCKGO,
        SearchEngine.BRAVE,
        SearchEngine.BING,
        SearchEngine.ECOSIA
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.onboarding_customize_search_label),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                searchOptions.forEach { engine ->
                    val isSelected = settings.searchEngine == engine
                    Surface(
                        onClick = {
                            ShiiraFeedback.selection()
                            onUpdateSettings { it.copy(searchEngine = engine) }
                        },
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = if (isSelected) {
                            BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        },
                        modifier = Modifier.testTag("onboarding_search_${engine.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = engine.displayName,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.onboarding_customize_theme_label),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            SegmentedPillRow(
                options = listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.onboarding_theme_system),
                    ThemeMode.LIGHT to stringResource(R.string.onboarding_theme_light),
                    ThemeMode.DARK to stringResource(R.string.onboarding_theme_dark)
                ),
                selected = settings.themeMode,
                testTagPrefix = "onboarding_theme",
                onSelect = { mode ->
                    onUpdateSettings { it.copy(themeMode = mode) }
                }
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.onboarding_customize_bar_label),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            SegmentedPillRow(
                options = listOf(
                    AddressBarPosition.TOP to stringResource(R.string.onboarding_bar_top),
                    AddressBarPosition.BOTTOM to stringResource(R.string.onboarding_bar_bottom)
                ),
                selected = settings.addressBarPosition,
                testTagPrefix = "onboarding_bar",
                onSelect = { pos ->
                    onUpdateSettings {
                        it.copy(
                            addressBarPosition = pos,
                            homeToolbarPosition = pos
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun <T : Enum<T>> SegmentedPillRow(
    options: List<Pair<T, String>>,
    selected: T,
    testTagPrefix: String,
    onSelect: (T) -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable {
                            ShiiraFeedback.selection()
                            onSelect(value)
                        }
                        .testTag("${testTagPrefix}_${value.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingPrivacyStep(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PrivacyToggleRow(
            icon = Icons.Outlined.Shield,
            title = "Enhanced Tracking Protection",
            subtitle = "Blocks cross-site trackers, fingerprinters & cryptominers via GeckoView",
            checked = settings.geckoEtpLevel != com.skonester.shiira.browser.data.GeckoEtpLevel.OFF,
            testTag = "onboarding_switch_etp",
            onCheckedChange = { enabled ->
                onUpdateSettings {
                    it.copy(
                        geckoEtpLevel = if (enabled) {
                            com.skonester.shiira.browser.data.GeckoEtpLevel.STANDARD
                        } else {
                            com.skonester.shiira.browser.data.GeckoEtpLevel.OFF
                        }
                    )
                }
            }
        )
        PrivacyToggleRow(
            icon = Icons.Outlined.Lock,
            title = stringResource(R.string.onboarding_privacy_https_title),
            subtitle = stringResource(R.string.onboarding_privacy_https_sub),
            checked = settings.httpsFirstEnabled,
            testTag = "onboarding_switch_https",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(httpsFirstEnabled = enabled) }
            }
        )
        PrivacyToggleRow(
            icon = Icons.Outlined.VisibilityOff,
            title = stringResource(R.string.onboarding_privacy_dnt_title),
            subtitle = stringResource(R.string.onboarding_privacy_dnt_sub),
            checked = settings.doNotTrackEnabled,
            testTag = "onboarding_switch_dnt",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(doNotTrackEnabled = enabled) }
            }
        )
    }
}

@Composable
private fun PrivacyToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        onClick = {
            ShiiraFeedback.selection()
            onCheckedChange(!checked)
        },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            ShiiraPillSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}
