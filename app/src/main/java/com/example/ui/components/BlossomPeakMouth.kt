package com.example.ui.components

import kotlin.random.Random

/** One mouth move during the climax: open to [open] over [moveMs], then stay there for [holdMs]. */
internal data class PeakMouthKey(val open: Float, val moveMs: Int, val holdMs: Int)

/** The longest the mouth stays wide (over [PEAK_MOUTH_WIDE]) without moving. */
internal const val PEAK_MOUTH_MAX_WIDE_HOLD_MS = 450
internal const val PEAK_MOUTH_WIDE = 0.6f

/**
 * The mouth through the climax, as a list of moves. It never holds one wide shape: it gasps open and falls
 * back, pants, presses the lips together between waves (more often as it comes down), lets a breath out
 * slowly, and fades toward closed. Wide holds stay under [PEAK_MOUTH_MAX_WIDE_HOLD_MS].
 */
internal fun buildPeakMouthKeys(rng: Random, totalMs: Long): List<PeakMouthKey> {
    if (totalMs <= 600L) return emptyList()
    val keys = mutableListOf<PeakMouthKey>()
    var t = 0L
    var sinceClose = 0L
    var lastWasClose = false
    fun between(a: Float, b: Float) = a + rng.nextFloat() * (b - a)
    fun ms(a: Int, b: Int) = a + rng.nextInt(b - a + 1)
    fun add(target: Float, moveMs: Int, holdMs: Int) {
        // Always somewhere new: a target next to the current shape is pushed a little further away.
        var open = target.coerceIn(0.01f, 1f)
        val prev = keys.lastOrNull()?.open
        if (prev != null && kotlin.math.abs(open - prev) < 0.05f) {
            open = if ((open >= prev && prev + 0.06f <= 1f) || prev - 0.06f < 0.01f) prev + 0.06f else prev - 0.06f
        }
        val hold = if (open > PEAK_MOUTH_WIDE) minOf(holdMs, PEAK_MOUTH_MAX_WIDE_HOLD_MS) else holdMs
        keys.add(PeakMouthKey(open, moveMs, hold))
        t += moveMs + hold
        sinceClose += moveMs + hold
    }

    // The first gasp at the leg-slam, then it falls back.
    add(between(0.80f, 0.92f), ms(260, 340), ms(250, 420))
    add(between(0.30f, 0.45f), ms(380, 520), ms(0, 150))

    while (t < totalMs - 1_400L) {
        val frac = (t.toFloat() / totalMs).coerceIn(0f, 1f)
        // Waves weaken as she comes down.
        val k = ((frac - 0.35f) / 0.65f).coerceIn(0f, 1f)
        val strength = 1f - 0.5f * k * k * (3f - 2f * k)
        val closeDue = sinceClose > 3_200L
        val roll = rng.nextFloat()
        when {
            !lastWasClose && (closeDue || roll < 0.08f + 0.22f * frac) -> {
                // Lips together (early on only nearly: the cries are still coming), sometimes a swallow.
                val shut = if (frac < 0.4f) between(0.07f, 0.16f) else between(0.01f, 0.08f)
                add(shut, ms(260, 420), ms(380, 950))
                sinceClose = 0L
                lastWasClose = true
                continue
            }
            roll < 0.45f -> {
                // Gasp or cry: opens fast, holds a moment, falls back part way.
                add(between(0.64f, 0.92f) * strength, ms(220, 360), ms(120, 420))
                add(between(0.18f, 0.38f) * strength, ms(420, 700), ms(60, 260))
            }
            roll < 0.72f -> {
                // Panting: a few quick shallow breaths.
                repeat(2 + rng.nextInt(3)) {
                    if (t > totalMs - 1_000L) return@repeat
                    add(between(0.38f, 0.56f) * strength, ms(170, 260), ms(0, 60))
                    add(between(0.14f, 0.26f), ms(190, 300), ms(0, 80))
                }
            }
            else -> {
                // A long breath out through the mouth.
                add(between(0.45f, 0.62f) * strength, ms(500, 760), ms(200, 420))
                add(between(0.12f, 0.24f), ms(600, 900), ms(80, 300))
            }
        }
        lastWasClose = false
    }
    // Nearly closed by the end; the episode's own settle takes it the rest of the way.
    add(between(0.05f, 0.12f), ms(600, 800), 0)
    return keys
}
// AI Studio sync refresh 2026-12-22
