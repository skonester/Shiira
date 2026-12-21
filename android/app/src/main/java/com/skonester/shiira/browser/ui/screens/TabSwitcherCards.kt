package com.skonester.shiira.browser.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.IncognitoIcon
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.components.shiiraPastelPair
import com.skonester.shiira.browser.ui.components.shiiraPastelPairForKey
import com.skonester.shiira.browser.ui.components.buildPolarFlowerPath
import com.skonester.shiira.browser.ui.components.buildWaveRibbonPath
import com.skonester.shiira.browser.ui.components.companionPastelPair
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.IncognitoBackground
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

/**
 * Chrome Android Tab Switcher Grid Card (`[Favicon] [Single-line Title] [×]` header + live portrait preview):
 * - Single tap selects the tab.
 * - Strict horizontal swipe-to-close (vertical/diagonal scrolling never moves or dismisses the card).
 * - Long-press and hold lifts the tab for Chrome-style drag-to-group onto another tab or group folder.
 */
@Composable
internal fun TabGridCard(
    tab: BrowserTab,
    isActive: Boolean,
    cardBgColor: Color,
    textColor: Color,
    mutedColor: Color,
    activeBorderColor: Color,
    isBeingDragged: Boolean = false,
    isDropTargetHighlighted: Boolean = false,
    showGroupChip: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {},
    onDragStart: (Offset) -> Unit = {},
    onDragBy: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onMoveOrGroupClick: () -> Unit,
    onUngroupClick: (() -> Unit)?,
    cardIndex: Int = 0
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val defaultTabTitle = if (tab.isIncognito) {
        stringResource(R.string.new_incognito_tab)
    } else {
        stringResource(R.string.new_tab)
    }

    val cardPastel: ShiiraPastelPair = remember(tab.id, tab.url, cardIndex) {
        if (tab.isNewTab) {
            shiiraPastelPair(cardIndex)
        } else {
            shiiraPastelPairForKey(tab.url.ifBlank { tab.id })
        }
    }
    val companionPastel = remember(cardPastel) { companionPastelPair(cardPastel) }
    val groupAccent = tab.groupColor?.let { Color(it) }

    val expressiveCardBg = when {
        isDropTargetHighlighted -> lerp(cardBgColor, activeBorderColor, if (isDark) 0.28f else 0.22f)
        isSimpleTheme -> if (tab.isIncognito) cardBgColor else MaterialTheme.colorScheme.surfaceContainer
        tab.isIncognito -> if (isActive) lerp(cardBgColor, cardPastel.container, 0.16f) else cardBgColor
        isDark -> lerp(ShiiraTokens.DarkContainerHigh, cardPastel.container, if (isActive) 0.24f else 0.15f)
        else -> lerp(ShiiraTokens.LightContainer, cardPastel.container, if (isActive) 0.72f else 0.52f)
    }

    val headerTextColor = when {
        tab.isIncognito -> textColor
        isSimpleTheme -> MaterialTheme.colorScheme.onSurface
        isDark -> ShiiraTokens.DarkOnSurface
        else -> cardPastel.onContainer
    }
    val headerIconTint = when {
        tab.isIncognito -> mutedColor
        isSimpleTheme -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> cardPastel.container
        else -> cardPastel.onContainer.copy(alpha = 0.82f)
    }

    val borderStroke = when {
        isDropTargetHighlighted -> BorderStroke(3.dp, activeBorderColor)
        isSimpleTheme && isActive -> BorderStroke(2.dp, activeBorderColor)
        isSimpleTheme && groupAccent != null && showGroupChip -> BorderStroke(1.5.dp, groupAccent.copy(alpha = 0.75f))
        isSimpleTheme -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        isActive -> BorderStroke(
            width = 2.5.dp,
            color = if (tab.isIncognito) activeBorderColor else if (isDark) cardPastel.container else cardPastel.onContainer
        )
        groupAccent != null && showGroupChip -> BorderStroke(1.5.dp, groupAccent.copy(alpha = 0.75f))
        isDark -> BorderStroke(1.dp, cardPastel.container.copy(alpha = 0.24f))
        else -> BorderStroke(1.dp, cardPastel.onContainer.copy(alpha = 0.14f))
    }

    val scope = rememberCoroutineScope()
    val offsetX = remember(tab.id) { Animatable(0f) }
    var cardWidthPx by remember { mutableFloatStateOf(500f) }
    var layoutCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragBy by rememberUpdatedState(onDragBy)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)
    val latestOnClose by rememberUpdatedState(onClose)
    val latestIsBeingDragged by rememberUpdatedState(isBeingDragged)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = expressiveCardBg),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(
            defaultElevation = when {
                isDropTargetHighlighted -> 8.dp
                isActive -> 6.dp
                else -> 1.5.dp
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(238.dp)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    layoutCoords = coords
                    onBoundsChanged(coords.boundsInRoot())
                }
            }
            .onSizeChanged { size ->
                if (size.width > 0) {
                    cardWidthPx = size.width.toFloat()
                }
            }
            .graphicsLayer {
                translationX = offsetX.value
                val progress = (offsetX.value / cardWidthPx.coerceAtLeast(1f)).coerceIn(-1.2f, 1.2f)
                rotationZ = progress * 6f
                val baseAlpha = (1f - abs(progress) * 0.78f).coerceIn(0.14f, 1f)
                alpha = if (isBeingDragged) 0.28f else baseAlpha
                val s = if (isDropTargetHighlighted) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            // Long-press drag-to-group (Chrome style): no competing onLongClick handler
            .pointerInput("drag_${tab.id}") {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        val coords = layoutCoords
                        val rootPos = if (coords != null && coords.isAttached) {
                            coords.localToRoot(localOffset)
                        } else {
                            localOffset
                        }
                        latestOnDragStart(rootPos)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestOnDragBy(dragAmount)
                    },
                    onDragEnd = {
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        latestOnDragCancel()
                    }
                )
            }
            // Strict Chrome-like horizontal swipe-to-dismiss: yields immediately to vertical/diagonal scroll
            .pointerInput("strict_swipe_${tab.id}") {
                val touchSlop = viewConfiguration.touchSlop
                val minFlingVelocityPx = 900.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (latestIsBeingDragged) return@awaitEachGesture

                    val pointerId = down.id
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedHorizontal = false
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    // Phase 1: Slop & strict horizontal angle lock
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed || change.isConsumed || latestIsBeingDragged) {
                            break
                        }
                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        val absDx = abs(totalDx)
                        val absDy = abs(totalDy)
                        // Yield immediately to LazyVerticalGrid whenever vertical movement is noticeable
                        if (absDy > touchSlop * 0.8f && absDx < absDy * 2.0f) {
                            return@awaitEachGesture
                        }
                        // Only lock horizontal swipe if clearly horizontal (> 2.1:1 ratio and > 1.35x touchSlop)
                        if (absDx > touchSlop * 1.35f) {
                            if (absDx > absDy * 2.1f) {
                                lockedHorizontal = true
                                change.consume()
                                scope.launch { offsetX.snapTo(totalDx) }
                                break
                            } else {
                                return@awaitEachGesture
                            }
                        }
                    }

                    if (!lockedHorizontal) return@awaitEachGesture

                    // Phase 2: Track committed horizontal swipe
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            break
                        }
                        if (change.isConsumed || latestIsBeingDragged) {
                            cancelled = true
                            break
                        }
                        val dx = change.positionChange().x
                        if (dx != 0f) {
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            scope.launch {
                                offsetX.snapTo(offsetX.value + dx)
                            }
                        }
                    }

                    // Phase 3: Decisive Chrome-style dismiss vs snap-back
                    val velocityX = velocityTracker.calculateVelocity().x
                    val currentOffset = offsetX.value
                    val absOffset = abs(currentOffset)
                    val passedDistance = absOffset >= cardWidthPx * 0.55f
                    val passedFling = abs(velocityX) >= minFlingVelocityPx &&
                        absOffset >= cardWidthPx * 0.28f &&
                        sign(velocityX) == sign(currentOffset)

                    if (!cancelled && (passedDistance || passedFling)) {
                        val target = sign(currentOffset) * cardWidthPx * 1.25f
                        scope.launch {
                            ShiiraFeedback.click()
                            offsetX.animateTo(target, animationSpec = tween(durationMillis = 150))
                            latestOnClose()
                        }
                    } else {
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                    }
                }
            }
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                ShiiraFeedback.click()
                onSelect()
            }
            .testTag("tab_card_${tab.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (!isSimpleTheme) {
                            Modifier.drawBehind {
                                val waveAlpha = if (isDark) 0.12f else 0.35f
                                val flowerAlpha = if (isDark) 0.14f else 0.42f
                                drawPath(
                                    path = buildWaveRibbonPath(
                                        width = size.width,
                                        height = 46.dp.toPx(),
                                        startXRatio = 0.25f,
                                        crestRatio = 0.35f
                                    ),
                                    color = companionPastel.container.copy(alpha = waveAlpha)
                                )
                                drawPath(
                                    path = buildPolarFlowerPath(
                                        cx = size.width - 20.dp.toPx(),
                                        cy = 21.dp.toPx(),
                                        baseRadius = 16.dp.toPx(),
                                        amplitude = 2.8.dp.toPx(),
                                        petals = 12,
                                        phaseRad = 0.2f
                                    ),
                                    color = cardPastel.container.copy(alpha = flowerAlpha)
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .padding(start = 10.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clickable { onMoveOrGroupClick() }
                            .testTag("tab_card_group_btn_${tab.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            tab.isIncognito && tab.isNewTab -> {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh
                                            else cardPastel.container.copy(alpha = 0.22f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    IncognitoIcon(size = 15.dp, tint = headerTextColor)
                                }
                            }
                            tab.isNewTab -> {
                                NewTabHeaderBadge(
                                    pastel = cardPastel,
                                    isDark = isDark,
                                    size = 24.dp
                                )
                            }
                            else -> {
                                SiteAvatar(
                                    title = tab.title,
                                    url = tab.url,
                                    favicon = tab.favicon,
                                    size = 24.dp,
                                    isIncognito = tab.isIncognito
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = tab.title.ifBlank { defaultTabTitle },
                        fontSize = 14.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = headerTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable {
                                ShiiraFeedback.click()
                                onClose()
                            }
                            .testTag("tab_card_close_btn_${tab.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close_tab),
                            tint = headerIconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (showGroupChip && !tab.groupName.isNullOrBlank()) {
                    val badgeColor = Color(tab.groupColor ?: 0xFF8AB4F8L)
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .padding(bottom = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(badgeColor.copy(alpha = 0.24f))
                            .clickable { onUngroupClick?.invoke() }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = tab.groupName,
                            style = MaterialTheme.typography.labelSmall,
                            color = headerTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (onUngroupClick != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.tab_group_action_remove_from_group),
                                tint = headerTextColor,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                val innerPreviewBg = when {
                    tab.isIncognito -> IncognitoBackground
                    isSimpleTheme && isDark -> MaterialTheme.colorScheme.background
                    isDark -> ShiiraTokens.DarkBackground
                    else -> Color.White
                }
                val innerBorderColor = when {
                    isSimpleTheme -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    isDark -> cardPastel.container.copy(alpha = 0.18f)
                    else -> cardPastel.onContainer.copy(alpha = 0.10f)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(innerPreviewBg)
                        .border(1.dp, innerBorderColor, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.TopCenter
                ) {
                    TabThumbnailImage(
                        tab = tab,
                        pastel = cardPastel,
                        isDark = isDark,
                        contentDescription = tab.title.ifBlank { defaultTabTitle },
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (isDropTargetHighlighted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = activeBorderColor,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.tab_group_new_group),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
