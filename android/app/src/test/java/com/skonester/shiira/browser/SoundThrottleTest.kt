package com.skonester.shiira.browser

import com.skonester.shiira.browser.feedback.ShiiraSounds
import com.skonester.shiira.browser.feedback.SoundEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure unit tests for [ShiiraSounds] per-event throttle windows and distance-step scroll ticks.
 */
class SoundThrottleTest {

    @Test
    fun `second call inside throttle window is dropped and first call after window is allowed`() {
        for (event in SoundEvent.entries) {
            val windowMs = event.minIntervalMs
            val firstPlayAt = 1_000L

            // Initial call with no prior timestamp is always allowed.
            assertTrue(
                "Initial play for ${event.name} must be allowed",
                ShiiraSounds.shouldAllowPlay(lastAtMs = 0L, nowMs = firstPlayAt, minIntervalMs = windowMs)
            )

            // Second call inside the window (1 ms after first, and 1 ms before window expires) is dropped.
            assertFalse(
                "Immediate repeat for ${event.name} must be dropped",
                ShiiraSounds.shouldAllowPlay(lastAtMs = firstPlayAt, nowMs = firstPlayAt + 1L, minIntervalMs = windowMs)
            )
            assertFalse(
                "Call 1 ms before window end for ${event.name} must be dropped",
                ShiiraSounds.shouldAllowPlay(
                    lastAtMs = firstPlayAt,
                    nowMs = firstPlayAt + windowMs - 1L,
                    minIntervalMs = windowMs
                )
            )

            // First call at or after the window is allowed.
            assertTrue(
                "Call exactly at window boundary for ${event.name} must be allowed",
                ShiiraSounds.shouldAllowPlay(
                    lastAtMs = firstPlayAt,
                    nowMs = firstPlayAt + windowMs,
                    minIntervalMs = windowMs
                )
            )
        }
    }

    @Test
    fun `distance stepping emits scroll ticks only when cumulative travel crosses step threshold`() {
        assertEquals(0, ShiiraSounds.countDistanceSteps(listOf(10f, 15f, 20f), stepPx = 56f))
        assertEquals(2, ShiiraSounds.countDistanceSteps(listOf(30f, 30f, 60f), stepPx = 56f))
    }
}
