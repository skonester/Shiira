package com.skonester.shiira.browser.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.skonester.shiira.browser.data.AccentPalette

/**
 * The Shiira desktop themes (src/renderer/modules/themes.js in the Electron app), ported to
 * Material 3 colour schemes. Dark mode uses the desktop values unchanged; light mode keeps each
 * theme's accent on light surfaces, since the desktop themes are dark only.
 */
data class ShiiraThemeTokens(
    val bgPrimary: Color,
    val bgSecondary: Color,
    val bgTertiary: Color,
    val accent: Color,
    val accentHover: Color,
    val accentPink: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color
) {
    /** Three swatches for theme pickers: accent, hover accent and highlight. */
    val swatches: List<Color> get() = listOf(accent, accentHover, accentPink)
}

fun shiiraThemeTokens(palette: AccentPalette): ShiiraThemeTokens = when (palette) {
    AccentPalette.SHIIRA_NIGHT -> ShiiraThemeTokens(
        bgPrimary = Color(0xFF020308), bgSecondary = Color(0xFF080A16), bgTertiary = Color(0xFF11152A),
        accent = Color(0xFF28D7EF), accentHover = Color(0xFFB85CFF), accentPink = Color(0xFFFF4D9F),
        textPrimary = Color(0xFFF2FBFF), textSecondary = Color(0xFF9FB4C1), border = Color(0xFF19243B)
    )
    AccentPalette.SHIIRA_PEARL -> ShiiraThemeTokens(
        bgPrimary = Color(0xFF000000), bgSecondary = Color(0xFF050505), bgTertiary = Color(0xFF101010),
        accent = Color(0xFFFF961E), accentHover = Color(0xFFFFB347), accentPink = Color(0xFFFF4D9F),
        textPrimary = Color(0xFFF5F2EA), textSecondary = Color(0xFFA7A098), border = Color(0xFF24211D)
    )
    AccentPalette.SHIIRA_CLASSIC_DARK -> ShiiraThemeTokens(
        bgPrimary = Color(0xFF161616), bgSecondary = Color(0xFF1E1E1E), bgTertiary = Color(0xFF2A2A2A),
        accent = Color(0xFFFF961E), accentHover = Color(0xFFFF961E), accentPink = Color(0xFFFF4D9F),
        textPrimary = Color(0xFFEAEAEA), textSecondary = Color(0xFF888888), border = Color(0xFF333333)
    )
    AccentPalette.ABYSSAL_RED -> ShiiraThemeTokens(
        bgPrimary = Color(0xFF0F0F0F), bgSecondary = Color(0xFF151515), bgTertiary = Color(0xFF1F1F1F),
        accent = Color(0xFFCC0000), accentHover = Color(0xFFCC0000), accentPink = Color(0xFFFF3232),
        textPrimary = Color(0xFFEAEAEA), textSecondary = Color(0xFF888888), border = Color(0xFF2A2A2A)
    )
    AccentPalette.STEELHEART -> ShiiraThemeTokens(
        bgPrimary = Color(0xFF0A0A0A), bgSecondary = Color(0xFF141414), bgTertiary = Color(0xFF1A1A1A),
        accent = Color(0xFF4A7C9D), accentHover = Color(0xFF4A7C9D), accentPink = Color(0xFF64A0C8),
        textPrimary = Color(0xFFC0C0C0), textSecondary = Color(0xFF808080), border = Color(0xFF2A2A2A)
    )
    AccentPalette.RUSTVEIL -> ShiiraThemeTokens(
        bgPrimary = Color(0xFF0A0A0A), bgSecondary = Color(0xFF1A0F0D), bgTertiary = Color(0xFF2A1915),
        accent = Color(0xFFA67C52), accentHover = Color(0xFFA67C52), accentPink = Color(0xFFC89664),
        textPrimary = Color(0xFFD4BFA8), textSecondary = Color(0xFF8A7866), border = Color(0xFF2D1F1A)
    )
    AccentPalette.SAKURA_SHADOW -> ShiiraThemeTokens(
        bgPrimary = Color(0xFF1A1A1A), bgSecondary = Color(0xFF222222), bgTertiary = Color(0xFF2C2C2C),
        accent = Color(0xFFFF87F4), accentHover = Color(0xFFFF87F4), accentPink = Color(0xFFFF54F0),
        textPrimary = Color(0xFFEAEAEA), textSecondary = Color(0xFF888888), border = Color(0xFF333333)
    )
}

