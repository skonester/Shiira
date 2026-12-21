package com.skonester.shiira.browser.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.util.DisplayMetrics
import androidx.core.view.WindowCompat
import com.skonester.shiira.browser.data.AccentPalette
import com.skonester.shiira.browser.data.AppFontStyle
import com.skonester.shiira.browser.data.BrowserThemeStyle
import com.skonester.shiira.browser.data.DeviceFormFactor
import com.skonester.shiira.browser.data.ThemeMode

val LocalIsDarkBrowserTheme = staticCompositionLocalOf { false }
val LocalThemeStyle = staticCompositionLocalOf { BrowserThemeStyle.SIMPLE }
val LocalAppFontStyle = staticCompositionLocalOf { AppFontStyle.SHIIRA_EXPRESSIVE }
val LocalAccentPalette = staticCompositionLocalOf { AccentPalette.SHIIRA_NIGHT }
val LocalCompactDensity = staticCompositionLocalOf { false }
val LocalExpressivePastelCards = staticCompositionLocalOf { true }
val LocalIsSimpleTheme = staticCompositionLocalOf { false }
val LocalDeviceFormFactor = staticCompositionLocalOf { DeviceFormFactor.PHONE }

/**
 * Lightweight DrawScope-readable mirror of [LocalIsSimpleTheme] and active Simple accent colors
 * so non-composable Canvas/DrawScope helpers immediately adapt ambient glow & dot-matrix tint
 * and suppress floral artwork when Shiira Simple is active.
 */
object ShiiraSimpleThemeMode {
    @Volatile
    var isActive: Boolean = false
    @Volatile
    var primaryGlowColor: Color = Color(0xFF1D63DC)
    @Volatile
    var secondaryGlowColor: Color = Color(0xFF38BDF8)
    @Volatile
    var dotColor: Color = Color(0xFF1E3A8A)
}

fun detectAutoDeviceFormFactor(context: Context, config: Configuration): DeviceFormFactor {
    val uiModeType = config.uiMode and Configuration.UI_MODE_TYPE_MASK
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val pm = context.packageManager
    val hasTouch = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    val isDpadOnly = !hasTouch && (
        config.navigation == Configuration.NAVIGATION_DPAD ||
            config.navigation == Configuration.NAVIGATION_TRACKBALL
        )
    @Suppress("DEPRECATION")
    val isTv = uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        pm.hasSystemFeature("android.software.leanback_only") ||
        pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
        isDpadOnly
    if (isTv) return DeviceFormFactor.ANDROID_TV

    val isDesktopPc = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 &&
        pm.hasSystemFeature(PackageManager.FEATURE_PC)) ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            pm.hasSystemFeature("android.hardware.type.pc"))
    if (isDesktopPc || config.screenWidthDp >= 960) return DeviceFormFactor.DESKTOP

    if (config.smallestScreenWidthDp >= 600 || config.screenWidthDp >= 600) {
        return DeviceFormFactor.TABLET
    }
    return DeviceFormFactor.PHONE
}

fun resolveDeviceFormFactor(
    preferred: DeviceFormFactor,
    context: Context,
    config: Configuration
): DeviceFormFactor {
    return if (preferred == DeviceFormFactor.AUTO) {
        detectAutoDeviceFormFactor(context, config)
    } else {
        preferred
    }
}

fun readDeviceDefaultDpi(context: Context, config: Configuration): Int {
    val stable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        DisplayMetrics.DENSITY_DEVICE_STABLE
    } else {
        context.resources.displayMetrics.densityDpi
    }
    return if (stable > 0) stable else config.densityDpi.coerceAtLeast(160)
}

private val ChromeIncognitoColorScheme = darkColorScheme(
    primary = IncognitoPrimary,
    onPrimary = ChromeDarkOnPrimary,
    primaryContainer = IncognitoSurfaceContainerHigh,
    onPrimaryContainer = IncognitoOnSurface,
    secondary = IncognitoPrimary,
    onSecondary = ChromeDarkOnPrimary,
    secondaryContainer = IncognitoOmnibox,
    onSecondaryContainer = IncognitoOnSurface,
    background = IncognitoBackground,
    onBackground = IncognitoOnSurface,
    surface = IncognitoSurface,
    onSurface = IncognitoOnSurface,
    surfaceVariant = IncognitoOmnibox,
    onSurfaceVariant = IncognitoOnSurfaceVariant,
    surfaceContainerLowest = IncognitoBackground,
    surfaceContainerLow = IncognitoSurfaceContainer,
    surfaceContainer = IncognitoOmnibox,
    surfaceContainerHigh = IncognitoSurfaceContainerHigh,
    surfaceContainerHighest = IncognitoSurfaceContainerHigh,
    outline = ChromeDarkOutline,
    outlineVariant = ChromeDarkOutlineVariant,
    error = DangerRedDark
)

@Composable
fun ShiiraBrowserTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themeStyle: BrowserThemeStyle = BrowserThemeStyle.SIMPLE,
    fontStyle: AppFontStyle = AppFontStyle.SHIIRA_EXPRESSIVE,
    accentPalette: AccentPalette = AccentPalette.SHIIRA_NIGHT,
    expressivePastelCards: Boolean = true,
    compactDensity: Boolean = false,
    deviceFormFactor: DeviceFormFactor = DeviceFormFactor.PHONE,
    followDeviceDpi: Boolean = true,
    customDpi: Int = 0,
    @Suppress("UNUSED_PARAMETER") useDynamicColor: Boolean = false, // wallpaper colours are not offered
    isIncognito: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when {
        isIncognito -> true
        themeMode == ThemeMode.DARK -> true
        themeMode == ThemeMode.LIGHT -> false
        else -> systemDark
    }
    // Shiira: one style (Simple) coloured by the desktop themes. Private tabs keep their own scheme.
    val isSimpleTheme = !isIncognito
    val colorScheme = when {
        isIncognito -> ChromeIncognitoColorScheme
        useDark -> remember(accentPalette) { shiiraDarkScheme(accentPalette) }
        else -> remember(accentPalette) { shiiraLightScheme(accentPalette) }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isStatusBarContrastEnforced = false
                    window.isNavigationBarContrastEnforced = false
                    window.decorView.isForceDarkAllowed = false
                    view.rootView.isForceDarkAllowed = false
                    view.isForceDarkAllowed = false
                }
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    val baseDensity = LocalDensity.current
    val effectiveDensity = if (followDeviceDpi || customDpi !in 160..640) {
        baseDensity
    } else {
        Density(
            density = customDpi / 160f,
            fontScale = baseDensity.fontScale
        )
    }

    ShiiraSimpleThemeMode.isActive = isSimpleTheme
    if (isSimpleTheme) {
        ShiiraSimpleThemeMode.primaryGlowColor = colorScheme.primary
        ShiiraSimpleThemeMode.secondaryGlowColor = colorScheme.tertiary
        ShiiraSimpleThemeMode.dotColor = if (useDark) colorScheme.primary else colorScheme.onPrimaryContainer
    }
    val resolvedTypography = remember(fontStyle) { buildShiiraTypography(fontStyle) }

    CompositionLocalProvider(
        LocalIsDarkBrowserTheme provides useDark,
        LocalThemeStyle provides themeStyle,
        LocalAppFontStyle provides fontStyle,
        LocalAccentPalette provides accentPalette,
        LocalCompactDensity provides compactDensity,
        LocalExpressivePastelCards provides false,
        LocalIsSimpleTheme provides isSimpleTheme,
        LocalDeviceFormFactor provides deviceFormFactor,
        LocalDensity provides effectiveDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = resolvedTypography,
            content = content
        )
    }
}
