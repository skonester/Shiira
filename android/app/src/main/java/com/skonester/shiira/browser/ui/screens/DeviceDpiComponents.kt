package com.skonester.shiira.browser.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.roundToInt

@Composable
internal fun CustomDpiControlCard(
    totalDpiCards: Int,
    draftDpi: Int,
    manualInput: String,
    currentDeviceDpi: Int,
    deviceDefaultDpi: Int,
    onDraftDpiChange: (Int, String) -> Unit,
    onManualInputChange: (String) -> Unit,
    onApplyDpi: (Int) -> Unit,
    onResetToDeviceDpi: () -> Unit
) {
    val tokens = ShiiraTokens
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) tokens.DarkOnSurface else tokens.LightOnSurface
    val onVariant = if (isDark) tokens.DarkOnSurfaceVariant else tokens.LightOnSurfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

    ExpressiveGroupedCard(
        index = 1,
        totalCount = totalDpiCards,
        artSeed = 2
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val scalePercent = ((draftDpi.toFloat() / currentDeviceDpi.toFloat()) * 100f).roundToInt()
            val isExtremeDraft = draftDpi < SAFE_LOW_DPI_THRESHOLD || draftDpi > SAFE_HIGH_DPI_THRESHOLD

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Custom app DPI",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface
                    )
                    Text(
                        text = "Scale: $scalePercent% of device ($currentDeviceDpi DPI)",
                        fontSize = 12.sp,
                        color = onVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(tokens.FullShape)
                        .background(
                            if (isExtremeDraft) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                tokens.CardCyan
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "$draftDpi DPI",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (isExtremeDraft) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            tokens.OnCardCyan
                        }
                    )
                }
            }

            Slider(
                value = draftDpi.toFloat().coerceIn(MIN_CUSTOM_DPI.toFloat(), MAX_CUSTOM_DPI.toFloat()),
                onValueChange = { v ->
                    val snapped = ((v / 10f).roundToInt() * 10).coerceIn(MIN_CUSTOM_DPI, MAX_CUSTOM_DPI)
                    onDraftDpiChange(snapped, snapped.toString())
                },
                valueRange = MIN_CUSTOM_DPI.toFloat()..MAX_CUSTOM_DPI.toFloat(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_dpi_slider")
            )

            // Quick safe presets
            val presets = listOf(
                "Compact" to 320,
                "Standard" to 400,
                "Default" to deviceDefaultDpi.coerceIn(MIN_CUSTOM_DPI, MAX_CUSTOM_DPI),
                "Large" to 480
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { (label, presetDpi) ->
                    val selectedPreset = draftDpi == presetDpi
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selectedPreset) primaryColor else tokens.surfaceContainerHighest()
                            )
                            .clickable {
                                onDraftDpiChange(presetDpi, presetDpi.toString())
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selectedPreset) onPrimaryColor else onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "$presetDpi",
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (selectedPreset) onPrimaryColor.copy(alpha = 0.85f) else onVariant
                            )
                        }
                    }
                }
            }

            // Manual DPI entry + Apply button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = manualInput,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        onManualInputChange(digits)
                        digits.toIntOrNull()?.let { parsed ->
                            if (parsed in MIN_CUSTOM_DPI..MAX_CUSTOM_DPI) {
                                onDraftDpiChange(parsed, digits)
                            }
                        }
                    },
                    label = { Text(androidx.compose.ui.res.stringResource(com.skonester.shiira.browser.R.string.dpi_input_label_fmt, MIN_CUSTOM_DPI, MAX_CUSTOM_DPI)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_dpi_input")
                )

                Button(
                    onClick = {
                        val parsed = manualInput.toIntOrNull() ?: draftDpi
                        onApplyDpi(parsed)
                    },
                    shape = tokens.FullShape,
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("apply_custom_dpi_button")
                ) {
                    Text(androidx.compose.ui.res.stringResource(com.skonester.shiira.browser.R.string.dpi_apply_button))
                }
            }

            // One-tap Reset button
            OutlinedButton(
                onClick = onResetToDeviceDpi,
                shape = tokens.FullShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reset_device_dpi_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(androidx.compose.ui.res.stringResource(com.skonester.shiira.browser.R.string.dpi_reset_to_device_fmt, currentDeviceDpi))
            }
        }
    }
}

@Composable
internal fun DpiSafetyWarningAndDialog(
    pendingRiskyDpi: Int?,
    onDismissRiskyDialog: () -> Unit,
    onConfirmRiskyDpi: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.28f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "DPI Warning",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Important DPI safety warning",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = "Do not drastically lower or raise custom DPI (especially below $SAFE_LOW_DPI_THRESHOLD or above $SAFE_HIGH_DPI_THRESHOLD DPI). Extreme values can shrink, clip, or hide UI controls off-screen. If buttons become unreachable, you may need to clear app data in Android Settings or uninstall and reinstall Shiira to recover.",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.92f)
                )
            }
        }
    }

    if (pendingRiskyDpi != null) {
        AlertDialog(
            onDismissRequest = onDismissRiskyDialog,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(androidx.compose.ui.res.stringResource(com.skonester.shiira.browser.R.string.dpi_extreme_confirm_title_fmt, pendingRiskyDpi)) },
            text = {
                Text(
                    "Setting $pendingRiskyDpi DPI is outside the recommended safe range ($SAFE_LOW_DPI_THRESHOLD–$SAFE_HIGH_DPI_THRESHOLD DPI). " +
                        "The interface may become too small, oversized, or cut off so buttons cannot be tapped. " +
                        "If that happens, recovering requires clearing Shiira app data or uninstalling and reinstalling the app."
                )
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmRiskyDpi(pendingRiskyDpi) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(androidx.compose.ui.res.stringResource(com.skonester.shiira.browser.R.string.dpi_extreme_apply_anyway))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRiskyDialog) {
                    Text(androidx.compose.ui.res.stringResource(com.skonester.shiira.browser.R.string.cancel))
                }
            }
        )
    }
}

@Composable
internal fun DpiStatTile(
    label: String,
    value: String,
    caption: String,
    pastel: ShiiraPastelPair,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val bgColor = if (isDark) ShiiraTokens.DarkContainer else pastel.container.copy(alpha = 0.72f)
    val valueColor = if (isDark) pastel.container else pastel.onContainer
    val labelColor = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else pastel.onContainer.copy(alpha = 0.80f)
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else if (isDark) {
        pastel.container.copy(alpha = 0.20f)
    } else {
        pastel.onContainer.copy(alpha = 0.12f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        modifier = modifier.border(
            width = if (highlighted) 1.6.dp else 1.dp,
            color = borderColor,
            shape = RoundedCornerShape(18.dp)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = labelColor,
                maxLines = 1
            )
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = valueColor,
                maxLines = 1
            )
            Text(
                text = caption,
                fontSize = 10.5.sp,
                color = labelColor.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}
