package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.data.SearchEngine
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

fun searchEnginePastel(engine: SearchEngine): ShiiraPastelPair = when (engine) {
    SearchEngine.GOOGLE -> ShiiraPastelPalette.Blue
    SearchEngine.DUCKDUCKGO -> ShiiraPastelPalette.Peach
    SearchEngine.BING -> ShiiraPastelPalette.Cyan
    SearchEngine.YAHOO -> ShiiraPastelPalette.Purple
    SearchEngine.BRAVE -> ShiiraPastelPalette.Rose
    SearchEngine.ECOSIA -> ShiiraPastelPalette.Mint
    SearchEngine.SCIRA -> ShiiraPastelPalette.Purple
    SearchEngine.CUSTOM -> ShiiraPastelPalette.Purple
}

fun searchEngineShortBadge(engine: SearchEngine): String = when (engine) {
    SearchEngine.GOOGLE -> "G"
    SearchEngine.DUCKDUCKGO -> "D"
    SearchEngine.BING -> "b"
    SearchEngine.YAHOO -> "Y!"
    SearchEngine.BRAVE -> "B"
    SearchEngine.ECOSIA -> "E"
    SearchEngine.SCIRA -> "S"
    SearchEngine.CUSTOM -> "★"
}

/**
 * Draws the authentic multi-color vector logo for each [SearchEngine]:
 * - Google: 4-color 'G' arc + horizontal bar
 * - DuckDuckGo: Orange badge with white duck silhouette & green bow tie
 * - Bing: Two-tone cyan/blue geometric 'b' ribbon
 * - Yahoo: Purple badge with crisp white 'Y!' mark
 * - Brave: Orange/red lion shield emblem
 * - Ecosia: Emerald green twin-leaf sprout emblem
 * - Scira: Dark badge with two white sparkles
 * - Custom: Indigo compass star emblem
 */
