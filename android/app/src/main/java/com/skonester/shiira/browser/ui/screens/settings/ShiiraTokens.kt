package com.skonester.shiira.browser.ui.screens.settings

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

/**
 * Tokens from the Shiira Mobile Browser design system (shiira_design_system.md).
 *
 * Dark-first: the browser chrome is usually dark, so the dark palette is the one users see
 * most. Values are copied verbatim from the design file — do not eyeball new ones.
 */
object ShiiraTokens {

    // Light
    val LightPrimary = Color(0xFF4B46C8)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightBackground = Color(0xFFF7F5FA)
    val LightSurfaceContainerLow = Color(0xFFF1EFF7)
    val LightContainer = Color(0xFFECEAF3)
    val LightContainerHigh = Color(0xFFE4E1EC)
    val LightContainerHighest = Color(0xFFDDD9E7)
    val LightOnSurface = Color(0xFF1C1B22)
    val LightOnSurfaceVariant = Color(0xFF53515E)
    val LightOutlineVariant = Color(0xFFD0CCD9)

    // Dark
    val DarkPrimary = Color(0xFFC2C0FF)
    val DarkOnPrimary = Color(0xFF1D1779)
    val DarkPrimaryContainer = Color(0xFF4B46C8)
    val DarkBackground = Color(0xFF121118)
    val DarkSurfaceContainerLow = Color(0xFF1B1A22)
    val DarkContainer = Color(0xFF201E28)
    val DarkContainerHigh = Color(0xFF2A2833)
    val DarkContainerHighest = Color(0xFF35333E)
    val DarkOnSurface = Color(0xFFE6E3EE)
    val DarkOnSurfaceVariant = Color(0xFFC7C4D3)
    val DarkOutlineVariant = Color(0xFF464452)

    // Pastel Bento badges
    val CardBlue = Color(0xFFD3E2FC); val OnCardBlue = Color(0xFF0D3D7A)
    val CardPurple = Color(0xFFE8D5FC); val OnCardPurple = Color(0xFF4B1C80)
    val CardCyan = Color(0xFFCDEAF4); val OnCardCyan = Color(0xFF0C5166)
    val CardPeach = Color(0xFFF3DDC4); val OnCardPeach = Color(0xFF63380A)
    val CardMint = Color(0xFFCDEFD8); val OnCardMint = Color(0xFF115C2D)
    val CardRose = Color(0xFFF6D4E3); val OnCardRose = Color(0xFF741945)

    // Shapes
    val CardShape = RoundedCornerShape(20.dp)
    val PillShape = RoundedCornerShape(24.dp)
    val BadgeShape = RoundedCornerShape(12.dp)
    val RowShape = RoundedCornerShape(4.dp)
    val FullShape = RoundedCornerShape(999.dp)

    // Spacing (4px grid)
    val PageMargin = 16.dp
    val SectionGap = 24.dp
    val RowGap = 2.dp
    val Gutter = 12.dp

    @Composable
    fun surfaceContainer(): Color =
        if (LocalIsSimpleTheme.current) MaterialTheme.colorScheme.surfaceContainer
        else if (LocalIsDarkBrowserTheme.current) DarkContainer else LightContainer

    @Composable
    fun surfaceContainerHigh(): Color =
        if (LocalIsSimpleTheme.current) MaterialTheme.colorScheme.surfaceContainerHigh
        else if (LocalIsDarkBrowserTheme.current) DarkContainerHigh else LightContainerHigh

    @Composable
    fun surfaceContainerHighest(): Color =
        if (LocalIsSimpleTheme.current) MaterialTheme.colorScheme.surfaceContainerHighest
        else if (LocalIsDarkBrowserTheme.current) DarkContainerHighest else LightContainerHighest

    @Composable
    fun onSurfaceVariant(): Color =
        if (LocalIsSimpleTheme.current) MaterialTheme.colorScheme.onSurfaceVariant
        else if (LocalIsDarkBrowserTheme.current) DarkOnSurfaceVariant else LightOnSurfaceVariant
}
