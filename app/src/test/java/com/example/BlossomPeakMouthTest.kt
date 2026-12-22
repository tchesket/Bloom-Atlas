package com.example

import com.example.ui.components.PEAK_MOUTH_MAX_WIDE_HOLD_MS
import com.example.ui.components.PEAK_MOUTH_WIDE
import com.example.ui.components.buildPeakMouthKeys
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BlossomPeakMouthTest {

    /** The climax episode length (PEAK_EPISODE_DURATION_MS in the canvas). */
    private val EPISODE_MS = 16_000L

    /** Time-weighted openness, with each move taken as a straight line from the previous shape. */
    private fun openness(keys: List<com.example.ui.components.PeakMouthKey>): Pair<Float, Float> {
        var prev = 0f
        var area = 0f
        var wide = 0f
        var total = 0f
        for (k in keys) {
            area += (prev + k.open) * 0.5f * k.moveMs + k.open * k.holdMs
            if (k.open > PEAK_MOUTH_WIDE) wide += k.holdMs + k.moveMs * 0.5f
            total += k.moveMs + k.holdMs
            prev = k.open
        }
        return Pair(area / total, wide / total)
    }

    @Test
    fun theMouthKeepsMovingAndIsNotHeldWide() {
        for (seed in longArrayOf(1L, 42L, 1337L, 9001L, 77777L)) {
            val keys = buildPeakMouthKeys(Random(seed), EPISODE_MS)
            val total = keys.sumOf { (it.moveMs + it.holdMs).toLong() }
            // The canvas stops at the episode end, so a short tail past it is harmless.
            assertTrue("seed $seed: fills the episode ($total ms)", total in 14_500L..EPISODE_MS + 1_500L)
            assertTrue("seed $seed: opens wide at the start", keys.first().open > 0.78f)
            assertTrue("seed $seed: no long wide hold", keys.filter { it.open > PEAK_MOUTH_WIDE }.all { it.holdMs <= PEAK_MOUTH_MAX_WIDE_HOLD_MS })
            val (mean, wideShare) = openness(keys)
            assertTrue("seed $seed: mean openness $mean", mean in 0.22f..0.48f)
            assertTrue("seed $seed: wide for $wideShare of the time", wideShare < 0.3f)
            assertTrue("seed $seed: lips come together between waves", keys.count { it.open < 0.17f && it.holdMs >= 300 } >= 3)
            assertTrue("seed $seed: ends nearly closed", keys.last().open < 0.13f)
            // Never two moves in a row to the same shape: it is always going somewhere.
            assertTrue("seed $seed: keeps moving", keys.zipWithNext().none { (a, b) -> kotlin.math.abs(a.open - b.open) < 0.02f && a.holdMs + b.moveMs + b.holdMs > 900 })
        }
    }

    @Test
    fun aShortEpisodeStillGasps() {
        assertTrue(buildPeakMouthKeys(Random(3L), 400L).isEmpty())
        val keys = buildPeakMouthKeys(Random(3L), 2_000L)
        assertTrue(keys.isNotEmpty() && keys.first().open > 0.78f && keys.last().open < 0.13f)
    }
}
// AI Studio sync refresh 2026-12-22