private val NearBlack = Color(0xFF0A0A0A)

/** Readable text colour on top of [background]. */
private fun contentOn(background: Color): Color =
    if (background.luminance() > 0.18f) NearBlack else Color.White

fun shiiraDarkScheme(palette: AccentPalette): ColorScheme {
    val t = shiiraThemeTokens(palette)
    val primaryContainer = lerp(t.bgTertiary, t.accent, 0.32f)
    return darkColorScheme(
        primary = t.accent,
        onPrimary = contentOn(t.accent),
        primaryContainer = primaryContainer,
        onPrimaryContainer = t.textPrimary,
        inversePrimary = lerp(t.accent, NearBlack, 0.35f),
        secondary = t.accentHover,
        onSecondary = contentOn(t.accentHover),
        secondaryContainer = t.bgTertiary,
        onSecondaryContainer = t.textPrimary,
        tertiary = t.accentPink,
        onTertiary = contentOn(t.accentPink),
        tertiaryContainer = lerp(t.bgTertiary, t.accentPink, 0.30f),
        onTertiaryContainer = t.textPrimary,
        background = t.bgPrimary,
        onBackground = t.textPrimary,
        surface = t.bgPrimary,
        onSurface = t.textPrimary,
        surfaceVariant = t.bgTertiary,
        onSurfaceVariant = t.textSecondary,
        surfaceTint = t.accent,
        surfaceBright = lerp(t.bgTertiary, t.textPrimary, 0.10f),
        surfaceDim = t.bgPrimary,
        surfaceContainerLowest = t.bgPrimary,
        surfaceContainerLow = t.bgSecondary,
        surfaceContainer = lerp(t.bgSecondary, t.bgTertiary, 0.5f),
        surfaceContainerHigh = t.bgTertiary,
        surfaceContainerHighest = lerp(t.bgTertiary, t.textPrimary, 0.07f),
        inverseSurface = t.textPrimary,
        inverseOnSurface = t.bgPrimary,
        outline = lerp(t.border, t.textSecondary, 0.55f),
        outlineVariant = t.border,
        error = DangerRedDark
    )
}

fun shiiraLightScheme(palette: AccentPalette): ColorScheme {
    val t = shiiraThemeTokens(palette)
    // Bright desktop accents (cyan, pink, amber) are too light for text on white; deepen them.
    fun deepen(color: Color): Color = if (color.luminance() > 0.25f) lerp(color, NearBlack, 0.38f) else color
    val primary = deepen(t.accent)
    fun tint(amount: Float): Color = lerp(Color.White, t.accent, amount)
    return lightColorScheme(
        primary = primary,
        onPrimary = contentOn(primary),
        primaryContainer = tint(0.20f),
        onPrimaryContainer = lerp(t.accent, NearBlack, 0.65f),
        inversePrimary = t.accent,
        secondary = deepen(t.accentHover),
        onSecondary = contentOn(deepen(t.accentHover)),
        secondaryContainer = tint(0.12f),
        onSecondaryContainer = lerp(t.accentHover, NearBlack, 0.65f),
        tertiary = deepen(t.accentPink),
        onTertiary = contentOn(deepen(t.accentPink)),
        tertiaryContainer = lerp(Color.White, t.accentPink, 0.18f),
        onTertiaryContainer = lerp(t.accentPink, NearBlack, 0.65f),
        background = tint(0.03f),
        onBackground = Color(0xFF16171B),
        surface = tint(0.03f),
        onSurface = Color(0xFF16171B),
        surfaceVariant = tint(0.10f),
        onSurfaceVariant = Color(0xFF575A63),
        surfaceTint = primary,
        surfaceBright = Color.White,
        surfaceDim = tint(0.12f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = tint(0.05f),
        surfaceContainer = tint(0.07f),
        surfaceContainerHigh = tint(0.10f),
        surfaceContainerHighest = tint(0.14f),
        inverseSurface = t.bgTertiary,
        inverseOnSurface = t.textPrimary,
        outline = Color(0xFF878A93),
        outlineVariant = lerp(Color(0xFFDADCE2), t.accent, 0.12f),
        error = DangerRed
    )
}
