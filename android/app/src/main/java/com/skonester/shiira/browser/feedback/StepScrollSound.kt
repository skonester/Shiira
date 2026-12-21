package com.skonester.shiira.browser.feedback

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Emits [event] once per [stepDp] of vertical scroll travel (default 120.dp).
 *
 * The accumulator lives in `remember`, so a fast fling ticks at a steady physical rate
 * and slows down audibly rather than firing on every frame.
 */
fun Modifier.stepScrollSound(
    event: SoundEvent = SoundEvent.SCROLL_PAGE,
    enabled: Boolean = true,
    stepDp: Dp = 120.dp
): Modifier = composed {
    val stepPx = with(LocalDensity.current) { stepDp.toPx() }.coerceAtLeast(1f)
    val travelled = remember(stepPx) { floatArrayOf(0f) }
    val connection = remember(stepPx, event, enabled) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!enabled) return Offset.Zero
                val dy = abs(consumed.y)
                if (dy > 0.5f) {
                    travelled[0] += dy
                    while (travelled[0] >= stepPx) {
                        travelled[0] -= stepPx
                        ShiiraSounds.play(
                            event = event,
                            settings = ShiiraFeedback.currentSettings,
                            isIncognito = ShiiraFeedback.isIncognitoActive
                        )
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                travelled[0] = 0f
                return super.onPostFling(consumed, available)
            }
        }
    }
    nestedScroll(connection)
}

/**
 * Emits [event] once per [stepDp] of horizontal scroll travel (default 120.dp),
 * used for horizontal carousels, tab strips, and filter rows.
 */
fun Modifier.horizontalStepScrollSound(
    event: SoundEvent = SoundEvent.SCROLL_HORIZONTAL,
    enabled: Boolean = true,
    stepDp: Dp = 120.dp
): Modifier = composed {
    val stepPx = with(LocalDensity.current) { stepDp.toPx() }.coerceAtLeast(1f)
    val travelled = remember(stepPx) { floatArrayOf(0f) }
    val connection = remember(stepPx, event, enabled) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!enabled) return Offset.Zero
                val dx = abs(consumed.x)
                if (dx > 0.5f) {
                    travelled[0] += dx
                    while (travelled[0] >= stepPx) {
                        travelled[0] -= stepPx
                        ShiiraSounds.play(
                            event = event,
                            settings = ShiiraFeedback.currentSettings,
                            isIncognito = ShiiraFeedback.isIncognitoActive
                        )
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                travelled[0] = 0f
                return super.onPostFling(consumed, available)
            }
        }
    }
    nestedScroll(connection)
}
