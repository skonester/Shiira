package com.skonester.shiira.browser.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.AppFontStyle

val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold)
)

val DmSansFontFamily = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal),
    Font(R.font.dm_sans, FontWeight.Medium),
    Font(R.font.dm_sans, FontWeight.SemiBold),
    Font(R.font.dm_sans, FontWeight.Bold)
)

val ManropeFontFamily = FontFamily(
    Font(R.font.manrope, FontWeight.Normal),
    Font(R.font.manrope, FontWeight.Medium),
    Font(R.font.manrope, FontWeight.SemiBold),
    Font(R.font.manrope, FontWeight.Bold)
)

val LoraFontFamily = FontFamily(
    Font(R.font.lora, FontWeight.Normal),
    Font(R.font.lora, FontWeight.Medium),
    Font(R.font.lora, FontWeight.SemiBold),
    Font(R.font.lora, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

fun resolveFontFamily(style: AppFontStyle): FontFamily = when (style) {
    AppFontStyle.SHIIRA_SIMPLE -> InterFontFamily
    AppFontStyle.SHIIRA_EXPRESSIVE -> SpaceGroteskFontFamily
    AppFontStyle.OUTFIT -> OutfitFontFamily
    AppFontStyle.DM_SANS -> DmSansFontFamily
    AppFontStyle.MANROPE -> ManropeFontFamily
    AppFontStyle.LORA -> LoraFontFamily
    AppFontStyle.JETBRAINS_MONO -> JetBrainsMonoFontFamily
}

fun resolveDisplayFontFamily(style: AppFontStyle): FontFamily = when (style) {
    AppFontStyle.SHIIRA_SIMPLE -> PlusJakartaSansFontFamily
    AppFontStyle.SHIIRA_EXPRESSIVE -> SpaceGroteskFontFamily
    AppFontStyle.OUTFIT -> OutfitFontFamily
    AppFontStyle.DM_SANS -> DmSansFontFamily
    AppFontStyle.MANROPE -> ManropeFontFamily
    AppFontStyle.LORA -> LoraFontFamily
    AppFontStyle.JETBRAINS_MONO -> JetBrainsMonoFontFamily
}

fun resolveHeroBrandFontFamily(style: AppFontStyle): FontFamily = when (style) {
    AppFontStyle.SHIIRA_SIMPLE -> SpaceGroteskFontFamily
    AppFontStyle.SHIIRA_EXPRESSIVE -> SpaceGroteskFontFamily
    AppFontStyle.OUTFIT -> OutfitFontFamily
    AppFontStyle.DM_SANS -> DmSansFontFamily
    AppFontStyle.MANROPE -> ManropeFontFamily
    AppFontStyle.LORA -> LoraFontFamily
    AppFontStyle.JETBRAINS_MONO -> JetBrainsMonoFontFamily
}

fun buildShiiraTypography(style: AppFontStyle): Typography {
    val display = resolveDisplayFontFamily(style)
    val body = resolveFontFamily(style)
    val monoScale = if (style == AppFontStyle.JETBRAINS_MONO) -0.5f else 0f

    return Typography(
        displayLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (44f + monoScale).sp,
            lineHeight = 52.sp,
            letterSpacing = (-1.0).sp
        ),
        displayMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (36f + monoScale).sp,
            lineHeight = 44.sp,
            letterSpacing = (-0.5).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = (24f + monoScale).sp,
            lineHeight = 32.sp
        ),
        headlineSmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f + monoScale).sp,
            lineHeight = 28.sp
        ),
        titleLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Medium,
            fontSize = (20f + monoScale).sp,
            lineHeight = 26.sp
        ),
        titleMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (16f + monoScale).sp,
            lineHeight = 22.sp,
            letterSpacing = 0.1.sp
        ),
        titleSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (14f + monoScale).sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (15f + monoScale).sp,
            lineHeight = 22.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (14f + monoScale).sp,
            lineHeight = 20.sp
        ),
        bodySmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (12f + monoScale).sp,
            lineHeight = 16.sp
        ),
        labelLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (14f + monoScale).sp,
            lineHeight = 20.sp
        ),
        labelMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (12f + monoScale).sp,
            lineHeight = 16.sp
        ),
        labelSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (11f + monoScale).sp,
            lineHeight = 14.sp
        )
    )
}

val Typography = buildShiiraTypography(AppFontStyle.SHIIRA_EXPRESSIVE)
