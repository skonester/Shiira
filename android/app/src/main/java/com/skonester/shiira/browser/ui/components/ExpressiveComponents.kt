package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.DeviceFormFactor
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalDeviceFormFactor
import com.skonester.shiira.browser.ui.theme.LocalExpressivePastelCards
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.abs

data class ShiiraPastelPair(
    val container: Color,
    val onContainer: Color
) {
    fun containerColor(): Color = container
    fun contentColor(): Color = onContainer
}

object ShiiraPastelPalette : List<ShiiraPastelPair> by listOf(
    ShiiraPastelPair(ShiiraTokens.CardPurple, ShiiraTokens.OnCardPurple),
    ShiiraPastelPair(ShiiraTokens.CardBlue, ShiiraTokens.OnCardBlue),
    ShiiraPastelPair(ShiiraTokens.CardMint, ShiiraTokens.OnCardMint),
    ShiiraPastelPair(ShiiraTokens.CardPeach, ShiiraTokens.OnCardPeach),
    ShiiraPastelPair(ShiiraTokens.CardCyan, ShiiraTokens.OnCardCyan),
    ShiiraPastelPair(ShiiraTokens.CardRose, ShiiraTokens.OnCardRose)
) {
    val Purple: ShiiraPastelPair = get(0)
    val Blue: ShiiraPastelPair = get(1)
    val Mint: ShiiraPastelPair = get(2)
    val Peach: ShiiraPastelPair = get(3)
    val Cyan: ShiiraPastelPair = get(4)
    val Rose: ShiiraPastelPair = get(5)
}

/**
 * Ambient pastel theme provided by each Settings sub-screen so its grouped cards and
 * scrolling canvas automatically inherit cohesive floral & fluid artwork colors.
 */
val LocalExpressiveSurfacePastel = compositionLocalOf { ShiiraPastelPalette.Purple }

fun shiiraPastelPair(index: Int): ShiiraPastelPair {
    val safeIndex = abs(index) % ShiiraPastelPalette.size
    return ShiiraPastelPalette[safeIndex]
}

fun shiiraPastelPairForKey(key: String): ShiiraPastelPair {
    return shiiraPastelPair(key.hashCode())
}

fun companionPastelPair(primary: ShiiraPastelPair): ShiiraPastelPair {
    val idx = ShiiraPastelPalette.indexOfFirst { it.container == primary.container }
    val nextIdx = if (idx >= 0) (idx + 2) % ShiiraPastelPalette.size else 1
    return ShiiraPastelPalette[nextIdx]
}

/**
 * Computes Shiira Material 3 Expressive segmented card corners:
 * - Single item: 20.dp all around
 * - First item in group: 20.dp top, 4.dp bottom
 * - Middle item: 4.dp all around
 * - Last item in group: 4.dp top, 20.dp bottom
 */