@Composable
fun SearchEngineLogoIcon(
    engine: SearchEngine,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f

        when (engine) {
            SearchEngine.GOOGLE -> {
                val strokeW = w * 0.21f
                val inset = strokeW * 0.58f
                val arcSize = Size(w - inset * 2f, h - inset * 2f)
                val topLeft = Offset(inset, inset)
                val stroke = Stroke(width = strokeW, cap = StrokeCap.Butt)

                // Red top arc
                drawArc(
                    color = Color(0xFFEA4335),
                    startAngle = -148f,
                    sweepAngle = 104f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                // Yellow left arc
                drawArc(
                    color = Color(0xFFFBBC05),
                    startAngle = 142f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                // Green bottom arc
                drawArc(
                    color = Color(0xFF34A853),
                    startAngle = 38f,
                    sweepAngle = 104f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                // Blue lower-right arc
                drawArc(
                    color = Color(0xFF4285F4),
                    startAngle = -6f,
                    sweepAngle = 46f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                // Blue horizontal crossbar of 'G'
                drawRect(
                    color = Color(0xFF4285F4),
                    topLeft = Offset(cx, cy - strokeW * 0.46f),
                    size = Size(w * 0.44f, strokeW * 0.92f)
                )
            }

            SearchEngine.DUCKDUCKGO -> {
                // Orange circular emblem
                drawCircle(
                    color = Color(0xFFDE5833),
                    radius = w * 0.48f,
                    center = Offset(cx, cy)
                )
                // White duck head & neck silhouette
                val duckPath = Path().apply {
                    moveTo(w * 0.36f, h * 0.80f)
                    cubicTo(w * 0.31f, h * 0.56f, w * 0.31f, h * 0.25f, w * 0.49f, h * 0.22f)
                    cubicTo(w * 0.62f, h * 0.20f, w * 0.66f, h * 0.31f, w * 0.64f, h * 0.39f)
                    lineTo(w * 0.80f, h * 0.42f)
                    cubicTo(w * 0.82f, h * 0.48f, w * 0.72f, h * 0.52f, w * 0.62f, h * 0.51f)
                    cubicTo(w * 0.61f, h * 0.64f, w * 0.63f, h * 0.73f, w * 0.65f, h * 0.80f)
                    close()
                }
                drawPath(path = duckPath, color = Color.White)
                // Eye dot
                drawCircle(
                    color = Color(0xFF2B2B2B),
                    radius = w * 0.042f,
                    center = Offset(w * 0.53f, h * 0.34f)
                )
                // Green bow-tie accent
                val bowPath = Path().apply {
                    moveTo(w * 0.38f, h * 0.68f)
                    lineTo(w * 0.62f, h * 0.76f)
                    lineTo(w * 0.62f, h * 0.68f)
                    lineTo(w * 0.38f, h * 0.76f)
                    close()
                }
                drawPath(path = bowPath, color = Color(0xFF5B9E4D))
            }

            SearchEngine.BING -> {
                // Microsoft Bing cyan/blue ribbon 'b'
                val stem = Path().apply {
                    moveTo(w * 0.24f, h * 0.12f)
                    lineTo(w * 0.44f, h * 0.20f)
                    lineTo(w * 0.44f, h * 0.66f)
                    lineTo(w * 0.74f, h * 0.50f)
                    lineTo(w * 0.58f, h * 0.41f)
                    lineTo(w * 0.49f, h * 0.25f)
                    lineTo(w * 0.82f, h * 0.43f)
                    lineTo(w * 0.82f, h * 0.64f)
                    lineTo(w * 0.44f, h * 0.88f)
                    lineTo(w * 0.24f, h * 0.76f)
                    close()
                }
                drawPath(path = stem, color = Color(0xFF0089D6))
                val highlight = Path().apply {
                    moveTo(w * 0.44f, h * 0.66f)
                    lineTo(w * 0.82f, h * 0.43f)
                    lineTo(w * 0.82f, h * 0.64f)
                    lineTo(w * 0.44f, h * 0.88f)
                    close()
                }
                drawPath(path = highlight, color = Color(0xFF00C2D1))
            }

            SearchEngine.YAHOO -> {
                // Yahoo purple circle with white 'Y!' glyph
                drawCircle(
                    color = Color(0xFF6001D2),
                    radius = w * 0.48f,
                    center = Offset(cx, cy)
                )
                val yStroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val yPath = Path().apply {
                    moveTo(w * 0.24f, h * 0.30f)
                    lineTo(w * 0.41f, h * 0.53f)
                    lineTo(w * 0.58f, h * 0.30f)
                    moveTo(w * 0.41f, h * 0.53f)
                    lineTo(w * 0.41f, h * 0.74f)
                    // Exclamation stem
                    moveTo(w * 0.72f, h * 0.28f)
                    lineTo(w * 0.67f, h * 0.57f)
                }
                drawPath(path = yPath, color = Color.White, style = yStroke)
                drawCircle(
                    color = Color.White,
                    radius = w * 0.06f,
                    center = Offset(w * 0.65f, h * 0.73f)
                )
            }

            SearchEngine.BRAVE -> {
                // Brave orange-red shield polygon with white lion crest lines
                val shield = Path().apply {
                    moveTo(cx, h * 0.10f)
                    lineTo(w * 0.84f, h * 0.24f)
                    lineTo(w * 0.78f, h * 0.66f)
                    lineTo(cx, h * 0.90f)
                    lineTo(w * 0.22f, h * 0.66f)
                    lineTo(w * 0.16f, h * 0.24f)
                    close()
                }
                drawPath(path = shield, color = Color(0xFFFB542B))
                val crest = Path().apply {
                    moveTo(w * 0.32f, h * 0.36f)
                    lineTo(cx, h * 0.28f)
                    lineTo(w * 0.68f, h * 0.36f)
                    lineTo(w * 0.60f, h * 0.58f)
                    lineTo(cx, h * 0.70f)
                    lineTo(w * 0.40f, h * 0.58f)
                    close()
                }
                drawPath(
                    path = crest,
                    color = Color.White,
                    style = Stroke(width = w * 0.075f, join = StrokeJoin.Round)
                )
            }

            SearchEngine.ECOSIA -> {
                // Ecosia green circle with twin leaf sprout
                drawCircle(
                    color = Color(0xFF2C8C57),
                    radius = w * 0.48f,
                    center = Offset(cx, cy)
                )
                val leafPath = Path().apply {
                    moveTo(cx, h * 0.74f)
                    cubicTo(w * 0.24f, h * 0.66f, w * 0.22f, h * 0.34f, cx, h * 0.24f)
                    cubicTo(w * 0.78f, h * 0.34f, w * 0.76f, h * 0.66f, cx, h * 0.74f)
                    close()
                }
                drawPath(path = leafPath, color = Color(0xFF9BE8B8))
                drawLine(
                    color = Color(0xFF1E663E),
                    start = Offset(cx, h * 0.32f),
                    end = Offset(cx, h * 0.76f),
                    strokeWidth = w * 0.07f,
                    cap = StrokeCap.Round
                )
            }

            SearchEngine.SCIRA -> {
                drawCircle(
                    color = Color(0xFF17171F),
                    radius = w * 0.48f,
                    center = Offset(cx, cy)
                )
                fun sparkle(x: Float, y: Float, r: Float) = Path().apply {
                    moveTo(x, y - r)
                    quadraticTo(x, y, x + r, y)
                    quadraticTo(x, y, x, y + r)
                    quadraticTo(x, y, x - r, y)
                    quadraticTo(x, y, x, y - r)
                    close()
                }
                drawPath(path = sparkle(w * 0.42f, h * 0.56f, w * 0.30f), color = Color.White)
                drawPath(path = sparkle(w * 0.70f, h * 0.30f, w * 0.16f), color = Color.White)
            }

            SearchEngine.CUSTOM -> {
                drawCircle(
                    color = Color(0xFF6750A4),
                    radius = w * 0.48f,
                    center = Offset(cx, cy)
                )
                val star = Path().apply {
                    moveTo(cx, h * 0.20f)
                    lineTo(w * 0.60f, h * 0.40f)
                    lineTo(w * 0.80f, cy)
                    lineTo(w * 0.60f, h * 0.60f)
                    lineTo(cx, h * 0.80f)
                    lineTo(w * 0.40f, h * 0.60f)
                    lineTo(w * 0.20f, cy)
                    lineTo(w * 0.40f, h * 0.40f)
                    close()
                }
                drawPath(path = star, color = Color.White)
            }
        }
    }
}

/**
 * 12-petal scallop flower search engine switcher button for the Home Page hero row
 * (positioned to the left of the "Shiira" pill). Displays the real vector logo
 * of [currentEngine] inside the flower and opens the search engine picker dropdown.
 */
@Composable
fun FlowerSearchEnginePickerButton(
    currentEngine: SearchEngine,
    onSelectEngine: (SearchEngine) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    isIncognito: Boolean = false,
    useFlowerShape: Boolean = true,
    testTag: String = "ntp_search_engine_picker"
) {
    var expanded by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme.current
    val pastel = searchEnginePastel(currentEngine)
    val useCircleStyle = !useFlowerShape || isSimple

    val fill = when {
        isIncognito -> Color(0xFF2D2B38)
        !useFlowerShape -> if (isDark) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            pastel.container.copy(alpha = 0.45f)
        }
        isSimple -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> ShiiraTokens.DarkContainerHighest
        else -> pastel.container.copy(alpha = 0.86f)
    }
    val stroke = when {
        isIncognito -> Color.White.copy(alpha = 0.18f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> pastel.container.copy(alpha = 0.32f)
        else -> pastel.onContainer.copy(alpha = 0.16f)
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .then(
                    if (useCircleStyle) {
                        Modifier
                            .background(fill, CircleShape)
                            .then(
                                if (useFlowerShape && isSimple) {
                                    Modifier.border(1.dp, stroke, CircleShape)
                                } else {
                                    Modifier
                                }
                            )
                    } else {
                        Modifier
                    }
                )
                .clickable {
                    ShiiraFeedback.click()
                    expanded = true
                }
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            if (!useCircleStyle) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(this.size)
                    drawPath(path = flowerPath, color = fill)
                    drawPath(
                        path = flowerPath,
                        color = stroke,
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                }
            }
            SearchEngineLogoIcon(
                engine = currentEngine,
                size = 20.dp
            )
        }

        SearchEngineDropdownMenu(
            expanded = expanded,
            currentEngine = currentEngine,
            onDismiss = { expanded = false },
            onSelectEngine = { engine ->
                expanded = false
                onSelectEngine(engine)
            }
        )
    }
}

/**
 * Compact pill search engine selector badge for the Omnibox input bar.
 * Uses [SearchEngineLogoIcon] for both the badge and dropdown rows.
 */
@Composable
fun QuickSearchEngineBadgePicker(
    currentEngine: SearchEngine,
    onSelectEngine: (SearchEngine) -> Unit,
    modifier: Modifier = Modifier,
    isIncognito: Boolean = false,
    testTag: String = "quick_search_engine_picker"
) {
    var expanded by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkBrowserTheme.current
    val pastel = searchEnginePastel(currentEngine)

    val badgeBg = when {
        isIncognito -> Color(0xFF3A3846)
        isDark -> pastel.container.copy(alpha = 0.24f)
        else -> pastel.container
    }
    val badgeFg = when {
        isIncognito -> Color(0xFFE6E3EE)
        isDark -> pastel.container
        else -> pastel.onContainer
    }
    val borderColor = when {
        isIncognito -> Color.White.copy(alpha = 0.16f)
        isDark -> pastel.container.copy(alpha = 0.35f)
        else -> pastel.onContainer.copy(alpha = 0.18f)
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(badgeBg)
                .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                .clickable {
                    ShiiraFeedback.click()
                    expanded = true
                }
                .padding(start = 8.dp, end = 4.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchEngineLogoIcon(
                engine = currentEngine,
                size = 18.dp
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Select search engine (${currentEngine.displayName})",
                tint = badgeFg.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
        }

        SearchEngineDropdownMenu(
            expanded = expanded,
            currentEngine = currentEngine,
            onDismiss = { expanded = false },
            onSelectEngine = { engine ->
                expanded = false
                onSelectEngine(engine)
            }
        )
    }
}

@Composable
private fun SearchEngineDropdownMenu(
    expanded: Boolean,
    currentEngine: SearchEngine,
    onDismiss: () -> Unit,
    onSelectEngine: (SearchEngine) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = if (isDark) ShiiraTokens.DarkContainerHigh else ShiiraTokens.LightContainer
    ) {
        Text(
            text = "Search engine",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        // A custom engine is set up in Settings, so it is listed here only while in use.
        val engines = if (currentEngine == SearchEngine.CUSTOM) {
            SearchEngine.OFFERED + SearchEngine.CUSTOM
        } else {
            SearchEngine.OFFERED
        }
        engines.forEach { engine ->
            val itemPastel = searchEnginePastel(engine)
            val isSelected = engine == currentEngine
            val itemBg = if (isDark) itemPastel.container.copy(alpha = 0.20f) else itemPastel.container.copy(alpha = 0.75f)

            DropdownMenuItem(
                modifier = Modifier.testTag("quick_engine_option_${engine.name.lowercase()}"),
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(itemBg),
                        contentAlignment = Alignment.Center
                    ) {
                        SearchEngineLogoIcon(
                            engine = engine,
                            size = 18.dp
                        )
                    }
                },
                text = {
                    Column {
                        Text(
                            text = engine.displayName,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (engine.domain.isNotBlank()) {
                            Text(
                                text = engine.domain,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                trailingIcon = {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                onClick = {
                    ShiiraFeedback.selection()
                    onSelectEngine(engine)
                }
            )
        }
    }
}
