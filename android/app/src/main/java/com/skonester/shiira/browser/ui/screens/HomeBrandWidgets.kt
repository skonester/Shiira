package com.skonester.shiira.browser.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.SciraScope
import com.skonester.shiira.browser.data.SearchEngine
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.SearchEngineLogoIcon

/**
 * The Shiira logo as it appears on the desktop home page: an accent glow behind it and the same
 * slow float (`shiiraFloat`, 6 s, up 8 px, tilting one degree each way). It keeps still when
 * animations are turned off in Android's settings.
 */
@Composable
internal fun ShiiraFloatingLogo(
    size: Dp,
    glow: Color,
    glowSecondary: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "shiiraFloat")
    val float by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shiiraFloatProgress"
    )

    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                listOf(glowSecondary.copy(alpha = 0.26f) to 0.98f, glow.copy(alpha = 0.34f) to 0.78f)
                    .forEach { (color, scale) ->
                        val radius = this.size.width * scale
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(color, Color.Transparent),
                                center = center,
                                radius = radius
                            ),
                            radius = radius,
                            center = center
                        )
                    }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.shiira_logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    translationY = -8.dp.toPx() * float
                    rotationZ = -1f + 2f * float
                }
                .testTag("ntp_logo")
        )
    }
}

/**
 * The desktop home page's engine chips. Picking Scira also shows where it should look, which is
 * the desktop's "Search in" list.
 */
@Composable
internal fun HomeSearchEngineChips(
    selectedEngine: SearchEngine,
    sciraScope: SciraScope,
    isIncognito: Boolean,
    onSelectEngine: (SearchEngine) -> Unit,
    onSelectSciraScope: (SciraScope) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ntp_search_engine_chips"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ChipRow {
            SearchEngine.OFFERED.forEach { engine ->
                HomeChip(
                    label = homeEngineLabel(engine),
                    selected = engine == selectedEngine,
                    isIncognito = isIncognito,
                    testTag = "ntp_engine_chip_${engine.name.lowercase()}",
                    leading = { SearchEngineLogoIcon(engine = engine, size = 15.dp) },
                    onClick = { onSelectEngine(engine) }
                )
            }
        }
        if (selectedEngine == SearchEngine.SCIRA) {
            ChipRow {
                Text(
                    text = stringResource(R.string.home_scira_search_in),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isIncognito) {
                        Color.White.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                SciraScope.entries.forEach { scope ->
                    HomeChip(
                        label = scope.label,
                        selected = scope == sciraScope,
                        isIncognito = isIncognito,
                        testTag = "ntp_scira_scope_${scope.group}",
                        onClick = { onSelectSciraScope(scope) }
                    )
                }
            }
        }
    }
}

/** Short engine names for the chips and the search bar prompt ("Brave", not "Brave Search"). */
internal fun homeEngineLabel(engine: SearchEngine): String =
    if (engine == SearchEngine.BRAVE) "Brave" else engine.displayName

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun HomeChip(
    label: String,
    selected: Boolean,
    isIncognito: Boolean,
    testTag: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null
) {
    val accent = if (isIncognito) Color(0xFFC2C0FF) else MaterialTheme.colorScheme.primary
    val text = when {
        selected && isIncognito -> Color.White
        selected -> MaterialTheme.colorScheme.onSurface
        isIncognito -> Color.White.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    // The chip looks 32dp tall like the desktop's, inside a 48dp touch target.
    Surface(
        onClick = {
            ShiiraFeedback.selection()
            onClick()
        },
        color = Color.Transparent,
        shape = CircleShape,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = if (selected) {
                    accent.copy(alpha = 0.14f)
                } else if (isIncognito) {
                    Color(0xFF282633)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(1.dp, if (selected) accent else accent.copy(alpha = 0.24f))
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (leading != null) {
                        leading()
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = label,
                        color = text,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