fun expressiveCardShape(index: Int, totalCount: Int): Shape {
    val outer = 20.dp
    val inner = 4.dp
    return when {
        totalCount <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        index == totalCount - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

@Composable
fun expressiveCanvasColor(): Color = MaterialTheme.colorScheme.background

@Composable
fun expressiveCardColor(): Color = MaterialTheme.colorScheme.surfaceContainer

/**
 * Shared grouped card container used across BOTH Main Settings and ALL Settings Sub-Screens.
 * Renders a unified, large, multi-card spanning fluid & floral composition across the entire
 * card stack (spanning seamlessly across 2-3+ cards on both left and right sides) instead of
 * isolated mini-stamps on every row.
 */
@Composable
fun ExpressiveGroupedCard(
    index: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = expressiveCardColor(),
    pastel: ShiiraPastelPair = LocalExpressiveSurfacePastel.current,
    artSeed: Int = totalCount,
    showSpanningArt: Boolean = true,
    content: @Composable () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val expressiveEnabled = LocalExpressivePastelCards.current
    val isTvMode = LocalDeviceFormFactor.current == DeviceFormFactor.ANDROID_TV
    val cardShape = expressiveCardShape(index, totalCount)
    var hasFocus by remember { mutableStateOf(false) }

    Surface(
        shape = cardShape,
        color = containerColor,
        modifier = modifier
            .clip(cardShape)
            .onFocusChanged { hasFocus = it.hasFocus }
            .then(
                if (isTvMode && hasFocus) {
                    Modifier.border(2.2.dp, MaterialTheme.colorScheme.primary, cardShape)
                } else Modifier
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (showSpanningArt && expressiveEnabled) {
                        Modifier.drawBehind {
                            drawSpanningGroupArtwork(
                                rowIndex = index,
                                totalRows = totalCount,
                                primaryPastel = pastel,
                                secondaryPastel = companionPastelPair(pastel),
                                artSeed = artSeed,
                                isDark = isDark
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            content()
        }
    }
}

/**
 * Circular 40.dp pastel icon badge matching Appearance & Site Settings rows (`w-10 h-10 rounded-full`).
 */
@Composable
fun ExpressivePastelIconBadge(
    icon: ImageVector,
    pastel: ShiiraPastelPair,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    shape: Shape = CircleShape
) {
    val isSimple = LocalIsSimpleTheme.current
    if (isSimple) {
        Box(
            modifier = modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size((iconSize + 2.dp).coerceAtMost(size))
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(pastel.container),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = pastel.onContainer,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Custom pill switch matching the Shiira HTML toggle track (`46.dp x 26.dp` rounded-full).
 */
@Composable
fun ShiiraPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val uncheckedTrack = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHighest
        isDark -> ShiiraTokens.DarkContainerHighest
        else -> ShiiraTokens.LightContainerHighest
    }
    val uncheckedThumb = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }

    val trackColor = if (checked) {
        if (enabled) primary else primary.copy(alpha = 0.45f)
    } else {
        if (enabled) uncheckedTrack else uncheckedTrack.copy(alpha = 0.5f)
    }
    val thumbColor = if (checked) onPrimary else uncheckedThumb

    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(ShiiraTokens.FullShape)
            .background(trackColor)
            .clickable(enabled = enabled) {
                ShiiraFeedback.selection()
                onCheckedChange(!checked)
            }
            .padding(horizontal = 4.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/**
 * Full-rounded 50.dp pill search bar used in Bookmarks, History, Downloads, and Settings.
 */
@Composable
fun ExpressivePillSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val container = if (isSimple) MaterialTheme.colorScheme.surfaceContainer else if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val onSurface = if (isSimple) MaterialTheme.colorScheme.onSurface else if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val accent = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary

    Surface(
        shape = ShiiraTokens.FullShape,
        color = container,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = onVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = onSurface,
                        fontSize = 15.sp
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                color = onVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_clear),
                        tint = onVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private val waveRibbonCache = object : LinkedHashMap<String, Path>(48, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Path>?): Boolean = size > 48
}

private val scallop12Cache = object : LinkedHashMap<Long, Path>(24, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Path>?): Boolean = size > 24
}

fun buildWaveRibbonPath(
    width: Float,
    height: Float,
    startXRatio: Float,
    crestRatio: Float
): Path {
    val key = "${width.toInt()}_${height.toInt()}_${(startXRatio * 100).toInt()}_${(crestRatio * 100).toInt()}"
    synchronized(waveRibbonCache) {
        waveRibbonCache[key]?.let { return it }
    }
    val startX = width * startXRatio
    val path = Path().apply {
        moveTo(startX, height)
        cubicTo(
            startX + (width - startX) * 0.28f,
            height * (1f - crestRatio),
            startX + (width - startX) * 0.65f,
            height * (1f - crestRatio * 0.25f),
            width,
            height * 0.18f
        )
        lineTo(width, height)
        close()
    }
    synchronized(waveRibbonCache) {
        waveRibbonCache[key] = path
    }
    return path
}

/**
 * Builds the exact 12-lobe scallop path from the Shiira Orion sub-page HTML SVG:
 * `M50 4 C56 4 59 11 65 13 ... Z`
 */
fun buildScallop12Path(size: Size): Path {
    val sizeKey = (size.width.toInt().toLong() shl 32) or (size.height.toInt().toLong() and 0xFFFFFFFFL)
    synchronized(scallop12Cache) {
        scallop12Cache[sizeKey]?.let { return it }
    }
    val sx = size.width / 100f
    val sy = size.height / 100f
    val path = Path().apply {
        moveTo(50f * sx, 4f * sy)
        cubicTo(56f * sx, 4f * sy, 59f * sx, 11f * sy, 65f * sx, 13f * sy)
        cubicTo(71f * sx, 15f * sy, 78f * sx, 11f * sy, 82f * sx, 16f * sy)
        cubicTo(87f * sx, 20f * sy, 84f * sx, 27f * sy, 86f * sx, 33f * sy)
        cubicTo(88f * sx, 39f * sy, 96f * sx, 42f * sy, 96f * sx, 48f * sy)
        cubicTo(96f * sx, 54f * sy, 89f * sx, 58f * sy, 87f * sx, 64f * sy)
        cubicTo(85f * sx, 70f * sy, 89f * sx, 77f * sy, 84f * sx, 82f * sy)
        cubicTo(79f * sx, 87f * sy, 72f * sx, 84f * sy, 66f * sx, 86f * sy)
        cubicTo(60f * sx, 88f * sy, 57f * sx, 96f * sy, 50f * sx, 96f * sy)
        cubicTo(43f * sx, 96f * sy, 40f * sx, 88f * sy, 34f * sx, 86f * sy)
        cubicTo(28f * sx, 84f * sy, 21f * sx, 87f * sy, 16f * sx, 82f * sy)
        cubicTo(11f * sx, 77f * sy, 15f * sx, 70f * sy, 13f * sx, 64f * sy)
        cubicTo(11f * sx, 58f * sy, 4f * sx, 54f * sy, 4f * sx, 48f * sy)
        cubicTo(4f * sx, 42f * sy, 12f * sx, 39f * sy, 14f * sx, 33f * sy)
        cubicTo(16f * sx, 27f * sy, 13f * sx, 20f * sy, 18f * sx, 16f * sy)
        cubicTo(22f * sx, 11f * sy, 29f * sx, 15f * sy, 35f * sx, 13f * sy)
        cubicTo(41f * sx, 11f * sy, 44f * sx, 4f * sy, 50f * sx, 4f * sy)
        close()
    }
    synchronized(scallop12Cache) {
        scallop12Cache[sizeKey] = path
    }
    return path
}

